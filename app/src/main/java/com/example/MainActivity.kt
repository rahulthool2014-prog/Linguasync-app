package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.configureAppCheck
import com.example.core.signOutUser
import com.example.ui.components.BluetoothAudioSheet
import com.example.ui.components.LinguaHeaderBar
import com.example.ui.components.UpgradePlanDialog
import com.example.ui.screens.AdminControlScreen
import com.example.ui.screens.AiStudioScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.LiveTranslatorScreen
import com.example.ui.screens.ReportsAndAccountScreen
import com.example.ui.screens.RoomsScreen
import com.example.ui.theme.LinguaSyncTheme
import com.example.viewmodel.LinguaViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or Firebase ops
        configureAppCheck(this, intent)

        // STEP 2: Full edge-to-edge notch & navigation bar safe-area support
        enableEdgeToEdge()

        setContent {
            AppRoot()
        }
    }
}

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val mainTabs = listOf(
    NavTab("live", "Live", Icons.Filled.RecordVoiceOver, Icons.Outlined.RecordVoiceOver),
    NavTab("rooms", "Connect", Icons.Filled.Devices, Icons.Outlined.Devices),
    NavTab("ai_studio", "AI Studio", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    NavTab("reports", "Reports", Icons.Filled.Analytics, Icons.Outlined.Analytics)
)

@Composable
private fun AppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    if (currentUser == null) {
        LinguaSyncTheme(darkTheme = true) {
            Surface(modifier = Modifier.fillMaxSize()) {
                AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
            }
        }
    } else {
        val uid = currentUser!!.uid
        key(uid) {
            AuthenticatedLinguaApp(currentUserId = uid)
        }
    }
}

@Composable
private fun AuthenticatedLinguaApp(currentUserId: String) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: LinguaViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                LinguaViewModel(appContext = appContext, currentUserId = currentUserId)
            }
        }
    )

    val darkTheme by viewModel.darkTheme.collectAsStateWithLifecycle()
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val appConfig by viewModel.appConfig.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val showUpgrade by viewModel.showUpgradeDialog.collectAsStateWithLifecycle()
    val audioDevices by viewModel.audioManager.availableAudioDevices.collectAsStateWithLifecycle()
    val activeAudioName by viewModel.audioManager.selectedAudioDeviceName.collectAsStateWithLifecycle()

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var showAdminScreen by remember { mutableStateOf(false) }
    var showBluetoothSheet by remember { mutableStateOf(false) }
    var pendingAssistantPrompt by remember { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanner()
        }
    }

    LinguaSyncTheme(darkTheme = darkTheme) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                val subtitle = when {
                    showAdminScreen -> "Admin Control · Live Global Config"
                    selectedTabIndex == 0 -> "2–3 Person Live Translator · $activeAudioName"
                    selectedTabIndex == 1 -> "Multi-Device Rooms · Auto-Mirror Sync"
                    selectedTabIndex == 2 -> "10 AI Tools · Camera & File Scan · Tutor"
                    else -> "Daily Traffic Reports · Credits & Account"
                }
                LinguaHeaderBar(
                    title = "LinguaSync",
                    subtitle = subtitle,
                    profile = profile,
                    isAdmin = viewModel.isAdmin,
                    activeAudioName = activeAudioName,
                    onCreditsClick = { viewModel.showUpgradePrompt() },
                    onBluetoothClick = {
                        viewModel.audioManager.refreshAudioDevices()
                        showBluetoothSheet = true
                    }
                )
            },
            bottomBar = {
                if (!showAdminScreen) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        mainTabs.forEachIndexed { idx, tab ->
                            val selected = selectedTabIndex == idx
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTabIndex = idx },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("nav_tab_${tab.route}")
                            )
                        }
                    }
                }
            },
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        shape = RoundedCornerShape(14.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showAdminScreen) {
                    AdminControlScreen(
                        viewModel = viewModel,
                        onBack = { showAdminScreen = false }
                    )
                } else {
                    when (selectedTabIndex) {
                        0 -> LiveTranslatorScreen(
                            viewModel = viewModel,
                            onAskAssistant = { question ->
                                pendingAssistantPrompt = question
                                selectedTabIndex = 2
                            }
                        )
                        1 -> RoomsScreen(
                            viewModel = viewModel,
                            currentUserId = currentUserId
                        )
                        2 -> AiStudioScreen(
                            viewModel = viewModel,
                            initialSubTab = if (pendingAssistantPrompt != null) 2 else 0,
                            prefillAssistantQuestion = pendingAssistantPrompt,
                            onConsumedPrefill = { pendingAssistantPrompt = null }
                        )
                        else -> ReportsAndAccountScreen(
                            viewModel = viewModel,
                            onOpenAdminPanel = { showAdminScreen = true },
                            onSignOut = {
                                viewModel.leaveRoomView()
                                signOutUser(credentialManager, scope)
                            }
                        )
                    }
                }
            }
        }

        if (showBluetoothSheet) {
            BluetoothAudioSheet(
                devices = audioDevices,
                selectedName = activeAudioName,
                autoStopSeconds = profile?.autoStopSeconds ?: appConfig.autoStopDefaultSeconds,
                onRefresh = { viewModel.audioManager.refreshAudioDevices() },
                onSelectDevice = { dev ->
                    val status = viewModel.audioManager.selectAudioDevice(dev)
                    showBluetoothSheet = false
                    viewModel.audioManager.refreshAudioDevices()
                    if (status.isNotBlank()) {
                        // Surface audio routing feedback
                        viewModel.dismissBanner()
                    }
                },
                onAutoStopChange = { sec -> viewModel.updateAutoStopSeconds(sec) },
                onDismiss = { showBluetoothSheet = false }
            )
        }

        if (showUpgrade) {
            UpgradePlanDialog(
                profile = profile,
                freeDailyCap = appConfig.freeDailyCredits,
                onDismiss = { viewModel.dismissUpgradePrompt() }
            )
        }
    }
}
