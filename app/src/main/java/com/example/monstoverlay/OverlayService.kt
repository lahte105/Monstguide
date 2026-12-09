package com.example.monstoverlay

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.widget.TextView

class OverlayService : Service() {

    private lateinit var wm: WindowManager
    private var web: WebView? = null
    private var gear: TextView? = null
    private lateinit var webParams: WindowManager.LayoutParams
    private lateinit var gearParams: WindowManager.LayoutParams
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        startAsForeground()
        if (web == null) createOverlay()
        return START_NOT_STICKY
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "オーバーレイ", NotificationManager.IMPORTANCE_LOW)
        )
        val stop = PendingIntent.getService(
            this, 0,
            Intent(this, OverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setContentTitle("軌道オーバーレイ表示中")
            .addAction(Notification.Action.Builder(null, "停止", stop).build())
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }

    inner class Bridge {
        @JavascriptInterface
        fun setTouchable(v: Boolean) {
            handler.post { applyTouchable(v) }
        }
    }

    private fun applyTouchable(v: Boolean) {
        webParams.flags = if (v) {
            webParams.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        } else {
            webParams.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        web?.let {
            try { wm.updateViewLayout(it, webParams) } catch (_: Exception) {}
        }
    }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun createOverlay() {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        val density = resources.displayMetrics.density

        webParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { alpha = 0.8f }
        val w = WebView(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            addJavascriptInterface(Bridge(), "Android")
            loadUrl("file:///android_asset/overlay.html")
        }
        web = w
        wm.addView(w, webParams)

        val size = (36 * density).toInt()
        gearParams = WindowManager.LayoutParams(
            size, size, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = (8 * density).toInt()
            y = (40 * density).toInt()
        }
        val g = TextView(this).apply {
            text = "⚙"
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(0xE6FFFFFF.toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0x66000000)
                setStroke((1 * density).toInt().coerceAtLeast(1), 0x59FFFFFF)
            }
        }
        var downTime = 0L
        g.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> downTime = System.currentTimeMillis()
                MotionEvent.ACTION_UP -> {
                    if (System.currentTimeMillis() - downTime > 700) {
                        stopSelf()
                    } else {
                        web?.evaluateJavascript("window.togglePanel&&window.togglePanel()", null)
                    }
                }
            }
            true
        }
        gear = g
        wm.addView(g, gearParams)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        try { web?.let { wm.removeView(it); it.destroy() } } catch (_: Exception) {}
        try { gear?.let { wm.removeView(it) } } catch (_: Exception) {}
        web = null; gear = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "overlay"
        private const val ACTION_STOP = "com.example.monstoverlay.STOP"
    }
}
