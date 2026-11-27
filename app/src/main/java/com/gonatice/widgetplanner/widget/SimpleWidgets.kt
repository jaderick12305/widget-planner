package com.gonatice.widgetplanner.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.gonatice.widgetplanner.R
import com.gonatice.widgetplanner.SearchActivity
import com.gonatice.widgetplanner.ShortcutActivity
import android.app.PendingIntent
import android.content.Intent

/**
 * Gmail shortcuts. Works without any Google sign-in inside this app: the buttons simply
 * open Gmail (or a fallback) via ShortcutActivity, which decides at tap time what's installed.
 */
class GmailWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { update(context, it, manager) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle?) {
        update(context, id, manager)
    }

    companion object {
        fun updateAll(context: Context) {
            val m = AppWidgetManager.getInstance(context)
            WidgetRefresher.ids(context, GmailWidgetProvider::class.java).forEach { update(context, it, m) }
        }

        fun update(context: Context, id: Int, manager: AppWidgetManager) {
            val views = WidgetSizes.responsive(manager.getAppWidgetOptions(id), 180f, 50f) { build(context, it) }
            manager.updateAppWidget(id, views)
        }

        private fun build(context: Context, size: SizeF): RemoteViews {
            val v = RemoteViews(context.packageName, R.layout.widget_gmail)
            // Narrow widget: icons only.
            val labels = if (size.width >= 200f) View.VISIBLE else View.GONE
            v.setViewVisibility(R.id.gmail_inbox_label, labels)
            v.setViewVisibility(R.id.gmail_compose_label, labels)
            v.setOnClickPendingIntent(R.id.gmail_inbox, WidgetIntents.shortcut(context, ShortcutActivity.ACTION_GMAIL_INBOX, 4001))
            v.setOnClickPendingIntent(R.id.gmail_compose, WidgetIntents.shortcut(context, ShortcutActivity.ACTION_GMAIL_COMPOSE, 4002))
            return v
        }
    }
}

/** Google + Claude search bar. Both buttons open a small search box; it can also open the apps directly. */
class SearchWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { update(context, it, manager) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle?) {
        update(context, id, manager)
    }

    companion object {
        fun updateAll(context: Context) {
            val m = AppWidgetManager.getInstance(context)
            WidgetRefresher.ids(context, SearchWidgetProvider::class.java).forEach { update(context, it, m) }
        }

        fun update(context: Context, id: Int, manager: AppWidgetManager) {
            val views = WidgetSizes.responsive(manager.getAppWidgetOptions(id), 250f, 50f) { build(context, it) }
            manager.updateAppWidget(id, views)
        }

        private fun open(context: Context, target: String, code: Int): PendingIntent {
            val intent = Intent(context, SearchActivity::class.java)
                .setAction("search_$target")
                .putExtra(SearchActivity.EXTRA_TARGET, target)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            return PendingIntent.getActivity(context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        private fun build(context: Context, size: SizeF): RemoteViews {
            val v = RemoteViews(context.packageName, R.layout.widget_search)
            v.setViewVisibility(R.id.search_claude_label, if (size.width >= 230f) View.VISIBLE else View.GONE)
            v.setOnClickPendingIntent(R.id.search_google, open(context, SearchActivity.TARGET_GOOGLE, 5001))
            v.setOnClickPendingIntent(R.id.search_claude, open(context, SearchActivity.TARGET_CLAUDE, 5002))
            return v
        }
    }
}
