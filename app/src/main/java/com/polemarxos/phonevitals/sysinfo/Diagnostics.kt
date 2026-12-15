package com.polemarxos.phonevitals.sysinfo

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import com.polemarxos.phonevitals.core.Analysis
import com.polemarxos.phonevitals.core.Battery
import com.polemarxos.phonevitals.data.Db
import com.polemarxos.phonevitals.data.Prefs
import com.polemarxos.phonevitals.monitor.Cpu
import com.polemarxos.phonevitals.monitor.LoggerService
import com.polemarxos.phonevitals.monitor.Permissions
import com.polemarxos.phonevitals.monitor.Thermal
import com.polemarxos.phonevitals.update.Updater
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Every raw value the app works from, to check that it reads this phone correctly. */
object Diagnostics {
    private fun fmtTime(t: Long?) = t?.let { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(it)) } ?: "–"

    fun collect(ctx: Context): List<InfoSection> {
        val p = Prefs(ctx)
        val bm = ctx.getSystemService(BatteryManager::class.java)
        val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        fun prop(id: Int): String = try {
            val v = bm?.getLongProperty(id)
            if (v == null || v == Long.MIN_VALUE) "not given" else v.toString()
        } catch (_: Exception) { "error" }
        val raw = try { bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0 } catch (_: Exception) { 0 }
        val plug = i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, 0) ?: 0
        val unit = when (p.currentUnit) { 1 -> "µA"; 2 -> "mA"; else -> "not known yet (µA assumed)" } + if (p.currentUnitManual) " – set by hand" else " – detected"
        val rawV = i?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val s = try { com.polemarxos.phonevitals.monitor.Sampler(ctx).read(withApp = false) } catch (_: Exception) { null }

        val battery = InfoSection("Battery (raw from Android)", listOf(
            "CURRENT_NOW" to raw.toString(),
            "CURRENT_AVERAGE" to prop(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE),
            "CHARGE_COUNTER" to prop(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER),
            "CAPACITY (%)" to prop(BatteryManager.BATTERY_PROPERTY_CAPACITY),
            "ENERGY_COUNTER" to prop(BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER),
        ) + (i?.extras?.keySet()?.sorted()?.map { k -> "extra: $k" to (try { @Suppress("DEPRECATION") i.extras?.get(k).toString() } catch (_: Exception) { "?" }) } ?: emptyList()))

        val read = InfoSection("How the app reads it", listOfNotNull(
            "Current unit" to unit,
            "Current now" to (s?.let { "${it.currentMa} mA (+ charging, − draining)" } ?: "–"),
            "Voltage" to "raw $rawV → ${Battery.normalizeVoltage(rawV)} mV × ${p.cells} cell(s)",
            "Power now" to (s?.let { String.format(Locale.US, "%.2f W", it.watts) } ?: "–"),
            "Charger" to "plugged=$plug status=$status",
            "Battery temperature" to (s?.let { "${it.tempC} °C" } ?: "–"),
        ))

        val now = System.currentTimeMillis()
        val db = Db.get(ctx)
        val design = SystemInfo.designCapacity(ctx)
        val recent = try { db.samples(now - 14 * 86_400_000L, now + 1) } catch (_: Exception) { emptyList() }
        val usable = recent.count { Battery.capacityMah(it.chargeUah, it.level, p.designMah.takeIf { d -> d > 0 } ?: design) != null }
        val capacity = InfoSection("Capacity", listOf(
            "Design (Android)" to (design?.let { "$it mAh" } ?: "not available"),
            "Design (typed in Settings)" to (if (p.designMah > 0) "${p.designMah} mAh" else "–"),
            "Estimate (14 days)" to (Analysis.capacityMah(recent, p.designMah.takeIf { it > 0 } ?: design)?.let { "$it mAh" } ?: "not enough consistent readings"),
            "Usable readings" to "$usable of ${recent.size}",
            "Cycle count" to (i?.getIntExtra("android.os.extra.CYCLE_COUNT", -1)?.takeIf { it >= 0 }?.toString() ?: "not given"),
        ))

        val sys = InfoSection("Kernel battery files (/sys/class/power_supply)", powerSupply())

        val zones = try { Thermal.readAll() } catch (_: Exception) { emptyList() }
        val temps = Thermal.temps()
        val thermal = InfoSection("Temperature sensors", listOf(
            "Readable zones" to "${zones.size}",
            "CPU" to (temps.cpu?.let { "$it °C" } ?: "none") + if (p.cpuSensor.isNotEmpty()) " (${p.cpuSensor}, chosen)" else " (automatic)",
            "GPU" to (temps.gpu?.let { "$it °C" } ?: "none") + if (p.gpuSensor.isNotEmpty()) " (${p.gpuSensor}, chosen)" else " (automatic)",
            "Camera" to (temps.camera?.let { "$it °C" } ?: "none") + " (hottest camera sensor)",
        ) + zones.map { r -> r.zone.type to ((r.tempC?.let { "$it °C" } ?: "–") + " · ${r.zone.kind.name.lowercase()}" + if (r.suspect) " · limit" else "") })

        val cores = Cpu.coreInfo()
        val cpu = InfoSection("CPU clocks", listOf("Readable cores" to "${cores.count { it.curKhz != null }} of ${cores.size}"))

        val first = try { db.firstSampleTime() } catch (_: Exception) { null }
        val dbFile = ctx.getDatabasePath(Db.NAME)
        val logger = InfoSection("Logger", listOf(
            "Running" to LoggerService.running.toString(),
            "Last reading" to fmtTime(LoggerService.latest?.t),
            "Not yet saved" to "${LoggerService.pendingSnapshot().size}",
            "Readings stored" to (try { db.count().toString() } catch (_: Exception) { "?" }),
            "First reading" to fmtTime(first),
            "Day summaries" to (try { db.days().size.toString() } catch (_: Exception) { "?" }),
            "Charges saved" to (try { db.charges().size.toString() } catch (_: Exception) { "?" }),
            "Database size" to SystemInfo.bytes(dbFile.length() + File(dbFile.path + "-wal").length()),
            "Interval" to "${p.intervalMin} min (overnight wake-up about every ${LoggerService.WAKE_MS / 60_000} min)",
        ))

        val perms = InfoSection("Permissions", listOf(
            "Usage access" to Permissions.hasUsageAccess(ctx).toString(),
            "Notifications" to Permissions.hasNotifications(ctx).toString(),
            "Battery: no restrictions" to Permissions.ignoresBatteryOptimizations(ctx).toString(),
            "Display over other apps" to Permissions.canOverlay(ctx).toString(),
        ))

        val app = InfoSection("App and phone", listOf(
            "PhoneVitals" to Updater.currentVersion,
            "Phone" to "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})",
            "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "System" to (SystemInfo.prop("ro.mi.os.version.name")?.let { "HyperOS $it" } ?: SystemInfo.prop("ro.miui.ui.version.name")?.let { "MIUI $it" } ?: "–"),
            "Time" to fmtTime(now),
        ))
        return listOf(app, read, battery, capacity, sys, thermal, cpu, logger, perms)
    }

    private fun powerSupply(): List<Pair<String, String>> {
        val names = listOf("current_now", "current_avg", "voltage_now", "charge_full", "charge_full_design", "charge_counter",
            "cycle_count", "temp", "capacity", "power_now", "status", "charge_type", "health")
        val dirs = File("/sys/class/power_supply").listFiles()?.filter { it.name in setOf("battery", "bms", "usb", "main", "dc") }.orEmpty()
        val out = ArrayList<Pair<String, String>>()
        for (d in dirs) for (n in names) {
            val v = try { File(d, n).readText().trim() } catch (_: Exception) { null } ?: continue
            out += "${d.name}/$n" to v
        }
        if (out.isEmpty()) out += "Readable files" to "none (hidden by the system)"
        return out
    }

    fun asText(sections: List<InfoSection>): String = buildString {
        sections.forEach { sec ->
            append("## ").append(sec.title).append('\n')
            sec.rows.forEach { (k, v) -> append(k).append(": ").append(v).append('\n') }
            append('\n')
        }
    }
}
