package com.gonatice.widgetplanner.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gonatice.widgetplanner.Launch
import com.gonatice.widgetplanner.data.ArtColors
import com.gonatice.widgetplanner.data.ColorUtil
import com.gonatice.widgetplanner.data.PlannerRepository
import com.gonatice.widgetplanner.data.Schedule
import com.gonatice.widgetplanner.data.WeatherCodes
import com.gonatice.widgetplanner.data.WeatherRepository
import com.gonatice.widgetplanner.data.WidgetLook
import com.gonatice.widgetplanner.music.MusicBackground
import com.gonatice.widgetplanner.music.MusicControl
import com.gonatice.widgetplanner.music.MusicSettings
import com.gonatice.widgetplanner.music.MusicSource
import com.gonatice.widgetplanner.music.NowPlaying
import com.gonatice.widgetplanner.ui.components.GlassCard
import com.gonatice.widgetplanner.ui.components.WidgetTextShadow
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val White = Color.White
private val Dim = Color.White.copy(alpha = 0.72f)
private fun shadowed(size: Int, weight: FontWeight = FontWeight.Normal, color: Color = White) =
    TextStyle(fontSize = size.sp, fontWeight = weight, color = color, shadow = WidgetTextShadow)

// ------------------------------------------------------------------ planner

@Composable
fun PlannerWidgetPreview(look: WidgetLook) {
    val context = LocalContext.current
    val repo = PlannerRepository.get(context)
    val events by repo.events.collectAsStateWithLifecycle()
    val use24h by repo.use24h.collectAsStateWithLifecycle()
    val items = upcomingToday(events).take(3)
    val today = LocalDate.now()
    GlassCard(look, Modifier.size(300.dp, 170.dp)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column {
                    Text(today.format(DateTimeFormatter.ofPattern("EEEE")).uppercase(), color = Color(0xFFFF453A), fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.06.em)
                    Text("${today.dayOfMonth}", style = shadowed(34, FontWeight.Light))
                }
                Text(today.format(DateTimeFormatter.ofPattern("MMMM")), color = Dim, fontSize = 13.sp, modifier = Modifier.padding(start = 10.dp, bottom = 4.dp))
            }
            if (items.isEmpty()) Text("No more events today", color = Dim, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
            items.forEach { o ->
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(4.dp).height(28.dp).clip(RoundedCornerShape(2.dp)).background(Color(o.event.color)))
                    Spacer(Modifier.width(9.dp))
                    Column {
                        Text(o.event.title, style = shadowed(14, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${Schedule.formatMinute(o.event.startMinute, use24h)} – ${Schedule.formatMinute(o.event.startMinute + o.event.durationMinutes, use24h)}",
                            color = Dim, fontSize = 12.sp,
                        )
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ weather

private fun skyBrush(name: String): Brush = Brush.verticalGradient(
    when (name) {
        "night" -> listOf(Color(0xFF0B1437), Color(0xFF2B3A75))
        "cloudy" -> listOf(Color(0xFF5C6B80), Color(0xFF8E9BAE))
        "rain" -> listOf(Color(0xFF34495E), Color(0xFF5D7A92))
        "snow" -> listOf(Color(0xFF7F9CB8), Color(0xFFC9D6E3))
        "storm" -> listOf(Color(0xFF232526), Color(0xFF414345))
        else -> listOf(Color(0xFF2F80ED), Color(0xFF56CCF2))
    }
)

@Composable
fun WeatherWidgetPreview(look: WidgetLook) {
    val context = LocalContext.current
    val status by WeatherRepository.status.collectAsStateWithLifecycle()
    val s = WeatherRepository.settings(context)
    val f = status.forecast
    val content: @Composable () -> Unit = {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(f?.place?.ifBlank { null } ?: s.city?.name ?: "Weather", style = shadowed(15, FontWeight.Medium), maxLines = 1)
                if (f?.fromLocation == true || (f == null && s.useDeviceLocation)) {
                    Icon(Icons.Filled.LocationOn, "Using your location", tint = White, modifier = Modifier.padding(start = 3.dp).size(14.dp))
                }
            }
            Text(f?.let { WeatherCodes.tempShort(it.tempC, s.fahrenheit) } ?: "--", style = shadowed(46, FontWeight.Light).copy(letterSpacing = (-0.03).em))
            Spacer(Modifier.weight(1f))
            if (f != null) {
                Text(WeatherCodes.icon(f.code, f.isDay), fontSize = 18.sp)
                Text(WeatherCodes.describe(f.code).first, style = shadowed(13, FontWeight.Medium))
                Text("H:${WeatherCodes.tempShort(f.highC, s.fahrenheit)}  L:${WeatherCodes.tempShort(f.lowC, s.fahrenheit)}", style = shadowed(13))
            } else {
                Text("Allow location or pick a city", style = shadowed(13))
            }
        }
    }
    val mod = Modifier.size(170.dp)
    if (s.sky) {
        val sky = f?.let { WeatherCodes.sky(it.code, it.isDay) } ?: "clear"
        Box(mod.clip(RoundedCornerShape(26.dp)).background(skyBrush(sky)).border(1.dp, White.copy(alpha = 0.2f), RoundedCornerShape(26.dp))) { content() }
    } else {
        GlassCard(look, mod) { content() }
    }
}

// ------------------------------------------------------------------ search

@Composable
fun SearchWidgetPreview(look: WidgetLook, interactive: Boolean = false) {
    val context = LocalContext.current
    var claude by remember { mutableStateOf(false) }
    GlassCard(look, Modifier.widthIn(max = 380.dp).fillMaxWidth().height(56.dp), corner = 28.dp) {
        Row(Modifier.fillMaxSize().padding(5.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).fillMaxHeight()
                    .then(if (interactive) Modifier.clickable { if (claude) Launch.claude(context, "") else Launch.google(context, "") } else Modifier)
                    .padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (claude) Icons.Filled.Star else Icons.Filled.Search, null, tint = White, modifier = Modifier.size(22.dp))
                Text(if (claude) "Ask Claude" else "Search Google", style = shadowed(16), modifier = Modifier.padding(start = 10.dp))
            }
            Row(Modifier.fillMaxHeight().clip(CircleShape).background(Color.Black.copy(alpha = 0.2f)).padding(3.dp)) {
                listOf(false to "Google", true to "Claude").forEach { (isClaude, label) ->
                    val on = claude == isClaude
                    Box(
                        Modifier.fillMaxHeight().clip(CircleShape)
                            .background(if (on) White.copy(alpha = 0.95f) else Color.Transparent)
                            .clickable { claude = isClaude }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(label, color = if (on) Color(0xFF1F1F1F) else White, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ gmail

@Composable
fun GmailWidgetPreview(look: WidgetLook) {
    GlassCard(look, Modifier.widthIn(max = 360.dp).fillMaxWidth().height(64.dp)) {
        Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(Icons.Filled.Email to "Open Inbox", Icons.Filled.Edit to "Compose Email").forEach { (icon, label) ->
                Row(
                    Modifier.weight(1f).fillMaxHeight().clip(CircleShape).background(White.copy(alpha = 0.18f))
                        .border(1.dp, White.copy(alpha = 0.2f), CircleShape),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(icon, null, tint = White, modifier = Modifier.size(18.dp))
                    Text(label, style = shadowed(14, FontWeight.Medium), modifier = Modifier.padding(start = 8.dp), maxLines = 1)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ music

/** Spotify-style card used on the dashboard and as the music widget preview. */
@Composable
fun MusicCard(np: NowPlaying?, s: MusicSettings, interactive: Boolean, onToggleSource: () -> Unit = {}) {
    val context = LocalContext.current
    val artColor = remember(np?.art, s.bgColor) { ArtColors.dominant(np?.art, ColorUtil.opaque(s.bgColor)) }
    val fg = Color(s.textColor)
    val shape = RoundedCornerShape(26.dp)
    val base = Modifier.widthIn(max = 420.dp).fillMaxWidth().height(150.dp)
    val content: @Composable () -> Unit = {
        Row(Modifier.fillMaxSize().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (s.showArt) {
                ArtBox(np?.art, fg, 122)
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (np != null) "NOW PLAYING" else (if (s.source == MusicSource.YT_MUSIC) "YOUTUBE MUSIC" else "SPOTIFY"),
                        color = fg.copy(alpha = 0.7f), fontSize = 10.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.08.em,
                        modifier = Modifier.weight(1f), maxLines = 1,
                    )
                    SourceSwitch(s, np, onToggleSource)
                }
                Text(
                    np?.title ?: "Nothing playing", color = fg, fontSize = 17.sp, fontWeight = FontWeight.Black,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp),
                )
                Text(np?.artist ?: "Tap ▶ to open the app", color = fg.copy(alpha = 0.72f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val open = { Launch.appOrStore(context, MusicControl.fallbackPackage(context, s, np)) }
                    if (s.showPrev) Ctl("⏮", fg, np?.canPrev == true && interactive) { MusicControl.send(context, MusicControl.ACTION_PREV) }
                    if (s.showPlay) {
                        Box(
                            Modifier.padding(horizontal = 10.dp).size(44.dp).clip(CircleShape).background(Color(s.buttonColor))
                                .then(if (interactive) Modifier.clickable { if (!MusicControl.send(context, MusicControl.ACTION_PLAY_PAUSE)) open() } else Modifier),
                            contentAlignment = Alignment.Center,
                        ) { Text(if (np?.isPlaying == true) "⏸" else "▶", color = Color(ColorUtil.onColor(s.buttonColor)), fontSize = 18.sp) }
                    }
                    if (s.showNext) Ctl("⏭", fg, np?.canNext == true && interactive) { MusicControl.send(context, MusicControl.ACTION_NEXT) }
                    Spacer(Modifier.weight(1f))
                    if (s.showOpen) Ctl("♪", fg, interactive) { open() }
                }
            }
        }
    }
    when (s.background) {
        MusicBackground.ART, MusicBackground.SOLID -> Box(
            base.clip(shape)
                .background(Color(if (s.background == MusicBackground.ART) artColor else ColorUtil.withAlpha(s.bgColor, s.bgAlpha)))
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f))))
        ) { content() }
        MusicBackground.GLASS -> GlassCard(WidgetLook.GLASS, base, alpha = s.bgAlpha) { content() }
        MusicBackground.SMOKED -> GlassCard(WidgetLook.SMOKED, base, alpha = s.bgAlpha) { content() }
    }
}

@Composable
private fun SourceSwitch(s: MusicSettings, np: NowPlaying?, onToggle: () -> Unit) {
    val yt = when (s.source) {
        MusicSource.YT_MUSIC -> true
        MusicSource.SPOTIFY -> false
        MusicSource.ANY -> np?.packageName == MusicSource.YT_MUSIC.packageName
    }
    Row(Modifier.height(26.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.2f)).clickable(onClick = onToggle).padding(2.dp)) {
        listOf(false to "Spotify", true to "YT Music").forEach { (isYt, label) ->
            val on = yt == isYt
            Box(
                Modifier.fillMaxHeight().clip(CircleShape).background(if (on) White.copy(alpha = 0.95f) else Color.Transparent).padding(horizontal = 9.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, color = if (on) Color(0xFF121212) else White, fontSize = 11.sp, fontWeight = FontWeight.Medium) }
        }
    }
}

@Composable
private fun Ctl(label: String, fg: Color, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = fg.copy(alpha = if (enabled) 1f else 0.4f), fontSize = 18.sp) }
}

@Composable
private fun ArtBox(art: Bitmap?, fg: Color, sizeDp: Int) {
    Box(
        Modifier.size(sizeDp.dp).clip(RoundedCornerShape(14.dp)).background(fg.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center,
    ) {
        if (art != null) Image(art.asImageBitmap(), "Album art", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(Icons.Filled.PlayArrow, null, tint = fg, modifier = Modifier.size(36.dp))
    }
}
