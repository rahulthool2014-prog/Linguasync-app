package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AdminPolicy
import com.example.data.model.AiToolType
import com.example.data.model.CustomUpdateFlag
import com.example.viewmodel.LinguaViewModel

@Composable
fun AdminControlScreen(
    viewModel: LinguaViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    if (!viewModel.isAdmin) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Access Denied", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.error)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Admin Control is strictly locked to ${AdminPolicy.ADMIN_EMAIL} only.",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = onBack) { Text("Return") }
        }
        return
    }

    val liveConfig by viewModel.appConfig.collectAsStateWithLifecycle()
    val allUsers by viewModel.adminUsersList.collectAsStateWithLifecycle()

    var draft by remember(liveConfig) { mutableStateOf(liveConfig) }
    var freeCreditsInput by remember(liveConfig.freeDailyCredits) { mutableStateOf(liveConfig.freeDailyCredits.toString()) }
    var autoStopInput by remember(liveConfig.autoStopDefaultSeconds) { mutableStateOf(liveConfig.autoStopDefaultSeconds.toString()) }

    // New Language fields
    var newLangName by remember { mutableStateOf("") }
    var newLangSubtype by remember { mutableStateOf("") }
    var newLangRegion by remember { mutableStateOf("Buddhist & Ancient") }

    // Dynamic Future Update Flag fields (controls BOTH old & any new updates)
    var newFlagKey by remember { mutableStateOf("") }
    var newFlagLabel by remember { mutableStateOf("") }

    // Daily Traffic Report entry logger
    var reportAppName by remember { mutableStateOf("LinguaSync") }
    var reportTodayViews by remember { mutableStateOf("0") }
    var reportPrevViews by remember { mutableStateOf("0") }
    var reportUnavailable by remember { mutableStateOf(false) }

    val decodedUpdateFlags = remember(liveConfig.customUpdateFlags) {
        liveConfig.customUpdateFlags.mapNotNull { CustomUpdateFlag.decode(it) }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(vertical = 10.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Icon(
                    Icons.Filled.AdminPanelSettings,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Admin Control Center", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = AdminPolicy.ADMIN_EMAIL,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // 1. Core Feature Switches (All Old & New Core Modules)
        item {
            AdminSectionCard(title = "Core Feature & Policy Controls") {
                AdminToggleRow("Live 2 & 3-Person Translator", draft.liveTranslationEnabled) {
                    draft = draft.copy(liveTranslationEnabled = it)
                }
                AdminToggleRow("Multi-Device Sync Rooms (Auto-Mirror)", draft.multiDeviceRoomsEnabled) {
                    draft = draft.copy(multiDeviceRoomsEnabled = it)
                }
                AdminToggleRow("Bluetooth Earbuds & Mic Routing", draft.bluetoothAudioEnabled) {
                    draft = draft.copy(bluetoothAudioEnabled = it)
                }
                AdminToggleRow("Camera & File Scanner", draft.cameraScannerEnabled) {
                    draft = draft.copy(cameraScannerEnabled = it)
                }
                AdminToggleRow("Personal AI Language Tutor", draft.aiAssistantEnabled) {
                    draft = draft.copy(aiAssistantEnabled = it)
                }
                AdminToggleRow("Smart AI Response Caching", draft.responseCachingEnabled) {
                    draft = draft.copy(responseCachingEnabled = it)
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = freeCreditsInput,
                        onValueChange = { freeCreditsInput = it.filter { c -> c.isDigit() }.take(3) },
                        label = { Text("Free Daily Credits") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = autoStopInput,
                        onValueChange = { autoStopInput = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text("Default Mic Auto-Stop (s)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = draft.announcementBanner,
                    onValueChange = { draft = draft.copy(announcementBanner = it.take(300)) },
                    label = { Text("Global Announcement Banner (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 2. Individual Controls for ALL 10 New AI Tools
        item {
            AdminSectionCard(title = "10 Next-Gen AI Tools Management") {
                Text(
                    text = "Enable or disable any individual AI tool live across all users.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                AiToolType.entries.forEach { tool ->
                    val enabled = tool.id in draft.enabledAiTools
                    AdminToggleRow(tool.title, enabled) { checked ->
                        val next = if (checked) {
                            (draft.enabledAiTools + tool.id).distinct()
                        } else {
                            draft.enabledAiTools.filterNot { it == tool.id }
                        }
                        draft = draft.copy(enabledAiTools = next)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        val credits = freeCreditsInput.toIntOrNull()?.coerceIn(1, 500) ?: 25
                        val autoStop = autoStopInput.toIntOrNull()?.coerceIn(2, 15) ?: 5
                        viewModel.adminSaveAppConfig(
                            draft.copy(
                                freeDailyCredits = credits,
                                autoStopDefaultSeconds = autoStop
                            )
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("admin_save_config_button")
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Save & Publish Live Controls")
                }
            }
        }

        // 3. Dynamic New-Update Feature Registry (Add / Toggle / Delete ANY New Update!)
        item {
            AdminSectionCard(title = "Dynamic Updates Manager (Add / Toggle / Delete)") {
                Text(
                    text = "Full admin control over every new feature update—toggle or delete existing update switches, or register new ones live.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))

                decodedUpdateFlags.forEach { flag ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(flag.label, style = MaterialTheme.typography.titleSmall)
                            Text(flag.key, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = flag.enabled,
                            onCheckedChange = { viewModel.adminToggleCustomUpdateFlag(flag) }
                        )
                        IconButton(onClick = { viewModel.adminDeleteCustomUpdateFlag(flag.key) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete update flag", modifier = Modifier.size(18.dp))
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newFlagKey,
                        onValueChange = { newFlagKey = it },
                        label = { Text("Flag Key") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = newFlagLabel,
                        onValueChange = { newFlagLabel = it },
                        label = { Text("Feature Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        viewModel.adminAddCustomUpdateFlag(newFlagKey, newFlagLabel, true)
                        newFlagKey = ""
                        newFlagLabel = ""
                    },
                    enabled = newFlagKey.isNotBlank() && newFlagLabel.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_add_update_flag_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add New Update Control")
                }
            }
        }

        // 4. Dynamic Language & Script Manager (Add / Delete Languages)
        item {
            AdminSectionCard(title = "Language & Script Manager (Pali + Custom)") {
                Text(
                    text = "Pali (Devanagari, IAST Roman, Sinhala, Myanmar & Thai scripts) is built-in. Add or delete extra custom languages below:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                liveConfig.customLanguages.forEach { entry ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(entry.replace("|", " · "), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        IconButton(onClick = { viewModel.adminRemoveCustomLanguage(entry) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remove custom language", modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newLangName,
                        onValueChange = { newLangName = it },
                        label = { Text("Language Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = newLangSubtype,
                        onValueChange = { newLangSubtype = it },
                        label = { Text("Subtype / Script") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        viewModel.adminAddCustomLanguage(newLangName, newLangSubtype, newLangRegion)
                        newLangName = ""
                        newLangSubtype = ""
                    },
                    enabled = newLangName.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Language to All Users")
                }
            }
        }

        // 5. Daily App Traffic Report Logger
        item {
            AdminSectionCard(title = "Log Daily Traffic Report Entry") {
                OutlinedTextField(
                    value = reportAppName,
                    onValueChange = { reportAppName = it },
                    label = { Text("App Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = reportTodayViews,
                        onValueChange = { reportTodayViews = it.filter { c -> c.isDigit() } },
                        label = { Text("Today Views") },
                        enabled = !reportUnavailable,
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = reportPrevViews,
                        onValueChange = { reportPrevViews = it.filter { c -> c.isDigit() || c == '-' } },
                        label = { Text("Prev Day (-1=N/A)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = reportUnavailable, onCheckedChange = { reportUnavailable = it })
                    Text("Mark today's view data as unavailable", style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = {
                        viewModel.adminLogDailyTrafficEntry(
                            appName = reportAppName,
                            dailyViews = reportTodayViews.toIntOrNull() ?: 0,
                            previousDayViews = reportPrevViews.toIntOrNull() ?: -1,
                            viewsUnavailable = reportUnavailable
                        )
                    },
                    enabled = reportAppName.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save Daily Report Row")
                }
            }
        }

        // 6. User Subscription & Credit Tier Manager
        if (allUsers.isNotEmpty()) {
            item {
                AdminSectionCard(title = "User Plans & Credit Subscriptions (${allUsers.size})") {
                    allUsers.forEach { u ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(u.displayName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${u.email} · ${u.planTier} (${u.creditsRemaining} cr)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            val nextTier = if (u.planTier == "FREE") "PRO" else "FREE"
                            val nextCredits = if (nextTier == "PRO") 500 else draft.freeDailyCredits
                            OutlinedButton(
                                onClick = {
                                    viewModel.adminUpdateUserPlan(
                                        uid = u.userId.ifBlank { u.id },
                                        tier = nextTier,
                                        dailyLimit = nextCredits,
                                        credits = nextCredits
                                    )
                                }
                            ) {
                                Text(if (u.planTier == "FREE") "Grant PRO" else "Set FREE")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun AdminToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
