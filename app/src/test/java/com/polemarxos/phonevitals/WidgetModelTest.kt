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
    private val v = WValues(batTemp = 41f, batPct = 76, charging = true, currentMa = 1200, watts = 4.7f, cpuTemp = 82f, gpuTemp = 50f, ramPct = 61)

    @Test fun tilesInPickedOrderSkippingMissing() {
        val t = WidgetTiles.tiles(listOf(WItem.CpuTemp, WItem.CamTemp, WItem.BatPct, WItem.BatTemp, WItem.Ram), v, hotC = 42)
        assertEquals(listOf("CPU", "Charging", "Battery", "RAM"), t.map { it.title })
        assertEquals(listOf("82°", "76%", "41.0°", "61%"), t.map { it.value })
        assertEquals(listOf(2, 0, 1, 0), t.map { it.warn })
        assertEquals(76, t[1].pct)
    }

    @Test fun styleJsonRoundTripAndThemes() {
        val s = WStyle(theme = 0, items = listOf(WItem.Storage, WItem.BatTemp), bg = 0xFF123456.toInt(), alpha = 40, rounded = false, header = false, bars = false)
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
