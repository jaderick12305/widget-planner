package com.gonatice.widgetplanner.ui

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gonatice.widgetplanner.data.City
import com.gonatice.widgetplanner.data.ClockSettings
import com.gonatice.widgetplanner.data.ClockStore
import com.gonatice.widgetplanner.data.ColorUtil
import com.gonatice.widgetplanner.data.PlannerRepository
import com.gonatice.widgetplanner.data.Schedule
import com.gonatice.widgetplanner.data.WeatherCodes
import com.gonatice.widgetplanner.data.WeatherRepository
import com.gonatice.widgetplanner.data.WeatherSettings
import com.gonatice.widgetplanner.music.MusicControl
import com.gonatice.widgetplanner.music.MusicSettings
import com.gonatice.widgetplanner.music.MusicSource
import com.gonatice.widgetplanner.ui.components.ColorPicker
import com.gonatice.widgetplanner.ui.components.LabeledSlider
import com.gonatice.widgetplanner.ui.components.SectionCard
import com.gonatice.widgetplanner.ui.components.SwitchRow
import com.gonatice.widgetplanner.ui.components.WallpaperBox
import com.gonatice.widgetplanner.widget.ClockWidgetProvider
import com.gonatice.widgetplanner.widget.MusicWidgetProvider
import com.gonatice.widgetplanner.widget.WidgetKind
import com.gonatice.widgetplanner.widget.WidgetPinning
import kotlinx.coroutines.launch

private fun blurb(kind: WidgetKind) = when (kind) {
    WidgetKind.CLOCK -> "Resizable clock. Each clock keeps its own font, colours and format."
    WidgetKind.PLANNER -> "The rest of today's events. Tap it to open the planner."
    WidgetKind.MUSIC -> "Song, artist, album art and controls for Spotify or YouTube Music."
    WidgetKind.GMAIL -> "Open Inbox and Compose Email. No sign-in needed in this app."
    WidgetKind.WEATHER -> "City, temperature, conditions and today's high/low."
    WidgetKind.SEARCH -> "Search Google or ask Claude from the home screen."
}

@Composable
fun WidgetsScreen(twoColumns: Boolean, navigate: (String) -> Unit) {
    var showHelp by rememberSaveable { mutableStateOf(false) }
    LazyVerticalGrid(
        columns = GridCells.Fixed(if (twoColumns) 2 else 1),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Text("Widgets", style = MaterialTheme.typography.headlineMedium)
                TextButton(onClick = { showHelp = true }) { Text("How to add widgets from the launcher") }
            }
        }
        WidgetKind.values().forEach { kind ->
            item {
                WidgetCard(kind, onCustomize = { navigate("widget/${kind.name}") }, onHelp = { showHelp = true })
            }
        }
    }
    if (showHelp) LauncherHelpDialog { showHelp = false }
}

@Composable
private fun WidgetCard(kind: WidgetKind, onCustomize: () -> Unit, onHelp: () -> Unit) {
    val context = LocalContext.current
    val placed = remember(kind) { WidgetPinning.placedIds(context, kind).size }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(kind.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (placed > 0) Text("$placed on home screen", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Text(blurb(kind), style = MaterialTheme.typography.bodyMedium)
            WallpaperBox(Modifier.fillMaxWidth().height(170.dp)) { WidgetPreview(kind) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onCustomize) { Text(if (kind == WidgetKind.GMAIL || kind == WidgetKind.SEARCH || kind == WidgetKind.PLANNER) "Details" else "Customize") }
                PinButton(kind, onHelp)
            }
        }
    }
}

/** Tries an in-app pin request; falls back to launcher instructions when unsupported. */
@Composable
fun PinButton(kind: WidgetKind, onUnsupported: () -> Unit, beforePin: () -> Unit = {}) {
    val context = LocalContext.current
    var info by remember { mutableStateOf<String?>(null) }
    FilledTonalButton(onClick = {
        beforePin()
        val ok = WidgetPinning.requestPin(context, kind)
        if (!ok) onUnsupported() else info = "Confirm on the launcher's prompt to place the widget."
    }) { Text("Add to home screen") }
    info?.let {
        AlertDialog(
            onDismissRequest = { info = null },
            confirmButton = { TextButton(onClick = { info = null }) { Text("OK") } },
            text = { Text("$it If no prompt appears, your launcher doesn't support in-app pinning — use its widget picker instead.") },
        )
    }
}

@Composable
fun LauncherHelpDialog(onDismiss: () -> Unit) {
    val supported = WidgetPinning.isSupported(LocalContext.current)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Got it") } },
        title = { Text("Add a widget from the launcher") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (supported) "Your launcher reports that it supports \"Add to home screen\" from inside apps."
                    else "Your launcher doesn't accept in-app pin requests, so add widgets this way:"
                )
                Text("1. Long-press an empty spot on the home screen.")
                Text("2. Tap Widgets (on some Lenovo launchers it's under the home-screen edit menu).")
                Text("3. Scroll or search for \"Widget Planner\".")
                Text("4. Long-press a widget and drag it onto the home screen.")
                Text("5. Clocks open their settings when placed. Long-press a placed widget and drag the handles to resize.")
                Text("To change a clock later: tap it, or long-press → Reconfigure where the launcher offers it (Android 12+).")
            }
        },
    )
}

@Composable
fun WidgetPreview(kind: WidgetKind) {
    val context = LocalContext.current
    when (kind) {
        WidgetKind.CLOCK -> ClockPreview(ClockStore.pending(context) ?: ClockSettings(), 220f, 120f)
        WidgetKind.PLANNER -> PlannerPreview()
        WidgetKind.MUSIC -> {
            val np by MusicControl.state.collectAsStateWithLifecycle()
            Box(Modifier.widthIn(max = 380.dp)) { NowPlayingRow(np, MusicSettings.load(context), interactive = false) }
        }
        WidgetKind.GMAIL -> PillRow(listOf("✉  Open Inbox", "✎  Compose Email"))
        WidgetKind.WEATHER -> WeatherPreview()
        WidgetKind.SEARCH -> PillRow(listOf("🔍  Search Google", "✦  Ask Claude"))
    }
}

@Composable
private fun PillRow(labels: List<String>) {
    Row(
        Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xE61C1F26)).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        labels.forEach {
            Box(Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0x33FFFFFF)).padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(it, color = Color.White, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun PlannerPreview() {
    val context = LocalContext.current
    val repo = PlannerRepository.get(context)
    val events by repo.events.collectAsStateWithLifecycle()
    val use24h by repo.use24h.collectAsStateWithLifecycle()
    val items = upcomingToday(events).take(3)
    Column(
        Modifier.widthIn(min = 220.dp, max = 320.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xE61C1F26)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Today", color = Color.White, fontWeight = FontWeight.Medium)
        if (items.isEmpty()) Text("No more events today", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
        items.forEach { o ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(4.dp).height(24.dp).background(Color(o.event.color)))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(o.event.title, color = Color.White, fontSize = 14.sp, maxLines = 1)
                    Text(Schedule.formatMinute(o.event.startMinute, use24h), color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun WeatherPreview() {
    val context = LocalContext.current
    val status by WeatherRepository.status.collectAsStateWithLifecycle()
    val s = WeatherRepository.settings(context)
    val f = status.forecast
    Column(Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xE61C1F26)).padding(14.dp)) {
        Text(f?.place ?: s.city?.name ?: "Tap to set a city", color = Color.White, fontWeight = FontWeight.Medium)
        if (f != null) {
            val (desc, icon) = WeatherCodes.describe(f.code)
            Text("$icon ${WeatherCodes.temp(f.tempC, s.fahrenheit)}", color = Color.White, fontSize = 32.sp)
            Text(desc, color = Color.White, fontSize = 13.sp)
            Text("H ${WeatherCodes.temp(f.highC, s.fahrenheit)} · L ${WeatherCodes.temp(f.lowC, s.fahrenheit)}", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
        } else {
            Text("--", color = Color.White, fontSize = 32.sp)
        }
    }
}

// ---------------------------------------------------------------- detail screens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailScaffold(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(title) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) { content() }
    }
}

@Composable
fun WidgetDetailScreen(kindName: String, navigate: (String) -> Unit) {
    val kind = runCatching { WidgetKind.valueOf(kindName) }.getOrDefault(WidgetKind.CLOCK)
    var showHelp by rememberSaveable { mutableStateOf(false) }
    val back = { navigate("widgets") }
    when (kind) {
        WidgetKind.CLOCK -> ClockListScreen(navigate)
        WidgetKind.MUSIC -> MusicSettingsScreen(back) { showHelp = true }
        WidgetKind.WEATHER -> WeatherSettingsScreen(back) { showHelp = true }
        else -> DetailScaffold(kind.title, back) {
            SectionCard("Preview") { WallpaperBox(Modifier.fillMaxWidth().height(180.dp)) { WidgetPreview(kind) } }
            SectionCard("About") {
                Text(blurb(kind))
                when (kind) {
                    WidgetKind.GMAIL -> Text("Open Inbox launches Gmail; if Gmail isn't installed it opens your email app or mail.google.com. Compose opens a new Gmail message (or any email app, or the Gmail website).")
                    WidgetKind.SEARCH -> Text("Both buttons open a small search box. Google searches in the Google app when installed, otherwise the browser. Claude opens claude.ai with your question; leave it empty to just open the Claude app.")
                    WidgetKind.PLANNER -> Text("Shows events that haven't finished yet today, refreshed whenever you edit the planner and at least every 30 minutes.")
                    else -> {}
                }
                PinButton(kind, onUnsupported = { showHelp = true })
            }
        }
    }
    if (showHelp) LauncherHelpDialog { showHelp = false }
}

/** Clock: design a new clock, or edit any clock already on the home screen. */
@Composable
private fun ClockListScreen(navigate: (String) -> Unit) {
    val context = LocalContext.current
    var showHelp by rememberSaveable { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    OnResume { refresh++ }
    val ids = remember(refresh) { WidgetPinning.placedIds(context, WidgetKind.CLOCK).toList() }
    DetailScaffold("Clocks", { navigate("widgets") }) {
        SectionCard("New clock") {
            Text("Design a clock here, then add it. Your launcher may also show the clock settings when it's placed.")
            Button(onClick = { navigate("clock/new") }) { Text("Design a new clock") }
        }
        SectionCard("Clocks on your home screen") {
            if (ids.isEmpty()) Text("None yet.")
            ids.forEach { id ->
                val s = ClockStore.load(context, id)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { navigate("clock/$id") }.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(Color(ColorUtil.withAlpha(s.bgColor, s.bgAlpha))))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Clock #$id", fontWeight = FontWeight.Medium)
                        Text(
                            "${com.gonatice.widgetplanner.data.ClockFonts.font(s.font).label} ${s.variant.weightLabel} · " +
                                (if (s.use24h) "24h" else "12h") + (if (s.showDate) " · date" else ""),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text("Edit", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        TextButton(onClick = { showHelp = true }) { Text("How to add widgets from the launcher") }
    }
    if (showHelp) LauncherHelpDialog { showHelp = false }
}

@Composable
fun ClockEditRoute(arg: String, navigate: (String) -> Unit) {
    val context = LocalContext.current
    val id = arg.toIntOrNull()
    var showHelp by rememberSaveable { mutableStateOf(false) }
    val initial = remember(arg) {
        if (id != null) ClockStore.load(context, id) else ClockStore.pending(context) ?: ClockSettings()
    }
    var json by rememberSaveable(arg) { mutableStateOf(initial.toJson()) }
    val settings = ClockSettings.fromJson(json) ?: ClockSettings()
    val back = { navigate("widget/CLOCK") }
    if (id != null) {
        ClockEditorScreen(
            title = "Clock #$id",
            settings = settings,
            onChange = { json = it.toJson() },
            primaryLabel = "Save",
            onPrimary = {
                ClockStore.save(context, id, settings)
                ClockWidgetProvider.update(context, id)
                back()
            },
            onBack = back,
        )
    } else {
        ClockEditorScreen(
            title = "New clock",
            settings = settings,
            onChange = { json = it.toJson() },
            primaryLabel = "Add to home screen",
            onPrimary = {
                // Stored as "pending" so the pin callback (or config screen) applies this design.
                ClockStore.savePending(context, settings)
                if (!WidgetPinning.requestPin(context, WidgetKind.CLOCK)) showHelp = true
            },
            secondaryLabel = "Save as default",
            onSecondary = { ClockStore.savePending(context, settings); back() },
            onBack = back,
        )
    }
    if (showHelp) LauncherHelpDialog { showHelp = false }
}

@Composable
private fun OnResume(block: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) block() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
}

@Composable
private fun MusicSettingsScreen(onBack: () -> Unit, onHelp: () -> Unit) {
    val context = LocalContext.current
    var s by remember { mutableStateOf(MusicSettings.load(context)) }
    var access by remember { mutableStateOf(MusicControl.hasAccess(context)) }
    OnResume {
        access = MusicControl.hasAccess(context)
        MusicControl.refresh(context)
    }
    val np by MusicControl.state.collectAsStateWithLifecycle()
    fun update(n: MusicSettings) {
        s = n
        MusicSettings.save(context, n)
        MusicControl.refresh(context)
        MusicWidgetProvider.updateAll(context)
    }

    DetailScaffold("Music widget", onBack) {
        SectionCard(if (access) "Music access: on" else "Music access needed") {
            Text(
                "To show the song and control playback, Android requires Notification access for this app " +
                    "(that's how the public media-session API works). Widget Planner only uses it to read " +
                    "what's playing and send play/pause/next/previous. It doesn't read or store your notifications."
            )
            if (!access) {
                Text(
                    "If the switch is greyed out (\"Restricted setting\"), open Settings → Apps → Widget Planner → ⋮ → " +
                        "Allow restricted settings, then try again. This happens for apps installed from an APK file.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text("Without access, the widget still shows a one-tap button to open the music app.", style = MaterialTheme.typography.bodySmall)
            }
            OutlinedButton(onClick = {
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }) { Text(if (access) "Manage access" else "Open Notification access settings") }
        }
        SectionCard("Preview") { WallpaperBox(Modifier.fillMaxWidth()) { NowPlayingRow(np, s, interactive = true) } }
        SectionCard("Player") {
            MusicSource.values().forEach { src ->
                Row(Modifier.fillMaxWidth().clickable { update(s.copy(source = src)) }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = s.source == src, onClick = { update(s.copy(source = src)) })
                    Column {
                        Text(src.label)
                        src.packageName?.let { pkg ->
                            Text(
                                if (MusicControl.isInstalled(context, pkg)) "Installed" else "Not installed — the button will open the Play Store",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
        SectionCard("Show") {
            SwitchRow("Album art", s.showArt, { update(s.copy(showArt = it)) })
            SwitchRow("Previous", s.showPrev, { update(s.copy(showPrev = it)) })
            SwitchRow("Play / pause", s.showPlay, { update(s.copy(showPlay = it)) })
            SwitchRow("Next", s.showNext, { update(s.copy(showNext = it)) })
            SwitchRow("Open-app button", s.showOpen, { update(s.copy(showOpen = it)) })
        }
        SectionCard("Colours") {
            ColorPicker("Background", s.bgColor, { update(s.copy(bgColor = it)) })
            LabeledSlider("Background opacity", s.bgAlpha, 0f..1f, "${(s.bgAlpha * 100).toInt()}%", { update(s.copy(bgAlpha = (it * 20).toInt() / 20f)) })
            ColorPicker("Text", s.textColor, { update(s.copy(textColor = it)) })
            ColorPicker("Buttons", s.buttonColor, { update(s.copy(buttonColor = it)) })
            Text("Button colours apply on Android 12 and newer.", style = MaterialTheme.typography.bodySmall)
        }
        PinButton(WidgetKind.MUSIC, onHelp)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun WeatherSettingsScreen(onBack: () -> Unit, onHelp: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var s by remember { mutableStateOf(WeatherRepository.settings(context)) }
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<City>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val status by WeatherRepository.status.collectAsStateWithLifecycle()

    fun save(n: WeatherSettings) {
        s = n
        WeatherRepository.saveSettings(context, n)
        WeatherRepository.schedule(context)
        scope.launch { busy = true; WeatherRepository.refresh(context); busy = false }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) save(s.copy(useDeviceLocation = true))
        else error = "Location permission denied. You can still pick a city manually."
    }

    DetailScaffold("Weather widget", onBack) {
        SectionCard("Preview") { WallpaperBox(Modifier.fillMaxWidth().height(170.dp)) { WeatherPreview() } }
        SectionCard("City") {
            Text("Current: ${s.city?.label ?: "none"}")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    label = { Text("Search city") }, singleLine = true, modifier = Modifier.weight(1f),
                )
                Button(onClick = {
                    scope.launch {
                        busy = true; error = null
                        results = try { WeatherRepository.searchCities(query) } catch (e: Exception) { error = "Search failed — check your connection."; emptyList() }
                        if (results.isEmpty() && error == null) error = "No matches."
                        busy = false
                    }
                }) { Text("Search") }
            }
            results.forEach { c ->
                Text(
                    c.label,
                    Modifier.fillMaxWidth().clickable {
                        results = emptyList(); query = ""
                        save(s.copy(city = c))
                    }.padding(vertical = 10.dp),
                )
            }
            if (busy) CircularProgressIndicator(Modifier.size(24.dp))
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        SectionCard("Device location (optional)") {
            Text("Uses approximate location when allowed. If it's off or denied, the city above is used.")
            SwitchRow("Use my location", s.useDeviceLocation, { on ->
                if (on && !WeatherRepository.hasLocationPermission(context)) permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                else save(s.copy(useDeviceLocation = on))
            })
        }
        SectionCard("Units") {
            SingleChoiceSegmentedButtonRow {
                SegmentedButton(selected = !s.fahrenheit, onClick = { save(s.copy(fahrenheit = false)) }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("°C") }
                SegmentedButton(selected = s.fahrenheit, onClick = { save(s.copy(fahrenheit = true)) }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("°F") }
            }
        }
        SectionCard("Status") {
            val f = status.forecast
            Text(
                when {
                    f == null -> status.message ?: "No forecast yet."
                    else -> (if (status.lastAttemptFailed) "Offline — showing the last forecast from " else "Last updated ") +
                        java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(f.fetchedAt))
                }
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { scope.launch { busy = true; WeatherRepository.refresh(context); busy = false } }) { Text("Refresh now") }
                PinButton(WidgetKind.WEATHER, onHelp)
            }
            Text("Refreshes about hourly in the background. Weather data: Open-Meteo.", style = MaterialTheme.typography.bodySmall)
        }
    }
}
