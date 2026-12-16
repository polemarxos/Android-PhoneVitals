package com.polemarxos.phonevitals.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.polemarxos.phonevitals.monitor.Permissions
import com.polemarxos.phonevitals.update.Updater

@Composable
fun DiagnosticsScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.loadDiagnostics() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Hint("Every raw value the app reads on this phone. Share it (or screenshots) to check that temperatures, current, watts and capacity are read correctly.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.loadDiagnostics() }) { Text("Refresh") }
            OutlinedButton(onClick = {
                val text = com.polemarxos.phonevitals.sysinfo.Diagnostics.asText(vm.diagnostics)
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text)
                ctx.startActivity(android.content.Intent.createChooser(send, "Share diagnostics"))
            }, enabled = vm.diagnostics.isNotEmpty()) { Text("Share") }
        }
        if (vm.diagnostics.isEmpty()) Hint("Reading…")
        vm.diagnostics.forEach { sec -> Section(sec.title) { sec.rows.forEach { (k, v) -> LabelRow(k, v) } } }
    }
}

/** Settings → About → Debug log: what the app did and what went wrong, newest first; share or clear it. */
@Composable
fun DebugLogScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.loadDebugLog() }
    val lines = remember(vm.debugLog) { vm.debugLog.lines().filter { it.isNotBlank() }.reversed() }
    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Hint("What PhoneVitals did and what went wrong: background log and overlay starting or stopping, notification and widget changes, uploads, errors and crashes. Newest first. It stays on the phone unless you share it.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.loadDebugLog() }) { Text("Refresh") }
                    OutlinedButton(onClick = {
                        val text = com.polemarxos.phonevitals.data.DebugLog.header(Updater.currentVersion) + vm.debugLog
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(android.content.Intent.EXTRA_SUBJECT, "PhoneVitals debug log").putExtra(android.content.Intent.EXTRA_TEXT, text)
                        ctx.startActivity(android.content.Intent.createChooser(send, "Share debug log"))
                    }, enabled = lines.isNotEmpty()) { Text("Share") }
                    TextButton(onClick = { confirm = true }, enabled = lines.isNotEmpty()) { Text("Clear", color = MaterialTheme.colorScheme.error) }
                }
                if (lines.isEmpty()) Hint("Empty.")
            }
        }
        items(lines.take(2000).size) { idx -> val line = lines[idx]
            val c = when { " E " in line.take(32) || " CRASH " in line.take(40) -> MaterialTheme.colorScheme.error; " W " in line.take(32) -> Color(0xFFF59E0B); else -> MaterialTheme.colorScheme.onSurface }
            Text(line, color = c, style = MaterialTheme.typography.bodySmall, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Clear the debug log?") },
        confirmButton = { TextButton(onClick = { confirm = false; vm.clearDebugLog() }) { Text("Clear") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
    )
}

@Composable
fun SettingsScreen(vm: AppViewModel) {
    vm.prefsTick
    val p = vm.prefs
    val ctx = LocalContext.current
    val uri = LocalUriHandler.current
    var confirmClear by remember { mutableStateOf(false) }
    var clearSummaries by remember { mutableStateOf(false) }
    var restoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { it?.let { u -> vm.backup(u) } }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { restoreUri = it }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Section("Logging") {
            SwitchRow("Background log", "Records temperature, battery and the app on screen", p.logging) { vm.setLogging(it) }
            Choice("Sample every", listOf(1, 2, 5, 10), p.intervalMin, { "$it min" }) { vm.setInterval(it) }
            Choice("Keep detailed readings for", listOf(7, 30, 90, 365), p.retentionDays, { if (it == 365) "1 year" else "$it days" }) { vm.setRetention(it) }
            SwitchRow("Start when the phone starts", null, p.startAtBoot) { v -> vm.update { startAtBoot = v } }
            val modes = if (android.os.Build.VERSION.SDK_INT >= 33) listOf(0, 1, 2) else listOf(0, 1)
            Choice("Notification", modes, p.notifMode, { when (it) { 0 -> "Shown"; 1 -> "Minimized"; else -> "Hidden" } }) { v ->
                if (v == 2) vm.hideNotification() else { vm.update { notifMode = v }; vm.applyNotifRefresh() }
            }
            val off = p.notifMode == 2 && com.polemarxos.phonevitals.monitor.Notifications.hiddenTurnedOff(ctx)
            Hint(when (p.notifMode) {
                1 -> "No icon in the status bar; still in the pulled-down list (at the bottom, small)."
                2 -> if (off) "Hidden. Logging keeps running; Android lists PhoneVitals under active apps in the pulled-down quick settings."
                     else "Android doesn't let an app hide this notification by itself: turn it off with the switch at the top of Android's page. Logging keeps running."
                else -> "Shows battery, CPU and GPU temperature, % and current. Its Hide button hides it; show it again here."
            })
            if (p.notifMode == 2 && !off) TextButton(onClick = { Permissions.openChannel(ctx, com.polemarxos.phonevitals.monitor.Notifications.LOGGER_HIDDEN_CHANNEL) }) { Text("Turn it off in Android settings") }
            if (p.notifMode != 2) Choice("Notification refresh", listOf(0, 10, 5), p.notifRefreshSec,
                { when (it) { 0 -> "With each reading"; else -> "Every $it s, screen on" } }) { v -> vm.update { notifRefreshSec = v }; vm.applyNotifRefresh() }
            if (p.notifMode != 2) Hint("Faster refresh only updates the notification while the screen is on (not saved to the log); it stops when the screen turns off, so it doesn't cost battery while the phone sleeps.")
            Hint("Readings are kept in memory and written to storage in one small batch every 10 minutes, so storage wear is negligible (about 2 MB a month). Well under 1% battery per day. Identical readings while the phone sleeps are skipped. A summary of every day is kept forever (Logs tab).")
        }
        Section("Alerts") {
            SwitchRow("Phone too hot", "Above ${p.hotC} °C", p.alertHot) { v -> vm.update { alertHot = v } }
            Choice(null, listOf(38, 40, 42, 44, 46), p.hotC, { "$it °C" }) { v -> vm.update { hotC = v } }
            SwitchRow("Charging too hot", "Above ${p.chargingHotC} °C while on the charger", p.alertChargingHot) { v -> vm.update { alertChargingHot = v } }
            Choice(null, listOf(36, 38, 40, 42), p.chargingHotC, { "$it °C" }) { v -> vm.update { chargingHotC = v } }
            SwitchRow("Charge limit reminder", "Tells you to unplug at ${p.targetPct}%", p.alertTarget) { v -> vm.update { alertTarget = v } }
            Choice(null, listOf(80, 85, 90, 100), p.targetPct, { "$it%" }) { v -> vm.update { targetPct = v } }
            SwitchRow("App heating the phone", "When one app keeps the phone above ${p.appHeatC} °C for ${p.appHeatMin} min", p.alertAppHeat) { v -> vm.update { alertAppHeat = v } }
            Choice(null, listOf(38, 40, 42, 44), p.appHeatC, { "$it °C" }) { v -> vm.update { appHeatC = v } }
            Choice(null, listOf(5, 10, 15, 30), p.appHeatMin, { "$it min" }) { v -> vm.update { appHeatMin = v } }
            Hint("Alerts are checked at each sample, so they come up to ${p.intervalMin} min late.")
        }
        Section("Home-screen widget") {
            Hint("Sizes from 1 × 1 to 4 × 3. Choose what each widget shows, its theme or colours and opacity when you add it, or later: long-press the widget → its settings (pencil).")
            OutlinedButton(onClick = { ctx.startActivity(android.content.Intent(ctx, WidgetConfigActivity::class.java)) }) { Text("Style all widgets") }
        }
        Section("Live overlay") {
            SwitchRow("Show over other apps", "Temperatures, power and more in a small box, also over games. Choose what it shows, where and its colours in the Overlay tab.", p.overlay) { vm.setOverlay(it) }
            if (!vm.perms.overlay) Hint("Needs “Display over other apps”; you'll be asked when you turn it on.")
        }
        Section("Battery") {
            var text by remember { mutableStateOf(if (p.designMah > 0) p.designMah.toString() else "") }
            OutlinedTextField(
                value = text,
                onValueChange = { v ->
                    text = v.filter { it.isDigit() }.take(5)
                    val n = text.toIntOrNull() ?: 0
                    vm.update { designMah = if (n in 500..30_000) n else 0 }
                },
                label = { Text("Design capacity (mAh)") },
                placeholder = { Text("Automatic") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            Hint("Leave empty to use what Android knows. Type the number from the phone's specifications if the health looks wrong.")
            Choice("Battery cells", listOf(1, 2), p.cells, { if (it == 1) "1 cell" else "2 cells" }) { v -> vm.update { cells = v } }
            Hint("Some Xiaomi phones have two cells but report the voltage of one, so watts look half: if charging power is about half of what your charger gives (e.g. 45 W on a 90 W charger at low %), choose 2 cells.")
            Choice("Current reported in", listOf(0, 1, 2), if (p.currentUnitManual) p.currentUnit else 0,
                { when (it) { 1 -> "µA"; 2 -> "mA"; else -> "Automatic" + when (p.currentUnit) { 1 -> " (µA)"; 2 -> " (mA)"; else -> "" } } }) { vm.setUnit(it) }
            TextButton(onClick = { vm.showDiagnostics = true }) { Text("Diagnostics – all raw values") }
        }
        Section("Phone settings") {
            Hint("If logging stops by itself, the system is closing the app. Allow these:")
            TextButton(onClick = { Permissions.openBatteryOptimization(ctx) }) { Text("Battery: no restrictions") }
            if (Permissions.isXiaomi) TextButton(onClick = { Permissions.openAutostart(ctx) }) { Text("Autostart (Xiaomi)") }
            TextButton(onClick = { Permissions.openUsageAccess(ctx) }) { Text("Usage access") }
            TextButton(onClick = { Permissions.openNotificationSettings(ctx) }) { Text("Notifications") }
            TextButton(onClick = { Permissions.openAppDetails(ctx) }) { Text("All app settings") }
        }
        Section("Data") {
            LabelRow("Samples stored", "${vm.storedCount}")
            Hint("Back up everything (readings, day summaries, charges, benchmarks) to a file, for example before moving to a new phone.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { backupLauncher.launch("PhoneVitals-backup-" + java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date()) + ".db") }, enabled = !vm.busy) { Text("Back up") }
                OutlinedButton(onClick = { restoreLauncher.launch(arrayOf("*/*")) }, enabled = !vm.busy) { Text("Restore") }
            }
            TextButton(onClick = { confirmClear = true }) { Text("Clear the log", color = MaterialTheme.colorScheme.error) }
        }
        Section("About") {
            Text("PhoneVitals ${Updater.currentVersion}", style = MaterialTheme.typography.bodyMedium)
            Hint("Temperature and battery log, what heats the phone, battery health, system info and benchmarks. Everything stays on the phone.")
            SwitchRow("Share benchmark results online", "Phone model, code name, Android version and scores go to the Agora server for the online ranking. No personal data.", p.shareBench) { v ->
                vm.update { shareBench = v }; if (v) vm.uploadPending()
            }
            SwitchRow("Check for updates at start", null, p.checkUpdates) { v -> vm.update { checkUpdates = v } }
            TextButton(onClick = { vm.checkForUpdate(manual = true) }) { Text("Check for updates now") }
            TextButton(onClick = { vm.showDebugLog = true }) { Text("Debug log") }
            TextButton(onClick = { uri.openUri("https://github.com/${Updater.REPO}") }) { Text("github.com/${Updater.REPO}") }
        }
    }
    restoreUri?.let { u ->
        AlertDialog(
            onDismissRequest = { restoreUri = null },
            title = { Text("Restore this backup?") },
            text = { Text("Everything logged on this phone is replaced by the backup.") },
            confirmButton = { TextButton(onClick = { restoreUri = null; vm.restore(u) }) { Text("Restore") } },
            dismissButton = { TextButton(onClick = { restoreUri = null }) { Text("Cancel") } },
        )
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text("Clear the log?") },
        text = {
            Column {
                Text("All detailed readings (temperature, battery, apps) are deleted. Benchmark results stay.")
                SwitchRow("Also delete day summaries and charging history", "Otherwise they stay in Logs", clearSummaries) { clearSummaries = it }
            }
        },
        confirmButton = { TextButton(onClick = { confirmClear = false; vm.clearLog(clearSummaries) }) { Text("Clear", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
    )
}
