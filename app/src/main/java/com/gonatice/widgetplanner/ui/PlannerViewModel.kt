package com.gonatice.widgetplanner.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.gonatice.widgetplanner.data.MINUTES_PER_DAY
import com.gonatice.widgetplanner.data.PlannerEvent
import com.gonatice.widgetplanner.data.PlannerRepository
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

enum class PlannerMode { DAY, WEEK }

/** Unsaved editor state. Lives in the ViewModel so it survives rotation. */
data class EventDraft(
    val id: String?,
    val title: String,
    val notes: String,
    val date: LocalDate,
    val startMinute: Int,
    val endMinute: Int,
    val color: Int,
    val repeatDays: Set<DayOfWeek>,
) {
    /** End at or before start means the event finishes the next day. */
    val endsNextDay: Boolean get() = endMinute <= startMinute
    val duration: Int get() = if (endMinute > startMinute) endMinute - startMinute else endMinute + MINUTES_PER_DAY - startMinute
}

class PlannerViewModel(app: Application) : AndroidViewModel(app) {
    val repo = PlannerRepository.get(app)

    /** null until the screen picks a default for the current window size. */
    var mode by mutableStateOf<PlannerMode?>(null)
    var selectedDate by mutableStateOf(LocalDate.now())
    var draft by mutableStateOf<EventDraft?>(null)
        private set
    var showDayColors by mutableStateOf(false)
    /** Incremented to ask the timeline to scroll to the current time. */
    var jumpToNow by mutableIntStateOf(1)
        private set

    val weekStart: LocalDate get() = selectedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun visibleDays(mode: PlannerMode): List<LocalDate> =
        if (mode == PlannerMode.DAY) listOf(selectedDate) else (0L..6L).map { weekStart.plusDays(it) }

    fun step(mode: PlannerMode, forward: Boolean) {
        val n = if (mode == PlannerMode.DAY) 1L else 7L
        selectedDate = if (forward) selectedDate.plusDays(n) else selectedDate.minusDays(n)
    }

    fun goToNow() {
        selectedDate = LocalDate.now()
        jumpToNow++
    }

    fun newEvent(date: LocalDate, minute: Int) {
        val start = minute.coerceIn(0, MINUTES_PER_DAY - 30)
        draft = EventDraft(
            id = null, title = "", notes = "", date = date,
            startMinute = start, endMinute = (start + 60) % MINUTES_PER_DAY,
            color = 0xFF3D5AFE.toInt(), repeatDays = emptySet(),
        )
    }

    fun edit(event: PlannerEvent) {
        draft = EventDraft(
            id = event.id, title = event.title, notes = event.notes, date = event.date,
            startMinute = event.startMinute, endMinute = event.endMinuteOfDay,
            color = event.color, repeatDays = event.repeatDays,
        )
    }

    fun updateDraft(transform: (EventDraft) -> EventDraft) {
        draft = draft?.let(transform)
    }

    fun saveDraft() {
        val d = draft ?: return
        repo.upsert(
            PlannerEvent(
                id = d.id ?: java.util.UUID.randomUUID().toString(),
                title = d.title.trim(),
                notes = d.notes.trim(),
                date = d.date,
                startMinute = d.startMinute,
                durationMinutes = d.duration,
                color = d.color,
                repeatDays = d.repeatDays,
            )
        )
        draft = null
    }

    fun deleteDraft() {
        draft?.id?.let { repo.delete(it) }
        draft = null
    }

    fun closeDraft() {
        draft = null
    }
}
