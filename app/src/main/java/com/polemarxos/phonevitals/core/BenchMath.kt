package com.polemarxos.phonevitals.core

import kotlin.math.sqrt

object BenchMath {
    /**
     * One unit of CPU work: integer hashing, floating point math and a small sort.
     * Deterministic, and the result is used so the compiler can't skip the work.
     */
    fun workUnit(seed: Int, scratch: IntArray): Int {
        var h = seed or 1
        for (i in 0 until 4000) { h = h xor (h shl 13); h = h xor (h ushr 17); h = h xor (h shl 5) }
        var x = (seed and 1023) / 1024.0
        var acc = 0.0
        for (i in 1..1500) { x = x * 1.000001 + 0.5 / i; acc += sqrt(x + i) }
        for (i in scratch.indices) { h = h xor (h shl 13); h = h xor (h ushr 17); h = h xor (h shl 5); scratch[i] = h }
        scratch.sort()
        return h xor acc.toInt() xor scratch[scratch.size / 2]
    }

    const val SCRATCH = 256

    /** Points for CPU units per second: a round scale where a 2025 flagship core lands in the low thousands. */
    fun cpuScore(unitsPerSec: Double): Int = (unitsPerSec / 2.0).toInt()

    fun gpuScore(fps: Double): Int = (fps * 10).toInt()

    fun ramScore(gbPerSec: Double): Int = (gbPerSec * 100).toInt()

    fun storageScore(writeMBs: Double, readMBs: Double): Int = ((writeMBs + readMBs) / 2).toInt()

    /** Percent of [others] below [mine] (ties count half), 0..100; null without others. */
    fun percentile(mine: Int, others: List<Int>): Int? {
        if (others.isEmpty()) return null
        val below = others.count { it < mine } + others.count { it == mine } / 2.0
        return (below * 100 / others.size).toInt()
    }

    data class ThrottlePoint(val sec: Int, val score: Int, val tempC: Float, val thermal: Int, val cpuTempC: Float?, val gpuTempC: Float? = null)

    data class Stability(val peak: Int, val lowest: Int, val last: Int, val percent: Int, val maxTemp: Float)

    /** Like 3DMark's stress test: lowest result divided by the best one. The first point (warm-up) is ignored if there are more. */
    fun stability(points: List<ThrottlePoint>): Stability? {
        val p = if (points.size > 2) points.drop(1) else points
        if (p.isEmpty()) return null
        val peak = p.maxOf { it.score }
        val low = p.minOf { it.score }
        return Stability(peak, low, p.last().score, if (peak > 0) (low * 100 / peak) else 0, points.maxOf { it.tempC })
    }
}
