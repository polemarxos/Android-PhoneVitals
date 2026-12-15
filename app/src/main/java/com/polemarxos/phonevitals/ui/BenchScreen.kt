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
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    LaunchedEffect(Unit) { vm.loadBench(); vm.loadOnline() }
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
            val prev = full.drop(1).map { it.second }.firstOrNull { it.scale == r.scale }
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
        OnlineRanking(vm)
        ComparePhones(vm)
        if (full.size > 1) {
            Section("History") {
                full.forEach { (_, r) ->
                    Row(Modifier.fillMaxWidth()) {
                        Text(dateTimeText(r.t) + if (!r.current) "  (old scale)" else "", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text("${r.total}", color = if (r.current) Green else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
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
    if (!r.current) Hint("Old scale (before 1.8.1): can't be compared with new results. Run the benchmark again.")
    else Hint("Each part is 1 000 points on a Xiaomi 17 Ultra (5 000 in total).")
    if (prev != null) Hint("Previous run: ${prev.total}" + delta(r.total, prev.total))
    LabelRow("CPU one core", "${r.cpuSingle}" + delta(r.cpuSingle, prev?.cpuSingle))
    LabelRow("CPU all cores", "${r.cpuMulti}" + delta(r.cpuMulti, prev?.cpuMulti))
    LabelRow("Graphics", r.gpu?.let { String.format(Locale.US, "%d  (%.0f fps at 1080p)", it, r.gpuFps ?: 0.0) + delta(it, prev?.gpu) } ?: "Not available")
    LabelRow("Memory", String.format(Locale.US, "%d  (%.1f GB/s)", r.ram, r.ramGbs) + delta(r.ram, prev?.ram))
    LabelRow("Storage", String.format(Locale.US, "%d  (write %.0f, read %.0f MB/s)", r.storage, r.writeMBs, r.readMBs) + delta(r.storage, prev?.storage))
    LabelRow("Battery temp", "${fmt1(r.startTemp)} → ${fmt1(r.endTemp)} °C")
    Hint(if (r.readCached) "Read speed is too high: it was read from Android's memory cache (older version, or too few installed apps to read)."
        else "Read speed is measured on installed apps that weren't used lately, so it comes from flash, not memory.")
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

@Composable
private fun ComparePhones(vm: AppViewModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val mine = vm.fullResults.map { it.second }.firstOrNull { it.current }
    var adding by remember { mutableStateOf(false) }
    Section("Compare phones") {
        Hint("Scores are PhoneVitals' own, so they compare only with PhoneVitals on other phones. Share your code; paste codes from other phones.")
        val rows = buildList {
            if (mine != null) add(Triple(-1L, "This phone", mine))
            vm.others.filter { it.second.result.current }.forEach { (id, o) -> add(Triple(id, o.model, o.result)) }
        }.sortedByDescending { it.third.total }
        val max = rows.maxOfOrNull { it.third.total }?.toFloat() ?: 1f
        rows.forEach { (id, name, r) ->
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = if (id == -1L) FontWeight.SemiBold else FontWeight.Normal)
                    Text("${r.total}", color = if (id == -1L) Green else Sky, style = MaterialTheme.typography.bodyMedium)
                    if (id != -1L) IconButton(onClick = { vm.deleteBench(id) }) { Icon(Icons.Filled.Delete, "Remove") }
                }
                MiniBar(r.total / max, if (id == -1L) Green else Sky)
                Hint("CPU ${r.cpuSingle} / ${r.cpuMulti} · GPU ${r.gpu ?: "–"} · RAM ${r.ram} · storage ${r.storage}")
            }
        }
        val old = vm.others.count { !it.second.result.current }
        if (old > 0) Hint("$old code(s) from before 1.8.1 hidden: old scale. Ask for a new code.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = mine != null, onClick = {
                val code = vm.shareCode(mine!!)
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(android.content.Intent.EXTRA_TEXT, "My PhoneVitals benchmark: ${mine.total} points. Paste this code in PhoneVitals → Bench → Compare phones:\n$code")
                ctx.startActivity(android.content.Intent.createChooser(send, "Share result"))
            }) { Text("Share my result") }
            OutlinedButton(onClick = { adding = true }) { Text("Add a phone") }
        }
        if (mine == null) Hint("Run the benchmark first to share your result.")
    }
    if (adding) {
        var text by remember { mutableStateOf("") }
        var error by remember { mutableStateOf(false) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Add another phone") },
            text = {
                Column {
                    Text("Paste the code (or the whole message) shared from PhoneVitals on the other phone.")
                    androidx.compose.material3.OutlinedTextField(text, { text = it; error = false }, Modifier.fillMaxWidth(), minLines = 3,
                        isError = error, supportingText = { if (error) Text("That isn't a PhoneVitals code") })
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    val code = Regex("PV1:[A-Za-z0-9_=-]+").find(text)?.value ?: ""
                    if (vm.addOther(code)) adding = false else error = true
                }) { Text("Add") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { adding = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun OnlineRanking(vm: AppViewModel) {
    val me = com.polemarxos.phonevitals.bench.Online.device
    val list = vm.ranking
    Section("Online ranking", action = {
        TextButton(onClick = { vm.loadOnline(force = true) }, enabled = !vm.onlineLoading) { Text(if (vm.onlineLoading) "Loading…" else "Refresh") }
    }) {
        vm.onlineError?.let { Hint("Couldn't load the ranking: $it.") }
        if (list.isEmpty() && vm.onlineError == null) Hint(if (vm.onlineLoading) "Loading…" else "No results online yet.")
        if (list.isNotEmpty()) {
            val pos = list.indexOfFirst { it.device == me }
            val mine = list.getOrNull(pos)
            val myBest = vm.fullResults.map { it.second }.filter { !it.readCached && it.current }.maxOfOrNull { it.total }
            if (mine != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigValue("#${pos + 1}", "of ${list.size} phones", Green, Modifier.weight(1f))
                    BigValue("${mine.score}", "Model median", Sky, Modifier.weight(1f))
                    BigValue(myBest?.toString() ?: "–", "Your best", Violet, Modifier.weight(1f))
                }
                val others = vm.myModelRuns.filter { !it.mine }.map { it.total }
                val pct = myBest?.let { BenchMath.percentile(it, others) }
                if (pct != null) Hint("Your phone beats $pct% of the ${others.size} other result(s) from the ${mine.model} (${mine.units} phone(s)). Lower usually means heat, a background task or a newer/older system.")
                else Hint("No other ${mine.model} results yet to compare with.")
            } else Hint("Your phone isn't in the ranking yet: run the benchmark (with sharing on in Settings).")
            val top = list.take(15) + (if (pos >= 15) listOf(list[pos]) else emptyList())
            val max = list.first().score.coerceAtLeast(1).toFloat()
            top.forEach { p ->
                val i = list.indexOf(p)
                val isMe = p.device == me
                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth()) {
                        Text("${i + 1}. ${p.model}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isMe) FontWeight.SemiBold else FontWeight.Normal, color = if (isMe) Green else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Text("${p.score}", color = if (isMe) Green else Sky, style = MaterialTheme.typography.bodyMedium)
                    }
                    MiniBar(p.score / max, if (isMe) Green else Sky)
                    Hint("CPU ${p.cpu1 ?: "–"} / ${p.cpuN ?: "–"} · GPU ${p.gpu ?: "–"} · ${p.units} phone(s), ${p.runs} run(s)")
                }
            }
        }
        Hint(if (vm.prefs.shareBench) "Your results are shared anonymously: phone model, code name, Android version and scores only. Turn it off in Settings."
            else "Sharing is off (Settings), so your results aren't in this ranking.")
    }
}
