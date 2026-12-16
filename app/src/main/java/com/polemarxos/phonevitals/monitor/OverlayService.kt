package com.polemarxos.phonevitals.monitor

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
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
import com.polemarxos.phonevitals.core.OvItem
import com.polemarxos.phonevitals.core.OvValues
import com.polemarxos.phonevitals.core.OverlayText
import com.polemarxos.phonevitals.data.Prefs
import java.util.Locale
import kotlin.math.abs

/**
 * A small floating box over other apps (games) with the values chosen in the Overlay tab (battery, CPU, GPU,
 * camera temperature, power, RAM…), in the chosen colours and place. Drag it to move it; it remembers where it was.
 */
class OverlayService : Service() {
    private var view: TextView? = null
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var sampler: Sampler
    private lateinit var prefs: Prefs

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        com.polemarxos.phonevitals.data.DebugLog.init(this)
        Notifications.createChannels(this)
        val stop = PendingIntent.getService(this, 3, Intent(this, OverlayService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, Notifications.OVERLAY_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat).setContentTitle("Live overlay is on").setContentText("Tap Stop to hide it")
            .setOngoing(true).setSilent(true).addAction(0, "Stop", stop).build()
        sampler = Sampler(this)
        prefs = Prefs(this)
        try {
            ServiceCompat.startForeground(this, Notifications.OVERLAY_ID, n, if (android.os.Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        } catch (e: Exception) {
            com.polemarxos.phonevitals.data.DebugLog.w("Overlay", "Android didn't let it start", e)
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
        if (intent?.action == ACTION_TOGGLE) {
            // From a widget tap: on if it was off, off if it was showing
            if (view != null) { prefs.overlay = false; stopSelf(); return START_NOT_STICKY }
            prefs.overlay = true
        }
        if (intent?.action == ACTION_STOP) {
            prefs.overlay = false
            stopSelf()
            return START_NOT_STICKY
        }
        if (!running || !Permissions.canOverlay(this)) {
            if (running) com.polemarxos.phonevitals.data.DebugLog.w("Overlay", "no permission to draw over other apps")
            stopSelf(); return START_NOT_STICKY
        }
        com.polemarxos.phonevitals.data.DebugLog.i("Overlay", "start command ${intent?.action ?: ""}")
        if (view == null) show()
        return START_STICKY
    }

    private var lp: WindowManager.LayoutParams? = null
    private var hidden = false

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()

    @SuppressLint("ClickableViewAccessibility")
    private fun show() {
        val wm = getSystemService(WindowManager::class.java) ?: return
        val tv = TextView(this).apply {
            setPadding(dp(8f), dp(5f), dp(8f), dp(5f))
            text = "PhoneVitals"
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        )
        this.lp = lp
        styleView(tv); place(lp)
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0
        tv.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    if (lp.gravity != (Gravity.TOP or Gravity.START)) {
                        // From a corner: carry on from where the box is on screen now
                        val loc = IntArray(2); v.getLocationOnScreen(loc)
                        lp.gravity = Gravity.TOP or Gravity.START; lp.x = loc[0]; lp.y = loc[1]
                    }
                    downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y; true
                }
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
                    if (abs(e.rawX - downX) > 4 || abs(e.rawY - downY) > 4) { prefs.overlayX = lp.x; prefs.overlayY = lp.y; prefs.ovPos = 5 }
                    true
                }
                else -> false
            }
        }
        try { wm.addView(tv, lp); view = tv; com.polemarxos.phonevitals.data.DebugLog.i("Overlay", "shown") } catch (e: Exception) { com.polemarxos.phonevitals.data.DebugLog.e("Overlay", "couldn't show it", e); stopSelf(); return }
        instance = this
        applyHidden() // also starts the readings when it is visible
    }

    /** Colours, font, size and background from the Overlay tab. */
    private fun styleView(tv: TextView) {
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, prefs.ovTextSp.toFloat())
        tv.typeface = when (prefs.ovFont) {
            1 -> android.graphics.Typeface.DEFAULT
            2 -> android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD)
            else -> android.graphics.Typeface.MONOSPACE
        }
        tv.setTextColor(prefs.ovTextColor)
        tv.background = GradientDrawable().apply { cornerRadius = dp(8f).toFloat(); setColor(OverlayText.withAlpha(prefs.ovBgColor, prefs.ovBgAlpha)) }
    }

    /** Position (a corner, or where it was dragged) and whether taps go through. */
    private fun place(lp: WindowManager.LayoutParams) {
        val mx = dp(6f); val top = dp(34f); val bottom = dp(52f)
        when (prefs.ovPos) {
            0 -> { lp.gravity = Gravity.TOP or Gravity.START; lp.x = mx; lp.y = top }
            1 -> { lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; lp.x = 0; lp.y = top }
            2 -> { lp.gravity = Gravity.TOP or Gravity.END; lp.x = mx; lp.y = top }
            3 -> { lp.gravity = Gravity.BOTTOM or Gravity.START; lp.x = mx; lp.y = bottom }
            4 -> { lp.gravity = Gravity.BOTTOM or Gravity.END; lp.x = mx; lp.y = bottom }
            else -> { lp.gravity = Gravity.TOP or Gravity.START; lp.x = prefs.overlayX; lp.y = prefs.overlayY }
        }
        val through = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        if (prefs.ovTouchThrough) {
            lp.flags = lp.flags or through
            // Android 12+ only lets taps pass through a window that is at most 80% opaque.
            lp.alpha = 0.8f
        } else { lp.flags = lp.flags and through.inv(); lp.alpha = 1f }
    }

    /** Applies changed settings at once. */
    fun restyle() {
        val v = view ?: return; val lp = lp ?: return
        styleView(v); place(lp)
        try { getSystemService(WindowManager::class.java)?.updateViewLayout(v, lp) } catch (_: Exception) {}
        handler.removeCallbacks(tick)
        if (!hidden && getSystemService(android.os.PowerManager::class.java)?.isInteractive != false) handler.post(tick)
    }

    private fun applyHidden() {
        val h = prefs.ovHideInApp && appVisible
        hidden = h
        view?.visibility = if (h) android.view.View.GONE else android.view.View.VISIBLE
        handler.removeCallbacks(tick)
        if (!h && view != null && getSystemService(android.os.PowerManager::class.java)?.isInteractive != false) handler.post(tick)
    }

    private val timeFmt = java.text.SimpleDateFormat("HH:mm", Locale.getDefault())

    private val tick = object : Runnable {
        override fun run() {
            val v = view ?: return
            if (hidden) return
            try {
                val items = prefs.ovItems
                val s = sampler.read(withApp = false)
                val vals = OvValues(
                    batTemp = s.tempC, batPct = s.level, currentMa = s.currentMa, watts = s.watts,
                    cpuLoad = if (OvItem.CpuLoad in items) Cpu.clockLoad() else null,
                    cpuTemp = s.cpuTempC, gpuTemp = s.gpuTempC,
                    camTemp = if (OvItem.CamTemp in items) try { Thermal.temps().camera } catch (_: Exception) { null } else null,
                    ramPct = if (OvItem.Ram in items) ramPct() else null,
                    thermal = if (s.thermal > 0) Battery.thermalName(s.thermal) else null,
                    time = timeFmt.format(java.util.Date()),
                ).let { v -> extras(v, items, s) }
                v.text = OverlayText.build(items, vals, prefs.ovLayout, prefs.ovShortLabels)
                v.setTextColor(when {
                    !prefs.ovWarn -> prefs.ovTextColor
                    s.tempC >= prefs.hotC -> 0xFFFF6B6B.toInt()
                    s.tempC >= prefs.hotC - 4 -> 0xFFFFC94A.toInt()
                    else -> prefs.ovTextColor
                })
            } catch (_: Exception) {}
            handler.postDelayed(this, prefs.ovRefreshSec * 1000L)
        }
    }

    private val net = Live.NetMeter()

    /** The values that come from the log or the system (since the last charge, today, health, network…). */
    private fun extras(v: OvValues, items: Set<OvItem>, s: com.polemarxos.phonevitals.core.Sample): OvValues {
        fun min(ms: Long?) = ms?.let { (it / 60_000L).toInt() }
        val sinceKeys = setOf(OvItem.ScreenOn, OvItem.Drain, OvItem.SinceTime, OvItem.SleepC, OvItem.MaxBatC, OvItem.MaxCpuC)
        val todayKeys = setOf(OvItem.ScreenToday, OvItem.SleepToday, OvItem.MaxBatT, OvItem.MaxCpuT)
        val since = if (items.any { it in sinceKeys }) ChargeStats.get(this) else null
        val today = if (items.any { it in todayKeys }) ChargeStats.today(this) else null
        val n = if (OvItem.Network in items) net.read() else null
        val cap = Widget.capacity(this)
        return v.copy(
            screenOnMin = min(since?.screenOnMs), drainPerHour = since?.perHour, sinceMin = since?.let { min(System.currentTimeMillis() - it.start) },
            sleepMin = min(since?.deepSleepMs), maxBat = since?.maxBat, maxCpu = since?.maxCpu,
            screenTodayMin = min(today?.screenOnMs), sleepTodayMin = min(today?.deepSleepMs), maxBatToday = today?.maxBat, maxCpuToday = today?.maxCpu,
            healthPct = if (OvItem.Health in items) Widget.healthPct(this) else null,
            chargeW = if (s.plugged) kotlin.math.abs(s.watts) else null,
            chargePctH = if (s.plugged && cap != null && s.currentMa > 0) s.currentMa * 100f / cap else null,
            cpuGhz = if (OvItem.CpuClock in items) Live.cpuGhz() else null, uptimeMin = min(Live.uptimeMs()),
            netDown = n?.first, netUp = n?.second,
        )
    }

    private fun ramPct(): Int? = try {
        val mi = android.app.ActivityManager.MemoryInfo()
        getSystemService(android.app.ActivityManager::class.java)?.getMemoryInfo(mi)
        if (mi.totalMem > 0) ((mi.totalMem - mi.availMem) * 100 / mi.totalMem).toInt() else null
    } catch (_: Exception) { null }

    override fun onDestroy() {
        com.polemarxos.phonevitals.data.DebugLog.i("Overlay", "stopped")
        running = false
        if (instance === this) instance = null
        handler.removeCallbacks(tick)
        try { unregisterReceiver(screenReceiver) } catch (_: Exception) {}
        view?.let { try { getSystemService(WindowManager::class.java)?.removeView(it) } catch (_: Exception) {} }
        view = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.polemarxos.phonevitals.OVERLAY_STOP"
        const val ACTION_TOGGLE = "com.polemarxos.phonevitals.OVERLAY_TOGGLE"
        @Volatile var running = false; private set
        private var instance: OverlayService? = null
        /** PhoneVitals is on screen (main thread only). */
        private var appVisible = false

        /** Settings changed in the Overlay tab: apply them now. */
        fun restyle() { instance?.restyle() }

        fun setAppState(visible: Boolean) {
            appVisible = visible
            instance?.applyHidden()
        }
        fun start(ctx: Context) { try { ContextCompat.startForegroundService(ctx, Intent(ctx, OverlayService::class.java)) } catch (_: Exception) {} }
        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, OverlayService::class.java)) }
    }
}
