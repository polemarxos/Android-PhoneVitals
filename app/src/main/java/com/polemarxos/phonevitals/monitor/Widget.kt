package com.polemarxos.phonevitals.monitor

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.polemarxos.phonevitals.R
import com.polemarxos.phonevitals.core.Sample
import com.polemarxos.phonevitals.ui.MainActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Home-screen widget: battery temperature, CPU/GPU temperature, level and current.
 * The logger refreshes it at every sample; Android also asks every 30 minutes.
 */
class Widget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val s = LoggerService.latest ?: try { Sampler(context).read(withApp = false) } catch (_: Exception) { null }
        update(context, s, manager, ids)
    }

    companion object {
        private fun color(t: Float, hot: Int): Int = when {
            t >= hot -> 0xFFFF6B6B.toInt()
            t >= hot - 4 -> 0xFFFFC94A.toInt()
            else -> 0xFF22C55E.toInt()
        }

        fun update(ctx: Context, s: Sample?, manager: AppWidgetManager = AppWidgetManager.getInstance(ctx),
                   ids: IntArray = manager.getAppWidgetIds(ComponentName(ctx, Widget::class.java))) {
            if (ids.isEmpty()) return
            val hot = com.polemarxos.phonevitals.data.Prefs(ctx).hotC
            val v = RemoteViews(ctx.packageName, R.layout.widget)
            if (s != null) {
                v.setTextViewText(R.id.w_temp, String.format(Locale.US, "%.1f°", s.tempC))
                v.setTextColor(R.id.w_temp, color(s.tempC, hot))
                val chips = listOfNotNull(
                    s.cpuTempC?.let { String.format(Locale.US, "CPU %.0f°", it) },
                    s.gpuTempC?.let { String.format(Locale.US, "GPU %.0f°", it) },
                ).joinToString("  ")
                v.setTextViewText(R.id.w_chips, chips.ifEmpty { "Battery temperature" })
                v.setTextViewText(R.id.w_battery, String.format(Locale.US, "%d%%  %+d mA%s", s.level, s.currentMa, if (s.plugged) "  ⚡" else ""))
                v.setTextViewText(R.id.w_time, SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(s.t)))
            }
            val open = PendingIntent.getActivity(ctx, 20, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            v.setOnClickPendingIntent(R.id.w_root, open)
            manager.updateAppWidget(ids, v)
        }
    }
}
