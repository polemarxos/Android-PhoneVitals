package com.polemarxos.phonevitals.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.polemarxos.phonevitals.core.Analysis
import com.polemarxos.phonevitals.monitor.Apps
import com.polemarxos.phonevitals.monitor.Permissions
import java.util.Locale

enum class AppSort(val label: String) { Battery("Most battery"), Time("Most time"), Rate("Highest drain") }

/** Battery usage: per app, the time on screen and the battery used meanwhile (off the charger). */
@Composable
fun AppsScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    var sort by remember { mutableStateOf(AppSort.Battery) }
    val list = remember(vm.appStats, sort) {
        val l = vm.appStats.filter { it.ms >= 60_000L }
        when (sort) {
            AppSort.Battery -> l.sortedByDescending { it.drainMah }
            AppSort.Time -> l.sortedByDescending { it.ms }
            AppSort.Rate -> l.sortedByDescending { it.avgDrainMa ?: 0 }
        }
    }
    val maxMah = list.maxOfOrNull { it.drainMah }?.takeIf { it > 0 } ?: 1.0
    val totalMah = list.sumOf { it.drainMah }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!vm.perms.usage) {
                    Section("Usage access needed") {
                        Hint("PhoneVitals needs Usage access to know which app was on screen.")
                        TextButton(onClick = { Permissions.openUsageAccess(ctx) }) { Text("Open Usage access") }
                    }
                }
                LaunchedEffect(Unit) { if (vm.range !in Range.USAGE) vm.selectRange(Range.LastCharge) }
                Choice(null, Range.USAGE, vm.range, { it.label }) { vm.selectRange(it) }
                if (vm.range == Range.LastCharge) vm.rangeFrom?.let { Hint("Since " + sinceText(it)) }
                Choice(null, AppSort.entries, sort, { it.label }) { sort = it }
                val dropPerHour = remember(vm.samples) { Analysis.drainPerHour(vm.samples) }
                // Screen-on time counted the same way as the widget and overlay: every reading with the screen on and
                // off the charger (lock screen included), not only the time an app was known to be on screen.
                val appsMs = list.sumOf { it.ms }
                val onScreenMs = remember(vm.samples, vm.since, vm.range) {
                    vm.since?.takeIf { vm.range == Range.LastCharge }?.screenOnMs ?: run {
                        val s = vm.samples
                        val d = Analysis.durations(s, vm.samplesTo, vm.prefs.intervalMin * 60_000L)
                        s.indices.sumOf { i -> if (s[i].screenOn && !s[i].plugged) d[i] else 0L }
                    }
                }
                val sc = vm.since.takeIf { vm.range == Range.LastCharge }
                val title = if (vm.range == Range.LastCharge) "Since last charge" else "In this period"
                data class T(val label: String, val value: String, val color: androidx.compose.ui.graphics.Color, val icon: androidx.compose.ui.graphics.vector.ImageVector)
                val stats = buildList {
                    add(T("Drop per hour", dropPerHour?.let { String.format(Locale.US, "%.1f%%", it) } ?: "–", Orange, Icons.AutoMirrored.Filled.TrendingDown))
                    add(T("Screen on", durationText(onScreenMs), Violet, Icons.Filled.PhoneAndroid))
                    if (sc != null) {
                        add(T("Battery used", "−${sc.usedPct}%", Orange, Icons.Filled.BatteryStd))
                        add(T("Deep sleep", sc.deepSleepMs?.let { durationText(it) } ?: "–", Sky, Icons.Filled.Bedtime))
                        if (sc.maxBat != null || sc.maxCpu != null) {
                            add(T("Max battery", sc.maxBat?.let { "${fmt1(it)}°" } ?: "–", tempColor(sc.maxBat ?: 0f, vm.prefs.hotC), Icons.Filled.Thermostat))
                            add(T("Max CPU", sc.maxCpu?.let { "${it.toInt()}°" } ?: "–", Red, Icons.Filled.Memory))
                        }
                    }
                    if (totalMah >= 1) {
                        add(T("Used by apps", "${totalMah.toInt()} mAh", Green, Icons.Filled.Apps))
                        add(T("Of a full charge", pct(totalMah, vm.capacityMah) ?: "–", Sky, Icons.Filled.PieChart))
                    }
                }
                Section(title, action = {
                    androidx.compose.material3.IconButton(onClick = {
                        val sub = if (vm.range == Range.LastCharge) vm.rangeFrom?.let { "Since " + sinceText(it) } else vm.range.label
                        runCatching {
                            ShareImage.share(ctx, ShareImage.render(title, sub, stats.map { ShareStat(it.label, it.value, it.color.toArgb()) }))
                        }.onFailure { com.polemarxos.phonevitals.data.DebugLog.e("Usage", "share stats failed", it) }
                    }) { androidx.compose.material3.Icon(Icons.Filled.Share, "Share as image", tint = MaterialTheme.colorScheme.primary) }
                }) {
                    val tiles = stats.map { t -> @Composable { m: Modifier -> StatTile(t.label, t.value, t.color, m, t.icon) } }
                    tiles.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { it(Modifier.weight(1f)) }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    Hint(buildString {
                        append("Drop per hour: how fast the battery % fell while off the charger, screen on and off. ")
                        append("Screen on: all the time the screen was on off the charger, lock screen included (the same as the widget); apps below add up to ${durationText(appsMs)}. ")
                        if (appsMs > 0 && totalMah >= 1 && vm.capacityMah != null)
                            append("With the screen on it fell about ${String.format(Locale.US, "%.1f", totalMah * 100 / vm.capacityMah!! / (appsMs / 3_600_000.0))}% per hour. ")
                        append(vm.capacityMah?.let { "Of a full charge: the mAh as a share of your battery's capacity ($it mAh)." }
                            ?: "Of a full charge needs the battery's capacity: it is measured after a charge, or type it in Settings → Battery.")
                    })
                }
                Hint("Each app: battery used while it was on screen and the phone was off the charger, measured from the phone's whole current, so it includes the screen and anything running in the background at the time. %/h is how fast the battery fell while using it.")
            }
        }
        if (list.isEmpty()) item {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                Hint(if (vm.perms.usage) "Nothing yet – use the phone for a while and come back." else "No app data without Usage access.")
            }
        }
        items(list, key = { it.app }) { a -> AppRow(a, maxMah, vm.capacityMah) }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

private fun pct(mah: Double, capacity: Int?): String? =
    if (capacity == null || capacity <= 0) null else String.format(Locale.US, "%.1f%%", mah * 100 / capacity)

@Composable
private fun AppRow(a: Analysis.AppStat, maxMah: Double, capacity: Int?) {
    val ctx = LocalContext.current
    val icon = remember(a.app) { Apps.icon(ctx, a.app) }
    val name = remember(a.app) { Apps.label(ctx, a.app) }
    androidx.compose.material3.Surface(Modifier.fillMaxWidth(), shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (icon != null) Image(icon.asImageBitmap(), null, Modifier.size(40.dp)) else Spacer(Modifier.size(40.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(if (a.drainMah >= 1) "${a.drainMah.toInt()} mAh" else "–", style = MaterialTheme.typography.titleSmall, color = Green, fontWeight = FontWeight.SemiBold)
                }
                MiniBar((a.drainMah / maxMah).toFloat(), Green)
                val parts = buildList {
                    add(durationText(a.ms) + " on screen" + if (a.avgDrainMa == null) " (on the charger)" else "")
                    a.avgDrainMa?.let { ma -> if (capacity != null && capacity > 0) add(String.format(Locale.US, "−%.1f%%/h", ma * 100.0 / capacity)); add("−$ma mA") }
                    pct(a.drainMah, capacity)?.takeIf { a.drainMah >= 1 }?.let { add("$it of a charge") }
                }
                Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
