package com.polemarxos.phonevitals.ui

import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val Green = Color(0xFF22C55E)
val Sky = Color(0xFF60A5FA)
val Orange = Color(0xFFF97316)
val Amber = Color(0xFFFFC94A)
val Red = Color(0xFFFF6B6B)
val Violet = Color(0xFFB794F6)

val AppColors = darkColorScheme(
    primary = Green,
    onPrimary = Color(0xFF00290F),
    primaryContainer = Color(0xFF0F3D22),
    onPrimaryContainer = Color(0xFFB7F5CB),
    secondary = Sky,
    secondaryContainer = Color(0xFF1C3150),
    onSecondaryContainer = Color(0xFFD5E6FF),
    tertiary = Orange,
    background = Color(0xFF090D18),
    surface = Color(0xFF090D18),
    onSurface = Color(0xFFE8ECF4),
    onSurfaceVariant = Color(0xFF8F9AB0),
    surfaceContainerLowest = Color(0xFF070A13),
    surfaceContainerLow = Color(0xFF0D1220),
    surfaceContainer = Color(0xFF121827),
    surfaceContainerHigh = Color(0xFF192032),
    surfaceContainerHighest = Color(0xFF212A3F),
    outline = Color(0xFF3A455E),
    outlineVariant = Color(0xFF1F283B),
    error = Red,
)

/** A card: rounded, with a thin border and a title (an optional icon in the accent colour, and an action on the right). */
/** A fitting icon for a card by its title, so every card has one without listing it everywhere. */
fun sectionIcon(title: String): androidx.compose.ui.graphics.vector.ImageVector {
    val t = title.lowercase()
    val I = androidx.compose.material.icons.Icons.Filled
    return when {
        "overlay" in t -> androidx.compose.material.icons.Icons.Filled.Layers
        "widget" in t -> androidx.compose.material.icons.Icons.Filled.Widgets
        "what it shows" in t || "details" in t -> androidx.compose.material.icons.Icons.Filled.Tune
        "theme" in t || "look" in t -> androidx.compose.material.icons.Icons.Filled.Palette
        "position" in t -> androidx.compose.material.icons.Icons.Filled.OpenWith
        "layout" in t -> androidx.compose.material.icons.Icons.Filled.GridView
        "tap" == t -> androidx.compose.material.icons.Icons.Filled.TouchApp
        "ram" in t || "storage" in t -> androidx.compose.material.icons.Icons.Filled.SdStorage
        "throttl" in t -> androidx.compose.material.icons.Icons.Filled.LocalFireDepartment
        "bench" in t || "result" in t || "running" in t -> androidx.compose.material.icons.Icons.Filled.Speed
        "ranking" in t || "compare" in t -> androidx.compose.material.icons.Icons.Filled.Leaderboard
        "capacity" in t || "health" in t || "battery" in t -> androidx.compose.material.icons.Icons.Filled.BatteryStd
        "charge" in t -> androidx.compose.material.icons.Icons.Filled.BatteryChargingFull
        "sensor" in t || "temperature" in t -> androidx.compose.material.icons.Icons.Filled.Thermostat
        "cpu" in t || "processor" in t -> androidx.compose.material.icons.Icons.Filled.Memory
        "screen" in t || "app" in t || "usage" in t -> androidx.compose.material.icons.Icons.Filled.PhoneAndroid
        "night" in t || "overnight" in t -> androidx.compose.material.icons.Icons.Filled.Bedtime
        "day" in t || "history" in t || "summary" in t || "period" in t || "since" in t -> androidx.compose.material.icons.Icons.Filled.Insights
        "alert" in t -> androidx.compose.material.icons.Icons.Filled.NotificationsActive
        "log" in t -> androidx.compose.material.icons.Icons.Filled.FiberManualRecord
        "export" in t || "data" in t -> androidx.compose.material.icons.Icons.Filled.Folder
        "phone settings" in t || "set up" in t -> androidx.compose.material.icons.Icons.Filled.Settings
        "about" in t -> androidx.compose.material.icons.Icons.Filled.Info
        else -> I.Circle
    }
}

@Composable
fun Section(title: String, modifier: Modifier = Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector? = sectionIcon(title),
            action: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    androidx.compose.material3.Surface(modifier.fillMaxWidth(), shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Box(Modifier.size(28.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center) { androidx.compose.material3.Icon(icon, null, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.primary) }
                    Spacer(Modifier.width(10.dp))
                }
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                action?.invoke()
            }
            content()
        }
    }
}

/** A small tile with a label, a big value in its colour and an optional line under it. */
@Composable
fun StatTile(label: String, value: String, color: Color, modifier: Modifier = Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, sub: String? = null) {
    androidx.compose.material3.Surface(modifier, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) { androidx.compose.material3.Icon(icon, null, Modifier.size(15.dp), tint = color); Spacer(Modifier.width(6.dp)) }
                FitText(label, MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
            }
            FitText(value, MaterialTheme.typography.titleLarge.copy(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold))
            if (sub != null) FitText(sub, MaterialTheme.typography.labelSmall.copy(color = color))
        }
    }
}

/** A ring gauge (0–100) with text in the middle. */
@Composable
fun RingGauge(pct: Int, color: Color, modifier: Modifier = Modifier, stroke: androidx.compose.ui.unit.Dp = 10.dp, content: @Composable () -> Unit) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(modifier, contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            val w = stroke.toPx()
            val st = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            val inset = w / 2
            val sz = androidx.compose.ui.geometry.Size(size.width - w, size.height - w)
            val tl = androidx.compose.ui.geometry.Offset(inset, inset)
            drawArc(track, 135f, 270f, false, tl, sz, style = st)
            drawArc(color, 135f, 270f * pct.coerceIn(0, 100) / 100f, false, tl, sz, style = st)
        }
        content()
    }
}

@Composable
fun LabelRow(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.secondary) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(label, Modifier.weight(0.45f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Text(value, Modifier.weight(0.55f), style = MaterialTheme.typography.bodyMedium, color = valueColor)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choice(label: String?, options: List<T>, selected: T, text: (T) -> String = { it.toString() }, onSelect: (T) -> Unit) {
    Column {
        if (label != null) Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { o -> FilterChip(selected = o == selected, onClick = { onSelect(o) }, label = { Text(text(o)) }) }
        }
    }
}

@Composable
fun SwitchRow(label: String, hint: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked, onChange, enabled = enabled)
    }
}

@Composable
fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun BigValue(value: String, label: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        FitText(value, MaterialTheme.typography.headlineSmall.copy(color = color, fontWeight = FontWeight.SemiBold))
        FitText(label, MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
    }
}

/** One line of text that gets smaller instead of being cut off (narrow phones, large font). */
@Composable
fun FitText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    val max = if (style.fontSize.isSp) style.fontSize else 14.sp
    BasicText(text, modifier, style = style, maxLines = 1, softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = max, stepSize = 0.5.sp))
}

fun tempColor(t: Float, hot: Int): Color = when {
    t >= hot -> Red
    t >= hot - 4 -> Amber
    else -> Green
}

fun fmt1(v: Float) = String.format(Locale.US, "%.1f", v)

fun timeText(t: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(t))
fun dateTimeText(t: Long): String = SimpleDateFormat("d MMM HH:mm", Locale.getDefault()).format(Date(t))
/** "today 06:12 (2 h 40 min ago)", "yesterday 22:40 (…)", "Mon 14 Dec 22:40 (…)". */
fun sinceText(t: Long, now: Long = System.currentTimeMillis()): String {
    val day = java.util.Calendar.getInstance().apply { timeInMillis = now; set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }.timeInMillis
    val whenText = when {
        t >= day -> "today " + timeText(t)
        t >= day - 86_400_000L -> "yesterday " + timeText(t)
        else -> SimpleDateFormat("EEE d MMM HH:mm", Locale.getDefault()).format(Date(t))
    }
    return "$whenText (${durationText(now - t)} ago)"
}

fun dayText(t: Long): String = SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(Date(t))

fun durationText(ms: Long): String {
    val m = ms / 60_000
    return when {
        m >= 60 -> "${m / 60} h ${m % 60} min"
        else -> "$m min"
    }
}

/**
 * A tidy picker: values listed under their category (Battery, Since last charge, …), each a chip with a tick when
 * chosen. [number] shows the order a value was picked in (the widget uses it), or null.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun <T> GroupedPicker(items: List<T>, group: (T) -> String, label: (T) -> String, selected: (T) -> Boolean, number: (T) -> Int? = { null }, onToggle: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        com.polemarxos.phonevitals.core.ItemGroups.ORDER.forEach { g ->
            val inGroup = items.filter { group(it) == g }
            if (inGroup.isEmpty()) return@forEach
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(g.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 0.8.sp)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    inGroup.forEach { it ->
                        val on = selected(it)
                        androidx.compose.material3.FilterChip(
                            selected = on, onClick = { onToggle(it) },
                            label = { Text(label(it)) },
                            leadingIcon = if (!on) null else {
                                {
                                    val n = number(it)
                                    if (n != null) Box(Modifier.size(18.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                                        Text("$n", color = MaterialTheme.colorScheme.onPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    } else androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Check, null, Modifier.size(18.dp))
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
