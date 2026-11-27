package com.gonatice.widgetplanner.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.gonatice.widgetplanner.R
import com.gonatice.widgetplanner.ShortcutActivity
import com.gonatice.widgetplanner.data.ColorUtil
import com.gonatice.widgetplanner.music.MusicActionReceiver
import com.gonatice.widgetplanner.music.MusicControl
import com.gonatice.widgetplanner.music.MusicSettings
import com.gonatice.widgetplanner.music.NowPlaying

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
            val v = RemoteViews(context.packageName, R.layout.widget_music)
            val access = MusicControl.hasAccess(context)
            val openPkg = MusicControl.fallbackPackage(context, s, np)
            val openApp = WidgetIntents.shortcut(context, ShortcutActivity.ACTION_OPEN_APP, 3100, openPkg)

            v.setInt(R.id.music_bg, "setColorFilter", ColorUtil.opaque(s.bgColor))
            v.setInt(R.id.music_bg, "setImageAlpha", (s.bgAlpha * 255).toInt())
            v.setTextColor(R.id.music_title, s.textColor)
            v.setTextColor(R.id.music_artist, ColorUtil.withAlpha(s.textColor, 0.75f))
            v.setTextColor(R.id.music_source, ColorUtil.withAlpha(s.textColor, 0.6f))

            // Text
            when {
                !access -> {
                    v.setTextViewText(R.id.music_source, "Widget Planner")
                    v.setTextViewText(R.id.music_title, "Allow music access")
                    v.setTextViewText(R.id.music_artist, "Tap to set up, or use the open button")
                    v.setOnClickPendingIntent(R.id.music_root, WidgetIntents.openApp(context, "music", 3000))
                }
                np == null -> {
                    v.setTextViewText(R.id.music_source, s.source.label)
                    v.setTextViewText(R.id.music_title, context.getString(R.string.nothing_playing))
                    v.setTextViewText(R.id.music_artist, "Tap to open the music app")
                    v.setOnClickPendingIntent(R.id.music_root, openApp)
                }
                else -> {
                    v.setTextViewText(R.id.music_source, np.appLabel)
                    v.setTextViewText(R.id.music_title, np.title ?: "Unknown title")
                    v.setTextViewText(R.id.music_artist, np.artist ?: "")
                    v.setOnClickPendingIntent(R.id.music_root, openApp)
                }
            }

            // Album art: hidden when disabled, unavailable, or the widget is narrow.
            val showArt = s.showArt && size.width >= 200f && size.height >= 70f
            v.setViewVisibility(R.id.music_art, if (showArt) View.VISIBLE else View.GONE)
            if (showArt) {
                if (np?.art != null) v.setImageViewBitmap(R.id.music_art, np.art)
                else {
                    v.setImageViewResource(R.id.music_art, R.drawable.ic_music)
                    v.setInt(R.id.music_art, "setColorFilter", s.textColor)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val art = (size.height - 24f).coerceIn(40f, 140f)
                    v.setViewLayoutWidth(R.id.music_art, art, TypedValue.COMPLEX_UNIT_DIP)
                    v.setViewLayoutHeight(R.id.music_art, art, TypedValue.COMPLEX_UNIT_DIP)
                }
            }

            // Controls
            val hasControls = access && np != null
            val buttons = listOf(
                Triple(R.id.music_prev, s.showPrev, hasControls && np!!.canPrev),
                Triple(R.id.music_play, s.showPlay, true),
                Triple(R.id.music_next, s.showNext, hasControls && np!!.canNext),
                Triple(R.id.music_open, s.showOpen, true),
            )
            val anyVisible = buttons.any { it.second } && size.height >= 90f
            v.setViewVisibility(R.id.music_controls, if (anyVisible) View.VISIBLE else View.GONE)
            buttons.forEach { (id, visible, enabled) ->
                v.setViewVisibility(id, if (visible) View.VISIBLE else View.GONE)
                v.setInt(id, "setColorFilter", ColorUtil.onColor(s.buttonColor))
                v.setInt(id, "setImageAlpha", if (enabled) 255 else 90)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    v.setColorStateList(id, "setBackgroundTintList", ColorStateList.valueOf(s.buttonColor))
                }
            }
            v.setImageViewResource(R.id.music_play, if (np?.isPlaying == true) R.drawable.ic_pause else R.drawable.ic_play)

            if (hasControls) {
                if (np!!.canPrev) v.setOnClickPendingIntent(R.id.music_prev, broadcast(context, MusicControl.ACTION_PREV, 3201))
                if (np.canNext) v.setOnClickPendingIntent(R.id.music_next, broadcast(context, MusicControl.ACTION_NEXT, 3203))
                v.setOnClickPendingIntent(
                    R.id.music_play,
                    if (np.canPlayPause) broadcast(context, MusicControl.ACTION_PLAY_PAUSE, 3202) else openApp,
                )
            } else {
                // No session to control: play opens the selected app so the user can start music.
                v.setOnClickPendingIntent(R.id.music_play, openApp)
            }
            v.setOnClickPendingIntent(R.id.music_open, openApp)
            return v
        }
    }
}
