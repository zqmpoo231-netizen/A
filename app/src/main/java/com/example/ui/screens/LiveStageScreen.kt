package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.ai.LiveCallStatus
import com.example.automation.AutomationState
import com.example.data.ImportedPhotoAsset
import com.example.data.MiraConfig
import com.example.data.MiraLanguage
import com.example.data.MiraMode
import com.example.overlay.MiraOrbService
import com.example.photo.PhotoBodyStageView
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LiveStageScreen(
    config: MiraConfig,
    activePhoto: ImportedPhotoAsset?,
    activePhotoFile: File?,
    getPhotoFile: (String) -> File?,
    isAnalyzingPhoto: Boolean,
    analyzingPhotoTitle: String,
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
    onSelectActivePhoto: (String) -> Unit,
    onSendMessage: (String, Bitmap?) -> Unit,
    onToggleLiveCall: ((() -> Bitmap?)?) -> Unit,
    onToggleCallMute: () -> Unit,
    onToggleEarpiece: () -> Unit,
    onToggleCamera: (Boolean) -> Unit,
    onRegisterCameraProvider: ((() -> Bitmap?)?) -> Unit,
    onSendLiveCameraFrame: () -> Unit,
    onImportPhotoUris: (List<Uri>) -> Unit,
    onReanalyzePhoto: (String) -> Unit,
    onDeletePhoto: (String) -> Unit,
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
    val showOrbOnly = config.isOrbOnlyMode || activePhoto == null || activePhotoFile == null

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12)
    ) { uris ->
        if (uris.isNotEmpty()) onImportPhotoUris(uris)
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
        // 1. Center Multi-Color Hero Aurora Orb OR Real Pixel-Mesh Photo Body Companion Stage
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
            PhotoBodyStageView(
                photoAsset = activePhoto,
                photoFile = activePhotoFile,
                isSpeaking = isSpeaking,
                isListening = isLiveCallActive && !isMicMuted && !isSpeaking,
                speechIntensity = speechIntensity,
                reduceMotion = config.reduceMotion,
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
                    border = BorderStroke(1.dp, SubtleBorder),
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(
                        onClick = { showStageToolsSheet = true },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("open_stage_tools_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Photo Library and Stage Tools",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isAnalyzingPhoto) {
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
                                "AI आपकी फोटो और होंठ-आंखें पहचान रही है ($analyzingPhotoTitle)..."
                            } else {
                                "AI ছবির সাজ, চোখ ও ঠোঁট নিখুঁতভাবে চিনে নিচ্ছে ($analyzingPhotoTitle)..."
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
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissBanner) {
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
                            modifier = Modifier.size(48.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (textInput.isNotBlank()) {
                                        val msg = textInput
                                        textInput = ""
                                        onSendMessage(msg, snapshotProvider?.invoke())
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("send_message_button")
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

                // Slim bottom quick pills (Chat, Photos, Camera)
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
                        icon = if (config.importedPhotos.isEmpty()) Icons.Rounded.AddPhotoAlternate else Icons.Rounded.Collections,
                        label = when {
                            config.importedPhotos.isEmpty() -> if (isHindi) "फोटो जोड़ें" else "ছবি যোগ"
                            else -> if (isHindi) "${config.importedPhotos.size} फोटो" else "${config.importedPhotos.size}টি ছবি"
                        },
                        active = !showOrbOnly,
                        tag = "quick_photo_chip",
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
                    .heightIn(max = 560.dp)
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
                        text = if (isHindi) "Mira फोटो बॉडी लाइब्रेरी" else "মীরার সাজ ও ফটো লাইব্রেরি",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${config.importedPhotos.size}টি ছবি",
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
                            "कोई भी छोटी या बड़ी फोटो जोड़ें — ऐप के अंदर सुरक्षित रहेगी (गैलरी से डिलीट करने पर भी चलेगी)। AI खुद चेहरा, आंख, होंठ और कपड़े पहचानकर उसी फोटो से असली लिप-सिंक, पलक झपकाना और हल्की बॉडी हलचल करेगी।"
                        } else {
                            "যেকোনো ছোট বা বড় ছবি যোগ করুন — ছবিগুলো অ্যাপের ভেতরেই নিরাপদে জমা থাকবে (ফোনের গ্যালারি থেকে ডিলিট করলেও চলবে)। AI নিজেই প্রতিটি ছবির পোশাক, চোখ ও ঠোঁট চিনে ফটোর আসল মুখ দিয়েই লিপ-সিংক, চোখের পলক ও শরীর দোলানো চালাবে!"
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
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_photo_button")
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, tint = LuminousCyan)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isHindi) "फोटो जोड़ें" else "ছবি যোগ করুন",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (config.importedPhotos.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                onSetUseOrbOnly(!config.useOrbOnly)
                                showStageToolsSheet = false
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toggle_orb_photo_mode_button")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = RoseQuartz)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (config.useOrbOnly) "ফটো বডি চালু" else "Aurora Orb",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (config.importedPhotos.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        config.importedPhotos.forEach { photo ->
                            val isSelected = !config.isOrbOnlyMode && config.resolvedActivePhoto?.id == photo.id
                            val photoFile = remember(photo.id, photo.fileName) { getPhotoFile(photo.id) }
                            var thumbBmp by remember(photo.id, photoFile?.absolutePath) { mutableStateOf<Bitmap?>(null) }

                            LaunchedEffect(photo.id, photoFile?.absolutePath) {
                                thumbBmp = if (photoFile != null && photoFile.exists()) {
                                    withContext(Dispatchers.IO) { decodeThumb(photoFile) }
                                } else null
                            }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) LiaViolet.copy(alpha = 0.22f) else ElevatedGlass,
                                border = BorderStroke(1.dp, if (isSelected) LiaGlowViolet else SubtleBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectActivePhoto(photo.id)
                                        showStageToolsSheet = false
                                    }
                                    .testTag("photo_item_${photo.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(ObsidianNight),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val bmp = thumbBmp
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = photo.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(Icons.Rounded.Collections, contentDescription = null, tint = LuminousCyan)
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = photo.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (isSelected) {
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Icon(
                                                    imageVector = Icons.Rounded.CheckCircle,
                                                    contentDescription = "Active look",
                                                    tint = SuccessMint,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = photo.outfitSummary,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = when {
                                                photo.analyzedByAi && photo.rig.hasFace -> "✓ AI চেনা + লিপ-সিংক ও চোখের পলক রেডি"
                                                photo.analyzedByAi -> "✓ AI চেনা (বডি ও নিঃশ্বাস রেডি)"
                                                else -> "AI বিশ্লেষণ বাকি (রিফ্রেশ ট্যাপ করুন)"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (photo.analyzedByAi) SuccessMint else WarningAmber
                                        )
                                    }
                                    IconButton(
                                        onClick = { onReanalyzePhoto(photo.id) },
                                        modifier = Modifier.testTag("reanalyze_photo_${photo.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "Re-analyze photo with AI",
                                            tint = LuminousCyan,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeletePhoto(photo.id) },
                                        modifier = Modifier.testTag("delete_photo_${photo.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete photo",
                                            tint = RoseQuartz,
                                            modifier = Modifier.size(18.dp)
                                        )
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

private fun decodeThumb(file: File): Bitmap? {
    return runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        var sample = 1
        while ((opts.outWidth / sample) > 220 || (opts.outHeight / sample) > 220) {
            sample *= 2
        }
        BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample }
        )
    }.getOrNull()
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
