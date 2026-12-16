package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.automation.AutomationState
import com.example.data.MemoryFact
import com.example.data.MiraConfig
import com.example.data.MiraLanguage
import com.example.data.MiraOrbStyle
import com.example.data.MiraResponseStyle
import com.example.data.MiraSweetVoice
import com.example.data.MiraThemeStyle
import com.example.data.MiraVoiceFilter
import com.example.overlay.MiraOrbService
import com.example.ui.theme.ElevatedGlass
import com.example.ui.theme.LiaGlowViolet
import com.example.ui.theme.LiaViolet
import com.example.ui.theme.LuminousCyan
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.ObsidianNight
import com.example.ui.theme.RoseQuartz
import com.example.ui.theme.SubtleBorder
import com.example.ui.theme.SuccessMint

@Composable
private fun SubScreenScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    BackHandler(onBack = onBack)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MidnightSurface,
                    border = BorderStroke(1.dp, SubtleBorder),
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("subscreen_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            content()
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SubSectionCard(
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
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = LiaGlowViolet
            )
            content()
        }
    }
}

@Composable
fun ConnectionsSubScreen(
    config: MiraConfig,
    onOpenApiSetup: () -> Unit,
    onRefreshModels: () -> Unit,
    onBack: () -> Unit
) {
    SubScreenScaffold(title = "Connections", onBack = onBack) {
        SubSectionCard(title = "Gemini API Key") {
            val masked = if (config.apiKey.length > 10) {
                "${config.apiKey.take(6)}••••••••${config.apiKey.takeLast(4)}"
            } else "Not configured"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Key, contentDescription = null, tint = LuminousCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = masked, style = MaterialTheme.typography.bodyLarge)
                }
                OutlinedButton(
                    onClick = onOpenApiSetup,
                    modifier = Modifier.testTag("change_api_key_button")
                ) {
                    Text(if (config.apiKey.isBlank()) "Add Key" else "Change Key")
                }
            }
        }

        SubSectionCard(title = "Auto-Detected Gemini Models") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Chat: ${config.resolvedChatModel.ifBlank { "Auto" }}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Live Voice: ${config.resolvedLiveModel.ifBlank { "Auto" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SuccessMint
                    )
                }
                IconButton(onClick = onRefreshModels) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh models", tint = LuminousCyan)
                }
            }
        }
    }
}

@Composable
fun VoiceAndLanguageSubScreen(
    config: MiraConfig,
    previewingVoice: MiraSweetVoice?,
    previewingFilter: MiraVoiceFilter?,
    isLoadingVoicePreview: Boolean,
    voicePreviewError: String?,
    onSetAssistantName: (String) -> Unit,
    onSelectLanguage: (MiraLanguage) -> Unit,
    onSelectResponseStyle: (MiraResponseStyle) -> Unit,
    onSelectSweetVoice: (MiraSweetVoice) -> Unit,
    onPreviewSweetVoice: (MiraSweetVoice) -> Unit,
    onSelectVoiceFilter: (MiraVoiceFilter) -> Unit,
    onPreviewVoiceFilter: (MiraVoiceFilter) -> Unit,
    onUpdateVoiceAndSearch: (
        enableLiveSearch: Boolean,
        enableAutoSpeak: Boolean,
        voicePitch: Float,
        voiceSpeed: Float,
        selectedModel: String
    ) -> Unit,
    onSetVoiceVolume: (Float) -> Unit,
    onToggleEarpiece: () -> Unit,
    onToggleAutoProximity: (Boolean) -> Unit,
    onSetListenOnOpen: (Boolean) -> Unit,
    onOpenModes: () -> Unit,
    onBack: () -> Unit
) {
    var nameDraft by remember(config.assistantName) { mutableStateOf(config.assistantName) }
    var speed by remember(config.voiceSpeed) { mutableFloatStateOf(config.voiceSpeed) }
    var volume by remember(config.voiceVolume) { mutableFloatStateOf(config.voiceVolume) }

    SubScreenScaffold(title = "Voice & language", onBack = onBack) {
        // Assistant Name
        SubSectionCard(title = "Assistant name") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LiaGlowViolet,
                        unfocusedBorderColor = SubtleBorder
                    ),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { onSetAssistantName(nameDraft) },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Save")
                }
            }
        }

        // Personality link
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MidnightSurface,
            border = BorderStroke(1.dp, SubtleBorder),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenModes)
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(LiaViolet),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Personality", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = config.selectedMode.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
            }
        }

        // STRICTLY ONLY বাংলা & हिन्दी
        SubSectionCard(title = "Language (শুধুমাত্র বাংলা এবং हिन्दी)") {
            MiraLanguage.entries.forEach { lang ->
                val selected = config.selectedLanguage == lang
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) LiaViolet.copy(alpha = 0.22f) else ElevatedGlass,
                    border = BorderStroke(1.dp, if (selected) LiaGlowViolet else SubtleBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectLanguage(lang) }
                        .testTag("lang_option_${lang.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                            tint = if (selected) LiaGlowViolet else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = lang.title,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        if (selected) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = LiaGlowViolet)
                        }
                    }
                }
            }
        }

        // Response Style
        SubSectionCard(title = "Response style") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiraResponseStyle.entries.forEach { style ->
                    val selected = config.responseStyle == style
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) LiaViolet.copy(alpha = 0.24f) else ElevatedGlass,
                        border = BorderStroke(1.dp, if (selected) LiaGlowViolet else SubtleBorder),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelectResponseStyle(style) }
                    ) {
                        Text(
                            text = style.title.substringBefore(" "),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp)
                        )
                    }
                }
            }
        }

        // Sweet & Cute Female Voices ONLY with Preview Play Button
        SubSectionCard(title = "Sweet & Cute Voices (Tap ▶ to listen)") {
            if (!voicePreviewError.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = RoseQuartz.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, RoseQuartz.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = voicePreviewError,
                        style = MaterialTheme.typography.labelSmall,
                        color = RoseQuartz,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
            MiraSweetVoice.entries.forEach { voice ->
                val selected = config.sweetVoice == voice
                val isPreviewing = previewingVoice == voice
                val isPreparing = isPreviewing && isLoadingVoicePreview
                Surface(
                    shape = RoundedCornerShape(16.dp),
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
                            Text(voice.displayTitle, style = MaterialTheme.typography.titleMedium)
                            Text(
                                voice.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (isPreviewing) RoseQuartz else LiaViolet.copy(alpha = 0.3f),
                            modifier = Modifier.size(48.dp)
                        ) {
                            IconButton(
                                onClick = { onPreviewSweetVoice(voice) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("preview_voice_${voice.apiVoiceName.lowercase()}")
                            ) {
                                if (isPreparing) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (isPreviewing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                        contentDescription = "Preview ${voice.apiVoiceName}",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Cute & Sweet Real-Time Voice Filters
        SubSectionCard(title = "Cute & Sweet Voice Filters (ভয়েস ফিল্টার)") {
            Text(
                text = "যেকোনো ফিল্টার বেছে ▶ চাপলে সাথে সাথে কিউট ও মিষ্টি কণ্ঠে প্রিভিউ শোনাবে — লাইভ কল ও চ্যাটে অটোমেটিক কাজ করবে।",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            MiraVoiceFilter.entries.forEach { filter ->
                val selected = config.voiceFilter == filter
                val isPreviewing = previewingFilter == filter
                val isPreparing = isPreviewing && isLoadingVoicePreview
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) LuminousCyan.copy(alpha = 0.14f) else ElevatedGlass,
                    border = BorderStroke(1.dp, if (selected) LuminousCyan else SubtleBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectVoiceFilter(filter) }
                        .testTag("voice_filter_${filter.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = if (selected) LuminousCyan else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(filter.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                filter.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (isPreviewing) LuminousCyan else LiaViolet.copy(alpha = 0.3f),
                            modifier = Modifier.size(48.dp)
                        ) {
                            IconButton(
                                onClick = { onPreviewVoiceFilter(filter) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("preview_filter_${filter.id}")
                            ) {
                                if (isPreparing) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (isPreviewing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                        contentDescription = "Preview filter ${filter.id}",
                                        tint = if (isPreviewing) ObsidianNight else Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sliders & Call Toggles
        SubSectionCard(title = "Audio & Call Behavior") {
            Text("Voice speed: ${"%.2f".format(speed)}x", style = MaterialTheme.typography.labelLarge)
            Slider(
                value = speed,
                onValueChange = { speed = it },
                onValueChangeFinished = {
                    onUpdateVoiceAndSearch(
                        config.enableLiveSearch,
                        config.enableAutoSpeak,
                        config.voicePitch,
                        speed,
                        config.selectedModel
                    )
                },
                valueRange = 0.8f..1.3f
            )

            Text("Voice volume: ${(volume * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
            Slider(
                value = volume,
                onValueChange = { volume = it },
                onValueChangeFinished = { onSetVoiceVolume(volume) },
                valueRange = 0.2f..1.0f
            )

            ToggleRow(
                title = "কানের স্পিকার (Earpiece Mode)",
                subtitle = "ফোন কানে ধরে ব্যক্তিগতভাবে কথা বলার মোড",
                checked = config.isEarpieceMode,
                tag = "settings_earpiece_switch",
                onCheckedChange = { onToggleEarpiece() }
            )
            ToggleRow(
                title = "Auto Ear-Sensor (Proximity)",
                subtitle = "ফোন কানে নিলেই অটোমেটিক কানের স্পিকারে যাবে",
                checked = config.autoEarpieceOnProximity,
                tag = "settings_proximity_switch",
                onCheckedChange = onToggleAutoProximity
            )
            ToggleRow(
                title = "Listen when app opens",
                subtitle = "অ্যাপ খোলার সাথে সাথে লাইভ কল শুরু করবে",
                checked = config.listenOnOpen,
                tag = "settings_listen_on_open_switch",
                onCheckedChange = onSetListenOnOpen
            )
            ToggleRow(
                title = "Auto-Speak Text Replies",
                subtitle = "টেক্সট চ্যাটের উত্তরও কণ্ঠে শোনাবে",
                checked = config.enableAutoSpeak,
                tag = "auto_speak_switch",
                onCheckedChange = {
                    onUpdateVoiceAndSearch(
                        config.enableLiveSearch,
                        it,
                        config.voicePitch,
                        speed,
                        config.selectedModel
                    )
                }
            )
            ToggleRow(
                title = "Google Live Search",
                subtitle = "রিয়েল-টাইম ওয়েব সার্চ যুক্ত রাখবে",
                checked = config.enableLiveSearch,
                tag = "live_search_switch",
                onCheckedChange = {
                    onUpdateVoiceAndSearch(
                        it,
                        config.enableAutoSpeak,
                        config.voicePitch,
                        speed,
                        config.selectedModel
                    )
                }
            )
        }
    }
}

@Composable
fun LookAndFeelSubScreen(
    config: MiraConfig,
    onSetThemeStyle: (MiraThemeStyle) -> Unit,
    onSetOrbStyle: (MiraOrbStyle) -> Unit,
    onSetReduceMotion: (Boolean) -> Unit,
    onSetUseOrbOnly: (Boolean) -> Unit,
    onSelectActivePhoto: (String) -> Unit,
    onReanalyzePhoto: (String) -> Unit,
    onDeletePhoto: (String) -> Unit,
    onImportPhotoUris: (List<Uri>) -> Unit,
    onBack: () -> Unit
) {
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12)
    ) { uris ->
        if (uris.isNotEmpty()) onImportPhotoUris(uris)
    }

    SubScreenScaffold(title = "Look & feel", onBack = onBack) {
        SubSectionCard(title = "Theme") {
            MiraThemeStyle.entries.forEach { style ->
                val selected = config.themeStyle == style
                SelectableRow(
                    icon = Icons.Rounded.Palette,
                    label = style.title,
                    selected = selected,
                    onClick = { onSetThemeStyle(style) }
                )
            }
        }

        SubSectionCard(title = "Orb style") {
            MiraOrbStyle.entries.forEach { style ->
                val selected = config.orbStyle == style
                SelectableRow(
                    icon = Icons.Rounded.AutoAwesome,
                    label = style.title,
                    selected = selected,
                    onClick = { onSetOrbStyle(style) }
                )
            }
        }

        SubSectionCard(title = "Home Companion (Aurora Orb & AI ফটো বডি)") {
            Text(
                text = "যেকোনো ছোট বা বড় ছবি যোগ করলে সেগুলো অ্যাপের ভেতরেই নিরাপদে থাকবে (গ্যালারি থেকে ডিলিট করলেও চলবে)। AI ছবির পোশাক, চোখ ও মুখ চিনে ফটোর আসল পিক্সেল দিয়েই লিপ-সিংক, চোখের পলক ও বডি মুভমেন্ট চালাবে।",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SelectableRow(
                icon = Icons.Rounded.AutoAwesome,
                label = "Aurora Orb (No Photo)",
                selected = config.isOrbOnlyMode,
                onClick = { onSetUseOrbOnly(true) }
            )

            if (config.importedPhotos.isNotEmpty()) {
                SelectableRow(
                    icon = Icons.Rounded.Collections,
                    label = "AI Photo Body Mode (${config.importedPhotos.size}টি ছবি)",
                    selected = !config.isOrbOnlyMode,
                    onClick = { onSetUseOrbOnly(false) }
                )

                val activeId = config.resolvedActivePhoto?.id
                config.importedPhotos.forEach { photo ->
                    val isActivePhoto = !config.isOrbOnlyMode && activeId == photo.id
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isActivePhoto) LiaViolet.copy(alpha = 0.22f) else ElevatedGlass,
                        border = BorderStroke(1.dp, if (isActivePhoto) LiaGlowViolet else SubtleBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectActivePhoto(photo.id) }
                            .testTag("settings_photo_item_${photo.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isActivePhoto) Icons.Rounded.CheckCircle else Icons.Rounded.Collections,
                                contentDescription = null,
                                tint = if (isActivePhoto) SuccessMint else LuminousCyan
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = photo.title,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Text(
                                    text = photo.outfitSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = when {
                                        photo.analyzedByAi && photo.rig.hasFace -> "✓ AI চেনা + লিপ-সিংক ও চোখের পলক রেডি"
                                        photo.analyzedByAi -> "✓ AI চেনা (বডি ও নিঃশ্বাস রেডি)"
                                        else -> "AI বিশ্লেষণ বাকি (রিফ্রেশ ট্যাপ করুন)"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (photo.analyzedByAi) SuccessMint else RoseQuartz
                                )
                            }
                            IconButton(
                                onClick = { onReanalyzePhoto(photo.id) },
                                modifier = Modifier.testTag("settings_reanalyze_photo_${photo.id}")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Re-analyze photo", tint = LuminousCyan)
                            }
                            IconButton(
                                onClick = { onDeletePhoto(photo.id) },
                                modifier = Modifier.testTag("settings_delete_photo_${photo.id}")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete photo", tint = RoseQuartz)
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_import_photo_button")
            ) {
                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, tint = LuminousCyan)
                Spacer(modifier = Modifier.width(6.dp))
                Text("নতুন ছবি যোগ করুন", color = LuminousCyan)
            }
        }

        SubSectionCard(title = "Animation") {
            ToggleRow(
                title = "Reduce motion",
                subtitle = "Calmer screens with fewer animations",
                checked = config.reduceMotion,
                tag = "reduce_motion_switch",
                onCheckedChange = onSetReduceMotion
            )
        }
    }
}

@Composable
fun MemorySubScreen(
    memoryFacts: List<MemoryFact>,
    onAddManualMemory: (String) -> Unit,
    onDeleteMemoryFact: (String) -> Unit,
    onClearAllMemories: () -> Unit,
    onClearChat: () -> Unit,
    onBack: () -> Unit
) {
    var memoryDraft by remember { mutableStateOf("") }

    SubScreenScaffold(title = "Chats & memory", onBack = onBack) {
        SubSectionCard(title = "লং-টার্ম মেমোরি") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Psychology, contentDescription = null, tint = LiaGlowViolet)
                Text(
                    text = "আপনার কথা, পছন্দ ও আগের আড্ডা অটোমেটিক মনে থাকে।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedTextField(
                value = memoryDraft,
                onValueChange = { memoryDraft = it },
                label = { Text("নতুন কিছু মনে রাখতে দিন") },
                placeholder = { Text("যেমন: আমার জন্মদিন ১২ মে") },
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
                    Text("মেমোরিতে সেভ")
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
                    text = "এখনো আলাদা কোনো মেমোরি নেই — কথা বললেই সেভ হবে।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                memoryFacts.forEach { fact ->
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
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { onDeleteMemoryFact(fact.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = RoseQuartz)
                            }
                        }
                    }
                }
                TextButton(onClick = onClearAllMemories) {
                    Text("সব মেমোরি পরিষ্কার করুন", color = RoseQuartz)
                }
            }
        }
    }
}

@Composable
fun PhoneControlSubScreen(
    isAccessibilityConnected: Boolean,
    isOrbRunning: Boolean,
    automationState: AutomationState,
    onStartAutomationGoal: (String) -> Unit,
    onOpenPermissions: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var taskDraft by remember { mutableStateOf("") }

    SubScreenScaffold(title = "Phone control", onBack = onBack) {
        SubSectionCard(title = "Device Agent & Floating Orb") {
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
                    onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                ) {
                    Text("Enable")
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
                        containerColor = if (isOrbRunning) RoseQuartz else LiaViolet,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_orb_toggle")
                ) {
                    Icon(Icons.Rounded.BubbleChart, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isOrbRunning) "Orb বন্ধ" else "Floating Orb")
                }

                OutlinedButton(
                    onClick = onOpenPermissions,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Security, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Permissions")
                }
            }

            OutlinedTextField(
                value = taskDraft,
                onValueChange = { taskDraft = it },
                label = { Text("যেকোনো ফোনের কাজ লিখে দিন") },
                placeholder = { Text("যেমন: Settings খুলে Wi-Fi দেখাও") },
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
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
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
                        text = automationState.logs.takeLast(6).joinToString("\n"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun AboutSubScreen(
    config: MiraConfig,
    onBack: () -> Unit
) {
    SubScreenScaffold(title = "Privacy & about", onBack = onBack) {
        SubSectionCard(title = "${config.assistantName} AI Companion") {
            Text(
                text = "সংস্করণ ২.০ • AI অ্যানিমেটেড ফটো বডি কম্প্যানিয়ন (লিপ-সিংক ও চোখের পলক), Aurora Orb, রিয়েল-টাইম ভয়েস কল এবং ভিজ্যুয়াল ফোন অটোমেশন।",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "• আপনার Gemini API Key, চ্যাট হিস্ট্রি ও লং-টার্ম মেমোরি শুধুমাত্র আপনার নিজের ফোনের নিরাপদ লোকাল স্টোরেজে সংরক্ষিত থাকে।\n• ভাষা সাপোর্ট: শুধুমাত্র বাংলা এবং हिन्दी।",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun SelectableRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) LiaViolet.copy(alpha = 0.22f) else ElevatedGlass,
        border = BorderStroke(1.dp, if (selected) LiaGlowViolet else SubtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) LiaGlowViolet else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            if (selected) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = LiaGlowViolet)
            }
        }
    }
}
