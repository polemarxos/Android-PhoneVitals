package com.polemarxos.phonevitals

import com.polemarxos.phonevitals.core.WItem
import com.polemarxos.phonevitals.core.WSize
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
        val s = WStyle(theme = 0, items = listOf(WItem.Storage, WItem.BatTemp), bg = 0xFF123456.toInt(), alpha = 40, rounded = false, header = false, bars = false, mem = WStyle.MEM_FREE, memTotal = true, icons = false, tap = WStyle.TAP_OVERLAY)
        assertEquals(s, WStyle.fromJson(s.toJson()))
        assertEquals(WStyle(), WStyle.fromJson("not json"))
        val light = WStyle().withTheme(WThemes.byId(3)!!)
        assertEquals(0xFFFFFFFF.toInt(), light.resolved().bg)
        assertEquals(94, light.alpha)
        assertEquals(30, light.copy(alpha = 30).resolved().alpha) // opacity stays the user's
        assertEquals(0x66123456, s.bgArgb())
    }

    @Test fun sizeFits() {
        assertEquals(WSize.S1, WSize.fit(60f, 60f))
        assertEquals(WSize.R2, WSize.fit(140f, 70f))
        assertEquals(WSize.G4, WSize.fit(140f, 140f))
        assertEquals(WSize.G8, WSize.fit(300f, 140f))
        assertEquals(WSize.G12, WSize.fit(320f, 260f))
        assertEquals(WSize.S1, WSize.fit(10f, 10f))
    }
}
