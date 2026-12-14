package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.MiraConfig
import com.example.data.MiraMode
import com.example.ui.theme.ElevatedGlass
import com.example.ui.theme.LiaGlowViolet
import com.example.ui.theme.LiaViolet
import com.example.ui.theme.LuminousCyan
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.ObsidianNight
import com.example.ui.theme.RoseQuartz
import com.example.ui.theme.SubtleBorder

@Composable
fun ModesScreen(
    config: MiraConfig,
    onSelectMode: (MiraMode) -> Unit,
    onConfirmAge18: (Boolean) -> Unit,
    onSaveCustomFields: (userName: String, relationship: String, description: String) -> Unit,
    onSaveSystemPrompt: (MiraMode, String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var showAgeDialog by remember { mutableStateOf(false) }

    var customName by remember(config.customUserName) { mutableStateOf(config.customUserName) }
    var customRelation by remember(config.customRelationship) { mutableStateOf(config.customRelationship) }
    var customDesc by remember(config.customDescription) { mutableStateOf(config.customDescription) }

    var promptEditorExpanded by remember { mutableStateOf(false) }
    var editingPromptMode by remember { mutableStateOf(config.selectedMode) }
    var promptDraft by remember(
        editingPromptMode,
        config.gfSystemPrompt,
        config.private18SystemPrompt,
        config.customSystemPrompt
    ) {
        mutableStateOf(
            when (editingPromptMode) {
                MiraMode.GF_MODE -> config.gfSystemPrompt
                MiraMode.PRIVATE_18_MODE -> config.private18SystemPrompt
                MiraMode.CUSTOM_MODE -> config.customSystemPrompt
            }
        )
    }

    if (showAgeDialog) {
        AlertDialog(
            onDismissRequest = { showAgeDialog = false },
            title = { Text("Age Verification (18+)") },
            text = {
                Text("Private Mode শুধুমাত্র ১৮ বছর বা তার বেশি বয়সী প্রাপ্তবয়স্কদের জন্য। আপনি কি নিশ্চিত করছেন আপনার বয়স ১৮+?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAgeDialog = false
                        onConfirmAge18(true)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LiaViolet)
                ) {
                    Text("হ্যাঁ, আমি ১৮+")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAgeDialog = false }) {
                    Text("বাতিল")
                }
            }
        )
    }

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
            modifier = Modifier.widthIn(max = 580.dp),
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
                    modifier = Modifier.size(44.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("modes_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                }
                Column {
                    Text(
                        text = "Personality & Modes",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "মিরার ব্যক্তিত্ব ও কথা বলার ধরন বেছে নিন",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 1. GF Mode
            ModeCard(
                title = "GF Mode (গার্লফ্রেন্ড মোড)",
                subtitle = "যত্নশীল, মিষ্টি ও রোমান্টিক সঙ্গী হিসেবে কথা বলবে",
                icon = Icons.Rounded.Favorite,
                accentColor = RoseQuartz,
                isSelected = config.selectedMode == MiraMode.GF_MODE,
                tag = "mode_card_gf",
                onClick = { onSelectMode(MiraMode.GF_MODE) }
            )

            // 2. Private Mode (18+)
            ModeCard(
                title = "Private Mode (18+)",
                subtitle = "১৮+ প্রাপ্তবয়স্কদের জন্য ফ্লার্টিং ও প্রাইভেট বিনোদন মোড",
                icon = Icons.Rounded.Lock,
                accentColor = LiaGlowViolet,
                isSelected = config.selectedMode == MiraMode.PRIVATE_18_MODE,
                tag = "mode_card_private_18",
                onClick = {
                    if (config.isAge18Confirmed) {
                        onSelectMode(MiraMode.PRIVATE_18_MODE)
                    } else {
                        showAgeDialog = true
                    }
                }
            )

            // 3. Custom Mode
            ModeCard(
                title = "Custom Mode (কাস্টম মোড)",
                subtitle = "আপনার নাম, সম্পর্ক এবং সম্পূর্ণ নিজস্ব প্রম্পট অনুযায়ী চলবে",
                icon = Icons.Rounded.Tune,
                accentColor = LuminousCyan,
                isSelected = config.selectedMode == MiraMode.CUSTOM_MODE,
                tag = "mode_card_custom",
                onClick = { onSelectMode(MiraMode.CUSTOM_MODE) }
            )

            // Custom Mode 3 Input Boxes (shown when Custom Mode is active)
            AnimatedVisibility(visible = config.selectedMode == MiraMode.CUSTOM_MODE) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MidnightSurface,
                    border = BorderStroke(1.dp, LuminousCyan.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "কাস্টম মোড সেটআপ (৩টি বক্স)",
                            style = MaterialTheme.typography.titleMedium,
                            color = LuminousCyan
                        )

                        OutlinedTextField(
                            value = customName,
                            onValueChange = { customName = it },
                            label = { Text("১. আপনার নাম (মিরা মনে রাখবে)") },
                            placeholder = { Text("যেমন: আরিয়ান / সাকিব") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = LuminousCyan,
                                unfocusedBorderColor = SubtleBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_name_input")
                        )

                        OutlinedTextField(
                            value = customRelation,
                            onValueChange = { customRelation = it },
                            label = { Text("২. সম্পর্ক কী হবে") },
                            placeholder = { Text("যেমন: বেস্ট ফ্রেন্ড, পার্টনার, অ্যাসিস্ট্যান্ট...") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = LuminousCyan,
                                unfocusedBorderColor = SubtleBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_relationship_input")
                        )

                        OutlinedTextField(
                            value = customDesc,
                            onValueChange = { customDesc = it },
                            label = { Text("৩. সম্পূর্ণ ডেসক্রিপশন / প্রম্পট") },
                            placeholder = { Text("মিরা কীভাবে কথা বলবে, কেমন আচরণ করবে বিস্তারিত লিখুন...") },
                            minLines = 5,
                            maxLines = 10,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = LuminousCyan,
                                unfocusedBorderColor = SubtleBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_description_input")
                        )

                        Button(
                            onClick = { onSaveCustomFields(customName, customRelation, customDesc) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LuminousCyan,
                                contentColor = ObsidianNight
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("save_custom_mode_button")
                        ) {
                            Icon(imageVector = Icons.Rounded.Save, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("কাস্টম প্রোফাইল সেভ করুন", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Dedicated System Prompts Editor (GF, 18+ Private, Custom)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MidnightSurface,
                border = BorderStroke(1.dp, SubtleBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { promptEditorExpanded = !promptEditorExpanded }
                            .testTag("toggle_prompt_editor"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EditNote,
                                contentDescription = null,
                                tint = LiaGlowViolet
                            )
                            Column {
                                Text(
                                    text = "System Prompts (৩টি মোড)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "GF, 18+ Private ও Custom সিস্টেম প্রম্পট এডিট করুন",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = if (promptEditorExpanded) "বন্ধ" else "খুলুন",
                            color = LuminousCyan,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    AnimatedVisibility(visible = promptEditorExpanded) {
                        Column(
                            modifier = Modifier.padding(top = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MiraMode.entries.forEach { m ->
                                    OutlinedButton(
                                        onClick = { editingPromptMode = m },
                                        border = BorderStroke(
                                            1.dp,
                                            if (editingPromptMode == m) LuminousCyan else SubtleBorder
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = when (m) {
                                                MiraMode.GF_MODE -> "GF"
                                                MiraMode.PRIVATE_18_MODE -> "18+"
                                                MiraMode.CUSTOM_MODE -> "Custom"
                                            },
                                            color = if (editingPromptMode == m) LuminousCyan
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = promptDraft,
                                onValueChange = { promptDraft = it },
                                label = { Text("${editingPromptMode.title} System Prompt") },
                                minLines = 5,
                                maxLines = 12,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("system_prompt_editor_input")
                            )

                            Button(
                                onClick = { onSaveSystemPrompt(editingPromptMode, promptDraft) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("save_system_prompt_button")
                            ) {
                                Text("সিস্টেম প্রম্পট সেভ করুন")
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ModeCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    isSelected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (isSelected) accentColor.copy(alpha = 0.14f) else MidnightSurface,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) accentColor else SubtleBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) accentColor.copy(alpha = 0.25f) else ElevatedGlass),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = accentColor)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isSelected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Active mode",
                    tint = accentColor
                )
            }
        }
    }
}
