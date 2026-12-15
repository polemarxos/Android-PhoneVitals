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

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        try {
            ServiceCompat.startForeground(this, Notifications.LOGGER_ID, notification(null), if (android.os.Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        } catch (_: Exception) {
            // Android refused (started from the background without an exemption): try again when the app is opened.
            stopSelf(); return
        }
        running = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> { Prefs(this).logging = false; stopSelf(); return START_NOT_STICKY }
            ACTION_SAMPLE_NOW -> { job?.cancel(); job = null }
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
                synchronized(pending) {
                    if (Analysis.shouldStore(lastStored, s)) { pending += s; lastStored = s }
                }
                for (k in alerts.check(s, prefs.alertConfig)) Notifications.alert(this, k, s, prefs)
                if (prefs.alertAppHeat) appHeat.check(s, prefs.appHeatC.toFloat(), prefs.appHeatMin)?.let { Notifications.appHeat(this, it, s, prefs) }
                Notifications.notify(this, Notifications.LOGGER_ID, notification(s))
                try { Widget.update(this, s) } catch (_: Exception) {}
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
        running = false
        cancelWake()
        try { wakeLock?.let { if (it.isHeld) it.release() } } catch (_: Exception) {}
        scope.cancel()
        flush(Db.get(this))
        super.onDestroy()
    }

    private fun notification(s: Sample?): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val pause = PendingIntent.getService(this, 1, Intent(this, LoggerService::class.java).setAction(ACTION_PAUSE), PendingIntent.FLAG_IMMUTABLE)
        val title = if (s == null) "Logging phone vitals" else buildString {
            append(String.format(Locale.US, "Battery %.1f °C", s.tempC))
            s.cpuTempC?.let { append(String.format(Locale.US, " · CPU %.0f °C", it)) }
            s.gpuTempC?.let { append(String.format(Locale.US, " · GPU %.0f °C", it)) }
        }
        val text = if (s == null) "Starting…" else String.format(
            Locale.US, "%d%% · %+d mA · %.1f W%s", s.level, s.currentMa, s.watts,
            if (s.thermal > 0) " · " + Battery.thermalName(s.thermal) else ""
        )
        return NotificationCompat.Builder(this, Notifications.LOGGER_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setContentIntent(open)
            .addAction(0, "Pause", pause)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        const val ACTION_PAUSE = "com.polemarxos.phonevitals.PAUSE"
        const val ACTION_SAMPLE_NOW = "com.polemarxos.phonevitals.SAMPLE_NOW"
        const val ACTION_WAKE = "com.polemarxos.phonevitals.WAKE"
        /** Deep-sleep wake-up: just over the 15-minute keep-alive (so the reading is stored), well under the 30-minute gap limit. */
        const val WAKE_MS = 16 * 60_000L
        const val FLUSH_MS = 10 * 60_000L

        @Volatile var running = false; private set
        @Volatile var latest: Sample? = null; private set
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
    const val ALERT_CHANNEL = "alerts"
    const val OVERLAY_CHANNEL = "overlay"
    const val LOGGER_ID = 1
    const val OVERLAY_ID = 2

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(LOGGER_CHANNEL, "Background logging", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Shown while PhoneVitals logs temperature and battery"; setShowBadge(false)
        })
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
