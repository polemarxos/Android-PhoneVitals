package com.polemarxos.phonevitals.core

import java.util.Locale

/** Values a home-screen widget tile can show. */
enum class WItem(val key: String, val label: String, val title: String) {
    BatTemp("bt", "Battery temp", "Battery"),
    BatPct("bp", "Battery %", "Charge"),
    Power("w", "Power", "Power"),
    Current("ma", "Current", "Current"),
    CpuTemp("ct", "CPU temp", "CPU"),
    GpuTemp("gt", "GPU temp", "GPU"),
    CamTemp("cam", "Camera temp", "Camera"),
    Ram("ram", "RAM used", "RAM"),
    Storage("st", "Storage used", "Storage"),
    Voltage("v", "Voltage", "Voltage");

    companion object {
        val DEFAULT = listOf(BatTemp, BatPct, CpuTemp, GpuTemp, Power, Current, Ram, Storage)
        fun byKey(k: String) = entries.firstOrNull { it.key == k }
    }
}

/** A ready-made look. [id] 0 is Custom (the user's own colours). */
data class WTheme(val id: Int, val name: String, val bg: Int, val text: Int, val accent: Int, val alpha: Int)

object WThemes {
    val ALL = listOf(
        WTheme(1, "Dark glass", 0xFF101521.toInt(), 0xFFF1F5F9.toInt(), 0xFF22C55E.toInt(), 82),
        WTheme(2, "AMOLED black", 0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFF22C55E.toInt(), 100),
        WTheme(3, "Light", 0xFFFFFFFF.toInt(), 0xFF0F172A.toInt(), 0xFF2563EB.toInt(), 94),
        WTheme(4, "Neon", 0xFF070B16.toInt(), 0xFFE0F2FE.toInt(), 0xFF22D3EE.toInt(), 88),
        WTheme(5, "Sunset", 0xFF2A1430.toInt(), 0xFFFFF1E6.toInt(), 0xFFFB923C.toInt(), 90),
        WTheme(6, "See-through", 0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFF4ADE80.toInt(), 25),
    )
    fun byId(id: Int) = ALL.firstOrNull { it.id == id }
    val TEXT = listOf(0xFFFFFFFF, 0xFFE2E8F0, 0xFF0F172A, 0xFFFFD54F, 0xFF69F0AE, 0xFF7DD3FC, 0xFFF9A8D4).map { it.toInt() }
    val BG = listOf(0xFF101521, 0xFF000000, 0xFFFFFFFF, 0xFF1E293B, 0xFF0D2A4A, 0xFF3B1F5C, 0xFF123B2A, 0xFF7F1D1D).map { it.toInt() }
    val ACCENT = listOf(0xFF22C55E, 0xFF2563EB, 0xFF22D3EE, 0xFFA855F7, 0xFFFB923C, 0xFFF43F5E, 0xFFEAB308).map { it.toInt() }
}

/** How one widget looks and what it shows. */
data class WStyle(
    val theme: Int = 1,
    val items: List<WItem> = WItem.DEFAULT,
    val bg: Int = 0xFF101521.toInt(),
    val text: Int = 0xFFF1F5F9.toInt(),
    val accent: Int = 0xFF22C55E.toInt(),
    /** Background opacity, 0–100 %. */
    val alpha: Int = 82,
    val rounded: Boolean = true,
    /** Title row with the app name, charging state and update time (on the bigger sizes). */
    val header: Boolean = true,
    /** Values turn yellow/red when hot. */
    val warn: Boolean = true,
    /** Small bars under %, RAM and storage. */
    val bars: Boolean = true,
) {
    /** Colours actually used: the theme's, or the user's own with Custom. The opacity is always the user's. */
    fun resolved(): WStyle = WThemes.byId(theme)?.let { copy(bg = it.bg, text = it.text, accent = it.accent) } ?: this

    /** Switches to a theme, with its usual opacity. */
    fun withTheme(t: WTheme): WStyle = copy(theme = t.id, bg = t.bg, text = t.text, accent = t.accent, alpha = t.alpha)

    fun bgArgb(): Int = ((alpha.coerceIn(0, 100) * 255 / 100) shl 24) or (bg and 0xFFFFFF)
    /** Secondary text: the text colour at 65%. */
    fun dimText(): Int = (0xA6 shl 24) or (text and 0xFFFFFF)

    /** Saved as "key=value;…" (plain, so it also works in unit tests without Android). */
    fun toJson(): String = listOf(
        "theme" to theme, "items" to items.joinToString(",") { it.key }, "bg" to bg, "text" to text, "accent" to accent,
        "alpha" to alpha, "rounded" to rounded, "header" to header, "warn" to warn, "bars" to bars,
    ).joinToString(";") { "${it.first}=${it.second}" }

    companion object {
        fun fromJson(s: String?): WStyle {
            if (s.isNullOrBlank() || '=' !in s) return WStyle()
            return try {
                val m = s.split(';').mapNotNull { kv -> kv.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
                val d = WStyle()
                fun i(k: String, def: Int) = m[k]?.toIntOrNull() ?: def
                fun b(k: String, def: Boolean) = m[k]?.toBooleanStrictOrNull() ?: def
                WStyle(
                    theme = i("theme", d.theme),
                    items = m["items"]?.let { v -> v.split(',').mapNotNull { WItem.byKey(it) }.distinct() } ?: d.items,
                    bg = i("bg", d.bg), text = i("text", d.text), accent = i("accent", d.accent), alpha = i("alpha", d.alpha),
                    rounded = b("rounded", true), header = b("header", true), warn = b("warn", true), bars = b("bars", true),
                )
            } catch (_: Exception) { WStyle() }
        }
    }
}

data class WValues(
    val batTemp: Float? = null, val batPct: Int? = null, val charging: Boolean = false, val currentMa: Int? = null,
    val watts: Float? = null, val voltageMv: Int? = null, val cpuTemp: Float? = null, val gpuTemp: Float? = null,
    val camTemp: Float? = null, val ramPct: Int? = null, val ramText: String? = null, val storagePct: Int? = null, val storageText: String? = null,
)

/** One tile: a small title, a big value, an optional bar (0–100) and a warning level (0 ok, 1 warm, 2 hot). */
data class WTile(val title: String, val value: String, val pct: Int? = null, val warn: Int = 0)

/** The widget sizes, from 1 × 1 to 4 × 3 cells; each has a layout with room for [slots] tiles. */
enum class WSize(val label: String, val cols: Int, val rows: Int, val header: Boolean, val minWdp: Float, val minHdp: Float) {
    S1("1 × 1", 1, 1, false, 40f, 40f),
    R2("2 × 1", 2, 1, false, 100f, 40f),
    R4("4 × 1", 4, 1, false, 220f, 40f),
    G4("2 × 2", 2, 2, true, 100f, 100f),
    G6("3 × 2", 3, 2, true, 170f, 100f),
    G8("4 × 2", 4, 2, true, 230f, 100f),
    G9("3 × 3", 3, 3, true, 170f, 170f),
    G12("4 × 3", 4, 3, true, 230f, 170f);

    val slots get() = cols * rows

    companion object {
        /** The biggest layout that fits a widget of this size (dp). */
        fun fit(wDp: Float, hDp: Float): WSize = entries.filter { it.minWdp <= wDp && it.minHdp <= hDp }.maxByOrNull { it.minWdp * it.minHdp } ?: S1
    }
}

object WidgetTiles {
    private fun lvl(t: Float, warm: Float, hot: Float) = when { t >= hot -> 2; t >= warm -> 1; else -> 0 }

    fun tiles(items: List<WItem>, v: WValues, hotC: Int, short: Boolean = false): List<WTile> = items.mapNotNull { item ->
        when (item) {
            WItem.BatTemp -> v.batTemp?.let { WTile(item.title, String.format(Locale.US, "%.1f°", it), warn = lvl(it, hotC - 4f, hotC.toFloat())) }
            WItem.BatPct -> v.batPct?.let { WTile(if (v.charging) "Charging" else item.title, "$it%", pct = it) }
            WItem.Power -> v.watts?.let { WTile(item.title, String.format(Locale.US, "%.1f W", kotlin.math.abs(it))) }
            WItem.Current -> v.currentMa?.let { WTile(item.title, String.format(Locale.US, "%+d mA", it)) }
            WItem.Voltage -> v.voltageMv?.let { WTile(item.title, String.format(Locale.US, "%.2f V", it / 1000f)) }
            WItem.CpuTemp -> v.cpuTemp?.let { WTile(item.title, String.format(Locale.US, "%.0f°", it), warn = lvl(it, 65f, 80f)) }
            WItem.GpuTemp -> v.gpuTemp?.let { WTile(item.title, String.format(Locale.US, "%.0f°", it), warn = lvl(it, 65f, 80f)) }
            WItem.CamTemp -> v.camTemp?.let { WTile(item.title, String.format(Locale.US, "%.0f°", it), warn = lvl(it, 45f, 50f)) }
            WItem.Ram -> v.ramPct?.let { WTile(item.title, if (short || v.ramText == null) "$it%" else v.ramText, pct = it) }
            WItem.Storage -> v.storagePct?.let { WTile(item.title, if (short || v.storageText == null) "$it%" else v.storageText, pct = it) }
        }
    }

    const val WARM = 0xFFF59E0B.toInt()
    const val HOT = 0xFFEF4444.toInt()
}
