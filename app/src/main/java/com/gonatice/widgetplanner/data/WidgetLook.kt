package com.gonatice.widgetplanner.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.widget.RemoteViews
import com.gonatice.widgetplanner.R

/**
 * Widget background styles. GLASS = frosted light glass, SMOKED = dark glass,
 * SOLID = the widget's own colour + opacity. (Android widgets can't blur the wallpaper,
 * so glass is drawn with translucent gradients, a highlight and a hairline edge.)
 */
enum class WidgetLook(val label: String) {
    /** Just the content on the wallpaper (lock-screen style clock). */
    CLEAR("No background"),
    GLASS("Glass"),
    SMOKED("Smoked glass"),
    SOLID("Solid colour"),
    ;

    companion object {
        private const val KEY = "widget_look"

        fun of(name: String?): WidgetLook = values().firstOrNull { it.name == name } ?: GLASS

        /** Looks offered for card-style widgets (a card always needs some background). */
        val cardLooks: List<WidgetLook> get() = listOf(GLASS, SMOKED, SOLID)

        /** App-wide look for planner, Up next, search and weather (each can override). */
        fun global(context: Context): WidgetLook =
            of(Prefs.get(context).getString(KEY, null)).let { if (it == CLEAR) GLASS else it }

        fun setGlobal(context: Context, look: WidgetLook) {
            Prefs.get(context).edit().putString(KEY, look.name).apply()
        }
    }
}

object LookPainter {
    /**
     * Applies a card background to an ImageView that fills the widget.
     * [solidColor]/[alpha] are only used for SOLID; glass alpha scales the whole effect.
     */
    fun card(views: RemoteViews, bgId: Int, look: WidgetLook, solidColor: Int, alpha: Float) {
        when (look) {
            WidgetLook.CLEAR -> {
                views.setViewVisibility(bgId, android.view.View.GONE)
                return
            }
            WidgetLook.GLASS -> views.setImageViewResource(bgId, R.drawable.glass_bg)
            WidgetLook.SMOKED -> views.setImageViewResource(bgId, R.drawable.glass_smoked)
            WidgetLook.SOLID -> {
                views.setImageViewResource(bgId, R.drawable.widget_bg)
                views.setInt(bgId, "setColorFilter", ColorUtil.opaque(solidColor))
            }
        }
        val a = if (look == WidgetLook.SOLID) alpha else (0.35f + alpha * 0.65f)
        views.setInt(bgId, "setImageAlpha", (a.coerceIn(0f, 1f) * 255).toInt())
    }

    fun pill(views: RemoteViews, bgId: Int, look: WidgetLook, solidColor: Int) {
        when (look) {
            WidgetLook.CLEAR, WidgetLook.GLASS -> views.setImageViewResource(bgId, R.drawable.pill_glass)
            WidgetLook.SMOKED -> views.setImageViewResource(bgId, R.drawable.pill_smoked)
            WidgetLook.SOLID -> {
                views.setImageViewResource(bgId, R.drawable.pill_solid)
                views.setInt(bgId, "setColorFilter", ColorUtil.opaque(solidColor))
            }
        }
    }
}

object ArtColors {
    /**
     * Soft, slightly desaturated card tint from the album art (like the system music widget):
     * keeps the cover's hue but mutes it so the card sits calmly on the wallpaper.
     */
    fun muted(art: Bitmap?, fallback: Int): Int {
        val base = dominant(art, fallback)
        val hsv = FloatArray(3)
        Color.colorToHSV(base, hsv)
        hsv[1] = hsv[1].coerceIn(0.18f, 0.45f)
        hsv[2] = hsv[2].coerceIn(0.42f, 0.6f).let { if (art == null) maxOf(it, 0.5f) else it }
        return Color.HSVToColor(hsv)
    }

    /**
     * A rich, dark-enough background colour from album art (Spotify-widget style).
     * Averages the more saturated pixels, then clamps brightness so white text stays readable.
     */
    fun dominant(art: Bitmap?, fallback: Int): Int {
        if (art == null) return fallback
        return try {
            val small = Bitmap.createScaledBitmap(art, 24, 24, true)
            var r = 0L; var g = 0L; var b = 0L; var weightSum = 0L
            val hsv = FloatArray(3)
            for (x in 0 until small.width) for (y in 0 until small.height) {
                val p = small.getPixel(x, y)
                Color.colorToHSV(p, hsv)
                // Favour colourful, mid-bright pixels; ignore near-black/near-white.
                if (hsv[2] < 0.12f || (hsv[1] < 0.08f && hsv[2] > 0.92f)) continue
                val w = (1 + (hsv[1] * 10)).toLong()
                r += Color.red(p) * w; g += Color.green(p) * w; b += Color.blue(p) * w; weightSum += w
            }
            if (weightSum == 0L) return fallback
            val avg = Color.rgb((r / weightSum).toInt(), (g / weightSum).toInt(), (b / weightSum).toInt())
            Color.colorToHSV(avg, hsv)
            hsv[1] = (hsv[1] * 1.15f).coerceAtMost(0.85f)
            hsv[2] = hsv[2].coerceIn(0.28f, 0.52f)
            Color.HSVToColor(hsv)
        } catch (e: Exception) {
            fallback
        }
    }
}
