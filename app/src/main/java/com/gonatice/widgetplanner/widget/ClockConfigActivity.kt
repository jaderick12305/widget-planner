package com.gonatice.widgetplanner.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.gonatice.widgetplanner.data.ClockSettings
import com.gonatice.widgetplanner.data.ClockStore
import com.gonatice.widgetplanner.ui.ClockEditorScreen
import com.gonatice.widgetplanner.ui.theme.WidgetPlannerTheme

/**
 * Launcher-started configuration screen for a clock widget. Follows the documented contract:
 * RESULT_CANCELED up front, save settings, update the widget ourselves, then RESULT_OK.
 */
class ClockConfigActivity : ComponentActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val initial = when {
            ClockStore.has(this, appWidgetId) -> ClockStore.load(this, appWidgetId)
            else -> ClockStore.pending(this) ?: ClockSettings()
        }

        enableEdgeToEdge()
        setContent {
            WidgetPlannerTheme {
                var json by rememberSaveable { mutableStateOf(initial.toJson()) }
                val settings = ClockSettings.fromJson(json) ?: ClockSettings()
                ClockEditorScreen(
                    title = "Clock widget #$appWidgetId",
                    settings = settings,
                    onChange = { json = it.toJson() },
                    primaryLabel = "Save clock",
                    onPrimary = { save(settings) },
                    onBack = { finish() },
                )
            }
        }
    }

    private fun save(settings: ClockSettings) {
        ClockStore.save(this, appWidgetId, settings)
        ClockWidgetProvider.update(this, appWidgetId)
        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        finish()
    }
}
