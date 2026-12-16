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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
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
                LaunchedEffect(Unit) { if (vm.range !in Range.USAGE) vm.selectRange(Range.H24) }
                Choice(null, Range.USAGE, vm.range, { it.label }) { vm.selectRange(it) }
                if (vm.range == Range.LastCharge) vm.rangeFrom?.let { Hint("Since " + sinceText(it)) }
                Choice(null, AppSort.entries, sort, { it.label }) { sort = it }
                if (totalMah >= 1) {
                    Section("While apps were on screen") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BigValue("${totalMah.toInt()} mAh", "Battery used", Green, Modifier.weight(1f))
                            BigValue(pct(totalMah, vm.capacityMah) ?: "–", "Of the battery", Sky, Modifier.weight(1f))
                            BigValue(durationText(list.sumOf { it.ms }), "On screen", Violet, Modifier.weight(1f))
                        }
                    }
                }
                Hint("Battery used = the phone's measured current while each app was on screen and the phone was off the charger. " +
                    "It includes the screen itself and anything running in the background at the time, so it's the cost of using that app, not of the app alone.")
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppRow(a: Analysis.AppStat, maxMah: Double, capacity: Int?) {
    val ctx = LocalContext.current
    val icon = remember(a.app) { Apps.icon(ctx, a.app) }
    val name = remember(a.app) { Apps.label(ctx, a.app) }
    Section(name) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (icon != null) Image(icon.asImageBitmap(), null, Modifier.size(36.dp)) else Spacer(Modifier.size(36.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(if (a.drainMah >= 1) "${a.drainMah.toInt()} mAh" else "–", color = Green, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                    pct(a.drainMah, capacity)?.takeIf { a.drainMah >= 1 }?.let { Text("$it of battery", color = Green, style = MaterialTheme.typography.bodyMedium) }
                    a.avgDrainMa?.let { Text("−$it mA", color = Sky, style = MaterialTheme.typography.bodyMedium, maxLines = 1) }
                }
                MiniBar((a.drainMah / maxMah).toFloat(), Green)
                Hint(durationText(a.ms) + " on screen" + if (a.avgDrainMa == null) " (all of it on the charger)" else "")
            }
        }
    }
}
