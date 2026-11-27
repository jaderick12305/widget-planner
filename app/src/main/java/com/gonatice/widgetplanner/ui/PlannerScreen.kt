package com.gonatice.widgetplanner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gonatice.widgetplanner.data.ColorUtil
import com.gonatice.widgetplanner.data.MINUTES_PER_DAY
import com.gonatice.widgetplanner.data.PlannerEvent
import com.gonatice.widgetplanner.data.Schedule
import com.gonatice.widgetplanner.ui.components.ColorPicker
import com.gonatice.widgetplanner.ui.components.SwitchRow
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PlannerScreen(vm: PlannerViewModel, compact: Boolean, onImport: () -> Unit = {}) {
    val events by vm.repo.events.collectAsStateWithLifecycle()
    val dayColors by vm.repo.dayColors.collectAsStateWithLifecycle()
    val use24h by vm.repo.use24h.collectAsStateWithLifecycle()

    // Phones open in Day view; tablets in Week view. Kept in the ViewModel after that.
    val defaultMode = if (compact) PlannerMode.DAY else PlannerMode.WEEK
    LaunchedEffect(Unit) { if (vm.mode == null) vm.mode = defaultMode }
    val mode = vm.mode ?: defaultMode
    val days = vm.visibleDays(mode)

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            PlannerToolbar(
                compact = compact,
                mode = mode,
                label = rangeLabel(days),
                onMode = { vm.mode = it },
                onPrev = { vm.step(mode, false) },
                onNext = { vm.step(mode, true) },
                onNow = { vm.goToNow() },
                onImport = onImport,
                onSettings = { vm.showDayColors = true },
            )
            androidx.compose.material3.HorizontalDivider()

            Timeline(
                days = days,
                events = events,
                dayColors = dayColors,
                use24h = use24h,
                hourHeight = if (mode == PlannerMode.DAY) 64.dp else 52.dp,
                minColumnWidth = if (compact) 132.dp else 88.dp,
                jumpSignal = vm.jumpToNow,
                onSlot = { day, minute -> vm.newEvent(day, minute) },
                onEvent = { vm.edit(it) },
                modifier = Modifier.weight(1f),
            )
        }
        FloatingActionButton(
            onClick = {
                val now = LocalTime.now()
                val start = ((now.hour * 60 + now.minute) / 30 + 1) * 30
                vm.newEvent(vm.selectedDate, start.coerceAtMost(MINUTES_PER_DAY - 30))
            },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        ) { Icon(Icons.Filled.Add, "Add event") }
    }

    vm.draft?.let { draft ->
        EventEditorDialog(
            draft = draft,
            use24h = use24h,
            onChange = { change -> vm.updateDraft(change) },
            onSave = { vm.saveDraft() },
            onDelete = { vm.deleteDraft() },
            onDismiss = { vm.closeDraft() },
        )
    }

    if (vm.showDayColors) {
        DayColorsDialog(
            colors = dayColors,
            use24h = use24h,
            onColor = { d, c -> vm.repo.setDayColor(d, c) },
            onUse24h = { vm.repo.setUse24h(it) },
            onDismiss = { vm.showDayColors = false },
        )
    }
}

/**
 * Phones: two tidy rows (view switch + actions, then ‹ date range ›).
 * Tablets: one row (‹ range ›  ·  Day/Week  ·  Now  ·  Import  ·  settings).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlannerToolbar(
    compact: Boolean,
    mode: PlannerMode,
    label: String,
    onMode: (PlannerMode) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onNow: () -> Unit,
    onImport: () -> Unit,
    onSettings: () -> Unit,
) {
    val modeSwitch: @Composable () -> Unit = {
        SingleChoiceSegmentedButtonRow {
            SegmentedButton(selected = mode == PlannerMode.DAY, onClick = { onMode(PlannerMode.DAY) }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Day") }
            SegmentedButton(selected = mode == PlannerMode.WEEK, onClick = { onMode(PlannerMode.WEEK) }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("Week") }
        }
    }
    val nav: @Composable (Modifier) -> Unit = { mod ->
        Row(mod, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrev) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, if (mode == PlannerMode.DAY) "Previous day" else "Previous week")
            }
            Text(
                label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = if (compact) Modifier.weight(1f) else Modifier,
            )
            IconButton(onClick = onNext) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, if (mode == PlannerMode.DAY) "Next day" else "Next week")
            }
        }
    }
    if (compact) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                modeSwitch()
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                TextButton(onClick = onNow) { Text("Now") }
                TextButton(onClick = onImport) { Text("Import") }
                IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, "Planner settings and day colours") }
            }
            nav(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            nav(Modifier)
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            modeSwitch()
            OutlinedButton(onClick = onNow) { Text("Jump to Now") }
            androidx.compose.material3.FilledTonalButton(onClick = onImport) { Text("Import schedule") }
            IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, "Planner settings and day colours") }
        }
    }
}

private fun rangeLabel(days: List<LocalDate>): String {
    val first = days.first()
    val last = days.last()
    return if (days.size == 1) first.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy"))
    else if (first.month == last.month) "${first.dayOfMonth}–${last.format(DateTimeFormatter.ofPattern("d MMM yyyy"))}"
    else "${first.format(DateTimeFormatter.ofPattern("d MMM"))} – ${last.format(DateTimeFormatter.ofPattern("d MMM yyyy"))}"
}

@Composable
fun Timeline(
    days: List<LocalDate>,
    events: List<PlannerEvent>,
    dayColors: Map<DayOfWeek, Int>,
    use24h: Boolean,
    hourHeight: Dp,
    minColumnWidth: Dp,
    jumpSignal: Int,
    onSlot: (LocalDate, Int) -> Unit,
    onEvent: (PlannerEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val now by produceState(LocalTime.now()) {
        while (true) {
            value = LocalTime.now()
            delay(30_000)
        }
    }
    val nowMinute = now.hour * 60 + now.minute
    val today = LocalDate.now()
    val density = LocalDensity.current

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val gutter = 52.dp
        val available = maxWidth - gutter
        val fitWidth = available / days.size
        val colWidth = if (days.size == 1 || fitWidth >= minColumnWidth) fitWidth else minColumnWidth
        val hScroll = rememberScrollState()
        val vScroll = rememberScrollState()
        val viewportPx = with(density) { maxHeight.toPx() }

        LaunchedEffect(jumpSignal, days.first()) {
            // Wait one frame so the scroll ranges are measured.
            androidx.compose.runtime.withFrameNanos { }
            val hourPx = with(density) { hourHeight.toPx() }
            val target = (nowMinute / 60f * hourPx - viewportPx / 3f).toInt().coerceAtLeast(0)
            vScroll.animateScrollTo(target)
            val index = days.indexOf(today)
            if (index > 0 && colWidth * days.size > available) {
                hScroll.animateScrollTo(with(density) { (colWidth * index).toPx() }.toInt())
            }
        }

        Column(Modifier.fillMaxSize()) {
            // Day headers (scroll horizontally together with the grid on phones).
            Row {
                Box(Modifier.width(gutter))
                Row(Modifier.horizontalScroll(hScroll, enabled = false)) {
                    days.forEach { day -> DayHeader(day, day == today, dayColors[day.dayOfWeek] ?: 0, colWidth) }
                }
            }
            Row(Modifier.weight(1f).verticalScroll(vScroll)) {
                TimeGutter(gutter, hourHeight, use24h)
                Row(Modifier.horizontalScroll(hScroll)) {
                    days.forEach { day ->
                        DayColumn(
                            day = day,
                            isToday = day == today,
                            nowMinute = nowMinute,
                            occurrences = Schedule.occurrencesOn(events, day),
                            background = dayColors[day.dayOfWeek] ?: 0,
                            width = colWidth,
                            hourHeight = hourHeight,
                            use24h = use24h,
                            onSlot = { minute -> onSlot(day, minute) },
                            onEvent = onEvent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayHeader(day: LocalDate, isToday: Boolean, color: Int, width: Dp) {
    val bg = if (color != 0) Color(color) else MaterialTheme.colorScheme.surfaceContainer
    val fg = if (color != 0) Color(ColorUtil.onColor(color)) else MaterialTheme.colorScheme.onSurface
    Column(
        Modifier.width(width).background(bg).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), color = fg, fontSize = 13.sp)
        Box(
            Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(if (isToday) MaterialTheme.colorScheme.primary else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "${day.dayOfMonth}",
                color = if (isToday) MaterialTheme.colorScheme.onPrimary else fg,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
            )
        }
    }
}

@Composable
private fun TimeGutter(width: Dp, hourHeight: Dp, use24h: Boolean) {
    Column(Modifier.width(width)) {
        for (h in 0 until 24) {
            Box(Modifier.height(hourHeight).fillMaxWidth().padding(end = 6.dp), contentAlignment = Alignment.TopEnd) {
                Text(
                    if (use24h) String.format("%02d:00", h) else Schedule.formatMinute(h * 60, false).replace(":00", ""),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DayColumn(
    day: LocalDate,
    isToday: Boolean,
    nowMinute: Int,
    occurrences: List<com.gonatice.widgetplanner.data.Occurrence>,
    background: Int,
    width: Dp,
    hourHeight: Dp,
    use24h: Boolean,
    onSlot: (Int) -> Unit,
    onEvent: (PlannerEvent) -> Unit,
) {
    val bg = if (background != 0) Color(background) else MaterialTheme.colorScheme.surface
    val lineColor = if (background != 0 && !ColorUtil.isLight(background)) Color.White.copy(alpha = 0.18f)
    else MaterialTheme.colorScheme.outlineVariant
    val density = LocalDensity.current
    val hourPx = with(density) { hourHeight.toPx() }
    val todayTint = MaterialTheme.colorScheme.primary
    val dayLabel = day.format(DateTimeFormatter.ofPattern("EEEE d MMMM"))

    Box(
        Modifier
            .width(width)
            .height(hourHeight * 24)
            .background(bg)
            .then(if (isToday) Modifier.border(2.dp, todayTint.copy(alpha = 0.6f)) else Modifier)
            .drawBehind {
                for (h in 0..24) {
                    val y = h * hourPx
                    drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    if (h < 24) drawLine(lineColor.copy(alpha = lineColor.alpha * 0.4f), Offset(0f, y + hourPx / 2), Offset(size.width, y + hourPx / 2), strokeWidth = 1f)
                }
                drawLine(lineColor, Offset(0f, 0f), Offset(0f, size.height), strokeWidth = 1f)
            }
            .pointerInput(day, hourPx) {
                detectTapGestures { offset ->
                    val minute = ((offset.y / hourPx) * 60f).toInt()
                    onSlot((minute / 30) * 30)
                }
            }
            .semantics { contentDescription = "$dayLabel timeline. Tap a time to add an event." },
    ) {
        Schedule.lanes(occurrences).forEach { (o, lane, count) ->
            val laneWidth = width / count
            val top = hourHeight * (o.startOnDay / 60f)
            val minHeight = 22.dp
            val h = maxOf(hourHeight * ((o.endOnDay - o.startOnDay) / 60f), minHeight)
            val c = o.event.color
            Column(
                Modifier
                    .offset(x = laneWidth * lane + 2.dp, y = top + 1.dp)
                    .width(laneWidth - 4.dp)
                    .height(h - 2.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(c))
                    .clickable { onEvent(o.event) }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            ) {
                val fg = Color(ColorUtil.onColor(c))
                Text(
                    (if (o.continued) "↳ " else "") + o.event.title.ifBlank { "(No title)" },
                    color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = if (h > 44.dp) 2 else 1, overflow = TextOverflow.Ellipsis,
                )
                if (h > 36.dp) {
                    val end = Schedule.formatMinute(o.event.startMinute + o.event.durationMinutes, use24h)
                    Text(
                        "${Schedule.formatMinute(o.event.startMinute, use24h)}–$end" + if (o.event.repeatDays.isNotEmpty()) " ⟳" else "",
                        color = fg.copy(alpha = 0.85f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (isToday) {
            val y = hourHeight * (nowMinute / 60f)
            Box(Modifier.offset(y = y - 1.dp).fillMaxWidth().height(2.dp).background(Color(0xFFE53935)))
            Box(Modifier.offset(x = (-4).dp, y = y - 5.dp).size(10.dp).clip(CircleShape).background(Color(0xFFE53935)))
        }
    }
}

@Composable
private fun DayColorsDialog(
    colors: Map<DayOfWeek, Int>,
    use24h: Boolean,
    onColor: (DayOfWeek, Int) -> Unit,
    onUse24h: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        title = { Text("Planner settings") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SwitchRow("24-hour times", use24h, onUse24h)
                Text(
                    "Column backgrounds are separate from event colours.",
                    style = MaterialTheme.typography.bodySmall,
                )
                DayOfWeek.values().forEach { d ->
                    ColorPicker(
                        label = d.getDisplayName(TextStyle.FULL, Locale.getDefault()),
                        color = colors[d] ?: 0,
                        onChange = { onColor(d, it) },
                        swatches = ColorUtil.pastel,
                        allowNone = true,
                    )
                }
            }
        },
    )
}

/** Used by the dashboard: the rest of today's events. */
fun upcomingToday(events: List<PlannerEvent>): List<com.gonatice.widgetplanner.data.Occurrence> {
    val now = LocalTime.now().let { it.hour * 60 + it.minute }
    return Schedule.occurrencesOn(events, LocalDate.now()).filter { it.endOnDay > now }
}

@Composable
fun ColorDot(color: Int, modifier: Modifier = Modifier) {
    Box(modifier.size(12.dp).clip(CircleShape).background(Color(color)))
}
