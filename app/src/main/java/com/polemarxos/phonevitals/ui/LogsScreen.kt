package com.polemarxos.phonevitals.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.polemarxos.phonevitals.core.Analysis
import com.polemarxos.phonevitals.core.Sample
import com.polemarxos.phonevitals.data.DayLog
import com.polemarxos.phonevitals.monitor.Apps
import java.util.Locale

/** The Logs tab: every logged day, newest first; tap a day for its summary, graphs and all its readings. */
@Composable
fun LogsScreen(vm: AppViewModel) {
    LaunchedEffect(Unit) { vm.loadDays() }
    BackHandler(enabled = vm.openDay != null) { vm.openDayAt(null) }
    val open = vm.openDay
    if (open == null) DayList(vm) else DayDetail(vm, open)
}

private fun dayTitle(start: Long): String {
    val today = DayLog.dayStart(System.currentTimeMillis())
    return when (start) {
        today -> "Today"
        DayLog.dayStart(today - 3_600_000L) -> "Yesterday"
        else -> dayText(start)
    }
}

@Composable
private fun DayList(vm: AppViewModel) {
    val hot = vm.prefs.hotC
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.padding(top = 12.dp)) {
                Hint("Every day the phone was logged. Detailed readings are kept for ${vm.prefs.retentionDays} days (Settings); each day's summary stays forever.")
            }
        }
        if (vm.days.isEmpty()) item {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { Hint("Nothing logged yet.") }
        }
        items(vm.days, key = { it.start }) { d ->
            val s = d.summary
            Section(dayTitle(d.start), Modifier.clickable { vm.openDayAt(d.start) }, action = {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }) {
                if (s == null) { Hint("No summary"); return@Section }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigValue(s.maxTemp?.let { "${fmt1(it)} °C" } ?: "–", "Hottest", s.maxTemp?.let { tempColor(it, hot) } ?: Orange, Modifier.weight(1f))
                    BigValue(durationText(s.screenOnMs), "Screen on", Sky, Modifier.weight(1f))
                    BigValue(s.drainPerHour?.let { String.format(Locale.US, "%.1f%%/h", it) } ?: "–", "Drain", Green, Modifier.weight(1f))
                }
                if (!d.detailed) Hint("Summary only – the detailed readings of this day were deleted.")
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun DayDetail(vm: AppViewModel, from: Long) {
    val ctx = LocalContext.current
    val to = vm.dayEnd(from)
    val hot = vm.prefs.hotC
    val idx = vm.days.indexOfFirst { it.start == from }
    val older = if (idx >= 0) vm.days.getOrNull(idx + 1)?.start else null
    val newer = if (idx > 0) vm.days[idx - 1].start else null
    var showAll by remember(from) { mutableStateOf(false) }
    val readings = vm.reportSamples
    val shownReadings = if (showAll) readings.asReversed() else readings.asReversed().take(60)

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.openDayAt(older) }, enabled = older != null) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Day before") }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(dayTitle(from), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                    Text("All days", Modifier.clickable { vm.openDayAt(null) }.padding(4.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                }
                IconButton(onClick = { vm.openDayAt(newer) }, enabled = newer != null) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next day") }
            }
        }
        val r = vm.report
        if (r == null || r.count == 0) {
            item { Section("Summary") { Hint("Nothing logged on this day.") } }
        } else {
            item { SummaryCard(r, hot) }
            if (vm.reportDetailed) item {
                Section("Through the day") {
                    val temps = buildList {
                        add(Series("Battery", readings.map { it.t to it.tempC }, Orange))
                        readings.mapNotNull { x -> x.cpuTempC?.let { x.t to it } }.takeIf { it.isNotEmpty() }?.let { add(Series("CPU", it, Red)) }
                        readings.mapNotNull { x -> x.gpuTempC?.let { x.t to it } }.takeIf { it.isNotEmpty() }?.let { add(Series("GPU", it, Violet)) }
                    }
                    LineChart(temps, from, to, { "${it.toInt()}°" })
                    LineChart(listOf(Series("Level", readings.map { it.t to it.level.toFloat() }, Green)), from, to, { "${it.toInt()}%" }, yMin = 0f, yMax = 100f, height = 110.dp)
                }
            }
            if (r.topApps.isNotEmpty()) item {
                Section("Most used apps") {
                    r.topApps.forEach { a ->
                        Row(Modifier.fillMaxWidth()) {
                            Text(Apps.label(ctx, a.app), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(durationText(a.ms), color = Sky, style = MaterialTheme.typography.bodyMedium)
                            Text("  ${fmt1(a.avgTemp)} °C", color = tempColor(a.avgTemp, hot), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            if (vm.reportDetailed) {
                item {
                    Text("Readings (${readings.size}, newest first)", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                }
                items(shownReadings, key = { it.t }) { x -> ReadingRow(x, hot) }
                if (!showAll && readings.size > 60) item {
                    OutlinedButton(onClick = { showAll = true }) { Text("Show all ${readings.size} readings") }
                }
            }
        }
        item {
            Section("Export") {
                Hint("Saves a CSV file (opens in Excel or Google Sheets) to ${AppViewModel.SAVE_FOLDER}.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.exportCsv(all = false) }, enabled = vm.reportDetailed) { Text("This day") }
                    OutlinedButton(onClick = { vm.exportCsv(all = true) }) { Text("Everything") }
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun SummaryCard(r: Analysis.Summary, hot: Int) {
    val ctx = LocalContext.current
    Section("Summary") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigValue(r.maxTemp?.let { "${fmt1(it)} °C" } ?: "–", "Hottest", r.maxTemp?.let { tempColor(it, hot) } ?: Orange, Modifier.weight(1f))
            BigValue(durationText(r.screenOnMs), "Screen on", Sky, Modifier.weight(1f))
            BigValue(r.drainPerHour?.let { String.format(Locale.US, "%.1f%%/h", it) } ?: "–", "Drain", Green, Modifier.weight(1f))
        }
        r.maxTempAt?.let { t -> LabelRow("Hottest moment", timeText(t) + (r.maxTempApp?.let { " · " + Apps.label(ctx, it) } ?: "")) }
        r.avgTemp?.let { LabelRow("Average temperature", "${fmt1(it)} °C" + (r.minTemp?.let { m -> " (lowest ${fmt1(m)})" } ?: "")) }
        r.maxCpuTemp?.let { LabelRow("Hottest CPU", "${fmt1(it)} °C") }
        r.maxGpuTemp?.let { LabelRow("Hottest GPU", "${fmt1(it)} °C") }
        LabelRow("Time above $hot °C", durationText(r.hotMs))
        LabelRow("Battery used", "${r.usedPct}%")
        LabelRow("Charged", "${r.chargedPct}% in ${durationText(r.chargingMs)} on the charger")
        r.maxChargeW?.let { LabelRow("Fastest charging", String.format(Locale.US, "%.1f W", it)) }
        LabelRow("Logged", durationText(r.loggedMs) + " · ${r.count} readings")
    }
}

@Composable
private fun ReadingRow(x: Sample, hot: Int) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(timeText(x.t), Modifier.width(52.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text("${x.level}%", Modifier.width(48.dp), style = MaterialTheme.typography.bodyMedium, color = Green)
            Text("${fmt1(x.tempC)} °C", Modifier.width(76.dp), style = MaterialTheme.typography.bodyMedium, color = tempColor(x.tempC, hot), maxLines = 1)
            Text(String.format(Locale.US, "%+d mA", x.currentMa), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Sky, maxLines = 1)
        }
        val extra = listOfNotNull(
            x.cpuTempC?.let { "CPU ${fmt1(it)}°" }, x.gpuTempC?.let { "GPU ${fmt1(it)}°" },
            if (x.plugged) "charging" else null, if (!x.screenOn) "screen off" else null, x.app?.let { Apps.label(ctx, it) },
        )
        if (extra.isNotEmpty()) Text(extra.joinToString(" · "), Modifier.padding(start = 52.dp), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        HorizontalDivider(Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
    }
}
