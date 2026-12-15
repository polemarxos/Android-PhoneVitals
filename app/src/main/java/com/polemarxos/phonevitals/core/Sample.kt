package com.polemarxos.phonevitals.core

import kotlin.math.abs

/**
 * One reading of the phone's vitals.
 * [currentMa] is positive while the battery is charging and negative while it is draining.
 * [plugged] is true while a charger is connected (also when the battery is already full).
 */
data class Sample(
    val t: Long,
    val level: Int,
    val tempC: Float,
    val voltageMv: Int,
    val currentMa: Int,
    val plugged: Boolean,
    val plugType: Int,
    val thermal: Int,
    val screenOn: Boolean,
    val cpuTempC: Float?,
    val chargeUah: Long,
    val app: String?,
    val gpuTempC: Float? = null,
) {
    /** Power into (+) or out of (−) the battery, in watts. */
    val watts: Float get() = voltageMv / 1000f * currentMa / 1000f
}

object Battery {
    /**
     * Android reports the current in µA, but some phones report mA, and the sign differs between makers.
     * Returns mA with + while charging and − while draining.
     */
    fun normalizeCurrent(raw: Int, plugged: Boolean, status: Int): Int {
        if (raw == 0 || raw == Int.MIN_VALUE || raw == Int.MAX_VALUE) return 0
        // 20 000 mA would be 20 A: no phone draws that, so such values are µA.
        var ma = if (abs(raw) >= 20_000) raw / 1000 else raw
        val charging = plugged && status == STATUS_CHARGING
        val discharging = !plugged
        if (discharging && ma > 0) ma = -ma
        if (charging && ma < 0) ma = -ma
        return ma
    }

    /** Voltage in mV (a few phones report volts). */
    fun normalizeVoltage(raw: Int): Int = if (raw in 1..99) raw * 1000 else raw

    /** Capacity the battery holds now, from the charge counter (µAh) and the level. */
    fun capacityMah(chargeUah: Long, level: Int): Int? {
        if (chargeUah <= 0 || level < 15 || level > 100) return null
        val mah = chargeUah / 1000.0 * 100.0 / level
        return if (mah in 500.0..30_000.0) mah.toInt() else null
    }

    const val STATUS_CHARGING = 2 // BatteryManager.BATTERY_STATUS_CHARGING

    fun thermalName(s: Int): String = when (s) {
        0 -> "Normal"
        1 -> "Light"
        2 -> "Moderate"
        3 -> "Severe"
        4 -> "Critical"
        5 -> "Emergency"
        6 -> "Shutdown"
        else -> "Unknown"
    }
}
