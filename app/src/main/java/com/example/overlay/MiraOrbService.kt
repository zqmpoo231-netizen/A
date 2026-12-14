package com.example.overlay

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.automation.MiraAutomationRunner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

class MiraOrbService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var windowManager: WindowManager? = null
    private var orbRootView: LinearLayout? = null
    private var menuPanel: LinearLayout? = null
    private var statusBadge: TextView? = null
    private var observerJob: Job? = null
    private var isMenuOpen = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (Settings.canDrawOverlays(this)) {
            setupFloatingOrb()
        }
        _isOrbRunning.value = true

        observerJob = serviceScope.launch {
            MiraAutomationRunner.state.collect { autoState ->
                statusBadge?.apply {
                    if (autoState.isRunning) {
                        visibility = View.VISIBLE
                        text = "Mira: ${autoState.narration}"
                    } else if (!isMenuOpen) {
                        visibility = View.GONE
                    }
                }
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupFloatingOrb() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(20)
            y = dp(220)
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
        }

        // Row holding the draggable glowing orb + live status pill
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val orbSize = dp(58)
        val orbView = TextView(this).apply {
            text = "✦"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            gravity = Gravity.CENTER
            contentDescription = "Mira Floating Orb"
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    Color.parseColor("#4EE8FF"),
                    Color.parseColor("#A77BFF"),
                    Color.parseColor("#FF7EB6")
                )
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(2), Color.parseColor("#CCFFFFFF"))
            }
            elevation = dp(10).toFloat()
        }

        val statusView = TextView(this).apply {
            visibility = View.GONE
            setTextColor(Color.parseColor("#F6F4FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            maxWidth = dp(210)
            setPadding(dp(12), dp(7), dp(12), dp(7))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E6131024"))
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.parseColor("#4EE8FF"))
            }
        }
        val statusLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(8) }

        topRow.addView(orbView, LinearLayout.LayoutParams(orbSize, orbSize))
        topRow.addView(statusView, statusLp)
        statusBadge = statusView

        // Expandable quick menu next to orb
        val quickMenu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F2131024"))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), Color.parseColor("#4EE8FF"))
            }
        }
        val menuLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) }

        fun makeActionChip(label: String, accentHex: String, onClick: () -> Unit): TextView {
            return TextView(this).apply {
                text = label
                setTextColor(Color.parseColor(accentHex))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(dp(14), dp(9), dp(14), dp(9))
                minHeight = dp(44)
                gravity = Gravity.CENTER_VERTICAL
                setOnClickListener { onClick() }
            }
        }

        quickMenu.addView(makeActionChip("Open Mira & Talk", "#4EE8FF") {
            toggleMenu(false)
            val launch = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_START_VOICE, true)
            }
            startActivity(launch)
        })
        quickMenu.addView(makeActionChip("Stop Phone Task", "#FFBE55") {
            MiraAutomationRunner.stopTask()
            toggleMenu(false)
        })
        quickMenu.addView(makeActionChip("Hide Orb", "#FF7EB6") {
            stopSelf()
        })

        menuPanel = quickMenu
        container.addView(topRow)
        container.addView(quickMenu, menuLp)

        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        orbView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x
                    initY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        moved = true
                        params.x = initX + dx
                        params.y = initY + dy
                        windowManager?.updateViewLayout(container, params)
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        toggleMenu(!isMenuOpen)
                    }
                    true
                }

                else -> false
            }
        }

        orbRootView = container
        windowManager?.addView(container, params)
    }

    private fun toggleMenu(open: Boolean) {
        isMenuOpen = open
        menuPanel?.visibility = if (open) View.VISIBLE else View.GONE
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.orb_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.orb_notification_title))
            .setContentText(getString(R.string.orb_notification_text))
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        observerJob?.cancel()
        serviceScope.cancel()
        orbRootView?.let { runCatching { windowManager?.removeView(it) } }
        orbRootView = null
        _isOrbRunning.value = false
    }

    companion object {
        const val CHANNEL_ID = "mira_orb_channel"
        const val NOTIFICATION_ID = 9001
        const val EXTRA_START_VOICE = "extra_start_voice"

        private val _isOrbRunning = MutableStateFlow(false)
        val isOrbRunning: StateFlow<Boolean> = _isOrbRunning.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, MiraOrbService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, MiraOrbService::class.java))
        }
    }
}
