package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AdminPolicy
import com.example.data.ai.AiResponseCache
import com.example.data.ai.LinguaAiService
import com.example.data.model.AiToolType
import com.example.data.model.AppConfig
import com.example.data.model.AssistantMessage
import com.example.data.model.CustomUpdateFlag
import com.example.data.model.DailyTrafficReport
import com.example.data.model.DailyUserStats
import com.example.data.model.FlashcardItem
import com.example.data.model.LanguageCatalog
import com.example.data.model.LanguageOption
import com.example.data.model.QuizQuestionItem
import com.example.data.model.RoomMessage
import com.example.data.model.TrafficReportRow
import com.example.data.model.TranslationOutput
import com.example.data.model.TranslationRecord
import com.example.data.model.TranslationRoom
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.LinguaRepository
import com.example.hardware.SpeechAndAudioManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private const val TAG = "LinguaViewModel"

data class LiveTurnBubble(
    val id: String,
    val speakerLabel: String,
    val speakerIndex: Int,
    val sourceLang: String,
    val sourceText: String,
    val translations: List<Pair<String, TranslationOutput>>,
    val timestamp: String
)

class LinguaViewModel(
    appContext: Context,
    private val currentUserId: String
) : ViewModel() {

    private val repository = LinguaRepository(appContext)
    val responseCache = AiResponseCache(appContext)
    private val aiService = LinguaAiService(responseCache)
    val audioManager = SpeechAndAudioManager(appContext)

    val currentUserEmail: String = Firebase.auth.currentUser?.email.orEmpty()
    val isAdmin: Boolean = AdminPolicy.isAdminEmail(currentUserEmail)

    // --- GLOBAL STATE FLOWS ---
    val userProfile: StateFlow<UserProfile?> = repository.observeUserProfile()
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            _statusBanner.value = fsErr?.message ?: "Could not sync user profile."
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val appConfig: StateFlow<AppConfig> = repository.observeAppConfig()
        .catch { error ->
            if (error is CancellationException) throw error
            emit(AppConfig())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppConfig())

    val translationHistory: StateFlow<List<TranslationRecord>> = repository.observeTranslations()
        .catch { error ->
            if (error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val userDailyStats: StateFlow<List<DailyUserStats>> = repository.observeUserDailyStats()
        .catch { error ->
            if (error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val myRooms: StateFlow<List<TranslationRoom>> = repository.observeMyRooms()
        .catch { error ->
            if (error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminTrafficReports: StateFlow<List<DailyTrafficReport>> = repository.observeAdminTrafficReports()
        .catch { error ->
            if (error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val adminUsersList: StateFlow<List<UserProfile>> = repository.observeAllUsersForAdmin()
        .catch { error ->
            if (error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _darkTheme = MutableStateFlow(true)
    val darkTheme: StateFlow<Boolean> = _darkTheme.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _showUpgradeDialog = MutableStateFlow(false)
    val showUpgradeDialog: StateFlow<Boolean> = _showUpgradeDialog.asStateFlow()

    // --- LIVE 2/3-PERSON TRANSLATOR STATE ---
    private val _speakerCount = MutableStateFlow(2)
    val speakerCount: StateFlow<Int> = _speakerCount.asStateFlow()

    private val _speakerLanguages = MutableStateFlow(
        listOf(
            LanguageCatalog.findByDisplayName("English (US)"),
            LanguageCatalog.findByDisplayName("Hindi (Standard)"),
            LanguageCatalog.findByDisplayName("Pali (Devanagari — Buddhist Script)")
        )
    )
    val speakerLanguages: StateFlow<List<LanguageOption>> = _speakerLanguages.asStateFlow()

    private val _liveTurns = MutableStateFlow<List<LiveTurnBubble>>(emptyList())
    val liveTurns: StateFlow<List<LiveTurnBubble>> = _liveTurns.asStateFlow()

    private val _liveTranslateState = MutableStateFlow<UiState<Unit>>(UiState.Idle)
    val liveTranslateState: StateFlow<UiState<Unit>> = _liveTranslateState.asStateFlow()

    private var activeLiveJob: Job? = null

    // --- MULTI-DEVICE ROOMS STATE ---
    private val _activeRoomCode = MutableStateFlow<String?>(null)
    val activeRoomCode: StateFlow<String?> = _activeRoomCode.asStateFlow()

    private val _activeRoom = MutableStateFlow<TranslationRoom?>(null)
    val activeRoom: StateFlow<TranslationRoom?> = _activeRoom.asStateFlow()

    private val _roomMessages = MutableStateFlow<List<RoomMessage>>(emptyList())
    val roomMessages: StateFlow<List<RoomMessage>> = _roomMessages.asStateFlow()

    private val _roomBusyState = MutableStateFlow<UiState<String>>(UiState.Idle)
    val roomBusyState: StateFlow<UiState<String>> = _roomBusyState.asStateFlow()

    private var roomObserverJob: Job? = null
    private var roomMessagesJob: Job? = null

    // --- CAMERA & FILE TRANSLATOR STATE ---
    private val _scannerTargetLang = MutableStateFlow(LanguageCatalog.findByDisplayName("Hindi (Standard)"))
    val scannerTargetLang: StateFlow<LanguageOption> = _scannerTargetLang.asStateFlow()

    private val _scannerResult = MutableStateFlow<UiState<TranslationOutput>>(UiState.Idle)
    val scannerResult: StateFlow<UiState<TranslationOutput>> = _scannerResult.asStateFlow()

    // --- 10 AI TOOLS STUDIO STATE ---
    private val _selectedAiTool = MutableStateFlow(AiToolType.GRAMMAR_FIXER)
    val selectedAiTool: StateFlow<AiToolType> = _selectedAiTool.asStateFlow()

    private val _aiToolTargetLang = MutableStateFlow(LanguageCatalog.findByDisplayName("English (US)"))
    val aiToolTargetLang: StateFlow<LanguageOption> = _aiToolTargetLang.asStateFlow()

    private val _aiToolExtraOption = MutableStateFlow("Professional")
    val aiToolExtraOption: StateFlow<String> = _aiToolExtraOption.asStateFlow()

    private val _aiToolTextState = MutableStateFlow<UiState<Pair<String, Boolean>>>(UiState.Idle)
    val aiToolTextState: StateFlow<UiState<Pair<String, Boolean>>> = _aiToolTextState.asStateFlow()

    private val _flashcardsState = MutableStateFlow<UiState<Pair<List<FlashcardItem>, Boolean>>>(UiState.Idle)
    val flashcardsState: StateFlow<UiState<Pair<List<FlashcardItem>, Boolean>>> = _flashcardsState.asStateFlow()

    private val _quizState = MutableStateFlow<UiState<Pair<List<QuizQuestionItem>, Boolean>>>(UiState.Idle)
    val quizState: StateFlow<UiState<Pair<List<QuizQuestionItem>, Boolean>>> = _quizState.asStateFlow()

    // --- AI LANGUAGE ASSISTANT STATE ---
    private val _assistantExplainLang = MutableStateFlow(LanguageCatalog.findByDisplayName("English (US)"))
    val assistantExplainLang: StateFlow<LanguageOption> = _assistantExplainLang.asStateFlow()

    private val _assistantMessages = MutableStateFlow(
        listOf(
            AssistantMessage(
                id = "welcome",
                isUser = false,
                text = "Welcome to LinguaSync AI Tutor! Tap 'Explain' on any translation or ask me about grammar, pronunciation, idioms, or Buddhist Pali scripts.",
                timestampLabel = nowTimeLabel()
            )
        )
    )
    val assistantMessages: StateFlow<List<AssistantMessage>> = _assistantMessages.asStateFlow()

    private val _assistantStreamingState = MutableStateFlow<UiState<Unit>>(UiState.Idle)
    val assistantStreamingState: StateFlow<UiState<Unit>> = _assistantStreamingState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile()
            repository.recordDailyActivity(viewsDelta = 1)
        }
    }

    fun toggleTheme() {
        _darkTheme.value = !_darkTheme.value
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    fun showUpgradePrompt() {
        _showUpgradeDialog.value = true
    }

    fun dismissUpgradePrompt() {
        _showUpgradeDialog.value = false
    }

    fun setSpeakerCount(count: Int) {
        _speakerCount.value = count.coerceIn(2, 3)
    }

    fun setSpeakerLanguage(speakerIndex: Int, lang: LanguageOption) {
        val current = _speakerLanguages.value.toMutableList()
        if (speakerIndex in current.indices) {
            current[speakerIndex] = lang
            _speakerLanguages.value = current
            if (speakerIndex == 0 || speakerIndex == 1) {
                viewModelScope.launch {
                    val autoStop = userProfile.value?.autoStopSeconds ?: appConfig.value.autoStopDefaultSeconds
                    repository.updateUserPreferences(
                        preferredSourceLang = current[0].displayName,
                        preferredTargetLang = current[1].displayName,
                        autoStopSeconds = autoStop
                    )
                }
            }
        }
    }

    fun swapFirstTwoLanguages() {
        val current = _speakerLanguages.value.toMutableList()
        val temp = current[0]
        current[0] = current[1]
        current[1] = temp
        _speakerLanguages.value = current
    }

    fun updateAutoStopSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(2, 15)
        val profile = userProfile.value
        viewModelScope.launch {
            repository.updateUserPreferences(
                preferredSourceLang = profile?.preferredSourceLang ?: _speakerLanguages.value[0].displayName,
                preferredTargetLang = profile?.preferredTargetLang ?: _speakerLanguages.value[1].displayName,
                autoStopSeconds = clamped
            )
            _statusBanner.value = "Mic auto-stop set to ${clamped}s of silence."
        }
    }

    private suspend fun checkAndConsumeCredits(cost: Int): Boolean {
        val profile = userProfile.value ?: repository.ensureUserProfile().getOrNull() ?: return true
        // Only paid PRO/ENTERPRISE or Admin have high/unlimited allowances; FREE users strictly capped
        if (profile.planTier == "ENTERPRISE" || isAdmin) {
            return true
        }
        if (profile.creditsRemaining < cost) {
            _showUpgradeDialog.value = true
            _statusBanner.value = "Daily free credit limit reached (${profile.creditsRemaining} left). Upgrade to Pro for higher limits."
            return false
        }
        val spent = repository.spendCredits(profile.creditsRemaining, cost)
        return spent.isSuccess
    }

    // --- LIVE 2-PERSON / 3-PERSON TRANSLATION ---

    fun startSpeakerVoiceCapture(speakerIndex: Int) {
        if (!appConfig.value.liveTranslationEnabled) {
            _statusBanner.value = "Live translation is currently paused by Admin."
            return
        }
        val lang = _speakerLanguages.value.getOrNull(speakerIndex) ?: return
        val autoStop = userProfile.value?.autoStopSeconds ?: appConfig.value.autoStopDefaultSeconds
        audioManager.startListening(
            bcp47Locale = lang.bcp47,
            speakerIndex = speakerIndex,
            autoStopSeconds = autoStop
        ) { finalText ->
            translateForSpeaker(speakerIndex, finalText)
        }
    }

    fun stopVoiceCapture() {
        audioManager.stopListening()
    }

    fun translateForSpeaker(speakerIndex: Int, rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        if (!appConfig.value.liveTranslationEnabled) {
            _statusBanner.value = "Live translation is currently disabled by Admin."
            return
        }

        // Cancel any overlapping in-flight live request so we never produce stale duplicate outputs
        activeLiveJob?.cancel()
        activeLiveJob = viewModelScope.launch {
            _liveTranslateState.value = UiState.Loading
            try {
                val activeCount = _speakerCount.value
                val langs = _speakerLanguages.value.take(activeCount)
                val sourceLang = langs[speakerIndex]
                val targetIndices = (0 until activeCount).filter { it != speakerIndex }
                val useCache = appConfig.value.responseCachingEnabled

                val results = mutableListOf<Pair<String, TranslationOutput>>()
                var totalCreditsSpent = 0
                var cacheHits = 0

                for (targetIdx in targetIndices) {
                    val targetLang = langs[targetIdx]
                    val cached = if (useCache) responseCache.getTranslation(sourceLang.displayName, targetLang.displayName, text) else null
                    val output = if (cached != null) {
                        cacheHits++
                        cached
                    } else {
                        if (!checkAndConsumeCredits(1)) {
                            _liveTranslateState.value = UiState.Idle
                            return@launch
                        }
                        totalCreditsSpent += 1
                        aiService.translate(
                            text = text,
                            sourceLang = sourceLang.displayName,
                            targetLang = targetLang.displayName,
                            useCache = useCache
                        )
                    }
                    results.add(targetLang.displayName to output)

                    repository.saveTranslation(
                        sourceText = text,
                        translatedText = output.translatedText,
                        sourceLang = sourceLang.displayName,
                        targetLang = targetLang.displayName,
                        pronunciation = output.pronunciation,
                        speakerLabel = "Speaker ${speakerIndex + 1}",
                        mode = if (activeCount == 3) "LIVE_3P" else "LIVE_2P",
                        fromCache = output.fromCache
                    )
                }

                val bubble = LiveTurnBubble(
                    id = UUID.randomUUID().toString(),
                    speakerLabel = "Speaker ${speakerIndex + 1}",
                    speakerIndex = speakerIndex,
                    sourceLang = sourceLang.displayName,
                    sourceText = text,
                    translations = results,
                    timestamp = nowTimeLabel()
                )
                _liveTurns.value = listOf(bubble) + _liveTurns.value.take(40)
                _liveTranslateState.value = UiState.Success(Unit)

                // Auto-speak first translation for instant live conversation flow
                results.firstOrNull()?.let { (langName, out) ->
                    val targetOpt = LanguageCatalog.findByDisplayName(langName, appConfig.value.customLanguages)
                    audioManager.speak(out.translatedText, targetOpt.bcp47)
                }

                repository.recordDailyActivity(
                    translationsDelta = results.size,
                    cacheHitsDelta = cacheHits,
                    creditsUsedDelta = totalCreditsSpent
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Live translation failed", e)
                _liveTranslateState.value = UiState.Error(aiService.friendlyErrorMessage(e))
            }
        }
    }

    fun clearLiveSession() {
        _liveTurns.value = emptyList()
        _liveTranslateState.value = UiState.Idle
    }

    fun deleteHistoryItem(id: String) {
        viewModelScope.launch {
            repository.deleteTranslation(id)
        }
    }

    // --- MULTI-DEVICE ROOMS + AUTO-MIRROR LANGUAGE SWITCHING ---

    fun createNewRoom(sourceLang: LanguageOption, targetLang: LanguageOption) {
        if (!appConfig.value.multiDeviceRoomsEnabled) {
            _statusBanner.value = "Multi-device rooms are currently disabled by Admin."
            return
        }
        viewModelScope.launch {
            _roomBusyState.value = UiState.Loading
            val hostName = userProfile.value?.displayName?.ifBlank { "Host" } ?: "Host"
            val result = repository.createRoom(hostName, sourceLang.displayName, targetLang.displayName)
            result.onSuccess { code ->
                attachToRoom(code)
                _roomBusyState.value = UiState.Success("Room $code created! Share this code with another device.")
            }.onFailure { e ->
                _roomBusyState.value = UiState.Error(e.localizedMessage ?: "Failed to create room.")
            }
        }
    }

    fun joinExistingRoom(code: String) {
        if (!appConfig.value.multiDeviceRoomsEnabled) {
            _statusBanner.value = "Multi-device rooms are currently disabled by Admin."
            return
        }
        viewModelScope.launch {
            _roomBusyState.value = UiState.Loading
            val guestName = userProfile.value?.displayName?.ifBlank { "Guest" } ?: "Guest"
            val result = repository.joinRoom(code, guestName)
            result.onSuccess { room ->
                attachToRoom(room.roomCode)
                _roomBusyState.value = UiState.Success("Connected to room ${room.roomCode} with Auto-Mirror sync!")
            }.onFailure { e ->
                _roomBusyState.value = UiState.Error(e.localizedMessage ?: "Could not join room.")
            }
        }
    }

    fun attachToRoom(roomCode: String) {
        roomObserverJob?.cancel()
        roomMessagesJob?.cancel()
        _activeRoomCode.value = roomCode

        roomObserverJob = viewModelScope.launch {
            repository.observeRoom(roomCode)
                .catch { error ->
                    if (error is CancellationException) throw error
                    _roomBusyState.value = UiState.Error(error.localizedMessage ?: "Lost room connection.")
                }
                .collect { room ->
                    _activeRoom.value = room
                }
        }

        roomMessagesJob = viewModelScope.launch {
            repository.observeRoomMessages(roomCode)
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(emptyList())
                }
                .collect { msgs ->
                    _roomMessages.value = msgs
                }
        }
    }

    fun leaveRoomView() {
        roomObserverJob?.cancel()
        roomMessagesJob?.cancel()
        _activeRoomCode.value = null
        _activeRoom.value = null
        _roomMessages.value = emptyList()
    }

    fun closeActiveRoom() {
        val code = _activeRoomCode.value ?: return
        viewModelScope.launch {
            repository.closeRoom(code)
            leaveRoomView()
            _statusBanner.value = "Room $code closed."
        }
    }

    /**
     * Returns (mySourceLang, myTargetLang) for the current device inside the active room.
     * When autoMirrorEnabled is true:
     * - Host speaks hostSourceLang -> hostTargetLang
     * - Guest AUTOMATICALLY mirrors to hostTargetLang -> hostSourceLang!
     */
    fun myRoomLanguagePair(room: TranslationRoom): Pair<String, String> {
        val isHost = room.hostUid == currentUserId
        return if (isHost || !room.autoMirrorEnabled) {
            room.hostSourceLang to room.hostTargetLang
        } else {
            room.hostTargetLang to room.hostSourceLang
        }
    }

    /**
     * When either Host or Guest picks a new language pair in a room,
     * auto-mirror writes the corresponding canonical host pair so the partner's device
     * instantaneously flips to the opposite direction (e.g., English->Hindi <=> Hindi->English).
     */
    fun updateMyRoomLanguages(newMySource: String, newMyTarget: String, autoMirror: Boolean = true) {
        val room = _activeRoom.value ?: return
        val isHost = room.hostUid == currentUserId
        val canonicalHostSource = if (isHost || !autoMirror) newMySource else newMyTarget
        val canonicalHostTarget = if (isHost || !autoMirror) newMyTarget else newMySource
        viewModelScope.launch {
            repository.syncRoomLanguages(
                roomCode = room.roomCode,
                hostSourceLang = canonicalHostSource,
                hostTargetLang = canonicalHostTarget,
                autoMirrorEnabled = autoMirror
            ).onSuccess {
                _statusBanner.value = if (autoMirror) {
                    "Synced! Partner device auto-switched to $newMyTarget → $newMySource"
                } else {
                    "Room language preference updated."
                }
            }.onFailure { e ->
                _roomBusyState.value = UiState.Error(e.localizedMessage ?: "Failed to sync languages.")
            }
        }
    }

    fun sendRoomSpokenOrTypedMessage(rawText: String) {
        val room = _activeRoom.value ?: return
        val text = rawText.trim()
        if (text.isEmpty()) return
        if (room.status == "CLOSED") {
            _roomBusyState.value = UiState.Error("This room is closed.")
            return
        }

        val (mySource, myTarget) = myRoomLanguagePair(room)
        viewModelScope.launch {
            _roomBusyState.value = UiState.Loading
            try {
                val useCache = appConfig.value.responseCachingEnabled
                val cached = if (useCache) responseCache.getTranslation(mySource, myTarget, text) else null
                val output = if (cached != null) {
                    cached
                } else {
                    if (!checkAndConsumeCredits(1)) {
                        _roomBusyState.value = UiState.Idle
                        return@launch
                    }
                    aiService.translate(text, mySource, myTarget, useCache)
                }

                val senderName = userProfile.value?.displayName?.ifBlank { "Participant" } ?: "Participant"
                val sendRes = repository.sendRoomMessage(
                    room = room,
                    senderName = senderName,
                    originalText = text,
                    translatedText = output.translatedText,
                    sourceLang = mySource,
                    targetLang = myTarget,
                    pronunciation = output.pronunciation
                )
                sendRes.onSuccess {
                    _roomBusyState.value = UiState.Idle
                    repository.recordDailyActivity(
                        translationsDelta = 1,
                        cacheHitsDelta = if (output.fromCache) 1 else 0,
                        creditsUsedDelta = if (output.fromCache) 0 else 1
                    )
                }.onFailure { e ->
                    _roomBusyState.value = UiState.Error(e.localizedMessage ?: "Failed to send message.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _roomBusyState.value = UiState.Error(aiService.friendlyErrorMessage(e))
            }
        }
    }

    fun startRoomVoiceCapture() {
        val room = _activeRoom.value ?: return
        val (mySource, _) = myRoomLanguagePair(room)
        val langOpt = LanguageCatalog.findByDisplayName(mySource, appConfig.value.customLanguages)
        val autoStop = userProfile.value?.autoStopSeconds ?: appConfig.value.autoStopDefaultSeconds
        audioManager.startListening(
            bcp47Locale = langOpt.bcp47,
            speakerIndex = 99,
            autoStopSeconds = autoStop
        ) { finalText ->
            sendRoomSpokenOrTypedMessage(finalText)
        }
    }

    // --- CAMERA & FILE TRANSLATOR ---

    fun setScannerTargetLang(lang: LanguageOption) {
        _scannerTargetLang.value = lang
    }

    fun translateCapturedOrPickedImage(bitmap: Bitmap, modeTag: String = "CAMERA") {
        if (!appConfig.value.cameraScannerEnabled) {
            _scannerResult.value = UiState.Error("Camera & file scanner is currently disabled by Admin.")
            return
        }
        viewModelScope.launch {
            _scannerResult.value = UiState.Loading
            try {
                if (!checkAndConsumeCredits(2)) {
                    _scannerResult.value = UiState.Idle
                    return@launch
                }
                val target = _scannerTargetLang.value.displayName
                val result = aiService.translateImage(bitmap, target)
                _scannerResult.value = UiState.Success(result)
                repository.saveTranslation(
                    sourceText = "[Image Scan — ${result.detectedSource}]",
                    translatedText = result.translatedText,
                    sourceLang = result.detectedSource,
                    targetLang = target,
                    pronunciation = result.pronunciation,
                    speakerLabel = if (modeTag == "FILE") "File Picker" else "Camera",
                    mode = modeTag,
                    fromCache = false
                )
                repository.recordDailyActivity(translationsDelta = 1, creditsUsedDelta = 2)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _scannerResult.value = UiState.Error(aiService.friendlyErrorMessage(e))
            }
        }
    }

    fun translatePickedDocumentText(documentText: String, fileName: String) {
        if (!appConfig.value.cameraScannerEnabled) {
            _scannerResult.value = UiState.Error("File scanner is currently disabled by Admin.")
            return
        }
        val cleaned = documentText.trim().take(1800)
        if (cleaned.isEmpty()) {
            _scannerResult.value = UiState.Error("The selected file had no readable text.")
            return
        }
        viewModelScope.launch {
            _scannerResult.value = UiState.Loading
            try {
                val target = _scannerTargetLang.value.displayName
                val useCache = appConfig.value.responseCachingEnabled
                val cached = if (useCache) responseCache.getTranslation("Auto", target, cleaned) else null
                val result = if (cached != null) {
                    cached
                } else {
                    if (!checkAndConsumeCredits(2)) {
                        _scannerResult.value = UiState.Idle
                        return@launch
                    }
                    aiService.translate(cleaned, "Auto-Detect ($fileName)", target, useCache)
                }
                _scannerResult.value = UiState.Success(result)
                repository.saveTranslation(
                    sourceText = cleaned.take(500),
                    translatedText = result.translatedText,
                    sourceLang = result.detectedSource,
                    targetLang = target,
                    pronunciation = result.pronunciation,
                    speakerLabel = fileName.take(35),
                    mode = "FILE",
                    fromCache = result.fromCache
                )
                repository.recordDailyActivity(
                    translationsDelta = 1,
                    cacheHitsDelta = if (result.fromCache) 1 else 0,
                    creditsUsedDelta = if (result.fromCache) 0 else 2
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _scannerResult.value = UiState.Error(aiService.friendlyErrorMessage(e))
            }
        }
    }

    // --- 10 AI STUDIO TOOLS ---

    fun selectAiTool(tool: AiToolType) {
        _selectedAiTool.value = tool
        _aiToolTextState.value = UiState.Idle
        _flashcardsState.value = UiState.Idle
        _quizState.value = UiState.Idle
    }

    fun setAiToolTargetLang(lang: LanguageOption) {
        _aiToolTargetLang.value = lang
    }

    fun setAiToolExtraOption(opt: String) {
        _aiToolExtraOption.value = opt
    }

    fun runSelectedAiTool(input: String) {
        val tool = _selectedAiTool.value
        val enabledList = appConfig.value.enabledAiTools
        if (enabledList.isNotEmpty() && tool.id !in enabledList) {
            _statusBanner.value = "${tool.title} is currently disabled by Admin."
            return
        }

        val targetLang = _aiToolTargetLang.value.displayName
        val useCache = appConfig.value.responseCachingEnabled
        val extra = _aiToolExtraOption.value

        when (tool) {
            AiToolType.SMART_FLASHCARDS -> {
                viewModelScope.launch {
                    _flashcardsState.value = UiState.Loading
                    try {
                        val hasCached = useCache && responseCache.getToolResponse(tool.id, targetLang, input) != null
                        if (!hasCached && !checkAndConsumeCredits(tool.creditCost)) {
                            _flashcardsState.value = UiState.Idle
                            return@launch
                        }
                        val (cards, fromCache) = aiService.generateFlashcards(input, targetLang, useCache)
                        _flashcardsState.value = UiState.Success(cards to fromCache)
                        repository.recordDailyActivity(
                            aiToolsDelta = 1,
                            cacheHitsDelta = if (fromCache) 1 else 0,
                            creditsUsedDelta = if (fromCache) 0 else tool.creditCost
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        _flashcardsState.value = UiState.Error(aiService.friendlyErrorMessage(e))
                    }
                }
            }

            AiToolType.AI_QUIZ_MAKER -> {
                viewModelScope.launch {
                    _quizState.value = UiState.Loading
                    try {
                        val hasCached = useCache && responseCache.getToolResponse(tool.id, targetLang, input) != null
                        if (!hasCached && !checkAndConsumeCredits(tool.creditCost)) {
                            _quizState.value = UiState.Idle
                            return@launch
                        }
                        val (questions, fromCache) = aiService.generateQuiz(input, targetLang, useCache)
                        _quizState.value = UiState.Success(questions to fromCache)
                        repository.recordDailyActivity(
                            aiToolsDelta = 1,
                            cacheHitsDelta = if (fromCache) 1 else 0,
                            creditsUsedDelta = if (fromCache) 0 else tool.creditCost
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        _quizState.value = UiState.Error(aiService.friendlyErrorMessage(e))
                    }
                }
            }

            else -> {
                viewModelScope.launch {
                    _aiToolTextState.value = UiState.Loading
                    try {
                        val hasCached = useCache && responseCache.getToolResponse(tool.id, targetLang, input, extra) != null
                        if (!hasCached && !checkAndConsumeCredits(tool.creditCost)) {
                            _aiToolTextState.value = UiState.Idle
                            return@launch
                        }
                        val (resultText, fromCache) = aiService.runTextAiToolStream(
                            tool = tool,
                            input = input,
                            targetLang = targetLang,
                            extraOption = extra,
                            useCache = useCache
                        ) { partial ->
                            _aiToolTextState.value = UiState.Streaming(partial)
                        }
                        _aiToolTextState.value = UiState.Success(resultText to fromCache)
                        repository.recordDailyActivity(
                            aiToolsDelta = 1,
                            cacheHitsDelta = if (fromCache) 1 else 0,
                            creditsUsedDelta = if (fromCache) 0 else tool.creditCost
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        _aiToolTextState.value = UiState.Error(aiService.friendlyErrorMessage(e))
                    }
                }
            }
        }
    }

    // --- BUILT-IN PERSONAL AI LANGUAGE ASSISTANT ---

    fun setAssistantExplainLang(lang: LanguageOption) {
        _assistantExplainLang.value = lang
    }

    fun askAiAssistant(question: String) {
        val cleaned = question.trim()
        if (cleaned.isEmpty()) return
        if (!appConfig.value.aiAssistantEnabled) {
            _statusBanner.value = "AI Language Assistant is currently disabled by Admin."
            return
        }

        val userMsg = AssistantMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = cleaned,
            timestampLabel = nowTimeLabel()
        )
        val historyBefore = _assistantMessages.value
        _assistantMessages.value = historyBefore + userMsg

        viewModelScope.launch {
            _assistantStreamingState.value = UiState.Loading
            try {
                if (!checkAndConsumeCredits(1)) {
                    _assistantStreamingState.value = UiState.Idle
                    return@launch
                }
                val reply = aiService.chatAssistantStream(
                    history = historyBefore,
                    userQuestion = cleaned,
                    preferredExplainLang = _assistantExplainLang.value.displayName
                ) { partial ->
                    _assistantStreamingState.value = UiState.Streaming(partial)
                }
                val aiMsg = AssistantMessage(
                    id = UUID.randomUUID().toString(),
                    isUser = false,
                    text = reply,
                    timestampLabel = nowTimeLabel()
                )
                _assistantMessages.value = _assistantMessages.value + aiMsg
                _assistantStreamingState.value = UiState.Success(Unit)
                repository.recordDailyActivity(aiToolsDelta = 1, creditsUsedDelta = 1)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _assistantStreamingState.value = UiState.Error(aiService.friendlyErrorMessage(e))
            }
        }
    }

    // --- DAILY TRAFFIC REPORT COMPUTATION ---

    fun buildDailyTrafficRows(): List<TrafficReportRow> {
        val todayKey = repository.todayDateKey()
        val yesterdayKey = repository.yesterdayDateKey()
        val rows = mutableListOf<TrafficReportRow>()

        // 1. User's own LinguaSync live stats
        val stats = userDailyStats.value
        val todayUser = stats.firstOrNull { it.dateKey == todayKey }
        val prevUser = stats.firstOrNull { it.dateKey == yesterdayKey }
        rows.add(
            buildTrafficRow(
                appName = "LinguaSync (Your Activity)",
                dateKey = todayKey,
                currentViews = todayUser?.viewsCount,
                prevViews = prevUser?.viewsCount,
                translationsCount = todayUser?.translationsCount ?: 0,
                aiRequestsCount = todayUser?.aiToolsCount ?: 0
            )
        )

        // 2. Admin tracked apps from Firestore analytics_daily (includes 0-view apps & missing data explicitly)
        if (isAdmin) {
            adminTrafficReports.value.forEach { rep ->
                val cur: Int? = if (rep.viewsUnavailable) null else rep.dailyViews
                val prev: Int? = if (rep.previousDayViews < 0) null else rep.previousDayViews
                rows.add(
                    buildTrafficRow(
                        appName = rep.appName,
                        dateKey = rep.dateKey,
                        currentViews = cur,
                        prevViews = prev,
                        translationsCount = rep.translationsCount,
                        aiRequestsCount = rep.aiRequestsCount
                    )
                )
            }
        }
        return rows
    }

    private fun buildTrafficRow(
        appName: String,
        dateKey: String,
        currentViews: Int?,
        prevViews: Int?,
        translationsCount: Int,
        aiRequestsCount: Int
    ): TrafficReportRow {
        val pctDisplay = when {
            currentViews == null -> "View data unavailable"
            prevViews == null -> "Prev day unavailable ($currentViews views today)"
            prevViews == 0 -> "N/A (prev day 0; raw: 0 → $currentViews)"
            else -> {
                val pct = ((currentViews - prevViews).toDouble() / prevViews.toDouble()) * 100.0
                val sign = if (pct >= 0) "+" else ""
                String.format(Locale.US, "%s%.1f%% (%d → %d)", sign, pct, prevViews, currentViews)
            }
        }
        return TrafficReportRow(
            appName = appName,
            dateKey = dateKey,
            dailyViews = currentViews,
            previousDayViews = prevViews,
            percentChangeDisplay = pctDisplay,
            translationsCount = translationsCount,
            aiRequestsCount = aiRequestsCount
        )
    }

    // --- ADMIN ACTIONS (LOCKED TO karunyathool28@gmail.com) ---

    fun adminSaveAppConfig(updated: AppConfig) {
        if (!isAdmin) {
            _statusBanner.value = "Admin control is restricted exclusively to ${AdminPolicy.ADMIN_EMAIL}."
            return
        }
        viewModelScope.launch {
            repository.saveAppConfig(updated)
                .onSuccess { _statusBanner.value = "Admin configuration saved and synced live!" }
                .onFailure { e -> _statusBanner.value = e.localizedMessage ?: "Failed to save admin config." }
        }
    }

    fun adminAddCustomLanguage(name: String, subtype: String, region: String) {
        if (!isAdmin || name.isBlank()) return
        val entry = "${name.trim()}|${subtype.trim()}|${region.trim().ifBlank { "Popular" }}"
        val cur = appConfig.value
        val next = (cur.customLanguages + entry).distinct()
        adminSaveAppConfig(cur.copy(customLanguages = next))
    }

    fun adminRemoveCustomLanguage(entry: String) {
        if (!isAdmin) return
        val cur = appConfig.value
        adminSaveAppConfig(cur.copy(customLanguages = cur.customLanguages.filterNot { it == entry }))
    }

    fun adminAddCustomUpdateFlag(key: String, label: String, enabled: Boolean = true) {
        if (!isAdmin || key.isBlank() || label.isBlank()) return
        val sanitizedKey = key.trim().lowercase().replace(Regex("[^a-z0-9_]+"), "_")
        val encoded = CustomUpdateFlag(sanitizedKey, label.trim(), enabled).encode()
        val cur = appConfig.value
        val filtered = cur.customUpdateFlags.filterNot { it.startsWith("$sanitizedKey|") }
        adminSaveAppConfig(cur.copy(customUpdateFlags = filtered + encoded))
    }

    fun adminToggleCustomUpdateFlag(flag: CustomUpdateFlag) {
        if (!isAdmin) return
        val cur = appConfig.value
        val updated = cur.customUpdateFlags.map { raw ->
            val decoded = CustomUpdateFlag.decode(raw)
            if (decoded?.key == flag.key) flag.copy(enabled = !flag.enabled).encode() else raw
        }
        adminSaveAppConfig(cur.copy(customUpdateFlags = updated))
    }

    fun adminDeleteCustomUpdateFlag(key: String) {
        if (!isAdmin) return
        val cur = appConfig.value
        adminSaveAppConfig(cur.copy(customUpdateFlags = cur.customUpdateFlags.filterNot { it.startsWith("$key|") }))
    }

    fun adminLogDailyTrafficEntry(
        appName: String,
        dailyViews: Int,
        previousDayViews: Int,
        viewsUnavailable: Boolean
    ) {
        if (!isAdmin || appName.isBlank()) return
        viewModelScope.launch {
            val report = DailyTrafficReport(
                appName = appName.trim(),
                dateKey = repository.todayDateKey(),
                dailyViews = dailyViews.coerceAtLeast(0),
                previousDayViews = previousDayViews.coerceAtLeast(-1),
                viewsUnavailable = viewsUnavailable,
                activeSessions = if (viewsUnavailable) 0 else (dailyViews / 2).coerceAtLeast(0),
                translationsCount = userDailyStats.value.firstOrNull()?.translationsCount ?: 0,
                aiRequestsCount = userDailyStats.value.firstOrNull()?.aiToolsCount ?: 0
            )
            repository.saveAdminTrafficReport(report)
                .onSuccess { _statusBanner.value = "Daily traffic entry saved for $appName." }
                .onFailure { e -> _statusBanner.value = e.localizedMessage ?: "Failed to save report." }
        }
    }

    fun adminUpdateUserPlan(uid: String, tier: String, dailyLimit: Int, credits: Int) {
        if (!isAdmin) return
        viewModelScope.launch {
            repository.adminUpdateUserPlan(uid, tier, dailyLimit, credits)
                .onSuccess { _statusBanner.value = "Updated user plan to $tier ($credits credits)." }
                .onFailure { e -> _statusBanner.value = e.localizedMessage ?: "Failed to update user." }
        }
    }

    private fun nowTimeLabel(): String {
        return SimpleDateFormat("HH:mm", Locale.US).format(Date())
    }

    override fun onCleared() {
        super.onCleared()
        audioManager.release()
    }
}
