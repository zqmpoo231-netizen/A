package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.ai.LiveCallStatus
import com.example.automation.AutomationState
import com.example.data.ImportedVideoAsset
import com.example.data.MiraConfig
import com.example.data.MiraLanguage
import com.example.data.MiraMode
import com.example.data.VideoActionSegment
import com.example.overlay.MiraOrbService
import com.example.ui.components.CameraPreviewBox
import com.example.ui.components.GlowingMicOrb
import com.example.ui.components.HeroAuroraOrb
import com.example.ui.theme.ElevatedGlass
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.LiaGlowViolet
import com.example.ui.theme.LiaViolet
import com.example.ui.theme.LuminousCyan
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.ObsidianNight
import com.example.ui.theme.RoseQuartz
import com.example.ui.theme.SubtleBorder
import com.example.ui.theme.SuccessMint
import com.example.ui.theme.WarningAmber
import com.example.video.Mp4StageView
import kotlinx.coroutines.delay
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LiveStageScreen(
    config: MiraConfig,
    activeVideoSegment: VideoActionSegment?,
    activeVideoFile: File?,
    activeVideoAsset: ImportedVideoAsset?,
    isAnalyzingVideo: Boolean,
    analyzingVideoTitle: String,
    isLiveCallActive: Boolean,
    callStatus: LiveCallStatus,
    isMicMuted: Boolean,
    isSpeaking: Boolean,
    speechIntensity: Float,
    isThinking: Boolean,
    micLevel: Float,
    statusBanner: String?,
    automationState: AutomationState,
    isOrbRunning: Boolean,
    cameraVisionEnabled: Boolean,
    isEarpieceActive: Boolean,
    onOneShotVideoFinished: (String) -> Unit,
    onSendMessage: (String, Bitmap?) -> Unit,
    onToggleLiveCall: ((() -> Bitmap?)?) -> Unit,
    onToggleCallMute: () -> Unit,
    onToggleEarpiece: () -> Unit,
    onToggleCamera: (Boolean) -> Unit,
    onRegisterCameraProvider: ((() -> Bitmap?)?) -> Unit,
    onSendLiveCameraFrame: () -> Unit,
    onImportVideoUri: (Uri) -> Unit,
    onReanalyzeVideo: (String) -> Unit,
    onDeleteVideo: (String) -> Unit,
    onSetUseOrbOnly: (Boolean) -> Unit,
    onStopAutomation: () -> Unit,
    onDismissBanner: () -> Unit,
    onNavigateToModes: () -> Unit,
    onNavigateToChat: () -> Unit
) {
    val context = LocalContext.current
    var textInput by remember { mutableStateOf("") }
    var showStageToolsSheet by remember { mutableStateOf(false) }
    var snapshotProvider by remember { mutableStateOf<(() -> Bitmap?)?>(null) }

    val isHindi = config.selectedLanguage == MiraLanguage.HINDI
    val showOrbOnly = config.isOrbOnlyMode || activeVideoSegment == null || activeVideoFile == null

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportVideoUri(uri)
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onToggleLiveCall(snapshotProvider)
    }

    val camPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onToggleCamera(granted)
    }

    LaunchedEffect(isLiveCallActive, cameraVisionEnabled) {
        while (isLiveCallActive && cameraVisionEnabled) {
            delay(2400)
            onSendLiveCameraFrame()
        }
    }

    val modeAccent = when (config.selectedMode) {
        MiraMode.GF_MODE -> RoseQuartz
        MiraMode.PRIVATE_18_MODE -> LiaGlowViolet
        MiraMode.CUSTOM_MODE -> LuminousCyan
    }

    val startOrToggleCall = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted || isLiveCallActive) {
            onToggleLiveCall(snapshotProvider)
        } else {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val minimalStatus = when {
        isLiveCallActive && callStatus == LiveCallStatus.CONNECTING ->
            if (isHindi) "${config.assistantName} कनेक्ट हो रही है..." else "${config.assistantName} কানেক্ট হচ্ছে..."
        isLiveCallActive && isMicMuted ->
            if (isHindi) "माइक म्यूट है" else "মাইক মিউট করা"
        isLiveCallActive && isSpeaking ->
            if (isHindi) "${config.assistantName} बोल रही है..." else "${config.assistantName} কথা বলছে..."
        isLiveCallActive ->
            if (isHindi) "${config.assistantName} सुन रही है..." else "${config.assistantName} শুনছে..."
        isThinking ->
            if (isHindi) "${config.assistantName} सोच रही है..." else "${config.assistantName} ভাবছে..."
        else ->
            if (isHindi) "बात करने के लिए टैप करें" else "কথা বলতে ট্যাপ করুন"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // 1. Center Multi-Color Hero Aurora Orb OR Seamless Dual-ExoPlayer MP4 Companion Stage
        if (showOrbOnly) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                LiaViolet.copy(alpha = 0.22f),
                                ObsidianNight,
                                MaterialTheme.colorScheme.background
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.padding(bottom = 64.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HeroAuroraOrb(
                        orbStyle = config.orbStyle,
                        isActive = isLiveCallActive,
                        isSpeaking = isSpeaking,
                        isMuted = isMicMuted,
                        voiceLevel = maxOf(
                            if (isMicMuted) 0f else micLevel,
                            if (isSpeaking) speechIntensity else 0f
                        ),
                        reduceMotion = config.reduceMotion,
                        size = 246.dp,
                        tag = if (isLiveCallActive) "end_live_call_orb" else "start_live_call_button",
                        onClick = startOrToggleCall
                    )
                    Text(
                        text = minimalStatus,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isLiveCallActive) LiaGlowViolet else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            Mp4StageView(
                segment = activeVideoSegment,
                videoFile = activeVideoFile,
                totalVideoDurationMs = activeVideoAsset?.durationMs ?: 0L,
                onOneShotFinished = onOneShotVideoFinished,
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to ObsidianNight.copy(alpha = 0.20f),
                            0.14f to Color.Transparent,
                            0.72f to Color.Transparent,
                            1.0f to ObsidianNight.copy(alpha = 0.88f)
                        )
                    )
            )
        }

        // 2. Top Header & Status Banners
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MidnightSurface.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, modeAccent.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .clickable { onNavigateToModes() }
                        .testTag("stage_mode_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = modeAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = when (config.selectedMode) {
                                MiraMode.GF_MODE -> "GF Mode"
                                MiraMode.PRIVATE_18_MODE -> "18+ Mode"
                                MiraMode.CUSTOM_MODE -> "Custom"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${config.assistantName.uppercase()} AI",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp
                        ),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "YOUR AI COMPANION",
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 1.1.sp,
                            fontSize = 9.sp
                        ),
                        color = LiaGlowViolet
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = MidnightSurface.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, SubtleBorder)
                ) {
                    IconButton(
                        onClick = { showStageToolsSheet = true },
                        modifier = Modifier
                            .size(42.dp)
                            .testTag("open_stage_tools_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Video Library and Stage Tools",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isAnalyzingVideo) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MidnightSurface.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, LuminousCyan),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = LuminousCyan,
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = if (isHindi) {
                                "AI वीडियो के एक्शन पहचान रहा है ($analyzingVideoTitle)..."
                            } else {
                                "AI ভিডিওর অ্যাকশন শনাক্ত করছে ($analyzingVideoTitle)..."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (cameraVisionEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    CameraPreviewBox(
                        modifier = Modifier
                            .size(width = 96.dp, height = 128.dp)
                            .clip(RoundedCornerShape(16.dp)),
                        onPreviewViewReady = { provider ->
                            snapshotProvider = provider
                            onRegisterCameraProvider(provider)
                        }
                    )
                }
            }

            AnimatedVisibility(visible = automationState.isRunning) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MidnightSurface.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, WarningAmber),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = WarningAmber,
                            strokeWidth = 2.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ফোনের কাজ চলছে (${automationState.currentStep}/${automationState.maxSteps})",
                                style = MaterialTheme.typography.labelLarge,
                                color = WarningAmber
                            )
                            Text(
                                text = automationState.narration,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onStopAutomation,
                            modifier = Modifier.testTag("stop_automation_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.StopCircle,
                                contentDescription = "Stop phone task",
                                tint = ErrorCoral
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = !statusBanner.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ElevatedGlass.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, LuminousCyan.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = statusBanner.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissBanner, modifier = Modifier.size(28.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss message",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // 3. Bottom Controls — NO captions shown on Home screen!
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!showOrbOnly) {
                GlowingMicOrb(
                    orbStyle = config.orbStyle,
                    isActive = isLiveCallActive,
                    isSpeaking = isSpeaking,
                    isMuted = isMicMuted,
                    voiceLevel = maxOf(
                        if (isMicMuted) 0f else micLevel,
                        if (isSpeaking) speechIntensity else 0f
                    ),
                    reduceMotion = config.reduceMotion,
                    size = if (isLiveCallActive) 92.dp else 78.dp,
                    tag = if (isLiveCallActive) "end_live_call_orb" else "start_live_call_button",
                    onClick = startOrToggleCall
                )

                Text(
                    text = minimalStatus,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isLiveCallActive) LiaGlowViolet else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isLiveCallActive) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isMicMuted) WarningAmber.copy(alpha = 0.24f) else ElevatedGlass,
                        border = BorderStroke(1.dp, if (isMicMuted) WarningAmber else SubtleBorder),
                        modifier = Modifier.size(54.dp)
                    ) {
                        IconButton(
                            onClick = onToggleCallMute,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("mute_live_call_button")
                        ) {
                            Icon(
                                imageVector = if (isMicMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = if (isMicMuted) "Unmute microphone" else "Mute microphone",
                                tint = if (isMicMuted) WarningAmber else Color.White
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = ErrorCoral,
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .size(64.dp)
                            .clickable { onToggleLiveCall(snapshotProvider) }
                            .testTag("end_live_call_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.CallEnd,
                                contentDescription = "End live call",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = if (isEarpieceActive) SuccessMint.copy(alpha = 0.22f) else ElevatedGlass,
                        border = BorderStroke(1.dp, if (isEarpieceActive) SuccessMint else SubtleBorder),
                        modifier = Modifier.size(54.dp)
                    ) {
                        IconButton(
                            onClick = onToggleEarpiece,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("toggle_earpiece_button")
                        ) {
                            Icon(
                                imageVector = if (isEarpieceActive) Icons.Rounded.Hearing else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = if (isEarpieceActive) "Switch to loudspeaker" else "Switch to earpiece",
                                tint = if (isEarpieceActive) SuccessMint else Color.White
                            )
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(30.dp),
                    color = MidnightSurface.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, SubtleBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = LiaGlowViolet,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (textInput.isEmpty()) {
                                Text(
                                    text = if (isHindi) "कुछ भी पूछो या काम दो..." else "যেকোনো কিছু বলো বা কাজ দাও...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = textInput,
                                onValueChange = { textInput = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(LiaGlowViolet),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("chat_command_input")
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = LiaViolet,
                            modifier = Modifier.size(40.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (textInput.isNotBlank()) {
                                        val msg = textInput
                                        textInput = ""
                                        onSendMessage(msg, snapshotProvider?.invoke())
                                    }
                                },
                                modifier = Modifier.testTag("send_message_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Send",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Slim bottom quick pills (Chat, Videos, Camera)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                ) {
                    QuickStageChip(
                        icon = Icons.AutoMirrored.Rounded.Chat,
                        label = if (isHindi) "चैट" else "চ্যাট",
                        active = false,
                        tag = "quick_chat_chip",
                        onClick = onNavigateToChat
                    )
                    QuickStageChip(
                        icon = if (config.importedVideos.isEmpty()) Icons.Rounded.FileUpload else Icons.Rounded.Movie,
                        label = when {
                            config.importedVideos.isEmpty() -> if (isHindi) "MP4 जोड़ें" else "ভিডিও যোগ"
                            else -> if (isHindi) "${config.importedVideos.size} वीडियो" else "${config.importedVideos.size}টি ভিডিও"
                        },
                        active = !showOrbOnly,
                        tag = "quick_video_chip",
                        onClick = { showStageToolsSheet = true }
                    )
                    QuickStageChip(
                        icon = if (cameraVisionEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                        label = if (isHindi) "कैमरा" else "ক্যামেরা",
                        active = cameraVisionEnabled,
                        tag = "toggle_camera_button",
                        onClick = {
                            if (cameraVisionEnabled) {
                                onToggleCamera(false)
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) onToggleCamera(true)
                                else camPermLauncher.launch(Manifest.permission.CAMERA)
                            }
                        }
                    )
                }
            }
        }
    }

    if (showStageToolsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showStageToolsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MidnightSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 540.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isHindi) "AI MP4 वीडियो लाइब्रेरी" else "AI MP4 ভিডিও লাইব্রেরি",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${config.importedVideos.size} ভিডিও • ${config.allVideoSegments.size} অ্যাকশন",
                        style = MaterialTheme.typography.labelSmall,
                        color = SuccessMint
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ElevatedGlass,
                    border = BorderStroke(1.dp, LuminousCyan.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isHindi) {
                            "जितने चाहें MP4 वीडियो जोड़ें। AI खुद हर वीडियो के एक्शन और समय पहचान लेगी और आपकी बातों के हिसाब से सही क्लिप चलाएगी—कोई मैनुअल स्लाइडर नहीं।"
                        } else {
                            "যত খুশি MP4 ভিডিও যোগ করুন। AI নিজেই প্রতিটি ভিডিওর অ্যাকশন ও সময় চিনে নিবে এবং আপনার কথা বলার সাথে মিলিয়ে ঠিক সময়মতো অ্যাকশন চালাবে—হাত দিয়ে টানার দরকার নেই।"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            showStageToolsSheet = false
                            videoPickerLauncher.launch(arrayOf("video/*"))
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_video_button")
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = null, tint = LuminousCyan)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isHindi) "नया MP4 जोड़ें" else "নতুন MP4 যোগ",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (config.importedVideos.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                onSetUseOrbOnly(!config.useOrbOnly)
                                showStageToolsSheet = false
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toggle_orb_video_mode_button")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = RoseQuartz)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (config.useOrbOnly) "ভিডিও চালু" else "Aurora Orb",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (config.importedVideos.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        config.importedVideos.forEach { video ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = ElevatedGlass,
                                border = BorderStroke(1.dp, SubtleBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Movie,
                                            contentDescription = null,
                                            tint = LuminousCyan,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = video.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val sec = "%.1fs".format(video.durationMs / 1000f)
                                            Text(
                                                text = if (video.analyzedByAi) {
                                                    "$sec • AI শনাক্ত ${video.segments.size}টি অ্যাকশন"
                                                } else {
                                                    "$sec • AI বিশ্লেষণ বাকি (রিফ্রেশ ট্যাপ করুন)"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (video.analyzedByAi) SuccessMint else WarningAmber
                                            )
                                        }
                                        IconButton(
                                            onClick = { onReanalyzeVideo(video.id) },
                                            modifier = Modifier.testTag("reanalyze_video_${video.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = "Re-analyze video with AI",
                                                tint = LuminousCyan,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteVideo(video.id) },
                                            modifier = Modifier.testTag("delete_video_${video.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete video",
                                                tint = RoseQuartz,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        video.segments.forEach { seg ->
                                            val startSec = "%.1f".format(seg.startMs / 1000f)
                                            val endSec = "%.1f".format(seg.endMs / 1000f)
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = LiaViolet.copy(alpha = 0.22f),
                                                border = BorderStroke(1.dp, LiaGlowViolet.copy(alpha = 0.5f))
                                            ) {
                                                Text(
                                                    text = "${seg.title} (${startSec}–${endSec}s)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        showStageToolsSheet = false
                        if (!Settings.canDrawOverlays(context)) {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        } else if (isOrbRunning) {
                            MiraOrbService.stop(context)
                        } else {
                            MiraOrbService.start(context)
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("toggle_orb_button")
                ) {
                    Icon(Icons.Rounded.BubbleChart, contentDescription = null, tint = LiaGlowViolet)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isOrbRunning) "Floating Orb বন্ধ" else "Floating Orb চালু")
                }
            }
        }
    }
}

@Composable
private fun QuickStageChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (active) LiaViolet.copy(alpha = 0.25f) else MidnightSurface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, if (active) LiaGlowViolet else SubtleBorder),
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) LiaGlowViolet else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (active) Color.White else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
