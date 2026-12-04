package com.example.hardware

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.model.AudioDeviceOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

private const val TAG = "SpeechAudioManager"

class SpeechAndAudioManager(private val context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private var silenceTimerJob: Job? = null
    private var currentAutoStopSeconds: Int = 5
    private var sessionEmittedFinal: Boolean = false
    private var lastEmittedNormalized: String = ""
    private var lastEmittedTimeMs: Long = 0L
    private var lastPartialText: String = ""
    private var activeCallback: ((String) -> Unit)? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _activeSpeakerIndex = MutableStateFlow<Int?>(null)
    val activeSpeakerIndex: StateFlow<Int?> = _activeSpeakerIndex.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _silenceCountdownSec = MutableStateFlow<Int?>(null)
    val silenceCountdownSec: StateFlow<Int?> = _silenceCountdownSec.asStateFlow()

    private val _audioLevelRms = MutableStateFlow(0f)
    val audioLevelRms: StateFlow<Float> = _audioLevelRms.asStateFlow()

    private val _speechError = MutableStateFlow<String?>(null)
    val speechError: StateFlow<String?> = _speechError.asStateFlow()

    private val _availableAudioDevices = MutableStateFlow<List<AudioDeviceOption>>(emptyList())
    val availableAudioDevices: StateFlow<List<AudioDeviceOption>> = _availableAudioDevices.asStateFlow()

    private val _selectedAudioDeviceName = MutableStateFlow("Phone Speaker & Mic")
    val selectedAudioDeviceName: StateFlow<String> = _selectedAudioDeviceName.asStateFlow()

    init {
        initTts()
        refreshAudioDevices()
    }

    private fun initTts() {
        tts = TextToSpeech(appContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (!ttsReady) {
                Log.w(TAG, "TextToSpeech initialization failed with status $status")
            }
        }
    }

    fun speak(text: String, bcp47Locale: String) {
        if (!ttsReady || text.isBlank()) return
        try {
            val locale = Locale.forLanguageTag(bcp47Locale)
            val result = tts?.setLanguage(locale)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.language = Locale.US
            }
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "linguasync_${System.currentTimeMillis()}")
        } catch (e: Exception) {
            Log.e(TAG, "TTS speak failed", e)
        }
    }

    fun stopSpeaking() {
        tts?.stop()
    }

    fun startListening(
        bcp47Locale: String,
        speakerIndex: Int,
        autoStopSeconds: Int = 5,
        onFinalTranscript: (String) -> Unit
    ) {
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _speechError.value = "Speech recognition service is unavailable on this device. Use text input below."
            return
        }

        stopListeningInternal(emitFallbackPartial = false)

        _speechError.value = null
        _partialTranscript.value = ""
        _activeSpeakerIndex.value = speakerIndex
        currentAutoStopSeconds = autoStopSeconds.coerceIn(2, 15)
        sessionEmittedFinal = false
        lastPartialText = ""
        activeCallback = onFinalTranscript

        val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
        speechRecognizer = recognizer
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _isListening.value = true
                resetSilenceWatchdog()
            }

            override fun onBeginningOfSpeech() {
                resetSilenceWatchdog()
            }

            override fun onRmsChanged(rmsdB: Float) {
                _audioLevelRms.value = rmsdB.coerceIn(0f, 12f)
                if (rmsdB > 4.2f) {
                    resetSilenceWatchdog()
                }
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                cancelSilenceWatchdog()
            }

            override fun onError(error: Int) {
                val fallback = lastPartialText.trim()
                val shouldEmitPartial = !sessionEmittedFinal &&
                    fallback.isNotEmpty() &&
                    (error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT || error == SpeechRecognizer.ERROR_NO_MATCH)

                if (shouldEmitPartial) {
                    emitFinalOnce(fallback)
                } else if (error != SpeechRecognizer.ERROR_CLIENT && error != SpeechRecognizer.ERROR_NO_MATCH) {
                    _speechError.value = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error. Check microphone or Bluetooth device."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "Network issue during voice capture. Check connection."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                            "Microphone permission is required for live voice translation."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                            "Mic auto-stopped after ${currentAutoStopSeconds}s of silence."
                        else -> "Voice capture stopped (code $error). Tap mic to speak again."
                    }
                }
                cleanupListeningState()
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val best = matches?.firstOrNull()?.trim().orEmpty().ifBlank { lastPartialText.trim() }
                if (best.isNotEmpty()) {
                    emitFinalOnce(best)
                }
                cleanupListeningState()
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (partial.isNotEmpty() && partial != lastPartialText) {
                    lastPartialText = partial
                    _partialTranscript.value = partial
                    // Display partial preview ONLY — never trigger AI translation here to prevent duplicate/truncated calls!
                    resetSilenceWatchdog()
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, bcp47Locale)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            val silenceMs = currentAutoStopSeconds * 1000L
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, silenceMs)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, silenceMs)
        }

        try {
            _isListening.value = true
            recognizer.startListening(intent)
            resetSilenceWatchdog()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start listening", e)
            _speechError.value = "Unable to start microphone: ${e.localizedMessage ?: "unknown error"}"
            cleanupListeningState()
        }
    }

    private fun resetSilenceWatchdog() {
        silenceTimerJob?.cancel()
        silenceTimerJob = scope.launch {
            for (remaining in currentAutoStopSeconds downTo 1) {
                _silenceCountdownSec.value = remaining
                delay(1000L)
            }
            _silenceCountdownSec.value = 0
            // Automatically turn off mic after 5 seconds (configurable) of silence
            stopListeningInternal(emitFallbackPartial = true)
        }
    }

    private fun cancelSilenceWatchdog() {
        silenceTimerJob?.cancel()
        silenceTimerJob = null
        _silenceCountdownSec.value = null
    }

    private fun emitFinalOnce(text: String) {
        if (sessionEmittedFinal) return
        val normalized = text.trim().lowercase().replace(Regex("\\s+"), " ")
        val now = System.currentTimeMillis()
        // Guard against duplicate callbacks within 1.5s for the exact same utterance
        if (normalized == lastEmittedNormalized && (now - lastEmittedTimeMs) < 1500L) {
            return
        }
        sessionEmittedFinal = true
        lastEmittedNormalized = normalized
        lastEmittedTimeMs = now
        val cb = activeCallback
        activeCallback = null
        cb?.invoke(text.trim())
    }

    fun stopListening() {
        stopListeningInternal(emitFallbackPartial = true)
    }

    private fun stopListeningInternal(emitFallbackPartial: Boolean) {
        cancelSilenceWatchdog()
        val pendingPartial = lastPartialText.trim()
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping recognizer", e)
        }
        speechRecognizer = null
        if (emitFallbackPartial && !sessionEmittedFinal && pendingPartial.isNotEmpty()) {
            emitFinalOnce(pendingPartial)
        }
        cleanupListeningState()
    }

    private fun cleanupListeningState() {
        cancelSilenceWatchdog()
        _isListening.value = false
        _activeSpeakerIndex.value = null
        _audioLevelRms.value = 0f
    }

    fun clearSpeechError() {
        _speechError.value = null
    }

    // --- BLUETOOTH & EXTERNAL MICROPHONE / EARBUDS ROUTING ---

    fun refreshAudioDevices() {
        val options = mutableListOf<AudioDeviceOption>()
        val activeCommId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.communicationDevice?.id
        } else null

        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_ALL)
        val seenIds = mutableSetOf<Int>()

        devices.forEach { device ->
            val type = device.type
            val isSupportedRoute = type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER

            if (isSupportedRoute && seenIds.add(device.id)) {
                val isBt = type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    type == AudioDeviceInfo.TYPE_BLE_HEADSET
                val label = when (type) {
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                    AudioDeviceInfo.TYPE_BLE_HEADSET -> "Bluetooth Earbuds / Headset"
                    AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired Earphones / Mic"
                    AudioDeviceInfo.TYPE_USB_HEADSET -> "USB External Mic / Headset"
                    else -> "Built-in Phone Speaker"
                }
                val deviceName = device.productName?.toString()?.takeIf { it.isNotBlank() } ?: label
                options.add(
                    AudioDeviceOption(
                        id = device.id,
                        name = deviceName,
                        typeLabel = label,
                        isBluetooth = isBt,
                        isActive = if (activeCommId != null) device.id == activeCommId else type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                    )
                )
            }
        }

        // Also include bonded Bluetooth audio devices if BLUETOOTH_CONNECT is granted
        val canReadBt = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        if (canReadBt) {
            try {
                val btManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                val bonded = btManager?.adapter?.bondedDevices.orEmpty()
                bonded.forEachIndexed { idx, btDevice ->
                    val name = btDevice.name?.takeIf { it.isNotBlank() } ?: return@forEachIndexed
                    if (options.none { it.name.equals(name, ignoreCase = true) }) {
                        options.add(
                            AudioDeviceOption(
                                id = -100 - idx,
                                name = name,
                                typeLabel = "Paired Bluetooth Device",
                                isBluetooth = true,
                                isActive = false
                            )
                        )
                    }
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "Bluetooth permission not granted yet", e)
            }
        }

        if (options.isEmpty()) {
            options.add(
                AudioDeviceOption(
                    id = 0,
                    name = "Phone Speaker & Mic",
                    typeLabel = "Built-in Audio",
                    isBluetooth = false,
                    isActive = true
                )
            )
        }

        _availableAudioDevices.value = options
        options.firstOrNull { it.isActive }?.let {
            _selectedAudioDeviceName.value = it.name
        }
    }

    @Suppress("DEPRECATION")
    fun selectAudioDevice(option: AudioDeviceOption): String {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val target = audioManager.availableCommunicationDevices.firstOrNull {
                    it.id == option.id || (option.isBluetooth && (
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                            it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                        ))
                }
                if (target != null) {
                    audioManager.setCommunicationDevice(target)
                } else if (!option.isBluetooth) {
                    audioManager.clearCommunicationDevice()
                }
            } else {
                if (option.isBluetooth) {
                    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                    audioManager.startBluetoothSco()
                    audioManager.isBluetoothScoOn = true
                } else {
                    audioManager.stopBluetoothSco()
                    audioManager.isBluetoothScoOn = false
                    audioManager.isSpeakerphoneOn = true
                }
            }
            _selectedAudioDeviceName.value = option.name
            _availableAudioDevices.value = _availableAudioDevices.value.map {
                it.copy(isActive = it.id == option.id)
            }
            "Audio routed to ${option.name}"
        } catch (e: Exception) {
            Log.e(TAG, "Audio routing failed", e)
            "Could not route audio to ${option.name}. Make sure it is connected in Bluetooth settings."
        }
    }

    fun release() {
        stopListeningInternal(emitFallbackPartial = false)
        tts?.stop()
        tts?.shutdown()
        scope.cancel()
    }
}
