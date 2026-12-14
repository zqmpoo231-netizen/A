package com.example.automation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Screen observation occurs on demand during automation steps.
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) {
            instance = null
            _isConnected.value = false
        }
    }

    fun captureUiSnapshot(): UiSnapshot {
        val root = rootInActiveWindow ?: return UiSnapshot("unknown", "", emptyList())
        val pkg = root.packageName?.toString() ?: "unknown"
        val targets = mutableListOf<UiNodeTarget>()
        val sb = StringBuilder()

        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || targets.size >= 75) return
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
                sb.appendLine("[$idx] $cls ($flags) \"${label.take(60)}\" @(${rect.centerX()},${rect.centerY()})")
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
        val path = Path().apply { moveTo(x.toFloat(), y.toFloat()) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 90L))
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
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 340L))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun performTypeText(x: Int, y: Int, text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (focused != null && focused.isEditable) {
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        }
        if (x >= 0 && y >= 0) {
            performTap(x, y)
        }
        val fallbackEdit = findEditableNode(root) ?: return false
        fallbackEdit.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return fallbackEdit.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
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

    fun launchAppByQuery(query: String): Boolean {
        val q = query.trim().lowercase()
        if (q.isBlank()) return false

        if (q == "settings" || q.contains("সেটিং")) {
            val intent = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
            return true
        }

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

        val match = resolved.firstOrNull { info ->
            val label = info.loadLabel(pm).toString().lowercase()
            val pkg = info.activityInfo.packageName.lowercase()
            label == q || pkg == q || label.contains(q) || pkg.contains(q)
        } ?: return false

        val launchIntent = pm.getLaunchIntentForPackage(match.activityInfo.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return false

        startActivity(launchIntent)
        return true
    }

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
        return resolved.take(35).joinToString(", ") { info ->
            "${info.loadLabel(pm)} (${info.activityInfo.packageName})"
        }
    }

    companion object {
        @Volatile
        var instance: MiraAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()
    }
}
