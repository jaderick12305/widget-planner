package com.gonatice.widgetplanner.data

import android.content.Context
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.gonatice.widgetplanner.R
import org.json.JSONObject

/**
 * Per-clock settings. Each placed clock widget has its own copy keyed by appWidgetId.
 * [textScale] multiplies the auto-fit size, so text keeps fitting when the widget is resized.
 */
data class ClockSettings(
    val font: String = "cond",
    val weight: String = "regular",
    val look: WidgetLook = WidgetLook.CLEAR,
    /** Digit opacity: < 1 gives the see-through "glass digits" lock-screen look. */
    val textAlpha: Float = 0.72f,
    val showAmPm: Boolean = false,
    val textScale: Float = 1f,
    val textColor: Int = 0xFFFFFFFF.toInt(),
    val bgColor: Int = 0xFF1C1F26.toInt(),
    val bgAlpha: Float = 0.7f,
    val use24h: Boolean = false,
    val showDate: Boolean = true,
) {
    fun toJson(): String = JSONObject()
        .put("font", font).put("weight", weight).put("look", look.name).put("talpha", textAlpha.toDouble()).put("ampm", showAmPm).put("scale", textScale.toDouble())
        .put("text", textColor).put("bg", bgColor).put("alpha", bgAlpha.toDouble())
        .put("h24", use24h).put("date", showDate)
        .toString()

    val variant: ClockVariant get() = ClockFonts.variant(font, weight)

    companion object {
        fun fromJson(json: String?): ClockSettings? = try {
            json?.let {
                val o = JSONObject(it)
                ClockSettings(
                    font = o.optString("font", "cond"),
                    weight = o.optString("weight", "regular"),
                    look = WidgetLook.of(o.optString("look", WidgetLook.CLEAR.name)),
                    textAlpha = o.optDouble("talpha", 0.72).toFloat(),
                    showAmPm = o.optBoolean("ampm", false),
                    textScale = o.optDouble("scale", 1.0).toFloat(),
                    textColor = o.optInt("text", 0xFFFFFFFF.toInt()),
                    bgColor = o.optInt("bg", 0xFF1C1F26.toInt()),
                    bgAlpha = o.optDouble("alpha", 0.7).toFloat(),
                    use24h = o.optBoolean("h24", false),
                    showDate = o.optBoolean("date", true),
                )
            }
        } catch (e: Exception) {
            null
        }
    }
}

/** A font + weight combination backed by its own widget layout (RemoteViews cannot set a typeface). */
data class ClockVariant(
    val weightKey: String,
    val weightLabel: String,
    val layoutRes: Int,
    val composeFamily: FontFamily,
    val composeWeight: FontWeight,
)

data class ClockFont(
    val key: String,
    val label: String,
    /** Average digit width as a fraction of text size; used to auto-fit text. */
    val widthFactor: Float,
    val variants: List<ClockVariant>,
)

object ClockFonts {
    private val sans = FontFamily.SansSerif
    private val serif = FontFamily.Serif
    private val mono = FontFamily.Monospace
    private val cursive = FontFamily.Cursive

    val all: List<ClockFont> = listOf(
        ClockFont(
            "sans", "Sans (Roboto)", 0.56f, listOf(
                ClockVariant("thin", "Thin", R.layout.clock_sans_thin, sans, FontWeight.Thin),
                ClockVariant("light", "Light", R.layout.clock_sans_light, sans, FontWeight.Light),
                ClockVariant("regular", "Regular", R.layout.clock_sans_regular, sans, FontWeight.Normal),
                ClockVariant("medium", "Medium", R.layout.clock_sans_medium, sans, FontWeight.Medium),
                ClockVariant("bold", "Bold", R.layout.clock_sans_bold, sans, FontWeight.Bold),
                ClockVariant("black", "Black", R.layout.clock_sans_black, sans, FontWeight.Black),
            )
        ),
        ClockFont(
            "cond", "Condensed", 0.47f, listOf(
                ClockVariant("light", "Light", R.layout.clock_cond_light, sans, FontWeight.Light),
                ClockVariant("regular", "Regular", R.layout.clock_cond_regular, sans, FontWeight.Normal),
                ClockVariant("bold", "Bold", R.layout.clock_cond_bold, sans, FontWeight.Bold),
            )
        ),
        ClockFont(
            "serif", "Serif", 0.56f, listOf(
                ClockVariant("regular", "Regular", R.layout.clock_serif_regular, serif, FontWeight.Normal),
                ClockVariant("bold", "Bold", R.layout.clock_serif_bold, serif, FontWeight.Bold),
            )
        ),
        ClockFont(
            "mono", "Monospace", 0.62f, listOf(
                ClockVariant("regular", "Regular", R.layout.clock_mono_regular, mono, FontWeight.Normal),
                ClockVariant("bold", "Bold", R.layout.clock_mono_bold, mono, FontWeight.Bold),
            )
        ),
        ClockFont(
            "casual", "Casual", 0.6f, listOf(
                ClockVariant("regular", "Regular", R.layout.clock_casual_regular, sans, FontWeight.Normal),
            )
        ),
        ClockFont(
            "cursive", "Cursive", 0.5f, listOf(
                ClockVariant("regular", "Regular", R.layout.clock_cursive_regular, cursive, FontWeight.Normal),
                ClockVariant("bold", "Bold", R.layout.clock_cursive_bold, cursive, FontWeight.Bold),
            )
        ),
    )

    fun font(key: String): ClockFont = all.firstOrNull { it.key == key } ?: all.first()

    /** Falls back to the closest available weight when a font lacks the chosen one. */
    fun variant(fontKey: String, weightKey: String): ClockVariant {
        val f = font(fontKey)
        return f.variants.firstOrNull { it.weightKey == weightKey }
            ?: f.variants.firstOrNull { it.weightKey == "regular" }
            ?: f.variants.first()
    }
}

/** Text sizes (in dp) for a clock of a given size. Shared by the widget and the in-app preview. */
data class ClockMetrics(
    val timeDp: Float,
    val ampmDp: Float,
    val dateDp: Float,
    val showDate: Boolean,
    val showAmPm: Boolean,
    val datePattern: String,
)

object ClockSizing {
    fun compute(s: ClockSettings, widthDp: Float, heightDp: Float): ClockMetrics {
        val font = ClockFonts.font(s.font)
        val w = (widthDp - 16f).coerceAtLeast(20f)
        val h = (heightDp - 12f).coerceAtLeast(16f)
        val showDate = s.showDate && heightDp >= 64f
        val showAmPm = !s.use24h && s.showAmPm
        // "12:45" ~ 4 digits + narrow colon; AM/PM adds ~2 glyphs at a third of the size.
        val glyphs = 4.3f + if (showAmPm) 0.9f else 0f
        val byWidth = w / (glyphs * font.widthFactor)
        val byHeight = h * (if (showDate) 0.7f else 0.86f)
        val time = (minOf(byWidth, byHeight) * s.textScale).coerceIn(12f, 340f)
        val date = (time * 0.2f).coerceIn(11f, 30f)
        // Short date like the lock screen ("Fri, Nov 27"); long form only on very wide clocks.
        val longFits = widthDp >= 420f
        return ClockMetrics(
            time, (time * 0.3f).coerceAtLeast(8f), date, showDate, showAmPm,
            if (longFits) LONG_DATE else DATE_PATTERN,
        )
    }

    fun timePattern(s: ClockSettings) = if (s.use24h) "HH:mm" else "h:mm"
    const val DATE_PATTERN = "EEE, MMM d"
    const val LONG_DATE = "EEEE, MMMM d"
}

/** Stores one [ClockSettings] per placed widget, plus a pending copy for in-app pin requests. */
object ClockStore {
    private fun key(id: Int) = "clock_$id"
    private const val PENDING = "clock_pending"

    fun load(context: Context, appWidgetId: Int): ClockSettings =
        ClockSettings.fromJson(Prefs.get(context).getString(key(appWidgetId), null)) ?: ClockSettings()

    fun has(context: Context, appWidgetId: Int): Boolean = Prefs.get(context).contains(key(appWidgetId))

    fun save(context: Context, appWidgetId: Int, settings: ClockSettings) {
        Prefs.get(context).edit().putString(key(appWidgetId), settings.toJson()).apply()
    }

    fun delete(context: Context, appWidgetId: Int) {
        Prefs.get(context).edit().remove(key(appWidgetId)).apply()
    }

    fun savePending(context: Context, settings: ClockSettings) {
        Prefs.get(context).edit().putString(PENDING, settings.toJson()).apply()
    }

    fun pending(context: Context): ClockSettings? =
        ClockSettings.fromJson(Prefs.get(context).getString(PENDING, null))
}
