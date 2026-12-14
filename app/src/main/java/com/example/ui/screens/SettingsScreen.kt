package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.automation.AutomationState
import com.example.data.MemoryFact
import com.example.data.MiraConfig
import com.example.data.MiraSweetVoice
import com.example.data.VrmCharacterInfo
import com.example.overlay.MiraOrbService
import com.example.ui.theme.ElevatedGlass
import com.example.ui.theme.LuminousCyan
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.ObsidianNight
import com.example.ui.theme.RoseQuartz
import com.example.ui.theme.SubtleBorder
import com.example.ui.theme.SuccessMint
import com.example.ui.theme.VelvetViolet

@Composable
fun SettingsScreen(
    config: MiraConfig,
    memoryFacts: List<MemoryFact>,
    isAccessibilityConnected: Boolean,
    isOrbRunning: Boolean,
    automationState: AutomationState,
    onImportVrmUri: (Uri) -> Unit,
    onSelectCharacter: (VrmCharacterInfo) -> Unit,
    onDeleteCharacter: (String) -> Unit,
    onSelectSweetVoice: (MiraSweetVoice) -> Unit,
    onUpdateVoiceAndSearch: (
        enableLiveSearch: Boolean,
        enableAutoSpeak: Boolean,
        voicePitch: Float,
        voiceSpeed: Float,
        selectedModel: String
    ) -> Unit,
    onToggleEarpiece: () -> Unit,
    onToggleAutoProximity: (Boolean) -> Unit,
    onAddManualMemory: (String) -> Unit,
    onDeleteMemoryFact: (String) -> Unit,
    onClearAllMemories: () -> Unit,
    onClearChat: () -> Unit,
    onRefreshModels: () -> Unit,
    onStartAutomationGoal: (String) -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenApiSetup: () -> Unit
) {
    val context = LocalContext.current
    val vrmPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportVrmUri(uri)
    }

    var liveSearch by remember(config.enableLiveSearch) { mutableStateOf(config.enableLiveSearch) }
    var autoSpeak by remember(config.enableAutoSpeak) { mutableStateOf(config.enableAutoSpeak) }
    var pitch by remember(config.voicePitch) { mutableFloatStateOf(config.voicePitch) }
    var speed by remember(config.voiceSpeed) { mutableFloatStateOf(config.voiceSpeed) }
    var taskDraft by remember { mutableStateOf("") }
    var memoryDraft by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianNight)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 580.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "সেটিংস ও মেমোরি",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            // 1. Sweet & Cute Voices Only
            SettingsSectionCard(title = "মিরার মিষ্টি ও কিউট কণ্ঠ (Voices)") {
                Text(
                    text = "লাইভ কলের জন্য শুধুমাত্র মিষ্টি ও কিউট মেয়েলি কণ্ঠ বেছে নিন:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                MiraSweetVoice.entries.forEach { voice ->
                    val selected = config.sweetVoice == voice
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) RoseQuartz.copy(alpha = 0.16f) else ElevatedGlass,
                        border = BorderStroke(1.dp, if (selected) RoseQuartz else SubtleBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectSweetVoice(voice) }
                            .testTag("sweet_voice_${voice.apiVoiceName.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = if (selected) RoseQuartz else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = voice.displayTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = voice.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 2. Persistent Long-Term Memory Bank
            SettingsSectionCard(title = "লং-টার্ম মেমোরি (মিরা যা মনে রাখবে)") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(imageVector = Icons.Rounded.Psychology, contentDescription = null, tint = VelvetViolet)
                    Text(
                        text = "আপনার কথা, পছন্দ ও আগের আড্ডা মিরা অটোমেটিক মনে রাখে—অ্যাপ বন্ধ করলেও ভুলে না।",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = memoryDraft,
                    onValueChange = { memoryDraft = it },
                    label = { Text("নতুন কিছু মনে রাখতে দিন") },
                    placeholder = { Text("যেমন: আমার জন্মদিন ১২ মে / আমাকে সোনা ডাকবে") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (memoryDraft.isNotBlank()) {
                                onAddManualMemory(memoryDraft)
                                memoryDraft = ""
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("মেমোরিতে যোগ করুন")
                    }
                    OutlinedButton(
                        onClick = onClearChat,
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("চ্যাট মুছুন")
                    }
                }

                if (memoryFacts.isEmpty()) {
                    Text(
                        text = "এখনো কোনো আলাদা মেমোরি সেভ হয়নি—কথা বললেই মিরা নিজে থেকেই মনে রাখবে।",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    memoryFacts.take(12).forEach { fact ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ElevatedGlass,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "• ${fact.fact}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { onDeleteMemoryFact(fact.id) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete memory",
                                        tint = RoseQuartz
                                    )
                                }
                            }
                        }
                    }
                    TextButton(onClick = onClearAllMemories) {
                        Text("সব মেমোরি পরিষ্কার করুন", color = RoseQuartz)
                    }
                }
            }

            // 3. 3D VRM Characters
            SettingsSectionCard(title = "৩ডি ক্যারেক্টার (.vrm)") {
                Text(
                    text = "ফোনের Downloads ফোল্ডার থেকে আপনার .vrm ফাইল লোড করে মিরার চেহারা ও ৩ডি অ্যানিমেশন বদলান।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                config.allCharacters.forEach { character ->
                    val selected = character.id == config.selectedCharacterId
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) LuminousCyan.copy(alpha = 0.14f) else ElevatedGlass,
                        border = BorderStroke(1.dp, if (selected) LuminousCyan else SubtleBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clickable { onSelectCharacter(character) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = if (selected) LuminousCyan else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = character.displayName,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (!character.isBuiltIn) {
                                IconButton(onClick = { onDeleteCharacter(character.id) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete VRM character",
                                        tint = RoseQuartz
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = { vrmPicker.launch(arrayOf("*/*")) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_import_vrm_button")
                ) {
                    Icon(imageVector = Icons.Rounded.Add, contentDescription = null, tint = LuminousCyan)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("নতুন .vrm ফাইল যোগ করুন", color = LuminousCyan)
                }
            }

            // 4. Voice, Audio Output, Search & Auto-Resolved Models
            SettingsSectionCard(title = "অডিও, লাইভ সার্চ ও সার্ভার মডেল") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Google Live Search", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "তথ্য খুঁজতে সরাসরি রিয়েল-টাইম ওয়েব সার্চ ব্যবহার করবে",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = liveSearch,
                        onCheckedChange = {
                            liveSearch = it
                            onUpdateVoiceAndSearch(liveSearch, autoSpeak, pitch, speed, "auto")
                        },
                        modifier = Modifier.testTag("live_search_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Speak (Fallback TTS)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "টেক্সট মেসেজের উত্তরও মুখে শোনাবে",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoSpeak,
                        onCheckedChange = {
                            autoSpeak = it
                            onUpdateVoiceAndSearch(liveSearch, autoSpeak, pitch, speed, "auto")
                        },
                        modifier = Modifier.testTag("auto_speak_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("কানের স্পিকার (Earpiece Mode)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "লাউডস্পিকার বন্ধ করে ফোন কানে ধরে কথা বলার মোড",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.isEarpieceMode,
                        onCheckedChange = { onToggleEarpiece() },
                        modifier = Modifier.testTag("settings_earpiece_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto Ear-Sensor (Proximity)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "ফোন কানে নিলেই অটোমেটিক কানের স্পিকারে চলে যাবে",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.autoEarpieceOnProximity,
                        onCheckedChange = { onToggleAutoProximity(it) },
                        modifier = Modifier.testTag("settings_proximity_switch")
                    )
                }

                Text("Fallback TTS Pitch: ${"%.2f".format(pitch)}", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = pitch,
                    onValueChange = { pitch = it },
                    onValueChangeFinished = {
                        onUpdateVoiceAndSearch(liveSearch, autoSpeak, pitch, speed, "auto")
                    },
                    valueRange = 0.85f..1.45f
                )

                Text("Fallback TTS Speed: ${"%.2f".format(speed)}", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = speed,
                    onValueChange = { speed = it },
                    onValueChangeFinished = {
                        onUpdateVoiceAndSearch(liveSearch, autoSpeak, pitch, speed, "auto")
                    },
                    valueRange = 0.8f..1.3f
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ElevatedGlass,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-Detected Models",
                                style = MaterialTheme.typography.labelLarge,
                                color = LuminousCyan
                            )
                            Text(
                                text = "Chat: ${config.resolvedChatModel.ifBlank { "Auto" }} • Live: ${config.resolvedLiveModel.ifBlank { "Auto" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = onRefreshModels) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh available models",
                                tint = LuminousCyan
                            )
                        }
                    }
                }
            }

            // 5. Phone Automation & Floating Orb
            SettingsSectionCard(title = "ফোন অটোমেশন ও ফ্লোটিং অরব") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AccessibilityNew,
                            contentDescription = null,
                            tint = if (isAccessibilityConnected) SuccessMint else RoseQuartz
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isAccessibilityConnected) "Device Agent: চালু" else "Device Agent: বন্ধ",
                            color = if (isAccessibilityConnected) SuccessMint else RoseQuartz,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                    ) {
                        Text("Settings")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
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
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isOrbRunning) RoseQuartz else VelvetViolet,
                            contentColor = ObsidianNight
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_orb_toggle")
                    ) {
                        Icon(imageVector = Icons.Rounded.BubbleChart, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isOrbRunning) "অরব বন্ধ করুন" else "অরব চালু করুন", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onOpenPermissions,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(imageVector = Icons.Rounded.Security, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Permissions")
                    }
                }

                OutlinedTextField(
                    value = taskDraft,
                    onValueChange = { taskDraft = it },
                    label = { Text("ফোনের যেকোনো কাজ লিখে টেস্ট করুন") },
                    placeholder = { Text("যেমন: Settings খুলে অ্যাপগুলোর cache clear করো") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        if (taskDraft.isNotBlank()) {
                            onStartAutomationGoal(taskDraft)
                            taskDraft = ""
                        }
                    },
                    enabled = !automationState.isRunning,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(imageVector = Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("কাজ শুরু করুন")
                }

                if (automationState.logs.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ElevatedGlass,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = automationState.logs.takeLast(5).joinToString("\n"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            // 6. API Key Card
            SettingsSectionCard(title = "Gemini API Key") {
                val masked = if (config.apiKey.length > 10) {
                    "${config.apiKey.take(6)}••••••••${config.apiKey.takeLast(4)}"
                } else "Not set"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(imageVector = Icons.Rounded.Key, contentDescription = null, tint = LuminousCyan)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = masked, style = MaterialTheme.typography.bodyLarge)
                    }
                    OutlinedButton(
                        onClick = onOpenApiSetup,
                        modifier = Modifier.testTag("change_api_key_button")
                    ) {
                        Text("Change Key")
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MidnightSurface,
        border = BorderStroke(1.dp, SubtleBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = LuminousCyan
            )
            content()
        }
    }
}
