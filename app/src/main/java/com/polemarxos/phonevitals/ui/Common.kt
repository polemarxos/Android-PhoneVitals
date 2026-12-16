package com.polemarxos.phonevitals.ui

import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Check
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
    background = Color(0xFF0B1020),
    surface = Color(0xFF0B1020),
    surfaceContainer = Color(0xFF141A2B),
    surfaceContainerLow = Color(0xFF0F1526),
    surfaceContainerHigh = Color(0xFF1B2236),
    surfaceContainerHighest = Color(0xFF232B41),
    error = Red,
)

@Composable
fun Section(title: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    ElevatedCard(modifier.fillMaxWidth(), colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                action?.invoke()
            }
            content()
        }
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
        if (label != null) Text(label, style = MaterialTheme.typography.bodyMedium)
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
    Column(modifier) {
        FitText(value, MaterialTheme.typography.headlineSmall.copy(color = color, fontWeight = FontWeight.SemiBold))
        FitText(label, MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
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
