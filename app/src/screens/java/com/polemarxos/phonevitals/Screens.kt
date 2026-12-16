package com.polemarxos.phonevitals

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.polemarxos.phonevitals.bench.FullResult
import com.polemarxos.phonevitals.bench.ThrottleResult
import com.polemarxos.phonevitals.core.BenchMath
import com.polemarxos.phonevitals.core.Sample
import com.polemarxos.phonevitals.sysinfo.InfoSection
import com.polemarxos.phonevitals.sysinfo.SystemInfo
import com.polemarxos.phonevitals.ui.App
import com.polemarxos.phonevitals.ui.AppColors
import com.polemarxos.phonevitals.ui.AppViewModel
import com.polemarxos.phonevitals.ui.OtherPhone
import com.polemarxos.phonevitals.ui.Tab
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.PI
import kotlin.math.sin

/**
 * Renders the real screens with made-up data: store screenshots (store/screenshots/1-3.png) and a layout check
 * at 320 dp with big text (build/layout/). `./gradlew testDebugUnitTest -Pscreenshots --tests '*Screens*'`
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xxhdpi")
class Screens {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val storeDir = System.getProperty("screenshots.dir") ?: "build/screenshots"

    /** A day: a night on the charger, a morning commute, a gaming session at noon that heats the phone. */
    private fun day(end: Long): List<Sample> {
        val min = 60_000L
        val start = end - 24 * 60 * min
        var level = 62.0
        return (0 until 24 * 60).map { i ->
            val t = start + i * min
            val h = i / 60.0
            val plugged = h in 1.0..6.5
            val game = h in 13.0..14.2
            val screen = !plugged && (h % 3 < 1.4 || game)
            val app = when { game -> "com.supercell.clashroyale"; !screen -> null; h < 10 -> "com.google.android.youtube"; h < 18 -> "com.android.chrome"; else -> "org.telegram.messenger" }
            val cur = when { plugged && level < 100 -> 2600 + (sin(i / 9.0) * 200).toInt(); plugged -> 20; game -> -1450; screen -> -380; else -> -45 }
            level = (level + cur / 60.0 / 52.0).coerceIn(0.0, 100.0)
            val temp = 29.0 + (if (game) 13.5 * (1 - kotlin.math.exp(-(h - 13) * 4)) else 0.0) + (if (plugged && level < 95) 5.0 else 0.0) +
                (if (screen) 2.0 else 0.0) + sin(i / 37.0 * PI) * 0.6
            Sample(t, level.toInt(), temp.toFloat(), 4100 + (level * 3).toInt(), cur, plugged, if (plugged) 1 else 0,
                if (temp > 41) 2 else if (temp > 38) 1 else 0, screen, (temp + if (game) 18 else 6).toFloat(), (level * 50_000).toLong(), app, (temp + if (game) 14 else 3).toFloat())
        }
    }

    private fun vm(): AppViewModel {
        val app = ApplicationProvider.getApplicationContext<Application>()
        return AppViewModel(app).also { it.previewOnly = true; it.prefs.checkUpdates = false }
    }

    private fun shoot(file: String, fontScale: Float = 1f, setup: (AppViewModel) -> Unit) {
        val vm = vm()
        setup(vm)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) {
                MaterialTheme(colorScheme = AppColors) { App(vm) }
            }
        }
        repeat(10) { compose.mainClock.advanceTimeByFrame() }
        compose.onRoot().captureRoboImage(file)
    }

    private fun monitor(vm: AppViewModel) {
        val s = day(System.currentTimeMillis())
        vm.tab = Tab.Monitor
        vm.setPreviewData(s, s.last().copy(tempC = 33.4f, level = 71, currentMa = -412, screenOn = true, cpuTempC = 41.6f, gpuTempC = 37.2f))
        vm.capacityMah = 6000
    }

    private fun apps(vm: AppViewModel) {
        monitor(vm)
        vm.tab = Tab.Apps
    }

    private fun bench(vm: AppViewModel) {
        vm.tab = Tab.Bench
        val now = System.currentTimeMillis()
        val pts = (1..120).map { i ->
            val sec = i * 5
            val throttle = if (sec < 150) 1.0 else 0.78 + 0.05 * sin(sec / 40.0)
            BenchMath.ThrottlePoint(sec, (4800 * throttle).toInt(), (31 + 14 * (1 - kotlin.math.exp(-sec / 220.0))).toFloat(), if (sec > 300) 1 else 0,
                (55 + 38 * (1 - kotlin.math.exp(-sec / 90.0))).toFloat())
        }
        vm.setPreviewBench(
            listOf(FullResult(now - 3_600_000, 1012, 987, 1003, 332.0, 996, 4.98, 1004, 1640.0, 2693.0, 31.2f, 37.8f, readCached = false, scale = 2),
                FullResult(now - 9 * 86_400_000L, 1001, 975, 990, 327.7, 980, 4.9, 985, 1610.0, 2640.0, 30.1f, 36.9f, readCached = false, scale = 2)),
            listOf(ThrottleResult(now - 7_200_000, 10, pts)),
        )
        val me = com.polemarxos.phonevitals.bench.Online.device
        fun ph(d: String, m: String, sc: Int, u: Int) = com.polemarxos.phonevitals.bench.Online.Phone(d, "X", m, u * 3, u, sc, sc + 120, sc / 5, sc / 5, sc / 5, sc / 5, sc / 5)
        vm.setPreviewOnline(listOf(ph("dada", "Galaxy S26 Ultra", 5120, 41), ph(me, "Xiaomi 17 Ultra", 4990, 12), ph("husky", "Pixel 10 Pro", 3870, 30), ph("ruby", "Redmi Note 14 Pro", 2140, 55)),
            (1..20).map { com.polemarxos.phonevitals.bench.Online.Run(now - it * 3_600_000L, 4700 + it * 30, 990, 980, 1000, 990, 1000, it == 3) })
    }

    private fun system(vm: AppViewModel) {
        vm.tab = Tab.System
        monitor(vm)
        vm.tab = Tab.System
        vm.setPreviewSystem(
            listOf(InfoSection("Device", listOf("Model" to "Xiaomi 17 Ultra", "Android" to "16 (API 36)", "System" to "HyperOS 3.0", "Security patch" to "2026-11-01"))),
            SystemInfo.BatteryInfo(71, "Discharging", "Good", "Li-poly", 33.4f, 4313, "Not plugged in", 214, 3_600_000, 5810, 6000, false, null),
        )
    }

    @Test fun a1_monitor() = shoot("$storeDir/1.png") { monitor(it) }
    @Test fun a2_apps() = shoot("$storeDir/2.png") { apps(it) }
    @Test fun a3_bench() = shoot("$storeDir/3.png") { bench(it) }

    // Layout check: narrow phone with large text
    @Config(qualifiers = "w320dp-h640dp-night-xhdpi")
    @Test fun b1_monitor() = shoot("build/layout/monitor.png", 1.3f) { monitor(it) }
    @Config(qualifiers = "w320dp-h640dp-night-xhdpi")
    @Test fun b2_apps() = shoot("build/layout/apps.png", 1.3f) { apps(it) }
    @Config(qualifiers = "w320dp-h640dp-night-xhdpi")
    @Test fun b3_bench() = shoot("build/layout/bench.png", 1.3f) { bench(it) }
    @Config(qualifiers = "w320dp-h640dp-night-xhdpi")
    @Test fun b4_system() = shoot("build/layout/system.png", 1.3f) { system(it) }
    private fun logs(vm: AppViewModel, open: Boolean) {
        vm.tab = Tab.Reports
        val s = day(System.currentTimeMillis())
        val start = com.polemarxos.phonevitals.data.DayLog.dayStart(s.first().t)
        val today = com.polemarxos.phonevitals.data.DayLog.dayStart(System.currentTimeMillis())
        val sum = com.polemarxos.phonevitals.core.Analysis.summary(s, start, start + 86_400_000L, 60_000L, 42f)
        vm.setPreviewDays(listOf(AppViewModel.DayRow(today, sum, true), AppViewModel.DayRow(start, sum, true), AppViewModel.DayRow(start - 86_400_000L, sum, false)))
        if (open) vm.setPreviewReport(s, start, start + 86_400_000L)
    }

    @Config(qualifiers = "w320dp-h640dp-night-xhdpi")
    @Test fun b6_logs() = shoot("build/layout/logs.png", 1.3f) { logs(it, false) }
    @Config(qualifiers = "w320dp-h640dp-night-xhdpi")
    @Test fun b7_day() = shoot("build/layout/day.png", 1.3f) { logs(it, true) }
    @Config(qualifiers = "w320dp-h640dp-night-xhdpi")
    @Test fun b8_sensors() = shoot("build/layout/system.png", 1.3f) { system(it) }

    private fun logView(vm: AppViewModel, v: com.polemarxos.phonevitals.ui.LogView) {
        vm.tab = Tab.Reports
        val today = com.polemarxos.phonevitals.data.DayLog.dayStart(System.currentTimeMillis())
        val rows = (0 until 30).map { k ->
            val d = com.polemarxos.phonevitals.data.DayLog.dayStart(today - k * 86_400_000L + 3_600_000L)
            val s = day(d + 86_400_000L - 60_000L)
            val sum = com.polemarxos.phonevitals.core.Analysis.summary(s, d, d + 86_400_000L, 60_000L, 42f)
                .copy(screenOnMs = (3 + (k * 7 % 5)) * 3_600_000L, capacityMah = 5900 - k * 4 + (k * 13 % 7) * 10)
            AppViewModel.DayRow(d, sum, k < 20)
        }
        vm.setPreviewDays(rows)
        vm.setPreviewCharges(listOf(
            com.polemarxos.phonevitals.core.ChargeSession(today + 3_600_000L, today + 2 * 3_600_000L, 18, 100, 64.5f, 39.2f, 34.1f, 1, false),
            com.polemarxos.phonevitals.core.ChargeSession(today - 20 * 3_600_000L, today - 19 * 3_600_000L, 35, 80, 22.8f, 33.0f, 31.0f, 4, false)))
        vm.logView = v
    }

    @Config(qualifiers = "w320dp-h640dp-night-xhdpi")
    @Test fun c1_charges() = shoot("build/layout/charges.png", 1.3f) { logView(it, com.polemarxos.phonevitals.ui.LogView.Charges) }
    @Config(qualifiers = "w320dp-h640dp-night-xhdpi")
    @Test fun c2_screen() = shoot("build/layout/screentime.png", 1.3f) { logView(it, com.polemarxos.phonevitals.ui.LogView.Screen) }
    @Config(qualifiers = "w320dp-h640dp-night-xhdpi")
    @Test fun c3_wear() = shoot("build/layout/wear.png", 1.3f) { logView(it, com.polemarxos.phonevitals.ui.LogView.Wear) }
    @Config(qualifiers = "w320dp-h640dp-night-xhdpi")
    @Test fun c4_compare() = shoot("build/layout/compare.png", 1.3f) {
        bench(it)
        it.setPreviewOthers(listOf(OtherPhone("Samsung Galaxy S24", "15", FullResult(0, 880, 860, 790, 261.0, 830, 4.15, 760, 1300.0, 1980.0, 30f, 36f, scale = 2))))
    }

    /** Every widget size and a few themes, over a photo-like background, in one picture. */
    @Test fun c5_widget() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val d = ctx.resources.displayMetrics.density
        val s = day(System.currentTimeMillis()).last().copy(tempC = 32.5f, level = 43, currentMa = -318, cpuTempC = 37.2f, gpuTempC = 36.1f, voltageMv = 3870, plugged = true)
        val vals = com.polemarxos.phonevitals.monitor.Widget.values(ctx, s, emptySet()).copy(camTemp = 33f, ramUsed = 7_400_000_000L, ramTotal = 11_600_000_000L, stUsed = 108_000_000_000L, stTotal = 490_000_000_000L, minutesLeft = 95)
        val cell = 76
        // (cells wide, cells high, theme, how many values)
        val shots = listOf(Triple(1 to 1, 1, 3), Triple(2 to 1, 3, 2), Triple(4 to 1, 4, 4), Triple(2 to 2, 1, 4),
            Triple(3 to 2, 6, 6), Triple(4 to 2, 2, 8), Triple(3 to 3, 4, 6), Triple(4 to 3, 5, 11))
        val totalH = shots.sumOf { (it.first.second * 92f).toInt() + 12 } + 12
        val frame = android.widget.FrameLayout(ctx).apply { setBackgroundColor(0xFF6B7B5A.toInt()) }
        var y = 12
        for ((cells, theme, count) in shots) {
            val (cw, ch) = cells
            val w = cw * 78f; val h = ch * 92f
            val style = com.polemarxos.phonevitals.core.WStyle().withTheme(com.polemarxos.phonevitals.core.WThemes.byId(theme)!!)
                .copy(items = com.polemarxos.phonevitals.core.WItem.entries.take(count), mem = theme % 3, memTotal = theme % 2 == 0)
            val g = com.polemarxos.phonevitals.monitor.Widget.grid(ctx, style, vals, w, h)
            val rv = android.widget.RemoteViews(ctx.packageName, com.polemarxos.phonevitals.monitor.Widget.layoutOf(g.cols, g.rows))
            com.polemarxos.phonevitals.monitor.Widget.fill(ctx, rv, g, style, vals, s.t)
            val v = rv.apply(ctx, frame)
            frame.addView(v, android.widget.FrameLayout.LayoutParams((w * d).toInt(), (h * d).toInt()).apply { topMargin = (y * d).toInt(); leftMargin = (12 * d).toInt() })
            y += h.toInt() + 12
        }
        val spec = android.view.View.MeasureSpec.makeMeasureSpec(((4 * 78 + 24) * d).toInt(), android.view.View.MeasureSpec.EXACTLY)
        val hs = android.view.View.MeasureSpec.makeMeasureSpec((totalH * d).toInt(), android.view.View.MeasureSpec.EXACTLY)
        frame.measure(spec, hs); frame.layout(0, 0, frame.measuredWidth, frame.measuredHeight)
        val bmp = android.graphics.Bitmap.createBitmap(frame.width, frame.height, android.graphics.Bitmap.Config.ARGB_8888)
        frame.draw(android.graphics.Canvas(bmp))
        java.io.File("build/layout").mkdirs()
        java.io.FileOutputStream("build/layout/widget.png").use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The set-up preview at 2 × 2 with six values (small tiles with bars). */
    @Test fun c10_widget_preview_small() {
        val vals = com.polemarxos.phonevitals.core.WValues(31.6f, 76, false, -420, -1.6f, 3910, 34f, 33f, 33f, 8_400_000_000L, 11_600_000_000L, 108_000_000_000L, 490_000_000_000L)
        val st = com.polemarxos.phonevitals.core.WStyle(items = listOf(com.polemarxos.phonevitals.core.WItem.BatTemp, com.polemarxos.phonevitals.core.WItem.CpuTemp,
            com.polemarxos.phonevitals.core.WItem.GpuTemp, com.polemarxos.phonevitals.core.WItem.Ram, com.polemarxos.phonevitals.core.WItem.Storage,
            com.polemarxos.phonevitals.core.WItem.CamTemp), header = false, mem = 1)
        compose.setContent {
            MaterialTheme(colorScheme = AppColors) {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(androidx.compose.ui.graphics.Color(0xFF3B4A5C))) {
                    com.polemarxos.phonevitals.ui.WidgetPreview(st, vals, 42, com.polemarxos.phonevitals.core.WSize.G4)
                }
            }
        }
        compose.onRoot().captureRoboImage("build/layout/widget_preview_small.png")
    }

    /** Dragging a tile in the set-up preview moves it, and Save keeps the new order. */
    @Test fun c11_widget_drag() {
        val vals = com.polemarxos.phonevitals.core.WValues(31.4f, 76, false, -420, -1.6f, 3910, 38f, 36f, 33f, 7_400_000_000L, 11_600_000_000L, 108_000_000_000L, 490_000_000_000L)
        var saved: com.polemarxos.phonevitals.core.WStyle? = null
        compose.setContent {
            MaterialTheme(colorScheme = AppColors) {
                com.polemarxos.phonevitals.ui.WidgetSetup(com.polemarxos.phonevitals.core.WStyle(items = listOf(com.polemarxos.phonevitals.core.WItem.BatTemp, com.polemarxos.phonevitals.core.WItem.CpuTemp, com.polemarxos.phonevitals.core.WItem.GpuTemp, com.polemarxos.phonevitals.core.WItem.Ram), header = false), vals, 42, false, 234f to 270f, {}) { saved = it }
            }
        }
        val from = compose.onNodeWithTag("tile_bt").fetchSemanticsNode().boundsInRoot.center
        val to = compose.onNodeWithTag("tile_ram").fetchSemanticsNode().boundsInRoot.center
        compose.onNodeWithTag("tile_bt").performTouchInput {
            down(center); advanceEventTime(900)
            val d = to - from
            repeat(10) { moveBy(d / 10f) }
            up()
        }
        compose.waitForIdle()
        compose.onNodeWithTag("save").performClick()
        val order = saved?.items?.map { it.key }
        org.junit.Assert.assertEquals(listOf("ct", "gt", "ram", "bt"), order)
    }

    /** The whole Monitor tab on a tall screen (battery ring, processor, history). */
    @Config(qualifiers = "w411dp-h1500dp-xxhdpi")
    @Test fun c12_monitor_tall() = shoot("build/layout/monitor_tall.png") { monitor(it) }

    /** The whole Battery usage tab on a tall screen. */
    @Config(qualifiers = "w411dp-h1500dp-xxhdpi")
    @Test fun c13_apps_tall() = shoot("build/layout/apps_tall.png") { apps(it) }

    /** The widget set-up screen. */
    @Test fun c9_widget_setup() {
        val vals = com.polemarxos.phonevitals.core.WValues(31.4f, 76, false, -420, -1.6f, 3910, 38f, 36f, 33f, 7_400_000_000L, 11_600_000_000L, 108_000_000_000L, 490_000_000_000L)
        compose.setContent {
            androidx.compose.material3.MaterialTheme(colorScheme = AppColors) {
                com.polemarxos.phonevitals.ui.WidgetSetup(com.polemarxos.phonevitals.core.WStyle(items = listOf(com.polemarxos.phonevitals.core.WItem.BatTemp, com.polemarxos.phonevitals.core.WItem.CpuTemp, com.polemarxos.phonevitals.core.WItem.GpuTemp, com.polemarxos.phonevitals.core.WItem.Ram, com.polemarxos.phonevitals.core.WItem.Storage, com.polemarxos.phonevitals.core.WItem.CamTemp), header = false), vals, 42, false, 198f to 290f, {}) {}
            }
        }
        compose.onRoot().captureRoboImage("build/layout/widget_setup.png")
    }

    /** The whole Bench page (ranking included) in one tall picture. */
    @Config(qualifiers = "w320dp-h2600dp-night-xhdpi")
    @Test fun c6_bench_all() = shoot("build/layout/bench_all.png", 1.3f) { bench(it) }

    @Config(qualifiers = "w320dp-h640dp-night-xhdpi")
    @Test fun c7_overlay() = shoot("build/layout/overlay.png", 1.3f) { monitor(it); it.tab = Tab.Overlay }

    @Test fun c8_overlay_normal() = shoot("build/layout/overlay_1x.png") { monitor(it); it.tab = Tab.Overlay }

    @Test fun b5_settings() = shoot("build/layout/settings.png", 1.3f) { it.showSettings = true }
}
