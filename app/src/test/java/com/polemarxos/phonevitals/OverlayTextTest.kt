package com.polemarxos.phonevitals

import com.polemarxos.phonevitals.core.OvItem
import com.polemarxos.phonevitals.core.OvValues
import com.polemarxos.phonevitals.core.OverlayText
import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayTextTest {
    private val v = OvValues(batTemp = 24.2f, batPct = 40, currentMa = -89, watts = -0.3f, cpuLoad = 10, cpuTemp = 26f, gpuTemp = 25f, camTemp = 25f, ramPct = 54, time = "17:54")

    @Test fun defaultLinesAreLabelled() {
        assertEquals("Battery 24.2°C  -89 mA  -0.3 W\nCPU 10%  26°C\nGPU 25°C\nCamera 25°C", OverlayText.build(OvItem.DEFAULT, v))
    }

    @Test fun oneLineShortLabels() {
        assertEquals("Bat 24.2°C  40%   Cam 25°C", OverlayText.build(setOf(OvItem.BatTemp, OvItem.BatPct, OvItem.CamTemp), v, OverlayText.LAYOUT_ONE_LINE, short = true))
    }

    @Test fun eachValueOnItsOwnLine() {
        assertEquals("CPU 10%\nCPU 26°C\nRAM 54%\n17:54", OverlayText.build(setOf(OvItem.CpuLoad, OvItem.CpuTemp, OvItem.Ram, OvItem.Clock), v, OverlayText.LAYOUT_EACH))
    }

    @Test fun sinceLastCharge() {
        val x = v.copy(screenOnMin = 206, drainPerHour = 4.25f)
        assertEquals("Since charge screen 3 h 26 m  −4.3%/h", OverlayText.build(setOf(OvItem.ScreenOn, OvItem.Drain), x))
        val y = v.copy(sinceMin = 300, sleepMin = 120, screenTodayMin = 45, netDown = 1_400_000, netUp = 12_000, cpuGhz = 2.35f, healthPct = 93)
        assertEquals("Health 93%\nSince charge 5 h  sleep 2 h\nToday screen 45 m\nCPU clock 2.35 GHz\nNetwork ↓1.4 MB/s  ↑12 KB/s",
            OverlayText.build(setOf(OvItem.Health, OvItem.SinceTime, OvItem.SleepC, OvItem.ScreenToday, OvItem.CpuClock, OvItem.Network), y))
    }

    @Test fun missingValuesAndEmpty() {
        assertEquals("GPU 25°C", OverlayText.build(setOf(OvItem.GpuTemp, OvItem.Thermal), v))
        assertEquals("PhoneVitals", OverlayText.build(emptySet(), v))
    }

    @Test fun itemsRoundTrip() {
        val s = setOf(OvItem.Ram, OvItem.BatTemp)
        assertEquals(s, OvItem.parse(OvItem.join(s)))
        assertEquals(OvItem.DEFAULT, OvItem.parse(null))
        assertEquals(emptySet<OvItem>(), OvItem.parse(""))
        assertEquals(0x7F123456, OverlayText.withAlpha(0xFF123456.toInt(), 50))
    }
}
