package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.MiraOrbStyle
import com.example.overlay.MiraOrbService
import com.example.ui.MiraViewModel
import com.example.ui.components.NavCenterOrbButton
import com.example.ui.screens.AboutSubScreen
import com.example.ui.screens.ApiSetupScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.ConnectionsSubScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.LiveStageScreen
import com.example.ui.screens.LookAndFeelSubScreen
import com.example.ui.screens.MemorySubScreen
import com.example.ui.screens.ModesScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.PhoneControlSubScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VoiceAndLanguageSubScreen
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MiraTheme
import com.example.ui.theme.SubtleBorder
import com.example.ui.theme.TextMuted
import com.example.ui.theme.WarmGold

object MiraRoutes {
    const val API_SETUP = "api_setup"
    const val PERMISSIONS = "permissions"
    const val STAGE = "stage"
    const val CHAT = "chat"
    const val HISTORY = "history"
    const val MODES = "modes"
    const val SETTINGS = "settings"
    const val SETTINGS_CONNECTIONS = "settings_connections"
    const val SETTINGS_VOICE_LANG = "settings_voice_lang"
    const val SETTINGS_MEMORY = "settings_memory"
    const val SETTINGS_LOOK_FEEL = "settings_look_feel"
    const val SETTINGS_PHONE_CONTROL = "settings_phone_control"
    const val SETTINGS_ABOUT = "settings_about"
}

class MainActivity : ComponentActivity() {

    private val viewModel: MiraViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val startVoiceOnLaunch = intent?.getBooleanExtra(MiraOrbService.EXTRA_START_VOICE, false) == true

        setContent {
            val isPrefsLoaded by viewModel.isPrefsLoaded.collectAsStateWithLifecycle()
            val config by viewModel.config.collectAsStateWithLifecycle()

            MiraTheme(themeStyle = config.themeStyle) {
                val context = LocalContext.current
                val navController = rememberNavController()

                val messages by viewModel.messages.collectAsStateWithLifecycle()
                val memoryFacts by viewModel.memoryFacts.collectAsStateWithLifecycle()
                val activeVideoSegment by viewModel.activeVideoSegment.collectAsStateWithLifecycle()
                val isAnalyzingVideo by viewModel.isAnalyzingVideo.collectAsStateWithLifecycle()
                val analyzingVideoTitle by viewModel.analyzingVideoTitle.collectAsStateWithLifecycle()
                val isLiveCallActive by viewModel.isLiveCallActive.collectAsStateWithLifecycle()
                val callStatus by viewModel.callStatus.collectAsStateWithLifecycle()
                val isMicMuted by viewModel.isMicMuted.collectAsStateWithLifecycle()
                val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
                val speechIntensity by viewModel.speechIntensity.collectAsStateWithLifecycle()
                val isThinking by viewModel.isThinking.collectAsStateWithLifecycle()
                val micLevel by viewModel.micLevel.collectAsStateWithLifecycle()
                val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
                val apiValidationState by viewModel.apiValidationState.collectAsStateWithLifecycle()
                val automationState by viewModel.automationState.collectAsStateWithLifecycle()
                val isAccessibilityConnected by viewModel.isAccessibilityConnected.collectAsStateWithLifecycle()
                val isOrbRunning by viewModel.isOrbRunning.collectAsStateWithLifecycle()
                val cameraVisionEnabled by viewModel.cameraVisionEnabled.collectAsStateWithLifecycle()
                val isEarpieceActive by viewModel.isEarpieceActive.collectAsStateWithLifecycle()
                val previewingVoice by viewModel.previewingVoice.collectAsStateWithLifecycle()
                val previewingFilter by viewModel.previewingFilter.collectAsStateWithLifecycle()
                val isLoadingVoicePreview by viewModel.isLoadingVoicePreview.collectAsStateWithLifecycle()
                val voicePreviewError by viewModel.voicePreviewError.collectAsStateWithLifecycle()

                if (!isPrefsLoaded) {
                    return@MiraTheme
                }

                val micPermLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) {
                        navController.navigate(MiraRoutes.STAGE) { launchSingleTop = true }
                        viewModel.toggleLiveCall(null)
                    }
                }

                val startDestination = when {
                    config.apiKey.isBlank() -> MiraRoutes.API_SETUP
                    !config.onboardingCompleted -> MiraRoutes.PERMISSIONS
                    else -> MiraRoutes.STAGE
                }

                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route
                val showBottomBar = currentRoute !in setOf(
                    MiraRoutes.API_SETUP,
                    MiraRoutes.PERMISSIONS
                )

                LaunchedEffect(startVoiceOnLaunch, config.apiKey, config.listenOnOpen, config.onboardingCompleted) {
                    val hasMic = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (config.apiKey.isNotBlank() &&
                        config.onboardingCompleted &&
                        hasMic &&
                        !isLiveCallActive &&
                        (startVoiceOnLaunch || config.listenOnOpen)
                    ) {
                        viewModel.startLiveCall()
                    }
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        if (showBottomBar) {
                            LiaFloatingBottomNav(
                                currentRoute = currentRoute,
                                orbStyle = config.orbStyle,
                                isCallActive = isLiveCallActive,
                                reduceMotion = config.reduceMotion,
                                onNavigate = { target ->
                                    navController.navigate(target) {
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onOrbClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted || isLiveCallActive) {
                                        navController.navigate(MiraRoutes.STAGE) { launchSingleTop = true }
                                        viewModel.toggleLiveCall(null)
                                    } else {
                                        micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            )
                        }
                    }
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = startDestination,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        composable(MiraRoutes.API_SETUP) {
                            ApiSetupScreen(
                                initialKey = config.apiKey,
                                validationState = apiValidationState,
                                onVerifyAndContinue = { enteredKey ->
                                    viewModel.validateAndSaveApiKey(enteredKey) {
                                        val nextRoute = if (config.onboardingCompleted) {
                                            MiraRoutes.STAGE
                                        } else {
                                            MiraRoutes.PERMISSIONS
                                        }
                                        navController.navigate(nextRoute) {
                                            popUpTo(MiraRoutes.API_SETUP) { inclusive = true }
                                        }
                                    }
                                }
                            )
                        }

                        composable(MiraRoutes.PERMISSIONS) {
                            PermissionsScreen(
                                isAccessibilityConnected = isAccessibilityConnected,
                                onContinueToMira = {
                                    viewModel.completeOnboarding()
                                    navController.navigate(MiraRoutes.STAGE) {
                                        popUpTo(MiraRoutes.PERMISSIONS) { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable(MiraRoutes.STAGE) {
                            val activeSeg = activeVideoSegment
                            val activeVideoAsset = activeSeg?.let { viewModel.getVideoAssetById(it.videoId) }
                            val activeVideoFile = activeSeg?.let { viewModel.getVideoFileForAsset(it.videoId) }
                            LiveStageScreen(
                                config = config,
                                activeVideoSegment = activeSeg,
                                activeVideoFile = activeVideoFile,
                                activeVideoAsset = activeVideoAsset,
                                isAnalyzingVideo = isAnalyzingVideo,
                                analyzingVideoTitle = analyzingVideoTitle,
                                isLiveCallActive = isLiveCallActive,
                                callStatus = callStatus,
                                isMicMuted = isMicMuted,
                                isSpeaking = isSpeaking,
                                speechIntensity = speechIntensity,
                                isThinking = isThinking,
                                micLevel = micLevel,
                                statusBanner = statusBanner,
                                automationState = automationState,
                                isOrbRunning = isOrbRunning,
                                cameraVisionEnabled = cameraVisionEnabled,
                                isEarpieceActive = isEarpieceActive,
                                onOneShotVideoFinished = viewModel::onOneShotVideoFinished,
                                onSendMessage = viewModel::sendMessage,
                                onToggleLiveCall = viewModel::toggleLiveCall,
                                onToggleCallMute = viewModel::toggleCallMute,
                                onToggleEarpiece = viewModel::toggleEarpieceMode,
                                onToggleCamera = viewModel::setCameraVision,
                                onRegisterCameraProvider = viewModel::registerCameraSnapshotProvider,
                                onSendLiveCameraFrame = viewModel::pushLiveCameraFrameIfReady,
                                onImportVideoUri = viewModel::importVideoUri,
                                onReanalyzeVideo = viewModel::reanalyzeVideoWithAi,
                                onDeleteVideo = viewModel::deleteImportedVideo,
                                onSetUseOrbOnly = viewModel::setUseOrbOnly,
                                onStopAutomation = viewModel::stopAutomationTask,
                                onDismissBanner = viewModel::clearBanner,
                                onNavigateToModes = {
                                    navController.navigate(MiraRoutes.MODES) { launchSingleTop = true }
                                },
                                onNavigateToChat = {
                                    navController.navigate(MiraRoutes.CHAT) { launchSingleTop = true }
                                }
                            )
                        }

                        composable(MiraRoutes.CHAT) {
                            ChatScreen(
                                config = config,
                                messages = messages,
                                isThinking = isThinking,
                                isSpeaking = isSpeaking,
                                onSendMessage = viewModel::sendMessage,
                                onStopSpeaking = { viewModel.voiceManager.stopSpeaking() },
                                onClearChat = viewModel::clearChat
                            )
                        }

                        composable(MiraRoutes.HISTORY) {
                            HistoryScreen(
                                config = config,
                                messages = messages,
                                memoryFacts = memoryFacts,
                                onDeleteMemory = viewModel::deleteMemoryFact,
                                onClearChat = viewModel::clearChat,
                                onOpenChat = {
                                    navController.navigate(MiraRoutes.CHAT) { launchSingleTop = true }
                                }
                            )
                        }

                        composable(MiraRoutes.MODES) {
                            ModesScreen(
                                config = config,
                                onSelectMode = viewModel::selectMode,
                                onConfirmAge18 = viewModel::confirmAge18,
                                onSaveCustomFields = viewModel::saveCustomModeFields,
                                onSaveSystemPrompt = viewModel::saveSystemPrompt,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(MiraRoutes.SETTINGS) {
                            SettingsScreen(
                                config = config,
                                messageCount = messages.size,
                                memoryFacts = memoryFacts,
                                isAccessibilityConnected = isAccessibilityConnected,
                                isOrbRunning = isOrbRunning,
                                onOpenConnections = { navController.navigate(MiraRoutes.SETTINGS_CONNECTIONS) },
                                onOpenVoiceLanguage = { navController.navigate(MiraRoutes.SETTINGS_VOICE_LANG) },
                                onOpenMemory = { navController.navigate(MiraRoutes.SETTINGS_MEMORY) },
                                onOpenLookFeel = { navController.navigate(MiraRoutes.SETTINGS_LOOK_FEEL) },
                                onOpenModes = { navController.navigate(MiraRoutes.MODES) },
                                onOpenPhoneControl = { navController.navigate(MiraRoutes.SETTINGS_PHONE_CONTROL) },
                                onOpenAbout = { navController.navigate(MiraRoutes.SETTINGS_ABOUT) }
                            )
                        }

                        composable(MiraRoutes.SETTINGS_CONNECTIONS) {
                            ConnectionsSubScreen(
                                config = config,
                                onOpenApiSetup = { navController.navigate(MiraRoutes.API_SETUP) },
                                onRefreshModels = viewModel::refreshAvailableModels,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(MiraRoutes.SETTINGS_VOICE_LANG) {
                            VoiceAndLanguageSubScreen(
                                config = config,
                                previewingVoice = previewingVoice,
                                previewingFilter = previewingFilter,
                                isLoadingVoicePreview = isLoadingVoicePreview,
                                voicePreviewError = voicePreviewError,
                                onSetAssistantName = viewModel::setAssistantName,
                                onSelectLanguage = viewModel::setSelectedLanguage,
                                onSelectResponseStyle = viewModel::setResponseStyle,
                                onSelectSweetVoice = viewModel::setSweetVoice,
                                onPreviewSweetVoice = viewModel::previewSweetVoice,
                                onSelectVoiceFilter = viewModel::setVoiceFilter,
                                onPreviewVoiceFilter = viewModel::previewVoiceFilter,
                                onUpdateVoiceAndSearch = viewModel::updateVoiceAndSearchSettings,
                                onSetVoiceVolume = viewModel::setVoiceVolume,
                                onToggleEarpiece = viewModel::toggleEarpieceMode,
                                onToggleAutoProximity = viewModel::setAutoEarpieceOnProximity,
                                onSetListenOnOpen = viewModel::setListenOnOpen,
                                onOpenModes = { navController.navigate(MiraRoutes.MODES) },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(MiraRoutes.SETTINGS_MEMORY) {
                            MemorySubScreen(
                                memoryFacts = memoryFacts,
                                onAddManualMemory = viewModel::addManualMemory,
                                onDeleteMemoryFact = viewModel::deleteMemoryFact,
                                onClearAllMemories = viewModel::clearAllMemories,
                                onClearChat = viewModel::clearChat,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(MiraRoutes.SETTINGS_LOOK_FEEL) {
                            LookAndFeelSubScreen(
                                config = config,
                                onSetThemeStyle = viewModel::setThemeStyle,
                                onSetOrbStyle = viewModel::setOrbStyle,
                                onSetReduceMotion = viewModel::setReduceMotion,
                                onSetUseOrbOnly = viewModel::setUseOrbOnly,
                                onReanalyzeVideo = viewModel::reanalyzeVideoWithAi,
                                onDeleteVideo = viewModel::deleteImportedVideo,
                                onImportVideoUri = viewModel::importVideoUri,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(MiraRoutes.SETTINGS_PHONE_CONTROL) {
                            PhoneControlSubScreen(
                                isAccessibilityConnected = isAccessibilityConnected,
                                isOrbRunning = isOrbRunning,
                                automationState = automationState,
                                onStartAutomationGoal = viewModel::startAutomationTask,
                                onOpenPermissions = { navController.navigate(MiraRoutes.PERMISSIONS) },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(MiraRoutes.SETTINGS_ABOUT) {
                            AboutSubScreen(
                                config = config,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(MiraOrbService.EXTRA_START_VOICE, false) && !viewModel.isLiveCallActive.value) {
            viewModel.startLiveCall()
        }
    }
}

@Composable
private fun LiaFloatingBottomNav(
    currentRoute: String?,
    orbStyle: MiraOrbStyle,
    isCallActive: Boolean,
    reduceMotion: Boolean,
    onNavigate: (String) -> Unit,
    onOrbClick: () -> Unit
) {
    val isSettingsRoute = currentRoute == MiraRoutes.SETTINGS ||
        currentRoute?.startsWith("settings_") == true ||
        currentRoute == MiraRoutes.MODES

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = MidnightSurface.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, SubtleBorder),
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomNavTab(
                    icon = Icons.Rounded.Home,
                    label = "Home",
                    selected = currentRoute == MiraRoutes.STAGE,
                    tag = "nav_stage",
                    onClick = { onNavigate(MiraRoutes.STAGE) }
                )
                BottomNavTab(
                    icon = Icons.AutoMirrored.Rounded.Chat,
                    label = "Chat",
                    selected = currentRoute == MiraRoutes.CHAT,
                    tag = "nav_chat",
                    onClick = { onNavigate(MiraRoutes.CHAT) }
                )
                Spacer(modifier = Modifier.width(62.dp))
                BottomNavTab(
                    icon = Icons.Rounded.History,
                    label = "History",
                    selected = currentRoute == MiraRoutes.HISTORY,
                    tag = "nav_history",
                    onClick = { onNavigate(MiraRoutes.HISTORY) }
                )
                BottomNavTab(
                    icon = Icons.Rounded.Settings,
                    label = "Settings",
                    selected = isSettingsRoute,
                    tag = "nav_settings",
                    onClick = { onNavigate(MiraRoutes.SETTINGS) }
                )
            }
        }

        NavCenterOrbButton(
            orbStyle = orbStyle,
            isActive = isCallActive,
            reduceMotion = reduceMotion,
            onClick = onOrbClick,
            modifier = Modifier.offset(y = (-14).dp)
        )
    }
}

@Composable
private fun BottomNavTab(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    val tint = if (selected) WarmGold else TextMuted
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = tint
        )
    }
}
