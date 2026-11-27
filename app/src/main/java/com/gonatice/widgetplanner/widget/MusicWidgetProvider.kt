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
 * Spotify-style player. Regular layout (2+ rows): big art, NOW PLAYING + Spotify/YT Music
 * switch, title, artist, controls. Compact layout (1 row): art, title, controls.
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
            val views = WidgetSizes.responsive(manager.getAppWidgetOptions(id), 250f, 110f) { build(context, settings, np, it) }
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

            // Background
            when (s.background) {
                MusicBackground.ART -> {
                    v.setImageViewResource(R.id.music_bg, R.drawable.music_bg)
                    v.setInt(R.id.music_bg, "setColorFilter", ArtColors.dominant(np?.art, ColorUtil.opaque(s.bgColor)))
                    v.setViewVisibility(R.id.music_shade, View.VISIBLE)
                }
                MusicBackground.GLASS -> {
                    LookPainter.card(v, R.id.music_bg, WidgetLook.GLASS, s.bgColor, s.bgAlpha)
                    v.setViewVisibility(R.id.music_shade, View.GONE)
                }
                MusicBackground.SMOKED -> {
                    LookPainter.card(v, R.id.music_bg, WidgetLook.SMOKED, s.bgColor, s.bgAlpha)
                    v.setViewVisibility(R.id.music_shade, View.GONE)
                }
                MusicBackground.SOLID -> {
                    LookPainter.card(v, R.id.music_bg, WidgetLook.SOLID, s.bgColor, s.bgAlpha)
                    v.setViewVisibility(R.id.music_shade, View.VISIBLE)
                }
            }
            v.setTextColor(R.id.music_title, s.textColor)
            v.setTextColor(R.id.music_artist, ColorUtil.withAlpha(s.textColor, 0.72f))

            // Text
            val title: String
            val artist: String
            when {
                !access -> { title = "Allow music access"; artist = "Tap to set up" }
                np == null -> { title = context.getString(R.string.nothing_playing); artist = "Tap ▶ to open ${sourceName(s, null)}" }
                else -> { title = np.title ?: "Unknown title"; artist = np.artist ?: np.appLabel }
            }
            v.setTextViewText(R.id.music_title, title)
            v.setTextViewText(R.id.music_artist, artist)
            v.setOnClickPendingIntent(
                R.id.music_root,
                if (!access) WidgetIntents.openApp(context, "music", 3000) else openApp,
            )

            // Album art
            val showArt = s.showArt && size.width >= 180f
            v.setViewVisibility(R.id.music_art, if (showArt) View.VISIBLE else View.GONE)
            if (showArt) {
                if (np?.art != null) v.setImageViewBitmap(R.id.music_art, np.art)
                else {
                    v.setImageViewResource(R.id.music_art, R.drawable.ic_music)
                    v.setInt(R.id.music_art, "setColorFilter", ColorUtil.withAlpha(s.textColor, 0.8f))
                }
                if (!compact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val art = (size.height - 28f).coerceIn(56f, 180f).coerceAtMost(size.width * 0.42f)
                    v.setViewLayoutWidth(R.id.music_art, art, TypedValue.COMPLEX_UNIT_DIP)
                    v.setViewLayoutHeight(R.id.music_art, art, TypedValue.COMPLEX_UNIT_DIP)
                }
            }

            // Spotify / YT Music switch (regular layout only)
            if (!compact) {
                val label = if (np != null) "NOW PLAYING" else sourceName(s, null).uppercase()
                v.setTextViewText(R.id.music_source, label)
                v.setTextColor(R.id.music_source, ColorUtil.withAlpha(s.textColor, 0.7f))
                val showSwitch = size.width >= 250f
                v.setViewVisibility(R.id.music_switch, if (showSwitch) View.VISIBLE else View.GONE)
                val ytSelected = when (s.source) {
                    MusicSource.YT_MUSIC -> true
                    MusicSource.SPOTIFY -> false
                    MusicSource.ANY -> np?.packageName == MusicSource.YT_MUSIC.packageName
                }
                v.setInt(R.id.music_opt_spotify, "setBackgroundResource", if (ytSelected) 0 else R.drawable.chip_on)
                v.setInt(R.id.music_opt_yt, "setBackgroundResource", if (ytSelected) R.drawable.chip_on else 0)
                v.setTextColor(R.id.music_opt_spotify, if (ytSelected) 0xE6FFFFFF.toInt() else 0xFF121212.toInt())
                v.setTextColor(R.id.music_opt_yt, if (ytSelected) 0xFF121212.toInt() else 0xE6FFFFFF.toInt())
                v.setOnClickPendingIntent(R.id.music_switch, broadcast(context, MusicControl.ACTION_TOGGLE_SOURCE, 3210))

                v.setViewVisibility(R.id.music_open, if (s.showOpen) View.VISIBLE else View.GONE)
                v.setInt(R.id.music_open, "setColorFilter", ColorUtil.withAlpha(s.textColor, 0.8f))
                v.setOnClickPendingIntent(R.id.music_open, openApp)
            }

            // Controls
            val hasControls = access && np != null
            v.setViewVisibility(R.id.music_controls, if (s.showPrev || s.showPlay || s.showNext || (!compact && s.showOpen)) View.VISIBLE else View.GONE)
            v.setViewVisibility(R.id.music_prev, if (s.showPrev) View.VISIBLE else View.GONE)
            v.setViewVisibility(R.id.music_next, if (s.showNext) View.VISIBLE else View.GONE)
            v.setViewVisibility(R.id.music_play, if (s.showPlay) View.VISIBLE else View.GONE)
            listOf(
                R.id.music_prev to (hasControls && np!!.canPrev),
                R.id.music_next to (hasControls && np!!.canNext),
            ).forEach { (id, enabled) ->
                v.setInt(id, "setColorFilter", s.textColor)
                v.setInt(id, "setImageAlpha", if (enabled) 255 else 90)
            }
            v.setInt(R.id.music_play_bg, "setColorFilter", ColorUtil.opaque(s.buttonColor))
            v.setInt(R.id.music_play_icon, "setColorFilter", ColorUtil.onColor(s.buttonColor))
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

        private fun sourceName(s: MusicSettings, np: NowPlaying?): String = when {
            np != null -> np.appLabel
            s.source == MusicSource.YT_MUSIC -> "YouTube Music"
            s.source == MusicSource.SPOTIFY -> "Spotify"
            else -> "your music app"
        }
    }
}
