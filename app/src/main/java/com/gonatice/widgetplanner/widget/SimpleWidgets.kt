package com.gonatice.widgetplanner.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.gonatice.widgetplanner.R
import com.gonatice.widgetplanner.Launch
import com.gonatice.widgetplanner.SearchActivity
import com.gonatice.widgetplanner.ShortcutActivity
import com.gonatice.widgetplanner.data.AppIcons
import com.gonatice.widgetplanner.data.LookPainter
import com.gonatice.widgetplanner.data.Prefs
import com.gonatice.widgetplanner.data.WidgetLook

/**
 * Search pill with a Google / Claude switch on the right. The switch is remembered per widget;
 * tapping the bar opens a search box for whichever one is selected.
 */
class SearchWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { update(context, it, manager) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle?) {
        update(context, id, manager)
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        val e = Prefs.get(context).edit()
        ids.forEach { e.remove(modeKey(it)) }
        e.apply()
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_TOGGLE) {
            val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val next = if (mode(context, id) == SearchActivity.TARGET_CLAUDE) SearchActivity.TARGET_GOOGLE else SearchActivity.TARGET_CLAUDE
                Prefs.get(context).edit().putString(modeKey(id), next).apply()
                update(context, id, AppWidgetManager.getInstance(context))
            }
            return
        }
        super.onReceive(context, intent)
    }

    companion object {
        const val ACTION_TOGGLE = "com.gonatice.widgetplanner.search.TOGGLE"
        private fun modeKey(id: Int) = "search_mode_$id"

        fun mode(context: Context, id: Int): String =
            Prefs.get(context).getString(modeKey(id), SearchActivity.TARGET_GOOGLE) ?: SearchActivity.TARGET_GOOGLE

        fun updateAll(context: Context) {
            val m = AppWidgetManager.getInstance(context)
            WidgetRefresher.ids(context, SearchWidgetProvider::class.java).forEach { update(context, it, m) }
        }

        fun update(context: Context, id: Int, manager: AppWidgetManager) {
            val views = WidgetSizes.responsive(manager.getAppWidgetOptions(id), 250f, 50f) { build(context, id, it) }
            manager.updateAppWidget(id, views)
        }

        /**
         * Tapping the bar goes straight to the app (no in-between screen):
         * Google → the Google app's search box, else Google in the browser;
         * Claude → the Claude app, else claude.ai in the browser.
         */
        private fun openSearch(context: Context, id: Int, target: String): PendingIntent {
            val intent = (if (target == SearchActivity.TARGET_CLAUDE) Launch.claudeIntent(context) else Launch.googleIntent(context))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return PendingIntent.getActivity(context, 5000 + id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        private fun toggle(context: Context, id: Int): PendingIntent {
            val intent = Intent(context, SearchWidgetProvider::class.java)
                .setComponent(ComponentName(context, SearchWidgetProvider::class.java))
                .setAction(ACTION_TOGGLE)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            return PendingIntent.getBroadcast(context, 5500 + id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        private fun build(context: Context, id: Int, size: SizeF): RemoteViews {
            val v = RemoteViews(context.packageName, R.layout.widget_search)
            val claude = mode(context, id) == SearchActivity.TARGET_CLAUDE
            LookPainter.pill(v, R.id.search_bg, WidgetLook.global(context), 0xFF1C1F26.toInt())

            val googleIcon = AppIcons.google(context)
            val claudeIcon = AppIcons.bitmap(context, AppIcons.CLAUDE)

            // Left icon follows the selected engine (real app icon when installed).
            val leftIcon = if (claude) claudeIcon else googleIcon
            if (leftIcon != null) v.setImageViewBitmap(R.id.search_icon, leftIcon)
            else v.setImageViewResource(R.id.search_icon, if (claude) R.drawable.ic_spark else R.drawable.ic_search)
            v.setTextViewText(R.id.search_label, context.getString(if (claude) R.string.ask_claude else R.string.search_google))
            v.setViewVisibility(R.id.search_label, if (size.width >= 180f) View.VISIBLE else View.GONE)

            // Switch: both app icons; the selected one sits on a white thumb, the other is dimmed.
            if (googleIcon != null) v.setImageViewBitmap(R.id.search_opt_google, googleIcon)
            if (claudeIcon != null) v.setImageViewBitmap(R.id.search_opt_claude, claudeIcon)
            v.setInt(R.id.search_opt_google, "setBackgroundResource", if (claude) 0 else R.drawable.switch_thumb)
            v.setInt(R.id.search_opt_claude, "setBackgroundResource", if (claude) R.drawable.switch_thumb else 0)
            v.setInt(R.id.search_opt_google, "setImageAlpha", if (claude) 140 else 255)
            v.setInt(R.id.search_opt_claude, "setImageAlpha", if (claude) 255 else 140)
            // Very narrow: keep just the selected engine in the switch.
            val tiny = size.width < 150f
            v.setViewVisibility(R.id.search_opt_google, if (tiny && claude) View.GONE else View.VISIBLE)
            v.setViewVisibility(R.id.search_opt_claude, if (tiny && !claude) View.GONE else View.VISIBLE)

            v.setOnClickPendingIntent(
                R.id.search_bar,
                openSearch(context, id, if (claude) SearchActivity.TARGET_CLAUDE else SearchActivity.TARGET_GOOGLE),
            )
            v.setOnClickPendingIntent(R.id.search_toggle, toggle(context, id))
            return v
        }
    }
}
