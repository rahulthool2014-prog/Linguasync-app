package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.model.TranslationRoom
import com.example.data.model.UiState
import com.example.ui.components.FeaturePausedBanner
import com.example.ui.components.LanguagePickerSheet
import com.example.viewmodel.LinguaViewModel

@Composable
fun RoomsScreen(
    viewModel: LinguaViewModel,
    currentUserId: String
) {
    val appConfig by viewModel.appConfig.collectAsStateWithLifecycle()
    val activeRoom by viewModel.activeRoom.collectAsStateWithLifecycle()
    val myRooms by viewModel.myRooms.collectAsStateWithLifecycle()
    val roomMessages by viewModel.roomMessages.collectAsStateWithLifecycle()
    val roomBusyState by viewModel.roomBusyState.collectAsStateWithLifecycle()

    if (!appConfig.multiDeviceRoomsEnabled) {
        FeaturePausedBanner("Multi-Device Connect Rooms")
        return
    }

    if (activeRoom != null) {
        BackHandler { viewModel.leaveRoomView() }
        ActiveRoomConversationView(
            viewModel = viewModel,
            room = activeRoom!!,
            currentUserId = currentUserId,
            messages = roomMessages,
            busyState = roomBusyState,
            customLanguages = appConfig.customLanguages
        )
    } else {
        RoomsLobbyView(
            viewModel = viewModel,
            myRooms = myRooms,
            busyState = roomBusyState,
            customLanguages = appConfig.customLanguages
        )
    }
}

@Composable
private fun RoomsLobbyView(
    viewModel: LinguaViewModel,
    myRooms: List<TranslationRoom>,
    busyState: UiState<String>,
    customLanguages: List<String>
) {
    var joinCode by remember { mutableStateOf("") }
    var hostSource by remember { mutableStateOf(LanguageCatalog.findByDisplayName("English (US)")) }
    var hostTarget by remember { mutableStateOf(LanguageCatalog.findByDisplayName("Hindi (Standard)")) }
    var pickingField by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(vertical = 12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Devices,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Create Multi-Device Room", style = MaterialTheme.typography.titleLarge)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Auto-Mirror Sync: If you pick English → Hindi, the connected device automatically switches to Hindi → English.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        LanguageSelectorChip(
                            label = "Your Language",
                            value = hostSource.displayName,
                            onClick = { pickingField = "source" },
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Filled.SyncAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        LanguageSelectorChip(
                            label = "Partner Language",
                            value = hostTarget.displayName,
                            onClick = { pickingField = "target" },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = { viewModel.createNewRoom(hostSource, hostTarget) },
                        enabled = busyState !is UiState.Loading,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("create_room_button")
                    ) {
                        Icon(Icons.Filled.AddCircleOutline, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Start Live Sync Room")
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Join Another Device", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = joinCode,
                            onValueChange = { joinCode = it.uppercase().take(12) },
                            placeholder = { Text("Enter 6-char code (e.g. SYN482)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("join_room_code_input")
                        )
                        Button(
                            onClick = { viewModel.joinExistingRoom(joinCode) },
                            enabled = joinCode.length >= 4 && busyState !is UiState.Loading,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("join_room_button")
                        ) {
                            Icon(Icons.Filled.Login, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Join")
                        }
                    }
                }
            }
        }

        if (busyState is UiState.Loading || busyState is UiState.Error) {
            item {
                if (busyState is UiState.Loading) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Connecting room...", style = MaterialTheme.typography.bodySmall)
                    }
                } else if (busyState is UiState.Error) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = busyState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        if (myRooms.isNotEmpty()) {
            item {
                Text("Your Recent Rooms", style = MaterialTheme.typography.titleMedium)
            }
            items(myRooms, key = { it.roomCode }) { room ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.attachToRoom(room.roomCode) }
                        .testTag("recent_room_${room.roomCode}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Room ${room.roomCode}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${room.hostSourceLang} ⇄ ${room.hostTargetLang} · ${room.status}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { viewModel.attachToRoom(room.roomCode) }) {
                            Text("Open")
                        }
                    }
                }
            }
        }
    }

    pickingField?.let { which ->
        LanguagePickerSheet(
            title = if (which == "source") "Choose Your Speaking Language" else "Choose Partner Language",
            selectedDisplayName = if (which == "source") hostSource.displayName else hostTarget.displayName,
            customLanguages = customLanguages,
            onSelect = { opt ->
                if (which == "source") hostSource = opt else hostTarget = opt
            },
            onDismiss = { pickingField = null }
        )
    }
}

@Composable
private fun ActiveRoomConversationView(
    viewModel: LinguaViewModel,
    room: TranslationRoom,
    currentUserId: String,
    messages: List<com.example.data.model.RoomMessage>,
    busyState: UiState<String>,
    customLanguages: List<String>
) {
    val context = LocalContext.current
    val isHost = room.hostUid == currentUserId
    val (mySource, myTarget) = viewModel.myRoomLanguagePair(room)
    val isListening by viewModel.audioManager.isListening.collectAsStateWithLifecycle()
    val countdownSec by viewModel.audioManager.silenceCountdownSec.collectAsStateWithLifecycle()
    val partialText by viewModel.audioManager.partialTranscript.collectAsStateWithLifecycle()

    var inputText by remember { mutableStateOf("") }
    var pickingField by remember { mutableStateOf<String?>(null) }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.startRoomVoiceCapture()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        // Room Header with Code + Copy + Close
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(onClick = { viewModel.leaveRoomView() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to rooms")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Room ${room.roomCode}",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (room.guestUid.isBlank()) {
                                "Waiting for partner device to join..."
                            } else {
                                "Connected: ${room.hostName} & ${room.guestName}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText("Room Code", room.roomCode))
                        },
                        modifier = Modifier.testTag("copy_room_code_button")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy room code")
                    }
                    if (isHost && room.status != "CLOSED") {
                        TextButton(onClick = { viewModel.closeActiveRoom() }) {
                            Text("End")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Auto-Mirror Language Controls (Searchable!)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LanguageSelectorChip(
                        label = "You Speak",
                        value = mySource,
                        onClick = { pickingField = "source" },
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.Filled.SyncAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    LanguageSelectorChip(
                        label = "Translate To",
                        value = myTarget,
                        onClick = { pickingField = "target" },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (room.autoMirrorEnabled) {
                            "Auto-Mirror ON · Partner auto-set to $myTarget → $mySource"
                        } else {
                            "Auto-Mirror OFF"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = room.autoMirrorEnabled,
                        onCheckedChange = { enabled ->
                            viewModel.updateMyRoomLanguages(mySource, myTarget, enabled)
                        }
                    )
                }
            }
        }

        if (isListening) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Listening (${countdownSec ?: 5}s auto-stop): ${partialText.ifBlank { "Speak now..." }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        if (busyState is UiState.Error) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = busyState.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Live Room Messages
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 10.dp)
        ) {
            items(messages, key = { it.id.ifBlank { it.hashCode().toString() } }) { msg ->
                val isMine = msg.senderUid == currentUserId
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isMine) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "${msg.senderName} · ${msg.sourceLang} → ${msg.targetLang}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(msg.originalText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(msg.translatedText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (!msg.pronunciation.isNullOrBlank()) {
                            Text(
                                text = "Pronunciation: ${msg.pronunciation}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row {
                            TextButton(
                                onClick = {
                                    val opt = LanguageCatalog.findByDisplayName(msg.targetLang, customLanguages)
                                    viewModel.audioManager.speak(msg.translatedText, opt.bcp47)
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Speak")
                            }
                        }
                    }
                }
            }
        }

        // Input Bar (Mic + Text)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
        ) {
            FilledIconButton(
                onClick = {
                    if (isListening) {
                        viewModel.stopVoiceCapture()
                    } else {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) viewModel.startRoomVoiceCapture()
                        else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                ),
                modifier = Modifier
                    .size(50.dp)
                    .testTag("room_mic_button")
            ) {
                Icon(
                    imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                    contentDescription = "Speak in room"
                )
            }
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Speak or type in $mySource...") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("room_message_input")
            )
            FilledIconButton(
                onClick = {
                    if (inputText.isNotBlank()) {
                        val send = inputText
                        inputText = ""
                        viewModel.sendRoomSpokenOrTypedMessage(send)
                    }
                },
                enabled = inputText.isNotBlank() && busyState !is UiState.Loading,
                modifier = Modifier
                    .size(50.dp)
                    .testTag("room_send_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send translated room message")
            }
        }
    }

    pickingField?.let { which ->
        LanguagePickerSheet(
            title = if (which == "source") "Your Speaking Language (Auto-Mirrors)" else "Target Language (Auto-Mirrors)",
            selectedDisplayName = if (which == "source") mySource else myTarget,
            customLanguages = customLanguages,
            onSelect = { opt ->
                if (which == "source") {
                    viewModel.updateMyRoomLanguages(opt.displayName, myTarget, room.autoMirrorEnabled)
                } else {
                    viewModel.updateMyRoomLanguages(mySource, opt.displayName, room.autoMirrorEnabled)
                }
            },
            onDismiss = { pickingField = null }
        )
    }
}

@Composable
private fun LanguageSelectorChip(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
    }
}
