package com.example.automation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class UiNodeTarget(
    val index: Int,
    val centerX: Int,
    val centerY: Int,
    val label: String,
    val isEditable: Boolean
)

data class UiSnapshot(
    val packageName: String,
    val dump: String,
    val targets: List<UiNodeTarget>
)

class MiraAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var stateObserverJob: Job? = null
    private var windowManager: WindowManager? = null
    private var hudOverlayView: LinearLayout? = null
    private var hudStepText: TextView? = null
    private var hudNarrationText: TextView? = null
    private var tapRingView: View? = null
    private var tapRingParams: WindowManager.LayoutParams? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val hideTapRingRunnable = Runnable {
        tapRingView?.visibility = View.GONE
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
        windowManager = getSystemService(WINDOW_SERVICE) as? WindowManager

        stateObserverJob?.cancel()
        stateObserverJob = serviceScope.launch {
            MiraAutomationRunner.state.collect { autoState ->
                if (autoState.isRunning) {
                    showOrUpdateLiveHud(autoState)
                } else {
                    hideLiveHud()
                }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Screen observation occurs on demand during automation steps.
    }

    override fun onInterrupt() {
        hideLiveHud()
    }

    override fun onDestroy() {
        super.onDestroy()
        hideLiveHud()
        stateObserverJob?.cancel()
        serviceScope.cancel()
        if (instance === this) {
            instance = null
            _isConnected.value = false
        }
    }

    private fun showOrUpdateLiveHud(state: AutomationState) {
        val wm = windowManager ?: return
        if (hudOverlayView == null) {
            val container = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(8), dp(10), dp(8))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#EC131024"))
                    cornerRadius = dp(26).toFloat()
                    setStroke(dp(1), Color.parseColor("#4EE8FF"))
                }
                elevation = dp(12).toFloat()
            }

            val orbBadge = TextView(this).apply {
                text = "✦"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                gravity = Gravity.CENTER
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(Color.parseColor("#4EE8FF"), Color.parseColor("#9B6BFF"), Color.parseColor("#FF7EB6"))
                ).apply { shape = GradientDrawable.OVAL }
            }
            container.addView(orbBadge, LinearLayout.LayoutParams(dp(34), dp(34)))

            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), 0, dp(10), 0)
            }
            val stepLabel = TextView(this).apply {
                setTextColor(Color.parseColor("#4EE8FF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            }
            val narrationLabel = TextView(this).apply {
                setTextColor(Color.parseColor("#F5F3FF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                maxWidth = dp(190)
                maxLines = 2
            }
            textCol.addView(stepLabel)
            textCol.addView(narrationLabel)
            container.addView(textCol)

            val stopBtn = TextView(this).apply {
                text = "থামান"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                gravity = Gravity.CENTER
                setPadding(dp(11), dp(7), dp(11), dp(7))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#E5484D"))
                    cornerRadius = dp(16).toFloat()
                }
                setOnClickListener { MiraAutomationRunner.stopTask() }
            }
            container.addView(stopBtn)

            val hudParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = dp(42)
            }

            runCatching {
                wm.addView(container, hudParams)
                hudOverlayView = container
                hudStepText = stepLabel
                hudNarrationText = narrationLabel
            }
        }

        hudStepText?.text = "Mira কাজ করছে • ধাপ ${state.currentStep}/${state.maxSteps}"
        hudNarrationText?.text = state.narration.ifBlank { state.goal }
    }

    fun showTapIndicatorAt(x: Int, y: Int) {
        if (x < 0 || y < 0) return
        mainHandler.post {
            val wm = windowManager ?: return@post
            val ringSize = dp(48)
            if (tapRingView == null) {
                val ring = View(this).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(Color.parseColor("#334EE8FF"))
                        setStroke(dp(3), Color.parseColor("#4EE8FF"))
                    }
                }
                val params = WindowManager.LayoutParams(
                    ringSize,
                    ringSize,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                }
                runCatching {
                    wm.addView(ring, params)
                    tapRingView = ring
                    tapRingParams = params
                }
            }
            val p = tapRingParams ?: return@post
            val r = tapRingView ?: return@post
            p.x = (x - ringSize / 2).coerceAtLeast(0)
            p.y = (y - ringSize / 2).coerceAtLeast(0)
            r.visibility = View.VISIBLE
            runCatching { wm.updateViewLayout(r, p) }
            mainHandler.removeCallbacks(hideTapRingRunnable)
            mainHandler.postDelayed(hideTapRingRunnable, 850L)
        }
    }

    private fun hideLiveHud() {
        mainHandler.removeCallbacks(hideTapRingRunnable)
        val wm = windowManager ?: return
        hudOverlayView?.let { runCatching { wm.removeView(it) } }
        tapRingView?.let { runCatching { wm.removeView(it) } }
        hudOverlayView = null
        hudStepText = null
        hudNarrationText = null
        tapRingView = null
        tapRingParams = null
    }

    fun captureUiSnapshot(): UiSnapshot {
        val root = rootInActiveWindow ?: return UiSnapshot("unknown", "", emptyList())
        val pkg = root.packageName?.toString() ?: "unknown"
        val targets = mutableListOf<UiNodeTarget>()
        val sb = StringBuilder()

        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || targets.size >= 95) return
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val isActionable = node.isClickable || node.isScrollable || node.isEditable
            val hasText = text.isNotEmpty() || desc.isNotEmpty()

            if (rect.width() > 4 && rect.height() > 4 && (isActionable || hasText)) {
                val idx = targets.size
                val label = listOf(text, desc).filter { it.isNotBlank() }.joinToString(" / ")
                val cls = node.className?.toString()?.substringAfterLast('.') ?: "View"
                targets.add(
                    UiNodeTarget(
                        index = idx,
                        centerX = rect.centerX(),
                        centerY = rect.centerY(),
                        label = label,
                        isEditable = node.isEditable
                    )
                )
                val flags = buildList {
                    if (node.isClickable) add("click")
                    if (node.isScrollable) add("scroll")
                    if (node.isEditable) add("edit")
                }.joinToString(",")
                sb.appendLine("[$idx] $cls ($flags) \"${label.take(65)}\" @(${rect.centerX()},${rect.centerY()})")
            }

            for (i in 0 until node.childCount) {
                traverse(node.getChild(i), depth + 1)
            }
        }

        traverse(root, 0)
        return UiSnapshot(pkg, sb.toString(), targets)
    }

    suspend fun takeScreenBitmap(): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return suspendCancellableCoroutine { cont ->
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val bitmap = runCatching {
                            val hw = Bitmap.wrapHardwareBuffer(
                                screenshot.hardwareBuffer,
                                screenshot.colorSpace
                            )
                            val soft = hw?.copy(Bitmap.Config.ARGB_8888, false)
                            hw?.recycle()
                            screenshot.hardwareBuffer.close()
                            soft
                        }.getOrNull()
                        if (cont.isActive) cont.resume(bitmap)
                    }

                    override fun onFailure(errorCode: Int) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            )
        }
    }

    fun performTap(x: Int, y: Int): Boolean {
        if (x < 0 || y < 0) return false
        showTapIndicatorAt(x, y)
        val path = Path().apply { moveTo(x.toFloat(), y.toFloat()) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 90L))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun performLongPress(x: Int, y: Int): Boolean {
        if (x < 0 || y < 0) return false
        showTapIndicatorAt(x, y)
        val path = Path().apply { moveTo(x.toFloat(), y.toFloat()) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 650L))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun performScroll(down: Boolean): Boolean {
        val dm = resources.displayMetrics
        val cx = dm.widthPixels / 2f
        val startY = if (down) dm.heightPixels * 0.72f else dm.heightPixels * 0.30f
        val endY = if (down) dm.heightPixels * 0.28f else dm.heightPixels * 0.72f
        val path = Path().apply {
            moveTo(cx, startY)
            lineTo(cx, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 360L))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun performTypeText(x: Int, y: Int, text: String): Boolean {
        if (x >= 0 && y >= 0) showTapIndicatorAt(x, y)
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (focused != null && focused.isEditable) {
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            val ok = focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                focused.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
            }
            return ok
        }
        if (x >= 0 && y >= 0) {
            performTap(x, y)
        }
        val fallbackEdit = findEditableNode(root) ?: return false
        fallbackEdit.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = fallbackEdit.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            fallbackEdit.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }
        return ok
    }

    private fun findEditableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable) return node
        for (i in 0 until node.childCount) {
            val found = findEditableNode(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    fun openSettingsSection(section: String): Boolean {
        val s = section.trim().lowercase()
        val intent = when {
            s.startsWith("app_info:") -> {
                val pkg = section.substringAfter(":").trim()
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
            }
            s.contains("app") || s.contains("cache") -> Intent(Settings.ACTION_APPLICATION_SETTINGS)
            s.contains("wifi") || s.contains("wi-fi") -> Intent(Settings.ACTION_WIFI_SETTINGS)
            s.contains("bluetooth") -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            s.contains("display") -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
            s.contains("sound") || s.contains("volume") -> Intent(Settings.ACTION_SOUND_SETTINGS)
            s.contains("battery") -> Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
            s.contains("location") -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            else -> Intent(Settings.ACTION_SETTINGS)
        }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

        return runCatching {
            startActivity(intent)
            true
        }.getOrElse {
            runCatching {
                startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }.getOrDefault(false)
        }
    }

    fun launchAppByQuery(query: String): Boolean = launchAppFromAnyContext(this, query)

    fun getInstalledAppsSample(): String {
        val pm = packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }

        // Prioritize user-facing & popular apps first so YouTube, WhatsApp, Chrome etc. are never truncated
        val sorted = resolved.sortedBy { info ->
            val pkg = info.activityInfo.packageName
            val isSys = (info.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val isPopular = pkg.contains("youtube") || pkg.contains("whatsapp") ||
                pkg.contains("facebook") || pkg.contains("chrome") || pkg.contains("instagram")
            when {
                isPopular -> 0
                !isSys -> 1
                else -> 2
            }
        }

        return sorted.distinctBy { it.activityInfo.packageName }.take(120).joinToString(", ") { info ->
            "${info.loadLabel(pm)} (${info.activityInfo.packageName})"
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    companion object {
        @Volatile
        var instance: MiraAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val localizedAliases = mapOf(
            "ইউটিউব" to listOf("youtube", "com.google.android.youtube"),
            "यूट्यूब" to listOf("youtube", "com.google.android.youtube"),
            "youtube" to listOf("youtube", "com.google.android.youtube"),
            "ফেসবুক" to listOf("facebook", "com.facebook.katana", "com.facebook.lite"),
            "फेसबुक" to listOf("facebook", "com.facebook.katana"),
            "হোয়াটসঅ্যাপ" to listOf("whatsapp", "com.whatsapp"),
            "व्हाट्सएप" to listOf("whatsapp", "com.whatsapp"),
            "ইনস্টাগ্রাম" to listOf("instagram", "com.instagram.android"),
            "इंस्टाग्राम" to listOf("instagram", "com.instagram.android"),
            "ক্রোম" to listOf("chrome", "com.android.chrome"),
            "क्रोम" to listOf("chrome", "com.android.chrome"),
            "গুগল" to listOf("google", "com.google.android.googlequicksearchbox"),
            "প্লে স্টোর" to listOf("play store", "com.android.vending"),
            "प्ले स्टोर" to listOf("play store", "com.android.vending"),
            "সেটিংস" to listOf("settings", "com.android.settings"),
            "सेटिंग्स" to listOf("settings", "com.android.settings"),
            "ক্যামেরা" to listOf("camera"),
            "कैमरा" to listOf("camera"),
            "গ্যালারি" to listOf("gallery", "photos"),
            "गैलरी" to listOf("gallery", "photos"),
            "টেলিগ্রাম" to listOf("telegram", "org.telegram.messenger"),
            "জিমেইল" to listOf("gmail", "com.google.android.gm"),
            "ক্যালকুলেটর" to listOf("calculator"),
            "ম্যাপস" to listOf("maps", "com.google.android.apps.maps")
        )

        fun launchAppFromAnyContext(context: Context, query: String): Boolean {
            val q = query.trim().lowercase()
            if (q.isBlank()) return false

            if (q == "settings" || q.contains("সেটিং") || q.contains("सेटिंग")) {
                val intent = Intent(Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                return runCatching { context.startActivity(intent); true }.getOrDefault(false)
            }

            val searchTokens = buildList {
                add(q)
                localizedAliases.forEach { (k, aliases) ->
                    if (q.contains(k)) addAll(aliases)
                }
            }.distinct()

            val pm = context.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(mainIntent, 0)
            }

            val match = searchTokens.firstNotNullOfOrNull { tok ->
                resolved.firstOrNull { info ->
                    val label = info.loadLabel(pm).toString().lowercase()
                    val pkg = info.activityInfo.packageName.lowercase()
                    label == tok || pkg == tok
                } ?: resolved.firstOrNull { info ->
                    val label = info.loadLabel(pm).toString().lowercase()
                    val pkg = info.activityInfo.packageName.lowercase()
                    label.contains(tok) || pkg.contains(tok)
                }
            } ?: return false

            val launchIntent = pm.getLaunchIntentForPackage(match.activityInfo.packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            } ?: return false

            return runCatching {
                context.startActivity(launchIntent)
                true
            }.getOrDefault(false)
        }
    }
}
