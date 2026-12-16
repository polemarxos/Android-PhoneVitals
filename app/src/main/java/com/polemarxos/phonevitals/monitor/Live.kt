package com.polemarxos.phonevitals.monitor

import android.content.Context
import android.net.TrafficStats
import android.os.SystemClock
import com.polemarxos.phonevitals.core.Sample
import com.polemarxos.phonevitals.data.DayLog

/**
 * Live values that aren't in the log: CPU clock, uptime, network speed and deep sleep. Deep sleep is worked out from
 * Android's two clocks (time since boot with and without sleep), using snapshots taken when the phone comes off the
 * charger and at the start of each day.
 */
object Live {
    /** The fastest core's current clock, in GHz. */
    fun cpuGhz(): Float? = try { Cpu.coreInfo().mapNotNull { it.curKhz }.maxOrNull()?.let { it / 1_000_000f } } catch (_: Exception) { null }

    fun uptimeMs(): Long = SystemClock.elapsedRealtime()

    /** Download and upload speed (bytes/s) between two calls; one meter per screen that shows it. */
    class NetMeter {
        private var rx = -1L; private var tx = -1L; private var t = 0L
        fun read(): Pair<Long, Long>? {
            val r = TrafficStats.getTotalRxBytes(); val x = TrafficStats.getTotalTxBytes(); val now = SystemClock.elapsedRealtime()
            if (r < 0 || x < 0) return null
            val out = if (rx >= 0 && now > t) ((r - rx).coerceAtLeast(0) * 1000 / (now - t)) to ((x - tx).coerceAtLeast(0) * 1000 / (now - t)) else null
            rx = r; tx = x; t = now
            return out
        }
    }

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("live", Context.MODE_PRIVATE)
    @Volatile private var wasPlugged: Boolean? = null

    /** Called by the logger with every reading: takes the snapshots for deep sleep. */
    fun note(ctx: Context, s: Sample) {
        try {
            val e = SystemClock.elapsedRealtime(); val u = SystemClock.uptimeMillis()
            val sp = sp(ctx)
            if (wasPlugged == true && !s.plugged) sp.edit().putLong("cE", e).putLong("cU", u).putLong("cT", s.t).apply()
            wasPlugged = s.plugged
            val day = DayLog.dayStart(s.t)
            if (sp.getLong("dK", 0) != day) sp.edit().putLong("dK", day).putLong("dE", e).putLong("dU", u).apply()
        } catch (_: Exception) {}
    }

    /**
     * Deep sleep since [start] (when the phone came off the charger, or the start of today): from the snapshot taken
     * then, or since boot if the phone was restarted after [start]. Null when it can't be known.
     */
    fun deepSleepMs(ctx: Context, start: Long, today: Boolean): Long? {
        val e = SystemClock.elapsedRealtime(); val u = SystemClock.uptimeMillis()
        val bootAt = System.currentTimeMillis() - e
        val sp = sp(ctx)
        val (e0, u0, ok) = if (today) Triple(sp.getLong("dE", -1), sp.getLong("dU", -1), sp.getLong("dK", 0) == start)
            else Triple(sp.getLong("cE", -1), sp.getLong("cU", -1), kotlin.math.abs(sp.getLong("cT", 0) - start) < 30 * 60_000L)
        if (ok && e0 in 0..e) return ((e - u) - (e0 - u0)).coerceAtLeast(0)
        if (bootAt >= start) return (e - u).coerceAtLeast(0)
        return null
    }
}
