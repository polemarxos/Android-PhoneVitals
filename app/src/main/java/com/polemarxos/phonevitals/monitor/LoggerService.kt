package com.polemarxos.phonevitals.monitor

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.polemarxos.phonevitals.R
import com.polemarxos.phonevitals.core.AlertKind
import com.polemarxos.phonevitals.core.AlertLogic
import com.polemarxos.phonevitals.core.Analysis
import com.polemarxos.phonevitals.core.Battery
import com.polemarxos.phonevitals.core.Sample
import com.polemarxos.phonevitals.data.Db
import com.polemarxos.phonevitals.data.Prefs
import com.polemarxos.phonevitals.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * The background logger. It sleeps between samples (every 1–10 minutes), keeps new samples in memory and
 * writes them to the database together every 10 minutes. Identical readings while the phone is idle are skipped.
 */
class LoggerService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private val alerts = AlertLogic()
    private val appHeat = com.polemarxos.phonevitals.core.AppHeatLogic()
    private var lastFlush = System.currentTimeMillis()
    private var lastClean = 0L
    private var wakeLock: android.os.PowerManager.WakeLock? = null
    private var fastJob: Job? = null
    private var widgetAt = 0L

    /**
     * Quick refresh of the notification (and every minute the widget) while the screen is on. Not saved to the log.
     * Stopped as soon as the screen turns off, so it never wakes a sleeping phone.
     */
    private val screenReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_SCREEN_ON) {
                // Show current values at once, then keep refreshing while the screen stays on.
                scope.launch {
                    val s = try { Sampler(this@LoggerService).read(withApp = false) } catch (_: Exception) { null } ?: return@launch
                    latest = s
                    Notifications.updateLogger(this@LoggerService, notification(s))
                    try { Widget.update(this@LoggerService, s); widgetAt = System.currentTimeMillis() } catch (_: Exception) {}
                }
                startFast()
            } else stopFast()
        }
    }

    private fun startFast() {
        val prefs = Prefs(this)
        if (prefs.notifRefreshSec <= 0 || prefs.notifMode == 2 || fastJob?.isActive == true) return
        val pm = getSystemService(android.os.PowerManager::class.java)
        fastJob = scope.launch {
            val sampler = Sampler(this@LoggerService)
            while (isActive) {
                val sec = prefs.notifRefreshSec
                if (sec <= 0 || pm?.isInteractive == false) break
                delay(sec * 1000L)
                val s = try { sampler.read(withApp = false) } catch (_: Exception) { null } ?: continue
                Notifications.updateLogger(this@LoggerService, notification(s))
                val now = System.currentTimeMillis()
                if (now - widgetAt >= 60_000L) { widgetAt = now; try { Widget.update(this@LoggerService, s) } catch (_: Exception) {} }
            }
        }
    }

    private fun stopFast() { fastJob?.cancel(); fastJob = null }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        com.polemarxos.phonevitals.data.DebugLog.init(this)
        Notifications.createChannels(this)
        try {
            ServiceCompat.startForeground(this, Notifications.loggerId(Prefs(this).notifMode), notification(null), if (android.os.Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
            Notifications.cancelOtherLogger(this, Prefs(this).notifMode)
            com.polemarxos.phonevitals.data.DebugLog.i("Logger", "started (every ${Prefs(this).intervalMin} min, notification mode ${Prefs(this).notifMode})")
        } catch (e: Exception) {
            // Android refused (started from the background without an exemption): try again when the app is opened.
            com.polemarxos.phonevitals.data.DebugLog.w("Logger", "Android didn't let it start", e)
            stopSelf(); return
        }
        running = true
        try {
            val f = android.content.IntentFilter().apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF) }
            registerReceiver(screenReceiver, f)
        } catch (_: Exception) {}
        if (getSystemService(android.os.PowerManager::class.java)?.isInteractive == true) startFast()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> { Prefs(this).logging = false; stopSelf(); return START_NOT_STICKY }
            ACTION_SAMPLE_NOW, ACTION_HIDE -> {
                // Hide: logging keeps running, only the notification goes away (Android 13+; older Android minimizes it)
                if (intent.action == ACTION_HIDE) Prefs(this).notifMode = 1
                // Settings changed: post the notification again (its channel may have changed), restart the loop.
                try {
                    ServiceCompat.startForeground(this, Notifications.loggerId(Prefs(this).notifMode), notification(latest), if (android.os.Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
                    Notifications.cancelOtherLogger(this, Prefs(this).notifMode)
                    com.polemarxos.phonevitals.data.DebugLog.i("Logger", "notification posted again (mode ${Prefs(this).notifMode}, hidden channel off: ${Notifications.hiddenTurnedOff(this)})")
                } catch (e: Exception) { com.polemarxos.phonevitals.data.DebugLog.w("Logger", "notification update failed", e) }
                job?.cancel(); job = null; stopFast(); if (getSystemService(android.os.PowerManager::class.java)?.isInteractive == true) startFast() }
            ACTION_WAKE -> {
                // Woken by the alarm in deep sleep: keep the CPU awake until this sample is taken.
                try {
                    val wl = wakeLock ?: getSystemService(android.os.PowerManager::class.java)
                        .newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "PhoneVitals:sample").also { it.setReferenceCounted(false); wakeLock = it }
                    wl.acquire(20_000L)
                } catch (_: Exception) {}
                job?.cancel(); job = null
            }
        }
        if (!running) return START_NOT_STICKY
        if (job?.isActive != true) job = scope.launch { loop() }
        return START_STICKY
    }

    private suspend fun loop() {
        val prefs = Prefs(this)
        val sampler = Sampler(this)
        while (scope.isActive) {
            val now = System.currentTimeMillis()
            val s = try { sampler.read(now) } catch (_: Exception) { null }
            if (s != null) {
                latest = s
                Live.note(this@LoggerService, s)
                synchronized(pending) {
                    if (Analysis.shouldStore(lastStored, s)) { pending += s; lastStored = s }
                }
                for (k in alerts.check(s, prefs.alertConfig)) Notifications.alert(this, k, s, prefs)
                if (prefs.alertAppHeat) appHeat.check(s, prefs.appHeatC.toFloat(), prefs.appHeatMin)?.let { Notifications.appHeat(this, it, s, prefs) }
                // Nobody sees them with the screen off: refreshed when it turns on instead (see screenReceiver).
                if (s.screenOn) {
                    Notifications.updateLogger(this, notification(s))
                    try { Widget.update(this, s); widgetAt = System.currentTimeMillis() } catch (_: Exception) {}
                }
            }
            if (now - lastFlush >= FLUSH_MS || synchronized(pending) { pending.size } >= 120) { flush(Db.get(this)); lastFlush = now }
            if (now - lastClean >= 6 * 3_600_000L) {
                try {
                    val db = Db.get(this)
                    flush(db)
                    com.polemarxos.phonevitals.data.DayLog.archive(db, prefs, now)
                    com.polemarxos.phonevitals.data.DayLog.archiveCharges(db)
                    db.deleteOlder(now - prefs.retentionDays * 86_400_000L)
                } catch (_: Exception) {}
                lastClean = now
            }
            scheduleWake(prefs)
            try { wakeLock?.let { if (it.isHeld) it.release() } } catch (_: Exception) {}
            delay(prefs.intervalMin * 60_000L)
        }
    }

    /**
     * In deep sleep Android stops the timer above. An alarm that is allowed while idle (Android lets it fire about every
     * 9–15 minutes at most) wakes the logger for one sample, so nights have no hour-long gaps. Each sample moves the
     * alarm later, so it only fires when the timer didn't.
     */
    private fun scheduleWake(prefs: Prefs) {
        try {
            val am = getSystemService(android.app.AlarmManager::class.java) ?: return
            val pi = PendingIntent.getService(this, 4, Intent(this, LoggerService::class.java).setAction(ACTION_WAKE),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val delayMs = maxOf(prefs.intervalMin * 60_000L + 60_000L, WAKE_MS)
            am.setAndAllowWhileIdle(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP, android.os.SystemClock.elapsedRealtime() + delayMs, pi)
        } catch (_: Exception) {}
    }

    private fun cancelWake() {
        try {
            val pi = PendingIntent.getService(this, 4, Intent(this, LoggerService::class.java).setAction(ACTION_WAKE),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE) ?: return
            getSystemService(android.app.AlarmManager::class.java)?.cancel(pi)
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        com.polemarxos.phonevitals.data.DebugLog.i("Logger", "stopped (logging setting: ${Prefs(this).logging})")
        running = false
        cancelWake()
        stopFast()
        try { unregisterReceiver(screenReceiver) } catch (_: Exception) {}
        try { wakeLock?.let { if (it.isHeld) it.release() } } catch (_: Exception) {}
        scope.cancel()
        flush(Db.get(this))
        super.onDestroy()
    }

    private fun notification(s: Sample?): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        // Android 13+: opens PhoneVitals, which switches to the hidden channel and opens Android's switch for it.
        // Older Android: minimizes it (no status-bar icon).
        val hide = if (android.os.Build.VERSION.SDK_INT >= 33)
            PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java).setAction(ACTION_HIDE)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE)
        else PendingIntent.getService(this, 1, Intent(this, LoggerService::class.java).setAction(ACTION_HIDE), PendingIntent.FLAG_IMMUTABLE)
        val title = if (s == null) "Logging phone vitals" else buildString {
            append(String.format(Locale.US, "Battery %.1f °C", s.tempC))
            s.cpuTempC?.let { append(String.format(Locale.US, " · CPU %.0f °C", it)) }
            s.gpuTempC?.let { append(String.format(Locale.US, " · GPU %.0f °C", it)) }
        }
        val text = if (s == null) "Starting…" else String.format(
            Locale.US, "%d%% · %+d mA · %.1f W%s", s.level, s.currentMa, s.watts,
            if (s.thermal > 0) " · " + Battery.thermalName(s.thermal) else ""
        )
        return NotificationCompat.Builder(this, Notifications.loggerChannel(Prefs(this).notifMode))
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setContentIntent(open)
            .addAction(0, if (android.os.Build.VERSION.SDK_INT >= 33) "Hide notification" else "Minimize", hide)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        const val ACTION_PAUSE = "com.polemarxos.phonevitals.PAUSE"
        const val ACTION_HIDE = "com.polemarxos.phonevitals.HIDE"
        const val ACTION_SAMPLE_NOW = "com.polemarxos.phonevitals.SAMPLE_NOW"
        const val ACTION_WAKE = "com.polemarxos.phonevitals.WAKE"
        /** Deep-sleep wake-up: just over the 15-minute keep-alive (so the reading is stored), well under the 30-minute gap limit. */
        const val WAKE_MS = 16 * 60_000L
        const val FLUSH_MS = 10 * 60_000L

        @Volatile var running = false; private set
        @Volatile var latest: Sample? = null; internal set
        private val pending = ArrayList<Sample>()
        private var lastStored: Sample? = null

        /** Samples taken but not yet written (shown in the graphs straight away). */
        fun pendingSnapshot(): List<Sample> = synchronized(pending) { pending.toList() }

        fun flush(db: Db) {
            val batch = synchronized(pending) { pending.toList().also { pending.clear() } }
            if (batch.isEmpty()) return
            try {
                db.insert(batch)
            } catch (_: Exception) {
                synchronized(pending) { pending.addAll(0, batch) }
            }
        }

        fun start(ctx: Context) {
            try { ContextCompat.startForegroundService(ctx, Intent(ctx, LoggerService::class.java)) } catch (_: Exception) {}
        }

        /** Starts or restarts sampling at once (after the interval changed). */
        fun sampleNow(ctx: Context) {
            try { ContextCompat.startForegroundService(ctx, Intent(ctx, LoggerService::class.java).setAction(ACTION_SAMPLE_NOW)) } catch (_: Exception) {}
        }

        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, LoggerService::class.java)) }
    }
}

object Notifications {
    const val LOGGER_CHANNEL = "logger"
    const val LOGGER_MIN_CHANNEL = "logger_min"
    const val LOGGER_OFF_CHANNEL = "logger_off" // old (1.7–1.8.4), deleted
    const val LOGGER_HIDDEN_CHANNEL = "logger_hidden"

    /** The user turned off the "hidden" channel (or all of PhoneVitals' notifications), so nothing shows. */
    fun hiddenTurnedOff(ctx: Context): Boolean {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return false
        if (!nm.areNotificationsEnabled()) return true
        return nm.getNotificationChannel(LOGGER_HIDDEN_CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE
    }

    /**
     * Channel for the logging notification. Android needs a notification for the logger, but lets the user minimize
     * it, or (Android 13+) switch it off while the logger keeps running.
     */
    fun loggerChannel(mode: Int): String = when (mode) { 1 -> LOGGER_MIN_CHANNEL; 2 -> LOGGER_HIDDEN_CHANNEL; else -> LOGGER_CHANNEL }
    const val ALERT_CHANNEL = "alerts"
    const val OVERLAY_CHANNEL = "overlay"
    const val LOGGER_ID = 1

    /**
     * Each mode has its own notification id. Android doesn't remove a shown notification when it is posted again on a
     * blocked (hidden) channel, and an app can't cancel its own foreground-service notification. With a new id the
     * service moves to the new notification and the old one can be cancelled.
     */
    fun loggerId(mode: Int): Int = when (mode) { 1 -> 3; 2 -> 4; else -> LOGGER_ID }

    fun cancelOtherLogger(ctx: Context, mode: Int) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        for (m in 0..2) if (m != mode) try { nm.cancel(loggerId(m)) } catch (_: Exception) {}
    }

    /** Refreshes the logging notification (nothing to do once it is turned off). */
    fun updateLogger(ctx: Context, n: Notification) {
        val mode = Prefs(ctx).notifMode
        if (mode != 2 || !hiddenTurnedOff(ctx)) notify(ctx, loggerId(mode), n)
    }
    const val OVERLAY_ID = 2

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(LOGGER_CHANNEL, "Background logging", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Shown while PhoneVitals logs temperature and battery"; setShowBadge(false)
        })
        nm.createNotificationChannel(NotificationChannel(LOGGER_MIN_CHANNEL, "Background logging (minimized)", NotificationManager.IMPORTANCE_MIN).apply {
            description = "No icon in the status bar; only in the pulled-down list"; setShowBadge(false)
        })
        // Hidden: Android doesn't let an app hide its own foreground-service notification (it shows a channel the app
        // created as "off" anyway). The user turns this channel off in Android's settings; logging keeps running.
        nm.createNotificationChannel(NotificationChannel(LOGGER_HIDDEN_CHANNEL, "Background logging (turn off to hide)", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Turn this off to hide the logging notification. Logging keeps running."; setShowBadge(false)
        })
        try { nm.deleteNotificationChannel(LOGGER_OFF_CHANNEL) } catch (_: Exception) {}
        nm.createNotificationChannel(NotificationChannel(OVERLAY_CHANNEL, "Live overlay", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        nm.createNotificationChannel(NotificationChannel(ALERT_CHANNEL, "Alerts", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Phone too hot, charging too hot, battery reached the charge limit"
        })
    }

    @android.annotation.SuppressLint("MissingPermission")
    fun notify(ctx: Context, id: Int, n: Notification) {
        if (!Permissions.hasNotifications(ctx)) return
        try { androidx.core.app.NotificationManagerCompat.from(ctx).notify(id, n) } catch (_: SecurityException) {}
    }

    fun appHeat(ctx: Context, app: String, s: Sample, p: Prefs) {
        val name = Apps.label(ctx, app)
        val text = "The phone has stayed above ${p.appHeatC} °C for ${p.appHeatMin} min while using $name. " +
            "Lower the brightness or graphics settings, take it out of its case, or take a break."
        val open = PendingIntent.getActivity(ctx, 11, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, ALERT_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat).setContentTitle("Phone hot while using $name: %.1f °C".format(Locale.US, s.tempC))
            .setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true).setContentIntent(open).build()
        notify(ctx, 200, n)
    }

    fun alert(ctx: Context, k: AlertKind, s: Sample, p: Prefs) {
        val (title, text) = when (k) {
            AlertKind.Hot -> "Phone is hot: %.1f °C".format(Locale.US, s.tempC) to
                "Above your limit of ${p.hotC} °C" + (s.app?.let { " while using ${Apps.label(ctx, it)}" } ?: "") + "."
            AlertKind.ChargingHot -> "Charging too hot: %.1f °C".format(Locale.US, s.tempC) to
                "Unplug or take the phone out of its case: heat while charging wears the battery."
            AlertKind.ChargeTarget -> "Battery at ${s.level}%" to "Unplug now to keep the battery healthy (your limit is ${p.targetPct}%)."
        }
        val open = PendingIntent.getActivity(ctx, 10, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, ALERT_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat).setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true).setContentIntent(open).build()
        notify(ctx, 100 + k.ordinal, n)
    }
}
