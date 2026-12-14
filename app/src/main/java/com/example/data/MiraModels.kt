package com.example.data

enum class MiraMode(val id: String, val title: String, val subtitle: String) {
    GF_MODE(
        id = "gf_mode",
        title = "GF Mode",
        subtitle = "Extra romantic, emotional, and deeply attached"
    ),
    PRIVATE_18_MODE(
        id = "private_18_mode",
        title = "Private Mode (18+)",
        subtitle = "Adult romantic & extra-flirty entertainment"
    ),
    CUSTOM_MODE(
        id = "custom_mode",
        title = "Custom Mode",
        subtitle = "Your personalized name, bond & custom prompt"
    );

    companion object {
        fun fromId(id: String?): MiraMode = entries.firstOrNull { it.id == id } ?: GF_MODE
    }
}

enum class MiraLanguage(
    val id: String,
    val title: String,
    val nativeLabel: String,
    val bcp47: String,
    val promptRule: String
) {
    BENGALI(
        id = "bn",
        title = "বাংলা (Bengali)",
        nativeLabel = "বাংলা",
        bcp47 = "bn-BD",
        promptRule = "STRICT LANGUAGE RULE: You MUST understand and reply ONLY in natural, warm Bengali (বাংলা). Never reply in English or Banglish."
    ),
    HINDI(
        id = "hi",
        title = "हिन्दी (Hindi)",
        nativeLabel = "हिन्दी",
        bcp47 = "hi-IN",
        promptRule = "STRICT LANGUAGE RULE: You MUST understand and reply ONLY in natural, warm Hindi (हिन्दी). Never reply in English or Hinglish."
    );

    companion object {
        fun fromId(id: String?): MiraLanguage = entries.firstOrNull { it.id == id } ?: BENGALI
    }
}

enum class MiraSweetVoice(
    val apiVoiceName: String,
    val displayTitle: String,
    val subtitle: String
) {
    LEDA(
        apiVoiceName = "Leda",
        displayTitle = "Leda • মিষ্টি ও কিউট",
        subtitle = "Youthful, sweet & bubbly girl voice"
    ),
    AOEDE(
        apiVoiceName = "Aoede",
        displayTitle = "Aoede • প্রাণবন্ত ও আদুরে",
        subtitle = "Warm, expressive & breezy female voice"
    ),
    ZEPHYR(
        apiVoiceName = "Zephyr",
        displayTitle = "Zephyr • নরম ও কোমল",
        subtitle = "Soft, gentle & bright voice"
    ),
    KORE(
        apiVoiceName = "Kore",
        displayTitle = "Kore • উষ্ণ ও যত্নশীল",
        subtitle = "Caring, natural & clear female voice"
    );

    companion object {
        fun fromApiName(name: String?): MiraSweetVoice =
            entries.firstOrNull { it.apiVoiceName.equals(name, ignoreCase = true) } ?: LEDA
    }
}

enum class MiraOrbStyle(val id: String, val title: String) {
    CLASSIC("classic", "Classic Violet"),
    ROSE_GLOW("rose", "Rose Quartz"),
    CYBER_MINT("mint", "Luminous Cyan");

    companion object {
        fun fromId(id: String?): MiraOrbStyle = entries.firstOrNull { it.id == id } ?: CLASSIC
    }
}

enum class MiraThemeStyle(val id: String, val title: String) {
    DARK("dark", "Dark Obsidian"),
    MIDNIGHT_ROSE("rose", "Midnight Rose"),
    DEEP_VIOLET("violet", "Deep Violet");

    companion object {
        fun fromId(id: String?): MiraThemeStyle = entries.firstOrNull { it.id == id } ?: DARK
    }
}

enum class MiraResponseStyle(val id: String, val title: String, val instruction: String) {
    SHORT("short", "সংক্ষিপ্ত (Short)", "Keep replies short, crisp, and punchy (1-2 sentences)."),
    BALANCED("balanced", "স্বাভাবিক (Balanced)", "Reply in natural balanced conversational length."),
    EXPRESSIVE("expressive", "আবেগপূর্ণ (Expressive)", "Be warm, expressive, and deeply engaged.");

    companion object {
        fun fromId(id: String?): MiraResponseStyle = entries.firstOrNull { it.id == id } ?: BALANCED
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
    val assistantName: String = "Mira",
    val selectedMode: MiraMode = MiraMode.GF_MODE,
    val selectedLanguage: MiraLanguage = MiraLanguage.BENGALI,
    val responseStyle: MiraResponseStyle = MiraResponseStyle.BALANCED,
    val orbStyle: MiraOrbStyle = MiraOrbStyle.CLASSIC,
    val themeStyle: MiraThemeStyle = MiraThemeStyle.DARK,
    val reduceMotion: Boolean = false,
    val listenOnOpen: Boolean = false,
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
    val voicePitch: Float = 1.12f,
    val voiceSpeed: Float = 1.0f,
    val voiceVolume: Float = 0.9f,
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
                displayName = "Mira 3D (Original)",
                fileName = "",
                isBuiltIn = true
            )
        ) + importedCharacters
}

object PoseIntentParser {
    private val sitWords = listOf("বসো", "বসে প", "বসে যা", "বইসো", "बैठो", "बैठ जा", "sit down", "take a seat")
    private val standWords = listOf("দাঁড়াও", "দাঁড়াও", "উঠে দাঁড়", "উঠে দাঁড়", "সোজা হ", "खड़ी हो", "खड़े हो", "stand up")
    private val danceWords = listOf("নাচো", "নাচ", "ড্যান্স", "नाचो", "नाच", "डांस", "dance")
    private val walkWords = listOf("হাঁটো", "হাঁট", "টহল", "টহলাও", "टहलो", "पैदल", "walk")
    private val waveWords = listOf("হাত নাড়", "হাত নাড়", "হাত নেড়", "হাত নেড়", "हाथ हिल", "wave")
    private val spinWords = listOf("ঘোরো", "ঘুরো", "ঘুরে দেখা", "পাক খা", "गोल घूम", "घूमो", "घूम जा", "spin", "turn around")
    private val shyWords = listOf("লজ্জা", "शर्मा", "शर्म", "shy", "blush")
    private val thinkWords = listOf("ভাবো", "চিন্তা কর", "सोचो", "think")

    fun detectPoseFromText(raw: String): Pair<AvatarPose, AvatarExpression?>? {
        val text = raw.trim().lowercase()
        if (text.isBlank()) return null
        return when {
            danceWords.any { text.contains(it) } -> AvatarPose.DANCE to AvatarExpression.HAPPY
            spinWords.any { text.contains(it) } -> AvatarPose.SPIN to AvatarExpression.HAPPY
            waveWords.any { text.contains(it) } -> AvatarPose.WAVE to AvatarExpression.HAPPY
            sitWords.any { text.contains(it) } -> AvatarPose.SIT to AvatarExpression.RELAXED
            standWords.any { text.contains(it) } -> AvatarPose.STAND to AvatarExpression.NEUTRAL
            walkWords.any { text.contains(it) } -> AvatarPose.WALK to AvatarExpression.HAPPY
            shyWords.any { text.contains(it) } -> AvatarPose.SHY to AvatarExpression.SHY
            thinkWords.any { text.contains(it) } -> AvatarPose.THINK to AvatarExpression.NEUTRAL
            else -> null
        }
    }
}

