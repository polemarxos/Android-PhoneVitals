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
    Voltage("v", "Voltage", "Voltage"),
    TimeLeft("tl", "Time left", "Time left");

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
        WTheme(2, "AMOLED", 0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFF22C55E.toInt(), 100),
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
    /** RAM and storage as [MEM_PCT] percent used, [MEM_USED] GB/MB used or [MEM_FREE] GB/MB free. */
    val mem: Int = MEM_PCT,
    /** The phone's total RAM / storage in the tile title ("RAM · 12 GB"). */
    val memTotal: Boolean = false,
    /** A small icon before each tile title. */
    val icons: Boolean = true,
    /** What a tap does: [TAP_OPEN], [TAP_REFRESH], [TAP_OVERLAY] or [TAP_SETTINGS]. */
    val tap: Int = TAP_OPEN,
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
        "mem" to mem, "memTotal" to memTotal, "icons" to icons, "tap" to tap,
    ).joinToString(";") { "${it.first}=${it.second}" }

    companion object {
        const val MEM_PCT = 0
        const val MEM_USED = 1
        const val MEM_FREE = 2
        const val TAP_OPEN = 0
        const val TAP_REFRESH = 1
        const val TAP_OVERLAY = 2
        const val TAP_SETTINGS = 3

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
                    mem = i("mem", MEM_PCT).coerceIn(0, 2), memTotal = b("memTotal", false),
                    icons = b("icons", true), tap = i("tap", TAP_OPEN).coerceIn(0, 3),
                )
            } catch (_: Exception) { WStyle() }
        }
    }
}

data class WValues(
    val batTemp: Float? = null, val batPct: Int? = null, val charging: Boolean = false, val currentMa: Int? = null,
    val watts: Float? = null, val voltageMv: Int? = null, val cpuTemp: Float? = null, val gpuTemp: Float? = null,
    val camTemp: Float? = null,
    /** RAM and storage in bytes (used, total). */
    val ramUsed: Long? = null, val ramTotal: Long? = null, val stUsed: Long? = null, val stTotal: Long? = null,
    /** Minutes until empty (at the recent drain) or, while charging, until full. */
    val minutesLeft: Int? = null,
) {
    val ramPct: Int? get() = pct(ramUsed, ramTotal)
    val storagePct: Int? get() = pct(stUsed, stTotal)
    private fun pct(u: Long?, t: Long?) = if (u != null && t != null && t > 0) (u * 100 / t).toInt() else null
}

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

    /** "640 MB", "7.4 GB", "212 GB", "1.2 TB". */
    fun bytes(b: Long, binary: Boolean): String {
        val k = if (binary) 1024.0 else 1000.0
        val g = b / (k * k * k)
        return when {
            g >= 1000 -> String.format(Locale.US, "%.1f TB", g / k)
            g >= 100 -> String.format(Locale.US, "%.0f GB", g)
            g >= 1 -> String.format(Locale.US, "%.1f GB", g)
            else -> String.format(Locale.US, "%.0f MB", b / (k * k))
        }
    }

    /** The size the phone is sold with: Android reports a bit less (part is reserved by the system). */
    fun nominal(total: Long, binary: Boolean): String {
        val k = if (binary) 1024.0 else 1000.0
        val g = total / (k * k * k)
        val sizes = if (binary) listOf(1, 2, 3, 4, 6, 8, 10, 12, 16, 18, 20, 24, 32, 48, 64) else listOf(8, 16, 32, 64, 128, 256, 512, 1024, 2048, 4096)
        val n = sizes.firstOrNull { it >= g } ?: kotlin.math.ceil(g).toInt()
        return if (n >= 1024) "${n / 1024} TB" else "$n GB"
    }

    private fun mem(title: String, used: Long?, total: Long?, pct: Int?, st: WStyle, binary: Boolean): WTile? {
        if (pct == null || used == null || total == null) return null
        val name = if (st.mem == WStyle.MEM_FREE) "$title free" else title
        val t = if (st.memTotal) "$name · ${nominal(total, binary)}" else name
        val value = when (st.mem) {
            WStyle.MEM_USED -> bytes(used, binary)
            WStyle.MEM_FREE -> bytes(total - used, binary)
            else -> "$pct%"
        }
        // The bar always shows how full it is
        return WTile(t, value, pct = pct)
    }

    fun tiles(items: List<WItem>, v: WValues, hotC: Int, st: WStyle = WStyle()): List<WTile> = items.mapNotNull { item ->
        when (item) {
            WItem.BatTemp -> v.batTemp?.let { WTile(item.title, String.format(Locale.US, "%.1f°", it), warn = lvl(it, hotC - 4f, hotC.toFloat())) }
            WItem.BatPct -> v.batPct?.let { WTile(item.title, if (v.charging) "$it%⚡" else "$it%", pct = it) }
            WItem.Power -> v.watts?.let { WTile(item.title, String.format(Locale.US, "%.1f W", kotlin.math.abs(it))) }
            WItem.Current -> v.currentMa?.let { WTile(item.title, String.format(Locale.US, "%+d mA", it)) }
            WItem.Voltage -> v.voltageMv?.let { WTile(item.title, String.format(Locale.US, "%.2f V", it / 1000f)) }
            WItem.CpuTemp -> v.cpuTemp?.let { WTile(item.title, String.format(Locale.US, "%.0f°", it), warn = lvl(it, 65f, 80f)) }
            WItem.GpuTemp -> v.gpuTemp?.let { WTile(item.title, String.format(Locale.US, "%.0f°", it), warn = lvl(it, 65f, 80f)) }
            WItem.CamTemp -> v.camTemp?.let { WTile(item.title, String.format(Locale.US, "%.0f°", it), warn = lvl(it, 45f, 50f)) }
            WItem.Ram -> mem(item.title, v.ramUsed, v.ramTotal, v.ramPct, st, binary = true)
            WItem.Storage -> mem(item.title, v.stUsed, v.stTotal, v.storagePct, st, binary = false)
            WItem.TimeLeft -> v.minutesLeft?.let { WTile(if (v.charging) "Full in" else item.title, duration(it)) }
        }
    }

    /** "40 m", "5 h 20 m", "2 d 4 h". */
    fun duration(min: Int): String = when {
        min < 60 -> "$min m"
        min < 48 * 60 -> if (min % 60 == 0) "${min / 60} h" else "${min / 60} h ${min % 60} m"
        else -> "${min / 1440} d ${(min % 1440) / 60} h"
    }

    /** Units and letters ("GB", "%", "h") are drawn smaller than the numbers. */
    fun isSmall(c: Char) = !(c.isDigit() || c == '.' || c == ',' || c == '-' || c == '+' || c == '°')

    /** "5 h 20 m" → runs of big ("5", "20") and small (" h ", " m") text. */
    fun runs(value: String): List<Pair<String, Boolean>> {
        val out = ArrayList<Pair<String, Boolean>>()
        for (c in value) {
            val sm = isSmall(c)
            if (out.isNotEmpty() && out.last().second == sm) out[out.size - 1] = (out.last().first + c) to sm else out += c.toString() to sm
        }
        return out
    }
    const val UNIT_SCALE = 0.62f

    /** Rough width of text in em (Roboto Medium). */
    fun ems(s: String): Float = s.sumOf { c ->
        when {
            c.isDigit() -> 0.57; c == '.' || c == ',' -> 0.27; c == '-' || c == '+' -> 0.55; c == '°' -> 0.40; c == '%' -> 0.86
            c == ' ' -> 0.25; c == '⚡' -> 0.95; c == '·' -> 0.27; c.isUpperCase() -> 0.68; else -> 0.54
        }
    }.toFloat()

    private fun valueEms(v: String): Float = runs(v).sumOf { (t, sm) -> (ems(t) * if (sm) UNIT_SCALE else 1f).toDouble() }.toFloat()

    /**
     * One text size for every value of a widget (dp), the largest at which the longest one fits its tile, so nothing is
     * cut and all numbers look the same. [tileW]/[tileH] are the space inside a tile for the value.
     */
    fun valueSize(tiles: List<WTile>, tileW: Float, tileH: Float, maxDp: Float): Float {
        val byWidth = tiles.minOfOrNull { tileW / (valueEms(it.value) * 1.06f) } ?: maxDp
        return minOf(maxDp, byWidth, tileH * 0.92f).coerceAtLeast(9f)
    }

    /** One size for every tile title (dp), at most 11. */
    fun titleSize(tiles: List<WTile>, tileW: Float, icons: Boolean = false): Float {
        val w = tileW - if (icons) ICON_ROOM else 0f
        return minOf(11f, tiles.minOfOrNull { w / (ems(it.title) * 1.05f) } ?: 11f).coerceAtLeast(7.5f)
    }
    /**
     * Makes every title fit at a readable size (at least 9 dp): first drops the totals ("RAM · 12 GB" → "RAM"),
     * then the icons. Returns the tiles, whether icons are shown and the title size.
     */
    fun fitTitles(tiles: List<WTile>, tileW: Float, icons: Boolean): Triple<List<WTile>, Boolean, Float> {
        fun fits(t: List<WTile>, ic: Boolean) = titleSize(t, tileW, ic).let { it >= 9f }
        if (fits(tiles, icons)) return Triple(tiles, icons, titleSize(tiles, tileW, icons))
        val short = tiles.map { it.copy(title = it.title.substringBefore(" · ")) }
        if (fits(short, icons)) return Triple(short, icons, titleSize(short, tileW, icons))
        return Triple(short, false, titleSize(short, tileW, false))
    }

    /** Room taken by a title's icon (12 dp + 4 dp gap). */
    const val ICON_ROOM = 16f

    const val WARM = 0xFFF59E0B.toInt()
    const val HOT = 0xFFEF4444.toInt()
}

/** The space inside each tile of a widget [wDp] × [hDp] dp of [size]; matches the generated layouts. */
data class WGeometry(val tileW: Float, val tileH: Float, val valueMax: Float) {
    companion object {
        fun of(size: WSize, wDp: Float, hDp: Float, header: Boolean, rowsUsed: Int, bars: Boolean): WGeometry {
            val pad = if (size == WSize.S1) 4f else 6f
            val tilePad = if (size.cols <= 2) 8f else 6f
            val head = if (header && size.header) 20f else 0f
            val rows = rowsUsed.coerceIn(1, size.rows)
            val tileW = (wDp - 2 * pad) / size.cols - 4f - 2 * tilePad
            val tileH = (hDp - 2 * pad - head) / rows - 4f - 9f - 15f - (if (bars) 5f else 0f)
            val max = when (size) { WSize.S1 -> 34f; WSize.R2, WSize.G4, WSize.G9 -> 30f; WSize.G6 -> 28f; else -> 26f }
            return WGeometry(tileW.coerceAtLeast(20f), tileH.coerceAtLeast(10f), max)
        }
    }
}
