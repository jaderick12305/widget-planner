package com.gonatice.widgetplanner.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * One class/event found in an uploaded schedule. [days] = weekly repeat days;
 * [date] is set for one-off events (calendar files). Times are minutes after midnight;
 * [end] <= [start] means it ends the next day.
 */
data class ImportItem(
    val title: String,
    val days: Set<DayOfWeek>,
    val start: Int,
    val end: Int,
    val date: LocalDate? = null,
    val notes: String = "",
)

/** A piece of recognised text with its position (from OCR). */
data class TextCell(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val cx get() = (left + right) / 2
    val cy get() = (top + bottom) / 2
    val h get() = bottom - top
}

/**
 * Turns schedule text into [ImportItem]s. Handles:
 *  - list/table schedules (registration forms): "IT 401 Capstone 2 | MWF | 1:00PM-2:30PM | Rm 301"
 *  - timetable grids with day columns (OCR cells with positions)
 *  - CSV with title/day/start/end columns
 *  - iCalendar (.ics) files
 * Pure Kotlin so it can be unit-tested; OCR lives in ScheduleImporter.
 */
object ScheduleParser {

    // ------------------------------------------------------------------ times

    private val rangeRx = Regex(
        """(?i)\b(\d{1,2})(?:[:.](\d{2}))?\s*(a\.?m\.?|p\.?m\.?|a|p)?\s*(?:-|–|—|to|~)\s*(\d{1,2})(?:[:.](\d{2}))?\s*(a\.?m\.?|p\.?m\.?|a|p)?(?![\w:])"""
    )
    private val militaryRx = Regex("""\b([01]\d|2[0-3])([0-5]\d)\s*(?:-|–|—|to)\s*([01]\d|2[0-3])([0-5]\d)\b""")
    private val singleTimeRx = Regex("""(?i)\b(\d{1,2})[:.](\d{2})\s*(a\.?m\.?|p\.?m\.?|a|p)?\b""")

    private fun isPm(s: String?) = s != null && s.trim().lowercase().startsWith("p")
    private fun isAm(s: String?) = s != null && s.trim().lowercase().startsWith("a")

    private fun to24(h: Int, ampm: String?, guessFrom: Int?): Int = when {
        isPm(ampm) -> if (h == 12) 12 else h + 12
        isAm(ampm) -> if (h == 12) 0 else h
        h >= 13 -> h
        guessFrom != null -> guessFrom
        // No AM/PM: school hours guess — 7–11 morning, 12–6 afternoon.
        h in 1..6 -> h + 12
        else -> h
    }

    /** Finds a time range in [text]. Returns (start, end, matched range) or null. */
    fun findRange(text: String): Triple<Int, Int, IntRange>? {
        militaryRx.find(text)?.let { m ->
            val (h1, m1, h2, m2) = m.destructured
            return Triple(h1.toInt() * 60 + m1.toInt(), h2.toInt() * 60 + m2.toInt(), m.range)
        }
        for (m in rangeRx.findAll(text)) {
            val h1 = m.groupValues[1].toInt()
            val min1 = m.groupValues[2].ifEmpty { "0" }.toInt()
            val ap1 = m.groupValues[3].ifEmpty { null }
            val h2 = m.groupValues[4].toInt()
            val min2 = m.groupValues[5].ifEmpty { "0" }.toInt()
            val ap2 = m.groupValues[6].ifEmpty { null }
            if (h1 > 23 || h2 > 23 || min1 > 59 || min2 > 59) continue
            // Need a colon, an am/pm, or both numbers small to treat it as a time (avoid "2024-2025").
            val looksLikeTime = m.groupValues[2].isNotEmpty() || m.groupValues[5].isNotEmpty() || ap1 != null || ap2 != null
            if (!looksLikeTime) continue
            var end = to24(h2, ap2, null) * 60 + min2
            // Start inherits the end's AM/PM when it fits ("1:00-2:30PM"), otherwise guess.
            val startH = when {
                ap1 != null -> to24(h1, ap1, null)
                ap2 != null -> {
                    val same = to24(h1, ap2, null)
                    if (same * 60 + min1 <= end) same else to24(h1, if (isPm(ap2)) "am" else "pm", null)
                }
                else -> to24(h1, null, null)
            }
            if (ap2 == null && ap1 != null && end < startH * 60 + min1 && h2 < 12) end += 12 * 60
            return Triple(startH * 60 + min1, end % (24 * 60), m.range)
        }
        return null
    }

    fun findSingleTime(text: String): Int? = singleTimeRx.find(text)?.let { m ->
        val h = m.groupValues[1].toInt()
        val mm = m.groupValues[2].toInt()
        if (h > 23 || mm > 59) null else to24(h, m.groupValues[3].ifEmpty { null }, null) * 60 + mm
    }

    // ------------------------------------------------------------------ days

    private val fullDayRx = Regex("""(?i)\b(mon|tue|wed|thu|fri|sat|sun)(day|s|sday|nesday|rsday|r|urday)?\b\.?""")
    private val compactRx = Regex("""^(?:TH|Th|SA|Sa|SU|Su|M|T|W|F|S|R)(?:[/,\-]?(?:TH|Th|SA|Sa|SU|Su|M|T|W|F|S|R))*$""")

    private fun dayOf(abbr: String): DayOfWeek? = when (abbr.lowercase().take(3)) {
        "mon" -> DayOfWeek.MONDAY
        "tue" -> DayOfWeek.TUESDAY
        "wed" -> DayOfWeek.WEDNESDAY
        "thu" -> DayOfWeek.THURSDAY
        "fri" -> DayOfWeek.FRIDAY
        "sat" -> DayOfWeek.SATURDAY
        "sun" -> DayOfWeek.SUNDAY
        else -> null
    }

    /** "MWF" / "TTh" / "M/W" / "SAT" style codes. */
    fun parseCompact(token: String): Set<DayOfWeek> {
        val t = token.replace("/", "").replace(",", "").replace("-", "")
        val out = linkedSetOf<DayOfWeek>()
        var i = 0
        while (i < t.length) {
            val two = t.substring(i, minOf(i + 2, t.length)).uppercase()
            val three = t.substring(i, minOf(i + 3, t.length)).uppercase()
            when {
                three == "SAT" -> { out += DayOfWeek.SATURDAY; i += 3 }
                three == "SUN" -> { out += DayOfWeek.SUNDAY; i += 3 }
                two == "TH" -> { out += DayOfWeek.THURSDAY; i += 2 }
                two == "SA" -> { out += DayOfWeek.SATURDAY; i += 2 }
                two == "SU" -> { out += DayOfWeek.SUNDAY; i += 2 }
                else -> {
                    when (t[i].uppercaseChar()) {
                        'M' -> out += DayOfWeek.MONDAY
                        'T' -> out += DayOfWeek.TUESDAY
                        'W' -> out += DayOfWeek.WEDNESDAY
                        'R' -> out += DayOfWeek.THURSDAY
                        'F' -> out += DayOfWeek.FRIDAY
                        'S' -> out += DayOfWeek.SATURDAY
                    }
                    i += 1
                }
            }
        }
        return out
    }

    /** Finds days in a line; returns the set plus the text ranges used (to strip from the title). */
    fun findDays(text: String): Pair<Set<DayOfWeek>, List<IntRange>> {
        val days = linkedSetOf<DayOfWeek>()
        val used = ArrayList<IntRange>()
        for (m in fullDayRx.findAll(text)) {
            dayOf(m.groupValues[1])?.let { days += it; used += m.range }
        }
        // Range like "Mon-Fri" / "M-F"
        Regex("""(?i)\b(mon|tue|wed|thu|fri|sat|sun)[a-z]*\.?\s*(?:-|–|to)\s*(mon|tue|wed|thu|fri|sat|sun)[a-z]*\b""").find(text)?.let { m ->
            val a = dayOf(m.groupValues[1]); val b = dayOf(m.groupValues[2])
            if (a != null && b != null) {
                var d: DayOfWeek = a
                while (true) { days.add(d); if (d == b) break; d = d.plus(1) }
                used += m.range
            }
        }
        if (days.isEmpty()) {
            for (m in Regex("""[A-Za-z/,\-]+""").findAll(text)) {
                val tok = m.value.trim('/', ',', '-')
                if (tok.isEmpty() || !compactRx.matches(tok)) continue
                // Single letters are only trusted in upper case ("M", "F"), never inside words.
                if (tok.length == 1 && !tok[0].isUpperCase()) continue
                if (tok.length <= 2 && tok == tok.lowercase()) continue
                val set = parseCompact(tok)
                if (set.isNotEmpty()) { days += set; used += m.range }
            }
        }
        return days to used
    }

    // ------------------------------------------------------------------ titles

    private val noiseRx = listOf(
        // Rooms / labs with a number: "Rm 301", "Lab 2", "Room A-204" (but keep "Database Lab").
        Regex("""(?i)\b(rm|room|bldg|building|lab|lec|sec(tion)?)\.?\s*[A-Za-z]?-?\d+[A-Za-z]?\b"""),
        // Units like "3.0", and table cells that are only a number ("| 3 |", "| 204").
        Regex("""\b\d+\.\d+\b"""),
        Regex("""(?:^|\|)\s*\d{1,4}\s*(?=\||$)"""),
        Regex("""(?i)\b(units?|instructor|prof\.?)\b"""),
    )

    fun cleanTitle(raw: String): String {
        var s = raw
        noiseRx.forEach { s = s.replace(it, " | ") }
        s = s.replace(Regex("""[|•·\t]+"""), " ")
        s = s.replace(Regex("""\s{2,}"""), " ").trim(' ', '-', ',', ':', '|', '/', '&')
        s = s.replace(Regex("""(?i)^(and|&)\s+"""), "")
        return s
    }

    private fun stripRanges(text: String, ranges: List<IntRange>): String {
        val sb = StringBuilder(text)
        // Blank out (same length) so overlapping ranges keep their positions.
        ranges.forEach { r ->
            for (i in r) if (i in 0 until sb.length) sb.setCharAt(i, ' ')
        }
        return sb.toString()
    }

    // ------------------------------------------------------------------ list / table rows

    /** One item per line that has both a day and a time range. Lines without days are skipped. */
    fun parseLines(lines: List<String>): List<ImportItem> {
        val out = ArrayList<ImportItem>()
        var lastTitle: String? = null
        for (line in lines) {
            val range = findRange(line)
            val (days, dayRanges) = findDays(line)
            if (range == null) {
                // A line with only text may be the subject for the next line (two-line rows).
                val t = cleanTitle(line)
                if (t.length >= 3 && days.isEmpty()) lastTitle = t
                continue
            }
            if (days.isEmpty()) continue
            var title = cleanTitle(stripRanges(line, dayRanges + listOf(range.third)))
            if (title.length < 2) title = lastTitle ?: "Class"
            out += ImportItem(title, days, range.first, range.second)
            lastTitle = null
        }
        return merge(out)
    }

    /** Same subject + time on several lines → one item with all the days. */
    private fun merge(items: List<ImportItem>): List<ImportItem> =
        items.groupBy { Triple(it.title.lowercase(), it.start, it.end) }
            .map { (_, g) -> g.first().copy(days = g.flatMap { it.days }.toSortedSet()) }

    // ------------------------------------------------------------------ OCR cells

    /** Groups OCR cells into visual rows (top to bottom), each sorted left to right. */
    fun rows(cells: List<TextCell>): List<List<TextCell>> {
        if (cells.isEmpty()) return emptyList()
        val medianH = cells.map { it.h }.sorted()[cells.size / 2].coerceAtLeast(8)
        val sorted = cells.sortedBy { it.cy }
        val rows = ArrayList<MutableList<TextCell>>()
        for (c in sorted) {
            val row = rows.lastOrNull()
            if (row != null && kotlin.math.abs(row.map { it.cy }.average() - c.cy) < medianH * 0.6) row += c
            else rows += mutableListOf(c)
        }
        return rows.map { r -> r.sortedBy { it.left } }
    }

    /**
     * Tries a timetable grid first (a header row with 3+ day names), else reads each visual
     * row as a line of a list/table schedule.
     */
    fun parseCells(cells: List<TextCell>): List<ImportItem> {
        val rows = rows(cells)
        val grid = parseGrid(rows)
        if (grid.isNotEmpty()) return grid
        return parseLines(rows.map { r -> r.joinToString(" | ") { it.text } })
    }

    private fun parseGrid(rows: List<List<TextCell>>): List<ImportItem> {
        val headerIdx = rows.indexOfFirst { r -> r.count { c -> fullDayRx.containsMatchIn(c.text) } >= 3 }
        if (headerIdx < 0) return emptyList()
        val columns = rows[headerIdx].mapNotNull { c ->
            fullDayRx.find(c.text)?.let { m -> dayOf(m.groupValues[1])?.let { it to c.cx } }
        }
        if (columns.size < 3) return emptyList()
        val colWidth = columns.zipWithNext { a, b -> kotlin.math.abs(b.second - a.second) }.average().coerceAtLeast(20.0)

        data class Slot(val start: Int, val cells: List<TextCell>)
        val slots = ArrayList<Slot>()
        for (r in rows.drop(headerIdx + 1)) {
            val timeCell = r.firstOrNull { findRange(it.text) != null || findSingleTime(it.text) != null } ?: continue
            val start = findRange(timeCell.text)?.first ?: findSingleTime(timeCell.text) ?: continue
            slots += Slot(start, r.filter { it !== timeCell })
        }
        // column -> list of (start, end, title); consecutive identical titles merge into one block.
        val out = ArrayList<ImportItem>()
        val open = HashMap<DayOfWeek, ImportItem>()
        slots.forEachIndexed { i, slot ->
            val end = slots.getOrNull(i + 1)?.start ?: (slot.start + 60)
            val seen = HashSet<DayOfWeek>()
            for (cell in slot.cells) {
                val (day, x) = columns.minByOrNull { kotlin.math.abs(it.second - cell.cx) } ?: continue
                if (kotlin.math.abs(x - cell.cx) > colWidth * 0.75) continue
                val title = cleanTitle(cell.text)
                if (title.length < 2) continue
                seen += day
                val prev = open[day]
                if (prev != null && prev.title.equals(title, true) && prev.end == slot.start) {
                    open[day] = prev.copy(end = end)
                } else {
                    prev?.let { out += it }
                    open[day] = ImportItem(title, setOf(day), slot.start, end)
                }
            }
            // Close blocks in columns that are empty in this row.
            open.keys.filter { it !in seen }.forEach { d -> open.remove(d)?.let { out += it } }
        }
        out += open.values
        return merge(out)
    }

    // ------------------------------------------------------------------ CSV

    fun parseCsv(text: String): List<ImportItem> {
        val lines = text.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()
        val sep = if (lines.first().count { it == ';' } > lines.first().count { it == ',' }) ';' else ','
        fun split(l: String): List<String> {
            val out = ArrayList<String>(); val sb = StringBuilder(); var q = false
            for (ch in l) {
                when {
                    ch == '"' -> q = !q
                    ch == sep && !q -> { out += sb.toString().trim(); sb.clear() }
                    else -> sb.append(ch)
                }
            }
            out += sb.toString().trim()
            return out
        }
        val header = split(lines.first()).map { it.lowercase() }
        fun col(vararg names: String) = header.indexOfFirst { h -> names.any { h.contains(it) } }
        val ti = col("title", "subject", "course", "description", "name", "event")
        val di = col("day")
        val si = col("start", "from", "begin")
        val ei = col("end", "to", "until")
        val tmi = col("time", "schedule")
        if (ti < 0) return parseLines(lines) // no header: treat as plain text rows
        val out = ArrayList<ImportItem>()
        for (l in lines.drop(1)) {
            val c = split(l)
            val title = c.getOrNull(ti)?.ifBlank { null } ?: continue
            val days = c.getOrNull(di)?.let { findDays(it).first } ?: emptySet()
            val range = when {
                si >= 0 && ei >= 0 -> {
                    val s = findSingleTime(c.getOrNull(si) ?: "")
                    val e = findSingleTime(c.getOrNull(ei) ?: "")
                    if (s != null && e != null) Triple(s, e, IntRange.EMPTY) else null
                }
                tmi >= 0 -> findRange(c.getOrNull(tmi) ?: "")
                else -> findRange(l)
            } ?: continue
            val finalDays = days.ifEmpty { findDays(l).first }
            if (finalDays.isEmpty()) continue
            out += ImportItem(title.trim(), finalDays, range.first, range.second)
        }
        return merge(out)
    }

    // ------------------------------------------------------------------ iCalendar

    fun parseIcs(text: String, zone: ZoneId = ZoneId.systemDefault()): List<ImportItem> {
        // Unfold folded lines (RFC 5545: CRLF followed by a space).
        val lines = text.replace("\r\n ", "").replace("\n ", "").lines()
        val out = ArrayList<ImportItem>()
        var cur: MutableMap<String, String>? = null
        for (raw in lines) {
            val line = raw.trimEnd()
            when {
                line == "BEGIN:VEVENT" -> cur = HashMap()
                line == "END:VEVENT" -> {
                    cur?.let { e -> icsEvent(e, zone)?.let { out += it } }
                    cur = null
                }
                cur != null && line.contains(':') -> {
                    val key = line.substringBefore(':')
                    val name = key.substringBefore(';')
                    cur[name] = line.substringAfter(':')
                    if (key.contains("TZID=")) cur["$name.TZID"] = key.substringAfter("TZID=").substringBefore(';')
                }
            }
        }
        return out
    }

    private fun icsTime(value: String, tzid: String?, zone: ZoneId): LocalDateTime? = try {
        when {
            value.length == 8 -> LocalDate.parse(value, DateTimeFormatter.BASIC_ISO_DATE).atStartOfDay()
            value.endsWith("Z") -> ZonedDateTime.of(
                LocalDateTime.parse(value.dropLast(1), DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")), ZoneId.of("UTC")
            ).withZoneSameInstant(zone).toLocalDateTime()
            tzid != null -> ZonedDateTime.of(
                LocalDateTime.parse(value, DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")), ZoneId.of(tzid)
            ).withZoneSameInstant(zone).toLocalDateTime()
            else -> LocalDateTime.parse(value, DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss"))
        }
    } catch (e: Exception) {
        null
    }

    private fun icsEvent(e: Map<String, String>, zone: ZoneId): ImportItem? {
        val start = icsTime(e["DTSTART"] ?: return null, e["DTSTART.TZID"], zone) ?: return null
        val end = e["DTEND"]?.let { icsTime(it, e["DTEND.TZID"], zone) } ?: start.plusHours(1)
        val title = (e["SUMMARY"] ?: "Event").replace("\\,", ",").replace("\\n", " ").trim()
        val notes = listOfNotNull(e["LOCATION"], e["DESCRIPTION"]).joinToString(" · ").replace("\\,", ",").replace("\\n", " ")
        val rrule = e["RRULE"]
        val days: Set<DayOfWeek> = if (rrule != null && rrule.contains("FREQ=WEEKLY")) {
            val by = Regex("BYDAY=([A-Z,0-9+-]+)").find(rrule)?.groupValues?.get(1)
            by?.split(',')?.mapNotNull { d ->
                when (d.takeLast(2)) {
                    "MO" -> DayOfWeek.MONDAY; "TU" -> DayOfWeek.TUESDAY; "WE" -> DayOfWeek.WEDNESDAY
                    "TH" -> DayOfWeek.THURSDAY; "FR" -> DayOfWeek.FRIDAY; "SA" -> DayOfWeek.SATURDAY
                    "SU" -> DayOfWeek.SUNDAY; else -> null
                }
            }?.toSet() ?: setOf(start.dayOfWeek)
        } else emptySet()
        val s = start.hour * 60 + start.minute
        val en = end.hour * 60 + end.minute
        return ImportItem(title, days, s, if (en == s) (s + 60) % 1440 else en, date = start.toLocalDate(), notes = notes)
    }
}
