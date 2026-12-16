package com.polemarxos.phonevitals.core

import java.util.Locale

/** Values the live overlay can show. */
enum class OvItem(val key: String, val label: String, val group: String) {
    BatTemp("bt", "Temperature", ItemGroups.BATTERY),
    BatPct("bp", "Charge %", ItemGroups.BATTERY),
    Current("ma", "Current (mA)", ItemGroups.BATTERY),
    Power("w", "Power (W)", ItemGroups.BATTERY),
    ScreenOn("so", "Screen on", ItemGroups.SINCE),
    Drain("dr", "Drop per hour", ItemGroups.SINCE),
    CpuLoad("cl", "CPU load", ItemGroups.CHIPS),
    CpuTemp("ct", "CPU temp", ItemGroups.CHIPS),
    GpuTemp("gt", "GPU temp", ItemGroups.CHIPS),
    CamTemp("cam", "Camera temp", ItemGroups.CHIPS),
    Ram("ram", "RAM used", ItemGroups.MEMORY),
    Thermal("th", "Heat status", ItemGroups.OTHER),
    Clock("clk", "Time", ItemGroups.OTHER);

    companion object {
        val DEFAULT: Set<OvItem> = setOf(BatTemp, Current, Power, CpuLoad, CpuTemp, GpuTemp, CamTemp)
        fun parse(s: String?): Set<OvItem> =
            if (s == null) DEFAULT else s.split(',').mapNotNull { k -> entries.firstOrNull { it.key == k } }.toSet()
        fun join(items: Set<OvItem>): String = entries.filter { it in items }.joinToString(",") { it.key }
    }
}

/** The categories values are listed under in the overlay and widget settings. */
object ItemGroups {
    const val BATTERY = "Battery"
    const val SINCE = "Since last charge"
    const val CHIPS = "Processor and camera"
    const val MEMORY = "Memory and storage"
    const val OTHER = "Other"
    val ORDER = listOf(BATTERY, SINCE, CHIPS, MEMORY, OTHER)
}

data class OvValues(
    val batTemp: Float? = null, val batPct: Int? = null, val currentMa: Int? = null, val watts: Float? = null,
    val cpuLoad: Int? = null, val cpuTemp: Float? = null, val gpuTemp: Float? = null, val camTemp: Float? = null,
    val ramPct: Int? = null, val thermal: String? = null, val time: String? = null,
    /** Since the phone came off the charger. */
    val screenOnMin: Int? = null, val drainPerHour: Float? = null,
)

object OverlayText {
    const val LAYOUT_LINES = 0   // one line per part (Battery, CPU, GPU, …)
    const val LAYOUT_ONE_LINE = 1
    const val LAYOUT_EACH = 2    // every value on its own line

    /**
     * The overlay text. Every value is labelled ("Battery", "CPU", …), so it's clear what each number is.
     * [short] uses short labels (Bat, Cam).
     */
    fun build(items: Set<OvItem>, v: OvValues, layout: Int = LAYOUT_LINES, short: Boolean = false): String {
        fun f1(x: Float) = String.format(Locale.US, "%.1f°C", x)
        fun f0(x: Float) = String.format(Locale.US, "%.0f°C", x)
        val bat = if (short) "Bat" else "Battery"
        // Each part: its label and its values, in order
        val parts = ArrayList<Pair<String, List<String>>>()
        val b = ArrayList<String>()
        if (OvItem.BatTemp in items) v.batTemp?.let { b += f1(it) }
        if (OvItem.BatPct in items) v.batPct?.let { b += "$it%" }
        if (OvItem.Current in items) v.currentMa?.let { b += String.format(Locale.US, "%+d mA", it) }
        if (OvItem.Power in items) v.watts?.let { b += String.format(Locale.US, "%.1f W", it) }
        if (b.isNotEmpty()) parts += bat to b
        val c = ArrayList<String>()
        if (OvItem.CpuLoad in items) v.cpuLoad?.let { c += "$it%" }
        if (OvItem.CpuTemp in items) v.cpuTemp?.let { c += f0(it) }
        if (c.isNotEmpty()) parts += "CPU" to c
        if (OvItem.GpuTemp in items) v.gpuTemp?.let { parts += "GPU" to listOf(f0(it)) }
        if (OvItem.ScreenOn in items) v.screenOnMin?.let { parts += (if (short) "Scr" else "Screen on") to listOf(WidgetTiles.duration(it)) }
        if (OvItem.Drain in items) v.drainPerHour?.let { parts += (if (short) "Drop" else "Drop") to listOf(String.format(Locale.US, "%.1f%%/h", it)) }
        if (OvItem.CamTemp in items) v.camTemp?.let { parts += (if (short) "Cam" else "Camera") to listOf(f0(it)) }
        if (OvItem.Ram in items) v.ramPct?.let { parts += "RAM" to listOf("$it%") }
        if (OvItem.Thermal in items) v.thermal?.let { parts += "" to listOf(it) }
        if (OvItem.Clock in items) v.time?.let { parts += "" to listOf(it) }
        if (parts.isEmpty()) return "PhoneVitals"
        fun line(label: String, vals: List<String>) = (if (label.isEmpty()) "" else "$label ") + vals.joinToString("  ")
        return when (layout) {
            LAYOUT_ONE_LINE -> parts.joinToString("   ") { line(it.first, it.second) }
            LAYOUT_EACH -> parts.flatMap { (l, vals) -> vals.map { line(l, listOf(it)) } }.joinToString("\n")
            else -> parts.joinToString("\n") { line(it.first, it.second) }
        }
    }

    /** Colours offered for the text and the background (ARGB, opaque). */
    val TEXT_COLORS = listOf(0xFFFFFFFF, 0xFFCFD8DC, 0xFFFFD54F, 0xFF69F0AE, 0xFF4DD0E1, 0xFFFFAB40, 0xFFF48FB1, 0xFF000000).map { it.toInt() }
    val BG_COLORS = listOf(0xFF101521, 0xFF000000, 0xFF37474F, 0xFF0D2A4A, 0xFF3B1F5C, 0xFF123B2A, 0xFFFFFFFF).map { it.toInt() }

    /** Background colour with opacity [alphaPct] 0–100. */
    fun withAlpha(rgb: Int, alphaPct: Int): Int = ((alphaPct.coerceIn(0, 100) * 255 / 100) shl 24) or (rgb and 0xFFFFFF)
}
