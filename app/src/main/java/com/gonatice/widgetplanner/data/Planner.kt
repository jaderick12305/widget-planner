package com.gonatice.widgetplanner.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.UUID

const val MINUTES_PER_DAY = 1440

/**
 * A planner event. [startMinute] is minutes after midnight on [date].
 * [durationMinutes] may run past midnight (up to 24h), so an event from 22:00 to 02:00
 * has startMinute=1320, durationMinutes=240 and shows on two days.
 * With [repeatDays] set, it repeats weekly on those days starting from [date].
 */
data class PlannerEvent(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val notes: String = "",
    val date: LocalDate,
    val startMinute: Int,
    val durationMinutes: Int,
    val color: Int,
    val repeatDays: Set<DayOfWeek> = emptySet(),
) {
    val endMinuteOfDay: Int get() = (startMinute + durationMinutes) % MINUTES_PER_DAY
    val crossesMidnight: Boolean get() = startMinute + durationMinutes > MINUTES_PER_DAY

    /** Does an occurrence *start* on [day]? */
    fun startsOn(day: LocalDate): Boolean =
        if (repeatDays.isEmpty()) day == date
        else !day.isBefore(date) && day.dayOfWeek in repeatDays

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("title", title).put("notes", notes)
        .put("date", date.toString()).put("start", startMinute).put("dur", durationMinutes)
        .put("color", color)
        .put("repeat", JSONArray(repeatDays.map { it.value }))

    companion object {
        fun fromJson(o: JSONObject): PlannerEvent {
            val rep = o.optJSONArray("repeat")
            val days = buildSet {
                if (rep != null) for (i in 0 until rep.length()) add(DayOfWeek.of(rep.getInt(i)))
            }
            return PlannerEvent(
                id = o.getString("id"),
                title = o.optString("title"),
                notes = o.optString("notes"),
                date = LocalDate.parse(o.getString("date")),
                startMinute = o.getInt("start"),
                durationMinutes = o.getInt("dur"),
                color = o.optInt("color", 0xFF3D5AFE.toInt()),
                repeatDays = days,
            )
        }
    }
}

/** The visible part of an event on one day (clipped to 00:00–24:00). */
data class Occurrence(
    val event: PlannerEvent,
    val day: LocalDate,
    val startOnDay: Int,
    val endOnDay: Int,
    /** True when this piece is the tail of an event that started the previous day. */
    val continued: Boolean,
    /** True when the event carries on past midnight into the next day. */
    val continues: Boolean,
)

object Schedule {
    fun occurrencesOn(events: List<PlannerEvent>, day: LocalDate): List<Occurrence> {
        val out = ArrayList<Occurrence>()
        val yesterday = day.minusDays(1)
        for (e in events) {
            if (e.startsOn(day)) {
                val end = e.startMinute + e.durationMinutes
                out += Occurrence(e, day, e.startMinute, minOf(end, MINUTES_PER_DAY), false, end > MINUTES_PER_DAY)
            }
            if (e.crossesMidnight && e.startsOn(yesterday)) {
                val spill = e.startMinute + e.durationMinutes - MINUTES_PER_DAY
                if (spill > 0) out += Occurrence(e, day, 0, minOf(spill, MINUTES_PER_DAY), true, false)
            }
        }
        return out.sortedWith(compareBy({ it.startOnDay }, { -(it.endOnDay - it.startOnDay) }))
    }

    /** Side-by-side lanes for overlapping events: returns lane index and lane count per occurrence. */
    fun lanes(items: List<Occurrence>): List<Triple<Occurrence, Int, Int>> {
        val result = ArrayList<Triple<Occurrence, Int, Int>>()
        var cluster = ArrayList<Pair<Occurrence, Int>>()
        var laneEnds = ArrayList<Int>()
        var clusterEnd = -1
        fun flush() {
            val count = laneEnds.size.coerceAtLeast(1)
            cluster.forEach { (o, lane) -> result += Triple(o, lane, count) }
            cluster = ArrayList(); laneEnds = ArrayList(); clusterEnd = -1
        }
        for (o in items) {
            val end = maxOf(o.endOnDay, o.startOnDay + 15)
            if (cluster.isNotEmpty() && o.startOnDay >= clusterEnd) flush()
            var lane = laneEnds.indexOfFirst { it <= o.startOnDay }
            if (lane == -1) { laneEnds.add(end); lane = laneEnds.size - 1 } else laneEnds[lane] = end
            cluster += o to lane
            clusterEnd = maxOf(clusterEnd, end)
        }
        flush()
        return result
    }

    fun formatMinute(minute: Int, use24h: Boolean): String {
        val m = ((minute % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY
        val h = m / 60
        val mm = m % 60
        return if (use24h) String.format("%02d:%02d", h, mm)
        else {
            val h12 = if (h % 12 == 0) 12 else h % 12
            String.format("%d:%02d %s", h12, mm, if (h < 12) "AM" else "PM")
        }
    }
}

/**
 * Offline storage for events and per-weekday column colours (JSON file in app storage).
 * Exposes StateFlows for the UI; refreshes the "Today's plan" widget after every change.
 */
class PlannerRepository private constructor(private val context: Context) {
    private val file = File(context.filesDir, "planner.json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    private val _events = MutableStateFlow<List<PlannerEvent>>(emptyList())
    val events: StateFlow<List<PlannerEvent>> = _events.asStateFlow()

    /** Background colour per weekday column; 0 = theme default. */
    private val _dayColors = MutableStateFlow<Map<DayOfWeek, Int>>(emptyMap())
    val dayColors: StateFlow<Map<DayOfWeek, Int>> = _dayColors.asStateFlow()

    private val _use24h = MutableStateFlow(false)
    val use24h: StateFlow<Boolean> = _use24h.asStateFlow()

    init {
        load()
    }

    private fun load() {
        try {
            if (!file.exists()) return
            val root = JSONObject(file.readText())
            val arr = root.optJSONArray("events") ?: JSONArray()
            _events.value = (0 until arr.length()).mapNotNull { i ->
                try { PlannerEvent.fromJson(arr.getJSONObject(i)) } catch (e: Exception) { null }
            }
            val colors = root.optJSONObject("dayColors")
            if (colors != null) {
                _dayColors.value = DayOfWeek.values().associateWith { colors.optInt(it.name, 0) }.filterValues { it != 0 }
            }
            _use24h.value = root.optBoolean("use24h", false)
        } catch (e: Exception) {
            // Corrupt file: keep a copy for recovery and start fresh.
            file.copyTo(File(context.filesDir, "planner.broken.json"), overwrite = true)
        }
    }

    private fun persist() {
        val events = _events.value
        val colors = _dayColors.value
        val use24h = _use24h.value
        scope.launch {
            mutex.withLock {
                val root = JSONObject()
                    .put("events", JSONArray(events.map { it.toJson() }))
                    .put("dayColors", JSONObject().apply { colors.forEach { (d, c) -> put(d.name, c) } })
                    .put("use24h", use24h)
                val tmp = File(file.parentFile, "planner.json.tmp")
                tmp.writeText(root.toString())
                if (!tmp.renameTo(file)) { file.writeText(root.toString()); tmp.delete() }
            }
            onChanged()
        }
    }

    private fun onChanged() {
        com.gonatice.widgetplanner.widget.PlannerWidgetProvider.updateAll(context)
        com.gonatice.widgetplanner.widget.UpNextWidgetProvider.updateAll(context)
    }

    fun upsert(event: PlannerEvent) {
        _events.value = _events.value.filterNot { it.id == event.id } + event
        persist()
    }

    /** Adds many events at once (schedule import) with a single save. */
    fun addAll(events: List<PlannerEvent>) {
        _events.value = _events.value + events
        persist()
    }

    fun delete(id: String) {
        _events.value = _events.value.filterNot { it.id == id }
        persist()
    }

    fun setDayColor(day: DayOfWeek, color: Int) {
        _dayColors.value = if (color == 0) _dayColors.value - day else _dayColors.value + (day to color)
        persist()
    }

    fun setUse24h(value: Boolean) {
        _use24h.value = value
        persist()
    }

    companion object {
        @Volatile private var instance: PlannerRepository? = null
        fun get(context: Context): PlannerRepository =
            instance ?: synchronized(this) {
                instance ?: PlannerRepository(context.applicationContext).also { instance = it }
            }
    }
}
