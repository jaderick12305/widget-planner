package com.gonatice.widgetplanner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gonatice.widgetplanner.data.ClockFonts
import com.gonatice.widgetplanner.data.ClockSettings
import com.gonatice.widgetplanner.data.ClockSizing
import com.gonatice.widgetplanner.data.WidgetLook
import com.gonatice.widgetplanner.ui.components.ColorPicker
import com.gonatice.widgetplanner.ui.components.GlassCard
import com.gonatice.widgetplanner.ui.components.WidgetTextShadow
import com.gonatice.widgetplanner.ui.components.LabeledSlider
import com.gonatice.widgetplanner.ui.components.SectionCard
import com.gonatice.widgetplanner.ui.components.SwitchRow
import com.gonatice.widgetplanner.ui.components.WallpaperBox
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Approximate launcher sizes (dp) to preview how the clock adapts when resized. */
private val previewSizes = listOf(
    "2×1" to (130f to 60f),
    "3×1" to (200f to 70f),
    "3×2" to (200f to 130f),
    "4×2" to (280f to 140f),
    "5×2" to (360f to 150f),
    "4×4" to (280f to 280f),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClockEditorScreen(
    title: String,
    settings: ClockSettings,
    onChange: (ClockSettings) -> Unit,
    primaryLabel: String,
    onPrimary: () -> Unit,
    onBack: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
            )
        },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val wide = maxWidth >= 720.dp
            if (wide) {
                Row(Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1f)) { ClockPreviewPanel(settings) }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        ClockControls(settings, onChange)
                        ActionRow(primaryLabel, onPrimary, secondaryLabel, onSecondary)
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ClockPreviewPanel(settings)
                    ClockControls(settings, onChange)
                    ActionRow(primaryLabel, onPrimary, secondaryLabel, onSecondary)
                }
            }
        }
    }
}

@Composable
private fun ActionRow(primaryLabel: String, onPrimary: () -> Unit, secondaryLabel: String?, onSecondary: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = onPrimary, modifier = Modifier.weight(1f)) { Text(primaryLabel) }
        if (secondaryLabel != null && onSecondary != null) {
            androidx.compose.material3.OutlinedButton(onClick = onSecondary, modifier = Modifier.weight(1f)) { Text(secondaryLabel) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClockPreviewPanel(settings: ClockSettings) {
    var sizeIndex by rememberSaveable { mutableIntStateOf(2) }
    SectionCard("Live preview") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            previewSizes.forEachIndexed { i, (label, _) ->
                FilterChip(selected = i == sizeIndex, onClick = { sizeIndex = i }, label = { Text(label) })
            }
        }
        val (w, h) = previewSizes[sizeIndex].second
        WallpaperBox(Modifier.fillMaxWidth().height(320.dp)) {
            ClockPreview(settings, w, h)
        }
        Text(
            "Preview sizes are approximate; the launcher decides the real cell size. Text auto-fits the space it gets.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Compose rendering of the widget using the same sizing maths as ClockWidgetProvider. */
@Composable
fun ClockPreview(settings: ClockSettings, widthDp: Float, heightDp: Float) {
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            value = LocalDateTime.now()
            delay(1000)
        }
    }
    val m = ClockSizing.compute(settings, widthDp, heightDp)
    val variant = settings.variant
    val density = LocalDensity.current
    val color = Color(settings.textColor).copy(alpha = settings.textAlpha)
    val dateColor = Color(settings.textColor).copy(alpha = 0.95f)
    fun style(sizeDp: Float) = with(density) {
        TextStyle(
            fontFamily = variant.composeFamily,
            fontWeight = variant.composeWeight,
            fontSize = sizeDp.dp.toSp(),
            color = color,
        )
    }
    GlassCard(
        look = settings.look,
        solidColor = settings.bgColor,
        alpha = settings.bgAlpha,
        modifier = Modifier.size(widthDp.dp, heightDp.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (m.showDate) {
                Text(
                    now.format(DateTimeFormatter.ofPattern(m.datePattern)),
                    style = style(m.dateDp).copy(color = dateColor, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
                    maxLines = 1,
                )
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    now.format(DateTimeFormatter.ofPattern(ClockSizing.timePattern(settings))),
                    style = style(m.timeDp).copy(letterSpacing = (-0.02).em, lineHeight = (m.timeDp * 1.02f).let { with(density) { it.dp.toSp() } }),
                    maxLines = 1,
                )
                if (m.showAmPm) {
                    Text(
                        now.format(DateTimeFormatter.ofPattern("a")),
                        style = style(m.ampmDp),
                        maxLines = 1,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ClockControls(s: ClockSettings, onChange: (ClockSettings) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard("Font") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ClockFonts.all.forEach { f ->
                    FilterChip(
                        selected = f.key == s.font,
                        onClick = { onChange(s.copy(font = f.key, weight = ClockFonts.variant(f.key, s.weight).weightKey)) },
                        label = { Text(f.label) },
                    )
                }
            }
            Text("Weight", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ClockFonts.font(s.font).variants.forEach { v ->
                    FilterChip(
                        selected = v.weightKey == s.variant.weightKey,
                        onClick = { onChange(s.copy(weight = v.weightKey)) },
                        label = { Text(v.weightLabel) },
                    )
                }
            }
            LabeledSlider(
                label = "Text size",
                value = s.textScale,
                range = 0.5f..1.5f,
                valueText = "${(s.textScale * 100).toInt()}% of fit",
                onChange = { onChange(s.copy(textScale = (it * 20).toInt() / 20f)) },
            )
        }
        SectionCard("Time format") {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !s.use24h,
                    onClick = { onChange(s.copy(use24h = false)) },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                ) { Text("12-hour") }
                SegmentedButton(
                    selected = s.use24h,
                    onClick = { onChange(s.copy(use24h = true)) },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                ) { Text("24-hour") }
            }
            SwitchRow("Show date", s.showDate, { onChange(s.copy(showDate = it)) })
            if (!s.use24h) SwitchRow("Show AM/PM", s.showAmPm, { onChange(s.copy(showAmPm = it)) })
        }
        SectionCard("Style") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WidgetLook.values().forEach { l ->
                    FilterChip(selected = s.look == l, onClick = { onChange(s.copy(look = l)) }, label = { Text(l.label) })
                }
            }
            Text(
                "No background gives the lock-screen look: big see-through digits right on your wallpaper. Glass styles add a translucent card.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SectionCard("Colours") {
            ColorPicker("Text colour", s.textColor, { onChange(s.copy(textColor = it)) })
            LabeledSlider(
                label = "Glass digits (see-through)",
                value = 1f - s.textAlpha,
                range = 0f..0.7f,
                valueText = if (s.textAlpha >= 0.98f) "Solid" else "${((1f - s.textAlpha) * 100).toInt()}%",
                onChange = { onChange(s.copy(textAlpha = 1f - (it * 20).toInt() / 20f)) },
            )
            if (s.look == WidgetLook.SOLID) ColorPicker("Background colour", s.bgColor, { onChange(s.copy(bgColor = it)) })
            if (s.look != WidgetLook.CLEAR) LabeledSlider(
                label = if (s.look == WidgetLook.SOLID) "Background opacity" else "Glass strength",
                value = s.bgAlpha,
                range = 0f..1f,
                valueText = "${(s.bgAlpha * 100).toInt()}%",
                onChange = { onChange(s.copy(bgAlpha = (it * 20).toInt() / 20f)) },
            )
        }
    }
}
