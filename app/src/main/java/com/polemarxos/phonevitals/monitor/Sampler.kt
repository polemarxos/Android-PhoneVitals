package com.polemarxos.phonevitals.monitor

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import com.polemarxos.phonevitals.core.Battery
import com.polemarxos.phonevitals.core.Sample
import java.io.File

/** Reads the phone's vitals. Each read takes well under a millisecond (a few system calls and small files). */
class Sampler(context: Context) {
    private val ctx = context.applicationContext
    private val bm = ctx.getSystemService(BatteryManager::class.java)
    private val pm = ctx.getSystemService(PowerManager::class.java)
    private val usage = ctx.getSystemService(UsageStatsManager::class.java)
    private var lastApp: String? = null
    private var eventsUntil = 0L

    fun read(now: Long = System.currentTimeMillis(), withApp: Boolean = true): Sample {
        val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.takeIf { it > 0 } ?: 100
        val level = ((i?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0) * 100 / scale).coerceIn(0, 100)
        val temp = (i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val volt = Battery.normalizeVoltage(i?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0)
        val plug = i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, 0) ?: 0
        val raw = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
        val cc = bm?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)?.takeIf { it > 0 && it != Long.MIN_VALUE } ?: 0L
        val screen = pm?.isInteractive ?: true
        return Sample(
            t = now, level = level, tempC = temp, voltageMv = volt,
            currentMa = Battery.normalizeCurrent(raw, plug != 0, status),
            plugged = plug != 0, plugType = plug,
            thermal = pm?.currentThermalStatus ?: 0,
            screenOn = screen, cpuTempC = Cpu.temperature(), chargeUah = cc,
            app = if (screen && withApp) foregroundApp(now) else null,
        )
    }

    /** The app in front, from Usage Access; null without that permission. */
    fun foregroundApp(now: Long): String? {
        if (!Permissions.hasUsageAccess(ctx)) return null
        val from = if (eventsUntil == 0L || now - eventsUntil > 6 * 3_600_000L) now - 6 * 3_600_000L else eventsUntil
        try {
            val ev = usage?.queryEvents(from, now) ?: return lastApp
            val e = UsageEvents.Event()
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e)
                if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) lastApp = e.packageName
            }
            eventsUntil = now
        } catch (_: Exception) {
        }
        return lastApp
    }
}

/** CPU temperature and clocks from /sys. Phones may hide these; then the values are null. */
object Cpu {
    private var tempFiles: List<File>? = null

    private fun read(f: File): Long? = try { f.readText().trim().toLongOrNull() } catch (_: Exception) { null }

    private fun findTempFiles(): List<File> {
        val zones = File("/sys/class/thermal").listFiles { f -> f.name.startsWith("thermal_zone") } ?: return emptyList()
        return zones.mapNotNull { z ->
            val type = try { File(z, "type").readText().trim().lowercase() } catch (_: Exception) { return@mapNotNull null }
            val cpuish = type.startsWith("cpu") || type.contains("cpu-") || type.contains("cpuss") || type.contains("tsens_tz_sensor") ||
                type == "soc_thermal" || type.contains("apc") || type.contains("cluster")
            val f = File(z, "temp")
            if (cpuish && read(f) != null) f else null
        }
    }

    /** Hottest readable CPU sensor in °C, or null when the phone hides them. */
    fun temperature(): Float? {
        val files = tempFiles ?: findTempFiles().also { tempFiles = it }
        if (files.isEmpty()) return null
        val v = files.mapNotNull { read(it) }.map { if (it > 1000) it / 1000f else it.toFloat() }.filter { it in 1f..150f }
        return v.maxOrNull()
    }

    val cores: Int get() = Runtime.getRuntime().availableProcessors()

    data class Core(val index: Int, val curKhz: Long?, val minKhz: Long?, val maxKhz: Long?)

    fun coreInfo(): List<Core> {
        val n = File("/sys/devices/system/cpu").listFiles { f -> f.name.matches(Regex("cpu\\d+")) }?.size ?: cores
        return (0 until maxOf(n, cores)).map { i ->
            val d = "/sys/devices/system/cpu/cpu$i/cpufreq"
            Core(i, read(File("$d/scaling_cur_freq")), read(File("$d/cpuinfo_min_freq")), read(File("$d/cpuinfo_max_freq")))
        }
    }

    /** How hard the CPU clocks are pushed now: average of (current − min) / (max − min) over the cores, 0..100, or null. */
    fun clockLoad(cores: List<Core> = coreInfo()): Int? {
        val v = cores.mapNotNull { c ->
            val cur = c.curKhz ?: return@mapNotNull null
            val lo = c.minKhz ?: 0; val hi = c.maxKhz ?: return@mapNotNull null
            if (hi <= lo) null else ((cur - lo).toDouble() / (hi - lo)).coerceIn(0.0, 1.0)
        }
        return if (v.isEmpty()) null else (v.average() * 100).toInt()
    }
}
