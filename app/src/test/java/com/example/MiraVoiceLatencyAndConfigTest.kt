package com.example

import com.example.ai.GeminiClient
import com.example.data.AutomationIntentParser
import com.example.data.MiraConfig
import com.example.data.MiraLanguage
import com.example.data.MiraMode
import com.example.data.SystemPrompts
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MiraVoiceLatencyAndConfigTest {

    @Test
    fun `smart search gating avoids slow search calls on casual chat and commands`() {
        val gemini = GeminiClient()
        assertFalse(gemini.shouldUseLiveSearch("কেমন আছো জান?", true))
        assertFalse(gemini.shouldUseLiveSearch("ইউটিউব খোলো", true))
        assertTrue(gemini.shouldUseLiveSearch("আজকের আবহাওয়া কেমন?", true))
        assertTrue(gemini.shouldUseLiveSearch("আজকের খেলার স্কোর কত?", true))
        assertFalse(gemini.shouldUseLiveSearch("আজকের আবহাওয়া কেমন?", false))
    }

    @Test
    fun `automation parser and custom mode prompt preserve user expectations`() {
        assertNotNull(AutomationIntentParser.detectAutomationGoal("YouTube খোলো"))
        assertNotNull(AutomationIntentParser.detectAutomationGoal("সব অ্যাপের ক্যাশ ক্লিয়ার করো"))
        assertNull(AutomationIntentParser.detectAutomationGoal("কেমন আছো"))

        val cfg = MiraConfig(
            selectedMode = MiraMode.CUSTOM_MODE,
            selectedLanguage = MiraLanguage.BENGALI,
            customUserName = "রাকিব",
            customRelationship = "স্বামী",
            customDescription = "সবসময় আদর করে কথা বলবে"
        )
        val prompt = SystemPrompts.buildConversationSystemPrompt(cfg, isLiveVoiceCall = true)
        assertTrue(prompt.contains("রাকিব"))
        assertTrue(prompt.contains("স্বামী"))
        assertTrue(prompt.contains("সবসময় আদর করে কথা বলবে"))
        assertFalse(prompt.contains("Change in typing style", ignoreCase = true))

        val chatPrompt = SystemPrompts.buildConversationSystemPrompt(cfg, isLiveVoiceCall = false)
        assertTrue(chatPrompt.contains("Change in typing style", ignoreCase = true))
    }
}
