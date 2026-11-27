package com.gonatice.widgetplanner.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gonatice.widgetplanner.data.Prefs
import com.gonatice.widgetplanner.data.WeatherRepository
import kotlinx.coroutines.launch

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("dashboard", "Dashboard", Icons.Filled.Home),
    Tab("planner", "Planner", Icons.Filled.DateRange),
    Tab("widgets", "Widgets", Icons.Filled.Settings),
)

/**
 * Top-level navigation. The current route is saved with rememberSaveable, so rotating the
 * Y700 keeps you on the same screen; planner edits live in PlannerViewModel.
 * Wide windows (≥ 600dp, e.g. the Y700 in either orientation) get a navigation rail;
 * phones get a bottom bar.
 */
@Composable
fun AppRoot(deepLink: Pair<String, Int>?, onDeepLinkHandled: () -> Unit) {
    var route by rememberSaveable { mutableStateOf("dashboard") }
    val plannerVm: PlannerViewModel = viewModel()

    // First launch: ask once for approximate location so weather can follow you.
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val locationAsk = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { _ ->
        scope.launch { WeatherRepository.refresh(context) }
    }
    LaunchedEffect(Unit) {
        val prefs = Prefs.get(context)
        if (!prefs.getBoolean("asked_location", false) && WeatherRepository.settings(context).useDeviceLocation &&
            !WeatherRepository.hasLocationPermission(context)
        ) {
            prefs.edit().putBoolean("asked_location", true).apply()
            locationAsk.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }

    LaunchedEffect(deepLink) {
        val link = deepLink ?: return@LaunchedEffect
        route = when (link.first) {
            "planner" -> "planner"
            "clock" -> if (link.second > 0) "clock/${link.second}" else "widget/CLOCK"
            "music" -> "widget/MUSIC"
            "weather" -> "widget/WEATHER"
            else -> "dashboard"
        }
        onDeepLinkHandled()
    }

    val topLevel = route.substringBefore('/')
    BackHandler(enabled = route.contains('/')) {
        route = when {
            route.startsWith("clock/") -> "widget/CLOCK"
            route.startsWith("planner/") -> "planner"
            else -> "widgets"
        }
    }
    BackHandler(enabled = !route.contains('/') && route != "dashboard") { route = "dashboard" }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxWidth < 600.dp
        val navigate: (String) -> Unit = { route = it }
        val selectedTab = when (topLevel) {
            "planner" -> "planner"
            "widget", "widgets", "clock" -> "widgets"
            else -> "dashboard"
        }
        val content: @Composable (Modifier) -> Unit = { mod ->
            Box(mod) {
                when {
                    route == "dashboard" -> DashboardScreen(twoColumns = !compact, navigate = navigate)
                    route == "planner" -> PlannerScreen(plannerVm, compact, onImport = { route = "planner/import" })
                    route == "planner/import" -> ImportScreen(onBack = { route = "planner" }, onDone = { route = "planner" })
                    route == "widgets" -> WidgetsScreen(twoColumns = !compact, navigate = navigate)
                    route.startsWith("widget/") -> WidgetDetailScreen(route.substringAfter('/'), navigate)
                    route.startsWith("clock/") -> ClockEditRoute(route.substringAfter('/'), navigate)
                }
            }
        }

        if (compact) {
            Scaffold(
                bottomBar = {
                    NavigationBar {
                        tabs.forEach { t ->
                            NavigationBarItem(
                                selected = selectedTab == t.route,
                                onClick = { route = t.route },
                                icon = { Icon(t.icon, contentDescription = null) },
                                label = { Text(t.label) },
                            )
                        }
                    }
                },
            ) { padding ->
                content(Modifier.fillMaxSize().padding(padding))
            }
        } else {
            Surface(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                    NavigationRail {
                        tabs.forEach { t ->
                            NavigationRailItem(
                                selected = selectedTab == t.route,
                                onClick = { route = t.route },
                                icon = { Icon(t.icon, contentDescription = null) },
                                label = { Text(t.label) },
                            )
                        }
                    }
                    content(Modifier.weight(1f).fillMaxSize())
                }
            }
        }
    }
}
