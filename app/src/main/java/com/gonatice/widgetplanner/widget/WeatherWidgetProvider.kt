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
import com.gonatice.widgetplanner.data.Forecast
import com.gonatice.widgetplanner.data.LookPainter
import com.gonatice.widgetplanner.data.Prefs
import com.gonatice.widgetplanner.data.WeatherCodes
import com.gonatice.widgetplanner.data.WeatherRepository
import com.gonatice.widgetplanner.data.WeatherSettings
import com.gonatice.widgetplanner.data.WidgetLook
import java.text.DateFormat
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale

/**
 * Weather card with three responsive layouts:
 *  - square (default 2x2): place + pin, big temperature, icon, condition, H/L
 *  - wide (>= 250dp wide, short): current weather + 4-day forecast columns
 *  - large (>= 240dp tall): current weather + 5-day forecast list
 * Refreshed hourly by WorkManager and whenever the app opens.
 */
class WeatherWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { update(context, it, manager) }
        WeatherRepository.refreshNowInBackground(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle?) {
        update(context, id, manager)
    }

    override fun onEnabled(context: Context) {
        WeatherRepository.schedule(context)
        WeatherRepository.refreshNowInBackground(context)
    }

    companion object {
        private enum class Kind { SQUARE, WIDE, LARGE }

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

        private fun kindFor(size: SizeF) = when {
            size.height >= 240f && size.width >= 180f -> Kind.LARGE
            size.width >= 250f -> Kind.WIDE
            else -> Kind.SQUARE
        }

        private fun build(context: Context, size: SizeF): RemoteViews {
            val kind = kindFor(size)
            val v = RemoteViews(
                context.packageName,
                when (kind) {
                    Kind.SQUARE -> R.layout.widget_weather
                    Kind.WIDE -> R.layout.widget_weather_wide
                    Kind.LARGE -> R.layout.widget_weather_large
                },
            )
            val settings = WeatherRepository.settings(context)
            val f = WeatherRepository.cached(context)
            val failed = Prefs.get(context).getBoolean("weather_failed", false)
            v.setOnClickPendingIntent(R.id.weather_root, WidgetIntents.openApp(context, "weather", 6000))

            if (settings.sky) {
                v.setImageViewResource(R.id.weather_bg, skyDrawable(f?.let { WeatherCodes.sky(it.code, it.isDay) } ?: "clear"))
            } else {
                LookPainter.card(v, R.id.weather_bg, WidgetLook.global(context), 0xFF1C1F26.toInt(), 0.75f)
            }

            // Temperature size follows the space available.
            val tempSize = when (kind) {
                Kind.LARGE -> if (size.width >= 260f) 68f else 56f
                Kind.WIDE -> if (size.height < 120f) 36f else 50f
                Kind.SQUARE -> when {
                    size.height < 90f -> 28f
                    size.height < 130f -> 36f
                    size.height < 200f -> 46f
                    else -> 58f
                }
            }
            v.setTextViewTextSize(R.id.weather_temp, TypedValue.COMPLEX_UNIT_DIP, tempSize)

            if (f == null) {
                v.setTextViewText(R.id.weather_city, settings.city?.name ?: "Weather")
                v.setTextViewText(R.id.weather_temp, "--")
                v.setTextViewText(R.id.weather_condition, "Updating…")
                v.setTextViewText(R.id.weather_hilo, "Tap to open settings")
                v.setViewVisibility(R.id.weather_updated, View.GONE)
                v.setViewVisibility(R.id.weather_pin, if (settings.useDeviceLocation) View.VISIBLE else View.GONE)
                hideForecast(v, kind)
                return v
            }

            fillCurrent(context, v, f, settings, failed, kind, size)
            when (kind) {
                Kind.WIDE -> fillColumns(v, f, settings, size)
                Kind.LARGE -> fillRows(v, f, settings, size)
                Kind.SQUARE -> {}
            }
            return v
        }

        private fun fillCurrent(
            context: Context, v: RemoteViews, f: Forecast, s: WeatherSettings, failed: Boolean, kind: Kind, size: SizeF,
        ) {
            val unitF = s.fahrenheit
            v.setTextViewText(R.id.weather_city, f.place.ifBlank { s.city?.name ?: "" })
            v.setViewVisibility(R.id.weather_pin, if (f.fromLocation) View.VISIBLE else View.GONE)
            v.setTextViewText(R.id.weather_temp, WeatherCodes.tempShort(f.tempC, unitF))
            v.setImageViewResource(R.id.weather_icon, WeatherCodes.iconRes(f.code, f.isDay))
            v.setTextViewText(R.id.weather_condition, WeatherCodes.describe(f.code).first)
            v.setTextViewText(R.id.weather_hilo, "H:${WeatherCodes.tempShort(f.highC, unitF)}  L:${WeatherCodes.tempShort(f.lowC, unitF)}")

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
            val roomy = size.height >= 200f
            v.setViewVisibility(R.id.weather_updated, if (failed || ageHours >= 3 || roomy) View.VISIBLE else View.GONE)

            if (kind == Kind.SQUARE) {
                val tiny = size.height < 90f
                v.setViewVisibility(R.id.weather_spacer, if (tiny) View.GONE else View.VISIBLE)
                v.setViewVisibility(R.id.weather_hilo, if (tiny) View.GONE else View.VISIBLE)
                v.setViewVisibility(R.id.weather_condition, if (size.height < 110f) View.GONE else View.VISIBLE)
                v.setViewVisibility(R.id.weather_icon, if (size.width < 120f) View.GONE else View.VISIBLE)
            }
            if (kind == Kind.WIDE && size.height < 120f) {
                v.setViewVisibility(R.id.weather_hilo, View.GONE)
            }
        }

        private fun dayLabel(i: Int, date: java.time.LocalDate): String =
            if (i == 0) "Today" else date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())

        private val colIds = listOf(
            intArrayOf(R.id.weather_fc_0, R.id.weather_fc_day_0, R.id.weather_fc_icon_0, R.id.weather_fc_hi_0, R.id.weather_fc_lo_0),
            intArrayOf(R.id.weather_fc_1, R.id.weather_fc_day_1, R.id.weather_fc_icon_1, R.id.weather_fc_hi_1, R.id.weather_fc_lo_1),
            intArrayOf(R.id.weather_fc_2, R.id.weather_fc_day_2, R.id.weather_fc_icon_2, R.id.weather_fc_hi_2, R.id.weather_fc_lo_2),
            intArrayOf(R.id.weather_fc_3, R.id.weather_fc_day_3, R.id.weather_fc_icon_3, R.id.weather_fc_hi_3, R.id.weather_fc_lo_3),
        )
        private val rowIds = listOf(
            intArrayOf(R.id.weather_fr_0, R.id.weather_fr_day_0, R.id.weather_fr_icon_0, R.id.weather_fr_hi_0, R.id.weather_fr_lo_0),
            intArrayOf(R.id.weather_fr_1, R.id.weather_fr_day_1, R.id.weather_fr_icon_1, R.id.weather_fr_hi_1, R.id.weather_fr_lo_1),
            intArrayOf(R.id.weather_fr_2, R.id.weather_fr_day_2, R.id.weather_fr_icon_2, R.id.weather_fr_hi_2, R.id.weather_fr_lo_2),
            intArrayOf(R.id.weather_fr_3, R.id.weather_fr_day_3, R.id.weather_fr_icon_3, R.id.weather_fr_hi_3, R.id.weather_fr_lo_3),
            intArrayOf(R.id.weather_fr_4, R.id.weather_fr_day_4, R.id.weather_fr_icon_4, R.id.weather_fr_hi_4, R.id.weather_fr_lo_4),
        )

        /** Wide: next days as columns (starts tomorrow; fewer columns when narrow). */
        private fun fillColumns(v: RemoteViews, f: Forecast, s: WeatherSettings, size: SizeF) {
            val upcoming = f.days.drop(1)
            val fit = ((size.width - 170f) / 52f).toInt().coerceIn(2, colIds.size)
            colIds.forEachIndexed { i, ids ->
                val d = upcoming.getOrNull(i)
                if (d == null || i >= fit) { v.setViewVisibility(ids[0], View.GONE); return@forEachIndexed }
                v.setViewVisibility(ids[0], View.VISIBLE)
                v.setTextViewText(ids[1], dayLabel(i + 1, d.date))
                v.setImageViewResource(ids[2], WeatherCodes.iconRes(d.code))
                v.setTextViewText(ids[3], WeatherCodes.tempShort(d.highC, s.fahrenheit))
                v.setTextViewText(ids[4], WeatherCodes.tempShort(d.lowC, s.fahrenheit))
            }
            if (upcoming.isEmpty()) v.setViewVisibility(R.id.weather_fc_row, View.GONE)
        }

        /** Large: one row per day, today first. */
        private fun fillRows(v: RemoteViews, f: Forecast, s: WeatherSettings, size: SizeF) {
            val fit = ((size.height - 200f) / 30f).toInt().coerceIn(2, rowIds.size)
            rowIds.forEachIndexed { i, ids ->
                val d = f.days.getOrNull(i)
                if (d == null || i >= fit) { v.setViewVisibility(ids[0], View.GONE); return@forEachIndexed }
                v.setViewVisibility(ids[0], View.VISIBLE)
                v.setTextViewText(ids[1], dayLabel(i, d.date))
                v.setImageViewResource(ids[2], WeatherCodes.iconRes(d.code))
                v.setTextViewText(ids[3], WeatherCodes.tempShort(d.highC, s.fahrenheit))
                v.setTextViewText(ids[4], WeatherCodes.tempShort(d.lowC, s.fahrenheit))
            }
        }

        private fun hideForecast(v: RemoteViews, kind: Kind) {
            when (kind) {
                Kind.WIDE -> v.setViewVisibility(R.id.weather_fc_row, View.GONE)
                Kind.LARGE -> rowIds.forEach { v.setViewVisibility(it[0], View.GONE) }
                Kind.SQUARE -> {}
            }
        }
    }
}
