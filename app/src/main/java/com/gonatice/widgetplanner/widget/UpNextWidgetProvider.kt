package com.gonatice.widgetplanner.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.gonatice.widgetplanner.R
import com.gonatice.widgetplanner.data.LookPainter
import com.gonatice.widgetplanner.data.PlannerRepository
import com.gonatice.widgetplanner.data.Schedule
import com.gonatice.widgetplanner.data.WidgetLook
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/**
 * "Up next" table widget: a hero line for the event happening now (or the next one) with a
 * NOW / "in 25 min" badge, then a table of what's coming (time | event | day) for the next
 * 7 days. Refreshes after planner edits, every 30 min, and around the next start/end time.
 */
class UpNextWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { update(context, it, manager) }
        scheduleNextRefresh(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle?) {
        update(context, id, manager)
    }

    data class Item(val title: String, val color: Int, val start: LocalDateTime, val end: LocalDateTime)

    companion object {
        private val rowIds = listOf(
            intArrayOf(R.id.un_row_0, R.id.un_time_0, R.id.un_dot_0, R.id.un_title_0, R.id.un_day_0),
            intArrayOf(R.id.un_row_1, R.id.un_time_1, R.id.un_dot_1, R.id.un_title_1, R.id.un_day_1),
            intArrayOf(R.id.un_row_2, R.id.un_time_2, R.id.un_dot_2, R.id.un_title_2, R.id.un_day_2),
            intArrayOf(R.id.un_row_3, R.id.un_time_3, R.id.un_dot_3, R.id.un_title_3, R.id.un_day_3),
            intArrayOf(R.id.un_row_4, R.id.un_time_4, R.id.un_dot_4, R.id.un_title_4, R.id.un_day_4),
            intArrayOf(R.id.un_row_5, R.id.un_time_5, R.id.un_dot_5, R.id.un_title_5, R.id.un_day_5),
            intArrayOf(R.id.un_row_6, R.id.un_time_6, R.id.un_dot_6, R.id.un_title_6, R.id.un_day_6),
            intArrayOf(R.id.un_row_7, R.id.un_time_7, R.id.un_dot_7, R.id.un_title_7, R.id.un_day_7),
        )

        fun updateAll(context: Context) {
            val m = AppWidgetManager.getInstance(context)
            WidgetRefresher.ids(context, UpNextWidgetProvider::class.java).forEach { update(context, it, m) }
            scheduleNextRefresh(context)
        }

        fun update(context: Context, id: Int, manager: AppWidgetManager = AppWidgetManager.getInstance(context)) {
            val items = upcoming(context)
            val views = WidgetSizes.responsive(manager.getAppWidgetOptions(id), 280f, 200f) { build(context, items, it) }
            manager.updateAppWidget(id, views)
        }

        /** Everything not yet finished in the next 7 days, in order. */
        fun upcoming(context: Context, now: LocalDateTime = LocalDateTime.now()): List<Item> {
            val events = PlannerRepository.get(context).events.value
            val today = now.toLocalDate()
            val out = ArrayList<Item>()
            for (offset in 0L..6L) {
                val day = today.plusDays(offset)
                for (o in Schedule.occurrencesOn(events, day)) {
                    // Tails of overnight events are listed with the day they started.
                    if (o.continued && offset > 0) continue
                    val startDay = if (o.continued) day.minusDays(1) else day
                    val start = startDay.atStartOfDay().plusMinutes(o.event.startMinute.toLong())
                    val end = start.plusMinutes(o.event.durationMinutes.toLong())
                    if (end.isAfter(now)) out += Item(o.event.title.ifBlank { "(No title)" }, o.event.color, start, end)
                }
            }
            return out.distinct().sortedBy { it.start }
        }

        private fun use24h(context: Context) = PlannerRepository.get(context).use24h.value

        private fun time(t: LocalDateTime, use24h: Boolean) = Schedule.formatMinute(t.hour * 60 + t.minute, use24h)

        private fun dayLabel(d: LocalDate, today: LocalDate): String = when (d) {
            today -> "Today"
            today.plusDays(1) -> "Tomorrow"
            else -> d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
        }

        private fun inText(now: LocalDateTime, start: LocalDateTime): String {
            val mins = Duration.between(now, start).toMinutes()
            return when {
                mins < 60 -> "in ${mins.coerceAtLeast(1)} min"
                mins < 24 * 60 && start.toLocalDate() == now.toLocalDate() -> "in ${mins / 60}h ${mins % 60}m".replace(" 0m", "")
                else -> dayLabel(start.toLocalDate(), now.toLocalDate())
            }
        }

        private fun build(context: Context, items: List<Item>, size: SizeF): RemoteViews {
            val v = RemoteViews(context.packageName, R.layout.widget_upnext)
            val now = LocalDateTime.now()
            val today = now.toLocalDate()
            val h24 = use24h(context)
            LookPainter.card(v, R.id.un_bg, WidgetLook.global(context), 0xFF1C1F26.toInt(), 0.75f)
            v.setOnClickPendingIntent(R.id.un_root, WidgetIntents.openApp(context, "planner", 2100))

            val weekCount = items.size
            v.setTextViewText(R.id.un_count, if (weekCount > 0 && size.width >= 200f) "$weekCount this week" else "")

            val hero = items.firstOrNull()
            if (hero == null) {
                v.setTextViewText(R.id.un_header, "UP NEXT")
                v.setViewVisibility(R.id.un_hero, View.GONE)
                v.setViewVisibility(R.id.un_divider, View.GONE)
                v.setViewVisibility(R.id.un_empty, View.VISIBLE)
                rowIds.forEach { v.setViewVisibility(it[0], View.GONE) }
                return v
            }

            val ongoing = !hero.start.isAfter(now)
            v.setTextViewText(R.id.un_header, if (ongoing) "NOW" else "UP NEXT")
            v.setInt(R.id.un_hero_dot, "setColorFilter", hero.color)
            v.setTextViewText(R.id.un_hero_title, hero.title)
            val left = Duration.between(now, hero.end).toMinutes()
            v.setTextViewText(
                R.id.un_hero_sub,
                if (ongoing) "Until ${time(hero.end, h24)} · ${if (left >= 60) "${left / 60}h ${left % 60}m" else "$left min"} left"
                else "${dayLabel(hero.start.toLocalDate(), today)} · ${time(hero.start, h24)} – ${time(hero.end, h24)}",
            )
            v.setTextViewText(R.id.un_hero_badge, if (ongoing) "NOW" else inText(now, hero.start))
            v.setViewVisibility(R.id.un_hero_badge, if (size.width >= 220f) View.VISIBLE else View.GONE)

            // Table rows that fit: header+hero ≈ 100dp, each row ≈ 29dp.
            val fit = ((size.height - 108f) / 29f).toInt().coerceIn(0, rowIds.size)
            val rest = items.drop(1)
            v.setViewVisibility(R.id.un_divider, if (fit > 0 && rest.isNotEmpty()) View.VISIBLE else View.GONE)
            val showDay = size.width >= 220f
            val wide = size.width >= 360f
            rowIds.forEachIndexed { i, ids ->
                val it = rest.getOrNull(i)
                if (it == null || i >= fit) { v.setViewVisibility(ids[0], View.GONE); return@forEachIndexed }
                v.setViewVisibility(ids[0], View.VISIBLE)
                v.setTextViewText(ids[1], time(it.start, h24))
                v.setInt(ids[2], "setColorFilter", it.color)
                v.setTextViewText(ids[3], it.title)
                v.setViewVisibility(ids[4], if (showDay) View.VISIBLE else View.GONE)
                v.setTextViewText(
                    ids[4],
                    dayLabel(it.start.toLocalDate(), today) + if (wide) " · until ${time(it.end, h24)}" else "",
                )
            }
            return v
        }

        /** Inexact alarm (no special permission) near the next start/end so NOW/NEXT stays fresh. */
        fun scheduleNextRefresh(context: Context) {
            val ids = WidgetRefresher.ids(context, UpNextWidgetProvider::class.java)
            val am = context.getSystemService(AlarmManager::class.java) ?: return
            val intent = Intent(context, UpNextWidgetProvider::class.java)
                .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .setComponent(ComponentName(context, UpNextWidgetProvider::class.java))
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            val pi = PendingIntent.getBroadcast(context, 2200, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            if (ids.isEmpty()) { am.cancel(pi); return }
            val now = LocalDateTime.now()
            val next = upcoming(context, now).flatMap { listOf(it.start, it.end) }.filter { it.isAfter(now) }.minOrNull()
                ?: now.toLocalDate().plusDays(1).atStartOfDay()
            val at = next.plusSeconds(20).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            am.set(AlarmManager.RTC, at, pi)
        }
    }
}
