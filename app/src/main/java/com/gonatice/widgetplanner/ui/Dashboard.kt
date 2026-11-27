package com.gonatice.widgetplanner.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gonatice.widgetplanner.Launch
import com.gonatice.widgetplanner.data.ColorUtil
import com.gonatice.widgetplanner.data.PlannerRepository
import com.gonatice.widgetplanner.data.Schedule
import com.gonatice.widgetplanner.data.WeatherCodes
import com.gonatice.widgetplanner.data.WeatherRepository
import com.gonatice.widgetplanner.music.MusicControl
import com.gonatice.widgetplanner.music.MusicSettings
import com.gonatice.widgetplanner.music.NowPlaying
import com.gonatice.widgetplanner.ui.components.SectionCard
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Date

@Composable
fun DashboardScreen(twoColumns: Boolean, navigate: (String) -> Unit) {
    val context = LocalContext.current
    val repo = PlannerRepository.get(context)
    val events by repo.events.collectAsStateWithLifecycle()
    val use24h by repo.use24h.collectAsStateWithLifecycle()
    val music by MusicControl.state.collectAsStateWithLifecycle()
    val weather by WeatherRepository.status.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { MusicControl.refresh(context) }

    LazyVerticalGrid(
        columns = GridCells.Fixed(if (twoColumns) 2 else 1),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { Greeting(use24h) }
        item {
            SectionCard("Today's plan") {
                val upcoming = upcomingToday(events)
                if (upcoming.isEmpty()) Text("Nothing else planned today.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                upcoming.take(5).forEach { o ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ColorDot(o.event.color)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(o.event.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                            Text(
                                "${Schedule.formatMinute(o.event.startMinute, use24h)} – ${Schedule.formatMinute(o.event.startMinute + o.event.durationMinutes, use24h)}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
                TextButton(onClick = { navigate("planner") }) { Text("Open planner") }
            }
        }
        item {
            SectionCard("Now playing") {
                NowPlayingRow(music, MusicSettings.load(context), interactive = true)
                if (!MusicControl.hasAccess(context)) {
                    TextButton(onClick = { navigate("widget/MUSIC") }) { Text("Allow music access") }
                }
            }
        }
        item {
            SectionCard("Weather") {
                val f = weather.forecast
                val s = WeatherRepository.settings(context)
                if (f == null) {
                    Text(weather.message ?: "Pick a city to see the weather.")
                } else {
                    val (desc, icon) = WeatherCodes.describe(f.code)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(icon, fontSize = 36.sp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("${f.place} · ${WeatherCodes.temp(f.tempC, s.fahrenheit)}", style = MaterialTheme.typography.titleLarge)
                            Text("$desc · H ${WeatherCodes.temp(f.highC, s.fahrenheit)} L ${WeatherCodes.temp(f.lowC, s.fahrenheit)}")
                            Text(
                                (if (weather.lastAttemptFailed) "Offline · " else "") + "Updated " +
                                    DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(f.fetchedAt)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                TextButton(onClick = { navigate("widget/WEATHER") }) { Text("Weather settings") }
            }
        }
        item { QuickActions() }
        item(span = { GridItemSpan(maxLineSpan) }) {
            OutlinedButton(onClick = { navigate("widgets") }, modifier = Modifier.fillMaxWidth()) {
                Text("Customize and add home-screen widgets")
            }
        }
    }
}

@Composable
private fun Greeting(use24h: Boolean) {
    val now by produceState(LocalDateTime.now()) {
        while (true) { value = LocalDateTime.now(); delay(1000) }
    }
    Column {
        Text(
            now.format(DateTimeFormatter.ofPattern(if (use24h) "HH:mm" else "h:mm a")),
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.Light,
        )
        Text(now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")), style = MaterialTheme.typography.titleMedium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickActions() {
    val context = LocalContext.current
    SectionCard("Quick actions") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { Launch.gmailInbox(context) }) {
                Icon(Icons.Filled.Email, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Inbox")
            }
            FilledTonalButton(onClick = { Launch.gmailCompose(context) }) { Text("Compose email") }
            FilledTonalButton(onClick = { Launch.google(context, "") }) {
                Icon(Icons.Filled.Search, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Google")
            }
            FilledTonalButton(onClick = { Launch.claude(context, "") }) { Text("Claude") }
        }
    }
}

/** Now-playing row used on the dashboard and as the music widget preview. */
@Composable
fun NowPlayingRow(np: NowPlaying?, s: MusicSettings, interactive: Boolean) {
    val context = LocalContext.current
    val bg = Color(ColorUtil.withAlpha(s.bgColor, s.bgAlpha))
    val fg = Color(s.textColor)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(bg).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (s.showArt) {
            ArtBox(np?.art, fg)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(np?.appLabel ?: s.source.label, color = fg.copy(alpha = 0.6f), fontSize = 11.sp, maxLines = 1)
            Text(np?.title ?: "Nothing playing", color = fg, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(np?.artist ?: "Start music in Spotify or YouTube Music", color = fg.copy(alpha = 0.75f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (s.showPrev) MusicButton("⏮", np?.canPrev == true, interactive, s.buttonColor) { MusicControl.send(context, MusicControl.ACTION_PREV) }
                if (s.showPlay) MusicButton(if (np?.isPlaying == true) "⏸" else "▶", true, interactive, s.buttonColor) {
                    if (!MusicControl.send(context, MusicControl.ACTION_PLAY_PAUSE)) {
                        Launch.appOrStore(context, MusicControl.fallbackPackage(context, s, np))
                    }
                }
                if (s.showNext) MusicButton("⏭", np?.canNext == true, interactive, s.buttonColor) { MusicControl.send(context, MusicControl.ACTION_NEXT) }
                if (s.showOpen) MusicButton("♪", true, interactive, s.buttonColor) { Launch.appOrStore(context, MusicControl.fallbackPackage(context, s, np)) }
            }
        }
    }
}

@Composable
private fun ArtBox(art: Bitmap?, fg: Color) {
    Box(Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)).background(fg.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
        if (art != null) Image(art.asImageBitmap(), contentDescription = "Album art", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = fg)
    }
}

@Composable
private fun MusicButton(label: String, enabled: Boolean, interactive: Boolean, color: Int, onClick: () -> Unit) {
    val btn = Color(color)
    Box(
        Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(btn.copy(alpha = if (enabled) 1f else 0.35f))
            .then(if (interactive && enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Color(ColorUtil.onColor(color)), fontSize = 16.sp) }
}
