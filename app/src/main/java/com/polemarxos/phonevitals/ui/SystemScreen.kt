package com.polemarxos.phonevitals.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.text.style.TextOverflow
import com.polemarxos.phonevitals.core.ThermalRules
import com.polemarxos.phonevitals.monitor.Thermal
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
        Sensors(vm)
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
            BigValue(h?.let { "$it%" } ?: "–", "Health", when { h == null -> MaterialTheme.colorScheme.onSurfaceVariant; h >= 85 -> Green; h >= 70 -> Amber; else -> Red }, Modifier.weight(1f))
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
            val on = com.polemarxos.phonevitals.core.Analysis.hoursLeft(now.level, vm.drainOn)
            val off = com.polemarxos.phonevitals.core.Analysis.hoursLeft(now.level, vm.drainOff)
            LabelRow("Time left, screen on", on?.let { durationText((it * 3_600_000).toLong()) } ?: "needs more logging")
            LabelRow("Time left, screen off", off?.let { durationText((it * 3_600_000).toLong()) } ?: "needs more logging")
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

@Composable
private fun Sensors(vm: AppViewModel) {
    vm.prefsTick
    val list = vm.sensors
    var pick by remember { mutableStateOf<Thermal.Reading?>(null) }
    var all by remember { mutableStateOf(false) }
    val cpuSel = vm.prefs.cpuSensor; val gpuSel = vm.prefs.gpuSensor
    Section("Temperature sensors") {
        if (list.isEmpty()) {
            Hint("This phone doesn't let apps read its temperature sensors, so CPU and GPU temperature can't be shown. Battery temperature always works.")
            return@Section
        }
        Hint("CPU: " + (if (cpuSel.isEmpty()) "automatic (hottest real CPU sensor)" else cpuSel) +
            " · GPU: " + (if (gpuSel.isEmpty()) "automatic" else gpuSel) + ". Tap a sensor to use it instead.")
        val shown = if (all) list else list.filter { it.zone.kind == ThermalRules.Kind.Cpu || it.zone.kind == ThermalRules.Kind.Gpu || it.zone.kind == ThermalRules.Kind.Camera || it.zone.type == cpuSel || it.zone.type == gpuSel }
        shown.forEach { r ->
            val tag = when {
                r.zone.type == cpuSel -> "CPU ✓"; r.zone.type == gpuSel -> "GPU ✓"
                r.suspect || r.zone.kind == ThermalRules.Kind.Ignored -> "limit"
                r.zone.kind == ThermalRules.Kind.Cpu -> "CPU"; r.zone.kind == ThermalRules.Kind.Gpu -> "GPU"
                r.zone.kind == ThermalRules.Kind.Camera -> "camera"
                r.zone.kind == ThermalRules.Kind.Battery -> "battery"; else -> ""
            }
            Row(Modifier.fillMaxWidth().clickable { pick = r }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(r.zone.type, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(tag, Modifier.width(56.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(r.tempC?.let { "${fmt1(it)} °C" } ?: "–", Modifier.width(64.dp), style = MaterialTheme.typography.bodySmall,
                    color = if (r.suspect) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.secondary)
            }
        }
        TextButton(onClick = { all = !all }) { Text(if (all) "Show only CPU, GPU and camera" else "Show all ${list.size} sensors") }
        if (cpuSel.isNotEmpty() || gpuSel.isNotEmpty()) TextButton(onClick = { vm.chooseSensor(false, ""); vm.chooseSensor(true, "") }) { Text("Back to automatic") }
        Hint("“limit” sensors are trip points or throttling limits (often a fixed 95 °C), not temperatures, and are never used automatically.")
    }
    pick?.let { r ->
        AlertDialog(
            onDismissRequest = { pick = null },
            title = { Text(r.zone.type) },
            text = { Text("Now ${r.tempC?.let { fmt1(it) + " °C" } ?: "–"}. Use this sensor for:") },
            confirmButton = {
                Row {
                    TextButton(onClick = { vm.chooseSensor(false, r.zone.type); pick = null }) { Text("CPU") }
                    TextButton(onClick = { vm.chooseSensor(true, r.zone.type); pick = null }) { Text("GPU") }
                }
            },
            dismissButton = { TextButton(onClick = { pick = null }) { Text("Cancel") } },
        )
    }
}
