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
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.automation.AutomationState
import com.example.avatar.VrmStageWebView
import com.example.data.AvatarExpression
import com.example.data.AvatarPose
import com.example.data.ChatMessage
import com.example.data.MiraConfig
import com.example.data.MiraMode
import com.example.overlay.MiraOrbService
import com.example.ui.components.CameraPreviewBox
import com.example.ui.theme.ElevatedGlass
import com.example.ui.theme.LuminousCyan
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.ObsidianNight
import com.example.ui.theme.RoseQuartz
import com.example.ui.theme.SubtleBorder
import com.example.ui.theme.SuccessMint
import com.example.ui.theme.VelvetViolet
import com.example.ui.theme.WarningAmber
import java.io.File

@Composable
fun LiveStageScreen(
    config: MiraConfig,
    selectedVrmFile: File?,
    messages: List<ChatMessage>,
    currentPose: AvatarPose,
    currentExpression: AvatarExpression,
    vrmStatus: String,
    isListening: Boolean,
    isSpeaking: Boolean,
    isThinking: Boolean,
    partialTranscript: String,
    micLevel: Float,
    statusBanner: String?,
    automationState: AutomationState,
    isOrbRunning: Boolean,
    cameraVisionEnabled: Boolean,
    isEarpieceActive: Boolean,
    onVrmStatusChanged: (String, String) -> Unit,
    onSelectPose: (AvatarPose) -> Unit,
    onSendMessage: (String, Bitmap?) -> Unit,
    onToggleVoice: ((() -> Bitmap?)?) -> Unit,
    onStopSpeaking: () -> Unit,
    onToggleEarpiece: () -> Unit,
    onToggleCamera: (Boolean) -> Unit,
    onImportVrmUri: (Uri) -> Unit,
    onStopAutomation: () -> Unit,
    onDismissBanner: () -> Unit,
    onNavigateToModes: () -> Unit
) {
    val context = LocalContext.current
    var textInput by remember { mutableStateOf("") }
    var showChatHistory by remember { mutableStateOf(false) }
    var snapshotProvider by remember { mutableStateOf<(() -> Bitmap?)?>(null) }
    val chatListState = rememberLazyListState()

    val vrmPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportVrmUri(uri)
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onToggleVoice(snapshotProvider)
    }

    val camPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onToggleCamera(granted)
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty() && showChatHistory) {
            chatListState.animateScrollToItem(messages.lastIndex)
        }
    }

    val modeAccent = when (config.selectedMode) {
        MiraMode.GF_MODE -> RoseQuartz
        MiraMode.PRIVATE_18_MODE -> VelvetViolet
        MiraMode.CUSTOM_MODE -> LuminousCyan
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianNight)
    ) {
        // Atmospheric cyber-lounge backdrop
        Image(
            painter = painterResource(id = R.drawable.img_mira_stage_bg_1797245086140),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.62f)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            ObsidianNight.copy(alpha = 0.55f),
                            Color.Transparent,
                            ObsidianNight.copy(alpha = 0.85f)
                        )
                    )
                )
        )

        // Fullscreen interactive 3D VRM Stage
        VrmStageWebView(
            vrmFile = selectedVrmFile,
            pose = currentPose,
            expression = currentExpression,
            isSpeaking = isSpeaking,
            onStatusChanged = onVrmStatusChanged,
            modifier = Modifier.fillMaxSize()
        )

        // Top HUD
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Active Mode Pill
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MidnightSurface.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, modeAccent.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .clickable { onNavigateToModes() }
                        .testTag("stage_mode_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = modeAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = config.selectedMode.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Quick Stage Tools: Earpiece/Speaker, Import VRM, Floating Orb, Camera Vision
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = if (isEarpieceActive) SuccessMint.copy(alpha = 0.22f)
                        else MidnightSurface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, if (isEarpieceActive) SuccessMint else SubtleBorder)
                    ) {
                        IconButton(
                            onClick = onToggleEarpiece,
                            modifier = Modifier.testTag("toggle_earpiece_button")
                        ) {
                            Icon(
                                imageVector = if (isEarpieceActive) Icons.Rounded.Hearing else Icons.Rounded.VolumeUp,
                                contentDescription = if (isEarpieceActive) "Earpiece Mode Active (Switch to Speaker)" else "Loudspeaker Active (Switch to Earpiece)",
                                tint = if (isEarpieceActive) SuccessMint else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = MidnightSurface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, SubtleBorder)
                    ) {
                        IconButton(
                            onClick = { vrmPickerLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier.testTag("import_vrm_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FileUpload,
                                contentDescription = "Import VRM character",
                                tint = LuminousCyan
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = if (isOrbRunning) LuminousCyan.copy(alpha = 0.22f)
                        else MidnightSurface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, if (isOrbRunning) LuminousCyan else SubtleBorder)
                    ) {
                        IconButton(
                            onClick = {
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
                            modifier = Modifier.testTag("toggle_orb_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BubbleChart,
                                contentDescription = "Toggle Floating Orb",
                                tint = if (isOrbRunning) LuminousCyan else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = if (cameraVisionEnabled) RoseQuartz.copy(alpha = 0.22f)
                        else MidnightSurface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, if (cameraVisionEnabled) RoseQuartz else SubtleBorder)
                    ) {
                        IconButton(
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
                            },
                            modifier = Modifier.testTag("toggle_camera_button")
                        ) {
                            Icon(
                                imageVector = if (cameraVisionEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                                contentDescription = "Toggle Live Camera Vision",
                                tint = if (cameraVisionEnabled) RoseQuartz else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Second row: VRM badge + Live Search badge + optional PiP Camera
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MidnightSurface.copy(alpha = 0.72f)
                    ) {
                        Text(
                            text = vrmStatus,
                            style = MaterialTheme.typography.labelSmall,
                            color = SuccessMint,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    if (config.enableLiveSearch) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MidnightSurface.copy(alpha = 0.72f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Public,
                                    contentDescription = null,
                                    tint = LuminousCyan,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "Live Search",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LuminousCyan
                                )
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MidnightSurface.copy(alpha = 0.72f),
                        modifier = Modifier.clickable { onToggleEarpiece() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (isEarpieceActive) Icons.Rounded.Hearing else Icons.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = if (isEarpieceActive) SuccessMint else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = if (isEarpieceActive) "Earpiece" else "Speaker",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isEarpieceActive) SuccessMint else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (cameraVisionEnabled) {
                    CameraPreviewBox(
                        modifier = Modifier.size(width = 104.dp, height = 140.dp),
                        onPreviewViewReady = { provider -> snapshotProvider = provider }
                    )
                }
            }

            // Automation Task Progress Card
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
                            modifier = Modifier.size(20.dp),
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
                                style = MaterialTheme.typography.bodyMedium,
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
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // Status / Error Banner
            AnimatedVisibility(visible = !statusBanner.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ElevatedGlass.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, RoseQuartz.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = statusBanner.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissBanner, modifier = Modifier.size(32.dp)) {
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

        // Bottom Interactive Controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Live Transcript / Last Mira Reply + Expandable History
            val latestAi = messages.lastOrNull { !it.isUser }
            AnimatedVisibility(visible = showChatHistory && messages.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MidnightSurface.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, SubtleBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .heightIn(max = 220.dp)
                ) {
                    LazyColumn(
                        state = chatListState,
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (msg.isUser) LuminousCyan.copy(alpha = 0.18f) else ElevatedGlass
                                ) {
                                    Text(
                                        text = msg.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isListening || isThinking || latestAi != null) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MidnightSurface.copy(alpha = 0.84f),
                    border = BorderStroke(1.dp, SubtleBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = when {
                                    isListening -> "শুনছি... ${partialTranscript.ifBlank { "কথা বলো" }}"
                                    isThinking -> "মিরা ভাবছে..."
                                    isSpeaking -> "মিরা কথা বলছে..."
                                    else -> "মিরা"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isListening) LuminousCyan else RoseQuartz
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isSpeaking) {
                                    TextButton(onClick = onStopSpeaking) {
                                        Text("Mute", color = WarningAmber)
                                    }
                                }
                                if (messages.isNotEmpty()) {
                                    IconButton(
                                        onClick = { showChatHistory = !showChatHistory },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (showChatHistory) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                                            contentDescription = "Toggle chat history"
                                        )
                                    }
                                }
                            }
                        }

                        if (!isListening && !isThinking && latestAi != null) {
                            Text(
                                text = latestAi.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (latestAi.searchSources.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Sources: ${latestAi.searchSources.joinToString(" | ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LuminousCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 3D Action / Pose Quick Controls
            val quickPoses = remember {
                listOf(
                    AvatarPose.STAND,
                    AvatarPose.SIT,
                    AvatarPose.WALK,
                    AvatarPose.DANCE,
                    AvatarPose.WAVE,
                    AvatarPose.SPIN,
                    AvatarPose.SHY,
                    AvatarPose.THINK
                )
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(quickPoses) { pose ->
                    val selected = currentPose == pose
                    AssistChip(
                        onClick = { onSelectPose(pose) },
                        label = { Text(pose.label) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = if (selected) LuminousCyan.copy(alpha = 0.24f)
                            else MidnightSurface.copy(alpha = 0.78f),
                            labelColor = if (selected) LuminousCyan else MaterialTheme.colorScheme.onSurface
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (selected) LuminousCyan else SubtleBorder
                        ),
                        modifier = Modifier.testTag("pose_chip_${pose.jsName}")
                    )
                }
            }

            // Voice Call Orb Mic + Text Input Dock
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val pulseTransition = rememberInfiniteTransition(label = "micPulse")
                val basePulse by pulseTransition.animateFloat(
                    initialValue = 1f,
                    targetValue = 1.12f,
                    animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
                    label = "pulseScale"
                )
                val activeScale = if (isListening) (1f + micLevel * 0.25f) else if (isSpeaking) basePulse else 1f

                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .scale(activeScale)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                if (isListening) listOf(LuminousCyan, VelvetViolet)
                                else if (isSpeaking) listOf(RoseQuartz, VelvetViolet)
                                else listOf(ElevatedGlass, MidnightSurface)
                            )
                        )
                        .clickable {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) onToggleVoice(snapshotProvider)
                            else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                        .testTag("voice_call_mic_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when {
                            isListening -> Icons.Rounded.GraphicEq
                            isSpeaking -> Icons.Rounded.MicOff
                            else -> Icons.Rounded.Mic
                        },
                        contentDescription = "Voice Call Mic",
                        tint = if (isListening || isSpeaking) ObsidianNight else LuminousCyan,
                        modifier = Modifier.size(26.dp)
                    )
                }

                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    placeholder = { Text("মিরাকে বলুন বা ফোনের কাজ দিন...") },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LuminousCyan,
                        unfocusedBorderColor = SubtleBorder,
                        focusedContainerColor = MidnightSurface.copy(alpha = 0.9f),
                        unfocusedContainerColor = MidnightSurface.copy(alpha = 0.82f)
                    ),
                    trailingIcon = {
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
                                contentDescription = "Send command",
                                tint = LuminousCyan
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_command_input")
                )
            }
        }
    }
}
