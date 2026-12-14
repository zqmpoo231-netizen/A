package com.example.data

enum class MiraMode(val id: String, val title: String, val subtitle: String) {
    GF_MODE(
        id = "gf_mode",
        title = "GF Mode",
        subtitle = "Warm, affectionate girlfriend companion"
    ),
    PRIVATE_18_MODE(
        id = "private_18_mode",
        title = "Private Mode (18+)",
        subtitle = "Adult romantic & extra-flirty entertainment"
    ),
    CUSTOM_MODE(
        id = "custom_mode",
        title = "Custom Mode",
        subtitle = "Fully personalized name, bond & prompt"
    );

    companion object {
        fun fromId(id: String?): MiraMode = entries.firstOrNull { it.id == id } ?: GF_MODE
    }
}

enum class MiraSweetVoice(
    val apiVoiceName: String,
    val displayTitle: String,
    val subtitle: String
) {
    LEDA(
        apiVoiceName = "Leda",
        displayTitle = "Leda (মিষ্টি ও কিউট)",
        subtitle = "Youthful, sweet & bubbly girl voice"
    ),
    AOEDE(
        apiVoiceName = "Aoede",
        displayTitle = "Aoede (প্রাণবন্ত ও আদুরে)",
        subtitle = "Warm, expressive & breezy female voice"
    ),
    ZEPHYR(
        apiVoiceName = "Zephyr",
        displayTitle = "Zephyr (নরম ও কোমল)",
        subtitle = "Soft, gentle & bright voice"
    ),
    KORE(
        apiVoiceName = "Kore",
        displayTitle = "Kore (উষ্ণ ও যত্নশীল)",
        subtitle = "Caring, natural & clear female voice"
    );

    companion object {
        fun fromApiName(name: String?): MiraSweetVoice =
            entries.firstOrNull { it.apiVoiceName.equals(name, ignoreCase = true) } ?: LEDA
    }
}

enum class AvatarPose(val jsName: String, val label: String) {
    IDLE("idle", "Idle"),
    TALK("talk", "Talking"),
    STAND("stand", "Stand"),
    SIT("sit", "Sit"),
    WALK("walk", "Walk"),
    DANCE("dance", "Dance"),
    WAVE("wave", "Wave"),
    SPIN("spin", "Spin"),
    SHY("shy", "Shy"),
    THINK("think", "Think")
}

enum class AvatarExpression(val jsName: String, val label: String) {
    NEUTRAL("neutral", "Neutral"),
    HAPPY("happy", "Happy"),
    RELAXED("relaxed", "Relaxed"),
    SURPRISED("surprised", "Surprised"),
    SHY("relaxed", "Blush"),
    ANGRY("angry", "Moody"),
    SAD("sad", "Soft")
}

data class VrmCharacterInfo(
    val id: String,
    val displayName: String,
    val fileName: String,
    val isBuiltIn: Boolean = false
)

data class ChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val poseApplied: AvatarPose? = null,
    val searchSources: List<String> = emptyList(),
    val automationTask: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

data class MiraConfig(
    val apiKey: String = "",
    val selectedMode: MiraMode = MiraMode.GF_MODE,
    val gfSystemPrompt: String = SystemPrompts.DEFAULT_GF_PROMPT,
    val private18SystemPrompt: String = SystemPrompts.DEFAULT_PRIVATE_18_PROMPT,
    val customSystemPrompt: String = SystemPrompts.DEFAULT_CUSTOM_SYSTEM_PROMPT,
    val customUserName: String = "",
    val customRelationship: String = "",
    val customDescription: String = "",
    val isAge18Confirmed: Boolean = false,
    val selectedCharacterId: String = "builtin_mira",
    val importedCharacters: List<VrmCharacterInfo> = emptyList(),
    val enableLiveSearch: Boolean = true,
    val enableAutoSpeak: Boolean = true,
    val isEarpieceMode: Boolean = false,
    val autoEarpieceOnProximity: Boolean = false,
    val voicePitch: Float = 1.15f,
    val voiceSpeed: Float = 1.02f,
    val sweetVoice: MiraSweetVoice = MiraSweetVoice.LEDA,
    val onboardingCompleted: Boolean = false,
    val selectedModel: String = "auto",
    val resolvedChatModel: String = "",
    val resolvedLiveModel: String = ""
) {
    val allCharacters: List<VrmCharacterInfo>
        get() = listOf(
            VrmCharacterInfo(
                id = "builtin_mira",
                displayName = "Mira 3D (Built-in)",
                fileName = "",
                isBuiltIn = true
            )
        ) + importedCharacters
}
