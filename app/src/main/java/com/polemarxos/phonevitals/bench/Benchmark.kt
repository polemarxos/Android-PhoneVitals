package com.polemarxos.phonevitals.bench

import android.content.Context
import com.polemarxos.phonevitals.core.BenchMath
import com.polemarxos.phonevitals.core.BenchMath.ThrottlePoint
import com.polemarxos.phonevitals.monitor.Cpu
import com.polemarxos.phonevitals.monitor.Sampler
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

data class FullResult(
    val t: Long, val cpuSingle: Int, val cpuMulti: Int, val gpu: Int?, val gpuFps: Double?, val ram: Int, val ramGbs: Double,
    val storage: Int, val writeMBs: Double, val readMBs: Double, val startTemp: Float, val endTemp: Float,
) {
    val total: Int get() = cpuSingle + cpuMulti + (gpu ?: 0) + ram + storage

    fun toJson(): String = JSONObject().apply {
        put("cpu1", cpuSingle); put("cpuN", cpuMulti); gpu?.let { put("gpu", it) }; gpuFps?.let { put("fps", it) }
        put("ram", ram); put("ramGbs", ramGbs); put("storage", storage); put("w", writeMBs); put("r", readMBs)
        put("t0", startTemp.toDouble()); put("t1", endTemp.toDouble())
    }.toString()

    companion object {
        fun fromJson(t: Long, s: String): FullResult? = try {
            val o = JSONObject(s)
            FullResult(t, o.getInt("cpu1"), o.getInt("cpuN"), if (o.has("gpu")) o.getInt("gpu") else null, if (o.has("fps")) o.getDouble("fps") else null,
                o.getInt("ram"), o.getDouble("ramGbs"), o.getInt("storage"), o.getDouble("w"), o.getDouble("r"),
                o.getDouble("t0").toFloat(), o.getDouble("t1").toFloat())
        } catch (_: Exception) { null }
    }
}

data class ThrottleResult(val t: Long, val minutes: Int, val points: List<ThrottlePoint>) {
    val stability get() = BenchMath.stability(points)

    fun toJson(): String = JSONObject().apply {
        put("min", minutes)
        put("p", JSONArray().apply {
            points.forEach { p -> put(JSONArray().apply { put(p.sec); put(p.score); put(p.tempC.toDouble()); put(p.thermal); put(p.cpuTempC?.toDouble() ?: JSONObject.NULL); put(p.gpuTempC?.toDouble() ?: JSONObject.NULL) }) }
        })
    }.toString()

    companion object {
        fun fromJson(t: Long, s: String): ThrottleResult? = try {
            val o = JSONObject(s)
            val a = o.getJSONArray("p")
            ThrottleResult(t, o.getInt("min"), (0 until a.length()).map { i ->
                val p = a.getJSONArray(i)
                ThrottlePoint(p.getInt(0), p.getInt(1), p.getDouble(2).toFloat(), p.getInt(3), if (p.isNull(4)) null else p.getDouble(4).toFloat(),
                    if (p.length() > 5 && !p.isNull(5)) p.getDouble(5).toFloat() else null)
            })
        } catch (_: Exception) { null }
    }
}

/** Runs the tests. All functions block; call them from a background thread. */
class Benchmark(private val ctx: Context, private val cancelled: () -> Boolean) {

    class Cancelled : RuntimeException("Cancelled")

    private fun check() { if (cancelled()) throw Cancelled() }

    /** CPU units per second on [threads] threads for [seconds]. [onTick] gets the progress 0..1. */
    fun cpu(threads: Int, seconds: Double, onTick: (Float) -> Unit): Double {
        val count = AtomicLong()
        val stop = AtomicBoolean(false)
        val sink = AtomicLong()
        val workers = (0 until threads).map { n ->
            thread(name = "bench-$n", priority = Thread.MAX_PRIORITY) {
                val scratch = IntArray(BenchMath.SCRATCH)
                var seed = n * 7919 + 1; var acc = 0L
                while (!stop.get()) { acc += BenchMath.workUnit(seed++, scratch); count.incrementAndGet() }
                sink.addAndGet(acc)
            }
        }
        val start = System.nanoTime()
        try {
            while (true) {
                val el = (System.nanoTime() - start) / 1e9
                if (el >= seconds) break
                if (cancelled()) break
                onTick((el / seconds).toFloat())
                Thread.sleep(100)
            }
        } finally {
            stop.set(true)
            workers.forEach { it.join() }
        }
        check()
        val secs = (System.nanoTime() - start) / 1e9
        return count.get() / secs
    }

    /** Memory copy speed in GB/s (bytes read + written). */
    fun ram(seconds: Double, onTick: (Float) -> Unit): Double {
        val n = 4 * 1024 * 1024 // 4M longs = 32 MB per array
        val a = LongArray(n) { it.toLong() }
        val b = LongArray(n)
        val start = System.nanoTime()
        var copies = 0
        while (true) {
            val el = (System.nanoTime() - start) / 1e9
            if (el >= seconds) break
            check()
            if (copies % 2 == 0) System.arraycopy(a, 0, b, 0, n) else System.arraycopy(b, 0, a, 0, n)
            copies++
            onTick((el / seconds).toFloat())
        }
        val secs = (System.nanoTime() - start) / 1e9
        return copies * n * 8.0 * 2 / secs / 1e9
    }

    /** Sequential write (with sync to flash) and read speed in MB/s with a 256 MB file in the app's cache. */
    fun storage(onTick: (Float) -> Unit): Pair<Double, Double> {
        val mb = 256
        val f = File(ctx.cacheDir, "bench.tmp")
        val buf = ByteArray(1 shl 20) { (it * 31).toByte() }
        try {
            var start = System.nanoTime()
            FileOutputStream(f).use { out ->
                for (i in 0 until mb) { check(); out.write(buf); onTick(i / (mb * 2f)) }
                out.fd.sync()
            }
            val w = mb / ((System.nanoTime() - start) / 1e9)
            start = System.nanoTime()
            FileInputStream(f).use { inp ->
                var i = 0
                while (inp.read(buf) > 0) { if (i++ % 16 == 0) { check(); onTick(0.5f + i / (mb * 2f)) } }
            }
            val r = mb / ((System.nanoTime() - start) / 1e9)
            return w to r
        } finally {
            f.delete()
        }
    }

    fun gpu(seconds: Double, onTick: (Float) -> Unit): Double? = Gl.benchmark(seconds, cancelled, onTick)

    /** The whole set (about one minute). [phase] tells which part runs, [onTick] the overall progress. */
    fun full(phase: (String) -> Unit, onTick: (Float) -> Unit): FullResult {
        val sampler = Sampler(ctx)
        val t0 = sampler.read(withApp = false).tempC
        val parts = 5f
        fun sub(i: Int) = { p: Float -> onTick((i + p) / parts) }
        phase("CPU, one core")
        val single = cpu(1, 10.0, sub(0))
        phase("CPU, all ${Cpu.cores} cores")
        val multi = cpu(Cpu.cores, 10.0, sub(1))
        phase("Graphics (OpenGL, 1080p)")
        val fps = gpu(12.0, sub(2))
        check()
        phase("Memory")
        val gbs = ram(5.0, sub(3))
        phase("Storage")
        val (w, r) = storage(sub(4))
        onTick(1f)
        return FullResult(
            System.currentTimeMillis(), BenchMath.cpuScore(single), BenchMath.cpuScore(multi),
            fps?.let { BenchMath.gpuScore(it) }, fps, BenchMath.ramScore(gbs), gbs, BenchMath.storageScore(w, r), w, r,
            t0, sampler.read(withApp = false).tempC,
        )
    }

    /**
     * Full load on all cores for [minutes]; every 5 seconds the work done in those seconds (the score),
     * battery and CPU temperature and the thermal status are recorded.
     */
    fun throttle(minutes: Int, onPoint: (ThrottlePoint, Float) -> Unit): ThrottleResult {
        val sampler = Sampler(ctx)
        val count = AtomicLong()
        val stop = AtomicBoolean(false)
        val threads = Cpu.cores
        val workers = (0 until threads).map { n ->
            thread(name = "stress-$n") {
                val scratch = IntArray(BenchMath.SCRATCH)
                var seed = n * 104729 + 3; var acc = 0L
                while (!stop.get()) { acc += BenchMath.workUnit(seed++, scratch); count.incrementAndGet() }
                if (acc == 42L) println()
            }
        }
        val points = ArrayList<ThrottlePoint>()
        val total = minutes * 60
        val start = System.nanoTime()
        try {
            var lastCount = 0L
            var lastT = start
            var sec = 0
            while (sec < total && !cancelled()) {
                Thread.sleep(250)
                val now = System.nanoTime()
                if (now - lastT < 5_000_000_000L) continue
                val c = count.get()
                val rate = (c - lastCount) / ((now - lastT) / 1e9)
                lastCount = c; lastT = now
                sec = ((now - start) / 1e9).toInt()
                val s = sampler.read(withApp = false)
                val p = ThrottlePoint(sec, BenchMath.cpuScore(rate), s.tempC, s.thermal, s.cpuTempC, s.gpuTempC)
                points += p
                onPoint(p, (sec.toFloat() / total).coerceAtMost(1f))
            }
        } finally {
            stop.set(true)
            workers.forEach { it.join() }
        }
        return ThrottleResult(System.currentTimeMillis(), minutes, points)
    }
}
