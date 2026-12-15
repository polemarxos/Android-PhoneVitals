package com.polemarxos.phonevitals.ui

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.polemarxos.phonevitals.core.WItem
import com.polemarxos.phonevitals.core.WSize
import com.polemarxos.phonevitals.core.WStyle
import com.polemarxos.phonevitals.core.WThemes
import com.polemarxos.phonevitals.core.WValues
import com.polemarxos.phonevitals.core.WidgetTiles
import com.polemarxos.phonevitals.data.Prefs
import com.polemarxos.phonevitals.data.WidgetPrefs
import com.polemarxos.phonevitals.monitor.LoggerService
import com.polemarxos.phonevitals.monitor.Widget

/**
 * Sets up a home-screen widget: what it shows, theme or own colours, opacity, corners, title row, bars. Opens when a
 * widget is added, with a long press on it → settings (Android 12+), and from the app's Settings (all widgets).
 */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val id = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // Leaving without saving cancels adding the widget (Android's rule for set-up screens).
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        val wp = WidgetPrefs(this)
        val start = if (id != AppWidgetManager.INVALID_APPWIDGET_ID) wp.get(id) else wp.default()
        val s = LoggerService.latest
        val vals = Widget.values(this, s, WItem.entries.toSet()).let {
            // Example values where the phone has none yet
            it.copy(batTemp = it.batTemp ?: 31.4f, batPct = it.batPct ?: 76, currentMa = it.currentMa ?: -420, watts = it.watts ?: -1.6f,
                voltageMv = it.voltageMv ?: 3910, cpuTemp = it.cpuTemp ?: 38f, gpuTemp = it.gpuTemp ?: 36f, camTemp = it.camTemp ?: 33f)
        }
        val hot = Prefs(this).hotC
        setContent {
            MaterialTheme(colorScheme = AppColors) {
                WidgetSetup(start, vals, hot, allWidgets = id == AppWidgetManager.INVALID_APPWIDGET_ID, onCancel = { finish() }) { style ->
                    wp.setDefault(style)
                    if (id != AppWidgetManager.INVALID_APPWIDGET_ID) wp.set(id, style)
                    else AppWidgetManager.getInstance(this).getAppWidgetIds(android.content.ComponentName(this, Widget::class.java)).forEach { wp.set(it, style) }
                    Widget.refresh(this)
                    setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                    finish()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WidgetSetup(start: WStyle, vals: WValues, hot: Int, allWidgets: Boolean, onCancel: () -> Unit, onSave: (WStyle) -> Unit) {
    var st by remember { mutableStateOf(start) }
    var size by remember { mutableStateOf(WSize.G4) }
    Scaffold(
        topBar = {
            TopAppBar(title = { Text(if (allWidgets) "Widget style (all widgets)" else "Widget") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow))
        },
        bottomBar = {
            Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow).padding(horizontal = 16.dp, vertical = 10.dp).padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
                OutlinedButton(onClick = onCancel) { Text("Cancel") }
                Button(onClick = { onSave(st) }) { Text("Save") }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Section("Preview") {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF3B4A5C)).padding(16.dp), contentAlignment = Alignment.Center) {
                    WidgetPreview(st, vals, hot, size)
                }
                Choice("Size", WSize.entries, size, { it.label }) { size = it }
                Hint("Resize the widget on the home screen (long press → drag its edges); it picks the matching layout by itself.")
            }
            Section("Theme") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WThemes.ALL.forEach { t ->
                        ThemeCard(t.name, t.bg, t.text, t.accent, st.theme == t.id) { st = st.withTheme(t) }
                    }
                    ThemeCard("Custom", st.bg, st.text, st.accent, st.theme == 0) { st = st.resolved().copy(theme = 0) }
                }
                if (st.theme == 0) {
                    Text("Text colour", style = MaterialTheme.typography.bodyMedium)
                    Swatches(WThemes.TEXT, st.text) { st = st.copy(text = it) }
                    Text("Background colour", style = MaterialTheme.typography.bodyMedium)
                    Swatches(WThemes.BG, st.bg) { st = st.copy(bg = it) }
                    Text("Accent (bars, icon, charging)", style = MaterialTheme.typography.bodyMedium)
                    Swatches(WThemes.ACCENT, st.accent) { st = st.copy(accent = it) }
                } else Hint("Pick Custom to choose your own text, background and accent colours.")
                Choice("Background opacity", listOf(0, 25, 50, 70, 82, 90, 100), st.alpha, { if (it == 0) "None" else "$it%" }) { st = st.copy(alpha = it) }
                Choice("Corners", listOf(true, false), st.rounded, { if (it) "Rounded" else "Square" }) { st = st.copy(rounded = it) }
            }
            Section("What it shows") {
                Hint("Tap to add or remove. They appear in the order you pick them; smaller sizes show the first ones.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WItem.entries.forEach { it ->
                        val n = st.items.indexOf(it)
                        FilterChip(selected = n >= 0, onClick = { st = st.copy(items = if (n >= 0) st.items - it else st.items + it) },
                            label = { Text(if (n >= 0) "${n + 1}. ${it.label}" else it.label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { st = st.copy(items = WItem.DEFAULT) }) { Text("Default") }
                    OutlinedButton(onClick = { st = st.copy(items = emptyList()) }) { Text("Clear") }
                }
            }
            Section("Details") {
                SwitchRow("Title row", "App name, charging and update time (2 × 2 and bigger)", st.header) { st = st.copy(header = it) }
                SwitchRow("Bars", "Small bars under battery %, RAM and storage", st.bars) { st = st.copy(bars = it) }
                SwitchRow("Warning colours", "Temperatures turn amber, then red, when hot", st.warn) { st = st.copy(warn = it) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** The widget drawn as on the home screen (one cell ≈ 76 dp). */
@Composable
fun WidgetPreview(style: WStyle, vals: WValues, hot: Int, size: WSize) {
    val st = style.resolved()
    val cell = 76.dp
    val (cw, ch) = when (size) { WSize.S1 -> 1 to 1; WSize.R2 -> 2 to 1; WSize.R4 -> 4 to 1; WSize.G4 -> 2 to 2; WSize.G6 -> 3 to 2; WSize.G8 -> 4 to 2; WSize.G9 -> 3 to 3; WSize.G12 -> 4 to 3 }
    val tiles = WidgetTiles.tiles(st.items, vals, hot, short = size.cols >= 3).ifEmpty { listOf(com.polemarxos.phonevitals.core.WTile("PhoneVitals", "--")) }.take(size.slots)
    val text = Color(st.text); val dim = Color(st.dimText()); val accent = Color(st.accent)
    val valueSp = when { size == WSize.S1 -> 22; size.cols >= 4 -> 14; size.cols == 3 -> 16; else -> 19 }
    Column(Modifier.size(cell * cw, cell * ch).clip(RoundedCornerShape(if (st.rounded) 22.dp else 6.dp)).background(Color(st.bgArgb())).padding(if (size == WSize.S1) 4.dp else 6.dp)) {
        if (size.header && st.header) Row(Modifier.padding(horizontal = 4.dp).padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(accent, CircleShape))
            Text("PhoneVitals", Modifier.padding(start = 5.dp), color = text, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(if (vals.charging && size.cols >= 3) "⚡ Charging" else "", Modifier.weight(1f).padding(start = 6.dp), color = accent, fontSize = 11.sp, maxLines = 1)
            Text(timeText(System.currentTimeMillis()), color = dim, fontSize = 11.sp)
        }
        tiles.chunked(size.cols).forEach { row ->
            Row(Modifier.weight(1f).fillMaxWidth()) {
                row.forEach { t ->
                    Column(Modifier.weight(1f).fillMaxSize().padding(2.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x17808A9A)).padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.Center) {
                        Text(t.title.uppercase(), color = dim, fontSize = 9.sp, letterSpacing = 0.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(t.value, color = when { st.warn && t.warn == 2 -> Color(WidgetTiles.HOT); st.warn && t.warn == 1 -> Color(WidgetTiles.WARM); else -> text },
                            fontSize = valueSp.sp, lineHeight = (valueSp + 2).sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
                        if (st.bars && t.pct != null) LinearProgressIndicator(progress = { t.pct / 100f }, Modifier.padding(top = 3.dp).fillMaxWidth().height(3.dp),
                            color = accent, trackColor = Color(0x33808A9A), drawStopIndicator = {})
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeCard(name: String, bg: Int, text: Int, accent: Int, selected: Boolean, onClick: () -> Unit) {
    Column(Modifier.width(96.dp).clip(RoundedCornerShape(12.dp))
        .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else Color(0x33FFFFFF), RoundedCornerShape(12.dp))
        .clickable(onClick = onClick).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(8.dp)).background(Color(bg)).border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(8.dp)).padding(6.dp)) {
            Text("31°", color = Color(text), fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.align(Alignment.CenterStart))
            Box(Modifier.align(Alignment.CenterEnd).size(8.dp).background(Color(accent), CircleShape))
        }
        Text(name, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Swatches(colors: List<Int>, selected: Int, onPick: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        colors.forEach { c ->
            val on = (c and 0xFFFFFF) == (selected and 0xFFFFFF)
            Box(Modifier.size(34.dp).background(Color(c), CircleShape)
                .border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else Color(0x55FFFFFF), CircleShape)
                .clickable { onPick(c) })
        }
    }
}
