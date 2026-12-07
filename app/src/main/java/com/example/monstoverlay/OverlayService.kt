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
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.webkit.WebView
import android.widget.TextView

class OverlayService : Service() {

    private lateinit var wm: WindowManager
    private var web: WebView? = null
    private var fab: TextView? = null
    private lateinit var webParams: WindowManager.LayoutParams
    private lateinit var fabParams: WindowManager.LayoutParams
    private var touchable = true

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
        )
        val w = WebView(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            settings.javaScriptEnabled = true
            loadUrl("file:///android_asset/overlay.html")
        }
        web = w
        wm.addView(w, webParams)

        val size = (48 * density).toInt()
        fabParams = WindowManager.LayoutParams(
            size, size, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = (300 * density).toInt()
        }
        val f = TextView(this).apply {
            text = "✏"
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xCC2563EB.toInt())
            }
        }
        var downX = 0f; var downY = 0f
        var startX = 0; var startY = 0
        var downTime = 0L; var moved = false
        f.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY
                    startX = fabParams.x; startY = fabParams.y
                    downTime = System.currentTimeMillis(); moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (Math.abs(dx) > 10 * density || Math.abs(dy) > 10 * density) moved = true
                    if (moved) {
                        fabParams.x = startX + dx.toInt()
                        fabParams.y = startY + dy.toInt()
                        wm.updateViewLayout(f, fabParams)
                    }
                }
                MotionEvent.ACTION_UP -> if (!moved) {
                    if (System.currentTimeMillis() - downTime > 700) stopSelf() else toggleTouchable()
                }
            }
            true
        }
        fab = f
        wm.addView(f, fabParams)
    }

    private fun toggleTouchable() {
        touchable = !touchable
        webParams.flags = if (touchable) {
            webParams.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        } else {
            webParams.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        web?.let { wm.updateViewLayout(it, webParams) }
        fab?.text = if (touchable) "✏" else "👆"
    }

    override fun onDestroy() {
        try { web?.let { wm.removeView(it); it.destroy() } } catch (_: Exception) {}
        try { fab?.let { wm.removeView(it) } } catch (_: Exception) {}
        web = null; fab = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "overlay"
        private const val ACTION_STOP = "com.example.monstoverlay.STOP"
    }
}
