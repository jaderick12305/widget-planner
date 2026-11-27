package com.gonatice.widgetplanner

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.lifecycleScope
import com.gonatice.widgetplanner.data.WeatherRepository
import com.gonatice.widgetplanner.music.MusicControl
import kotlinx.coroutines.launch
import com.gonatice.widgetplanner.ui.AppRoot
import com.gonatice.widgetplanner.ui.theme.WidgetPlannerTheme

class MainActivity : ComponentActivity() {

    /** Deep link from a widget tap: (route, argument). Consumed by AppRoot. */
    private val deepLink = mutableStateOf<Pair<String, Int>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Only honour the launch intent on a fresh start, not after rotation.
        if (savedInstanceState == null) handle(intent)
        setContent {
            WidgetPlannerTheme {
                AppRoot(deepLink = deepLink.value, onDeepLinkHandled = { deepLink.value = null })
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Opening the app is when Android lets us read the location without
        // "Allow all the time", so refresh weather here if it's getting old.
        val s = WeatherRepository.settings(this)
        if ((s.useDeviceLocation && WeatherRepository.hasLocationPermission(this)) || s.city != null) {
            lifecycleScope.launch { WeatherRepository.refreshIfStale(this@MainActivity) }
        }
        MusicControl.refresh(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        val route = intent?.getStringExtra(EXTRA_ROUTE) ?: return
        deepLink.value = route to intent.getIntExtra(EXTRA_ARG, -1)
    }

    companion object {
        const val EXTRA_ROUTE = "route"
        const val EXTRA_ARG = "arg"
    }
}
