package com.polemarxos.phonevitals

import com.polemarxos.phonevitals.core.AlertConfig
import com.polemarxos.phonevitals.core.AlertKind
import com.polemarxos.phonevitals.core.AlertLogic
import com.polemarxos.phonevitals.core.AppHeatLogic
import com.polemarxos.phonevitals.core.History
import com.polemarxos.phonevitals.core.Analysis
import com.polemarxos.phonevitals.core.Battery
import com.polemarxos.phonevitals.core.BenchMath
import com.polemarxos.phonevitals.core.Csv
import com.polemarxos.phonevitals.core.Sample
import com.polemarxos.phonevitals.core.ThermalRules
import com.polemarxos.phonevitals.update.Versions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTest {
    private val min = 60_000L

    private fun s(t: Long, level: Int = 50, temp: Float = 30f, cur: Int = -300, plugged: Boolean = false, screen: Boolean = true,
                  app: String? = "a", thermal: Int = 0, cc: Long = 0) =
        Sample(t, level, temp, 4000, cur, plugged, if (plugged) 1 else 0, thermal, screen, null, cc, app)

    @Test fun currentIsNormalized() {
        assertEquals(-450, Battery.normalizeCurrent(450_000, plugged = false, status = 3))   // µA, wrong sign
        assertEquals(-450, Battery.normalizeCurrent(-450_000, plugged = false, status = 3))
        assertEquals(1200, Battery.normalizeCurrent(-1_200_000, plugged = true, status = 2)) // charging, inverted sign
        assertEquals(-300, Battery.normalizeCurrent(300, plugged = false, status = 3, unit = Battery.CurrentUnit.MilliAmps)) // phone that reports mA
        // 15 mA at night on a µA phone is 15 000 µA, not 15 000 mA (the 1.3.0 bug)
        assertEquals(-15, Battery.normalizeCurrent(15_000, plugged = false, status = 3))
        assertEquals(Battery.CurrentUnit.MicroAmps, Battery.detectUnit(-450_000))
        assertEquals(Battery.CurrentUnit.MilliAmps, Battery.detectUnit(-450))
        assertNull(Battery.detectUnit(5_000))
        assertNull(Battery.detectUnit(0))
        assertEquals(0, Battery.normalizeCurrent(Int.MIN_VALUE, false, 3))
        // On the charger but full or "not charging": the sign is kept as reported
        assertEquals(-100, Battery.normalizeCurrent(-100_000, plugged = true, status = 5))
    }

    @Test fun voltageAndCapacity() {
        assertEquals(4000, Battery.normalizeVoltage(4))
        assertEquals(4123, Battery.normalizeVoltage(4123))
        assertEquals(5000, Battery.capacityMah(2_500_000, 50))
        assertNull(Battery.capacityMah(2_500_000, 5))       // near empty: not used
        assertNull(Battery.capacityMah(2_500_000, 98))      // near full: not used
        assertNull(Battery.capacityMah(0, 50))
        assertEquals(5000, Battery.capacityMah(2_500, 50))  // counter in mAh: found by the power-of-ten check
        assertEquals(6000, Battery.capacityMah(3_000_000, 50, designMah = 6000))
        assertEquals(5700, Battery.capacityMah(285_000, 50, designMah = 6000))  // counter in 10 µAh
        assertNull(Battery.capacityMah(1_000_000, 50, designMah = 6000))        // 2000 mAh: not this battery
    }

    @Test fun idleSamplesAreSkipped() {
        val a = s(0, screen = false, app = null)
        assertTrue(Analysis.shouldStore(null, a))
        assertFalse(Analysis.shouldStore(a, a.copy(t = min, tempC = 30.2f)))
        assertTrue(Analysis.shouldStore(a, a.copy(t = min, tempC = 30.6f)))
        assertTrue(Analysis.shouldStore(a, a.copy(t = min, level = 49)))
        assertTrue(Analysis.shouldStore(a, a.copy(t = min, screenOn = true)))
        assertTrue(Analysis.shouldStore(a, a.copy(t = Analysis.KEEP_ALIVE_MS)))
        assertTrue(Analysis.shouldStore(a, a.copy(t = min, plugged = true)))
        assertTrue(Analysis.shouldStore(a, a.copy(t = -1)))  // clock went back
    }

    @Test fun durationsStopAtGaps() {
        val list = listOf(s(0), s(min), s(min + Analysis.MAX_GAP_MS + 1), s(min + Analysis.MAX_GAP_MS + 1 + min))
        val d = Analysis.durations(list, end = min + Analysis.MAX_GAP_MS + 1 + 2 * min, interval = min)
        assertEquals(listOf(min, 0L, min, min), d.toList())
    }

    @Test fun appStatsWeightByTime() {
        val list = listOf(s(0, temp = 30f, app = "x"), s(min, temp = 40f, app = "x"), s(2 * min, temp = 35f, app = "y", cur = -1000), s(3 * min, screen = false, app = null))
        val st = Analysis.appStats(list, 4 * min, min).associateBy { it.app }
        assertEquals(2 * min, st["x"]!!.ms)
        assertEquals(35f, st["x"]!!.avgTemp, 0.01f)
        assertEquals(40f, st["x"]!!.maxTemp, 0.01f)
        assertEquals(1000, st["y"]!!.avgDrainMa)
        assertEquals(1000.0 / 60, st["y"]!!.drainMah, 0.01)   // 1000 mA for one minute
        assertEquals(2 * 300.0 / 60, st["x"]!!.drainMah, 0.01)
        assertEquals(2, st.size)
    }

    @Test fun drainPerHour() {
        val list = (0..60).map { s(it * min, level = 100 - it / 6) }   // 10% in one hour
        assertEquals(10f, Analysis.drainPerHour(list)!!, 0.01f)
        assertNull(Analysis.drainPerHour(list.take(10)))  // under 30 min
        val charging = (0..60).map { s(it * min, level = 50 + it / 6, plugged = true) }
        assertNull(Analysis.drainPerHour(charging))
        assertEquals(5f, Analysis.hoursLeft(50, 10f)!!, 0.01f)
        val mixed = (0..120).map { s(it * min, level = 100 - it / 4, screen = it < 60) }  // same drain either way here
        assertNotNull(Analysis.drainPerHour(mixed, screen = true)); assertNotNull(Analysis.drainPerHour(mixed, screen = false))
        assertNull(Analysis.drainPerHour(mixed.take(20), screen = false))
        assertNull(Analysis.hoursLeft(50, 0f))
    }

    @Test fun capacityIsTheMedian() {
        val list = listOf(s(0, level = 50, cc = 2_450_000), s(1, level = 50, cc = 2_500_000), s(2, level = 50, cc = 2_550_000), s(3, level = 50, cc = 9_000_000))
        assertEquals(5000, Analysis.capacityMah(list))
        assertNull(Analysis.capacityMah(list.take(2)))
        val noisy = listOf(1_500_000L, 2_000_000L, 2_500_000L, 3_000_000L, 3_500_000L).mapIndexed { i, c -> s(i.toLong(), level = 50, cc = c) }
        assertNull(Analysis.capacityMah(noisy))             // estimates disagree: the counter isn't trustworthy
    }

    @Test fun summaryOfADay() {
        val list = (0 until 120).map { i ->
            s(i * min, level = if (i < 60) 80 - i / 6 else 70 + (i - 60) / 6, temp = if (i == 30) 44f else 32f, plugged = i >= 60, screen = i < 30, app = if (i < 30) "game" else null)
        }
        val r = Analysis.summary(list, 0, 120 * min, min, 42f, now = 200 * min)
        assertEquals(120, r.count)
        assertEquals(44f, r.maxTemp!!, 0.01f)
        assertEquals(30 * min, r.maxTempAt)
        assertEquals(30 * min, r.screenOnMs)
        assertEquals(60 * min, r.chargingMs)
        assertEquals(min, r.hotMs)
        assertEquals(10, r.usedPct)   // 80 → 70
        assertEquals(9, r.chargedPct) // 70 → 79
        assertEquals("game", r.topApps.first().app)
    }

    @Test fun downsampleKeepsShape() {
        val pts = (0 until 10_000).map { it.toLong() to (it % 100).toFloat() }
        val d = Analysis.downsample(pts, 0, 10_000, 100)
        assertEquals(100, d.size)
        assertEquals(49.5f, d[0].second, 0.01f)
        assertEquals(pts.take(50), Analysis.downsample(pts.take(50), 0, 10_000, 100))
    }

    @Test fun alertsFireOnceAndRearm() {
        val cfg = AlertConfig(true, 42f, true, 40f, true, 80)
        val a = AlertLogic()
        assertEquals(listOf(AlertKind.Hot), a.check(s(0, temp = 43f), cfg))
        assertEquals(emptyList<AlertKind>(), a.check(s(min, temp = 44f), cfg))
        a.check(s(2 * min, temp = 39f), cfg)                                   // cooled down: armed again
        assertEquals(emptyList<AlertKind>(), a.check(s(3 * min, temp = 43f), cfg)) // but within 30 min
        a.check(s(10 * min, temp = 39f), cfg)
        assertEquals(listOf(AlertKind.Hot), a.check(s(40 * min, temp = 43f), cfg))

        val b = AlertLogic()
        assertEquals(emptyList<AlertKind>(), b.check(s(0, level = 70, plugged = true, temp = 30f), cfg))
        assertEquals(listOf(AlertKind.ChargeTarget), b.check(s(min, level = 80, plugged = true, temp = 30f), cfg))
        assertEquals(emptyList<AlertKind>(), b.check(s(2 * min, level = 81, plugged = true, temp = 30f), cfg))
        assertEquals(listOf(AlertKind.ChargingHot), b.check(s(3 * min, level = 82, plugged = true, temp = 41f), cfg))

        val off = AlertLogic()
        assertEquals(emptyList<AlertKind>(), off.check(s(0, temp = 50f), cfg.copy(hot = false)))
    }

    @Test fun csvEscapes() {
        assertEquals("plain", Csv.field("plain"))
        assertEquals("\"a,b\"", Csv.field("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", Csv.field("say \"hi\""))
        val out = StringBuilder()
        Csv.write(listOf(s(0, app = "com.x,y")), out)
        val lines = out.lines()
        assertEquals(Csv.HEADER, lines[0])
        assertTrue(lines[1].endsWith("\"com.x,y\","))
        assertEquals(Csv.HEADER.split(',').size, lines[1].replace("\"com.x,y\"", "app").split(',').size)
    }

    @Test fun benchWorkIsDeterministic() {
        val a = BenchMath.workUnit(7, IntArray(BenchMath.SCRATCH))
        val b = BenchMath.workUnit(7, IntArray(BenchMath.SCRATCH))
        assertEquals(a, b)
        assertFalse(a == BenchMath.workUnit(8, IntArray(BenchMath.SCRATCH)))
    }

    @Test fun stability() {
        val pts = listOf(10, 100, 90, 80).mapIndexed { i, v -> BenchMath.ThrottlePoint(i * 5, v, 30f + i, 0, null) }
        val st = BenchMath.stability(pts)!!
        assertEquals(100, st.peak); assertEquals(80, st.lowest); assertEquals(80, st.percent); assertEquals(33f, st.maxTemp, 0.01f)
        assertNull(BenchMath.stability(emptyList()))
        assertNotNull(BenchMath.stability(pts.take(1)))
    }

    @Test fun thermalZones() {
        assertEquals(ThermalRules.Kind.Cpu, ThermalRules.classify("cpu-1-0-0"))
        assertEquals(ThermalRules.Kind.Cpu, ThermalRules.classify("cpuss-2"))
        assertEquals(ThermalRules.Kind.Cpu, ThermalRules.classify("mtktscpu"))
        assertEquals(ThermalRules.Kind.Gpu, ThermalRules.classify("gpuss-0"))
        assertEquals(ThermalRules.Kind.Gpu, ThermalRules.classify("GPU-0-1"))
        assertEquals(ThermalRules.Kind.Gpu, ThermalRules.classify("mali-thermal"))
        assertEquals(ThermalRules.Kind.Ignored, ThermalRules.classify("cpu-limits"))
        assertEquals(ThermalRules.Kind.Ignored, ThermalRules.classify("cpu-0-0-step"))
        assertEquals(ThermalRules.Kind.Ignored, ThermalRules.classify("gpu-virt-max"))
        assertEquals(ThermalRules.Kind.Ignored, ThermalRules.classify("lmh-dcvs-00"))
        assertEquals(ThermalRules.Kind.Battery, ThermalRules.classify("battery"))
        assertEquals(ThermalRules.Kind.Camera, ThermalRules.classify("cam_therm"))
        assertEquals(ThermalRules.Kind.Camera, ThermalRules.classify("camera-flash"))
        assertEquals(ThermalRules.Kind.Camera, ThermalRules.classify("rear_cam_therm"))
        assertEquals(ThermalRules.Kind.Ignored, ThermalRules.classify("camera-limit"))
        assertEquals(ThermalRules.Kind.Other, ThermalRules.classify("xo-therm"))
        assertEquals(45.312f, ThermalRules.toCelsius(45312)!!, 0.001f)
        assertEquals(45.3f, ThermalRules.toCelsius(453)!!, 0.001f)
        assertEquals(45f, ThermalRules.toCelsius(45)!!, 0.001f)
        assertNull(ThermalRules.toCelsius(0))
        assertNull(ThermalRules.toCelsius(-273_000))
        assertTrue(ThermalRules.isSuspect(95f))
        assertTrue(ThermalRules.isSuspect(110.2f))
        assertFalse(ThermalRules.isSuspect(95.3f))
        assertFalse(ThermalRules.isSuspect(45f))
    }

    @Test fun csvHasGpu() {
        val out = StringBuilder()
        Csv.write(listOf(s(0).copy(gpuTempC = 51.25f)), out)
        assertTrue(out.lines()[1].endsWith(",51.3") || out.lines()[1].endsWith(",51.2"))
        assertTrue(Csv.HEADER.endsWith(",gpu_temp_c"))
    }

    @Test fun chargeSessions() {
        val list = (0..30).map { i -> s(i * min, level = if (i in 5..20) 40 + (i - 5) * 3 else 40, plugged = i in 5..20, cur = if (i in 5..20) 2000 else -300, temp = 30f + (if (i == 15) 8 else 0)) } +
            (31..40).map { i -> s(i * min, level = 85, plugged = true, cur = 100) }
        val c = History.chargeSessions(list)
        assertEquals(2, c.size)
        assertEquals(5 * min, c[0].start); assertEquals(20 * min, c[0].end)
        assertEquals(40, c[0].startPct); assertEquals(85, c[0].endPct); assertEquals(45, c[0].added)
        assertEquals(38f, c[0].maxTemp, 0.01f); assertEquals(8f, c[0].maxW, 0.01f)
        assertFalse(c[0].ongoing); assertTrue(c[1].ongoing)
        // A pause under 30 min on the charger is the same charge; longer splits it
        val gap = listOf(s(0, plugged = true, level = 10), s(min, plugged = true, level = 11), s(20 * min, plugged = true, level = 20), s(60 * min, plugged = true, level = 30), s(62 * min, plugged = true, level = 31), s(63 * min, plugged = false))
        assertEquals(2, History.chargeSessions(gap).size)
    }

    @Test fun nightReport() {
        val day = 24 * 60 * min
        // Screen off and unplugged from 23:00 to 07:00, losing 8%; a short look at the phone at 03:00 splits the night
        val list = ((23 * 60)..(31 * 60) step 15).map { m ->
            val t = m * min
            s(t, level = 80 - (m - 23 * 60) / 60, screen = m == 27 * 60, app = null)
        }
        val n = History.night(list, day)!!
        assertEquals(225 * min, n.ms)                    // 23:00–02:45, the longer half (the look at 03:00 splits it)
        assertTrue(n.usedPct in 3..5)
        assertNull(History.night(list.take(4), day))      // under 2 hours
        assertNull(History.night(list.map { it.copy(plugged = true) }, day))
    }

    @Test fun appHeat() {
        val a = AppHeatLogic()
        assertNull(a.check(s(0, temp = 41f, app = "game"), 40f, 10))
        assertNull(a.check(s(9 * min, temp = 41f, app = "game"), 40f, 10))
        assertEquals("game", a.check(s(10 * min, temp = 41f, app = "game"), 40f, 10))
        assertNull(a.check(s(20 * min, temp = 41f, app = "game"), 40f, 10))   // once
        assertNull(a.check(s(21 * min, temp = 41f, app = "chrome"), 40f, 10)) // another app starts its own count
        assertEquals("chrome", a.check(s(31 * min, temp = 41f, app = "chrome"), 40f, 10))
        val b = AppHeatLogic()
        b.check(s(0, temp = 41f, app = "game"), 40f, 10)
        b.check(s(5 * min, temp = 39f, app = "game"), 40f, 10)               // cooled a bit: count starts again
        assertNull(b.check(s(12 * min, temp = 41f, app = "game"), 40f, 10))
        assertEquals("game", b.check(s(22 * min, temp = 41f, app = "game"), 40f, 10))
    }

    @Test fun wear() {
        assertEquals(5f, History.wearPct(listOf(0L to 5000, 10L to 4750), 5000)!!, 0.01f)
        assertNull(History.wearPct(listOf(0L to 5000), 5000))
    }

    @Test fun scoreScale() {
        // The reference phone (Xiaomi 17 Ultra) scores 1 000 per part
        assertEquals(1000, BenchMath.cpuSingleScore(85_954.0))
        assertEquals(1000, BenchMath.cpuMultiScore(411_156.0))
        assertEquals(1000, BenchMath.gpuScore(331.0))
        assertEquals(1000, BenchMath.ramScore(5.0))
        assertEquals(1000, BenchMath.storageScore(1621.0, 2695.0))
        assertEquals(500, BenchMath.cpuSingleScore(42_977.0))
    }

    @Test fun percentile() {
        assertEquals(50, BenchMath.percentile(100, listOf(50, 150)))
        assertEquals(100, BenchMath.percentile(200, listOf(50, 150)))
        assertEquals(0, BenchMath.percentile(10, listOf(50, 150)))
        assertEquals(50, BenchMath.percentile(100, listOf(100)))   // a tie counts half
        assertNull(BenchMath.percentile(100, emptyList()))
    }

    @Test fun versions() {
        assertTrue(Versions.isNewer("1.0.10", "1.0.9"))
        assertFalse(Versions.isNewer("v1.0.0", "1.0.0"))
    }
}
