package com.example.automation

import android.accessibilityservice.AccessibilityService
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

data class AutomationState(
    val isRunning: Boolean = false,
    val goal: String = "",
    val currentStep: Int = 0,
    val maxSteps: Int = 25,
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
        goal: String,
        apiKey: String,
        model: String,
        onComplete: (String) -> Unit = {}
    ) {
        val service = MiraAccessibilityService.instance
        if (service == null) {
            _state.value = AutomationState(
                isRunning = false,
                goal = goal,
                narration = "Accessibility Service চালু নেই! Settings থেকে Mira Device Agent চালু করো।",
                logs = listOf("Error: Accessibility service not enabled.")
            )
            onComplete(_state.value.narration)
            return
        }
        if (apiKey.isBlank()) {
            _state.value = AutomationState(
                isRunning = false,
                goal = goal,
                narration = "Gemini API Key সেট করা নেই।",
                logs = listOf("Error: Missing Gemini API key.")
            )
            onComplete(_state.value.narration)
            return
        }

        activeJob?.cancel()
        activeJob = scope.launch {
            val stepHistory = mutableListOf<String>()
            val logs = mutableListOf("শুরু করছি: $goal")
            val maxSteps = 25
            val installedApps = service.getInstalledAppsSample()

            _state.value = AutomationState(
                isRunning = true,
                goal = goal,
                currentStep = 0,
                maxSteps = maxSteps,
                narration = "কাজ শুরু করছি: $goal",
                logs = logs.toList()
            )

            var finalSummary = "কাজটি শেষ হয়েছে।"

            for (step in 1..maxSteps) {
                val snapshot = service.captureUiSnapshot()
                val screenshot = service.takeScreenBitmap()

                val planResult = gemini.planNextDeviceAction(
                    apiKey = apiKey,
                    preferredModel = model,
                    goal = goal,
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
                stepHistory.add("${plan.action}(${plan.text}) -> ${plan.narration}")
                _state.value = _state.value.copy(
                    currentStep = step,
                    narration = plan.narration,
                    logs = logs.toList()
                )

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
                            stepHistory.add("Failed to launch app '${plan.text}', try home & app drawer.")
                        }
                        delay(1400)
                    }

                    "tap" -> {
                        val node = snapshot.targets.getOrNull(plan.targetNodeIndex)
                        val tx = node?.centerX ?: plan.x
                        val ty = node?.centerY ?: plan.y
                        service.performTap(tx, ty)
                        delay(1100)
                    }

                    "scroll_down" -> {
                        service.performScroll(down = true)
                        delay(1000)
                    }

                    "scroll_up" -> {
                        service.performScroll(down = false)
                        delay(1000)
                    }

                    "type_text" -> {
                        val node = snapshot.targets.getOrNull(plan.targetNodeIndex)
                        val tx = node?.centerX ?: plan.x
                        val ty = node?.centerY ?: plan.y
                        service.performTypeText(tx, ty, plan.text)
                        delay(1000)
                    }

                    "back" -> {
                        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                        delay(900)
                    }

                    "home" -> {
                        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                        delay(1000)
                    }

                    "recents" -> {
                        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
                        delay(1000)
                    }

                    else -> delay(1100)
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
