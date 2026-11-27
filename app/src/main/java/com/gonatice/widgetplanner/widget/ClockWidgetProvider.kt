package com.gonatice.widgetplanner.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.gonatice.widgetplanner.R
import com.gonatice.widgetplanner.data.ClockSettings
import com.gonatice.widgetplanner.data.ClockSizing
import com.gonatice.widgetplanner.data.ClockStore
import com.gonatice.widgetplanner.data.ColorUtil

/**
 * Clock widget. Time and date are TextClock views, so the launcher keeps them live
 * without the app waking up every minute (updatePeriodMillis can't go below 30 minutes).
 * The app only re-renders when settings or the widget size change.
 */
class ClockWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { update(context, it, manager) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle?) {
        update(context, id, manager)
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        ids.forEach { ClockStore.delete(context, it) }
    }

    companion object {
        fun update(context: Context, id: Int, manager: AppWidgetManager = AppWidgetManager.getInstance(context)) {
            // A clock with no saved design (e.g. placed by a launcher that skips both the config
            // screen and the pin callback) adopts the last design made in the app.
            val settings = if (ClockStore.has(context, id)) ClockStore.load(context, id)
            else (ClockStore.pending(context) ?: ClockSettings()).also { ClockStore.save(context, id, it) }
            val options = manager.getAppWidgetOptions(id)
            val views = WidgetSizes.responsive(options, 180f, 110f) { size -> build(context, id, settings, size) }
            manager.updateAppWidget(id, views)
        }

        fun updateAll(context: Context) {
            WidgetRefresher.ids(context, ClockWidgetProvider::class.java).forEach { update(context, it) }
        }

        fun build(context: Context, id: Int, s: ClockSettings, size: SizeF): RemoteViews {
            val m = ClockSizing.compute(s, size.width, size.height)
            val views = RemoteViews(context.packageName, s.variant.layoutRes)
            val pattern = ClockSizing.timePattern(s)

            // Setting both formats forces 12/24h regardless of the system setting.
            views.setCharSequence(R.id.clock_time, "setFormat12Hour", pattern)
            views.setCharSequence(R.id.clock_time, "setFormat24Hour", pattern)
            views.setTextViewTextSize(R.id.clock_time, TypedValue.COMPLEX_UNIT_DIP, m.timeDp)
            views.setTextColor(R.id.clock_time, s.textColor)

            views.setViewVisibility(R.id.clock_ampm, if (m.showAmPm) View.VISIBLE else View.GONE)
            views.setTextViewTextSize(R.id.clock_ampm, TypedValue.COMPLEX_UNIT_DIP, m.ampmDp)
            views.setTextColor(R.id.clock_ampm, s.textColor)

            views.setViewVisibility(R.id.clock_date, if (m.showDate) View.VISIBLE else View.GONE)
            views.setCharSequence(R.id.clock_date, "setFormat12Hour", ClockSizing.DATE_PATTERN)
            views.setCharSequence(R.id.clock_date, "setFormat24Hour", ClockSizing.DATE_PATTERN)
            views.setTextViewTextSize(R.id.clock_date, TypedValue.COMPLEX_UNIT_DIP, m.dateDp)
            views.setTextColor(R.id.clock_date, s.textColor)

            // Background: white rounded shape tinted to the chosen colour, then faded.
            views.setInt(R.id.clock_bg, "setColorFilter", ColorUtil.opaque(s.bgColor))
            views.setInt(R.id.clock_bg, "setImageAlpha", (s.bgAlpha.coerceIn(0f, 1f) * 255).toInt())

            views.setOnClickPendingIntent(
                R.id.clock_root,
                WidgetIntents.openApp(context, "clock", 1000 + id, id)
            )
            return views
        }
    }
}
