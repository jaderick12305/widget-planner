package com.gonatice.widgetplanner.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import androidx.core.os.BundleCompat
import com.gonatice.widgetplanner.MainActivity
import com.gonatice.widgetplanner.ShortcutActivity
import com.gonatice.widgetplanner.data.ClockStore

/** The widgets this app ships, with the provider class used for pinning and refreshes. */
enum class WidgetKind(val title: String, val provider: Class<out AppWidgetProvider>) {
    CLOCK("Clock", ClockWidgetProvider::class.java),
    PLANNER("Today's plan", PlannerWidgetProvider::class.java),
    MUSIC("Music", MusicWidgetProvider::class.java),
    GMAIL("Gmail shortcuts", GmailWidgetProvider::class.java),
    WEATHER("Weather", WeatherWidgetProvider::class.java),
    SEARCH("Google + Claude search", SearchWidgetProvider::class.java),
}

object WidgetSizes {
    /**
     * Sizes (dp) the launcher may show this widget at.
     * Android 12+: OPTION_APPWIDGET_SIZES when the launcher provides it.
     * Otherwise: portrait = (minWidth x maxHeight), landscape = (maxWidth x minHeight),
     * as described in the Android "flexible widget layouts" guide.
     */
    fun sizes(options: Bundle?, fallbackW: Float, fallbackH: Float): List<SizeF> {
        if (options != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val list = BundleCompat.getParcelableArrayList(
                options, AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java
            )
            if (!list.isNullOrEmpty()) return list.distinct().take(8)
        }
        val minW = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
        val maxW = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0) ?: 0
        val minH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) ?: 0
        val maxH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0
        if (minW <= 0 || minH <= 0) return listOf(SizeF(fallbackW, fallbackH))
        val portrait = SizeF(minW.toFloat(), maxOf(minH, maxH).toFloat())
        val landscape = SizeF(maxOf(minW, maxW).toFloat(), minH.toFloat())
        return listOf(portrait, landscape).distinct()
    }

    /** Builds one RemoteViews per size and lets the launcher pick the best match. */
    fun responsive(
        options: Bundle?,
        fallbackW: Float,
        fallbackH: Float,
        build: (SizeF) -> RemoteViews,
    ): RemoteViews {
        val sizes = sizes(options, fallbackW, fallbackH)
        return when {
            sizes.size == 1 -> build(sizes[0])
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> RemoteViews(sizes.associateWith(build))
            else -> {
                // Pre-12: landscape/portrait pair. sizes[0] is portrait, sizes[1] landscape.
                RemoteViews(build(sizes[1]), build(sizes[0]))
            }
        }
    }
}

object WidgetIntents {
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    /** Opens the app on a given screen. */
    fun openApp(context: Context, route: String, requestCode: Int, extra: Int = -1): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setAction("open_$route")
            .putExtra(MainActivity.EXTRA_ROUTE, route)
            .putExtra(MainActivity.EXTRA_ARG, extra)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, requestCode, intent, FLAGS)
    }

    /** Hands off to another app (Gmail, music, Google, Claude) via the invisible ShortcutActivity. */
    fun shortcut(context: Context, action: String, requestCode: Int, pkg: String? = null): PendingIntent {
        val intent = Intent(context, ShortcutActivity::class.java)
            .setAction(action)
            .putExtra(ShortcutActivity.EXTRA_PACKAGE, pkg)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(context, requestCode, intent, FLAGS)
    }
}

object WidgetPinning {
    const val EXTRA_KIND = "pin_kind"

    fun isSupported(context: Context): Boolean =
        AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported

    /**
     * Asks the launcher to place a widget. Returns false when the launcher doesn't support
     * pin requests; the user then adds it from the launcher's widget picker instead.
     * The success callback must be mutable so the launcher can add EXTRA_APPWIDGET_ID.
     */
    fun requestPin(context: Context, kind: WidgetKind): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) return false
        val callback = Intent(context, PinResultReceiver::class.java).putExtra(EXTRA_KIND, kind.name)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
        val pi = PendingIntent.getBroadcast(context, kind.ordinal + 900, callback, flags)
        return manager.requestPinAppWidget(ComponentName(context, kind.provider), null, pi)
    }

    fun placedIds(context: Context, kind: WidgetKind): IntArray =
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, kind.provider))
}

/** Receives the launcher's "widget placed" callback for in-app pin requests. */
class PinResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        when (intent.getStringExtra(WidgetPinning.EXTRA_KIND)) {
            WidgetKind.CLOCK.name -> {
                // Use the design from the in-app editor unless the config screen already saved one.
                if (!ClockStore.has(context, id)) {
                    ClockStore.pending(context)?.let { ClockStore.save(context, id, it) }
                }
                ClockWidgetProvider.update(context, id)
            }
            else -> WidgetRefresher.refreshAll(context)
        }
    }
}

object WidgetRefresher {
    fun refreshAll(context: Context) {
        ClockWidgetProvider.updateAll(context)
        PlannerWidgetProvider.updateAll(context)
        MusicWidgetProvider.updateAll(context)
        GmailWidgetProvider.updateAll(context)
        WeatherWidgetProvider.updateAll(context)
        SearchWidgetProvider.updateAll(context)
    }

    fun ids(context: Context, cls: Class<*>): IntArray =
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, cls))
}
