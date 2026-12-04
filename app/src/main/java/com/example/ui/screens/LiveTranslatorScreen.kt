package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.LanguageCatalog
import com.example.data.model.UiState
import com.example.ui.components.FeaturePausedBanner
import com.example.ui.components.LanguagePickerSheet
import com.example.viewmodel.LinguaViewModel
import com.example.viewmodel.LiveTurnBubble

@Composable
fun LiveTranslatorScreen(
    viewModel: LinguaViewModel,
    onAskAssistant: (String) -> Unit
) {
    val context = LocalContext.current
    val appConfig by viewModel.appConfig.collectAsStateWithLifecycle()
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val speakerCount by viewModel.speakerCount.collectAsStateWithLifecycle()
    val speakerLanguages by viewModel.speakerLanguages.collectAsStateWithLifecycle()
    val liveTurns by viewModel.liveTurns.collectAsStateWithLifecycle()
    val liveState by viewModel.liveTranslateState.collectAsStateWithLifecycle()

    val isListening by viewModel.audioManager.isListening.collectAsStateWithLifecycle()
    val activeSpeaker by viewModel.audioManager.activeSpeakerIndex.collectAsStateWithLifecycle()
    val partialText by viewModel.audioManager.partialTranscript.collectAsStateWithLifecycle()
    val countdownSec by viewModel.audioManager.silenceCountdownSec.collectAsStateWithLifecycle()
    val speechError by viewModel.audioManager.speechError.collectAsStateWithLifecycle()

    var pickingSpeakerIndex by remember { mutableStateOf<Int?>(null) }
    var typedInput by remember { mutableStateOf("") }
    var typingSpeakerIndex by remember { mutableIntStateOf(0) }
    var pendingVoiceSpeaker by remember { mutableStateOf<Int?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val idx = pendingVoiceSpeaker
        pendingVoiceSpeaker = null
        if (granted && idx != null) {
            viewModel.startSpeakerVoiceCapture(idx)
        }
    }

    fun triggerMic(speakerIndex: Int) {
        if (isListening && activeSpeaker == speakerIndex) {
            viewModel.stopVoiceCapture()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.startSpeakerVoiceCapture(speakerIndex)
        } else {
            pendingVoiceSpeaker = speakerIndex
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    if (!appConfig.liveTranslationEnabled) {
        FeaturePausedBanner("Live Multi-Speaker Translator")
        return
    }

    val autoStopSec = profile?.autoStopSeconds ?: appConfig.autoStopDefaultSeconds

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        // Announcement Banner from Admin if set
        if (appConfig.announcementBanner.isNotBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            ) {
                Text(
                    text = appConfig.announcementBanner,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Mode Switcher: 2-Person vs 3-Person on One Device + Auto-Stop Pill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            FilterChip(
                selected = speakerCount == 2,
                onClick = { viewModel.setSpeakerCount(2) },
                leadingIcon = { Icon(Icons.Filled.Group, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("2 People") },
                modifier = Modifier.testTag("mode_2_people_chip")
            )
            FilterChip(
                selected = speakerCount == 3,
                onClick = { viewModel.setSpeakerCount(3) },
                leadingIcon = { Icon(Icons.Filled.Groups, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("3 People") },
                modifier = Modifier.testTag("mode_3_people_chip")
            )
            Spacer(modifier = Modifier.weight(1f))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Icon(
                        Icons.Filled.Timer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isListening && countdownSec != null) "Stop in ${countdownSec}s" else "${autoStopSec}s auto-stop",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isListening) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Speaker Cards Row (2 or 3 simultaneous speakers!)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            val count = speakerCount
            for (i in 0 until count) {
                val lang = speakerLanguages[i]
                val speakingNow = isListening && activeSpeaker == i
                val isSelectedForType = typingSpeakerIndex == i
                SpeakerMicCard(
                    speakerNumber = i + 1,
                    langDisplay = lang.name,
                    langSubtype = lang.subtype.ifBlank { lang.nativeScript },
                    isListening = speakingNow,
                    isSelected = isSelectedForType,
                    onPickLanguage = { pickingSpeakerIndex = i },
                    onMicClick = {
                        typingSpeakerIndex = i
                        triggerMic(i)
                    },
                    onCardSelect = { typingSpeakerIndex = i },
                    modifier = Modifier.weight(1f)
                )
                if (count == 2 && i == 0) {
                    IconButton(
                        onClick = { viewModel.swapFirstTwoLanguages() },
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("swap_languages_button")
                    ) {
                        Icon(
                            Icons.Filled.SwapHoriz,
                            contentDescription = "Swap Speaker 1 and Speaker 2 languages",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Live Partial Transcript / Countdown Bar (Zero-duplicate preview)
        AnimatedVisibility(visible = isListening || partialText.isNotBlank() || speechError != null || liveState is UiState.Loading || liveState is UiState.Error) {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                if (isListening) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Listening to Speaker ${(activeSpeaker ?: 0) + 1} · Auto-stops after ${countdownSec ?: autoStopSec}s silence",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = partialText.ifBlank { "Speak naturally... translation triggers once you finish." },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            IconButton(onClick = { viewModel.stopVoiceCapture() }) {
                                Icon(Icons.Filled.Stop, contentDescription = "Stop listening")
                            }
                        }
                    }
                }

                if (liveState is UiState.Loading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 6.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Translating with Gemini neural engine...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                val errMsg = (liveState as? UiState.Error)?.message ?: speechError
                if (errMsg != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = errMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { viewModel.audioManager.clearSpeechError() }) {
                                Text("OK")
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Quick Type Input Row (works great alongside live voice or on silent devices)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            val activeLang = speakerLanguages[typingSpeakerIndex.coerceIn(0, speakerCount - 1)]
            OutlinedTextField(
                value = typedInput,
                onValueChange = { typedInput = it },
                placeholder = {
                    Text(
                        "Type as Speaker ${typingSpeakerIndex + 1} (${activeLang.name})...",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("live_text_input")
            )
            FilledIconButton(
                onClick = {
                    if (typedInput.isNotBlank()) {
                        val toSend = typedInput
                        typedInput = ""
                        viewModel.translateForSpeaker(typingSpeakerIndex.coerceIn(0, speakerCount - 1), toSend)
                    }
                },
                enabled = typedInput.isNotBlank() && liveState !is UiState.Loading,
                modifier = Modifier
                    .size(52.dp)
                    .testTag("live_translate_send_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Translate text")
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Header for Live Conversation Stream
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Live Conversation",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            if (liveTurns.isNotEmpty()) {
                TextButton(onClick = { viewModel.clearLiveSession() }) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Clear")
                }
            }
        }

        if (liveTurns.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Tap any Speaker Mic or type below",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Supports 2 or 3 speakers simultaneously, instant Pali Buddhist script translation, and 5-second automatic mic pause.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(liveTurns, key = { it.id }) { turn ->
                    LiveTurnCard(
                        turn = turn,
                        onSpeak = { text, langName ->
                            val opt = LanguageCatalog.findByDisplayName(langName, appConfig.customLanguages)
                            viewModel.audioManager.speak(text, opt.bcp47)
                        },
                        onExplain = { prompt -> onAskAssistant(prompt) }
                    )
                }
            }
        }
    }

    pickingSpeakerIndex?.let { idx ->
        LanguagePickerSheet(
            title = "Select Speaker ${idx + 1} Language",
            selectedDisplayName = speakerLanguages[idx].displayName,
            customLanguages = appConfig.customLanguages,
            onSelect = { viewModel.setSpeakerLanguage(idx, it) },
            onDismiss = { pickingSpeakerIndex = null }
        )
    }
}

@Composable
private fun SpeakerMicCard(
    speakerNumber: Int,
    langDisplay: String,
    langSubtype: String,
    isListening: Boolean,
    isSelected: Boolean,
    onPickLanguage: () -> Unit,
    onMicClick: () -> Unit,
    onCardSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = when {
        isListening -> MaterialTheme.colorScheme.primary
        isSelected -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Card(
        onClick = onCardSelect,
        colors = CardDefaults.cardColors(
            containerColor = if (isListening) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        ),
        border = BorderStroke(if (isListening || isSelected) 1.5.dp else 1.dp, borderColor),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            Text(
                text = "SPEAKER $speakerNumber",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onPickLanguage)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .testTag("speaker_${speakerNumber}_lang_picker")
            ) {
                Text(
                    text = langDisplay,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = "Choose language",
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = langSubtype,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(8.dp))
            FilledIconButton(
                onClick = onMicClick,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    contentColor = if (isListening) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("speaker_${speakerNumber}_mic_button")
            ) {
                Icon(
                    imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                    contentDescription = if (isListening) "Stop Speaker $speakerNumber mic" else "Speak as Speaker $speakerNumber"
                )
            }
        }
    }
}

@Composable
private fun LiveTurnCard(
    turn: LiveTurnBubble,
    onSpeak: (String, String) -> Unit,
    onExplain: (String) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "${turn.speakerLabel} · ${turn.sourceLang}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = turn.timestamp,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = turn.sourceText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))

            turn.translations.forEach { (targetLang, out) ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = targetLang,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            if (out.fromCache) {
                                Surface(
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "CACHED · 0 CR",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = out.translatedText,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (out.pronunciation.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Pronunciation: ${out.pronunciation}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (out.culturalNote.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = out.culturalNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = { onSpeak(out.translatedText, targetLang) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Listen")
                            }
                            TextButton(
                                onClick = {
                                    onExplain(
                                        "Please explain this translation clearly word-by-word:\n" +
                                            "Original (${turn.sourceLang}): \"${turn.sourceText}\"\n" +
                                            "Translated ($targetLang): \"${out.translatedText}\""
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Ask AI Tutor")
                            }
                        }
                    }
                }
            }
        }
    }
}
