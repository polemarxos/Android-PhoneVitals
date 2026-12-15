package com.polemarxos.phonevitals.monitor

import com.polemarxos.phonevitals.core.ThermalRules
import com.polemarxos.phonevitals.core.ThermalRules.Kind
import java.io.File

/**
 * CPU and GPU temperature from /sys/class/thermal. Only zones that are real sensors count (see [ThermalRules]);
 * the user can also pick the sensor in System → Temperature sensors. Values are null when the phone hides them.
 */
object Thermal {
    data class Zone(val name: String, val type: String, val file: File, val kind: Kind)
    data class Reading(val zone: Zone, val tempC: Float?, val suspect: Boolean)

    /** Zone type chosen by the user ("" = automatic). */
    @Volatile var cpuOverride = ""
    @Volatile var gpuOverride = ""

    private var zones: List<Zone>? = null
    private var scannedAt = 0L

    private fun readLong(f: File): Long? = try { f.readText().trim().toLongOrNull() } catch (_: Exception) { null }

    @Synchronized
    fun zones(): List<Zone> {
        val now = System.currentTimeMillis()
        zones?.let { if (now - scannedAt < 30 * 60_000L) return it }
        val dirs = File("/sys/class/thermal").listFiles { f -> f.name.startsWith("thermal_zone") }.orEmpty()
            .sortedBy { it.name.removePrefix("thermal_zone").toIntOrNull() ?: 0 }
        val z = dirs.mapNotNull { d ->
            val type = try { File(d, "type").readText().trim() } catch (_: Exception) { return@mapNotNull null }
            val f = File(d, "temp")
            if (readLong(f) == null) null else Zone(d.name, type, f, ThermalRules.classify(type))
        }
        zones = z; scannedAt = now
        return z
    }

    /** Reads every readable zone once. */
    @Synchronized
    fun readAll(): List<Reading> = zones().map { z ->
        val c = readLong(z.file)?.let { ThermalRules.toCelsius(it) }
        Reading(z, c, c != null && ThermalRules.isSuspect(c))
    }

    private fun pick(all: List<Reading>, kind: Kind, override: String): Float? {
        if (override.isNotEmpty()) {
            val o = all.filter { it.zone.type == override && it.tempC != null }
            if (o.isNotEmpty()) return o.maxOf { it.tempC!! }
        }
        return all.filter { it.zone.kind == kind && it.tempC != null && !it.suspect }.maxOfOrNull { it.tempC!! }
    }

    /** [camera] is the hottest camera-module sensor, if the phone has and shows one. */
    data class Temps(val cpu: Float?, val gpu: Float?, val camera: Float? = null)

    /** Hottest real CPU sensor and hottest real GPU sensor, in °C. */
    fun temps(): Temps {
        val all = readAll()
        return Temps(pick(all, Kind.Cpu, cpuOverride), pick(all, Kind.Gpu, gpuOverride), pick(all, Kind.Camera, ""))
    }
}
