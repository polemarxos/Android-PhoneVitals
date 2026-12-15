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
    fun normalizeCurrent(raw: Int, plugged: Boolean, status: Int, unit: CurrentUnit = CurrentUnit.MicroAmps): Int {
        if (raw == 0 || raw == Int.MIN_VALUE || raw == Int.MAX_VALUE) return 0
        var ma = if (unit == CurrentUnit.MilliAmps) raw else raw / 1000
        val charging = plugged && status == STATUS_CHARGING
        val discharging = !plugged
        if (discharging && ma > 0) ma = -ma
        if (charging && ma < 0) ma = -ma
        return ma
    }

    enum class CurrentUnit { MicroAmps, MilliAmps }

    /**
     * The unit this phone reports the current in, learned from a raw reading: values of 20 000 and more can only be µA
     * (20 A is impossible), values under 1 000 can only be mA (under 1 mA is impossible while the phone is awake).
     * Null when a value doesn't tell (Android's documented unit, µA, is used then).
     */
    fun detectUnit(raw: Int): CurrentUnit? = when {
        raw == 0 || raw == Int.MIN_VALUE || raw == Int.MAX_VALUE -> null
        abs(raw) >= 20_000 -> CurrentUnit.MicroAmps
        abs(raw) < 1_000 -> CurrentUnit.MilliAmps
        else -> null
    }

    /** Voltage in mV (a few phones report volts). */
    fun normalizeVoltage(raw: Int): Int = if (raw in 1..99) raw * 1000 else raw

    /**
     * Capacity the battery holds now, from the charge counter (µAh) and the level.
     * Some phones report the counter in other units (mAh, 10 µAh …): with a known [designMah] the power of ten that
     * gives 50–130% of it is used, without one only phone-like values (1 500–15 000 mAh) count. Readings near empty
     * or full are left out because the level is least exact there.
     */
    fun capacityMah(chargeUah: Long, level: Int, designMah: Int? = null): Int? {
        if (chargeUah <= 0 || level < 20 || level > 95) return null
        val base = chargeUah / 1000.0 * 100.0 / level
        val scales = doubleArrayOf(1.0, 10.0, 0.1, 1000.0, 0.001, 100.0, 0.01)
        if (designMah != null && designMah > 0) {
            for (k in scales) { val v = base * k; if (v in designMah * 0.5..designMah * 1.3) return v.toInt() }
            return null
        }
        for (k in scales) { val v = base * k; if (v in 1_500.0..15_000.0) return v.toInt() }
        return null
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
