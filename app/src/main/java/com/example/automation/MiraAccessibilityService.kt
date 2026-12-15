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

        sealed class FastActionResult {
            data class Completed(val message: String) : FastActionResult()
            data class ContinueWithAgent(
                val agentGoal: String,
                val maxSteps: Int = 8,
                val initialDelayMs: Long = 2000L,
                val logMessage: String
            ) : FastActionResult()
            data object NotHandled : FastActionResult()
        }

        private val localizedAliases = mapOf(
            "ইউটিউব মিউজিক" to listOf("youtube music", "com.google.android.apps.youtube.music"),
            "ইউটিউব" to listOf("youtube", "com.google.android.youtube"),
            "यूट्यूब" to listOf("youtube", "com.google.android.youtube"),
            "youtube" to listOf("youtube", "com.google.android.youtube"),
            "ফেসবুক" to listOf("facebook", "com.facebook.katana", "com.facebook.lite"),
            "फेसबुक" to listOf("facebook", "com.facebook.katana"),
            "মেসেঞ্জার" to listOf("messenger", "com.facebook.orca", "com.facebook.mlite"),
            "হোয়াটসঅ্যাপ" to listOf("whatsapp", "com.whatsapp", "com.whatsapp.w4b"),
            "व्हाट्सएप" to listOf("whatsapp", "com.whatsapp"),
            "ইনস্টাগ্রাম" to listOf("instagram", "com.instagram.android"),
            "इंस्टाग्राम" to listOf("instagram", "com.instagram.android"),
            "ক্রোম" to listOf("chrome", "com.android.chrome"),
            "क्रोम" to listOf("chrome", "com.android.chrome"),
            "গুগল" to listOf("google", "com.google.android.googlequicksearchbox"),
            "প্লে স্টোর" to listOf("play store", "google play", "com.android.vending"),
            "प्ले स्टोर" to listOf("play store", "google play", "com.android.vending"),
            "সেটিংস" to listOf("settings", "com.android.settings"),
            "सेटिंग्स" to listOf("settings", "com.android.settings"),
            "ক্যামেরা" to listOf("camera"),
            "कैमरा" to listOf("camera"),
            "গ্যালারি" to listOf("gallery", "photos", "com.sec.android.gallery3d", "com.google.android.apps.photos"),
            "गैलरी" to listOf("gallery", "photos", "com.google.android.apps.photos"),
            "ফটোজ" to listOf("photos", "com.google.android.apps.photos"),
            "টেলিগ্রাম" to listOf("telegram", "org.telegram.messenger"),
            "জিমেইল" to listOf("gmail", "com.google.android.gm"),
            "ক্যালকুলেটর" to listOf("calculator"),
            "ম্যাপস" to listOf("maps", "com.google.android.apps.maps"),
            "স্পটিফাই" to listOf("spotify", "com.spotify.music"),
            "টিকটক" to listOf("tiktok", "com.zhiliaoapp.musically"),
            "স্ন্যাপচ্যাট" to listOf("snapchat", "com.snapchat.android"),
            "বিকাশ" to listOf("bkash", "com.bKash.customerapp"),
            "নগদ" to listOf("nagad", "com.konasl.nagad"),
            "ঘড়ি" to listOf("clock", "com.google.android.deskclock", "com.sec.android.app.clockpackage"),
            "ফোন" to listOf("phone", "dialer"),
            "মেসেজ" to listOf("messages", "messaging"),
            "ফাইল" to listOf("files", "my files"),
            "নোট" to listOf("notes", "keep notes")
        )

        private val fillerWords = listOf(
            "ঠিক আছে", "আচ্ছা", "আবার", "দয়া করে", "দয়া করে", "একটু", "প্লিজ", "আমার", "ফোনের",
            "থেকে", "অ্যাপটি", "অ্যাপটা", "অ্যাপ", "খুলে দাও", "খুলে দে", "খোলো", "খোল", "ওপেন করো", "ওপেন কর", "ওপেন",
            "চালু করো", "চালু কর", "চালাও", "টা", "টি",
            "ठीक है", "अच्छा", "फिर से", "जरा", "प्लीज", "खोल दो", "खोलो", "चलाओ", "ऐप",
            "please", "open", "launch", "start", "the", "app", "again", "ok", "okay"
        )

        private fun normalizeAppQuery(raw: String): String {
            var s = raw.lowercase()
                .replace(Regex("[।.,!?\"'`~:;()\\[\\]]"), " ")
            fillerWords.forEach { w ->
                s = s.replace(w, " ")
            }
            return s.replace(Regex("\\s+"), " ").trim()
        }

        private fun launchContext(context: Context): Context = instance ?: context

        fun executeFastNativeAction(context: Context, goal: String): FastActionResult {
            val ctx = launchContext(context)
            val clean = goal.trim()
            val g = clean.lowercase()

            // 1. Flashlight / Torch
            if (g.contains("টর্চ") || g.contains("ফ্ল্যাশ") || g.contains("ফ্লাশ") ||
                g.contains("লাইট") || g.contains("टॉर्च") || g.contains("फ्लैश") ||
                g.contains("torch") || g.contains("flashlight")
            ) {
                val turnOff = g.contains("অফ") || g.contains("বন্ধ") || g.contains("নেভা") ||
                    g.contains("बंद") || g.contains("ऑफ") || g.contains("off")
                val turnOn = !turnOff
                val ok = toggleTorch(ctx, turnOn)
                if (ok) {
                    return FastActionResult.Completed(
                        if (turnOn) "ফ্ল্যাশলাইট অন করে দিয়েছি!" else "ফ্ল্যাশলাইট বন্ধ করে দিয়েছি!"
                    )
                }
            }

            // 2. Volume / Mute control
            if (g.contains("ভলিউম") || g.contains("সাউন্ড") || g.contains("আওয়াজ") ||
                g.contains("आवाज") || g.contains("वॉल्यूम") || g.contains("volume")
            ) {
                val msg = adjustMediaVolume(ctx, g)
                if (msg != null) return FastActionResult.Completed(msg)
            }

            // 3. YouTube open OR search/play
            if (g.contains("ইউটিউব") || g.contains("यूट्यूब") || g.contains("youtube")) {
                val isSearchOrPlay = g.contains("সার্চ") || g.contains("খোঁজ") || g.contains("গান") ||
                    g.contains("ভিডিও") || g.contains("চালা") || g.contains("দেখাও") ||
                    g.contains("सर्च") || g.contains("गाना") || g.contains("वीडियो") || g.contains("चलाओ") ||
                    g.contains("search") || g.contains("play") || g.contains("watch")

                if (!isSearchOrPlay) {
                    val launched = launchAppFromAnyContext(ctx, "youtube") ||
                        launchUrl(ctx, "https://www.youtube.com")
                    if (launched) {
                        return FastActionResult.Completed("YouTube খুলে দিয়েছি!")
                    }
                } else {
                    val query = extractSearchQuery(clean, listOf("ইউটিউব", "यूट्यूब", "youtube", "তে", "এ", "মেঁ", "में", "पर", "on", "in"))
                    if (query.isNotBlank()) {
                        val opened = launchYouTubeSearch(ctx, query)
                        if (opened) {
                            val wantsPlay = g.contains("চালা") || g.contains("প্লে") || g.contains("শোনা") ||
                                g.contains("দেখাও") || g.contains("चलाओ") || g.contains("play") || g.contains("watch")
                            return if (wantsPlay && instance != null) {
                                FastActionResult.ContinueWithAgent(
                                    agentGoal = "YouTube search results for '$query' are opening. Tap the first matching video card to play it, then immediately return done.",
                                    maxSteps = 6,
                                    initialDelayMs = 2300L,
                                    logMessage = "YouTube search launched for '$query'; tapping video..."
                                )
                            } else {
                                FastActionResult.Completed("YouTube-এ \"$query\" খুলে দিয়েছি!")
                            }
                        }
                    }
                }
            }

            // 4. Google / Chrome Search
            if ((g.contains("গুগল") || g.contains("ক্রোম") || g.contains("google") || g.contains("chrome")) &&
                (g.contains("সার্চ") || g.contains("খোঁজ") || g.contains("सर्च") || g.contains("search"))
            ) {
                val query = extractSearchQuery(clean, listOf("গুগল", "ক্রোম", "google", "chrome", "গুগলে", "ক্রোমে"))
                if (query.isNotBlank() && launchUrl(ctx, "https://www.google.com/search?q=${Uri.encode(query)}")) {
                    return FastActionResult.Completed("Google-এ \"$query\" সার্চ করে দিয়েছি!")
                }
            }

            // 5. Dialer / Call (Play-policy compliant ACTION_DIAL — no CALL_PHONE needed)
            if ((g.contains("ডায়াল") || g.contains("কল কর") || g.contains("कॉल") || g.contains("dial") || g.contains("call ")) &&
                !g.contains("হোয়াটসঅ্যাপ") && !g.contains("whatsapp")
            ) {
                val digits = clean.filter { it.isDigit() || it == '+' }
                val dialIntent = if (digits.length >= 3) {
                    Intent(Intent.ACTION_DIAL, Uri.parse("tel:$digits"))
                } else {
                    Intent(Intent.ACTION_DIAL)
                }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { ctx.startActivity(dialIntent); true }.getOrDefault(false)) {
                    return FastActionResult.Completed(
                        if (digits.length >= 3) "ডায়ালারে $digits নম্বর তুলে দিয়েছি!" else "ফোন ডায়ালার খুলে দিয়েছি!"
                    )
                }
            }

            // 6. Alarms / Clock
            if (g.contains("অ্যালার্ম") || g.contains("अलार्म") || g.contains("alarm")) {
                val alarmIntent = Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { ctx.startActivity(alarmIntent); true }.getOrDefault(false)) {
                    return FastActionResult.Completed("অ্যালার্ম স্ক্রিন খুলে দিয়েছি!")
                }
            }

            // 7. Quick Settings sections (skip if user asked to clear cache across apps)
            val wantsCacheClear = g.contains("ক্যাশ") || g.contains("कैश") || g.contains("cache")
            if (!wantsCacheClear && (g.contains("সেটিং") || g.contains("सेटिंग") || g.contains("setting") ||
                    g.contains("ওয়াইফাই") || g.contains("wifi") || g.contains("wi-fi") ||
                    g.contains("ব্লুটুথ") || g.contains("bluetooth"))
            ) {
                val intent = when {
                    g.contains("ওয়াইফাই") || g.contains("वाईफाई") || g.contains("wifi") || g.contains("wi-fi") ->
                        Intent(Settings.ACTION_WIFI_SETTINGS)
                    g.contains("ব্লুটুথ") || g.contains("ब्लूटूथ") || g.contains("bluetooth") ->
                        Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                    g.contains("ডিসপ্লে") || g.contains("display") || g.contains("ব্রাইটনেস") ->
                        Intent(Settings.ACTION_DISPLAY_SETTINGS)
                    g.contains("সাউন্ড") || g.contains("sound") ->
                        Intent(Settings.ACTION_SOUND_SETTINGS)
                    g.contains("ব্যাটারি") || g.contains("battery") ->
                        Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
                    g.contains("লোকেশন") || g.contains("location") ->
                        Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                    g.contains("অ্যাপ") || g.contains("app") ->
                        Intent(Settings.ACTION_APPLICATION_SETTINGS)
                    else -> Intent(Settings.ACTION_SETTINGS)
                }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { ctx.startActivity(intent); true }.getOrDefault(false)) {
                    return FastActionResult.Completed("সেটিংস খুলে দিয়েছি!")
                }
            }

            // 8. Simple direct app launch for any installed app (even when Accessibility is active!)
            val isComplexInApp = wantsCacheClear ||
                g.contains("সার্চ") || g.contains("सर्च") || g.contains("search") ||
                g.contains("মেসেজ") || g.contains("পাঠা") || g.contains("ক্লিয়ার") ||
                g.contains("সাফ") || g.contains("সব অ্যাপ")
            val hasOpenVerb = g.contains("খোল") || g.contains("খুলে") || g.contains("ওপেন") ||
                g.contains("চালু") || g.contains("खोल") || g.contains("open") || g.contains("launch")

            if (hasOpenVerb && !isComplexInApp) {
                val appLabel = launchAppWithLabel(ctx, clean)
                if (appLabel != null) {
                    return FastActionResult.Completed("$appLabel খুলে দিয়েছি!")
                }
            }

            return FastActionResult.NotHandled
        }

        private fun toggleTorch(context: Context, turnOn: Boolean): Boolean {
            return runCatching {
                val cm = context.getSystemService(Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager
                val camId = cm.cameraIdList.firstOrNull { id ->
                    cm.getCameraCharacteristics(id)
                        .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                } ?: return false
                cm.setTorchMode(camId, turnOn)
                true
            }.getOrDefault(false)
        }

        private fun adjustMediaVolume(context: Context, lowerGoal: String): String? {
            return runCatching {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
                val stream = android.media.AudioManager.STREAM_MUSIC
                val max = am.getStreamMaxVolume(stream)
                val cur = am.getStreamVolume(stream)
                when {
                    lowerGoal.contains("মিউট") || lowerGoal.contains("বন্ধ") || lowerGoal.contains("mute") -> {
                        am.setStreamVolume(stream, 0, android.media.AudioManager.FLAG_SHOW_UI)
                        "ভলিউম মিউট করেছি।"
                    }
                    lowerGoal.contains("ফুল") || lowerGoal.contains("সবচেয়ে বেশি") || lowerGoal.contains("max") -> {
                        am.setStreamVolume(stream, max, android.media.AudioManager.FLAG_SHOW_UI)
                        "ভলিউম ফুল করে দিয়েছি।"
                    }
                    lowerGoal.contains("কমা") || lowerGoal.contains("আস্তে") || lowerGoal.contains("कम") ||
                        lowerGoal.contains("down") || lowerGoal.contains("low") -> {
                        val next = (cur - maxOf(2, max / 5)).coerceAtLeast(0)
                        am.setStreamVolume(stream, next, android.media.AudioManager.FLAG_SHOW_UI)
                        "ভলিউম কমিয়ে দিয়েছি।"
                    }
                    lowerGoal.contains("বাড়া") || lowerGoal.contains("বেশি") || lowerGoal.contains("बढ़ा") ||
                        lowerGoal.contains("up") || lowerGoal.contains("high") -> {
                        val next = (cur + maxOf(2, max / 5)).coerceAtMost(max)
                        am.setStreamVolume(stream, next, android.media.AudioManager.FLAG_SHOW_UI)
                        "ভলিউম বাড়িয়ে দিয়েছি।"
                    }
                    else -> null
                }
            }.getOrNull()
        }

        private fun extractSearchQuery(raw: String, extraStrip: List<String>): String {
            var q = raw.lowercase()
                .replace(Regex("[।.,!?\"'`~:;()\\[\\]]"), " ")
            val commonVerbs = listOf(
                "সার্চ করো", "সার্চ কর", "সার্চ", "খোঁজো", "খুঁজে দাও", "চালাও", "প্লে করো", "দেখাও", "শোনাও",
                "খোলো", "খুলে দাও", "ওপেন করো", "ঠিক আছে", "একটু", "প্লিজ", "দয়া করে", "আবার",
                "सर्च करो", "सर्च", "चलाओ", "दिखाओ", "खोलो", "प्लीज",
                "search for", "search", "play", "watch", "open", "please", "on"
            )
            (extraStrip + commonVerbs).forEach { tok ->
                q = q.replace(tok.lowercase(), " ")
            }
            return q.replace(Regex("\\s+"), " ").trim()
        }

        private fun launchYouTubeSearch(context: Context, query: String): Boolean {
            val ytIntent = Intent(Intent.ACTION_SEARCH).apply {
                setPackage("com.google.android.youtube")
                putExtra("query", query)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            if (runCatching { context.startActivity(ytIntent); true }.getOrDefault(false)) {
                return true
            }
            return launchUrl(context, "https://www.youtube.com/results?search_query=${Uri.encode(query)}")
        }

        private fun launchUrl(context: Context, url: String): Boolean {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return runCatching { context.startActivity(intent); true }.getOrDefault(false)
        }

        fun launchAppFromAnyContext(context: Context, query: String): Boolean {
            return launchAppWithLabel(context, query) != null
        }

        fun launchAppWithLabel(context: Context, query: String): String? {
            val ctx = launchContext(context)
            val rawLower = query.trim().lowercase()
            val cleaned = normalizeAppQuery(rawLower)
            val q = cleaned.ifBlank { rawLower }
            if (q.isBlank()) return null

            if (q == "settings" || q.contains("সেটিং") || q.contains("सेटिंग")) {
                val intent = Intent(Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                return if (runCatching { ctx.startActivity(intent); true }.getOrDefault(false)) {
                    "Settings"
                } else null
            }

            val searchTokens = buildList {
                if (cleaned.isNotBlank()) add(cleaned)
                add(rawLower)
                localizedAliases.forEach { (k, aliases) ->
                    if (rawLower.contains(k) || cleaned.contains(k)) addAll(aliases)
                }
                cleaned.split(" ").filter { it.length >= 3 }.forEach { add(it) }
            }.distinct()

            val pm = ctx.packageManager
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
            } ?: return null

            val launchIntent = pm.getLaunchIntentForPackage(match.activityInfo.packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            } ?: return null

            return if (runCatching { ctx.startActivity(launchIntent); true }.getOrDefault(false)) {
                match.loadLabel(pm).toString().ifBlank { query }
            } else null
        }
    }
}
