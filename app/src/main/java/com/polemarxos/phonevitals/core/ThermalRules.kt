package com.polemarxos.phonevitals.core

/**
 * Which /sys/class/thermal zones are real CPU/GPU temperatures.
 * Phones also expose limits, trip points, throttling controls and virtual zones there (often a fixed 95 °C):
 * those must never be shown as a temperature.
 */
object ThermalRules {
    enum class Kind { Cpu, Gpu, Camera, Battery, Other, Ignored }

    private val ignoreWords = listOf(
        "limit", "lmh", "step", "trip", "ctrl", "cdev", "virt", "throttl", "mitig", "dummy", "fake", "max",
        "thresh", "alarm", "warn", "crit", "hot_", "shutdown", "boost", "pmic", "ibat", "vbat", "socd", "tj_",
    )

    fun classify(type: String): Kind {
        val t = type.lowercase().trim()
        if (t.isEmpty() || ignoreWords.any { t.contains(it) }) return Kind.Ignored
        if (t.contains("gpu") || t.contains("mali") || t.contains("g3d") || t.contains("adreno")) return Kind.Gpu
        if (t.startsWith("cpu") || t.contains("cpuss") || t.contains("cpu-") || t.contains("cpu_") || t.startsWith("apc") ||
            t.contains("cluster") || t.contains("mtktscpu") || t == "big" || t == "mid" || t == "little" || t.startsWith("soc_therm")
        ) return Kind.Cpu
        // Camera module sensors: cam_therm, camera-flash, rear_cam_therm, camera_sensor0, cam-tele …
        if (t.startsWith("cam") || t.contains("_cam") || t.contains("-cam") || t.contains("camera")) return Kind.Camera
        if (t.contains("battery") || t == "bms" || t.startsWith("batt")) return Kind.Battery
        return Kind.Other
    }

    /** °C from a sysfs value: millidegrees, decidegrees or degrees. Null if it can't be a temperature. */
    fun toCelsius(raw: Long): Float? {
        val c = when {
            raw >= 1000 || raw <= -1000 -> raw / 1000f
            raw >= 200 -> raw / 10f
            else -> raw.toFloat()
        }
        return if (c in 5f..125f) c else null
    }

    /**
     * A value of exactly 80, 85, 90, 95 … °C is a limit or trip point, not a reading (a real sensor reports
     * fractions); 105 °C and above isn't a working phone either.
     */
    fun isSuspect(c: Float): Boolean = (c >= 80f && c % 5f == 0f) || c >= 105f
}
