package com.gonatice.widgetplanner.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gonatice.widgetplanner.data.Schedule
import com.gonatice.widgetplanner.ui.components.ColorPicker
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val eventColors: List<Int> = listOf(
    0xFF3D5AFE, 0xFF1E88E5, 0xFF00897B, 0xFF43A047, 0xFFFDD835,
    0xFFFB8C00, 0xFFE53935, 0xFFD81B60, 0xFF8E24AA, 0xFF6D4C41, 0xFF546E7A,
).map { it.toInt() }

/**
 * Add/edit event. All fields live in [draft] (held by the ViewModel), so a rotation keeps
 * unsaved edits. Only the open/closed state of the small pickers is saved locally.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun EventEditorDialog(
    draft: EventDraft,
    use24h: Boolean,
    onChange: ((EventDraft) -> EventDraft) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var picker by rememberSaveable { mutableStateOf("") } // "", "start", "end", "date"
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
            modifier = Modifier.padding(16.dp).widthIn(max = 600.dp).heightIn(max = 760.dp),
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(if (draft.id == null) "New event" else "Edit event", style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(
                    value = draft.title,
                    onValueChange = { v -> onChange { it.copy(title = v) } },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Date", Modifier.widthIn(min = 56.dp))
                    OutlinedButton(onClick = { picker = "date" }) {
                        Text(draft.date.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy")))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("From", Modifier.widthIn(min = 56.dp))
                    OutlinedButton(onClick = { picker = "start" }) { Text(Schedule.formatMinute(draft.startMinute, use24h)) }
                    Text("to")
                    OutlinedButton(onClick = { picker = "end" }) { Text(Schedule.formatMinute(draft.endMinute, use24h)) }
                }
                if (draft.endsNextDay) {
                    Text(
                        "Ends the next day (${draft.duration / 60}h ${draft.duration % 60}m)",
                        color = MaterialTheme.colorScheme.tertiary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                OutlinedTextField(
                    value = draft.notes,
                    onValueChange = { v -> onChange { it.copy(notes = v) } },
                    label = { Text("Notes") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )

                ColorPicker("Event colour", draft.color, { c -> onChange { it.copy(color = c) } }, swatches = eventColors)

                Text("Repeat weekly on", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DayOfWeek.values().forEach { d ->
                        val on = d in draft.repeatDays
                        FilterChip(
                            selected = on,
                            onClick = { onChange { it.copy(repeatDays = if (on) it.repeatDays - d else it.repeatDays + d) } },
                            label = { Text(d.getDisplayName(TextStyle.SHORT, Locale.getDefault())) },
                        )
                    }
                }
                if (draft.repeatDays.isNotEmpty()) {
                    Text(
                        "Repeats from ${draft.date.format(DateTimeFormatter.ofPattern("d MMM"))} onward.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (draft.id != null) {
                        TextButton(onClick = { confirmDelete = true }) {
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onDismiss) { Text("Cancel") }
                        Button(onClick = onSave, enabled = draft.title.isNotBlank()) { Text("Save", fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
        }
    }

    when (picker) {
        "start", "end" -> {
            val current = if (picker == "start") draft.startMinute else draft.endMinute
            val state = rememberTimePickerState(current / 60, current % 60, use24h)
            AlertDialog(
                onDismissRequest = { picker = "" },
                confirmButton = {
                    TextButton(onClick = {
                        val m = state.hour * 60 + state.minute
                        val which = picker
                        onChange {
                            if (which == "start") {
                                // Keep the same length when moving the start time.
                                val len = it.duration
                                it.copy(startMinute = m, endMinute = (m + len) % 1440)
                            } else it.copy(endMinute = m)
                        }
                        picker = ""
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = { picker = "" }) { Text("Cancel") } },
                text = { TimePicker(state = state) },
            )
        }
        "date" -> {
            val state = rememberDatePickerState(
                initialSelectedDateMillis = draft.date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
            )
            DatePickerDialog(
                onDismissRequest = { picker = "" },
                confirmButton = {
                    TextButton(onClick = {
                        state.selectedDateMillis?.let { ms ->
                            val d: LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                            onChange { it.copy(date = d) }
                        }
                        picker = ""
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = { picker = "" }) { Text("Cancel") } },
            ) { DatePicker(state = state) }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete event?") },
            text = {
                Text(
                    if (draft.repeatDays.isNotEmpty()) "This deletes every repeat of \"${draft.title}\"."
                    else "\"${draft.title}\" will be removed."
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
