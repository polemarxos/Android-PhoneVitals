package com.polemarxos.phonevitals.core

import kotlin.math.abs
import kotlin.math.max

object Analysis {
    /** A sample is always stored at least this often, even when nothing changed. */
    const val KEEP_ALIVE_MS = 15 * 60_000L

    /** Longer gaps mean the logger was off (or the phone asleep): they break lines and don't count as time. */
    const val MAX_GAP_MS = 30 * 60_000L

    /**
     * Whether [s] is worth writing after [last] (the last stored sample).
     * Skipping identical readings keeps the log tiny when the phone is idle (screen off, not charging).
     */
    fun shouldStore(last: Sample?, s: Sample): Boolean {
        if (last == null) return true
        if (s.t - last.t >= KEEP_ALIVE_MS || s.t < last.t) return true
        if (s.screenOn || s.plugged) return true
        if (s.screenOn != last.screenOn || s.plugged != last.plugged) return true
        if (s.level != last.level || s.thermal != last.thermal) return true
        return abs(s.tempC - last.tempC) >= 0.5f
    }

    /** How long each sample stands for: until the next one, at most [MAX_GAP_MS]; the last one until [end]. */
    fun durations(samples: List<Sample>, end: Long, interval: Long): LongArray =
        LongArray(samples.size) { i ->
            val next = if (i + 1 < samples.size) samples[i + 1].t else max(end, samples[i].t)
            val d = next - samples[i].t
            when {
                d <= 0 -> 0
                d > MAX_GAP_MS -> if (i + 1 < samples.size) 0 else minOf(interval, d)
                else -> d
            }
        }

    /**
     * Per app, while it was on screen. [drainMah] is the battery charge used off the charger (the phone's whole current:
     * screen, radio and background work included). Temperatures are kept for files but not shown: the battery heats
     * and cools too slowly to say which app caused it.
     */
    data class AppStat(val app: String, val ms: Long, val avgTemp: Float, val maxTemp: Float, val avgDrainMa: Int?, val avgCpuTemp: Float?, val drainMah: Double = 0.0)

    /** Time in the foreground and temperature per app (only while the screen was on). */
    fun appStats(samples: List<Sample>, end: Long, interval: Long): List<AppStat> {
        val d = durations(samples, end, interval)
        class Acc { var ms = 0L; var temp = 0.0; var max = -99f; var drain = 0.0; var drainMs = 0L; var cpu = 0.0; var cpuMs = 0L }
        val map = HashMap<String, Acc>()
        samples.forEachIndexed { i, s ->
            val app = s.app ?: return@forEachIndexed
            if (!s.screenOn || d[i] == 0L) return@forEachIndexed
            val a = map.getOrPut(app) { Acc() }
            a.ms += d[i]; a.temp += s.tempC * d[i]; a.max = max(a.max, s.tempC)
            if (!s.plugged && s.currentMa < 0) { a.drain += -s.currentMa.toDouble() * d[i]; a.drainMs += d[i] }
            s.cpuTempC?.let { a.cpu += it * d[i]; a.cpuMs += d[i] }
        }
        return map.map { (k, a) ->
            AppStat(k, a.ms, (a.temp / a.ms).toFloat(), a.max,
                if (a.drainMs > 0) (a.drain / a.drainMs).toInt() else null,
                if (a.cpuMs > 0) (a.cpu / a.cpuMs).toFloat() else null,
                a.drain / 3_600_000.0)
        }.sortedByDescending { it.ms }
    }

    /** Battery % used per hour while not on the charger, over the samples given; null if there is too little data. */
    fun drainPerHour(samples: List<Sample>, minMs: Long = 30 * 60_000L, screen: Boolean? = null): Float? {
        var dropped = 0; var ms = 0L
        for (i in 1 until samples.size) {
            val a = samples[i - 1]; val b = samples[i]
            val gap = b.t - a.t
            if (a.plugged || b.plugged || gap <= 0 || gap > MAX_GAP_MS) continue
            if (screen != null && (a.screenOn != screen || b.screenOn != screen)) continue
            dropped += max(0, a.level - b.level)
            ms += gap
        }
        if (ms < minMs) return null
        return dropped / (ms / 3_600_000f)
    }

    /** Hours left at [rate] %/h. */
    fun hoursLeft(level: Int, rate: Float?): Float? = if (rate == null || rate <= 0.05f) null else level / rate

    /** Median of the capacity estimates (mAh) of all samples, or null. */
    /** Median of the capacity estimates (mAh) of all samples; null with fewer than 3 usable ones or too much spread. */
    fun capacityMah(samples: List<Sample>, designMah: Int? = null): Int? {
        val v = samples.mapNotNull { Battery.capacityMah(it.chargeUah, it.level, designMah) }.sorted()
        if (v.size < 3) return null
        val med = v[v.size / 2]
        // The middle half of the estimates should agree within 15%; otherwise the counter isn't trustworthy.
        val q1 = v[v.size / 4]; val q3 = v[v.size * 3 / 4]
        if (med <= 0 || (q3 - q1).toDouble() / med > 0.15) return null
        return med
    }

    data class Summary(
        val from: Long, val to: Long, val count: Int,
        val maxTemp: Float?, val maxTempAt: Long?, val maxTempApp: String?,
        val minTemp: Float?, val avgTemp: Float?,
        val screenOnMs: Long, val chargingMs: Long, val loggedMs: Long,
        val drainPerHour: Float?, val chargedPct: Int, val usedPct: Int,
        val maxChargeW: Float?, val hotMs: Long,
        val topApps: List<AppStat>,
        val maxCpuTemp: Float? = null,
        val maxGpuTemp: Float? = null,
        /** Battery capacity estimate of the day (mAh), for the wear graph. */
        val capacityMah: Int? = null,
        val night: Night? = null,
    )

    /** [all] may reach back to the evening before [from]: that part is used only for the night report. */
    fun summary(all: List<Sample>, from: Long, to: Long, interval: Long, hotC: Float, now: Long = System.currentTimeMillis(), designMah: Int? = null): Summary {
        val s = all.filter { it.t in from until to }
        val d = durations(s, minOf(to, now), interval)
        var screen = 0L; var charging = 0L; var logged = 0L; var tempSum = 0.0; var hot = 0L
        s.forEachIndexed { i, x ->
            logged += d[i]; tempSum += x.tempC * d[i]
            if (x.screenOn) screen += d[i]
            if (x.plugged) charging += d[i]
            if (x.tempC >= hotC) hot += d[i]
        }
        var charged = 0; var used = 0
        for (i in 1 until s.size) {
            val diff = s[i].level - s[i - 1].level
            if (s[i].t - s[i - 1].t > MAX_GAP_MS) continue
            if (diff > 0) charged += diff else used -= diff
        }
        val hottest = s.maxByOrNull { it.tempC }
        return Summary(
            from, to, s.size,
            hottest?.tempC, hottest?.t, hottest?.app,
            s.minOfOrNull { it.tempC }, if (logged > 0) (tempSum / logged).toFloat() else null,
            screen, charging, logged,
            drainPerHour(s), charged, used,
            s.filter { it.plugged && it.currentMa > 0 }.maxOfOrNull { it.watts },
            hot, appStats(s, minOf(to, now), interval).take(8),
            s.mapNotNull { it.cpuTempC }.maxOrNull(), s.mapNotNull { it.gpuTempC }.maxOrNull(),
            capacityMah(s, designMah),
            History.night(all.filter { it.t >= from - 6 * 3_600_000L && it.t < from + 12 * 3_600_000L }, from),
        )
    }

    /**
     * Shrinks a series to about [buckets] points (average per bucket) so long ranges draw fast.
     * Buckets with no data stay empty, which breaks the line there.
     */
    fun downsample(points: List<Pair<Long, Float>>, from: Long, to: Long, buckets: Int): List<Pair<Long, Float>> {
        if (points.size <= buckets * 2 || to <= from) return points
        val w = (to - from).toDouble() / buckets
        val sum = DoubleArray(buckets); val n = IntArray(buckets)
        for ((t, v) in points) {
            val b = ((t - from) / w).toInt()
            if (b in 0 until buckets) { sum[b] += v; n[b]++ }
        }
        val out = ArrayList<Pair<Long, Float>>()
        for (b in 0 until buckets) if (n[b] > 0) out += (from + ((b + 0.5) * w).toLong()) to (sum[b] / n[b]).toFloat()
        return out
    }
}
