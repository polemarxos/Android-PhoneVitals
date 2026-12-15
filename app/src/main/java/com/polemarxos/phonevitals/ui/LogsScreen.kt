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
    if (open != null) { DayDetail(vm, open); return }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp)) {
            Choice(null, LogView.entries, vm.logView, { it.label }) { vm.selectLogView(it) }
        }
        when (vm.logView) {
            LogView.Days -> DayList(vm)
            LogView.Charges -> ChargeList(vm)
            LogView.Screen -> ScreenTime(vm)
            LogView.Wear -> BatteryWear(vm)
        }
    }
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
            Column(Modifier.padding(top = 4.dp)) {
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
                s.night?.let { n -> Hint("Night: −${n.usedPct}% in ${durationText(n.ms)} (" + String.format(Locale.US, "%.1f%%/h", n.perHour) + ")") }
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
            r.night?.let { n -> item { NightCard(n, vm.days.mapNotNull { it.summary?.night }.filter { it.start != n.start }) } }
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

@Composable
private fun NightCard(n: com.polemarxos.phonevitals.core.Night, others: List<com.polemarxos.phonevitals.core.Night>) {
    Section("Overnight drain") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigValue("−${n.usedPct}%", "Lost", Orange, Modifier.weight(1f))
            BigValue(String.format(Locale.US, "%.1f%%/h", n.perHour), "Per hour", Sky, Modifier.weight(1f))
            BigValue(durationText(n.ms), "Asleep", Violet, Modifier.weight(1f))
        }
        LabelRow("Screen off", "${timeText(n.start)} – ${timeText(n.end)}")
        n.avgMa?.let { LabelRow("Average current", "$it mA") }
        LabelRow("Average temperature", "${fmt1(n.avgTemp)} °C")
        val typical = others.map { it.perHour }.sorted().let { if (it.size >= 3) it[it.size / 2] else null }
        if (typical != null) {
            val verdict = when {
                n.perHour > typical * 1.5f + 0.3f -> "Higher than your usual night (" + String.format(Locale.US, "%.1f%%/h", typical) + ")"
                n.perHour < typical * 0.7f -> "Lower than your usual night (" + String.format(Locale.US, "%.1f%%/h", typical) + ")"
                else -> "About your usual night (" + String.format(Locale.US, "%.1f%%/h", typical) + ")"
            }
            LabelRow("Compared", verdict)
        }
        Hint("A healthy idle phone loses about 0.5–1% per hour. Android doesn't tell apps which other app used the battery in the background; " +
            "if a night is high, check Settings → Battery for apps that ran in the background, and the Apps tab for what was open before.")
    }
}

@Composable
private fun ChargeList(vm: AppViewModel) {
    val list = vm.charges
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (list.isNotEmpty()) {
                    val done = list.filter { !it.ongoing && it.ms > 0 }
                    Section("All charges") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BigValue("${list.size}", "Charges", Green, Modifier.weight(1f))
                            BigValue(done.maxOfOrNull { it.maxW }?.let { String.format(Locale.US, "%.1f W", it) } ?: "–", "Fastest", Violet, Modifier.weight(1f))
                            BigValue(done.map { it.maxTemp }.average().takeIf { !it.isNaN() }?.let { "${fmt1(it.toFloat())} °C" } ?: "–", "Avg hottest", Orange, Modifier.weight(1f))
                        }
                        val hotOnes = done.count { it.maxTemp >= vm.prefs.chargingHotC }
                        if (hotOnes > 0) Hint("$hotOnes of ${done.size} charges went above ${vm.prefs.chargingHotC} °C. Heat while charging wears the battery most.")
                    }
                } else Hint("No charges logged yet.")
            }
        }
        items(list, key = { it.start }) { c ->
            Section(dateTimeText(c.start) + if (c.ongoing) " · now" else "") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigValue("${c.startPct} → ${c.endPct}%", "+${c.added}%", Green, Modifier.weight(1.2f))
                    BigValue(String.format(Locale.US, "%.1f W", c.maxW), "Top speed", Violet, Modifier.weight(1f))
                    BigValue("${fmt1(c.maxTemp)} °C", "Hottest", tempColor(c.maxTemp, vm.prefs.chargingHotC + 2), Modifier.weight(1f))
                }
                val per = if (c.ms > 0 && c.added > 0) " · " + durationText(c.ms * 10 / c.added) + " per 10%" else ""
                Hint(durationText(c.ms) + " on " + plugName(c.plugType) + per + " · average ${fmt1(c.avgTemp)} °C")
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

private fun plugName(p: Int) = when (p) { 1 -> "charger"; 2 -> "USB"; 4 -> "wireless"; 8 -> "dock"; else -> "charger" }

@Composable
private fun ScreenTime(vm: AppViewModel) {
    val ctx = LocalContext.current
    var span by remember { mutableStateOf(7) }
    val today = DayLog.dayStart(System.currentTimeMillis())
    val byDay = vm.days.associateBy { it.start }
    // Days from oldest to today, with 0 for days without data.
    val starts = (span - 1 downTo 0).map { k -> DayLog.dayStart(today - k * 86_400_000L + 3_600_000L) }.distinct()
    val bars = starts.map { d -> d to ((byDay[d]?.summary?.screenOnMs ?: 0L) / 3_600_000f) }
    val withData = bars.filter { it.second > 0 }
    val apps = HashMap<String, Long>()
    starts.forEach { d -> byDay[d]?.summary?.topApps?.forEach { a -> apps[a.app] = (apps[a.app] ?: 0L) + a.ms } }
    val top = apps.entries.sortedByDescending { it.value }.take(10)
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice(null, listOf(7, 30), span, { if (it == 7) "7 days" else "30 days" }) { span = it }
                Section("Screen on per day") {
                    BarChart(bars.map { (d, h) -> java.text.SimpleDateFormat(if (span == 7) "EEE" else "d", Locale.getDefault()).format(java.util.Date(d)) to h }, Sky) { String.format(Locale.US, "%.1f h", it) }
                    if (withData.isNotEmpty()) {
                        val avg = withData.map { it.second }.average().toFloat()
                        LabelRow("Average", durationText((avg * 3_600_000).toLong()) + " a day")
                        LabelRow("Total", durationText((withData.sumOf { it.second.toDouble() } * 3_600_000).toLong()))
                        if (span == 7) {
                            val prev = (13 downTo 7).map { k -> DayLog.dayStart(today - k * 86_400_000L + 3_600_000L) }.mapNotNull { byDay[it]?.summary?.screenOnMs }
                            if (prev.isNotEmpty()) {
                                val a = withData.sumOf { it.second.toDouble() } * 3_600_000 / withData.size; val b = prev.average()
                                LabelRow("Week before", durationText(b.toLong()) + " a day" + if (b > 0) String.format(Locale.US, " (%+.0f%%)", (a - b) * 100 / b) else "")
                            }
                        }
                    } else Hint("No screen time logged in this period.")
                }
            }
        }
        if (top.isNotEmpty()) item {
            Section("Apps") {
                val max = top.first().value.toFloat()
                top.forEach { (app, ms) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(Apps.label(ctx, app), Modifier.width(120.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        MiniBar(ms / max, Sky, Modifier.weight(1f))
                        Text(durationText(ms), Modifier.width(84.dp).padding(start = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                    }
                }
                Hint("Counted from the app on screen at each reading (needs Usage access).")
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun BatteryWear(vm: AppViewModel) {
    val pts = vm.days.mapNotNull { d -> d.summary?.capacityMah?.let { d.start to it } }.sortedBy { it.first }
    val design = vm.designMah
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Section("Battery capacity over time") {
                    if (pts.size < 2) {
                        Hint("Needs a few days of logging. Each day the app estimates how much the battery holds from Android's charge counter; over weeks and months this shows the battery ageing.")
                    } else {
                        val from = pts.first().first; val to = maxOf(pts.last().first + 86_400_000L, from + 7 * 86_400_000L)
                        LineChart(listOf(Series("mAh", pts.map { it.first to it.second.toFloat() }, Green)), from, to, { "${it.toInt()}" },
                            xLabel = { java.text.SimpleDateFormat("d MMM", Locale.getDefault()).format(java.util.Date(it)) },
                            yMin = design?.let { it * 0.7f }, yMax = design?.toFloat(), joinGapMs = 14 * 86_400_000L)
                        // A week of estimates is less noisy than one day.
                        val firstWeek = pts.take(7).map { it.second }.average()
                        val lastWeek = pts.takeLast(7).map { it.second }.average()
                        LabelRow("First week", "${firstWeek.toInt()} mAh")
                        LabelRow("Last week", "${lastWeek.toInt()} mAh")
                        if (design != null && design > 0) {
                            LabelRow("Design", "$design mAh")
                            LabelRow("Health now", "${(lastWeek * 100 / design).toInt()}%")
                        }
                        val days = (pts.last().first - pts.first().first) / 86_400_000.0
                        if (days >= 30) {
                            val perMonth = (firstWeek - lastWeek) / days * 30 * 100 / (design ?: firstWeek.toInt())
                            LabelRow("Wear", String.format(Locale.US, "%.1f%% of the capacity per month", perMonth))
                        }
                    }
                    Hint("Daily estimates move up and down by a few percent; look at the trend over weeks. Typical batteries lose about 1% a month.")
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}
