package com.gonatice.widgetplanner.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.gonatice.widgetplanner.widget.WeatherWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

data class City(val name: String, val region: String, val country: String, val lat: Double, val lon: Double) {
    val label: String get() = listOf(name, region, country).filter { it.isNotBlank() }.distinct().joinToString(", ")
}

data class WeatherSettings(
    val city: City? = null,
    /** On by default: follow the device's location whenever permission allows. */
    val useDeviceLocation: Boolean = true,
    val fahrenheit: Boolean = false,
    /** true = sky gradient that changes with the weather; false = the app-wide glass look. */
    val sky: Boolean = true,
)

/** One day of the forecast. */
data class DayForecast(val date: java.time.LocalDate, val code: Int, val highC: Double, val lowC: Double)

/** Last successful forecast. Temperatures are stored in °C and converted for display. */
data class Forecast(
    val place: String,
    val tempC: Double,
    val highC: Double,
    val lowC: Double,
    val code: Int,
    val fetchedAt: Long,
    val isDay: Boolean = true,
    /** True when [place] came from the device location (widget shows a pin). */
    val fromLocation: Boolean = false,
    /** Today first, then the next days (up to 5). */
    val days: List<DayForecast> = emptyList(),
)

data class WeatherStatus(val forecast: Forecast?, val lastAttemptFailed: Boolean, val message: String?)

object WeatherCodes {
    /** WMO weather interpretation codes, as used by Open-Meteo. */
    fun describe(code: Int): Pair<String, String> = when (code) {
        0 -> "Clear sky" to "☀️"
        1 -> "Mainly clear" to "🌤️"
        2 -> "Partly cloudy" to "⛅"
        3 -> "Overcast" to "☁️"
        45, 48 -> "Fog" to "🌫️"
        51, 53, 55 -> "Drizzle" to "🌦️"
        56, 57 -> "Freezing drizzle" to "🌧️"
        61 -> "Light rain" to "🌦️"
        63 -> "Rain" to "🌧️"
        65 -> "Heavy rain" to "🌧️"
        66, 67 -> "Freezing rain" to "🌧️"
        71, 73, 75, 77 -> "Snow" to "🌨️"
        80, 81 -> "Rain showers" to "🌦️"
        82 -> "Violent showers" to "⛈️"
        85, 86 -> "Snow showers" to "🌨️"
        95 -> "Thunderstorm" to "⛈️"
        96, 99 -> "Thunderstorm with hail" to "⛈️"
        else -> "Unknown" to "🌡️"
    }

    /** Which sky background to use: clear / night / cloudy / rain / snow / storm. */
    fun sky(code: Int, isDay: Boolean): String = when (code) {
        0, 1 -> if (isDay) "clear" else "night"
        2, 3, 45, 48 -> if (isDay) "cloudy" else "night"
        in 51..67, 80, 81, 82 -> "rain"
        71, 73, 75, 77, 85, 86 -> "snow"
        95, 96, 99 -> "storm"
        else -> if (isDay) "clear" else "night"
    }

    /** Vector icon for a WMO code (night-aware). */
    fun iconRes(code: Int, isDay: Boolean = true): Int = when (code) {
        0 -> if (isDay) com.gonatice.widgetplanner.R.drawable.wx_clear else com.gonatice.widgetplanner.R.drawable.wx_night
        1, 2 -> if (isDay) com.gonatice.widgetplanner.R.drawable.wx_partly else com.gonatice.widgetplanner.R.drawable.wx_partly_night
        3 -> com.gonatice.widgetplanner.R.drawable.wx_cloudy
        45, 48 -> com.gonatice.widgetplanner.R.drawable.wx_fog
        51, 53, 55, 56, 57 -> com.gonatice.widgetplanner.R.drawable.wx_drizzle
        61, 63, 65, 66, 67, 80, 81, 82 -> com.gonatice.widgetplanner.R.drawable.wx_rain
        71, 73, 75, 77, 85, 86 -> com.gonatice.widgetplanner.R.drawable.wx_snow
        95, 96, 99 -> com.gonatice.widgetplanner.R.drawable.wx_storm
        else -> com.gonatice.widgetplanner.R.drawable.wx_cloudy
    }

    /** Glyph used in the in-app preview and widget (night-aware for clear skies). */
    fun icon(code: Int, isDay: Boolean): String =
        if (!isDay && code <= 2) (if (code == 0) "🌙" else "☁️") else describe(code).second

    fun temp(c: Double, fahrenheit: Boolean): String =
        if (fahrenheit) "${(c * 9 / 5 + 32).roundToInt()}°F" else "${c.roundToInt()}°C"

    /** Big-number style, iOS-like: "31°". */
    fun tempShort(c: Double, fahrenheit: Boolean): String =
        "${(if (fahrenheit) c * 9 / 5 + 32 else c).roundToInt()}°"
}

/**
 * Weather from Open-Meteo (free, no API key). Manual city works without location permission;
 * device location is optional and only used when granted.
 */
object WeatherRepository {
    private const val KEY_SETTINGS = "weather_settings"
    private const val KEY_CACHE = "weather_cache"
    private const val KEY_FAILED = "weather_failed"
    private const val WORK = "weather_refresh"

    private val _status = MutableStateFlow(WeatherStatus(null, false, null))
    val status: StateFlow<WeatherStatus> = _status.asStateFlow()

    fun init(context: Context) {
        _status.value = WeatherStatus(cached(context), Prefs.get(context).getBoolean(KEY_FAILED, false), null)
    }

    fun settings(context: Context): WeatherSettings {
        val raw = Prefs.get(context).getString(KEY_SETTINGS, null) ?: return WeatherSettings()
        return try {
            val o = JSONObject(raw)
            val c = o.optJSONObject("city")
            WeatherSettings(
                city = c?.let {
                    City(it.getString("name"), it.optString("region"), it.optString("country"), it.getDouble("lat"), it.getDouble("lon"))
                },
                useDeviceLocation = o.optBoolean("loc", true),
                fahrenheit = o.optBoolean("f", false),
                sky = o.optBoolean("sky", true),
            )
        } catch (e: Exception) {
            WeatherSettings()
        }
    }

    fun saveSettings(context: Context, s: WeatherSettings) {
        val o = JSONObject().put("loc", s.useDeviceLocation).put("f", s.fahrenheit).put("sky", s.sky)
        s.city?.let {
            o.put("city", JSONObject().put("name", it.name).put("region", it.region).put("country", it.country).put("lat", it.lat).put("lon", it.lon))
        }
        Prefs.get(context).edit().putString(KEY_SETTINGS, o.toString()).apply()
        WeatherWidgetProvider.updateAll(context)
    }

    fun cached(context: Context): Forecast? {
        val raw = Prefs.get(context).getString(KEY_CACHE, null) ?: return null
        return try {
            val o = JSONObject(raw)
            val arr = o.optJSONArray("days")
            val days = if (arr == null) emptyList() else (0 until arr.length()).map { i ->
                val d = arr.getJSONObject(i)
                DayForecast(java.time.LocalDate.parse(d.getString("d")), d.getInt("c"), d.getDouble("hi"), d.getDouble("lo"))
            }
            Forecast(
                o.getString("place"), o.getDouble("t"), o.getDouble("hi"), o.getDouble("lo"), o.getInt("code"), o.getLong("at"),
                o.optBoolean("day", true), o.optBoolean("fromLoc", false), days,
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun saveCache(context: Context, f: Forecast) {
        val o = JSONObject().put("place", f.place).put("t", f.tempC).put("hi", f.highC).put("lo", f.lowC).put("code", f.code)
            .put("at", f.fetchedAt).put("day", f.isDay).put("fromLoc", f.fromLocation)
            .put("days", org.json.JSONArray(f.days.map { JSONObject().put("d", it.date.toString()).put("c", it.code).put("hi", it.highC).put("lo", it.lowC) }))
        Prefs.get(context).edit().putString(KEY_CACHE, o.toString()).putBoolean(KEY_FAILED, false).apply()
    }

    fun hasLocationPermission(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** "Allow all the time" — lets the hourly background refresh follow you. Android 10+. */
    fun hasBackgroundLocation(context: Context) =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    private const val KEY_LAST_LOC = "weather_last_loc"

    private fun saveLastLocation(context: Context, lat: Double, lon: Double, place: String) {
        Prefs.get(context).edit().putString(KEY_LAST_LOC, JSONObject().put("lat", lat).put("lon", lon).put("place", place).toString()).apply()
    }

    private fun lastSavedLocation(context: Context): Triple<Double, Double, String>? = try {
        Prefs.get(context).getString(KEY_LAST_LOC, null)?.let {
            val o = JSONObject(it)
            Triple(o.getDouble("lat"), o.getDouble("lon"), o.optString("place", "My location"))
        }
    } catch (e: Exception) {
        null
    }

    /** Fetches and caches. On failure the previous forecast stays and is shown with its time. */
    suspend fun refresh(context: Context): Boolean = withContext(Dispatchers.IO) {
        val s = settings(context)
        var place: String? = null
        var lat: Double? = null
        var lon: Double? = null
        var fromLocation = false

        if (s.useDeviceLocation && hasLocationPermission(context)) {
            // Fresh fix when possible (works in the foreground, or in the background with
            // "Allow all the time"); otherwise the last known / last saved position.
            val loc = currentLocation(context) ?: lastLocation(context)
            if (loc != null) {
                lat = loc.latitude; lon = loc.longitude
                place = placeName(context, loc.latitude, loc.longitude) ?: "My location"
                saveLastLocation(context, loc.latitude, loc.longitude, place!!)
                fromLocation = true
            } else {
                lastSavedLocation(context)?.let { (la, lo, p) -> lat = la; lon = lo; place = p; fromLocation = true }
            }
        }
        // No permission / location off: approximate city from the internet connection,
        // unless the user picked a city manually.
        if (lat == null && s.useDeviceLocation && s.city == null) {
            ipLocation()?.let { (la, lo, p) -> lat = la; lon = lo; place = p; fromLocation = true }
        }
        if (lat == null) s.city?.let { lat = it.lat; lon = it.lon; place = it.name }
        if (lat == null) ipLocation()?.let { (la, lo, p) -> lat = la; lon = lo; place = p; fromLocation = true }
        val la = lat
        val lo = lon
        if (la == null || lo == null) {
            _status.value = WeatherStatus(cached(context), true, "No connection — couldn't find your location")
            return@withContext false
        }

        try {
            val url = "https://api.open-meteo.com/v1/forecast?latitude=$la&longitude=$lo" +
                "&current=temperature_2m,weather_code,is_day" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=5"
            val o = JSONObject(httpGet(url))
            val cur = o.getJSONObject("current")
            val daily = o.getJSONObject("daily")
            val dt = daily.getJSONArray("time")
            val dc = daily.getJSONArray("weather_code")
            val dmax = daily.getJSONArray("temperature_2m_max")
            val dmin = daily.getJSONArray("temperature_2m_min")
            val days = (0 until dt.length()).map { i ->
                DayForecast(java.time.LocalDate.parse(dt.getString(i)), dc.getInt(i), dmax.getDouble(i), dmin.getDouble(i))
            }
            val f = Forecast(
                days = days,
                place = place ?: "",
                tempC = cur.getDouble("temperature_2m"),
                highC = daily.getJSONArray("temperature_2m_max").getDouble(0),
                lowC = daily.getJSONArray("temperature_2m_min").getDouble(0),
                code = cur.getInt("weather_code"),
                fetchedAt = System.currentTimeMillis(),
                isDay = cur.optInt("is_day", 1) == 1,
                fromLocation = fromLocation,
            )
            saveCache(context, f)
            _status.value = WeatherStatus(f, false, null)
            WeatherWidgetProvider.updateAll(context)
            true
        } catch (e: Exception) {
            Prefs.get(context).edit().putBoolean(KEY_FAILED, true).apply()
            _status.value = WeatherStatus(cached(context), true, "Offline — showing last update")
            WeatherWidgetProvider.updateAll(context)
            false
        }
    }

    suspend fun searchCities(query: String): List<City> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val lang = Locale.getDefault().language.ifBlank { "en" }
        val o = JSONObject(httpGet("https://geocoding-api.open-meteo.com/v1/search?name=$q&count=8&language=$lang&format=json"))
        val arr = o.optJSONArray("results") ?: return@withContext emptyList()
        (0 until arr.length()).map { i ->
            val r = arr.getJSONObject(i)
            City(r.getString("name"), r.optString("admin1"), r.optString("country"), r.getDouble("latitude"), r.getDouble("longitude"))
        }
    }

    /** Approximate location from the network (no permission needed). ipwho.is: free, HTTPS, no key. */
    private fun ipLocation(): Triple<Double, Double, String>? = try {
        val o = JSONObject(httpGet("https://ipwho.is/?fields=success,city,latitude,longitude"))
        if (o.optBoolean("success", false)) Triple(o.getDouble("latitude"), o.getDouble("longitude"), o.optString("city", "Near you"))
        else null
    } catch (e: Exception) {
        null
    }

    private fun httpGet(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        conn.setRequestProperty("User-Agent", "WidgetPlanner/0.1 (Android)")
        try {
            if (conn.responseCode !in 200..299) throw IllegalStateException("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    @SuppressLint("MissingPermission")
    private fun lastLocation(context: Context): Location? {
        if (!hasLocationPermission(context)) return null
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        return listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
            .mapNotNull { p -> try { lm.getLastKnownLocation(p) } catch (e: Exception) { null } }
            .maxByOrNull { it.time }
    }

    @SuppressLint("MissingPermission")
    private suspend fun currentLocation(context: Context): Location? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || !hasLocationPermission(context)) return null
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        val provider = listOfNotNull(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) LocationManager.FUSED_PROVIDER else null,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
        ).firstOrNull { p -> try { lm.isProviderEnabled(p) } catch (e: Exception) { false } } ?: return null
        return withTimeoutOrNull(10_000) {
            suspendCancellableCoroutine<Location?> { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                try {
                    lm.getCurrentLocation(provider, signal, context.mainExecutor) { loc -> if (cont.isActive) cont.resume(loc) }
                } catch (e: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    /** Refresh when the app opens if the forecast is older than [maxAgeMinutes]. */
    suspend fun refreshIfStale(context: Context, maxAgeMinutes: Long = 15) {
        val f = cached(context)
        if (f == null || System.currentTimeMillis() - f.fetchedAt > maxAgeMinutes * 60_000) refresh(context)
    }

    @Suppress("DEPRECATION")
    private fun placeName(context: Context, lat: Double, lon: Double): String? = try {
        if (!Geocoder.isPresent()) null
        else Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull()?.let {
            it.locality ?: it.subAdminArea ?: it.adminArea
        }
    } catch (e: Exception) {
        null
    }

    /** Hourly background refresh (WorkManager; subject to battery optimisation). */
    fun schedule(context: Context) {
        val req = PeriodicWorkRequestBuilder<WeatherWorker>(1, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun refreshNowInBackground(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            "${WORK}_now", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<WeatherWorker>().build()
        )
    }
}

class WeatherWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        WeatherRepository.refresh(applicationContext)
        // Failure is already reflected in the widget ("Offline"); the next period retries.
        return Result.success()
    }
}
