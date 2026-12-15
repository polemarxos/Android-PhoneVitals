package com.polemarxos.phonevitals.core

import kotlin.math.abs
import kotlin.math.max

/** One time on the charger. */
data class ChargeSession(
    val start: Long, val end: Long, val startPct: Int, val endPct: Int,
    val maxW: Float, val maxTemp: Float, val avgTemp: Float, val plugType: Int, val ongoing: Boolean,
) {
    val ms: Long get() = end - start
    val added: Int get() = endPct - startPct
}

/** The longest stretch with the screen off and the phone off the charger around the night before a day. */
data class Night(val start: Long, val end: Long, val usedPct: Int, val perHour: Float, val avgMa: Int?, val avgTemp: Float) {
    val ms: Long get() = end - start
}

object History {
    /** A pause this long with the charger still connected on both sides still counts as one charge. */
    const val CHARGE_JOIN_MS = 30 * 60_000L

    fun chargeSessions(samples: List<Sample>): List<ChargeSession> {
        val out = ArrayList<ChargeSession>()
        var run = ArrayList<Sample>()
        fun close(ongoing: Boolean) {
            if (run.isEmpty()) return
            val r = run
            val w = r.filter { it.currentMa > 0 }.maxOfOrNull { it.watts } ?: 0f
            if (r.size >= 2 || r.first().level != r.last().level) {
                out += ChargeSession(r.first().t, r.last().t, r.first().level, r.maxOf { it.level }, w, r.maxOf { it.tempC },
                    r.map { it.tempC }.average().toFloat(), r.first().plugType, ongoing)
            }
            run = ArrayList()
        }
        for (s in samples) {
            if (!s.plugged) { close(false); continue }
            if (run.isNotEmpty() && s.t - run.last().t > CHARGE_JOIN_MS) close(false)
            run += s
        }
        close(samples.lastOrNull()?.plugged == true)
        return out
    }

    /** A screen-off run may have long gaps at night: Android lets the logger sleep while the phone is idle. */
    private const val NIGHT_GAP_MS = 3 * 3_600_000L

    /**
     * The night before [dayStart]: the longest screen-off, off-charger run that overlaps 00:00–06:00 of that day.
     * [samples] should cover the evening before and the morning (e.g. dayStart − 6 h to dayStart + 12 h). Null if under 2 hours.
     */
    fun night(samples: List<Sample>, dayStart: Long): Night? {
        val winFrom = dayStart; val winTo = dayStart + 6 * 3_600_000L
        val runs = ArrayList<List<Sample>>()
        var run = ArrayList<Sample>()
        for (s in samples) {
            val idle = !s.screenOn && !s.plugged
            if (idle && (run.isEmpty() || s.t - run.last().t <= NIGHT_GAP_MS)) run += s
            else {
                if (run.size >= 2) runs += run
                run = if (idle) arrayListOf(s) else ArrayList()
            }
        }
        if (run.size >= 2) runs += run
        val best = runs.filter { it.last().t > winFrom && it.first().t < winTo }.maxByOrNull { it.last().t - it.first().t } ?: return null
        val ms = best.last().t - best.first().t
        if (ms < 2 * 3_600_000L) return null
        val used = max(0, best.first().level - best.last().level)
        val cur = best.filter { it.currentMa < 0 }.map { abs(it.currentMa) }
        return Night(best.first().t, best.last().t, used, used / (ms / 3_600_000f),
            if (cur.isEmpty()) null else cur.average().toInt(), best.map { it.tempC }.average().toFloat())
    }

    /** Percent of the design capacity, from the first to the last estimate; null with fewer than two. */
    fun wearPct(capacities: List<Pair<Long, Int>>, design: Int?): Float? {
        if (capacities.size < 2) return null
        val first = capacities.minBy { it.first }.second
        val last = capacities.maxBy { it.first }.second
        val base = design ?: first
        return if (base > 0) (first - last) * 100f / base else null
    }
}

/**
 * Warns when one app keeps the phone hot: the battery stays at or above [thresholdC] while the same app is on screen
 * for [minutes]. Once per app until it cools down (2 °C below) or another app comes to the front.
 */
class AppHeatLogic {
    private var app: String? = null
    private var since: Long? = null
    private var fired = false

    fun check(s: Sample, thresholdC: Float, minutes: Int): String? {
        val a = s.app
        if (!s.screenOn || a == null) { since = null; return null }
        if (a != app) { app = a; since = null; fired = false }
        if (s.tempC < thresholdC) {
            since = null
            if (s.tempC <= thresholdC - 2) fired = false
            return null
        }
        val st = since ?: s.t.also { since = it }
        if (!fired && s.t - st >= minutes * 60_000L) { fired = true; return a }
        return null
    }
}
