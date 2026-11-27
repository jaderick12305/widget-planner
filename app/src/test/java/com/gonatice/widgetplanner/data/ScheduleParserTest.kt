package com.gonatice.widgetplanner.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.ZoneId

class ScheduleParserTest {
    @Test
    fun registrationFormRows() {
        val items = ScheduleParser.parseLines(
            listOf(
                "Subject Code | Description | Units | Schedule | Room",
                "IT 401 | Capstone Project 2 | 3.0 | MWF 1:00PM-2:30PM | Rm 301",
                "IT 402 | Systems Administration | 3 | TTh 7:30-9:00 AM | Lab 2",
                "GE 105 | Ethics | 3 | SAT 8:00AM - 11:00AM | 204",
                "Academic Year 2026-2027 First Semester",
            )
        )
        assertEquals(3, items.size)
        assertEquals(ImportItem("IT 401 Capstone Project 2", setOf(MONDAY, WEDNESDAY, FRIDAY), 780, 870), items[0])
        assertEquals(ImportItem("IT 402 Systems Administration", setOf(TUESDAY, THURSDAY), 450, 540), items[1])
        assertEquals(ImportItem("GE 105 Ethics", setOf(SATURDAY), 480, 660), items[2])
    }

    @Test
    fun dayWordsRangesAndMilitaryTime() {
        val items = ScheduleParser.parseLines(listOf("Mon-Fri 0700-0800 Morning Run", "Tuesday 13:00-15:00 Database Lab"))
        assertEquals("Morning Run", items[0].title)
        assertEquals(5, items[0].days.size)
        assertEquals(ImportItem("Database Lab", setOf(TUESDAY), 780, 900), items[1])
    }

    @Test
    fun csvAndIcs() {
        val csv = ScheduleParser.parseCsv("Subject,Day,Start,End\nData Structures,MW,9:00 AM,10:30 AM")
        assertEquals(ImportItem("Data Structures", setOf(MONDAY, WEDNESDAY), 540, 630), csv.single())
        val ics = ScheduleParser.parseIcs(
            "BEGIN:VEVENT\nSUMMARY:Capstone\nDTSTART;TZID=Asia/Manila:20261130T130000\nDTEND;TZID=Asia/Manila:20261130T143000\nRRULE:FREQ=WEEKLY;BYDAY=MO,WE\nEND:VEVENT",
            ZoneId.of("Asia/Manila"),
        )
        assertEquals(setOf(MONDAY, WEDNESDAY), ics.single().days)
        assertEquals(780, ics.single().start)
    }

    @Test
    fun timetableGrid() {
        val c = listOf(
            TextCell("Time", 0, 0, 60, 20), TextCell("Monday", 100, 0, 180, 20), TextCell("Tuesday", 200, 0, 280, 20),
            TextCell("Wednesday", 300, 0, 390, 20), TextCell("Thursday", 400, 0, 480, 20),
            TextCell("7:30", 0, 40, 40, 60), TextCell("SysAd", 200, 40, 280, 60), TextCell("SysAd", 400, 40, 480, 60),
            TextCell("8:30", 0, 80, 40, 100), TextCell("SysAd", 200, 80, 280, 100), TextCell("SysAd", 400, 80, 480, 100),
            TextCell("9:30", 0, 120, 40, 140),
        )
        val items = ScheduleParser.parseCells(c)
        assertEquals(ImportItem("SysAd", setOf(TUESDAY, THURSDAY), 450, 570), items.single())
    }
}
