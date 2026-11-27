package com.gonatice.widgetplanner.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class ScheduleTest {
    private val mon = LocalDate.of(2026, 11, 23) // a Monday

    @Test
    fun eventCrossingMidnightShowsOnBothDays() {
        val night = PlannerEvent(title = "Night shift", date = mon, startMinute = 22 * 60, durationMinutes = 240, color = 0)
        val first = Schedule.occurrencesOn(listOf(night), mon).single()
        assertEquals(1320, first.startOnDay); assertEquals(1440, first.endOnDay); assertTrue(first.continues)
        val second = Schedule.occurrencesOn(listOf(night), mon.plusDays(1)).single()
        assertEquals(0, second.startOnDay); assertEquals(120, second.endOnDay); assertTrue(second.continued)
        assertTrue(Schedule.occurrencesOn(listOf(night), mon.plusDays(2)).isEmpty())
    }

    @Test
    fun weeklyRepeatStartsOnItsDate() {
        val gym = PlannerEvent(title = "Gym", date = mon, startMinute = 420, durationMinutes = 60, color = 0,
            repeatDays = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY))
        assertEquals(1, Schedule.occurrencesOn(listOf(gym), mon.plusDays(4)).size)
        assertEquals(1, Schedule.occurrencesOn(listOf(gym), mon.plusDays(7)).size)
        assertTrue(Schedule.occurrencesOn(listOf(gym), mon.minusDays(7)).isEmpty())
        assertTrue(Schedule.occurrencesOn(listOf(gym), mon.plusDays(1)).isEmpty())
    }

    @Test
    fun overlappingEventsGetSideBySideLanes() {
        val x = PlannerEvent(title = "x", date = mon, startMinute = 600, durationMinutes = 60, color = 0)
        val y = PlannerEvent(title = "y", date = mon, startMinute = 630, durationMinutes = 60, color = 0)
        val z = PlannerEvent(title = "z", date = mon, startMinute = 800, durationMinutes = 30, color = 0)
        val lanes = Schedule.lanes(Schedule.occurrencesOn(listOf(x, y, z), mon))
            .associate { it.first.event.title to (it.second to it.third) }
        assertEquals(0 to 2, lanes["x"]); assertEquals(1 to 2, lanes["y"]); assertEquals(0 to 1, lanes["z"])
    }

    @Test
    fun formatsTimes() {
        assertEquals("12:00 AM", Schedule.formatMinute(0, false))
        assertEquals("1:05 PM", Schedule.formatMinute(785, false))
        assertEquals("01:30", Schedule.formatMinute(1530, true))
    }
}
