package com.gonatice.widgetplanner.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.gonatice.widgetplanner.R
import com.gonatice.widgetplanner.data.LookPainter
import com.gonatice.widgetplanner.data.PlannerRepository
import com.gonatice.widgetplanner.data.WidgetLook
import com.gonatice.widgetplanner.data.Schedule
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * "Today's plan": the rest of today's events. Refreshed on every planner edit and by the
 * platform every 30 minutes (the documented minimum), which also rolls it over after midnight.
 * Tapping anywhere opens the planner.
 */
class PlannerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { update(context, it, manager) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle?) {
        update(context, id, manager)
    }

    companion object {
        private val rowIds = intArrayOf(
            R.id.planner_row_0, R.id.planner_row_1, R.id.planner_row_2, R.id.planner_row_3,
            R.id.planner_row_4, R.id.planner_row_5, R.id.planner_row_6, R.id.planner_row_7,
        )
        private val dotIds = intArrayOf(
            R.id.planner_dot_0, R.id.planner_dot_1, R.id.planner_dot_2, R.id.planner_dot_3,
            R.id.planner_dot_4, R.id.planner_dot_5, R.id.planner_dot_6, R.id.planner_dot_7,
        )
        private val nameIds = intArrayOf(
            R.id.planner_name_0, R.id.planner_name_1, R.id.planner_name_2, R.id.planner_name_3,
            R.id.planner_name_4, R.id.planner_name_5, R.id.planner_name_6, R.id.planner_name_7,
        )
        private val timeIds = intArrayOf(
            R.id.planner_time_0, R.id.planner_time_1, R.id.planner_time_2, R.id.planner_time_3,
            R.id.planner_time_4, R.id.planner_time_5, R.id.planner_time_6, R.id.planner_time_7,
        )

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            WidgetRefresher.ids(context, PlannerWidgetProvider::class.java).forEach { update(context, it, manager) }
        }

        fun update(context: Context, id: Int, manager: AppWidgetManager = AppWidgetManager.getInstance(context)) {
            val views = WidgetSizes.responsive(manager.getAppWidgetOptions(id), 250f, 180f) { build(context, it) }
            manager.updateAppWidget(id, views)
        }

        private fun build(context: Context, size: SizeF): RemoteViews {
            val repo = PlannerRepository.get(context)
            val use24h = repo.use24h.value
            val today = LocalDate.now()
            val nowMinute = LocalTime.now().let { it.hour * 60 + it.minute }
            val upcoming = Schedule.occurrencesOn(repo.events.value, today).filter { it.endOnDay > nowMinute }

            val views = RemoteViews(context.packageName, R.layout.widget_planner)
            LookPainter.card(views, R.id.planner_bg, WidgetLook.global(context), 0xFF1C1F26.toInt(), 0.75f)
            views.setTextViewText(R.id.planner_weekday, today.format(DateTimeFormatter.ofPattern("EEEE")).uppercase())
            views.setTextViewText(R.id.planner_day, today.dayOfMonth.toString())
            views.setTextViewText(R.id.planner_date, today.format(DateTimeFormatter.ofPattern("MMMM")))

            // ~64dp header + ~46dp per row.
            val maxRows = ((size.height - 70f) / 46f).toInt().coerceIn(1, rowIds.size)
            views.setViewVisibility(R.id.planner_empty, if (upcoming.isEmpty()) View.VISIBLE else View.GONE)
            for (i in rowIds.indices) {
                val o = upcoming.getOrNull(i)
                if (o == null || i >= maxRows) {
                    views.setViewVisibility(rowIds[i], View.GONE)
                    continue
                }
                views.setViewVisibility(rowIds[i], View.VISIBLE)
                views.setInt(dotIds[i], "setColorFilter", o.event.color)
                views.setTextViewText(nameIds[i], o.event.title.ifBlank { "(No title)" })
                val start = if (o.continued) "Since midnight" else Schedule.formatMinute(o.startOnDay, use24h)
                val end = Schedule.formatMinute(o.event.startMinute + o.event.durationMinutes, use24h)
                val suffix = if (o.continues) " (next day)" else ""
                val live = if (o.startOnDay <= nowMinute) " · Now" else ""
                views.setTextViewText(timeIds[i], "$start – $end$suffix$live")
            }
            val hidden = upcoming.size - maxRows
            views.setTextViewText(R.id.planner_title, if (hidden > 0) "+$hidden more" else "")
            views.setOnClickPendingIntent(R.id.planner_root, WidgetIntents.openApp(context, "planner", 2000))
            return views
        }
    }
}
