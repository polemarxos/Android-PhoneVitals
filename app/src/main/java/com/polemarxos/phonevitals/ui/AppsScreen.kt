package com.polemarxos.phonevitals.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.polemarxos.phonevitals.core.Analysis
import com.polemarxos.phonevitals.monitor.Apps
import com.polemarxos.phonevitals.monitor.Permissions

enum class AppSort(val label: String) { Heat("Hottest"), Time("Most used"), Drain("Most drain") }

@Composable
fun AppsScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    var sort by remember { mutableStateOf(AppSort.Heat) }
    val hot = vm.prefs.hotC
    val list = remember(vm.appStats, sort) {
        val l = vm.appStats.filter { it.ms >= 60_000L }
        when (sort) {
            AppSort.Heat -> l.sortedByDescending { it.avgTemp }
            AppSort.Time -> l.sortedByDescending { it.ms }
            AppSort.Drain -> l.sortedByDescending { it.avgDrainMa ?: 0 }
        }
    }
    val maxMs = list.maxOfOrNull { it.ms } ?: 1L
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!vm.perms.usage) {
                    Section("Usage access needed") {
                        Hint("PhoneVitals needs Usage access to know which app was open when the phone got hot or drained the battery.")
                        TextButton(onClick = { Permissions.openUsageAccess(ctx) }) { Text("Open Usage access") }
                    }
                }
                Choice(null, Range.entries, vm.range, { it.label }) { vm.selectRange(it) }
                Choice(null, AppSort.entries, sort, { it.label }) { sort = it }
                Hint("Average battery temperature and drain while each app was on screen. Apps used less than a minute are hidden.")
            }
        }
        if (list.isEmpty()) item {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                Hint(if (vm.perms.usage) "Nothing yet – use the phone for a while and come back." else "No app data without Usage access.")
            }
        }
        items(list, key = { it.app }) { a -> AppRow(a, maxMs, hot) }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppRow(a: Analysis.AppStat, maxMs: Long, hot: Int) {
    val ctx = LocalContext.current
    val icon = remember(a.app) { Apps.icon(ctx, a.app) }
    val name = remember(a.app) { Apps.label(ctx, a.app) }
    Section(name) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (icon != null) Image(icon.asImageBitmap(), null, Modifier.size(36.dp)) else Spacer(Modifier.size(36.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("${fmt1(a.avgTemp)} °C avg", color = tempColor(a.avgTemp, hot), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                    Text("max ${fmt1(a.maxTemp)}", color = tempColor(a.maxTemp, hot), style = MaterialTheme.typography.bodyMedium)
                    a.avgDrainMa?.let { Text("−$it mA", color = Sky, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                MiniBar(a.ms.toFloat() / maxMs, Green)
                Hint(durationText(a.ms) + " on screen" + (a.avgCpuTemp?.let { " · CPU ${fmt1(it)} °C" } ?: ""))
            }
        }
    }
}
