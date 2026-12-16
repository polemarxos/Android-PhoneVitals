package com.polemarxos.phonevitals.monitor

import android.app.ActivityManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.view.View
import android.widget.RemoteViews
import com.polemarxos.phonevitals.R
import com.polemarxos.phonevitals.core.Sample
import com.polemarxos.phonevitals.core.WItem
import com.polemarxos.phonevitals.core.WStyle
import com.polemarxos.phonevitals.core.WValues
import com.polemarxos.phonevitals.core.WidgetTiles
import com.polemarxos.phonevitals.data.Prefs
import com.polemarxos.phonevitals.data.WidgetPrefs
import com.polemarxos.phonevitals.ui.MainActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Home-screen widget, from 1 × 1 to 4 × 3 cells: tiles with the values chosen for it (battery, CPU, GPU, camera,
 * power, RAM, storage…), in its theme or own colours and opacity. Each widget has its own style (set up when it is
 * added, or later with a long press → settings). The logger refreshes it; Android also asks every 30 minutes.
 */
class Widget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        update(context, current(context), manager, ids)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) {
        com.polemarxos.phonevitals.data.DebugLog.init(context)
        com.polemarxos.phonevitals.data.DebugLog.i("Widget", "widget $id resized to ${newOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)} × ${newOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)} dp")
        update(context, current(context), manager, intArrayOf(id))
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REFRESH) {
            // Tap action "Refresh": a fresh reading at once
            val s = try { Sampler(context).read(withApp = false) } catch (_: Exception) { null }
            rateAt = 0L
            update(context, s ?: current(context))
            return
        }
        super.onReceive(context, intent)
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        val wp = WidgetPrefs(context)
        ids.forEach { wp.remove(it) }
    }

    companion object {
        private val TILE = intArrayOf(R.id.t1, R.id.t2, R.id.t3, R.id.t4, R.id.t5, R.id.t6, R.id.t7, R.id.t8, R.id.t9, R.id.t10, R.id.t11, R.id.t12, R.id.t13, R.id.t14, R.id.t15, R.id.t16)
        private val TITLE = intArrayOf(R.id.t1_t, R.id.t2_t, R.id.t3_t, R.id.t4_t, R.id.t5_t, R.id.t6_t, R.id.t7_t, R.id.t8_t, R.id.t9_t, R.id.t10_t, R.id.t11_t, R.id.t12_t, R.id.t13_t, R.id.t14_t, R.id.t15_t, R.id.t16_t)
        private val VALUE = intArrayOf(R.id.t1_v, R.id.t2_v, R.id.t3_v, R.id.t4_v, R.id.t5_v, R.id.t6_v, R.id.t7_v, R.id.t8_v, R.id.t9_v, R.id.t10_v, R.id.t11_v, R.id.t12_v, R.id.t13_v, R.id.t14_v, R.id.t15_v, R.id.t16_v)
        private val BAR = intArrayOf(R.id.t1_b, R.id.t2_b, R.id.t3_b, R.id.t4_b, R.id.t5_b, R.id.t6_b, R.id.t7_b, R.id.t8_b, R.id.t9_b, R.id.t10_b, R.id.t11_b, R.id.t12_b, R.id.t13_b, R.id.t14_b, R.id.t15_b, R.id.t16_b)
        private val ROW = intArrayOf(R.id.r1, R.id.r2, R.id.r3, R.id.r4)
        private val ICON = intArrayOf(R.id.t1_i, R.id.t2_i, R.id.t3_i, R.id.t4_i, R.id.t5_i, R.id.t6_i, R.id.t7_i, R.id.t8_i, R.id.t9_i, R.id.t10_i, R.id.t11_i, R.id.t12_i, R.id.t13_i, R.id.t14_i, R.id.t15_i, R.id.t16_i)
        const val ACTION_REFRESH = "com.polemarxos.phonevitals.WIDGET_REFRESH"

        /** The icon of a tile, by its value's key. */
        fun iconOf(key: String): Int = when (key) {
            "bt" -> R.drawable.wi_temp; "bp", "hl" -> R.drawable.wi_battery; "w", "cs" -> R.drawable.wi_power; "ma" -> R.drawable.wi_current
            "v" -> R.drawable.wi_voltage; "ct", "ghz", "mcc", "mct" -> R.drawable.wi_cpu; "gt" -> R.drawable.wi_gpu; "cam" -> R.drawable.wi_camera
            "ram" -> R.drawable.wi_ram; "st" -> R.drawable.wi_storage; "so", "sot" -> R.drawable.wi_screen; "dr" -> R.drawable.wi_drop
            "dsc", "dst" -> R.drawable.wi_sleep; "mbc", "mbt" -> R.drawable.wi_temp; "net" -> R.drawable.wi_net
            else -> R.drawable.wi_clock
        }

        private val netMeter = Live.NetMeter()

        /** Battery capacity (mAh): typed in Settings, else measured from charging, else Android's design value. */
        fun capacity(ctx: Context): Int? {
            val p = Prefs(ctx)
            return p.designMah.takeIf { it > 0 } ?: p.capacityEst.takeIf { it > 0 } ?: com.polemarxos.phonevitals.sysinfo.SystemInfo.designCapacity(ctx)
        }

        /** Measured capacity as a share of the design capacity; null until both are known. */
        fun healthPct(ctx: Context): Int? {
            val p = Prefs(ctx)
            val measured = p.capacityEst.takeIf { it > 0 } ?: return null
            val design = p.designMah.takeIf { it > 0 } ?: com.polemarxos.phonevitals.sysinfo.SystemInfo.designCapacity(ctx) ?: return null
            return (measured * 100 / design).coerceIn(1, 120)
        }

        /** Recent drain in %/h, worked out from the log at most every 10 minutes. */
        @Volatile private var rate: Float? = null
        @Volatile private var rateAt = 0L

        private fun drainRate(ctx: Context): Float? {
            val now = System.currentTimeMillis()
            if (now - rateAt < 10 * 60_000L) return rate
            rateAt = now
            rate = try {
                val db = com.polemarxos.phonevitals.data.Db.get(ctx)
                val s6 = db.samples(now - 6 * 3_600_000L, now + 1) + LoggerService.pendingSnapshot()
                com.polemarxos.phonevitals.core.Analysis.drainPerHour(s6.sortedBy { it.t })
                    ?: com.polemarxos.phonevitals.core.Analysis.drainPerHour((db.samples(now - 86_400_000L, now + 1) + LoggerService.pendingSnapshot()).sortedBy { it.t })
            } catch (_: Exception) { null }
            return rate
        }

        /** Minutes until full (Android's estimate) while charging, or until empty at the recent drain. */
        private fun minutesLeft(ctx: Context, s: Sample?): Int? {
            s ?: return null
            if (s.plugged) {
                val ms = try { ctx.getSystemService(android.os.BatteryManager::class.java)?.computeChargeTimeRemaining() ?: -1L } catch (_: Exception) { -1L }
                return if (ms > 0) (ms / 60_000L).toInt() else null
            }
            val h = com.polemarxos.phonevitals.core.Analysis.hoursLeft(s.level, drainRate(ctx)) ?: return null
            return (h * 60).toInt().coerceAtMost(30 * 1440)
        }

        /** The generated layout with [cols] × [rows] tiles. */
        fun layoutOf(cols: Int, rows: Int): Int = when ("${cols}x$rows") {
            "1x1" -> R.layout.widget_grid_1x1; "1x2" -> R.layout.widget_grid_1x2; "1x3" -> R.layout.widget_grid_1x3; "1x4" -> R.layout.widget_grid_1x4
            "2x1" -> R.layout.widget_grid_2x1; "2x2" -> R.layout.widget_grid_2x2; "2x3" -> R.layout.widget_grid_2x3; "2x4" -> R.layout.widget_grid_2x4
            "3x1" -> R.layout.widget_grid_3x1; "3x2" -> R.layout.widget_grid_3x2; "3x3" -> R.layout.widget_grid_3x3; "3x4" -> R.layout.widget_grid_3x4
            "4x1" -> R.layout.widget_grid_4x1; "4x2" -> R.layout.widget_grid_4x2; "4x3" -> R.layout.widget_grid_4x3; else -> R.layout.widget_grid_4x4
        }

        private fun current(ctx: Context): Sample? = LoggerService.latest ?: try { Sampler(ctx).read(withApp = false) } catch (_: Exception) { null }

        /** Reads what the widgets need (camera, RAM and storage only when a widget shows them). */
        fun values(ctx: Context, s: Sample?, need: Set<WItem>): WValues {
            val cam = if (WItem.CamTemp in need) try { Thermal.temps().camera } catch (_: Exception) { null } else null
            val ram = if (WItem.Ram in need) try {
                val mi = ActivityManager.MemoryInfo().also { ctx.getSystemService(ActivityManager::class.java)?.getMemoryInfo(it) }
                if (mi.totalMem > 0) (mi.totalMem - mi.availMem) to mi.totalMem else null
            } catch (_: Exception) { null } else null
            val st = if (WItem.Storage in need) try {
                val f = StatFs(Environment.getDataDirectory().path)
                if (f.totalBytes > 0) (f.totalBytes - f.availableBytes) to f.totalBytes else null
            } catch (_: Exception) { null } else null
            val sinceKeys = setOf(WItem.ScreenOn, WItem.Drain, WItem.SinceTime, WItem.SleepC, WItem.MaxBatC, WItem.MaxCpuC)
            val todayKeys = setOf(WItem.ScreenToday, WItem.SleepToday, WItem.MaxBatT, WItem.MaxCpuT)
            val since = if (need.any { it in sinceKeys }) ChargeStats.get(ctx) else null
            val today = if (need.any { it in todayKeys }) ChargeStats.today(ctx) else null
            val net = if (WItem.Network in need) netMeter.read() else null
            val cap = capacity(ctx)
            fun min(ms: Long?) = ms?.let { (it / 60_000L).toInt() }
            return WValues(
                screenOnMin = since?.let { (it.screenOnMs / 60_000L).toInt() }, drainPerHour = since?.perHour,
                sinceMin = since?.let { min(System.currentTimeMillis() - it.start) }, sleepMin = min(since?.deepSleepMs), maxBat = since?.maxBat, maxCpu = since?.maxCpu,
                screenTodayMin = today?.let { min(it.screenOnMs) }, sleepTodayMin = min(today?.deepSleepMs), maxBatToday = today?.maxBat, maxCpuToday = today?.maxCpu,
                healthPct = if (WItem.Health in need) healthPct(ctx) else null,
                chargePctH = if (s?.plugged == true && cap != null && s.currentMa > 0) s.currentMa * 100f / cap else null,
                cpuGhz = if (WItem.CpuClock in need) Live.cpuGhz() else null, uptimeMin = min(Live.uptimeMs()),
                netDown = net?.first, netUp = net?.second,
                minutesLeft = if (WItem.TimeLeft in need) minutesLeft(ctx, s) else null,
                batTemp = s?.tempC, batPct = s?.level, charging = s?.plugged == true, currentMa = s?.currentMa, watts = s?.watts,
                voltageMv = s?.voltageMv, cpuTemp = s?.cpuTempC, gpuTemp = s?.gpuTempC, camTemp = cam, ramUsed = ram?.first, ramTotal = ram?.second, stUsed = st?.first, stTotal = st?.second,
            )
        }

        /** "7.4 GB", "5 h 20 m": units and letters smaller than the numbers. */
        fun styled(value: String): CharSequence {
            val runs = WidgetTiles.runs(value)
            if (runs.none { it.second }) return value
            val sb = android.text.SpannableStringBuilder()
            for ((t, small) in runs) {
                val start = sb.length; sb.append(t)
                if (small) sb.setSpan(android.text.style.RelativeSizeSpan(WidgetTiles.UNIT_SCALE), start, sb.length, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            return sb
        }

        /** Lays the widget out for its size ([wDp] × [hDp] dp): every chosen value, in the grid where they read best. */
        fun grid(ctx: Context, style: WStyle, vals: WValues, wDp: Float, hDp: Float): com.polemarxos.phonevitals.core.WGrid {
            val st = style.resolved()
            return com.polemarxos.phonevitals.core.WLayout.choose(WidgetTiles.tiles(st.items, vals, Prefs(ctx).hotC, st), wDp, hDp, st)
        }

        /** Fills the layout of [g] with the tiles, colours and text sizes. */
        @JvmStatic internal fun fill(ctx: Context, v: RemoteViews, g: com.polemarxos.phonevitals.core.WGrid, style: WStyle, vals: WValues, time: Long?, id: Int = 0) {
            val st = style.resolved()
            v.setImageViewResource(R.id.w_bg, if (st.rounded) R.drawable.widget_shape_round else R.drawable.widget_shape_square)
            v.setInt(R.id.w_bg, "setColorFilter", st.bg or (0xFF shl 24))
            v.setInt(R.id.w_bg, "setImageAlpha", st.alpha.coerceIn(0, 100) * 255 / 100)
            val tiles = g.tiles; val icons = g.icons
            val dip = android.util.TypedValue.COMPLEX_UNIT_DIP
            val valueDp = g.valueDp; val titleDp = g.titleDp
            val accent = ColorStateList.valueOf(st.accent)
            for (i in 0 until g.slots) {
                val t = tiles.getOrNull(i)
                if (t == null) { v.setViewVisibility(TILE[i], View.GONE); continue }
                v.setViewVisibility(TILE[i], View.VISIBLE)
                v.setTextViewText(TITLE[i], t.title)
                v.setTextViewTextSize(TITLE[i], dip, titleDp)
                if (icons) {
                    v.setViewVisibility(ICON[i], View.VISIBLE)
                    v.setImageViewResource(ICON[i], iconOf(t.key))
                    v.setInt(ICON[i], "setColorFilter", st.accent)
                } else v.setViewVisibility(ICON[i], View.GONE)
                v.setTextColor(TITLE[i], st.dimText())
                v.setTextViewText(VALUE[i], styled(t.value))
                v.setTextViewTextSize(VALUE[i], dip, valueDp)
                v.setTextColor(VALUE[i], if (st.warn && t.warn == 2) WidgetTiles.HOT else if (st.warn && t.warn == 1) WidgetTiles.WARM else st.text)
                if (st.bars && t.pct != null) {
                    v.setViewVisibility(BAR[i], View.VISIBLE)
                    v.setProgressBar(BAR[i], 100, t.pct.coerceIn(0, 100), false)
                    if (Build.VERSION.SDK_INT >= 31) v.setColorStateList(BAR[i], "setProgressTintList", accent)
                } else v.setViewVisibility(BAR[i], View.GONE)
            }
            for (r in 0 until g.rows) v.setViewVisibility(ROW[r], if (tiles.size > r * g.cols) View.VISIBLE else View.GONE)
            v.setViewVisibility(R.id.w_head, if (g.header) View.VISIBLE else View.GONE)
            if (g.header) {
                v.setTextColor(R.id.w_title, st.text)
                v.setInt(R.id.w_icon, "setColorFilter", st.accent)
                v.setTextViewText(R.id.w_status, if (!vals.charging) "" else if (g.wide) "⚡ Charging" else "⚡")
                v.setTextColor(R.id.w_status, st.accent)
                v.setTextViewText(R.id.w_time, time?.let { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(it)) } ?: "")
                v.setTextColor(R.id.w_time, st.dimText())
            }
            val tap = tapIntent(ctx, st.tap, id)
            v.setOnClickPendingIntent(R.id.w_root, tap)
            // Every tile gets its click set each time: a launcher re-applies a new layout over the old views, and a
            // tile would otherwise keep the action it had before (e.g. still opening a screen after switching to
            // "Turns the overlay on/off").
            for (i in 0 until g.slots) {
                val t = tiles.getOrNull(i) ?: continue
                v.setOnClickPendingIntent(TILE[i], if (st.tap == WStyle.TAP_TILE) openScreen(ctx, com.polemarxos.phonevitals.core.TileTarget.of(t.key)) else tap)
            }
        }

        /** Sizes (dp) the widget gets a ready-made layout for, so the launcher can switch at once while resizing. */
        private val BUCKETS = listOf(40f, 110f, 180f, 250f).flatMap { w -> listOf(40f, 110f, 180f, 250f).map { h -> w to h } }
            .filter { (w, h) -> !(w == 40f && h == 250f) && !(w == 250f && h == 40f) }

        private fun views(ctx: Context, style: WStyle, vals: WValues, time: Long?, manager: AppWidgetManager, id: Int): RemoteViews {
            fun rv(w: Float, h: Float): RemoteViews {
                val g = grid(ctx, style, vals, w, h)
                return RemoteViews(ctx.packageName, layoutOf(g.cols, g.rows)).also { fill(ctx, it, g, style, vals, time, id) }
            }
            if (Build.VERSION.SDK_INT >= 31) {
                // Android 12+: one layout per size; the launcher shows the biggest one that fits, also while resizing,
                // without waiting for us. The widget's own current sizes are added for the best fit.
                val real = try {
                    @Suppress("DEPRECATION")
                    manager.getAppWidgetOptions(id).getParcelableArrayList<android.util.SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                } catch (_: Exception) { null }
                val sizes = LinkedHashMap<android.util.SizeF, RemoteViews>()
                real?.take(2)?.forEach { if (it.width > 0 && it.height > 0) sizes[it] = rv(it.width, it.height) }
                for ((w, h) in BUCKETS) {
                    if (sizes.size >= 16) break
                    val k = android.util.SizeF(w, h)
                    if (k !in sizes) sizes[k] = rv(w, h)
                }
                return RemoteViews(sizes)
            }
            val (w, h) = sizeDp(manager, id)
            return rv(w, h)
        }

        /** Opens the app on one screen (see [com.polemarxos.phonevitals.core.TileTarget]). */
        private fun openScreen(ctx: Context, target: String): PendingIntent =
            PendingIntent.getActivity(ctx, 30 + target.hashCode() % 50, Intent(ctx, MainActivity::class.java)
                .setAction(MainActivity.ACTION_OPEN).putExtra(MainActivity.EXTRA_SCREEN, target).setData(android.net.Uri.parse("phonevitals://open/$target"))
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        /** What a tap on the widget does (chosen for each widget). */
        private fun tapIntent(ctx: Context, tap: Int, id: Int): PendingIntent {
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            return when (tap) {
                WStyle.TAP_REFRESH -> PendingIntent.getBroadcast(ctx, 21, Intent(ctx, Widget::class.java).setAction(ACTION_REFRESH), flags)
                // Android lets a widget tap start the overlay (a foreground service)
                WStyle.TAP_OVERLAY -> PendingIntent.getForegroundService(ctx, 22, Intent(ctx, OverlayService::class.java).setAction(OverlayService.ACTION_TOGGLE), flags)
                WStyle.TAP_SETTINGS -> PendingIntent.getActivity(ctx, 1000 + id, Intent(ctx, com.polemarxos.phonevitals.ui.WidgetConfigActivity::class.java)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).setData(android.net.Uri.parse("phonevitals://widget/$id")), flags)
                else -> PendingIntent.getActivity(ctx, 20, Intent(ctx, MainActivity::class.java), flags)
            }
        }

        /** The widget's size on screen in dp (portrait: the narrow width and the tall height). */
        fun sizeDp(manager: AppWidgetManager, id: Int): Pair<Float, Float> {
            val o = try { manager.getAppWidgetOptions(id) } catch (_: Exception) { null }
            val w = o?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
            val h = o?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0
            return (if (w > 0) w.toFloat() else 150f) to (if (h > 0) h.toFloat() else 150f)
        }

        fun update(ctx: Context, s: Sample?, manager: AppWidgetManager = AppWidgetManager.getInstance(ctx),
                   ids: IntArray = manager.getAppWidgetIds(ComponentName(ctx, Widget::class.java))) {
            if (ids.isEmpty()) return
            val wp = WidgetPrefs(ctx)
            val styles = ids.associateWith { wp.get(it) }
            val vals = values(ctx, s, styles.values.flatMap { it.items }.toSet())
            com.polemarxos.phonevitals.data.DebugLog.init(ctx)
            for (id in ids) try { manager.updateAppWidget(id, views(ctx, styles.getValue(id), vals, s?.t, manager, id)) } catch (e: Exception) { com.polemarxos.phonevitals.data.DebugLog.e("Widget", "update of widget $id failed", e) }
        }

        /** Redraws every widget at once (after its style changed). */
        fun refresh(ctx: Context) = update(ctx, current(ctx))
    }
}
