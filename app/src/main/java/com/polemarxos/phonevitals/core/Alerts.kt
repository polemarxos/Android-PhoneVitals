package com.polemarxos.phonevitals.core

enum class AlertKind { Hot, ChargingHot, ChargeTarget }

data class AlertConfig(
    val hot: Boolean, val hotC: Float,
    val chargingHot: Boolean, val chargingHotC: Float,
    val target: Boolean, val targetPct: Int,
)

/**
 * Decides when to warn. Each warning fires once and only again after the value has gone back down
 * (2 °C below the limit, or the charger was unplugged), and never more than once in 30 minutes.
 */
class AlertLogic {
    private var hotArmed = true
    private var chargingHotArmed = true
    private var targetArmed = true
    private val lastAt = HashMap<AlertKind, Long>()

    fun check(s: Sample, c: AlertConfig): List<AlertKind> {
        val out = ArrayList<AlertKind>()
        fun fire(k: AlertKind) {
            val last = lastAt[k]
            if (last == null || s.t - last >= COOLDOWN_MS || s.t < last) { lastAt[k] = s.t; out += k }
        }
        if (s.tempC >= c.hotC) { if (c.hot && hotArmed) { hotArmed = false; fire(AlertKind.Hot) } }
        else if (s.tempC <= c.hotC - 2) hotArmed = true

        if (s.plugged && s.tempC >= c.chargingHotC) { if (c.chargingHot && chargingHotArmed) { chargingHotArmed = false; fire(AlertKind.ChargingHot) } }
        else if (!s.plugged || s.tempC <= c.chargingHotC - 2) chargingHotArmed = true

        if (!s.plugged) targetArmed = true
        else if (s.level >= c.targetPct && c.target && targetArmed) { targetArmed = false; fire(AlertKind.ChargeTarget) }
        return out
    }

    companion object { const val COOLDOWN_MS = 30 * 60_000L }
}
