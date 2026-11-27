package com.gonatice.widgetplanner.data

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap

/**
 * Real app icons (Google, Claude, Spotify, YouTube Music) read from the apps installed on the
 * device, so widgets show the genuine logos in whatever icon shape the launcher uses.
 * Returns null when the app isn't installed; callers fall back to a plain icon.
 */
object AppIcons {
    const val GOOGLE = "com.google.android.googlequicksearchbox"
    const val CHROME = "com.android.chrome"
    const val CLAUDE = "com.anthropic.claude"
    const val SPOTIFY = "com.spotify.music"
    const val YT_MUSIC = "com.google.android.apps.youtube.music"

    private val cache = HashMap<String, Bitmap?>()

    fun bitmap(context: Context, pkg: String, sizePx: Int = 96): Bitmap? = synchronized(cache) {
        cache.getOrPut("$pkg@$sizePx") {
            try {
                context.packageManager.getApplicationIcon(pkg).toBitmap(sizePx, sizePx)
            } catch (e: PackageManager.NameNotFoundException) {
                null
            } catch (e: Exception) {
                null
            }
        }
    }

    /** Google app icon, or Chrome's if the Google app is missing. */
    fun google(context: Context): Bitmap? = bitmap(context, GOOGLE) ?: bitmap(context, CHROME)

    fun clear() = synchronized(cache) { cache.clear() }
}
