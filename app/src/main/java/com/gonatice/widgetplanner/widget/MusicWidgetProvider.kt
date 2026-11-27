package com.gonatice.widgetplanner.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.gonatice.widgetplanner.R
import com.gonatice.widgetplanner.ShortcutActivity
import com.gonatice.widgetplanner.data.AppIcons
import com.gonatice.widgetplanner.data.ArtColors
import com.gonatice.widgetplanner.data.ColorUtil
import com.gonatice.widgetplanner.data.LookPainter
import com.gonatice.widgetplanner.data.WidgetLook
import com.gonatice.widgetplanner.music.MusicActionReceiver
import com.gonatice.widgetplanner.music.MusicBackground
import com.gonatice.widgetplanner.music.MusicControl
import com.gonatice.widgetplanner.music.MusicSettings
import com.gonatice.widgetplanner.music.MusicSource
import com.gonatice.widgetplanner.music.NowPlaying

/**
 * Music card in the style of the system music widget: flat card tinted from the album art,
 * rounded art, title/artist, big prev / play / next, and the current player's real app icon
 * top-right. Tapping that icon switches Spotify <-> YouTube Music.
 * Sizes: compact one-row (height < 100dp), regular, and large (bigger art on Android 12+).
 */
class MusicWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { update(context, it, manager) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle?) {
        update(context, id, manager)
    }

    companion object {
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = WidgetRefresher.ids(context, MusicWidgetProvider::class.java)
            if (ids.isEmpty()) return
            val settings = MusicSettings.load(context)
            val np = MusicControl.current(context)
            ids.forEach { update(context, it, manager, settings, np) }
        }

        fun update(
            context: Context,
            id: Int,
            manager: AppWidgetManager = AppWidgetManager.getInstance(context),
            settings: MusicSettings = MusicSettings.load(context),
            np: NowPlaying? = MusicControl.current(context),
        ) {
            val views = WidgetSizes.responsive(manager.getAppWidgetOptions(id), 300f, 150f) { build(context, settings, np, it) }
            manager.updateAppWidget(id, views)
        }

        private fun broadcast(context: Context, action: String, code: Int): PendingIntent =
            PendingIntent.getBroadcast(
                context, code,
                Intent(context, MusicActionReceiver::class.java).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        private fun build(context: Context, s: MusicSettings, np: NowPlaying?, size: SizeF): RemoteViews {
            val compact = size.height < 100f
            val v = RemoteViews(context.packageName, if (compact) R.layout.widget_music_compact else R.layout.widget_music)
            val access = MusicControl.hasAccess(context)
            val openPkg = MusicControl.fallbackPackage(context, s, np)
            val openApp = WidgetIntents.shortcut(context, ShortcutActivity.ACTION_OPEN_APP, 3100, openPkg)

            // ---- Card background
            val cardColor: Int = when (s.background) {
                MusicBackground.ART -> {
                    val c = ArtColors.muted(np?.art, ColorUtil.opaque(s.bgColor))
                    v.setImageViewResource(R.id.music_bg, R.drawable.music_bg)
                    v.setInt(R.id.music_bg, "setColorFilter", c)
                    v.setInt(R.id.music_bg, "setImageAlpha", (s.bgAlpha * 255).toInt())
                    c
                }
                MusicBackground.GLASS -> { LookPainter.card(v, R.id.music_bg, WidgetLook.GLASS, s.bgColor, s.bgAlpha); 0xFF3A4A6B.toInt() }
                MusicBackground.SMOKED -> { LookPainter.card(v, R.id.music_bg, WidgetLook.SMOKED, s.bgColor, s.bgAlpha); 0xFF1C1F26.toInt() }
                MusicBackground.SOLID -> { LookPainter.card(v, R.id.music_bg, WidgetLook.SOLID, s.bgColor, s.bgAlpha); ColorUtil.opaque(s.bgColor) }
            }
            v.setTextColor(R.id.music_title, ColorUtil.withAlpha(s.textColor, 0.95f))
            v.setTextColor(R.id.music_artist, ColorUtil.withAlpha(s.textColor, 0.7f))

            // ---- Text
            val (title, artist) = when {
                !access -> "Allow music access" to "Tap to set up"
                np == null -> context.getString(R.string.nothing_playing) to "Tap ▶ to open ${sourceName(s)}"
                else -> (np.title ?: "Unknown title") to (np.artist ?: np.appLabel)
            }
            v.setTextViewText(R.id.music_title, title)
            v.setTextViewText(R.id.music_artist, artist)
            v.setOnClickPendingIntent(R.id.music_root, if (!access) WidgetIntents.openApp(context, "music", 3000) else openApp)
            if (!compact) {
                val titleSp = when {
                    size.width >= 420f -> 22f
                    size.width < 260f -> 16f
                    else -> 19f
                }
                v.setTextViewTextSize(R.id.music_title, TypedValue.COMPLEX_UNIT_SP, titleSp)
            }

            // ---- Album art (hidden when off or too narrow); scales with the widget.
            val showArt = s.showArt && size.width >= (if (compact) 200f else 230f)
            v.setViewVisibility(R.id.music_art, if (showArt) View.VISIBLE else View.GONE)
            if (showArt) {
                if (np?.art != null) v.setImageViewBitmap(R.id.music_art, np.art)
                else {
                    v.setImageViewResource(R.id.music_art, R.drawable.ic_music)
                    v.setInt(R.id.music_art, "setColorFilter", ColorUtil.withAlpha(s.textColor, 0.8f))
                }
                if (!compact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val art = (size.height - 32f).coerceIn(64f, 220f).coerceAtMost(size.width * 0.4f)
                    v.setViewLayoutWidth(R.id.music_art, art, TypedValue.COMPLEX_UNIT_DIP)
                    v.setViewLayoutHeight(R.id.music_art, art, TypedValue.COMPLEX_UNIT_DIP)
                }
            }

            // ---- Source icon = switch (real Spotify / YT Music icon)
            val showSwitch = s.showSwitch && size.width >= 200f
            v.setViewVisibility(R.id.music_source, if (showSwitch) View.VISIBLE else View.GONE)
            if (showSwitch) {
                val icon = AppIcons.bitmap(context, MusicControl.sourcePackage(s, np))
                if (icon != null) v.setImageViewBitmap(R.id.music_source, icon)
                else {
                    v.setImageViewResource(R.id.music_source, R.drawable.ic_music)
                    v.setInt(R.id.music_source, "setColorFilter", s.textColor)
                }
                v.setOnClickPendingIntent(R.id.music_source, broadcast(context, MusicControl.ACTION_TOGGLE_SOURCE, 3210))
            }

            // ---- Controls: light-grey icons, light round play button with the card colour inside.
            val hasControls = access && np != null
            v.setViewVisibility(R.id.music_prev, if (s.showPrev && size.width >= 160f) View.VISIBLE else View.GONE)
            v.setViewVisibility(R.id.music_next, if (s.showNext && size.width >= 160f) View.VISIBLE else View.GONE)
            v.setViewVisibility(R.id.music_play, if (s.showPlay) View.VISIBLE else View.GONE)
            listOf(
                R.id.music_prev to (hasControls && np!!.canPrev),
                R.id.music_next to (hasControls && np!!.canNext),
            ).forEach { (id, enabled) ->
                v.setInt(id, "setColorFilter", ColorUtil.opaque(s.buttonColor))
                v.setInt(id, "setImageAlpha", if (enabled) 255 else 110)
            }
            v.setInt(R.id.music_play_bg, "setColorFilter", ColorUtil.opaque(s.buttonColor))
            val playIconColor = if (ColorUtil.isLight(s.buttonColor)) {
                val c = ColorUtil.opaque(cardColor)
                if (ColorUtil.isLight(c)) 0xFF1F1F1F.toInt() else c
            } else {
                0xFFFFFFFF.toInt()
            }
            v.setInt(R.id.music_play_icon, "setColorFilter", playIconColor)
            v.setImageViewResource(R.id.music_play_icon, if (np?.isPlaying == true) R.drawable.ic_pause else R.drawable.ic_play)

            if (hasControls) {
                if (np!!.canPrev) v.setOnClickPendingIntent(R.id.music_prev, broadcast(context, MusicControl.ACTION_PREV, 3201))
                if (np.canNext) v.setOnClickPendingIntent(R.id.music_next, broadcast(context, MusicControl.ACTION_NEXT, 3203))
                v.setOnClickPendingIntent(
                    R.id.music_play,
                    if (np.canPlayPause) broadcast(context, MusicControl.ACTION_PLAY_PAUSE, 3202) else openApp,
                )
            } else {
                // Nothing to control: ▶ opens the selected app so you can start music.
                v.setOnClickPendingIntent(R.id.music_play, openApp)
            }
            return v
        }

        private fun sourceName(s: MusicSettings): String = when (s.source) {
            MusicSource.YT_MUSIC -> "YouTube Music"
            MusicSource.SPOTIFY -> "Spotify"
            MusicSource.ANY -> "your music app"
        }
    }
}
