package com.polemarxos.phonevitals.monitor

import android.app.ActivityManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.util.SizeF
import android.widget.RemoteViews
import com.polemarxos.phonevitals.R
import com.polemarxos.phonevitals.core.Sample
import com.polemarxos.phonevitals.sysinfo.SystemInfo
import com.polemarxos.phonevitals.ui.MainActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Home-screen widget: battery, CPU and GPU temperature, level, current and power; when it is tall enough also RAM and
 * storage use with bars. The logger refreshes it; Android also asks every 30 minutes.
 */
class Widget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        update(context, current(context), manager, ids)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) {
        update(context, current(context), manager, intArrayOf(id))
    }

    companion object {
        private fun current(ctx: Context): Sample? = LoggerService.latest ?: try { Sampler(ctx).read(withApp = false) } catch (_: Exception) { null }

        private fun color(t: Float, hot: Int): Int = when {
            t >= hot -> 0xFFFF6B6B.toInt()
            t >= hot - 4 -> 0xFFFFC94A.toInt()
            else -> 0xFF22C55E.toInt()
        }

        @JvmStatic internal fun fill(ctx: Context, v: RemoteViews, s: Sample?, tall: Boolean) {
            val hot = com.polemarxos.phonevitals.data.Prefs(ctx).hotC
            if (s != null) {
                v.setTextViewText(R.id.w_temp, String.format(Locale.US, "%.1f°", s.tempC))
                v.setTextColor(R.id.w_temp, color(s.tempC, hot))
                val chips = listOfNotNull(
                    s.cpuTempC?.let { String.format(Locale.US, "CPU %.0f°", it) },
                    s.gpuTempC?.let { String.format(Locale.US, "GPU %.0f°", it) },
                ).joinToString("   ")
                v.setTextViewText(R.id.w_chips, chips.ifEmpty { if (tall) "CPU/GPU hidden by the phone" else "Battery temperature" })
                if (tall) {
                    v.setTextViewText(R.id.w_battery, String.format(Locale.US, "%d%%%s", s.level, if (s.plugged) "  ⚡ charging" else ""))
                    v.setTextViewText(R.id.w_power, String.format(Locale.US, "%+d mA · %.1f W", s.currentMa, kotlin.math.abs(s.watts)))
                } else {
                    v.setTextViewText(R.id.w_battery, String.format(Locale.US, "%d%%  %+d mA%s", s.level, s.currentMa, if (s.plugged) "  ⚡" else ""))
                }
                v.setTextViewText(R.id.w_time, SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(s.t)))
            }
            if (tall) {
                try {
                    val mi = ActivityManager.MemoryInfo().also { ctx.getSystemService(ActivityManager::class.java)?.getMemoryInfo(it) }
                    val used = mi.totalMem - mi.availMem
                    val pct = if (mi.totalMem > 0) (used * 100 / mi.totalMem).toInt() else 0
                    v.setTextViewText(R.id.w_ram, "RAM  ${SystemInfo.bytes(used)} / ${SystemInfo.bytes(mi.totalMem)}  ($pct%)")
                    v.setProgressBar(R.id.w_ram_bar, 100, pct, false)
                } catch (_: Exception) {}
                try {
                    val st = StatFs(Environment.getDataDirectory().path)
                    val used = st.totalBytes - st.availableBytes
                    val pct = if (st.totalBytes > 0) (used * 100 / st.totalBytes).toInt() else 0
                    v.setTextViewText(R.id.w_storage, "Storage  ${SystemInfo.bytes(used)} / ${SystemInfo.bytes(st.totalBytes)}  ($pct%)")
                    v.setProgressBar(R.id.w_storage_bar, 100, pct, false)
                } catch (_: Exception) {}
            }
            val open = PendingIntent.getActivity(ctx, 20, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            v.setOnClickPendingIntent(R.id.w_root, open)
        }

        private fun views(ctx: Context, s: Sample?, manager: AppWidgetManager, id: Int): RemoteViews {
            val small = RemoteViews(ctx.packageName, R.layout.widget).also { fill(ctx, it, s, false) }
            val tall = RemoteViews(ctx.packageName, R.layout.widget_tall).also { fill(ctx, it, s, true) }
            if (Build.VERSION.SDK_INT >= 31) {
                // The launcher picks the layout that fits the widget's size.
                return RemoteViews(mapOf(SizeF(100f, 60f) to small, SizeF(100f, 190f) to tall))
            }
            val h = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
            return if (h >= 190) tall else small
        }

        fun update(ctx: Context, s: Sample?, manager: AppWidgetManager = AppWidgetManager.getInstance(ctx),
                   ids: IntArray = manager.getAppWidgetIds(ComponentName(ctx, Widget::class.java))) {
            for (id in ids) manager.updateAppWidget(id, views(ctx, s, manager, id))
        }
    }
}
