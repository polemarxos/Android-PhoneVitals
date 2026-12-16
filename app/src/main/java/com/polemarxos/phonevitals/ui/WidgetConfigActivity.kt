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
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.testTag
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
        // The real size of this widget, so the preview shows the same layout
        val real = if (id != AppWidgetManager.INVALID_APPWIDGET_ID) Widget.sizeDp(AppWidgetManager.getInstance(this), id) else null
        val vals = Widget.values(this, s, WItem.entries.toSet()).let {
            // Example values where the phone has none yet
            it.copy(batTemp = it.batTemp ?: 31.4f, batPct = it.batPct ?: 76, currentMa = it.currentMa ?: -420, watts = it.watts ?: -1.6f,
                voltageMv = it.voltageMv ?: 3910, cpuTemp = it.cpuTemp ?: 38f, gpuTemp = it.gpuTemp ?: 36f, camTemp = it.camTemp ?: 33f,
                minutesLeft = it.minutesLeft ?: 320)
        }
        val hot = Prefs(this).hotC
        setContent {
            MaterialTheme(colorScheme = AppColors) {
                WidgetSetup(start, vals, hot, allWidgets = id == AppWidgetManager.INVALID_APPWIDGET_ID, real = real, onCancel = { finish() }) { style ->
                    wp.setDefault(style)
                    if (id != AppWidgetManager.INVALID_APPWIDGET_ID) wp.set(id, style)
                    else AppWidgetManager.getInstance(this).getAppWidgetIds(android.content.ComponentName(this, Widget::class.java)).forEach { wp.set(it, style) }
                    com.polemarxos.phonevitals.data.DebugLog.init(this); com.polemarxos.phonevitals.data.DebugLog.i("Widget", "style saved for ${if (id == AppWidgetManager.INVALID_APPWIDGET_ID) "all widgets" else "widget $id"}: ${style.toJson()}")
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
fun WidgetSetup(start: WStyle, vals: WValues, hot: Int, allWidgets: Boolean, real: Pair<Float, Float>? = null, onCancel: () -> Unit, onSave: (WStyle) -> Unit) {
    var st by remember { mutableStateOf(start) }
    val realSize = real?.let { WSize.near(it.first, it.second) }
    var size by remember { mutableStateOf(realSize ?: WSize.G4) }
    Scaffold(
        topBar = {
            TopAppBar(title = { Text(if (allWidgets) "Widget style (all widgets)" else "Widget") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow))
        },
        bottomBar = {
            Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow).padding(horizontal = 16.dp, vertical = 10.dp).padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
                OutlinedButton(onClick = onCancel) { Text("Cancel") }
                Button(onClick = { onSave(st) }, Modifier.testTag("save")) { Text("Save") }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
        // The preview stays at the top while the settings below scroll, so every change shows at once
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF3B4A5C)).padding(10.dp), contentAlignment = Alignment.Center) {
                WidgetPreview(st, vals, hot, size, if (size == realSize) real else null, maxH = 210f) { from, to ->
                    // Dragged in the preview: move that value before/after the one it was dropped on
                    val a = st.items.indexOfFirst { it.key == from }; val b = st.items.indexOfFirst { it.key == to }
                    if (a >= 0 && b >= 0 && a != b) st = st.copy(items = st.items.toMutableList().apply { add(b, removeAt(a)) })
                }
            }
            Text("Hold a tile and drag it to move it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Section("Layout") {
                Choice("Columns", listOf(0, 1, 2, 3, 4), st.cols, { if (it == 0) "Auto" else "$it" }) { st = st.copy(cols = it) }
                Hint(if (st.cols == 0) "Auto arranges your values so all of them show as big as possible." else "The widget uses ${st.cols} column${if (st.cols == 1) "" else "s"}, and as many rows as it needs.")
                Choice("Preview at size", WSize.entries, size, { if (it == realSize) "${it.label} (this widget)" else it.label }) { size = it }
                Hint("This only changes the preview. Android doesn't let apps resize a widget: to change its size, long-press it on the home screen and drag its edges. It then rearranges itself.")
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
                Hint("Tap to add or remove. The number is the order they appear in on the widget; if a widget is too small for all of them, the first ones are shown.")
                GroupedPicker(WItem.entries, { it.group }, { it.label }, { it in st.items }, { st.items.indexOf(it).takeIf { n -> n >= 0 }?.plus(1) }) { it ->
                    st = st.copy(items = if (it in st.items) st.items - it else st.items + it)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { st = st.copy(items = WItem.DEFAULT) }) { Text("Default") }
                    OutlinedButton(onClick = { st = st.copy(items = emptyList()) }) { Text("Clear") }
                }
            }
            if (WItem.Ram in st.items || WItem.Storage in st.items) Section("RAM and storage") {
                Choice("Show", listOf(WStyle.MEM_PCT, WStyle.MEM_USED, WStyle.MEM_FREE), st.mem,
                    { when (it) { WStyle.MEM_USED -> "Used (GB / MB)"; WStyle.MEM_FREE -> "Free (GB / MB)"; else -> "Percent used" } }) { st = st.copy(mem = it) }
                SwitchRow("Total in the title", "For example “RAM · 12 GB”, “Storage · 512 GB”", st.memTotal) { st = st.copy(memTotal = it) }
                Hint("The bar always shows how full it is.")
            }
            Section("Tap") {
                Choice("A tap on the widget", listOf(WStyle.TAP_TILE, WStyle.TAP_OPEN, WStyle.TAP_REFRESH, WStyle.TAP_OVERLAY, WStyle.TAP_SETTINGS), st.tap, {
                    when (it) { WStyle.TAP_TILE -> "Opens the matching screen"; WStyle.TAP_REFRESH -> "Refreshes it"; WStyle.TAP_OVERLAY -> "Turns the overlay on/off"; WStyle.TAP_SETTINGS -> "Opens these settings"; else -> "Opens PhoneVitals" }
                }) { st = st.copy(tap = it) }
                if (st.tap == WStyle.TAP_TILE) Hint("Each tile opens its own screen: battery, charge, screen-on and sleep tiles → Battery usage; temperatures, power and current → Monitor; RAM, storage, network and uptime → System; health → Battery wear.")
                if (st.tap == WStyle.TAP_OVERLAY) Hint("Needs “Display over other apps” (allowed when the overlay was turned on once in the app).")
            }
            Section("Details") {
                SwitchRow("Icons", "A small icon before each title, in the accent colour (left out on narrow tiles where the titles wouldn't fit)", st.icons) { st = st.copy(icons = it) }
                SwitchRow("Title row", "App name, charging and update time (2 × 2 and bigger)", st.header) { st = st.copy(header = it) }
                SwitchRow("Bars", "Small bars under battery %, RAM and storage", st.bars) { st = st.copy(bars = it) }
                SwitchRow("Warning colours", "Temperatures turn amber, then red, when hot", st.warn) { st = st.copy(warn = it) }
            }
            Spacer(Modifier.height(8.dp))
        }
        }
    }
}

/** The widget drawn as on the home screen, laid out exactly like it ([real] = this widget's size in dp). */
@Composable
fun WidgetPreview(style: WStyle, vals: WValues, hot: Int, size: WSize, real: Pair<Float, Float>? = null, maxH: Float = 1000f,
                  onMove: ((String, String) -> Unit)? = null) {
    val st = style.resolved()
    var w = real?.first ?: size.wDp; var h = real?.second ?: size.hDp
    // Shown smaller if it doesn't fit the screen; the layout is worked out for the real size
    val g = com.polemarxos.phonevitals.core.WLayout.choose(WidgetTiles.tiles(st.items, vals, hot, st), w, h, st)
    val scale = minOf(1f, 310f / w, maxH / h)
    // Dragging a tile: which one, how far, and where every tile is (to find the one it is dropped on)
    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragOff by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val rects = remember { HashMap<String, androidx.compose.ui.geometry.Rect>() }
    w *= scale; h *= scale
    val d = androidx.compose.ui.platform.LocalDensity.current
    fun sz(dp: Float) = with(d) { (dp * scale).dp.toSp() }
    val text = Color(st.text); val dim = Color(st.dimText()); val accent = Color(st.accent)
    val pad = com.polemarxos.phonevitals.core.WGeometry.pad(w).dp * scale
    val tilePad = com.polemarxos.phonevitals.core.WGeometry.tilePad(g.cols).dp * scale
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Column(Modifier.size(w.dp, h.dp).clip(RoundedCornerShape(if (st.rounded) 22.dp else 6.dp)).background(Color(st.bgArgb())).padding(pad)) {
        if (g.header) Row(Modifier.height((20 * scale).dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.polemarxos.phonevitals.R.drawable.ic_stat), null,
                Modifier.size((14 * scale).dp), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(accent))
            Text("PhoneVitals", Modifier.padding(start = 5.dp), color = text, fontSize = sz(12f), lineHeight = sz(14f), fontWeight = FontWeight.Medium, maxLines = 1)
            Text(if (!vals.charging) "" else if (g.wide) "⚡ Charging" else "⚡", Modifier.weight(1f).padding(start = 6.dp), color = accent, fontSize = sz(11f), lineHeight = sz(13f), maxLines = 1)
            Text(timeText(System.currentTimeMillis()), color = dim, fontSize = sz(11f), lineHeight = sz(13f))
        }
        g.tiles.chunked(g.cols).forEach { row ->
            Row(Modifier.weight(1f).fillMaxWidth().zIndex(if (row.any { it.key == dragKey }) 1f else 0f)) {
                row.forEach { t ->
                    val dragging = t.key == dragKey
                    Column(Modifier.weight(1f).fillMaxSize()
                        .testTag("tile_" + t.key)
                        .onGloballyPositioned { rects[t.key] = it.boundsInRoot() }
                        .then(if (onMove == null || t.key.isEmpty()) Modifier else Modifier.pointerInput(t.key) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { dragKey = t.key; dragOff = androidx.compose.ui.geometry.Offset.Zero },
                                onDrag = { ch, d -> ch.consume(); dragOff += d },
                                onDragEnd = {
                                    val c = rects[t.key]?.center?.plus(dragOff)
                                    // Only tiles on screen now count (positions of values removed or moved off are stale)
                                    val shown = g.tiles.map { it.key }.toSet()
                                    val target = c?.let { p -> rects.entries.firstOrNull { it.key != t.key && it.key in shown && it.value.contains(p) }?.key }
                                    if (target != null) onMove(t.key, target)
                                    dragKey = null; dragOff = androidx.compose.ui.geometry.Offset.Zero
                                },
                                onDragCancel = { dragKey = null; dragOff = androidx.compose.ui.geometry.Offset.Zero },
                            )
                        })
                        .graphicsLayer {
                            if (dragging) { translationX = dragOff.x; translationY = dragOff.y; scaleX = 1.06f; scaleY = 1.06f; shadowElevation = 12f }
                        }
                        .padding(2.dp * scale).clip(RoundedCornerShape(14.dp)).background(if (dragging) Color(0x33808A9A) else Color(0x17808A9A))
                        .padding(start = tilePad, end = tilePad, top = 4.dp * scale, bottom = 5.dp * scale)) {
                        Row(Modifier.height(14.dp * scale), verticalAlignment = Alignment.CenterVertically) {
                            if (g.icons) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(Widget.iconOf(t.key)), null,
                                Modifier.padding(end = 3.dp * scale).size(12.dp * scale), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(accent))
                            Text(t.title, color = dim, fontSize = sz(g.titleDp), lineHeight = sz(g.titleDp) * 1.2f, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
                        }
                        val c = when { st.warn && t.warn == 2 -> Color(WidgetTiles.HOT); st.warn && t.warn == 1 -> Color(WidgetTiles.WARM); else -> text }
                        val vs = sz(g.valueDp)
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                            Text(androidx.compose.ui.text.buildAnnotatedString {
                                for ((part, small) in WidgetTiles.runs(t.value)) {
                                    if (small) { pushStyle(androidx.compose.ui.text.SpanStyle(fontSize = vs * WidgetTiles.UNIT_SCALE)); append(part); pop() } else append(part)
                                }
                            }, color = c, fontSize = vs, lineHeight = vs * 1.17f, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
                        }
                        if (st.bars && t.pct != null) LinearProgressIndicator(progress = { t.pct / 100f }, Modifier.padding(top = 2.dp).fillMaxWidth().height(3.dp),
                            color = accent, trackColor = Color(0x33808A9A), drawStopIndicator = {})
                    }
                }
            }
        }
    }
    val hidden = WidgetTiles.tiles(st.items, vals, hot, st).size - g.tiles.size
    if (hidden > 0) Hint("$hidden more ${if (hidden == 1) "value doesn't" else "values don't"} fit at this size; make the widget bigger to see ${if (hidden == 1) "it" else "them"}.")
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
