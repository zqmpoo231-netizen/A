package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MemoryFact
import com.example.data.MiraConfig
import com.example.data.MiraLanguage
import com.example.ui.theme.LiaGlowViolet
import com.example.ui.theme.LiaViolet
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.SubtleBorder
import com.example.ui.theme.SuccessMint
import com.example.ui.theme.WarmGold

@Composable
fun SettingsScreen(
    config: MiraConfig,
    messageCount: Int,
    memoryFacts: List<MemoryFact>,
    isAccessibilityConnected: Boolean,
    isOrbRunning: Boolean,
    onOpenConnections: () -> Unit,
    onOpenVoiceLanguage: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenLookFeel: () -> Unit,
    onOpenModes: () -> Unit,
    onOpenPhoneControl: () -> Unit,
    onOpenAbout: () -> Unit
) {
    val isHindi = config.selectedLanguage == MiraLanguage.HINDI
    val hasKey = config.apiKey.isNotBlank()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isHindi) "सेटिंग्स" else "সেটিংস",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${config.assistantName} • ${config.selectedMode.title}",
                    style = MaterialTheme.typography.bodySmall,
                    color = LiaGlowViolet
                )
            }

            // AI SETTINGS
            SettingsGroupHeader(
                icon = Icons.Rounded.AutoAwesome,
                title = "AI SETTINGS",
                subtitle = if (isHindi) "अपने AI को सेट करें" else "আপনার AI সেটআপ"
            )
            SettingsGroupedCard {
                SettingsRowItem(
                    icon = Icons.Rounded.Key,
                    title = "Connections",
                    subtitle = if (hasKey) "Gemini API Key & Models" else "Gemini API Key যোগ করুন",
                    badgeText = if (hasKey) "Connected" else "Add a key",
                    badgeColor = if (hasKey) SuccessMint else WarmGold,
                    tag = "settings_row_connections",
                    onClick = onOpenConnections
                )
                GroupDivider()
                SettingsRowItem(
                    icon = Icons.Rounded.RecordVoiceOver,
                    title = "Voice & language",
                    subtitle = "${config.sweetVoice.apiVoiceName} • ${config.voiceFilter.title.substringBefore(" (")} • ${config.selectedLanguage.nativeLabel}",
                    tag = "settings_row_voice_lang",
                    onClick = onOpenVoiceLanguage
                )
                GroupDivider()
                SettingsRowItem(
                    icon = Icons.Rounded.Forum,
                    title = "Chats & memory",
                    subtitle = "$messageCount মেসেজ • ${memoryFacts.size} সেভড মেমোরি",
                    tag = "settings_row_memory",
                    onClick = onOpenMemory
                )
            }

            // APP SETTINGS
            SettingsGroupHeader(
                icon = Icons.Rounded.Tune,
                title = "APP SETTINGS",
                subtitle = if (isHindi) "लुक और फ़ोन कंट्रोल" else "অ্যাপ লুক ও অটোমেশন"
            )
            SettingsGroupedCard {
                SettingsRowItem(
                    icon = Icons.Rounded.Palette,
                    title = "Look & feel",
                    subtitle = "${config.themeStyle.title} • ${config.orbStyle.title}",
                    tag = "settings_row_look_feel",
                    onClick = onOpenLookFeel
                )
                GroupDivider()
                SettingsRowItem(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Personalities & modes",
                    subtitle = config.selectedMode.title,
                    tag = "settings_row_modes",
                    onClick = onOpenModes
                )
                GroupDivider()
                SettingsRowItem(
                    icon = Icons.Rounded.PhoneAndroid,
                    title = "Phone control",
                    subtitle = when {
                        isAccessibilityConnected && isOrbRunning -> "Device Agent ও Orb চালু"
                        isAccessibilityConnected -> "Device Agent চালু আছে"
                        else -> "অটোমেশন, অরব ও পারমিশন"
                    },
                    tag = "settings_row_phone_control",
                    onClick = onOpenPhoneControl
                )
            }

            // ABOUT
            SettingsGroupHeader(
                icon = Icons.Rounded.Info,
                title = "ABOUT",
                subtitle = if (isHindi) "ऐप की जानकारी" else "তথ্য ও প্রাইভেসি"
            )
            SettingsGroupedCard {
                SettingsRowItem(
                    icon = Icons.Rounded.Info,
                    title = "Privacy & about",
                    subtitle = "ডেটা, ভার্সন ও সিকিউরিটি",
                    tag = "settings_row_about",
                    onClick = onOpenAbout
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SettingsGroupHeader(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = LiaGlowViolet,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsGroupedCard(
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MidnightSurface,
        border = BorderStroke(1.dp, SubtleBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun GroupDivider() {
    HorizontalDivider(
        color = SubtleBorder.copy(alpha = 0.65f),
        thickness = 1.dp,
        modifier = Modifier.padding(start = 66.dp, end = 16.dp)
    )
}

@Composable
private fun SettingsRowItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeText: String? = null,
    badgeColor: Color = WarmGold,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(LiaViolet),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (badgeText != null) {
            Surface(
                shape = RoundedCornerShape(50),
                color = badgeColor.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
                modifier = Modifier.padding(end = 6.dp)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
