package com.gonatice.widgetplanner.ui.components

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gonatice.widgetplanner.data.ColorUtil

@Composable
fun SectionCard(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    onChange: (Float) -> Unit,
) {
    Column {
        Row {
            Text(label, Modifier.weight(1f))
            Text(valueText, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

/** Swatch grid + hex field. [allowNone] adds a "default" swatch that returns 0. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPicker(
    label: String,
    color: Int,
    onChange: (Int) -> Unit,
    swatches: List<Int> = ColorUtil.palette,
    allowNone: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (allowNone) {
                Swatch(color = null, selected = color == 0) { onChange(0) }
            }
            swatches.forEach { c -> Swatch(color = c, selected = ColorUtil.opaque(c) == ColorUtil.opaque(color) && color != 0) { onChange(c) } }
        }
        var hex by remember { mutableStateOf(if (color == 0) "" else ColorUtil.toHex(color)) }
        LaunchedEffect(color) {
            val current = ColorUtil.parseHex(hex)
            if (current == null || ColorUtil.opaque(current) != ColorUtil.opaque(color)) {
                hex = if (color == 0) "" else ColorUtil.toHex(color)
            }
        }
        OutlinedTextField(
            value = hex,
            onValueChange = { text ->
                hex = text
                ColorUtil.parseHex(text)?.let { onChange(ColorUtil.opaque(it)) }
            },
            label = { Text("Hex colour") },
            singleLine = true,
            modifier = Modifier.width(180.dp),
        )
    }
}

@Composable
private fun Swatch(color: Int?, selected: Boolean, onClick: () -> Unit) {
    val desc = if (color == null) "Default colour" else "Colour ${ColorUtil.toHex(color)}"
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(if (color == null) MaterialTheme.colorScheme.surfaceVariant else Color(color))
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        when {
            selected && color != null ->
                Icon(Icons.Filled.Check, contentDescription = null, tint = Color(ColorUtil.onColor(color)), modifier = Modifier.size(18.dp))
            color == null -> Text("–", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Rounded mock of a home-screen wallpaper so widget previews read like they do on the launcher. */
@Composable
fun WallpaperBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                androidx.compose.ui.graphics.Brush.linearGradient(
                    listOf(Color(0xFF314F7A), Color(0xFF6A4C93), Color(0xFFB56576))
                )
            )
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
fun HSpacer(w: Int) = Spacer(Modifier.width(w.dp))

/** Compose twin of the widget backgrounds (glass_bg / glass_smoked / solid) for previews. */
@Composable
fun GlassCard(
    look: com.gonatice.widgetplanner.data.WidgetLook,
    modifier: Modifier = Modifier,
    solidColor: Int = 0xFF1C1F26.toInt(),
    alpha: Float = 0.7f,
    corner: androidx.compose.ui.unit.Dp = 26.dp,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(corner)
    val a = if (look == com.gonatice.widgetplanner.data.WidgetLook.SOLID) alpha else 0.35f + alpha * 0.65f
    if (look == com.gonatice.widgetplanner.data.WidgetLook.CLEAR) {
        Box(modifier, contentAlignment = Alignment.Center) { content() }
        return
    }
    val brush = when (look) {
        com.gonatice.widgetplanner.data.WidgetLook.GLASS -> androidx.compose.ui.graphics.Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.30f * a), Color.White.copy(alpha = 0.15f * a), Color.White.copy(alpha = 0.08f * a))
        )
        com.gonatice.widgetplanner.data.WidgetLook.SMOKED -> androidx.compose.ui.graphics.Brush.linearGradient(
            listOf(Color(0xFF202430).copy(alpha = 0.65f * a), Color(0xFF0E1016).copy(alpha = 0.55f * a))
        )
        else -> androidx.compose.ui.graphics.SolidColor(Color(ColorUtil.withAlpha(solidColor, a)))
    }
    val edge = when (look) {
        com.gonatice.widgetplanner.data.WidgetLook.GLASS -> Color.White.copy(alpha = 0.35f)
        com.gonatice.widgetplanner.data.WidgetLook.SMOKED -> Color.White.copy(alpha = 0.2f)
        else -> Color.Transparent
    }
    Box(
        modifier.clip(shape).background(brush).border(1.dp, edge, shape),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Shadow used on widget text so it reads on any wallpaper. */
val WidgetTextShadow = androidx.compose.ui.graphics.Shadow(
    color = Color.Black.copy(alpha = 0.3f),
    offset = androidx.compose.ui.geometry.Offset(0f, 2f),
    blurRadius = 10f,
)
