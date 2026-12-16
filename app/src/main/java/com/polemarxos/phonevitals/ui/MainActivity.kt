package com.polemarxos.phonevitals.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.polemarxos.phonevitals.update.Updater

class MainActivity : ComponentActivity() {
    companion object {
        const val ACTION_OPEN = "com.polemarxos.phonevitals.OPEN_SCREEN"
        const val EXTRA_SCREEN = "screen"
    }

    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        com.polemarxos.phonevitals.data.DebugLog.init(this)
        if (savedInstanceState == null) com.polemarxos.phonevitals.data.DebugLog.i("App", "opened (version ${com.polemarxos.phonevitals.update.Updater.currentVersion})")
        if (savedInstanceState == null) vm.startServices()
        setContent { MaterialTheme(colorScheme = AppColors) { App(vm) } }
        if (savedInstanceState == null) handle(intent)
    }

    override fun onNewIntent(intent: android.content.Intent) { super.onNewIntent(intent); handle(intent) }

    /** "Hide notification" in the logging notification. */
    private fun handle(i: android.content.Intent?) {
        if (i?.action == com.polemarxos.phonevitals.monitor.LoggerService.ACTION_HIDE) { i.action = null; vm.hideNotification() }
        if (i?.action == ACTION_OPEN) {
            // From a widget tile: open its screen
            vm.showSettings = false
            when (i.getStringExtra(EXTRA_SCREEN)) {
                com.polemarxos.phonevitals.core.TileTarget.USAGE -> vm.tab = Tab.Apps
                com.polemarxos.phonevitals.core.TileTarget.SYSTEM -> vm.tab = Tab.System
                com.polemarxos.phonevitals.core.TileTarget.WEAR -> { vm.tab = Tab.Reports; vm.logView = LogView.Wear }
                else -> vm.tab = Tab.Monitor
            }
            i.action = null
        }
    }

    override fun onStart() { super.onStart(); vm.setVisible(true) }
    override fun onStop() { vm.setVisible(false); super.onStop() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(vm: AppViewModel) {
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { for (m in vm.messages) snack.showSnackbar(m) }
    LaunchedEffect(Unit) { vm.checkForUpdate(manual = false) }
    LaunchedEffect(vm.tab, vm.showSettings) { vm.syncOverlay() }
    BackHandler(enabled = vm.showSettings) { if (vm.showDiagnostics) vm.showDiagnostics = false else if (vm.showDebugLog) vm.showDebugLog = false else vm.showSettings = false }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (vm.showSettings) (if (vm.showDiagnostics) "Diagnostics" else if (vm.showDebugLog) "Debug log" else "Settings") else when (vm.tab) {
                    Tab.Monitor -> "PhoneVitals"; Tab.Overlay -> "Overlay"; Tab.Apps -> "Battery usage"; Tab.Bench -> "Benchmark"
                    Tab.System -> "System"; Tab.Reports -> "Logs"
                }) },
                navigationIcon = { if (vm.showSettings) IconButton(onClick = { if (vm.showDiagnostics) vm.showDiagnostics = false else if (vm.showDebugLog) vm.showDebugLog = false else vm.showSettings = false }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { if (!vm.showSettings) IconButton(onClick = { vm.showSettings = true }) { Icon(Icons.Filled.Settings, "Settings") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            )
        },
        bottomBar = {
            if (!vm.showSettings) NavigationBar {
                NavigationBarItem(vm.tab == Tab.Monitor, { vm.tab = Tab.Monitor }, { Icon(Icons.Filled.MonitorHeart, null) }, label = { NavLabel("Monitor") })
                NavigationBarItem(vm.tab == Tab.Overlay, { vm.tab = Tab.Overlay }, { Icon(Icons.Filled.Layers, null) }, label = { NavLabel("Overlay") })
                NavigationBarItem(vm.tab == Tab.Apps, { vm.tab = Tab.Apps }, { Icon(Icons.Filled.BatteryChargingFull, null) }, label = { NavLabel("Usage") })
                NavigationBarItem(vm.tab == Tab.Bench, { vm.tab = Tab.Bench }, { Icon(Icons.Filled.Speed, null) }, label = { NavLabel("Bench") })
                NavigationBarItem(vm.tab == Tab.System, { vm.tab = Tab.System }, { Icon(Icons.Filled.PhoneAndroid, null) }, label = { NavLabel("System") })
                NavigationBarItem(vm.tab == Tab.Reports, { vm.tab = Tab.Reports }, { Icon(Icons.Filled.Assessment, null) }, label = { NavLabel("Logs") })
            }
        },
        snackbarHost = { SnackbarHost(snack) },
    ) { pad ->
        Column(Modifier.padding(pad)) {
            if (vm.showSettings) { if (vm.showDiagnostics) DiagnosticsScreen(vm) else if (vm.showDebugLog) DebugLogScreen(vm) else SettingsScreen(vm) }
            else when (vm.tab) {
                Tab.Monitor -> MonitorScreen(vm)
                Tab.Overlay -> OverlayScreen(vm)
                Tab.Apps -> AppsScreen(vm)
                Tab.Bench -> BenchScreen(vm)
                Tab.System -> SystemScreen(vm)
                Tab.Reports -> LogsScreen(vm)
            }
        }
    }

    vm.update?.let { u -> UpdateDialog(vm, u) }
}

@Composable
private fun NavLabel(text: String) = FitText(text, MaterialTheme.typography.labelMedium.copy(color = androidx.compose.material3.LocalContentColor.current))

@Composable
private fun UpdateDialog(vm: AppViewModel, u: Updater.Update) {
    val p = vm.updateProgress
    AlertDialog(
        onDismissRequest = { if (p == null) vm.update = null },
        title = { Text("PhoneVitals ${u.version} is available") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(u.notes)
                if (p != null) {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(progress = { p }, Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.installUpdate() }, enabled = p == null) { Text("Update now") } },
        dismissButton = { TextButton(onClick = { vm.update = null }, enabled = p == null) { Text("Later") } },
    )
}
