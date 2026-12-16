package com.polemarxos.phonevitals.monitor

import android.content.Context
import com.polemarxos.phonevitals.core.Analysis
import com.polemarxos.phonevitals.data.Db

/**
 * Figures since the phone last came off the charger: screen-on time, battery % used and drain per hour. Shared by
 * the app, the widget and the overlay; worked out from the log at most once a minute.
 */
object ChargeStats {
    data class Since(val start: Long, val screenOnMs: Long, val usedPct: Int, val perHour: Float?,
                     val maxBat: Float? = null, val maxCpu: Float? = null, val deepSleepMs: Long? = null)

    @Volatile private var cached: Since? = null
    @Volatile private var cachedAt = 0L
    @Volatile private var todayCached: Since? = null
    @Volatile private var todayAt = 0L

    /**
     * When the phone last came off the charger (the last reading on it). While it is charging now, the end of the
     * charge before this one. Null if the log has none.
     */
    fun lastChargeEnd(ctx: Context, to: Long, pluggedNow: Boolean): Long? {
        val db = Db.get(ctx)
        val pend = LoggerService.pendingSnapshot()
        fun last(plugged: Boolean, before: Long): Long? =
            listOfNotNull(pend.filter { it.plugged == plugged && it.t < before }.maxOfOrNull { it.t }, db.lastPlugged(plugged, before)).maxOrNull()
        var before = to + 1
        if (pluggedNow) before = last(false, before) ?: return null
        return last(true, before)
    }

    /** Since the phone last came off the charger. */
    fun get(ctx: Context, maxAgeMs: Long = 60_000L): Since? {
        val now = System.currentTimeMillis()
        if (now - cachedAt < maxAgeMs) return cached
        cachedAt = now
        cached = try {
            val plugged = LoggerService.latest?.plugged == true
            lastChargeEnd(ctx, now, plugged)?.let { period(ctx, it, now, today = false) }
        } catch (e: Exception) {
            com.polemarxos.phonevitals.data.DebugLog.w("ChargeStats", "couldn't work it out", e); null
        }
        return cached
    }

    /** Since midnight. */
    fun today(ctx: Context, maxAgeMs: Long = 60_000L): Since? {
        val now = System.currentTimeMillis()
        if (now - todayAt < maxAgeMs) return todayCached
        todayAt = now
        todayCached = try { period(ctx, com.polemarxos.phonevitals.data.DayLog.dayStart(now), now, today = true) } catch (e: Exception) {
            com.polemarxos.phonevitals.data.DebugLog.w("ChargeStats", "today failed", e); null
        }
        return todayCached
    }

    private fun period(ctx: Context, start: Long, now: Long, today: Boolean): Since {
        val stored = Db.get(ctx).samples(start, now + 1)
        val seen = stored.mapTo(HashSet()) { it.t }
        val s = (stored + LoggerService.pendingSnapshot().filter { it.t >= start && it.t !in seen }).sortedBy { it.t }
        val off = s.filter { !it.plugged }
        val d = Analysis.durations(s, now, 60_000L)
        // Today counts all screen time; since the charge only off the charger (it's all off the charger anyway)
        val screenMs = s.indices.sumOf { i -> if (s[i].screenOn && (today || !s[i].plugged)) d[i] else 0L }
        val used = if (off.size >= 2) (off.first().level - off.last().level).coerceAtLeast(0) else 0
        return Since(start, screenMs, used, Analysis.drainPerHour(s), s.maxOfOrNull { it.tempC }, s.mapNotNull { it.cpuTempC }.maxOrNull(),
            Live.deepSleepMs(ctx, start, today))
    }

    /** Forget the cached figures (after a clear or restore). */
    fun reset() { cachedAt = 0L; cached = null; todayAt = 0L; todayCached = null }
}
