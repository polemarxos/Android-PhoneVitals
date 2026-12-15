package com.polemarxos.phonevitals.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.polemarxos.phonevitals.monitor.Apps
import java.util.Locale

@Composable
fun ReportsScreen(vm: AppViewModel) {
    LaunchedEffect(vm.reportDay) { vm.loadReport() }
    val ctx = LocalContext.current
    val from = vm.dayStart(vm.reportDay); val to = vm.dayEnd(vm.reportDay)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.selectReportDay(vm.reportDay + 1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Day before") }
            Text(when (vm.reportDay) { 0 -> "Today"; 1 -> "Yesterday"; else -> dayText(from) }, Modifier.weight(1f),
                textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = { vm.selectReportDay(vm.reportDay - 1) }, enabled = vm.reportDay > 0) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next day") }
        }
        val r = vm.report
        if (r == null || r.count == 0) {
            Section("Summary") { Hint("Nothing logged on this day.") }
        } else {
            Section("Summary") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigValue(r.maxTemp?.let { "${fmt1(it)} °C" } ?: "–", "Hottest", r.maxTemp?.let { tempColor(it, vm.prefs.hotC) } ?: Orange, Modifier.weight(1f))
                    BigValue(durationText(r.screenOnMs), "Screen on", Sky, Modifier.weight(1f))
                    BigValue(r.drainPerHour?.let { String.format(Locale.US, "%.1f%%/h", it) } ?: "–", "Drain", Green, Modifier.weight(1f))
                }
                r.maxTempAt?.let { t ->
                    LabelRow("Hottest moment", timeText(t) + (r.maxTempApp?.let { " · " + Apps.label(ctx, it) } ?: ""))
                }
                r.avgTemp?.let { LabelRow("Average temperature", "${fmt1(it)} °C" + (r.minTemp?.let { m -> " (lowest ${fmt1(m)})" } ?: "")) }
                LabelRow("Time above ${vm.prefs.hotC} °C", durationText(r.hotMs))
                LabelRow("Battery used", "${r.usedPct}%")
                LabelRow("Charged", "${r.chargedPct}% in ${durationText(r.chargingMs)} on the charger")
                r.maxChargeW?.let { LabelRow("Fastest charging", String.format(Locale.US, "%.1f W", it)) }
                LabelRow("Logged", durationText(r.loggedMs) + " · ${r.count} samples")
            }
            Section("Temperature through the day") {
                LineChart(listOf(Series("Battery", vm.reportSamples.map { it.t to it.tempC }, Orange)), from, to, { "${it.toInt()}°" })
                LineChart(listOf(Series("Level", vm.reportSamples.map { it.t to it.level.toFloat() }, Green)), from, to, { "${it.toInt()}%" }, yMin = 0f, yMax = 100f, height = 110.dp)
            }
            if (r.topApps.isNotEmpty()) {
                Section("Most used apps") {
                    r.topApps.forEach { a ->
                        Row(Modifier.fillMaxWidth()) {
                            Text(Apps.label(ctx, a.app), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Text(durationText(a.ms), color = Sky, style = MaterialTheme.typography.bodyMedium)
                            Text("  ${fmt1(a.avgTemp)} °C", color = tempColor(a.avgTemp, vm.prefs.hotC), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        Section("Export") {
            Hint("Saves a CSV file (opens in Excel or Google Sheets) to ${AppViewModel.SAVE_FOLDER}.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.exportCsv(all = false) }) { Text("This day") }
                OutlinedButton(onClick = { vm.exportCsv(all = true) }) { Text("Everything") }
            }
        }
    }
}
