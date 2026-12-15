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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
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
import com.example.avatar.GlbStageWebView
import com.example.data.AvatarExpression
import com.example.data.AvatarPose
import com.example.data.MiraConfig
import com.example.data.MiraLanguage
import com.example.data.MiraMode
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
import kotlinx.coroutines.delay
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LiveStageScreen(
    config: MiraConfig,
    selectedGlbFile: File?,
    currentPose: AvatarPose,
    currentExpression: AvatarExpression,
    glbStatus: String,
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
    onGlbStatusChanged: (String, String) -> Unit,
    onSelectPose: (AvatarPose) -> Unit,
    onSendMessage: (String, Bitmap?) -> Unit,
    onToggleLiveCall: ((() -> Bitmap?)?) -> Unit,
    onToggleCallMute: () -> Unit,
    onToggleEarpiece: () -> Unit,
    onToggleCamera: (Boolean) -> Unit,
    onRegisterCameraProvider: ((() -> Bitmap?)?) -> Unit,
    onSendLiveCameraFrame: () -> Unit,
    onImportGlbUri: (Uri) -> Unit,
    onSelectOrbOnly: () -> Unit,
    onSetAvatarFraming: (String) -> Unit,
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
    val isOrbOnly = config.isOrbOnlyMode || selectedGlbFile == null

    val glbPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportGlbUri(uri)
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

    // Stream periodic camera vision frames during an active Live Call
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
        // 1. Center Multi-Color Hero Aurora Orb (default until .glb added) OR Realistic 3D GLB Stage
        if (isOrbOnly) {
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
            GlbStageWebView(
                glbFile = selectedGlbFile,
                pose = currentPose,
                expression = currentExpression,
                framing = config.avatarFraming,
                isSpeaking = isSpeaking,
                speechIntensity = speechIntensity,
                reduceMotion = config.reduceMotion,
                onStatusChanged = onGlbStatusChanged,
                modifier = Modifier.fillMaxSize()
            )

            // Light top & bottom gradient vignette (kept minimal at top so face is never darkened)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to ObsidianNight.copy(alpha = 0.16f),
                            0.14f to Color.Transparent,
                            0.70f to Color.Transparent,
                            1.0f to ObsidianNight.copy(alpha = 0.90f)
                        )
                    )
            )
        }

        // 2. Clean LIA-style Top Header (Mode pill left, Name center, Quick Tools right)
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
                            contentDescription = "3D Stage Tools",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (!isOrbOnly) {
                val isHalf = config.avatarFraming == "half"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MidnightSurface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, LuminousCyan.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .clickable { onSetAvatarFraming(if (isHalf) "full" else "half") }
                            .testTag("toggle_framing_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (isHalf) Icons.Rounded.AspectRatio else Icons.Rounded.Person,
                                contentDescription = null,
                                tint = LuminousCyan,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (isHalf) {
                                    if (isHindi) "Half (फुल करें)" else "Half (Full করুন)"
                                } else {
                                    if (isHindi) "Full (हाफ करें)" else "Full (Half করুন)"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                        }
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
                    border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.55f)),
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

        // 3. Bottom Controls — NO text transcripts/captions shown while speaking!
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!isOrbOnly) {
                // Signature LIA Glowing Call/Mic Orb positioned cleanly below the 3D .glb avatar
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
                // During active Live Call ONLY: Mute, Red End Call, and Speaker/Earpiece toggle at bottom thumb reach
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Mute Mic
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

                    // Red End Call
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

                    // Speaker / Earpiece Switch (ONLY visible during call!)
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
                // LIA-style clean "Ask me anything..." pill bar + compact quick pills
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

                // Slim bottom quick pills (Chat, .glb / Pose, Camera)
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
                        icon = if (isOrbOnly) Icons.Rounded.FileUpload else Icons.Rounded.AccessibilityNew,
                        label = if (isOrbOnly) {
                            if (isHindi) ".glb जोड़ें" else ".glb যোগ"
                        } else {
                            currentPose.label
                        },
                        active = !isOrbOnly && currentPose != AvatarPose.IDLE,
                        tag = "quick_pose_chip",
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
                        text = if (isHindi) "3D कैरेक्टर (.glb) और टूल्स" else "৩ডি ক্যারেক্টার (.glb) ও টুলস",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isOrbOnly) "Aurora Orb" else glbStatus,
                        style = MaterialTheme.typography.labelSmall,
                        color = SuccessMint
                    )
                }

                if (isOrbOnly) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ElevatedGlass,
                        border = BorderStroke(1.dp, LuminousCyan.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isHindi) {
                                "जब तक कोई .glb 3D मॉडल नहीं जोड़ा जाता, Aurora Orb दिखेगा। Avaturn.me या Sketchfab से रिग्ड .glb फ़ाइल जोड़ें।"
                            } else {
                                "যতক্ষণ কোনো .glb ৩ডি মডেল যোগ না করা হবে, ততক্ষণ Aurora Orb দেখাবে। Avaturn.me বা Sketchfab থেকে রিগড .glb ফাইল যোগ করতে পারেন।"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    // Full Body vs Half Body quick framing toggle
                    val isHalf = config.avatarFraming == "half"
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AssistChip(
                            onClick = {
                                onSetAvatarFraming("full")
                                showStageToolsSheet = false
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.AspectRatio,
                                    contentDescription = null,
                                    tint = if (!isHalf) LuminousCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("Full Body") },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = if (!isHalf) LuminousCyan.copy(alpha = 0.2f) else ElevatedGlass,
                                labelColor = if (!isHalf) LuminousCyan else MaterialTheme.colorScheme.onSurface
                            ),
                            border = BorderStroke(1.dp, if (!isHalf) LuminousCyan else SubtleBorder),
                            modifier = Modifier.testTag("framing_full_chip")
                        )
                        AssistChip(
                            onClick = {
                                onSetAvatarFraming("half")
                                showStageToolsSheet = false
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = if (isHalf) LuminousCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("Half Body") },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = if (isHalf) LuminousCyan.copy(alpha = 0.2f) else ElevatedGlass,
                                labelColor = if (isHalf) LuminousCyan else MaterialTheme.colorScheme.onSurface
                            ),
                            border = BorderStroke(1.dp, if (isHalf) LuminousCyan else SubtleBorder),
                            modifier = Modifier.testTag("framing_half_chip")
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AvatarPose.entries.filter { it != AvatarPose.TALK }.forEach { pose ->
                            val selected = currentPose == pose
                            AssistChip(
                                onClick = {
                                    onSelectPose(pose)
                                    showStageToolsSheet = false
                                },
                                label = { Text(pose.label) },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = if (selected) LiaViolet.copy(alpha = 0.28f) else ElevatedGlass,
                                    labelColor = if (selected) LiaGlowViolet else MaterialTheme.colorScheme.onSurface
                                ),
                                border = BorderStroke(1.dp, if (selected) LiaGlowViolet else SubtleBorder),
                                modifier = Modifier.testTag("pose_chip_${pose.jsName}")
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            showStageToolsSheet = false
                            glbPickerLauncher.launch(arrayOf("*/*"))
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_glb_button")
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = null, tint = LuminousCyan)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isHindi) "नया .glb जोड़ें" else "নতুন .glb যোগ",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (!isOrbOnly) {
                        OutlinedButton(
                            onClick = {
                                showStageToolsSheet = false
                                onSelectOrbOnly()
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("switch_orb_only_button")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = RoseQuartz)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Aurora Orb",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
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
