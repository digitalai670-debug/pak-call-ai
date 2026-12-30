package com.pakcall.ai.call

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.pakcall.ai.data.CallLogStore

class CallOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val autoDismissRunnable = Runnable { stopSelf() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val number = intent?.getStringExtra(EXTRA_NUMBER).orEmpty().ifBlank { "Unknown" }
        val displayName = intent?.getStringExtra(EXTRA_NAME).orEmpty().ifBlank { "Unknown Caller" }
        val mode = intent?.getStringExtra(EXTRA_MODE).orEmpty().ifBlank { MODE_CALLER_ID }
        val status = intent?.getStringExtra(EXTRA_STATUS).orEmpty().ifBlank { "Incoming Call" }

        ensureChannel()
        val notification = buildNotification(displayName, status)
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
            showOverlay(number, displayName, mode, status)
            mainHandler.removeCallbacks(autoDismissRunnable)
            val delayMs = if (mode == MODE_POST_CALL) 15_000L else 25_000L
            mainHandler.postDelayed(autoDismissRunnable, delayMs)
        } else {
            stopSelf()
        }

        return START_NOT_STICKY
    }

    private fun showOverlay(
        number: String,
        displayName: String,
        mode: String,
        status: String
    ) {
        removeOverlay()

        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val density = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(14))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EE111827"))
                cornerRadius = dp(18).toFloat()
                setStroke(
                    dp(1),
                    if (status.contains("BLOCK", ignoreCase = true)) {
                        Color.parseColor("#F87171")
                    } else {
                        Color.parseColor("#10B981")
                    }
                )
            }
            elevation = dp(10).toFloat()
        }

        val badge = TextView(this).apply {
            text = if (mode == MODE_POST_CALL) {
                "PAKCALL AI · POST-CALL SUMMARY"
            } else {
                "PAKCALL AI · CALLER ID"
            }
            setTextColor(Color.parseColor("#10B981"))
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
        }

        val title = TextView(this).apply {
            text = displayName
            setTextColor(Color.WHITE)
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(4), 0, 0)
        }

        val sub = TextView(this).apply {
            text = "$number  •  $status"
            setTextColor(Color.parseColor("#D1D5DB"))
            textSize = 13f
            setPadding(0, dp(2), 0, dp(10))
        }

        val note = TextView(this).apply {
            text = if (mode == MODE_POST_CALL) {
                "Call finished. Open PakCall AI to run Gemini summary, or tap Block for spam."
            } else {
                "Screening active on device. Tap Block if this looks like spam."
            }
            setTextColor(Color.parseColor("#9CA3AF"))
            textSize = 12f
            setPadding(0, 0, 0, dp(10))
        }

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }

        val blockBtn = Button(this).apply {
            text = if (CallLogStore.isBlocked(number)) "Unblock" else "Block"
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#B91C1C"))
                cornerRadius = dp(10).toFloat()
            }
            setPadding(dp(14), dp(6), dp(14), dp(6))
            setOnClickListener {
                if (number != "Unknown") {
                    CallLogStore.toggleBlock(number)
                }
                stopSelf()
            }
        }

        val dismissBtn = Button(this).apply {
            text = "Dismiss"
            setTextColor(Color.parseColor("#042F2E"))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#10B981"))
                cornerRadius = dp(10).toFloat()
            }
            setPadding(dp(14), dp(6), dp(14), dp(6))
            setOnClickListener { stopSelf() }
        }

        val spacer = View(this)
        actions.addView(blockBtn)
        actions.addView(spacer, LinearLayout.LayoutParams(dp(8), 1))
        actions.addView(dismissBtn)

        container.addView(badge)
        container.addView(title)
        container.addView(sub)
        container.addView(note)
        container.addView(actions)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(72)
            horizontalMargin = 0.04f
        }

        overlayView = container
        try {
            wm.addView(container, params)
        } catch (_: Exception) {
            overlayView = null
            stopSelf()
        }
    }

    private fun removeOverlay() {
        val view = overlayView ?: return
        try {
            windowManager?.removeView(view)
        } catch (_: Exception) {
            // Already removed
        }
        overlayView = null
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(autoDismissRunnable)
        removeOverlay()
        super.onDestroy()
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Caller ID & Call Summary Overlay",
            NotificationManager.IMPORTANCE_LOW
        )
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(name: String, status: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.sym_call_incoming)
            .setContentTitle("PakCall AI · $name")
            .setContentText(status)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "pakcall_overlay_channel"
        private const val NOTIFICATION_ID = 4001

        const val EXTRA_NUMBER = "extra_number"
        const val EXTRA_NAME = "extra_name"
        const val EXTRA_MODE = "extra_mode"
        const val EXTRA_STATUS = "extra_status"

        const val MODE_CALLER_ID = "caller_id"
        const val MODE_POST_CALL = "post_call"

        fun show(
            context: Context,
            number: String,
            displayName: String,
            mode: String,
            status: String
        ) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, CallOverlayService::class.java).apply {
                putExtra(EXTRA_NUMBER, number)
                putExtra(EXTRA_NAME, displayName)
                putExtra(EXTRA_MODE, mode)
                putExtra(EXTRA_STATUS, status)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
