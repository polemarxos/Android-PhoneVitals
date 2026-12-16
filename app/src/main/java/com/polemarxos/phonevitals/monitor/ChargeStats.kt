package com.polemarxos.phonevitals.monitor

import android.content.Context
import com.polemarxos.phonevitals.core.Analysis
import com.polemarxos.phonevitals.data.Db

/**
 * Figures since the phone last came off the charger: screen-on time, battery % used and drain per hour. Shared by
 * the app, the widget and the overlay; worked out from the log at most once a minute.
 */
object ChargeStats {
    data class Since(val start: Long, val screenOnMs: Long, val usedPct: Int, val perHour: Float?)

    @Volatile private var cached: Since? = null
    @Volatile private var cachedAt = 0L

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

    fun get(ctx: Context, maxAgeMs: Long = 60_000L): Since? {
        val now = System.currentTimeMillis()
        if (now - cachedAt < maxAgeMs) return cached
        cachedAt = now
        cached = try {
            val plugged = LoggerService.latest?.plugged == true
            val start = lastChargeEnd(ctx, now, plugged) ?: return null.also { cached = null }
            val stored = Db.get(ctx).samples(start, now + 1)
            val seen = stored.mapTo(HashSet()) { it.t }
            val s = (stored + LoggerService.pendingSnapshot().filter { it.t >= start && it.t !in seen }).sortedBy { it.t }
            val off = s.filter { !it.plugged }
            val d = Analysis.durations(s, now, 60_000L)
            val screenMs = s.indices.sumOf { i -> if (s[i].screenOn && !s[i].plugged) d[i] else 0L }
            val used = if (off.size >= 2) (off.first().level - off.last().level).coerceAtLeast(0) else 0
            Since(start, screenMs, used, Analysis.drainPerHour(s))
        } catch (e: Exception) {
            com.polemarxos.phonevitals.data.DebugLog.w("ChargeStats", "couldn't work it out", e); null
        }
        return cached
    }

    /** Forget the cached figures (after a clear or restore). */
    fun reset() { cachedAt = 0L; cached = null }
}
