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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.polemarxos.phonevitals.bench.FullResult
import com.polemarxos.phonevitals.bench.ThrottleResult
import com.polemarxos.phonevitals.core.Battery
import com.polemarxos.phonevitals.core.BenchMath
import com.polemarxos.phonevitals.core.ThermalRules
import java.util.Locale

@Composable
fun BenchScreen(vm: AppViewModel) {
    LaunchedEffect(Unit) { vm.loadBench() }
    val running = vm.benchPhase != null
    val view = LocalView.current
    DisposableEffect(running) {
        view.keepScreenOn = running
        onDispose { view.keepScreenOn = false }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (running) {
            Section("Running: ${vm.benchPhase}") {
                LinearProgressIndicator(progress = { vm.benchProgress }, Modifier.fillMaxWidth())
                Hint("Keep the app open. The phone gets warm and uses battery while the test runs.")
                val live = vm.liveThrottle
                if (live.isNotEmpty()) {
                    val last = live.last()
                    Hint("Score ${last.score} · battery ${fmt1(last.tempC)} °C" + (last.cpuTempC?.let { " · CPU ${fmt1(it)} °C" } ?: "") +
                        (last.gpuTempC?.let { " · GPU ${fmt1(it)} °C" } ?: "") + " · ${Battery.thermalName(last.thermal)}")
                    ThrottleCharts(live, vm.throttleMinutes)
                }
                OutlinedButton(onClick = { vm.cancelBench() }) { Text("Stop") }
            }
        } else {
            Section("Benchmark") {
                Hint("CPU (one core and all cores), graphics, memory and storage. Takes about a minute.")
                Button(onClick = { vm.runFull() }) { Text("Run benchmark") }
            }
            Section("Throttling test") {
                Hint("Full load on all cores. Shows when the phone slows down to cool off.")
                Choice("Length", listOf(5, 10, 15), vm.throttleMinutes, { "$it min" }) { vm.throttleMinutes = it }
                Button(onClick = { vm.runThrottle() }) { Text("Start throttling test") }
            }
        }
        val full = vm.fullResults
        if (full.isNotEmpty()) {
            val (id, r) = full.first()
            val prev = full.getOrNull(1)?.second
            Section("Last result · ${dateTimeText(r.t)}", action = { IconButton(onClick = { vm.deleteBench(id) }, enabled = !running) { Icon(Icons.Filled.Delete, "Delete") } }) {
                FullResultView(r, prev)
            }
        }
        val thr = vm.throttleResults
        if (thr.isNotEmpty()) {
            val (id, r) = thr.first()
            Section("Last throttling test · ${dateTimeText(r.t)}", action = { IconButton(onClick = { vm.deleteBench(id) }, enabled = !running) { Icon(Icons.Filled.Delete, "Delete") } }) {
                ThrottleView(r)
            }
        }
        if (full.size > 1) {
            Section("History") {
                full.forEach { (_, r) ->
                    Row(Modifier.fillMaxWidth()) {
                        Text(dateTimeText(r.t), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text("${r.total}", color = Green, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        if (thr.size > 1) {
            Section("Throttling history") {
                thr.forEach { (_, r) ->
                    val st = r.stability
                    Row(Modifier.fillMaxWidth()) {
                        Text("${dateTimeText(r.t)} · ${r.minutes} min", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(st?.let { "${it.percent}% · ${fmt1(it.maxTemp)} °C" } ?: "–", color = Sky)
                    }
                }
            }
        }
    }
}

@Composable
private fun FullResultView(r: FullResult, prev: FullResult?) {
    fun delta(now: Int, before: Int?): String {
        if (before == null || before == 0) return ""
        val d = (now - before) * 100.0 / before
        return if (kotlin.math.abs(d) < 1) "" else String.format(Locale.US, "  (%+.0f%%)", d)
    }
    Text("${r.total} points", style = MaterialTheme.typography.headlineSmall, color = Green, fontWeight = FontWeight.SemiBold)
    if (prev != null) Hint("Previous run: ${prev.total}" + delta(r.total, prev.total))
    LabelRow("CPU one core", "${r.cpuSingle}" + delta(r.cpuSingle, prev?.cpuSingle))
    LabelRow("CPU all cores", "${r.cpuMulti}" + delta(r.cpuMulti, prev?.cpuMulti))
    LabelRow("Graphics", r.gpu?.let { String.format(Locale.US, "%d  (%.0f fps at 1080p)", it, r.gpuFps ?: 0.0) + delta(it, prev?.gpu) } ?: "Not available")
    LabelRow("Memory", String.format(Locale.US, "%d  (%.1f GB/s)", r.ram, r.ramGbs) + delta(r.ram, prev?.ram))
    LabelRow("Storage", String.format(Locale.US, "%d  (write %.0f, read %.0f MB/s)", r.storage, r.writeMBs, r.readMBs) + delta(r.storage, prev?.storage))
    LabelRow("Battery temp", "${fmt1(r.startTemp)} → ${fmt1(r.endTemp)} °C")
    Hint("Read speed can be high because Android keeps the test file in memory.")
}

@Composable
private fun ThrottleView(r: ThrottleResult) {
    val st = r.stability ?: return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BigValue("${st.percent}%", "Stability", if (st.percent >= 80) Green else if (st.percent >= 60) Amber else Red, Modifier.weight(1f))
        BigValue("${st.peak}", "Best score", Sky, Modifier.weight(1f))
        BigValue("${fmt1(st.maxTemp)} °C", "Hottest", Orange, Modifier.weight(1f))
    }
    Hint("Lowest score ${st.lowest}, last ${st.last}. Stability is lowest ÷ best: above 80% means the phone barely slows down.")
    ThrottleCharts(r.points, r.minutes)
}

@Composable
private fun ThrottleCharts(points: List<BenchMath.ThrottlePoint>, minutes: Int) {
    val from = 0L; val to = minutes * 60_000L
    val sec: (Long) -> String = { "${it / 60_000} min" }
    // Time axis is in ms from the start; the chart's gap rule doesn't matter here (a point every 5 s).
    LineChart(listOf(Series("Score", points.map { it.sec * 1000L to it.score.toFloat() }, Sky)), from, to, { "${it.toInt()}" }, xLabel = sec, height = 120.dp, yMin = 0f)
    val temps = buildList {
        add(Series("Battery °C", points.map { it.sec * 1000L to it.tempC }, Orange))
        val cpu = points.mapNotNull { p -> p.cpuTempC?.let { p.sec * 1000L to it } }
        // 1.0.x saved a fixed limit value (e.g. 95 °C) as the CPU temperature: don't show a flat line like that.
        val fake = cpu.isNotEmpty() && cpu.all { it.second == cpu[0].second } && ThermalRules.isSuspect(cpu[0].second)
        if (cpu.isNotEmpty() && !fake) add(Series("CPU °C", cpu, Red))
        val gpu = points.mapNotNull { p -> p.gpuTempC?.let { p.sec * 1000L to it } }
        if (gpu.isNotEmpty()) add(Series("GPU °C", gpu, Violet))
    }
    LineChart(temps, from, to, { "${it.toInt()}°" }, xLabel = sec, height = 120.dp)
}
