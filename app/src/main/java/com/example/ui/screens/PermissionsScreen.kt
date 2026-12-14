package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.ElevatedGlass
import com.example.ui.theme.LuminousCyan
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.ObsidianNight
import com.example.ui.theme.RoseQuartz
import com.example.ui.theme.SubtleBorder
import com.example.ui.theme.SuccessMint
import com.example.ui.theme.VelvetViolet

@Composable
fun PermissionsScreen(
    isAccessibilityConnected: Boolean,
    onContinueToMira: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var micGranted by remember { mutableStateOf(hasPermission(context, Manifest.permission.RECORD_AUDIO)) }
    var camGranted by remember { mutableStateOf(hasPermission(context, Manifest.permission.CAMERA)) }
    var notifGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            } else true
        )
    }
    var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                micGranted = hasPermission(context, Manifest.permission.RECORD_AUDIO)
                camGranted = hasPermission(context, Manifest.permission.CAMERA)
                notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                } else true
                overlayGranted = Settings.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        micGranted = it
    }
    val camLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        camGranted = it
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notifGranted = it
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(ObsidianNight, ColorGradientMid, ObsidianNight)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "পারমিশন সেটআপ",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "মিরা যেন আপনার কথা শুনতে, ক্যামেরা দেখতে, ফ্লোটিং অরব দেখাতে এবং ফোনের সব কাজ করতে পারে সেজন্য নিচের পারমিশনগুলো অন করুন।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(4.dp))

                PermissionRowCard(
                    icon = Icons.Rounded.Mic,
                    title = "Microphone (মাইক্রোফোন)",
                    description = "লাইভ ভয়েস কল ও বাংলা/ইংরেজি কথা শোনার জন্য",
                    isGranted = micGranted,
                    accentColor = LuminousCyan,
                    buttonTag = "grant_mic_button",
                    onRequest = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                )

                PermissionRowCard(
                    icon = Icons.Rounded.CameraAlt,
                    title = "Camera (ক্যামেরা)",
                    description = "লাইভ কলের সময় মিরা যেন আপনার আশেপাশে দেখতে পায়",
                    isGranted = camGranted,
                    accentColor = RoseQuartz,
                    buttonTag = "grant_camera_button",
                    onRequest = { camLauncher.launch(Manifest.permission.CAMERA) }
                )

                PermissionRowCard(
                    icon = Icons.Rounded.Layers,
                    title = "Floating Orb (Display Over Apps)",
                    description = "স্ক্রিনের যেকোনো জায়গায় সরানো যায় এমন অরব রাখার জন্য",
                    isGranted = overlayGranted,
                    accentColor = VelvetViolet,
                    buttonTag = "grant_overlay_button",
                    onRequest = {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        )
                        context.startActivity(intent)
                    }
                )

                PermissionRowCard(
                    icon = Icons.Rounded.AccessibilityNew,
                    title = "Accessibility (ফোন কন্ট্রোল)",
                    description = "অ্যাপ খোলা, স্ক্রল করা ও স্ক্রিন দেখে বড় কাজ সম্পন্ন করার জন্য",
                    isGranted = isAccessibilityConnected,
                    accentColor = LuminousCyan,
                    buttonTag = "grant_accessibility_button",
                    onRequest = {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    PermissionRowCard(
                        icon = Icons.Rounded.NotificationsActive,
                        title = "Notifications (নোটিফিকেশন)",
                        description = "ব্যাকগ্রাউন্ড অরব সার্ভিস সচল রাখার জন্য",
                        isGranted = notifGranted,
                        accentColor = RoseQuartz,
                        buttonTag = "grant_notifications_button",
                        onRequest = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = onContinueToMira,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LuminousCyan,
                        contentColor = ObsidianNight
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("launch_mira_stage_button")
                ) {
                    Text(
                        text = "মিরা চালু করুন (Launch Mira)",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null
                    )
                }
            }
        }
    }
}

private val ColorGradientMid = androidx.compose.ui.graphics.Color(0xFF15102E)

@Composable
private fun PermissionRowCard(
    icon: ImageVector,
    title: String,
    description: String,
    isGranted: Boolean,
    accentColor: androidx.compose.ui.graphics.Color,
    buttonTag: String,
    onRequest: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MidnightSurface,
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = if (isGranted) SuccessMint.copy(alpha = 0.55f) else SubtleBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(
                        if (isGranted) SuccessMint.copy(alpha = 0.16f)
                        else ElevatedGlass
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isGranted) Icons.Rounded.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (isGranted) SuccessMint else accentColor
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isGranted) {
                Text(
                    text = "চালু",
                    style = MaterialTheme.typography.labelLarge,
                    color = SuccessMint
                )
            } else {
                OutlinedButton(
                    onClick = onRequest,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag(buttonTag)
                ) {
                    Text("Allow")
                }
            }
        }
    }
}

private fun hasPermission(context: Context, permission: String): Boolean {
    return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
