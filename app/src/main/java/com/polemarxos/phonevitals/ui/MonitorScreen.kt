package com.polemarxos.phonevitals.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.polemarxos.phonevitals.core.Analysis
import com.polemarxos.phonevitals.core.Battery
import com.polemarxos.phonevitals.monitor.Permissions
import java.util.Locale
import kotlin.math.abs

@Composable
fun MonitorScreen(vm: AppViewModel) {
    vm.prefsTick
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SetupCard(vm)
        NowCard(vm)
        LoggerCard(vm)
        Choice(null, Range.MONITOR, vm.range, { it.label }) { vm.selectRange(it) }
        val s = vm.samples
        val to = vm.samplesTo
        // Until the log covers the whole range, zoom to the data there is (at least 30 minutes wide).
        val from = s.firstOrNull()?.let { maxOf(vm.samplesFrom, minOf(it.t - 60_000L, to - 30 * 60_000L)) } ?: vm.samplesFrom
        val xl: (Long) -> String = if (to - from > 86_400_000L) ::dateTimeText else ::timeText
        Section("Temperature") {
            val series = buildList {
                add(Series("Battery", s.map { it.t to it.tempC }, Orange))
                val cpu = s.mapNotNull { x -> x.cpuTempC?.let { x.t to it } }
                if (cpu.isNotEmpty()) add(Series("CPU", cpu, Red))
                val gpu = s.mapNotNull { x -> x.gpuTempC?.let { x.t to it } }
                if (gpu.isNotEmpty()) add(Series("GPU", gpu, Violet))
            }
            LineChart(series, from, to, { "${it.toInt()}°" }, xLabel = xl)
            if (s.isNotEmpty()) {
                val max = s.maxBy { it.tempC }
                Hint("Battery highest ${fmt1(max.tempC)} °C at ${dateTimeText(max.t)}" + if (max.plugged) " (charging)" else "")
            }
        }
        Section("Battery level") {
            LineChart(listOf(Series("Level", s.map { it.t to it.level.toFloat() }, Green)), from, to, { "${it.toInt()}%" }, yMin = 0f, yMax = 100f, xLabel = xl)
        }
        Section("Current") {
            LineChart(listOf(Series("mA", s.map { it.t to it.currentMa.toFloat() }, Sky)), from, to, { "${it.toInt()}" }, xLabel = xl, zeroLine = true)
            Hint("mA into the battery (above 0, charging) or out of it (below 0).")
        }
        Section("Charging power") {
            val pts = s.filter { it.plugged }.map { it.t to it.watts }
            LineChart(listOf(Series("W", pts, Violet)), from, to, { fmt1(it) + " W" }, xLabel = xl, yMin = 0f)
        }
    }
}

@Composable
private fun NowCard(vm: AppViewModel) {
    val n = vm.now
    val hot = vm.prefs.hotC
    Section("Now") {
        if (n == null) { Hint("Reading…"); return@Section }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigValue("${fmt1(n.tempC)} °C", "Battery temp", tempColor(n.tempC, hot), Modifier.weight(1f))
            BigValue("${n.level}%", if (n.plugged) "On charger" else "Battery", Green, Modifier.weight(1f))
            BigValue(String.format(Locale.US, "%+d mA", n.currentMa), String.format(Locale.US, "%.1f W", abs(n.watts)), Sky, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigValue(n.cpuTempC?.let { "${fmt1(it)} °C" } ?: "–", "CPU temp", n.cpuTempC?.let { tempColor(it, hot + 33) } ?: MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f))
            BigValue(n.gpuTempC?.let { "${fmt1(it)} °C" } ?: "–", "GPU temp", n.gpuTempC?.let { tempColor(it, hot + 33) } ?: MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f))
            BigValue(Battery.thermalName(n.thermal), "Thermal state", if (n.thermal >= 2) Red else if (n.thermal == 1) Amber else Green, Modifier.weight(1f))
        }
        vm.cpuLoad?.let { Hint("CPU clock: $it% of its range") }
        if (n.cpuTempC == null && n.gpuTempC == null) Hint("This phone hides its CPU and GPU sensors from apps. See System → Temperature sensors.")
        if (!n.plugged) TimeLeft(n.level, vm.drainOn, vm.drainOff)
    }
}

@Composable
private fun LoggerCard(vm: AppViewModel) {
    val p = vm.prefs
    Section("Background log", action = { Switch(p.logging, { vm.setLogging(it) }) }) {
        when {
            !p.logging -> Hint("Paused – nothing is recorded")
            vm.loggerRunning -> Hint("Recording every ${p.intervalMin} min · ${vm.storedCount} samples stored, kept ${p.retentionDays} days")
            else -> {
                Hint("Not running – the system stopped it. Allow the steps in Settings → Phone settings so it keeps running.")
                TextButton(onClick = { vm.setLogging(true) }) { Text("Start again") }
            }
        }
    }
}

@Composable
private fun SetupCard(vm: AppViewModel) {
    val ctx = LocalContext.current
    val ps = vm.perms
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refreshPerms() }
    val xiaomi = Permissions.isXiaomi
    val wantsOverlay = vm.prefs.overlay
    val allDone = ps.usage && ps.notifications && ps.battery && (!wantsOverlay || ps.overlay) && (!xiaomi || vm.prefs.setupDismissed)
    if (allDone) return
    Section("Set up") {
        Hint("A few one-time steps so logging keeps running and the app can see which app heats the phone.")
        Step("Notifications", "For alerts and the logging notification", ps.notifications) {
            if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else Permissions.openNotificationSettings(ctx)
        }
        Step("Usage access", "Shows which app was open when the phone got hot", ps.usage) { Permissions.openUsageAccess(ctx) }
        Step("Battery: no restrictions", "Otherwise the system stops the logger", ps.battery) { Permissions.openBatteryOptimization(ctx) }
        if (wantsOverlay) Step("Display over other apps", "For the live overlay (temperatures over games); turn it off in Settings if you don't want it", ps.overlay) { Permissions.openOverlay(ctx) }
        if (xiaomi) {
            Step("Autostart (Xiaomi)", "Turn PhoneVitals on in the Autostart list", vm.prefs.setupDismissed) { Permissions.openAutostart(ctx) }
            Hint("Also in HyperOS: Settings → Apps → PhoneVitals → Battery saver → No restrictions.")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { vm.update { setupDismissed = true } }) { Text("Autostart is on – hide") }
            }
        }
    }
}

@Composable
private fun Step(title: String, hint: String, done: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(if (done) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, null, tint = if (done) Green else MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Hint(hint)
        }
        if (!done) TextButton(onClick = onClick) { Text("Open") }
    }
}

/** Time left at the drain measured over the last 3 days, separately for screen on and screen off. */
@Composable
fun TimeLeft(level: Int, on: Float?, off: Float?) {
    if (on == null && off == null) { Hint("Time left: needs a few hours of logging off the charger."); return }
    val parts = buildList {
        on?.let { r -> add("Screen on " + String.format(Locale.US, "%.1f%%/h", r) + (Analysis.hoursLeft(level, r)?.let { " → ${durationText((it * 3_600_000).toLong())} left" } ?: "")) }
        off?.let { r -> add("screen off " + String.format(Locale.US, "%.1f%%/h", r) + (Analysis.hoursLeft(level, r)?.let { " → ${durationText((it * 3_600_000).toLong())}" } ?: "")) }
    }
    Hint(parts.joinToString(" · "))
}
