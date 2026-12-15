package com.polemarxos.phonevitals.monitor

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.polemarxos.phonevitals.R
import com.polemarxos.phonevitals.core.Battery
import com.polemarxos.phonevitals.data.Prefs
import java.util.Locale
import kotlin.math.abs

/**
 * A small floating box over other apps (games) with battery temperature, power and CPU clock load,
 * refreshed every 2 seconds. Drag it to move it; it remembers where it was.
 */
class OverlayService : Service() {
    private var view: TextView? = null
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var sampler: Sampler
    private lateinit var prefs: Prefs

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        val stop = PendingIntent.getService(this, 3, Intent(this, OverlayService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, Notifications.OVERLAY_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat).setContentTitle("Live overlay is on").setContentText("Tap Stop to hide it")
            .setOngoing(true).setSilent(true).addAction(0, "Stop", stop).build()
        sampler = Sampler(this)
        prefs = Prefs(this)
        try {
            ServiceCompat.startForeground(this, Notifications.OVERLAY_ID, n, if (android.os.Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        } catch (_: Exception) {
            stopSelf(); return
        }
        running = true
        try {
            registerReceiver(screenReceiver, android.content.IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF)
            })
        } catch (_: Exception) {}
    }

    /** No readings while the screen is off: nobody sees the overlay then. */
    private val screenReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            handler.removeCallbacks(tick)
            if (i.action == Intent.ACTION_SCREEN_ON && view != null) handler.post(tick)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            prefs.overlay = false
            stopSelf()
            return START_NOT_STICKY
        }
        if (!running || !Permissions.canOverlay(this)) { stopSelf(); return START_NOT_STICKY }
        if (view == null) show()
        return START_STICKY
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun show() {
        val wm = getSystemService(WindowManager::class.java) ?: return
        val dp = { v: Float -> TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt() }
        val tv = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = android.graphics.Typeface.MONOSPACE
            setPadding(dp(8f), dp(5f), dp(8f), dp(5f))
            background = GradientDrawable().apply { cornerRadius = dp(8f).toFloat(); setColor(0xB3101521.toInt()) }
            text = "PhoneVitals"
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START; x = prefs.overlayX; y = prefs.overlayY }
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0
        tv.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y; true }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = startX + (e.rawX - downX).toInt(); lp.y = startY + (e.rawY - downY).toInt()
                    try { wm.updateViewLayout(v, lp) } catch (_: Exception) {}
                    true
                }
                MotionEvent.ACTION_UP -> {
                    // Keep at least part of the box on screen, so it can't be lost off the edge.
                    val m = resources.displayMetrics
                    lp.x = lp.x.coerceIn(0, maxOf(0, m.widthPixels - v.width / 2))
                    lp.y = lp.y.coerceIn(0, maxOf(0, m.heightPixels - v.height))
                    try { wm.updateViewLayout(v, lp) } catch (_: Exception) {}
                    if (abs(e.rawX - downX) > 4 || abs(e.rawY - downY) > 4) { prefs.overlayX = lp.x; prefs.overlayY = lp.y }
                    true
                }
                else -> false
            }
        }
        try { wm.addView(tv, lp); view = tv } catch (_: Exception) { stopSelf(); return }
        if (getSystemService(android.os.PowerManager::class.java)?.isInteractive != false) handler.post(tick)
    }

    private val tick = object : Runnable {
        override fun run() {
            val v = view ?: return
            try {
                val s = sampler.read(withApp = false)
                val load = Cpu.clockLoad()
                val cpuT = s.cpuTempC
                val cam = try { Thermal.temps().camera } catch (_: Exception) { null }
                v.text = buildString {
                    append(String.format(Locale.US, "Battery %.1f°C  %+d mA  %.1f W", s.tempC, s.currentMa, s.watts))
                    append('\n')
                    append("CPU ").append(load?.let { "$it%" } ?: "–")
                    if (cpuT != null) append(String.format(Locale.US, " %.0f°C", cpuT))
                    s.gpuTempC?.let { append(String.format(Locale.US, "  GPU %.0f°C", it)) }
                    cam?.let { append('\n').append(String.format(Locale.US, "Camera %.0f°C", it)) }
                    if (s.thermal > 0) append("  ").append(Battery.thermalName(s.thermal))
                }
                v.setTextColor(when { s.tempC >= prefs.hotC -> 0xFFFF6B6B.toInt(); s.tempC >= prefs.hotC - 4 -> 0xFFFFC94A.toInt(); else -> Color.WHITE })
            } catch (_: Exception) {}
            handler.postDelayed(this, 2000)
        }
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacks(tick)
        try { unregisterReceiver(screenReceiver) } catch (_: Exception) {}
        view?.let { try { getSystemService(WindowManager::class.java)?.removeView(it) } catch (_: Exception) {} }
        view = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.polemarxos.phonevitals.OVERLAY_STOP"
        @Volatile var running = false; private set
        fun start(ctx: Context) { try { ContextCompat.startForegroundService(ctx, Intent(ctx, OverlayService::class.java)) } catch (_: Exception) {} }
        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, OverlayService::class.java)) }
    }
}
