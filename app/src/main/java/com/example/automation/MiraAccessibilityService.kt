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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

enum class ScrollDirection {
    DOWN,
    UP,
    LEFT,
    RIGHT
}

data class UiNodeTarget(
    val index: Int,
    val centerX: Int,
    val centerY: Int,
    val label: String,
    val isEditable: Boolean,
    val isClickable: Boolean = false,
    val isEnabled: Boolean = true
)

data class CacheTargetApp(
    val label: String,
    val packageName: String
)

enum class CacheClearOutcome {
    CLEARED,
    ALREADY_ZERO,
    UNSUPPORTED_UI
}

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
                    updateHudForCurrentWindow(autoState)
                } else {
                    hideLiveHud()
                }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val autoState = MiraAutomationRunner.state.value
            if (autoState.isRunning) {
                updateHudForCurrentWindow(autoState)
            }
        }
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

    private fun updateHudForCurrentWindow(state: AutomationState) {
        val currentPkg = rootInActiveWindow?.packageName?.toString()
        // Prevent overlapping Mira's own in-app top automation banner when Mira is foregrounded
        if (currentPkg == packageName) {
            hudOverlayView?.visibility = View.GONE
            return
        }
        showOrUpdateLiveHud(state)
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

        hudOverlayView?.visibility = View.VISIBLE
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
            if (node == null || targets.size >= 100) return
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
                        isEditable = node.isEditable,
                        isClickable = node.isClickable,
                        isEnabled = node.isEnabled
                    )
                )
                val flags = buildList {
                    if (node.isClickable) add("click")
                    if (node.isScrollable) add("scroll")
                    if (node.isEditable) add("edit")
                    if (!node.isEnabled) add("disabled")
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

    private suspend fun dispatchGestureAwait(gesture: GestureDescription): Boolean {
        val result = withTimeoutOrNull(1800L) {
            suspendCancellableCoroutine<Boolean> { cont ->
                val dispatched = dispatchGesture(
                    gesture,
                    object : GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(true)
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(false)
                        }
                    },
                    mainHandler
                )
                if (!dispatched && cont.isActive) {
                    cont.resume(false)
                }
            }
        }
        return result == true
    }

    suspend fun performSmartTap(targetNodeIndex: Int, x: Int, y: Int): Boolean {
        val snapshot = captureUiSnapshot()
        val matchedTarget = if (targetNodeIndex >= 0) snapshot.targets.getOrNull(targetNodeIndex) else null
        val tx = matchedTarget?.centerX ?: x
        val ty = matchedTarget?.centerY ?: y

        if (tx >= 0 && ty >= 0) {
            showTapIndicatorAt(tx, ty)
            val path = Path().apply { moveTo(tx.toFloat(), ty.toFloat()) }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, 85L))
                .build()
            if (dispatchGestureAwait(gesture)) {
                return true
            }
        }

        // Fallback: direct Accessibility ACTION_CLICK on matching clickable node
        val root = rootInActiveWindow ?: return false
        val node = findBestNodeAtOrByLabel(root, matchedTarget?.label, tx, ty)
        var cur: AccessibilityNodeInfo? = node
        while (cur != null) {
            if (cur.isClickable && cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
            cur = cur.parent
        }
        return false
    }

    suspend fun performLongPressAwait(x: Int, y: Int): Boolean {
        if (x < 0 || y < 0) return false
        showTapIndicatorAt(x, y)
        val path = Path().apply { moveTo(x.toFloat(), y.toFloat()) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 650L))
            .build()
        return dispatchGestureAwait(gesture)
    }

    /**
     * Performs a verified Android scroll:
     * 1) Runs a smooth 480ms awaited swipe across the middle safe viewport.
     * 2) Checks if the visible UI nodes actually changed after scrolling.
     * 3) If unchanged (or gesture rejected by RecyclerView/WebView/nested scroller), falls back
     *    directly to native `ACTION_SCROLL_FORWARD` / `ACTION_SCROLL_BACKWARD` on the largest scrollable container!
     */
    suspend fun performReliableScroll(direction: ScrollDirection): Boolean {
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat().coerceAtLeast(320f)
        val h = dm.heightPixels.toFloat().coerceAtLeast(480f)
        val cx = w * 0.50f
        val cy = h * 0.50f

        val (sx, sy, ex, ey) = when (direction) {
            ScrollDirection.DOWN -> listOf(cx, h * 0.78f, cx, h * 0.24f)
            ScrollDirection.UP -> listOf(cx, h * 0.26f, cx, h * 0.80f)
            ScrollDirection.LEFT -> listOf(w * 0.85f, cy, w * 0.15f, cy)
            ScrollDirection.RIGHT -> listOf(w * 0.15f, cy, w * 0.85f, cy)
        }

        val beforeSig = captureScrollSignature()

        showTapIndicatorAt(sx.toInt(), sy.toInt())
        val path = Path().apply {
            moveTo(sx, sy)
            lineTo(ex, ey)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 480L))
            .build()
        val gestureOk = dispatchGestureAwait(gesture)
        delay(240L)

        val afterSig = captureScrollSignature()
        if (gestureOk && afterSig.isNotBlank() && afterSig != beforeSig) {
            return true
        }

        // Fallback to native Accessibility node scroll action when swipe did not move content
        val root = rootInActiveWindow
        val scrollable = findLargestScrollableNode(root)
        if (scrollable != null) {
            val action = when (direction) {
                ScrollDirection.DOWN, ScrollDirection.LEFT -> AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                ScrollDirection.UP, ScrollDirection.RIGHT -> AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            }
            if (scrollable.performAction(action)) {
                return true
            }
        }
        return gestureOk
    }

    private fun captureScrollSignature(): String {
        val snap = captureUiSnapshot()
        return snap.targets.take(18).joinToString("|") { "${it.label}@${it.centerY}" }
    }

    private fun findLargestScrollableNode(root: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (root == null) return null
        var bestNode: AccessibilityNodeInfo? = null
        var bestArea = 0L

        fun walk(node: AccessibilityNodeInfo?) {
            if (node == null) return
            if (node.isScrollable) {
                val r = Rect()
                node.getBoundsInScreen(r)
                val area = r.width().toLong() * r.height().toLong()
                if (area > bestArea) {
                    bestArea = area
                    bestNode = node
                }
            }
            for (i in 0 until node.childCount) {
                walk(node.getChild(i))
            }
        }
        walk(root)
        return bestNode
    }

    private fun findBestNodeAtOrByLabel(
        root: AccessibilityNodeInfo,
        label: String?,
        x: Int,
        y: Int
    ): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        var bestScore = Int.MAX_VALUE

        fun walk(node: AccessibilityNodeInfo?) {
            if (node == null) return
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val nodeText = listOfNotNull(node.text?.toString()?.trim(), node.contentDescription?.toString()?.trim())
                .filter { it.isNotBlank() }
                .joinToString(" / ")

            if (!label.isNullOrBlank() && nodeText == label) {
                best = node
                bestScore = 0
                return
            }
            if (x >= 0 && y >= 0 && rect.contains(x, y)) {
                val area = (rect.width() * rect.height()).coerceAtLeast(1)
                if (area < bestScore) {
                    bestScore = area
                    best = node
                }
            }
            for (i in 0 until node.childCount) {
                walk(node.getChild(i))
            }
        }
        walk(root)
        return best
    }

    suspend fun performTypeTextAwait(x: Int, y: Int, text: String): Boolean {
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
            performSmartTap(-1, x, y)
            delay(320L)
        }
        val refreshedRoot = rootInActiveWindow ?: return false
        val fallbackEdit = findEditableNode(refreshedRoot) ?: return false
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

    fun resolveCacheTargetApps(goal: String): List<CacheTargetApp> {
        val g = goal.trim().lowercase()
        val pm = packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }.filter { it.activityInfo.packageName != packageName }

        val wantsAllApps = g.contains("সব") || g.contains("সকল") || g.contains("all") ||
            g.contains("सभी") || g.contains("सारे")

        if (!wantsAllApps) {
            // Check if the user named one specific app to clear cache for
            val tokens = buildList {
                localizedAliases.forEach { (k, aliases) ->
                    if (g.contains(k)) addAll(aliases)
                }
                g.replace(Regex("(ক্যাশ|ক্লিয়ার|সাফ|পরিষ্কার|করো|কর|এর|অ্যাপ|cache|clear|clean|app|कैश|साफ़|करो)"), " ")
                    .split(" ")
                    .map { it.trim() }
                    .filter { it.length >= 3 }
                    .forEach { add(it) }
            }.distinct()

            val specific = tokens.firstNotNullOfOrNull { tok ->
                resolved.firstOrNull { info ->
                    val label = info.loadLabel(pm).toString().lowercase()
                    val pkg = info.activityInfo.packageName.lowercase()
                    label == tok || pkg == tok || label.contains(tok) || pkg.contains(tok)
                }
            }
            if (specific != null) {
                return listOf(
                    CacheTargetApp(
                        label = specific.loadLabel(pm).toString().ifBlank { specific.activityInfo.packageName },
                        packageName = specific.activityInfo.packageName
                    )
                )
            }
        }

        val sorted = resolved.sortedBy { info ->
            val pkg = info.activityInfo.packageName.lowercase()
            val isSys = (info.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val isPopular = pkg.contains("youtube") || pkg.contains("whatsapp") ||
                pkg.contains("facebook") || pkg.contains("chrome") || pkg.contains("instagram") ||
                pkg.contains("tiktok") || pkg.contains("messenger") || pkg.contains("telegram") ||
                pkg.contains("spotify") || pkg.contains("vending")
            when {
                !isSys && isPopular -> 0
                !isSys -> 1
                isPopular -> 2
                else -> 3
            }
        }

        return sorted
            .distinctBy { it.activityInfo.packageName }
            .filter { info ->
                val pkg = info.activityInfo.packageName.lowercase()
                !pkg.contains("settings") && !pkg.contains("systemui") && !pkg.contains("launcher")
            }
            .take(30)
            .map { info ->
                CacheTargetApp(
                    label = info.loadLabel(pm).toString().ifBlank { info.activityInfo.packageName },
                    packageName = info.activityInfo.packageName
                )
            }
    }

    suspend fun clearSingleAppCacheNatively(pkg: String): CacheClearOutcome {
        val opened = runCatching {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
            )
            true
        }.getOrDefault(false)
        if (!opened) return CacheClearOutcome.UNSUPPORTED_UI

        // Wait up to 2.4s for the App Info screen to inflate its "Storage" row
        val storageNode = waitForMatchingNode(timeoutMs = 2400L) { label, _ ->
            isStorageRowLabel(label)
        } ?: run {
            val curPkg = rootInActiveWindow?.packageName?.toString()?.lowercase().orEmpty()
            if (curPkg.contains("settings")) {
                performReliableScroll(ScrollDirection.DOWN)
                delay(280L)
                findNodeRecursive(rootInActiveWindow) { label, _ -> isStorageRowLabel(label) }
            } else {
                null
            }
        } ?: return CacheClearOutcome.UNSUPPORTED_UI

        val storageClicked = clickNodeOrCoordinates(storageNode)
        if (!storageClicked) return CacheClearOutcome.UNSUPPORTED_UI

        // Wait up to 2.2s for the Storage / Clear cache screen to load
        var clearCacheNode = waitForMatchingNode(timeoutMs = 2200L) { label, _ ->
            isClearCacheButtonLabel(label)
        }
        if (clearCacheNode == null) {
            performReliableScroll(ScrollDirection.DOWN)
            delay(240L)
            clearCacheNode = findNodeRecursive(rootInActiveWindow) { label, _ ->
                isClearCacheButtonLabel(label)
            }
        }
        if (clearCacheNode == null) return CacheClearOutcome.UNSUPPORTED_UI

        val clickableContainer = findClickableSelfOrAncestor(clearCacheNode)
        val isBtnEnabled = clearCacheNode.isEnabled && (clickableContainer?.isEnabled ?: true)
        if (!isBtnEnabled) {
            return CacheClearOutcome.ALREADY_ZERO
        }

        val tapped = clickNodeOrCoordinates(clickableContainer ?: clearCacheNode)
        delay(350L)
        return if (tapped) CacheClearOutcome.CLEARED else CacheClearOutcome.UNSUPPORTED_UI
    }

    private suspend fun waitForMatchingNode(
        timeoutMs: Long,
        predicate: (String, AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val found = findNodeRecursive(rootInActiveWindow, predicate)
            if (found != null) return found
            delay(170L)
        }
        return null
    }

    private fun findNodeRecursive(
        node: AccessibilityNodeInfo?,
        predicate: (String, AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        if (node == null) return null
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val combined = listOf(text, desc).filter { it.isNotBlank() }.joinToString(" ")
        if (predicate(combined, node)) return node
        for (i in 0 until node.childCount) {
            val childMatch = findNodeRecursive(node.getChild(i), predicate)
            if (childMatch != null) return childMatch
        }
        return null
    }

    private fun findClickableSelfOrAncestor(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        var cur = node
        var steps = 0
        while (cur != null && steps < 5) {
            if (cur.isClickable) return cur
            cur = cur.parent
            steps++
        }
        return null
    }

    private suspend fun clickNodeOrCoordinates(node: AccessibilityNodeInfo): Boolean {
        val target = findClickableSelfOrAncestor(node) ?: node
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (rect.width() > 4 && rect.height() > 4) {
            showTapIndicatorAt(rect.centerX(), rect.centerY())
        }
        if (target.isClickable && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }
        if (rect.width() > 4 && rect.height() > 4) {
            return performSmartTap(-1, rect.centerX(), rect.centerY())
        }
        return false
    }

    private fun isStorageRowLabel(raw: String): Boolean {
        val s = raw.trim().lowercase()
        if (s.isBlank() || s.length > 48) return false
        if (s.contains("clear") || s.contains("মুছ") || s.contains("সাফ") || s.contains("usb")) return false
        return s == "storage" ||
            s.contains("storage & cache") ||
            s.contains("storage and cache") ||
            s == "স্টোরেজ" ||
            s.contains("স্টোরেজ ও ক্যাশ") ||
            s == "स्टोरेज" ||
            s.contains("स्टोरेज और कैश") ||
            (s.contains("storage") && !s.contains("manage") && !s.contains("internal"))
    }

    private fun isClearCacheButtonLabel(raw: String): Boolean {
        val s = raw.trim().lowercase()
        if (s.isBlank() || s.length > 42) return false
        // STRICT SAFETY: Never click "Clear data" / "Clear storage"
        if (s.contains("data") || s.contains("ডেটা") || s.contains("डेटा") || s.contains("manage space")) {
            return false
        }
        return s.contains("clear cache") ||
            s.contains("ক্যাশ সাফ") ||
            s.contains("ক্যাশ মুছ") ||
            s.contains("ক্যাশ পরিষ্কার") ||
            s.contains("ক্যাশ ক্লিয়ার") ||
            s.contains("कैश साफ़") ||
            s.contains("कैश साफ़") ||
            s.contains("कैश मिटा") ||
            s.contains("कैश साफ़ करें")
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
            val svc = instance

            // Detect complex multi-step actions inside an app (so "YouTube খুলে নিচে স্ক্রল করো" continues to agent)
            val wantsCacheClear = g.contains("ক্যাশ") || g.contains("कैश") || g.contains("cache")
            val hasScrollOrSwipe = g.contains("স্ক্রল") || g.contains("নিচে") || g.contains("নীচে") ||
                g.contains("উপরে") || g.contains("সোয়াইপ") || g.contains("ডানে") || g.contains("বামে") ||
                g.contains("स्क्रॉल") || g.contains("नीचे") || g.contains("ऊपर") || g.contains("स्वाइप") ||
                g.contains("scroll") || g.contains("swipe")
            val hasInAppGesture = g.contains("ট্যাপ") || g.contains("ক্লিক") || g.contains("লাইক") ||
                g.contains("সাবস্ক্রাইব") || g.contains("টাইপ") || g.contains("লিখ") ||
                g.contains("टैप") || g.contains("क्लिक") || g.contains("tap") || g.contains("click")
            val isComplexInApp = wantsCacheClear || hasScrollOrSwipe || hasInAppGesture ||
                g.contains("সার্চ") || g.contains("सर्च") || g.contains("search") ||
                g.contains("মেসেজ") || g.contains("পাঠা") || g.contains("ক্লিয়ার") ||
                g.contains("সাফ") || g.contains("সব অ্যাপ")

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

            // 3. Direct Global Navigation & Pure Screen Scroll (zero AI roundtrip when Accessibility is on!)
            val hasAppOpenCue = g.contains("খোল") || g.contains("খুলে") || g.contains("ওপেন") ||
                g.contains("চালু") || g.contains("खोल") || g.contains("open") || g.contains("launch") ||
                g.contains("ইউটিউব") || g.contains("youtube") || g.contains("ক্রোম") || g.contains("chrome") ||
                g.contains("সেটিং") || g.contains("setting") || g.contains("হোয়াটসঅ্যাপ") || g.contains("whatsapp") ||
                g.contains("ফেসবুক") || g.contains("facebook")

            if (svc != null && !hasAppOpenCue && !wantsCacheClear) {
                // Global System Navigation
                when {
                    g.contains("ব্যাক") || g.contains("পেছনে যা") || g.contains("পিছনে যা") ||
                        g.contains("আগের পেজ") || g.contains("बैक") || g.contains("पीछे जा") ||
                        g == "back" || g.contains("go back") -> {
                        svc.performGlobalAction(GLOBAL_ACTION_BACK)
                        return FastActionResult.Completed("পেছনের স্ক্রিনে ফিরে গেছি!")
                    }
                    g.contains("হোমে যা") || g.contains("হোম স্ক্রিন") || g.contains("होम स्क्रीन") ||
                        g == "home" || g.contains("go home") -> {
                        svc.performGlobalAction(GLOBAL_ACTION_HOME)
                        return FastActionResult.Completed("হোম স্ক্রিনে নিয়ে এসেছি!")
                    }
                    g.contains("রিসেন্ট") || g.contains("recents") || g.contains("recent apps") -> {
                        svc.performGlobalAction(GLOBAL_ACTION_RECENTS)
                        return FastActionResult.Completed("রিসেন্ট অ্যাপগুলো দেখাচ্ছি!")
                    }
                    g.contains("কুইক সেটিংস") || g.contains("quick settings") -> {
                        svc.performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
                        return FastActionResult.Completed("কুইক সেটিংস নামিয়েছি!")
                    }
                    g.contains("নোটিফিকেশন") || g.contains("नोटिफिकेशन") || g.contains("notification") -> {
                        svc.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
                        return FastActionResult.Completed("নোটিফিকেশন প্যানেল নামিয়েছি!")
                    }
                    (g.contains("স্ক্রিনশট") || g.contains("स्क्रीनशॉट") || g.contains("screenshot")) &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> {
                        svc.performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
                        return FastActionResult.Completed("স্ক্রিনশট নিয়ে নিয়েছি!")
                    }
                }

                // Pure Direct Scroll / Swipe on current screen
                if (hasScrollOrSwipe && !hasInAppGesture) {
                    val dir = when {
                        g.contains("উপরে") || g.contains("ऊपर") || g.contains("scroll up") || g.contains("up") ->
                            ScrollDirection.UP
                        g.contains("ডানে") || g.contains("দাएं") || g.contains("right") ->
                            ScrollDirection.RIGHT
                        g.contains("বামে") || g.contains("बाएं") || g.contains("left") ->
                            ScrollDirection.LEFT
                        else -> ScrollDirection.DOWN
                    }
                    val repeatCount = if (g.contains("অনেক") || g.contains("বেশি") || g.contains("বেশি করে")) 2 else 1
                    svc.serviceScope.launch {
                        repeat(repeatCount) { idx ->
                            svc.performReliableScroll(dir)
                            if (idx + 1 < repeatCount) delay(280L)
                        }
                    }
                    val msg = when (dir) {
                        ScrollDirection.DOWN -> "স্ক্রিন নিচে স্ক্রল করেছি!"
                        ScrollDirection.UP -> "স্ক্রিন উপরে স্ক্রল করেছি!"
                        ScrollDirection.LEFT -> "বামে সোয়াইপ করেছি!"
                        ScrollDirection.RIGHT -> "ডানে সোয়াইপ করেছি!"
                    }
                    return FastActionResult.Completed(msg)
                }
            }

            // 4. YouTube open OR search/play OR open+scroll
            if (g.contains("ইউটিউব") || g.contains("यूट्यूब") || g.contains("youtube")) {
                val isSearchOrPlay = g.contains("সার্চ") || g.contains("খোঁজ") || g.contains("গান") ||
                    g.contains("ভিডিও") || g.contains("চালা") || g.contains("দেখাও") ||
                    g.contains("सर्च") || g.contains("गाना") || g.contains("वीडियो") || g.contains("चलाओ") ||
                    g.contains("search") || g.contains("play") || g.contains("watch")

                if (!isSearchOrPlay) {
                    val launched = launchAppFromAnyContext(ctx, "youtube") ||
                        launchUrl(ctx, "https://www.youtube.com")
                    if (launched) {
                        return if (isComplexInApp && svc != null) {
                            FastActionResult.ContinueWithAgent(
                                agentGoal = clean,
                                maxSteps = 12,
                                initialDelayMs = 2000L,
                                logMessage = "YouTube খুলেছি, এবার ভেতরের কাজ করছি..."
                            )
                        } else {
                            FastActionResult.Completed("YouTube খুলে দিয়েছি!")
                        }
                    }
                } else {
                    val query = extractSearchQuery(clean, listOf("ইউটিউব", "यूट्यूब", "youtube", "তে", "এ", "মেঁ", "में", "पर", "on", "in"))
                    if (query.isNotBlank()) {
                        val opened = launchYouTubeSearch(ctx, query)
                        if (opened) {
                            val wantsPlay = g.contains("চালা") || g.contains("প্লে") || g.contains("শোনা") ||
                                g.contains("দেখাও") || g.contains("चलाओ") || g.contains("play") || g.contains("watch")
                            return if ((wantsPlay || isComplexInApp) && svc != null) {
                                FastActionResult.ContinueWithAgent(
                                    agentGoal = "YouTube search results for '$query' are opening. Complete the user goal: $clean",
                                    maxSteps = 8,
                                    initialDelayMs = 2300L,
                                    logMessage = "YouTube-এ '$query' খুলেছি; পরের ধাপ করছি..."
                                )
                            } else {
                                FastActionResult.Completed("YouTube-এ \"$query\" খুলে দিয়েছি!")
                            }
                        }
                    }
                }
            }

            // 5. Google / Chrome Search
            if ((g.contains("গুগল") || g.contains("ক্রোম") || g.contains("google") || g.contains("chrome")) &&
                (g.contains("সার্চ") || g.contains("খোঁজ") || g.contains("सर्च") || g.contains("search"))
            ) {
                val query = extractSearchQuery(clean, listOf("গুগল", "ক্রোম", "google", "chrome", "গুগলে", "ক্রোমে"))
                if (query.isNotBlank() && launchUrl(ctx, "https://www.google.com/search?q=${Uri.encode(query)}")) {
                    return if (hasScrollOrSwipe && svc != null) {
                        FastActionResult.ContinueWithAgent(
                            agentGoal = clean,
                            maxSteps = 10,
                            initialDelayMs = 2000L,
                            logMessage = "Google-এ '$query' সার্চ করেছি, এবার স্ক্রল করছি..."
                        )
                    } else {
                        FastActionResult.Completed("Google-এ \"$query\" সার্চ করে দিয়েছি!")
                    }
                }
            }

            // 6. Dialer / Call (Play-policy compliant ACTION_DIAL — no CALL_PHONE needed)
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

            // 7. Alarms / Clock
            if (g.contains("অ্যালার্ম") || g.contains("अलार्म") || g.contains("alarm")) {
                val alarmIntent = Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { ctx.startActivity(alarmIntent); true }.getOrDefault(false)) {
                    return FastActionResult.Completed("অ্যালার্ম স্ক্রিন খুলে দিয়েছি!")
                }
            }

            // 8. Quick Settings sections (skip if user asked to clear cache across apps)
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
                    return if (hasScrollOrSwipe && svc != null) {
                        FastActionResult.ContinueWithAgent(
                            agentGoal = clean,
                            maxSteps = 10,
                            initialDelayMs = 1700L,
                            logMessage = "সেটিংস খুলেছি, এবার পরের কাজ করছি..."
                        )
                    } else {
                        FastActionResult.Completed("সেটিংস খুলে দিয়েছি!")
                    }
                }
            }

            // 9. Simple or compound installed app launch
            val hasOpenVerb = g.contains("খোল") || g.contains("খুলে") || g.contains("ওপেন") ||
                g.contains("চালু") || g.contains("खोल") || g.contains("open") || g.contains("launch")

            if (hasOpenVerb && !wantsCacheClear) {
                val appLabel = launchAppWithLabel(ctx, clean)
                if (appLabel != null) {
                    return if (isComplexInApp && svc != null) {
                        FastActionResult.ContinueWithAgent(
                            agentGoal = clean,
                            maxSteps = 15,
                            initialDelayMs = 1900L,
                            logMessage = "$appLabel খুলেছি, এবার ভেতরের কাজ করছি..."
                        )
                    } else {
                        FastActionResult.Completed("$appLabel খুলে দিয়েছি!")
                    }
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
