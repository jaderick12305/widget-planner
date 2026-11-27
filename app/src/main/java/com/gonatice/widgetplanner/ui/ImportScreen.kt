package com.gonatice.widgetplanner.ui

import android.app.Application
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gonatice.widgetplanner.data.ImportItem
import com.gonatice.widgetplanner.data.MINUTES_PER_DAY
import com.gonatice.widgetplanner.data.PlannerEvent
import com.gonatice.widgetplanner.data.PlannerRepository
import com.gonatice.widgetplanner.data.ScheduleImporter
import com.gonatice.widgetplanner.data.Schedule
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Editable row on the review screen. */
data class ImportRow(val key: Int, val item: ImportItem, val selected: Boolean = true)

/** Keeps the import (and your edits) across rotation. */
class ImportViewModel(app: Application) : AndroidViewModel(app) {
    val rows = mutableStateListOf<ImportRow>()
    var busy by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var rawText by mutableStateOf("")
    var startDate by mutableStateOf(LocalDate.now())
    var done by mutableStateOf<Int?>(null)
    private var nextKey = 0

    private fun show(items: List<ImportItem>, source: String, raw: String) {
        rows.clear()
        items.forEach { rows += ImportRow(nextKey++, it) }
        rawText = raw
        message = if (items.isEmpty()) "Couldn't find classes with days and times in this $source. Check the text below, edit it, or paste it instead."
        else "Found ${items.size} from your $source. Check them, then add to the planner."
    }

    fun readUri(uri: Uri) {
        busy = true; message = null; done = null
        viewModelScope.launch {
            try {
                val r = ScheduleImporter.read(getApplication(), uri)
                show(r.items, r.source, r.rawText)
            } catch (e: Exception) {
                message = "Couldn't read that file (${e.message ?: e.javaClass.simpleName})."
            } finally {
                busy = false
            }
        }
    }

    fun readText(text: String) {
        done = null
        show(ScheduleImporter.parsePasted(text), "text", text)
    }

    fun update(key: Int, f: (ImportRow) -> ImportRow) {
        val i = rows.indexOfFirst { it.key == key }
        if (i >= 0) rows[i] = f(rows[i])
    }

    fun remove(key: Int) { rows.removeAll { it.key == key } }

    fun addRow() {
        rows += ImportRow(nextKey++, ImportItem("New class", setOf(startDate.dayOfWeek), 8 * 60, 9 * 60))
    }

    fun save() {
        val palette = listOf(0xFF3D5AFE, 0xFF00897B, 0xFFE53935, 0xFFFB8C00, 0xFF8E24AA, 0xFF1E88E5, 0xFF43A047, 0xFFD81B60, 0xFF6D4C41, 0xFF546E7A)
            .map { it.toInt() }
        val colorFor = HashMap<String, Int>()
        val events = rows.filter { it.selected && it.item.title.isNotBlank() }.map { r ->
            val it = r.item
            val color = colorFor.getOrPut(it.title.lowercase()) { palette[colorFor.size % palette.size] }
            val duration = if (it.end > it.start) it.end - it.start else it.end + MINUTES_PER_DAY - it.start
            val oneOff = it.days.isEmpty() && it.date != null
            PlannerEvent(
                title = it.title.trim(),
                notes = listOf(it.notes, "Imported").filter { n -> n.isNotBlank() }.joinToString(" · "),
                // Weekly items start on the chosen date; one-off items keep their own date.
                date = if (oneOff) it.date!! else startDate,
                startMinute = it.start,
                durationMinutes = duration.coerceIn(5, MINUTES_PER_DAY),
                color = color,
                repeatDays = it.days,
            )
        }
        PlannerRepository.get(getApplication()).addAll(events)
        done = events.size
        rows.clear()
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ImportScreen(onBack: () -> Unit, onDone: () -> Unit) {
    val vm: ImportViewModel = viewModel()
    var pasting by rememberSaveable { mutableStateOf(false) }
    var pasted by rememberSaveable { mutableStateOf("") }
    var pickDate by rememberSaveable { mutableStateOf(false) }
    val use24h by PlannerRepository.get(androidx.compose.ui.platform.LocalContext.current).use24h.collectAsStateWithLifecycle()

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::readUri) }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::readUri) }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Import schedule") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Card(Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Upload your class schedule", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Use a screenshot or photo of your registration form or timetable, a PDF, a calendar file (.ics) or a CSV. " +
                                "Text is read on your device. You can check and edit everything before it's added.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                                Text("Photo or screenshot")
                            }
                            FilledTonalButton(onClick = {
                                pickFile.launch(arrayOf("application/pdf", "text/calendar", "text/csv", "text/comma-separated-values", "text/plain", "image/*"))
                            }) { Text("PDF / .ics / CSV") }
                            OutlinedButton(onClick = { pasting = !pasting }) { Text(if (pasting) "Hide paste box" else "Paste text") }
                        }
                        if (pasting) {
                            OutlinedTextField(
                                value = pasted, onValueChange = { pasted = it },
                                label = { Text("One class per line, e.g. IT 401 Capstone | MWF | 1:00-2:30 PM") },
                                minLines = 4, modifier = Modifier.fillMaxWidth(),
                            )
                            Button(onClick = { vm.readText(pasted) }, enabled = pasted.isNotBlank()) { Text("Read text") }
                        }
                        if (vm.busy) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(22.dp)); Spacer(Modifier.width(10.dp)); Text("Reading your schedule…")
                            }
                        }
                        vm.message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                        vm.done?.let { n ->
                            Text("Added $n event${if (n == 1) "" else "s"} to your planner.", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                            Button(onClick = onDone) { Text("Open planner") }
                        }
                    }
                }
            }

            if (vm.rows.isNotEmpty()) {
                item {
                    Row(Modifier.widthIn(max = 760.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Repeat weekly starting", Modifier.weight(1f))
                        OutlinedButton(onClick = { pickDate = true }) { Text(vm.startDate.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy"))) }
                    }
                }
                itemsIndexed(vm.rows, key = { _, r -> r.key }) { _, row ->
                    ImportRowCard(row, use24h, onChange = { f -> vm.update(row.key, f) }, onRemove = { vm.remove(row.key) })
                }
                item {
                    Row(Modifier.widthIn(max = 760.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.addRow() }) { Text("Add a row") }
                        Spacer(Modifier.weight(1f))
                        val count = vm.rows.count { it.selected }
                        Button(onClick = { vm.save() }, enabled = count > 0) { Text("Add $count to planner") }
                    }
                }
            }

            if (vm.rows.isEmpty() && vm.rawText.isNotBlank() && vm.done == null) {
                item {
                    Card(Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Text found", style = MaterialTheme.typography.titleSmall)
                            Text(vm.rawText.take(1500), style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { pasted = vm.rawText; pasting = true }) { Text("Edit this text and try again") }
                        }
                    }
                }
            }
        }
    }

    if (pickDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = vm.startDate.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { vm.startDate = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    pickDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ImportRowCard(row: ImportRow, use24h: Boolean, onChange: ((ImportRow) -> ImportRow) -> Unit, onRemove: () -> Unit) {
    var picker by rememberSaveable(row.key) { mutableStateOf("") }
    val it = row.item
    Card(Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = row.selected, onCheckedChange = { c -> onChange { r -> r.copy(selected = c) } })
                OutlinedTextField(
                    value = it.title,
                    onValueChange = { v -> onChange { r -> r.copy(item = r.item.copy(title = v)) } },
                    singleLine = true, label = { Text("Title") }, modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onRemove) { Icon(Icons.Filled.Delete, "Remove") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DayOfWeek.values().forEach { d ->
                    val on = d in it.days
                    FilterChip(
                        selected = on,
                        onClick = { onChange { r -> r.copy(item = r.item.copy(days = if (on) r.item.days - d else r.item.days + d)) } },
                        label = { Text(d.getDisplayName(TextStyle.SHORT, Locale.getDefault())) },
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { picker = "start" }) { Text(Schedule.formatMinute(it.start, use24h)) }
                Text("to")
                OutlinedButton(onClick = { picker = "end" }) { Text(Schedule.formatMinute(it.end, use24h)) }
                if (it.days.isEmpty() && it.date != null) {
                    Text("One-off · ${it.date.format(DateTimeFormatter.ofPattern("d MMM"))}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
    if (picker.isNotEmpty()) {
        val current = if (picker == "start") it.start else it.end
        val state = rememberTimePickerState(current / 60, current % 60, use24h)
        AlertDialog(
            onDismissRequest = { picker = "" },
            confirmButton = {
                TextButton(onClick = {
                    val m = state.hour * 60 + state.minute
                    val which = picker
                    onChange { r -> r.copy(item = if (which == "start") r.item.copy(start = m) else r.item.copy(end = m)) }
                    picker = ""
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picker = "" }) { Text("Cancel") } },
            text = { TimePicker(state = state) },
        )
    }
}

@Suppress("unused")
@Composable
private fun Dot(color: Int) = Box(Modifier.size(10.dp).clip(CircleShape).background(Color(color)))
