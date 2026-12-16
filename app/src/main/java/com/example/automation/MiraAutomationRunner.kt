package com.example.automation

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.example.ai.GeminiClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class AutomationState(
    val isRunning: Boolean = false,
    val goal: String = "",
    val currentStep: Int = 0,
    val maxSteps: Int = 100,
    val narration: String = "",
    val logs: List<String> = emptyList()
)

object MiraAutomationRunner {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val gemini = GeminiClient()
    private var activeJob: Job? = null

    private val _state = MutableStateFlow(AutomationState())
    val state: StateFlow<AutomationState> = _state.asStateFlow()

    fun startTask(
        context: Context,
        goal: String,
        apiKey: String,
        model: String,
        onComplete: (String) -> Unit = {}
    ) {
        val cleanGoal = goal.trim()
        val fastResult = MiraAccessibilityService.executeFastNativeAction(context, cleanGoal)
        if (fastResult is MiraAccessibilityService.Companion.FastActionResult.Completed) {
            activeJob?.cancel()
            activeJob = null
            _state.value = AutomationState(
                isRunning = false,
                goal = cleanGoal,
                narration = fastResult.message,
                logs = listOf("Fast action completed: ${fastResult.message}")
            )
            onComplete(fastResult.message)
            return
        }

        val service = MiraAccessibilityService.instance
        if (service == null) {
            val errMsg = "ফোনের ভেতরে কাজ করার জন্য Settings থেকে Mira Device Agent (Accessibility) অন করুন।"
            _state.value = AutomationState(
                isRunning = false,
                goal = cleanGoal,
                narration = errMsg,
                logs = listOf("Accessibility service not enabled.")
            )
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            onComplete(errMsg)
            return
        }

        if (apiKey.isBlank()) {
            _state.value = AutomationState(
                isRunning = false,
                goal = cleanGoal,
                narration = "Gemini API Key সেট করা নেই।",
                logs = listOf("Error: Missing Gemini API key.")
            )
            onComplete(_state.value.narration)
            return
        }

        val effectiveGoal: String
        val initialDelayMs: Long
        val maxSteps: Int
        val initialLog: String

        if (fastResult is MiraAccessibilityService.Companion.FastActionResult.ContinueWithAgent) {
            effectiveGoal = fastResult.agentGoal
            initialDelayMs = fastResult.initialDelayMs
            maxSteps = fastResult.maxSteps
            initialLog = fastResult.logMessage
        } else {
            effectiveGoal = cleanGoal
            initialDelayMs = 250L
            maxSteps = if (cleanGoal.lowercase().let {
                    it.contains("ক্যাশ") || it.contains("कैश") || it.contains("cache") || it.contains("সব")
                }
            ) 100 else 30
            initialLog = "শুরু করছি: $cleanGoal"
        }

        activeJob?.cancel()
        activeJob = scope.launch {
            val stepHistory = mutableListOf<String>()
            val logs = mutableListOf(initialLog)
            val installedApps = service.getInstalledAppsSample()
            var lastSignature = ""
            var repeatedSameSignatureCount = 0

            _state.value = AutomationState(
                isRunning = true,
                goal = cleanGoal,
                currentStep = 0,
                maxSteps = maxSteps,
                narration = initialLog,
                logs = logs.toList()
            )

            if (initialDelayMs > 0L) delay(initialDelayMs)

            var finalSummary = "কাজটি শেষ হয়েছে।"

            for (step in 1..maxSteps) {
                val snapshot = service.captureUiSnapshot()
                val screenshot = withTimeoutOrNull(2500L) { service.takeScreenBitmap() }

                val planResult = gemini.planNextDeviceAction(
                    apiKey = apiKey,
                    preferredModel = model,
                    goal = effectiveGoal,
                    currentPackage = snapshot.packageName,
                    uiDump = snapshot.dump,
                    installedAppsHint = installedApps,
                    stepHistory = stepHistory,
                    screenshot = screenshot
                )
                screenshot?.recycle()

                val plan = planResult.getOrElse { err ->
                    val msg = "সমস্যা হয়েছে: ${err.localizedMessage ?: "Unknown error"}"
                    logs.add("Step $step Error: $msg")
                    finalSummary = msg
                    _state.value = _state.value.copy(
                        isRunning = false,
                        currentStep = step,
                        narration = msg,
                        logs = logs.toList()
                    )
                    onComplete(finalSummary)
                    return@launch
                }

                val logEntry = "Step $step [${plan.action}]: ${plan.narration}"
                logs.add(logEntry)
                stepHistory.add("Step $step [${snapshot.packageName}] -> ${plan.action}(${plan.text}) | ${plan.narration}")
                _state.value = _state.value.copy(
                    currentStep = step,
                    narration = plan.narration,
                    logs = logs.toList()
                )

                val signature = "${snapshot.packageName}|${plan.action}|${plan.targetNodeIndex}|${snapshot.dump.take(140)}"
                if (signature == lastSignature) {
                    repeatedSameSignatureCount++
                    if (repeatedSameSignatureCount >= 2) {
                        stepHistory.add("HINT: Screen did not change after repeating ${plan.action}. Try scrolling, back, or different target coordinates.")
                    }
                } else {
                    repeatedSameSignatureCount = 0
                }
                lastSignature = signature

                when (plan.action.lowercase()) {
                    "done" -> {
                        finalSummary = plan.narration.ifBlank { "সব কাজ সম্পূর্ণ হয়েছে!" }
                        _state.value = _state.value.copy(
                            isRunning = false,
                            narration = finalSummary
                        )
                        onComplete(finalSummary)
                        return@launch
                    }

                    "error" -> {
                        finalSummary = plan.narration.ifBlank { "এই স্ক্রিনে কাজটি করা সম্ভব নয়।" }
                        _state.value = _state.value.copy(
                            isRunning = false,
                            narration = finalSummary
                        )
                        onComplete(finalSummary)
                        return@launch
                    }

                    "open_app" -> {
                        val launched = service.launchAppByQuery(plan.text)
                        if (!launched) {
                            stepHistory.add("Failed to launch '${plan.text}'. Try exact label/package from INSTALLED APPS.")
                        }
                        delay(1500)
                    }

                    "open_settings_section" -> {
                        service.openSettingsSection(plan.text)
                        delay(1400)
                    }

                    "tap" -> {
                        val node = snapshot.targets.getOrNull(plan.targetNodeIndex)
                        val tx = node?.centerX ?: plan.x
                        val ty = node?.centerY ?: plan.y
                        val tapped = service.performSmartTap(plan.targetNodeIndex, tx, ty)
                        if (!tapped) {
                            stepHistory.add("Tap at ($tx,$ty) had no effect.")
                        }
                        delay(850)
                    }

                    "long_press" -> {
                        val node = snapshot.targets.getOrNull(plan.targetNodeIndex)
                        val tx = node?.centerX ?: plan.x
                        val ty = node?.centerY ?: plan.y
                        service.performLongPressAwait(tx, ty)
                        delay(900)
                    }

                    "scroll_down" -> {
                        service.performReliableScroll(ScrollDirection.DOWN)
                        delay(750)
                    }

                    "scroll_up" -> {
                        service.performReliableScroll(ScrollDirection.UP)
                        delay(750)
                    }

                    "swipe_left" -> {
                        service.performReliableScroll(ScrollDirection.LEFT)
                        delay(750)
                    }

                    "swipe_right" -> {
                        service.performReliableScroll(ScrollDirection.RIGHT)
                        delay(750)
                    }

                    "type_text" -> {
                        val node = snapshot.targets.getOrNull(plan.targetNodeIndex)
                        val tx = node?.centerX ?: plan.x
                        val ty = node?.centerY ?: plan.y
                        service.performTypeTextAwait(tx, ty, plan.text)
                        delay(950)
                    }

                    "back" -> {
                        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                        delay(850)
                    }

                    "home" -> {
                        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                        delay(950)
                    }

                    "recents" -> {
                        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
                        delay(950)
                    }

                    else -> delay(950)
                }
            }

            finalSummary = "সর্বোচ্চ ধাপ পূর্ণ হয়েছে। এখন পর্যন্ত যতটুকু সম্ভব হয়েছে সম্পন্ন করেছি।"
            _state.value = _state.value.copy(isRunning = false, narration = finalSummary)
            onComplete(finalSummary)
        }
    }

    fun stopTask() {
        activeJob?.cancel()
        activeJob = null
        val prev = _state.value
        if (prev.isRunning) {
            _state.value = prev.copy(
                isRunning = false,
                narration = "কাজটি থামানো হয়েছে।",
                logs = prev.logs + "Stopped by user."
            )
        }
    }
}
