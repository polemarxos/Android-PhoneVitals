package com.polemarxos.phonevitals.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.unit.dp
import com.polemarxos.phonevitals.sysinfo.SystemInfo
import java.util.Locale

@Composable
fun SystemScreen(vm: AppViewModel) {
    LaunchedEffect(vm.prefsTick) { vm.loadSystem() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BatteryHealth(vm)
        LiveCpu(vm)
        if (vm.info.isEmpty()) Hint("Reading system information…")
        vm.info.forEach { sec ->
            var all by remember(sec.title) { mutableStateOf(false) }
            val rows = if (all || sec.rows.size <= 10) sec.rows else sec.rows.take(8)
            Section(sec.title) {
                if (sec.rows.isEmpty()) Hint("Not available")
                rows.forEach { (k, v) -> LabelRow(k, v) }
                if (sec.rows.size > 10) TextButton(onClick = { all = !all }) { Text(if (all) "Show less" else "Show all ${sec.rows.size}") }
            }
        }
    }
}

@Composable
private fun BatteryHealth(vm: AppViewModel) {
    val b = vm.battery
    val now = vm.now
    Section("Battery health") {
        if (b == null) { Hint("Reading…"); return@Section }
        val h = b.healthPct
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigValue(h?.let { "$it%" } ?: "–", "Health (estimate)", when { h == null -> MaterialTheme.colorScheme.onSurfaceVariant; h >= 85 -> Green; h >= 70 -> Amber; else -> Red }, Modifier.weight(1f))
            BigValue(b.nowMah?.let { "$it mAh" } ?: "–", "Holds now", Sky, Modifier.weight(1f))
            BigValue(b.cycles?.toString() ?: "–", "Charge cycles", Violet, Modifier.weight(1f))
        }
        LabelRow("Design capacity", b.designMah?.let { "$it mAh" + if (b.designFromUser) " (typed in Settings)" else "" } ?: "Unknown – type it in Settings")
        LabelRow("Status", b.status + " · " + b.plug)
        LabelRow("Condition", b.health)
        LabelRow("Technology", b.technology)
        LabelRow("Temperature", "${fmt1(b.tempC)} °C")
        LabelRow("Voltage", String.format(Locale.US, "%.3f V", b.voltageMv / 1000.0))
        if (now != null && now.plugged) LabelRow("Charging power", String.format(Locale.US, "%.1f W (%d mA)", now.watts, now.currentMa))
        b.chargeTimeLeftMs?.let { LabelRow("Full in", durationText(it)) }
        if (now != null && !now.plugged) {
            val left = com.polemarxos.phonevitals.core.Analysis.hoursLeft(now.level, vm.drainRate)
            LabelRow("Time left", left?.let { "about " + durationText((it * 3_600_000).toLong()) + " at your recent use" } ?: "Needs about 30 min of logging off the charger")
        }
        Hint("Health compares what the battery holds now (from Android's charge counter, averaged over the last two weeks) with its design capacity. It gets more accurate the longer the app logs.")
    }
}

@Composable
private fun LiveCpu(vm: AppViewModel) {
    val cores = vm.cores
    if (cores.isEmpty()) return
    Section("CPU clocks (live)") {
        cores.forEach { c ->
            val frac = if (c.curKhz != null && c.maxKhz != null && c.maxKhz > 0) c.curKhz.toFloat() / c.maxKhz else 0f
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Core ${c.index}", Modifier.width(64.dp), style = MaterialTheme.typography.bodySmall)
                MiniBar(frac, Violet, Modifier.weight(1f))
                Text(c.curKhz?.let { SystemInfo.ghz(it) } ?: "off", Modifier.width(80.dp).padding(start = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
            }
        }
        vm.cpuLoad?.let { Hint("Average clock: $it% of the range") }
    }
}
