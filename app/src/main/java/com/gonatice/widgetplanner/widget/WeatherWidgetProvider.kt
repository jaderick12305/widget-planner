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
import com.gonatice.widgetplanner.data.LookPainter
import com.gonatice.widgetplanner.data.Prefs
import com.gonatice.widgetplanner.data.WeatherCodes
import com.gonatice.widgetplanner.data.WeatherRepository
import com.gonatice.widgetplanner.data.WidgetLook
import java.text.DateFormat
import java.util.Date

/**
 * Weather card. Shows the cached forecast; WorkManager refreshes it hourly and the app
 * refreshes it on open. A pin appears when the place comes from the device location.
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
            val views = WidgetSizes.responsive(manager.getAppWidgetOptions(id), 170f, 170f) { build(context, it) }
            manager.updateAppWidget(id, views)
        }

        private fun skyDrawable(name: String) = when (name) {
            "night" -> R.drawable.sky_night
            "cloudy" -> R.drawable.sky_cloudy
            "rain" -> R.drawable.sky_rain
            "snow" -> R.drawable.sky_snow
            "storm" -> R.drawable.sky_storm
            else -> R.drawable.sky_clear
        }

        private fun build(context: Context, size: SizeF): RemoteViews {
            val v = RemoteViews(context.packageName, R.layout.widget_weather)
            val settings = WeatherRepository.settings(context)
            val f = WeatherRepository.cached(context)
            val failed = Prefs.get(context).getBoolean("weather_failed", false)
            v.setOnClickPendingIntent(R.id.weather_root, WidgetIntents.openApp(context, "weather", 6000))

            if (settings.sky) {
                v.setImageViewResource(R.id.weather_bg, skyDrawable(f?.let { WeatherCodes.sky(it.code, it.isDay) } ?: "clear"))
            } else {
                LookPainter.card(v, R.id.weather_bg, WidgetLook.global(context), 0xFF1C1F26.toInt(), 0.75f)
            }

            // Size classes: tiny strip, small square, medium/large.
            val short = size.height < 120f
            val tempSize = when {
                size.height < 80f -> 26f
                short -> 34f
                size.height < 200f -> 46f
                else -> 60f
            }
            v.setTextViewTextSize(R.id.weather_temp, TypedValue.COMPLEX_UNIT_DIP, tempSize)
            v.setViewVisibility(R.id.weather_spacer, if (short) View.GONE else View.VISIBLE)

            if (f == null) {
                v.setTextViewText(R.id.weather_city, settings.city?.name ?: "Weather")
                v.setTextViewText(R.id.weather_temp, "--")
                v.setTextViewText(R.id.weather_icon, "")
                v.setTextViewText(
                    R.id.weather_condition,
                    if (WeatherRepository.hasLocationPermission(context) || settings.city != null) "Updating…" else "Tap to allow location",
                )
                v.setTextViewText(R.id.weather_hilo, "")
                v.setViewVisibility(R.id.weather_updated, View.GONE)
                v.setViewVisibility(R.id.weather_pin, if (settings.useDeviceLocation) View.VISIBLE else View.GONE)
                return v
            }

            val (desc, _) = WeatherCodes.describe(f.code)
            val unitF = settings.fahrenheit
            v.setTextViewText(R.id.weather_city, f.place.ifBlank { settings.city?.name ?: "" })
            v.setViewVisibility(R.id.weather_pin, if (f.fromLocation) View.VISIBLE else View.GONE)
            v.setTextViewText(R.id.weather_temp, WeatherCodes.tempShort(f.tempC, unitF))
            v.setTextViewText(R.id.weather_icon, WeatherCodes.icon(f.code, f.isDay))
            v.setViewVisibility(R.id.weather_icon, if (short) View.GONE else View.VISIBLE)
            v.setTextViewText(R.id.weather_condition, desc)
            v.setTextViewText(
                R.id.weather_hilo,
                "H:${WeatherCodes.tempShort(f.highC, unitF)}  L:${WeatherCodes.tempShort(f.lowC, unitF)}",
            )
            val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(f.fetchedAt))
            val ageHours = (System.currentTimeMillis() - f.fetchedAt) / 3_600_000
            v.setTextViewText(
                R.id.weather_updated,
                when {
                    failed -> "Offline · updated $time"
                    ageHours >= 3 -> "Updated $time (${ageHours}h ago)"
                    else -> "Updated $time"
                },
            )
            // Only show the update line when there's room, or when it matters (offline / stale).
            v.setViewVisibility(
                R.id.weather_updated,
                if (failed || ageHours >= 3 || size.height >= 200f) View.VISIBLE else View.GONE,
            )
            v.setViewVisibility(R.id.weather_hilo, if (size.height < 80f) View.GONE else View.VISIBLE)
            return v
        }
    }
}
