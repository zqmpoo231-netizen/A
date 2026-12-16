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

enum class MiraVoiceFilter(
    val id: String,
    val title: String,
    val subtitle: String,
    val pitch: Float,
    val warmthGainDb: Float,
    val mudCutDb: Float,
    val presenceGainDb: Float,
    val airGainDb: Float,
    val reverbMix: Float
) {
    CUTE_BUBBLY(
        id = "cute_bubbly",
        title = "সুপার কিউট ও আদুরে (Cute & Sweet)",
        subtitle = "হালকা উঁচু সুর, ঝকঝকে, প্রাণবন্ত ও আদুরে কণ্ঠ",
        pitch = 1.11f,
        warmthGainDb = 2.2f,
        mudCutDb = -3.0f,
        presenceGainDb = 4.0f,
        airGainDb = 5.6f,
        reverbMix = 0.06f
    ),
    SILKY_DOLL(
        id = "silky_doll",
        title = "ডল সুইট (Silky Doll)",
        subtitle = "আরও মিষ্টি, কোমল ও পাতলা কিউট টোন",
        pitch = 1.16f,
        warmthGainDb = 1.4f,
        mudCutDb = -3.4f,
        presenceGainDb = 4.6f,
        airGainDb = 6.2f,
        reverbMix = 0.08f
    ),
    SOFT_ROMANTIC(
        id = "soft_romantic",
        title = "সফট রোমান্টিক (Soft Cozy)",
        subtitle = "নরম, উষ্ণ, ঘনিষ্ঠ ও মায়াবী কণ্ঠ",
        pitch = 1.05f,
        warmthGainDb = 3.8f,
        mudCutDb = -2.6f,
        presenceGainDb = 2.0f,
        airGainDb = 2.8f,
        reverbMix = 0.13f
    ),
    NATURAL_SWEET(
        id = "natural_sweet",
        title = "স্বাভাবিক মিষ্টি (Natural Sweet)",
        subtitle = "পরিষ্কার, স্বাভাবিক ও মিষ্টি মেয়েলি কণ্ঠ",
        pitch = 1.03f,
        warmthGainDb = 1.8f,
        mudCutDb = -2.2f,
        presenceGainDb = 2.5f,
        airGainDb = 3.6f,
        reverbMix = 0.04f
    ),
    CRYSTAL_CLEAR(
        id = "crystal_clear",
        title = "ক্রিস্টাল ক্লিয়ার (Crystal Wideband)",
        subtitle = "ফোনের চাপা সাউন্ড মুক্ত ঝকঝকে কণ্ঠ",
        pitch = 1.00f,
        warmthGainDb = 1.6f,
        mudCutDb = -3.6f,
        presenceGainDb = 3.6f,
        airGainDb = 5.2f,
        reverbMix = 0.0f
    );

    companion object {
        fun fromId(id: String?): MiraVoiceFilter =
            entries.firstOrNull { it.id == id } ?: CUTE_BUBBLY
    }
}

enum class MiraOrbStyle(val id: String, val title: String) {
    CLASSIC("classic", "Aurora Violet"),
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

/**
 * Exact normalized [0f..1f] coordinates extracted from the EXIF-normalized upright bitmap itself
 * using on-device ML Kit Face Contours + Gemini Vision body anchors.
 * Zero separate/fake overlays are ever drawn — PhotoBodyStageView uses ONLY these coordinates
 * to deform the photo's own pixels cleanly.
 */
data class PhotoRigData(
    val hasFace: Boolean = false,
    val faceCenterX: Float = 0.5f,
    val faceCenterY: Float = 0.30f,
    val faceWidth: Float = 0.24f,
    val faceHeight: Float = 0.28f,
    val leftEyeX: Float = 0f,
    val leftEyeY: Float = 0f,
    val leftEyeRx: Float = 0f,
    val leftEyeRy: Float = 0f,
    val rightEyeX: Float = 0f,
    val rightEyeY: Float = 0f,
    val rightEyeRx: Float = 0f,
    val rightEyeRy: Float = 0f,
    val noseBottomY: Float = 0f,
    val mouthCenterX: Float = 0f,
    val mouthCenterY: Float = 0f,
    val upperLipY: Float = 0f,
    val lowerLipY: Float = 0f,
    val mouthHalfWidth: Float = 0f,
    val chinY: Float = 0f,
    val shoulderY: Float = 0.54f,
    val torsoBottomY: Float = 0.88f,
    val hasLeftHand: Boolean = false,
    val leftHandX: Float = 0.28f,
    val leftHandY: Float = 0.72f,
    val hasRightHand: Boolean = false,
    val rightHandX: Float = 0.72f,
    val rightHandY: Float = 0.72f,
    val headRollDeg: Float = 0f,
    val isMlKitVerified: Boolean = false
)

data class ImportedPhotoAsset(
    val id: String,
    val displayName: String,
    val fileName: String,
    val width: Int,
    val height: Int,
    val title: String,
    val outfitSummary: String,
    val mood: String = "neutral",
    val triggerKeywords: List<String> = emptyList(),
    val rig: PhotoRigData = PhotoRigData(),
    val analyzedByAi: Boolean = false,
    val addedAt: Long = System.currentTimeMillis()
)

data class ChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val photoTitle: String? = null,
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
    val useOrbOnly: Boolean = false,
    val importedPhotos: List<ImportedPhotoAsset> = emptyList(),
    val activePhotoId: String = "",
    val enableLiveSearch: Boolean = true,
    val enableAutoSpeak: Boolean = true,
    val isEarpieceMode: Boolean = false,
    val autoEarpieceOnProximity: Boolean = false,
    val voicePitch: Float = 1.12f,
    val voiceSpeed: Float = 1.0f,
    val voiceVolume: Float = 0.9f,
    val sweetVoice: MiraSweetVoice = MiraSweetVoice.LEDA,
    val voiceFilter: MiraVoiceFilter = MiraVoiceFilter.CUTE_BUBBLY,
    val onboardingCompleted: Boolean = false,
    val selectedModel: String = "auto",
    val resolvedChatModel: String = "",
    val resolvedLiveModel: String = ""
) {
    val isOrbOnlyMode: Boolean
        get() = useOrbOnly || importedPhotos.isEmpty()

    val resolvedActivePhoto: ImportedPhotoAsset?
        get() = importedPhotos.firstOrNull { it.id == activePhotoId } ?: importedPhotos.firstOrNull()
}

object PhotoBodySelector {
    private val nextLookPhrases = listOf(
        "অন্য ছবি", "অন্য লুক", "অন্য ড্রেস", "ড্রেস পাল্টা", "পোশাক পাল্টা", "সাজ পাল্টা",
        "পরের ছবি", "আরেকটা ছবি", "লুক চেঞ্জ", "ড্রেস চেঞ্জ", "ফটো চেঞ্জ", "ছবি চেঞ্জ",
        "दूसरी फोटो", "दूसरा लुक", "ड्रेस बदलो", "कपड़े बदलो", "अगली फोटो",
        "change look", "change outfit", "change dress", "next photo", "switch look"
    )

    fun isSwitchToNextLookRequest(raw: String): Boolean {
        val text = raw.trim().lowercase()
        if (text.length < 3) return false
        return nextLookPhrases.any { text.contains(it) }
    }

    fun findMatchingPhoto(
        raw: String,
        photos: List<ImportedPhotoAsset>,
        currentPhotoId: String? = null
    ): ImportedPhotoAsset? {
        if (photos.isEmpty()) return null
        val text = raw.trim().lowercase()
        if (text.length < 2) return null

        var best: ImportedPhotoAsset? = null
        var bestScore = 0

        for (photo in photos) {
            var score = 0
            for (kw in photo.triggerKeywords) {
                val cleanKw = kw.trim().lowercase()
                if (cleanKw.length >= 2 && text.contains(cleanKw)) {
                    score += if (cleanKw.length >= 4) 3 else 2
                }
            }
            val titleLower = photo.title.trim().lowercase()
            if (titleLower.length >= 3 && text.contains(titleLower)) {
                score += 4
            }
            val outfitLower = photo.outfitSummary.trim().lowercase()
            if (outfitLower.length >= 3 && outfitLower.split(" ", ",", "।").any { w ->
                    w.length >= 3 && text.contains(w)
                }
            ) {
                score += 2
            }
            if (score > bestScore) {
                bestScore = score
                best = photo
            }
        }

        if (best != null && bestScore >= 2) return best

        if (photos.size > 1 && isSwitchToNextLookRequest(text)) {
            val curIdx = photos.indexOfFirst { it.id == currentPhotoId }
            val nextIdx = if (curIdx >= 0) (curIdx + 1) % photos.size else 0
            return photos[nextIdx]
        }
        return null
    }
}

object AutomationIntentParser {
    private val standaloneScreenOrScrollVerbs = listOf(
        // Scroll / Swipe (Bengali, Hindi, English)
        "স্ক্রল", "নিচে নাম", "নীচে নাম", "নিচে যা", "নীচে যা", "নিচে টান", "উপরে ওঠ", "উপরে উঠ",
        "উপরে যা", "উপরে টান", "উপরে তুল", "ডানে সোয়াইপ", "ডানে যা", "বামে সোয়াইপ", "বামে যা", "সোয়াইপ",
        "स्क्रॉल", "नीचे जाओ", "नीचे करो", "ऊपर जाओ", "ऊपर करो", "स्वाइप",
        "scroll", "swipe",
        // Navigation / System buttons
        "ব্যাক কর", "ব্যাক যা", "পেছনে যা", "পিছনে যা", "আগের পেজ", "আগের স্ক্রিন",
        "হোমে যা", "হোম স্ক্রিন", "রিসেন্ট", "নোটিফিকেশন", "কুইক সেটিংস", "স্ক্রিনশট",
        "बैक करो", "पीछे जाओ", "होम स्क्रीन", "नोटिफिकेशन", "स्क्रीनशॉट",
        "go back", "go home", "home screen", "recent apps", "recents", "notification", "quick settings", "screenshot",
        // Screen Tap / Input / Media Actions
        "ট্যাপ কর", "ক্লিক কর", "ক্লিক দাও", "চাপ দাও", "সিলেক্ট কর",
        "লাইক দাও", "সাবস্ক্রাইব", "পজ কর", "থামাও ভিডিও", "পরের ভিডিও", "নেক্সট ভিডিও",
        "টাইপ কর", "লিখে দাও", "লিখে দে", "সার্চ বক্স",
        "टैप करो", "क्लिक करो", "लाइक करो", "सब्सक्राइब", "टाइप करो", "लिख दो",
        "tap ", "click ", "type ", "write "
    )

    private val openOrRunVerbs = listOf(
        "খোলো", "খুলে দে", "খুলে দাও", "খোল", "ওপেন", "চালু কর", "চালাও", "ক্লিয়ার কর", "পরিষ্কার কর",
        "সাফ কর", "মুছে দাও", "ক্যাশ", "সেটিংস", "সার্চ কর", "খোঁজো", "দেখাও",
        "অন কর", "অফ কর", "বন্ধ কর", "পাঠাও", "মেসেজ কর", "কল কর", "বাড়াও", "কমাও",
        "জ্বালাও", "নেভাও", "সেট কর", "চেক কর",
        "खोलो", "खोल दो", "चलाओ", "चालू करो", "साफ करो", "क्लियर करो", "कैश", "सर्च करो",
        "ऑन करो", "बंद करो", "दिखाओ", "बढ़ाओ", "कम करो", "जलाओ", "कॉल करो",
        "open ", "launch ", "clear cache", "turn on ", "turn off ", "play ", "search "
    )

    private val appOrDeviceTargets = listOf(
        "ইউটিউব", "यूट्यूब", "youtube", "শর্টস", "shorts", "রিলস", "reels",
        "ফেসবুক", "फेसबुक", "facebook",
        "হোয়াটসঅ্যাপ", "व्हाट्सएप", "whatsapp",
        "মেসেঞ্জার", "messenger",
        "ক্রোম", "क्रोम", "chrome",
        "গুগল", "गूगल", "google",
        "প্লে স্টোর", "प्ले स्टोर", "play store",
        "সেটিংস", "सेटिंग्स", "settings",
        "ইনস্টাগ্রাম", "इंस्टाग्राम", "instagram",
        "টেলিগ্রাম", "टेलीग्राम", "telegram",
        "জিমেইল", "जीमेल", "gmail",
        "ক্যামেরা", "कैमरा", "camera",
        "গ্যালারি", "गैलरी", "gallery", "photos", "ফটোজ",
        "ওয়াইফাই", "वाईफाई", "wifi", "wi-fi",
        "ব্লুটুথ", "ब्लूटूथ", "bluetooth",
        "টর্চ", "ফ্ল্যাশ", "ফ্লাশ", "লাইট", "टॉर्च", "फ्लैश", "torch", "flashlight",
        "ভলিউম", "সাউন্ড", "আওয়াজ", "वॉल्यूम", "volume", "sound",
        "অ্যালার্ম", "ঘড়ি", "अलार्म", "alarm", "clock",
        "ক্যালকুলেটর", "calculator", "ম্যাপস", "maps",
        "স্পটিফাই", "spotify", "বিকাশ", "bkash", "নগদ", "nagad",
        "ব্যাটারি", "battery", "ব্রাইটনেস", "brightness", "ডিসপ্লে", "display",
        "ডায়াল", "ফোন", "অ্যাপ", "ऐप", "app", "फोन", "ভিডিও", "গান"
    )

    private val conversationalExclude = listOf(
        "কথা বলো", "চুপ কর", "থামো", "হ্যালো", "কেমন আছো", "গান গাও", "গল্প বলো",
        "नाचो", "बोलो", "चुप हो जाओ", "रुको"
    )

    fun detectAutomationGoal(raw: String): String? {
        val text = raw.trim()
        val lower = text.lowercase()
        if (lower.length < 3) return null
        if (conversationalExclude.any { lower == it }) return null

        if (standaloneScreenOrScrollVerbs.any { lower.contains(it) }) {
            return text
        }

        val hasAction = openOrRunVerbs.any { lower.contains(it) }
        val hasTarget = appOrDeviceTargets.any { lower.contains(it) }

        val looksLikeOpenSpecificApp = (lower.contains("খোল") || lower.contains("খুলে") ||
            lower.contains("ওপেন") || lower.contains("खोलो") ||
            lower.startsWith("open ") || lower.startsWith("launch ")) &&
            !lower.contains("চোখ") && !lower.contains("মুখ") && !lower.contains("মনে")

        return when {
            lower.contains("ক্যাশ") || lower.contains("कैश") || lower.contains("cache") -> text
            hasAction && hasTarget -> text
            looksLikeOpenSpecificApp -> text
            else -> null
        }
    }
}
