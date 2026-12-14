package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.overlay.MiraOrbService
import com.example.ui.MiraViewModel
import com.example.ui.screens.ApiSetupScreen
import com.example.ui.screens.LiveStageScreen
import com.example.ui.screens.ModesScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.LuminousCyan
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MiraTheme
import com.example.ui.theme.ObsidianNight

object MiraRoutes {
    const val API_SETUP = "api_setup"
    const val PERMISSIONS = "permissions"
    const val STAGE = "stage"
    const val MODES = "modes"
    const val SETTINGS = "settings"
}

class MainActivity : ComponentActivity() {

    private val viewModel: MiraViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val startVoiceOnLaunch = intent?.getBooleanExtra(MiraOrbService.EXTRA_START_VOICE, false) == true

        setContent {
            MiraTheme {
                val navController = rememberNavController()
                val isPrefsLoaded by viewModel.isPrefsLoaded.collectAsStateWithLifecycle()
                val config by viewModel.config.collectAsStateWithLifecycle()
                val messages by viewModel.messages.collectAsStateWithLifecycle()
                val memoryFacts by viewModel.memoryFacts.collectAsStateWithLifecycle()
                val currentPose by viewModel.currentPose.collectAsStateWithLifecycle()
                val currentExpression by viewModel.currentExpression.collectAsStateWithLifecycle()
                val vrmStatus by viewModel.vrmStatus.collectAsStateWithLifecycle()
                val isLiveCallActive by viewModel.isLiveCallActive.collectAsStateWithLifecycle()
                val callStatus by viewModel.callStatus.collectAsStateWithLifecycle()
                val isMicMuted by viewModel.isMicMuted.collectAsStateWithLifecycle()
                val liveCaption by viewModel.liveCaption.collectAsStateWithLifecycle()
                val isListening by viewModel.isListening.collectAsStateWithLifecycle()
                val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
                val speechIntensity by viewModel.speechIntensity.collectAsStateWithLifecycle()
                val isThinking by viewModel.isThinking.collectAsStateWithLifecycle()
                val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
                val micLevel by viewModel.micLevel.collectAsStateWithLifecycle()
                val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
                val apiValidationState by viewModel.apiValidationState.collectAsStateWithLifecycle()
                val automationState by viewModel.automationState.collectAsStateWithLifecycle()
                val isAccessibilityConnected by viewModel.isAccessibilityConnected.collectAsStateWithLifecycle()
                val isOrbRunning by viewModel.isOrbRunning.collectAsStateWithLifecycle()
                val cameraVisionEnabled by viewModel.cameraVisionEnabled.collectAsStateWithLifecycle()
                val isEarpieceActive by viewModel.isEarpieceActive.collectAsStateWithLifecycle()

                if (!isPrefsLoaded) {
                    return@MiraTheme
                }

                val startDestination = when {
                    config.apiKey.isBlank() -> MiraRoutes.API_SETUP
                    !config.onboardingCompleted -> MiraRoutes.PERMISSIONS
                    else -> MiraRoutes.STAGE
                }

                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route
                val showBottomBar = currentRoute in setOf(
                    MiraRoutes.STAGE,
                    MiraRoutes.MODES,
                    MiraRoutes.SETTINGS
                )

                LaunchedEffect(startVoiceOnLaunch, config.apiKey) {
                    if (startVoiceOnLaunch && config.apiKey.isNotBlank() && !isLiveCallActive) {
                        viewModel.startLiveCall()
                    }
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = ObsidianNight,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        if (showBottomBar) {
                            NavigationBar(
                                containerColor = MidnightSurface,
                                windowInsets = WindowInsets.navigationBars
                            ) {
                                NavigationBarItem(
                                    selected = currentRoute == MiraRoutes.STAGE,
                                    onClick = {
                                        navController.navigate(MiraRoutes.STAGE) {
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = "Mira Stage") },
                                    label = { Text("Mira") },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = ObsidianNight,
                                        indicatorColor = LuminousCyan,
                                        selectedTextColor = LuminousCyan
                                    ),
                                    modifier = Modifier.testTag("nav_stage")
                                )
                                NavigationBarItem(
                                    selected = currentRoute == MiraRoutes.MODES,
                                    onClick = {
                                        navController.navigate(MiraRoutes.MODES) {
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(Icons.Rounded.Tune, contentDescription = "Modes") },
                                    label = { Text("Modes") },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = ObsidianNight,
                                        indicatorColor = LuminousCyan,
                                        selectedTextColor = LuminousCyan
                                    ),
                                    modifier = Modifier.testTag("nav_modes")
                                )
                                NavigationBarItem(
                                    selected = currentRoute == MiraRoutes.SETTINGS,
                                    onClick = {
                                        navController.navigate(MiraRoutes.SETTINGS) {
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(Icons.Rounded.Settings, contentDescription = "Settings") },
                                    label = { Text("Settings") },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = ObsidianNight,
                                        indicatorColor = LuminousCyan,
                                        selectedTextColor = LuminousCyan
                                    ),
                                    modifier = Modifier.testTag("nav_settings")
                                )
                            }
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
                            LiveStageScreen(
                                config = config,
                                selectedVrmFile = viewModel.getSelectedVrmFile(),
                                messages = messages,
                                currentPose = currentPose,
                                currentExpression = currentExpression,
                                vrmStatus = vrmStatus,
                                isLiveCallActive = isLiveCallActive,
                                callStatus = callStatus,
                                isMicMuted = isMicMuted,
                                liveCaption = liveCaption,
                                isListening = isListening,
                                isSpeaking = isSpeaking,
                                speechIntensity = speechIntensity,
                                isThinking = isThinking,
                                partialTranscript = partialTranscript,
                                micLevel = micLevel,
                                statusBanner = statusBanner,
                                automationState = automationState,
                                isOrbRunning = isOrbRunning,
                                cameraVisionEnabled = cameraVisionEnabled,
                                isEarpieceActive = isEarpieceActive,
                                onVrmStatusChanged = viewModel::onVrmStatusChanged,
                                onSelectPose = viewModel::setPose,
                                onSendMessage = viewModel::sendMessage,
                                onToggleLiveCall = viewModel::toggleLiveCall,
                                onToggleCallMute = viewModel::toggleCallMute,
                                onStopSpeaking = { viewModel.voiceManager.stopSpeaking() },
                                onToggleEarpiece = viewModel::toggleEarpieceMode,
                                onToggleCamera = viewModel::setCameraVision,
                                onRegisterCameraProvider = viewModel::registerCameraSnapshotProvider,
                                onSendLiveCameraFrame = viewModel::pushLiveCameraFrameIfReady,
                                onImportVrmUri = viewModel::importVrmUri,
                                onStopAutomation = viewModel::stopAutomationTask,
                                onDismissBanner = viewModel::clearBanner,
                                onNavigateToModes = {
                                    navController.navigate(MiraRoutes.MODES) {
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable(MiraRoutes.MODES) {
                            ModesScreen(
                                config = config,
                                onSelectMode = viewModel::selectMode,
                                onConfirmAge18 = viewModel::confirmAge18,
                                onSaveCustomFields = viewModel::saveCustomModeFields,
                                onSaveSystemPrompt = viewModel::saveSystemPrompt
                            )
                        }

                        composable(MiraRoutes.SETTINGS) {
                            SettingsScreen(
                                config = config,
                                memoryFacts = memoryFacts,
                                isAccessibilityConnected = isAccessibilityConnected,
                                isOrbRunning = isOrbRunning,
                                automationState = automationState,
                                onImportVrmUri = viewModel::importVrmUri,
                                onSelectCharacter = viewModel::selectCharacter,
                                onDeleteCharacter = viewModel::deleteCharacter,
                                onSelectSweetVoice = viewModel::setSweetVoice,
                                onUpdateVoiceAndSearch = viewModel::updateVoiceAndSearchSettings,
                                onToggleEarpiece = viewModel::toggleEarpieceMode,
                                onToggleAutoProximity = viewModel::setAutoEarpieceOnProximity,
                                onAddManualMemory = viewModel::addManualMemory,
                                onDeleteMemoryFact = viewModel::deleteMemoryFact,
                                onClearAllMemories = viewModel::clearAllMemories,
                                onClearChat = viewModel::clearChat,
                                onRefreshModels = viewModel::refreshAvailableModels,
                                onStartAutomationGoal = viewModel::startAutomationTask,
                                onOpenPermissions = {
                                    navController.navigate(MiraRoutes.PERMISSIONS)
                                },
                                onOpenApiSetup = {
                                    navController.navigate(MiraRoutes.API_SETUP)
                                }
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
