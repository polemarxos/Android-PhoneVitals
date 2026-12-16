package com.polemarxos.phonevitals

import com.polemarxos.phonevitals.core.WItem
import com.polemarxos.phonevitals.core.WStyle
import com.polemarxos.phonevitals.core.WThemes
import com.polemarxos.phonevitals.core.WValues
import com.polemarxos.phonevitals.core.WidgetTiles
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetModelTest {
    private val v = WValues(batTemp = 41f, batPct = 76, charging = true, currentMa = 1200, watts = 4.7f, cpuTemp = 82f, gpuTemp = 50f, ramUsed = 61, ramTotal = 100)

    @Test fun tilesInPickedOrderSkippingMissing() {
        val t = WidgetTiles.tiles(listOf(WItem.CpuTemp, WItem.CamTemp, WItem.BatPct, WItem.BatTemp, WItem.Ram), v, hotC = 42)
        assertEquals(listOf("CPU", "Charge", "Battery", "RAM"), t.map { it.title })
        assertEquals(listOf("82°", "76%⚡", "41.0°", "61%"), t.map { it.value })
        assertEquals(listOf(2, 0, 1, 0), t.map { it.warn })
        assertEquals(76, t[1].pct)
    }

    @Test fun memoryAsBytesAndSizesFit() {
        val m = WValues(ramUsed = 7_945_000_000L, ramTotal = 11_811_160_064L, stUsed = 108_000_000_000L, stTotal = 490_000_000_000L)
        val used = WStyle(mem = WStyle.MEM_USED, memTotal = true)
        val t = WidgetTiles.tiles(listOf(WItem.Ram, WItem.Storage), m, 42, used)
        assertEquals(listOf("RAM · 12 GB", "Storage · 512 GB"), t.map { it.title })
        assertEquals(listOf("7.4 GB", "108 GB"), t.map { it.value })
        assertEquals(listOf(67, 22), t.map { it.pct })
        val free = WidgetTiles.tiles(listOf(WItem.Ram), m, 42, WStyle(mem = WStyle.MEM_FREE))
        assertEquals("RAM free" to "3.6 GB", free[0].title to free[0].value)
        assertEquals("640 MB", WidgetTiles.bytes(640L * 1024 * 1024, true))
        assertEquals(listOf("7.4" to false, " GB" to true), WidgetTiles.runs("7.4 GB"))
        assertEquals(listOf("24.6°" to false), WidgetTiles.runs("24.6°"))
        assertEquals(listOf("5" to false, " h " to true, "20" to false, " m" to true), WidgetTiles.runs("5 h 20 m"))
        assertEquals(listOf("40 m", "5 h 20 m", "3 h", "2 d 4 h"), listOf(40, 320, 180, 3120).map { WidgetTiles.duration(it) })
        val since = WidgetTiles.tiles(listOf(WItem.ScreenOn, WItem.Drain), WValues(screenOnMin = 206, drainPerHour = 4.25f), 42)
        assertEquals(listOf("Screen on" to "3 h 26 m", "Drop" to "4.3%/h"), since.map { it.title to it.value })
        val more = WidgetTiles.tiles(listOf(WItem.Health, WItem.ChargeSpeed, WItem.Network, WItem.SleepToday, WItem.CpuClock),
            WValues(healthPct = 76, charging = true, watts = 18.24f, netDown = 1_400_000, netUp = 12_000, sleepTodayMin = 130, cpuGhz = 2.35f), 42)
        assertEquals(listOf("76%", "18.2 W", "↓1.4M ↑12K", "2 h 10 m", "2.35 GHz"), more.map { it.value })
        assertEquals(1, more[0].warn)
        assertEquals("hl", more[0].key)
        assertEquals(listOf("wear", "monitor", "system", "usage", "monitor"), more.map { com.polemarxos.phonevitals.core.TileTarget.of(it.key) })
        assertEquals(WStyle.TAP_TILE, WStyle().tap)
        val tl = WidgetTiles.tiles(listOf(WItem.TimeLeft), WValues(minutesLeft = 95, charging = true), 42)
        assertEquals("Full in" to "1 h 35 m", tl[0].title to tl[0].value)
        // One size for all values: the longest decides, and it fits the tile
        val tiles = listOf(com.polemarxos.phonevitals.core.WTile("Battery", "24.6°"), com.polemarxos.phonevitals.core.WTile("CPU", "27°"))
        val size = WidgetTiles.valueSize(tiles, 46f, 60f, 30f)
        assert(size * WidgetTiles.ems("24.6°") <= 46f) { "too big: $size" }
        assert(size > 15f) { "too small: $size" }
        val long = listOf(com.polemarxos.phonevitals.core.WTile("RAM free · 12 GB", "3.9 GB"), com.polemarxos.phonevitals.core.WTile("CPU", "37°"))
        val (fit, icons, ts) = WidgetTiles.fitTitles(long, 60f, true)
        assertEquals(listOf("RAM free", "CPU"), fit.map { it.title })
        assert(ts >= 9f && icons)
        assertEquals("RAM free · 12 GB", WidgetTiles.fitTitles(long, 140f, true).first[0].title)
        assertEquals(11f, WidgetTiles.titleSize(listOf(com.polemarxos.phonevitals.core.WTile("Storage", "1")), 46f))
    }

    @Test fun styleJsonRoundTripAndThemes() {
        val s = WStyle(theme = 0, items = listOf(WItem.Storage, WItem.BatTemp), bg = 0xFF123456.toInt(), alpha = 40, rounded = false, header = false, bars = false, mem = WStyle.MEM_FREE, memTotal = true, icons = false, tap = WStyle.TAP_OVERLAY, cols = 2)
        assertEquals(s, WStyle.fromJson(s.toJson()))
        assertEquals(WStyle(), WStyle.fromJson("not json"))
        val light = WStyle().withTheme(WThemes.byId(3)!!)
        assertEquals(0xFFFFFFFF.toInt(), light.resolved().bg)
        assertEquals(94, light.alpha)
        assertEquals(30, light.copy(alpha = 30).resolved().alpha) // opacity stays the user's
        assertEquals(0x66123456, s.bgArgb())
    }

    @Test fun gridShowsEverySelection() {
        val six = listOf("Battery" to "24.6°", "CPU" to "27°", "GPU" to "26°", "RAM" to "62%", "Storage" to "21%", "Camera" to "31°")
            .map { com.polemarxos.phonevitals.core.WTile(it.first, it.second) }
        // A 3 × 3-cell widget (about 198 × 290 dp): all six, in tall-enough tiles with icons
        val g = com.polemarxos.phonevitals.core.WLayout.choose(six, 198f, 290f, WStyle(header = false))
        assertEquals(6, g.tiles.size)
        assert(g.slots >= 6 && (g.rows - 1) * g.cols < 6)
        assert(g.icons) { "icons should fit: $g" }
        assert(g.valueDp >= 20f) { "values too small: $g" }
        // A 1 × 1 widget can't show six readable values: it shows the first ones
        val small = com.polemarxos.phonevitals.core.WLayout.choose(six, 78f, 92f, WStyle())
        assert(small.tiles.size in 1..4 && small.valueDp >= 14f) { "$small" }
        // A small 2 × 2 widget with six values: the numbers shrink so they fit above their bars
        val g4 = com.polemarxos.phonevitals.core.WLayout.choose(six.map { it.copy(pct = 50) }, 156f, 184f, WStyle(header = false))
        val geo = com.polemarxos.phonevitals.core.WGeometry.of(g4.cols, g4.rows, 156f, 184f, false, true)
        assert(g4.valueDp * WidgetTiles.LINE <= geo.tileH + 0.01f) { "too tall: $g4 in $geo" }
        // The user's choice of columns is kept
        val three = com.polemarxos.phonevitals.core.WLayout.choose(six, 198f, 290f, WStyle(header = false, cols = 3))
        assertEquals(3 to 2, three.cols to three.rows)
        // A wide 4 × 1 widget puts them in one or two rows
        val wide = com.polemarxos.phonevitals.core.WLayout.choose(six.take(4), 312f, 92f, WStyle())
        assertEquals(4 to 1, wide.cols to wide.rows)
    }
}
