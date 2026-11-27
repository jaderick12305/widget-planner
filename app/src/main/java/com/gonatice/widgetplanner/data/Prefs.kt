package com.gonatice.widgetplanner.data

import android.content.Context
import android.content.SharedPreferences

/** One small SharedPreferences file for settings that widgets read synchronously. */
object Prefs {
    private const val FILE = "widget_planner"

    fun get(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}

/** Colour helpers shared by Compose and RemoteViews code. */
object ColorUtil {
    fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255).toInt()
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    fun opaque(color: Int): Int = color or 0xFF000000.toInt()

    /** True when black text reads better than white on [color]. */
    fun isLight(color: Int): Boolean {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        return (0.299 * r + 0.587 * g + 0.114 * b) > 160
    }

    fun onColor(color: Int): Int = if (isLight(color)) 0xFF111111.toInt() else 0xFFFFFFFF.toInt()

    fun toHex(color: Int, withAlpha: Boolean = false): String =
        if (withAlpha) String.format("#%08X", color) else String.format("#%06X", color and 0xFFFFFF)

    /** Parses #RGB, #RRGGBB or #AARRGGBB; returns null when invalid. */
    fun parseHex(text: String): Int? {
        var s = text.trim().removePrefix("#")
        if (s.length == 3) s = s.map { "$it$it" }.joinToString("")
        return when (s.length) {
            6 -> s.toLongOrNull(16)?.let { (it or 0xFF000000L).toInt() }
            8 -> s.toLongOrNull(16)?.toInt()
            else -> null
        }
    }

    /** Swatches used by every colour picker in the app. */
    val palette: List<Int> = listOf(
        0xFF000000, 0xFF1C1F26, 0xFF37474F, 0xFF757575, 0xFFFFFFFF,
        0xFFE53935, 0xFFF4511E, 0xFFFB8C00, 0xFFFDD835, 0xFF7CB342,
        0xFF43A047, 0xFF00897B, 0xFF00ACC1, 0xFF1E88E5, 0xFF3949AB,
        0xFF5E35B1, 0xFF8E24AA, 0xFFD81B60, 0xFF6D4C41, 0xFF3D5AFE,
    ).map { it.toInt() }

    /** Softer swatches that suit large day-column backgrounds. */
    val pastel: List<Int> = listOf(
        0xFFE3F2FD, 0xFFBBDEFB, 0xFFE8F5E9, 0xFFC8E6C9, 0xFFF3E5F5,
        0xFFE1BEE7, 0xFFFFF3E0, 0xFFFFE0B2, 0xFFFFEBEE, 0xFFFFCDD2,
        0xFFE0F7FA, 0xFFFFFDE7, 0xFFECEFF1, 0xFF263238, 0xFF1A237E,
        0xFF1B5E20, 0xFF4A148C,
    ).map { it.toInt() }
}
