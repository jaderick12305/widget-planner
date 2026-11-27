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
import com.gonatice.widgetplanner.data.Prefs
import com.gonatice.widgetplanner.data.WeatherCodes
import com.gonatice.widgetplanner.data.WeatherRepository
import java.text.DateFormat
import java.util.Date

/**
 * Weather widget. Shows the cached forecast; WorkManager refreshes it hourly.
 * When the last refresh failed, the update time is shown with "Offline".
 */
class WeatherWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { update(context, it, manager) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle?) {
        update(context, id, manager)
    }

    override fun onEnabled(context: Context) {
        WeatherRepository.schedule(context)
        WeatherRepository.refreshNowInBackground(context)
    }

    companion object {
        fun updateAll(context: Context) {
            val m = AppWidgetManager.getInstance(context)
            WidgetRefresher.ids(context, WeatherWidgetProvider::class.java).forEach { update(context, it, m) }
        }

        fun update(context: Context, id: Int, manager: AppWidgetManager = AppWidgetManager.getInstance(context)) {
            val views = WidgetSizes.responsive(manager.getAppWidgetOptions(id), 180f, 110f) { build(context, it) }
            manager.updateAppWidget(id, views)
        }

        private fun build(context: Context, size: SizeF): RemoteViews {
            val v = RemoteViews(context.packageName, R.layout.widget_weather)
            val settings = WeatherRepository.settings(context)
            val f = WeatherRepository.cached(context)
            val failed = Prefs.get(context).getBoolean("weather_failed", false)
            v.setOnClickPendingIntent(R.id.weather_root, WidgetIntents.openApp(context, "weather", 6000))

            val compact = size.height < 100f
            val tempSize = when {
                size.height < 70f -> 24f
                size.height < 110f -> 32f
                else -> 44f
            }
            v.setTextViewTextSize(R.id.weather_temp, TypedValue.COMPLEX_UNIT_DIP, tempSize)
            v.setTextViewTextSize(R.id.weather_icon, TypedValue.COMPLEX_UNIT_DIP, tempSize * 0.75f)

            if (f == null) {
                v.setTextViewText(R.id.weather_city, settings.city?.name ?: context.getString(R.string.weather_setup))
                v.setTextViewText(R.id.weather_temp, "--")
                v.setTextViewText(R.id.weather_icon, "")
                v.setTextViewText(R.id.weather_condition, if (settings.city == null && !settings.useDeviceLocation) "" else "Waiting for first update")
                v.setTextViewText(R.id.weather_hilo, "")
                v.setTextViewText(R.id.weather_updated, "")
                return v
            }

            val (desc, icon) = WeatherCodes.describe(f.code)
            val unitF = settings.fahrenheit
            v.setTextViewText(R.id.weather_city, f.place.ifBlank { settings.city?.name ?: "" })
            v.setTextViewText(R.id.weather_icon, icon)
            v.setTextViewText(R.id.weather_temp, WeatherCodes.temp(f.tempC, unitF))
            v.setTextViewText(R.id.weather_condition, desc)
            v.setTextViewText(
                R.id.weather_hilo,
                "H ${WeatherCodes.temp(f.highC, unitF)}  ·  L ${WeatherCodes.temp(f.lowC, unitF)}",
            )
            val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(f.fetchedAt))
            val ageHours = (System.currentTimeMillis() - f.fetchedAt) / 3_600_000
            val updated = when {
                failed -> "Offline · updated $time"
                ageHours >= 3 -> "Updated $time (${ageHours}h ago)"
                else -> "Updated $time"
            }
            v.setTextViewText(R.id.weather_updated, updated)
            v.setViewVisibility(R.id.weather_hilo, if (compact) View.GONE else View.VISIBLE)
            v.setViewVisibility(R.id.weather_updated, if (size.height < 130f && !failed) View.GONE else View.VISIBLE)
            return v
        }
    }
}
