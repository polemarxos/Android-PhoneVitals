package com.polemarxos.phonevitals.core

import java.util.Locale

/** Values the live overlay can show. */
enum class OvItem(val key: String, val label: String, val group: String) {
    BatTemp("bt", "Temperature", ItemGroups.BATTERY),
    BatPct("bp", "Charge %", ItemGroups.BATTERY),
    Current("ma", "Current (mA)", ItemGroups.BATTERY),
    Power("w", "Power (W)", ItemGroups.BATTERY),
    ChargeSpeed("cs", "Charging speed", ItemGroups.BATTERY),
    Health("hl", "Health %", ItemGroups.BATTERY),
    SinceTime("sc", "Time since charge", ItemGroups.SINCE),
    ScreenOn("so", "Screen on", ItemGroups.SINCE),
    SleepC("dsc", "Deep sleep", ItemGroups.SINCE),
    Drain("dr", "Drop per hour", ItemGroups.SINCE),
    MaxBatC("mbc", "Max battery temp", ItemGroups.SINCE),
    MaxCpuC("mcc", "Max CPU temp", ItemGroups.SINCE),
    ScreenToday("sot", "Screen on", ItemGroups.TODAY),
    SleepToday("dst", "Deep sleep", ItemGroups.TODAY),
    MaxBatT("mbt", "Max battery temp", ItemGroups.TODAY),
    MaxCpuT("mct", "Max CPU temp", ItemGroups.TODAY),
    CpuLoad("cl", "CPU load", ItemGroups.CHIPS),
    CpuClock("ghz", "CPU clock (GHz)", ItemGroups.CHIPS),
    CpuTemp("ct", "CPU temp", ItemGroups.CHIPS),
    GpuTemp("gt", "GPU temp", ItemGroups.CHIPS),
    CamTemp("cam", "Camera temp", ItemGroups.CHIPS),
    Ram("ram", "RAM used", ItemGroups.MEMORY),
    Network("net", "Network speed", ItemGroups.OTHER),
    Uptime("up", "Uptime", ItemGroups.OTHER),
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
    const val TODAY = "Today"
    const val CHIPS = "Processor and camera"
    const val MEMORY = "Memory and storage"
    const val OTHER = "Phone"
    val ORDER = listOf(BATTERY, SINCE, TODAY, CHIPS, MEMORY, OTHER)
}

data class OvValues(
    val batTemp: Float? = null, val batPct: Int? = null, val currentMa: Int? = null, val watts: Float? = null,
    val cpuLoad: Int? = null, val cpuTemp: Float? = null, val gpuTemp: Float? = null, val camTemp: Float? = null,
    val ramPct: Int? = null, val thermal: String? = null, val time: String? = null,
    /** Since the phone came off the charger. */
    val screenOnMin: Int? = null, val drainPerHour: Float? = null,
    val sinceMin: Int? = null, val sleepMin: Int? = null, val maxBat: Float? = null, val maxCpu: Float? = null,
    /** Today. */
    val screenTodayMin: Int? = null, val sleepTodayMin: Int? = null, val maxBatToday: Float? = null, val maxCpuToday: Float? = null,
    /** Battery health %, charging speed (W and %/h, only while charging). */
    val healthPct: Int? = null, val chargeW: Float? = null, val chargePctH: Float? = null,
    val cpuGhz: Float? = null, val uptimeMin: Int? = null, val netDown: Long? = null, val netUp: Long? = null,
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
        fun dur(m: Int) = WidgetTiles.duration(m)
        if (OvItem.ChargeSpeed in items) v.chargeW?.let { w ->
            parts += (if (short) "Chg" else "Charging") to listOfNotNull(String.format(Locale.US, "%.1f W", w), v.chargePctH?.let { String.format(Locale.US, "+%.0f%%/h", it) }) }
        if (OvItem.Health in items) v.healthPct?.let { parts += "Health" to listOf("$it%") }
        // Since last charge, in one labelled line
        val sc = ArrayList<String>()
        if (OvItem.SinceTime in items) v.sinceMin?.let { sc += dur(it) }
        if (OvItem.ScreenOn in items) v.screenOnMin?.let { sc += "screen ${dur(it)}" }
        if (OvItem.SleepC in items) v.sleepMin?.let { sc += "sleep ${dur(it)}" }
        if (OvItem.Drain in items) v.drainPerHour?.let { sc += String.format(Locale.US, "−%.1f%%/h", it) }
        if (OvItem.MaxBatC in items) v.maxBat?.let { sc += "max bat ${f1(it)}" }
        if (OvItem.MaxCpuC in items) v.maxCpu?.let { sc += "max CPU ${f0(it)}" }
        if (sc.isNotEmpty()) parts += (if (short) "Since" else "Since charge") to sc
        val td = ArrayList<String>()
        if (OvItem.ScreenToday in items) v.screenTodayMin?.let { td += "screen ${dur(it)}" }
        if (OvItem.SleepToday in items) v.sleepTodayMin?.let { td += "sleep ${dur(it)}" }
        if (OvItem.MaxBatT in items) v.maxBatToday?.let { td += "max bat ${f1(it)}" }
        if (OvItem.MaxCpuT in items) v.maxCpuToday?.let { td += "max CPU ${f0(it)}" }
        if (td.isNotEmpty()) parts += "Today" to td
        if (OvItem.CpuClock in items) v.cpuGhz?.let { parts += (if (short) "Clk" else "CPU clock") to listOf(String.format(Locale.US, "%.2f GHz", it)) }
        if (OvItem.CamTemp in items) v.camTemp?.let { parts += (if (short) "Cam" else "Camera") to listOf(f0(it)) }
        if (OvItem.Ram in items) v.ramPct?.let { parts += "RAM" to listOf("$it%") }
        if (OvItem.Network in items && v.netDown != null && v.netUp != null) parts += (if (short) "Net" else "Network") to listOf("↓" + speed(v.netDown), "↑" + speed(v.netUp))
        if (OvItem.Uptime in items) v.uptimeMin?.let { parts += (if (short) "Up" else "Uptime") to listOf(dur(it)) }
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

    /** "850 B/s", "12 KB/s", "1.4 MB/s". */
    fun speed(bps: Long): String = when {
        bps >= 1_000_000 -> String.format(Locale.US, "%.1f MB/s", bps / 1_000_000.0)
        bps >= 1_000 -> String.format(Locale.US, "%.0f KB/s", bps / 1_000.0)
        else -> "$bps B/s"
    }

    /** Colours offered for the text and the background (ARGB, opaque). */
    val TEXT_COLORS = listOf(0xFFFFFFFF, 0xFFCFD8DC, 0xFFFFD54F, 0xFF69F0AE, 0xFF4DD0E1, 0xFFFFAB40, 0xFFF48FB1, 0xFF000000).map { it.toInt() }
    val BG_COLORS = listOf(0xFF101521, 0xFF000000, 0xFF37474F, 0xFF0D2A4A, 0xFF3B1F5C, 0xFF123B2A, 0xFFFFFFFF).map { it.toInt() }

    /** Background colour with opacity [alphaPct] 0–100. */
    fun withAlpha(rgb: Int, alphaPct: Int): Int = ((alphaPct.coerceIn(0, 100) * 255 / 100) shl 24) or (rgb and 0xFFFFFF)
}
