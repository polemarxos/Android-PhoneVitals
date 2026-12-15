package com.polemarxos.phonevitals.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.polemarxos.phonevitals.core.Battery
import com.polemarxos.phonevitals.core.OvItem
import com.polemarxos.phonevitals.core.OvValues
import com.polemarxos.phonevitals.core.OverlayText

/** Everything about the live overlay: on/off, what it shows, where, colours, size, transparency. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverlayScreen(vm: AppViewModel) {
    vm.prefsTick
    val p = vm.prefs
    val items = p.ovItems
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Section("Live overlay") {
            SwitchRow("Show over other apps", "A small box with temperatures and power, also over games", p.overlay) { vm.setOverlay(it) }
            if (!vm.perms.overlay) Hint("Needs “Display over other apps”; you'll be asked when you turn it on.")
            Text("Preview", style = MaterialTheme.typography.bodyMedium)
            OverlayPreview(vm)
            if (p.overlay) Hint("The overlay stays visible on this tab, so you can see your changes on it straight away.")
        }
        Section("What it shows") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OvItem.entries.forEach { it ->
                    FilterChip(selected = it in items, onClick = { vm.updateOverlay { ovItems = if (it in items) items - it else items + it } }, label = { Text(it.label) })
                }
            }
            Choice("Layout", listOf(OverlayText.LAYOUT_LINES, OverlayText.LAYOUT_ONE_LINE, OverlayText.LAYOUT_EACH), p.ovLayout,
                { when (it) { OverlayText.LAYOUT_ONE_LINE -> "One line"; OverlayText.LAYOUT_EACH -> "Each value on its own line"; else -> "A line per part" } }) { v -> vm.updateOverlay { ovLayout = v } }
            Choice("Labels", listOf(false, true), p.ovShortLabels, { if (it) "Short (Bat, Cam)" else "Full (Battery, Camera)" }) { v -> vm.updateOverlay { ovShortLabels = v } }
            Choice("Refresh", listOf(1, 2, 5), p.ovRefreshSec, { "Every $it s" }) { v -> vm.updateOverlay { ovRefreshSec = v } }
            Hint("Readings stop while the screen is off. Faster refresh uses slightly more battery while the screen is on.")
        }
        Section("Position") {
            Choice(null, listOf(0, 1, 2, 3, 4, 5), p.ovPos, {
                when (it) { 0 -> "Top left"; 1 -> "Top centre"; 2 -> "Top right"; 3 -> "Bottom left"; 4 -> "Bottom right"; else -> "Where I dragged it" }
            }) { v -> vm.updateOverlay { ovPos = v } }
            Hint("You can also drag the overlay anywhere with your finger; it stays there.")
            SwitchRow("Taps go through", "Lock the overlay so taps reach the game or app below it (it can't be dragged then, and Android makes it slightly see-through)", p.ovTouchThrough) { v -> vm.updateOverlay { ovTouchThrough = v } }
            SwitchRow("Hide while PhoneVitals is open", "So it doesn't cover the app's own title", p.ovHideInApp) { v -> vm.updateOverlay { ovHideInApp = v } }
        }
        Section("Look") {
            Text("Text colour", style = MaterialTheme.typography.bodyMedium)
            Swatches(OverlayText.TEXT_COLORS, p.ovTextColor) { c -> vm.updateOverlay { ovTextColor = c } }
            Text("Background colour", style = MaterialTheme.typography.bodyMedium)
            Swatches(OverlayText.BG_COLORS, p.ovBgColor) { c -> vm.updateOverlay { ovBgColor = c } }
            Choice("Background opacity", listOf(0, 25, 50, 70, 85, 100), p.ovBgAlpha, { if (it == 0) "None" else "$it%" }) { v -> vm.updateOverlay { ovBgAlpha = v } }
            Choice("Text size", listOf(9, 11, 13, 15, 18), p.ovTextSp, { when (it) { 9 -> "XS"; 11 -> "S"; 13 -> "M"; 15 -> "L"; else -> "XL" } }) { v -> vm.updateOverlay { ovTextSp = v } }
            Choice("Font", listOf(0, 1, 2), p.ovFont, { when (it) { 1 -> "Normal"; 2 -> "Bold"; else -> "Monospace" } }) { v -> vm.updateOverlay { ovFont = v } }
            SwitchRow("Warning colours", "Text turns yellow, then red, when the battery gets hot (${p.hotC} °C, from Settings → Alerts)", p.ovWarn) { v -> vm.updateOverlay { ovWarn = v } }
            OutlinedButton(onClick = { vm.updateOverlay { resetOverlayStyle() } }) { Text("Reset to defaults") }
        }
        Hint("Android doesn't let apps read other apps' frame rate (FPS) without root, so the overlay can't show FPS.")
    }
}

@Composable
private fun OverlayPreview(vm: AppViewModel) {
    val p = vm.prefs
    val s = vm.now
    val v = OvValues(
        batTemp = s?.tempC ?: 31.4f, batPct = s?.level ?: 76, currentMa = s?.currentMa ?: -420, watts = s?.watts ?: -1.6f,
        cpuLoad = vm.cpuLoad ?: 12, cpuTemp = s?.cpuTempC ?: 38f, gpuTemp = s?.gpuTempC ?: 36f, camTemp = 33f,
        ramPct = 54, thermal = s?.thermal?.takeIf { it > 0 }?.let { Battery.thermalName(it) },
        time = timeText(System.currentTimeMillis()),
    )
    val text = OverlayText.build(p.ovItems, v, p.ovLayout, p.ovShortLabels)
    val textColor = when {
        p.ovWarn && v.batTemp != null && v.batTemp >= p.hotC -> Color(0xFFFF6B6B)
        p.ovWarn && v.batTemp != null && v.batTemp >= p.hotC - 4 -> Color(0xFFFFC94A)
        else -> Color(p.ovTextColor)
    }
    // A stand-in for the screen below, laid out like the chosen position
    Box(Modifier.fillMaxWidth().height(120.dp).background(Color(0xFF2B3140), RoundedCornerShape(12.dp)).padding(12.dp),
        contentAlignment = when (p.ovPos) { 1 -> Alignment.TopCenter; 2 -> Alignment.TopEnd; 3 -> Alignment.BottomStart; 4 -> Alignment.BottomEnd; else -> Alignment.TopStart }) {
        Text("Game or app below", Modifier.align(Alignment.Center), color = Color(0xFF6B7385), style = MaterialTheme.typography.bodySmall)
        Text(
            text,
            Modifier.background(Color(OverlayText.withAlpha(p.ovBgColor, p.ovBgAlpha)), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 5.dp),
            color = textColor.copy(alpha = if (p.ovTouchThrough) 0.8f else 1f),
            fontSize = p.ovTextSp.sp, lineHeight = (p.ovTextSp * 1.25f).sp,
            fontFamily = if (p.ovFont == 1) FontFamily.Default else FontFamily.Monospace,
            fontWeight = if (p.ovFont == 2) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Swatches(colors: List<Int>, selected: Int, onPick: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        colors.forEach { c ->
            val on = (c and 0xFFFFFF) == (selected and 0xFFFFFF)
            Box(Modifier.size(36.dp).background(Color(c), CircleShape)
                .border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else Color(0x55FFFFFF), CircleShape)
                .clickable { onPick(c) })
        }
    }
}
