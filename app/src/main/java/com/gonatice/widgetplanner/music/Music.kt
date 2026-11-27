package com.gonatice.widgetplanner.music

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import com.gonatice.widgetplanner.data.Prefs
import com.gonatice.widgetplanner.widget.MusicWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

enum class MusicSource(val label: String, val packageName: String?) {
    SPOTIFY("Spotify", "com.spotify.music"),
    YT_MUSIC("YouTube Music", "com.google.android.apps.youtube.music"),
    ANY("Whichever player is active", null),
}

/** How the music card is painted. ART = colour taken from the album art (Spotify-style). */
enum class MusicBackground(val label: String) { ART("Tinted from album art"), GLASS("Glass"), SMOKED("Smoked glass"), SOLID("Solid colour") }

data class MusicSettings(
    val source: MusicSource = MusicSource.SPOTIFY,
    val background: MusicBackground = MusicBackground.ART,
    val bgColor: Int = 0xFF5470A8.toInt(),
    val bgAlpha: Float = 0.94f,
    val textColor: Int = 0xFFFFFFFF.toInt(),
    val buttonColor: Int = 0xFFE9EAF0.toInt(),
    val showArt: Boolean = true,
    val showPrev: Boolean = true,
    val showPlay: Boolean = true,
    val showNext: Boolean = true,
    val showSwitch: Boolean = true,
) {
    fun toJson(): String = JSONObject()
        .put("source", source.name).put("bgMode", background.name).put("bg", bgColor).put("alpha", bgAlpha.toDouble())
        .put("text", textColor).put("btn", buttonColor).put("art", showArt)
        .put("prev", showPrev).put("play", showPlay).put("next", showNext).put("open", showSwitch)
        .toString()

    companion object {
        private const val KEY = "music_settings"

        fun load(context: Context): MusicSettings = try {
            Prefs.get(context).getString(KEY, null)?.let {
                val o = JSONObject(it)
                MusicSettings(
                    source = runCatching { MusicSource.valueOf(o.optString("source")) }.getOrDefault(MusicSource.SPOTIFY),
                    background = runCatching { MusicBackground.valueOf(o.optString("bgMode")) }.getOrDefault(MusicBackground.ART),
                    bgColor = o.optInt("bg", 0xFF5470A8.toInt()),
                    bgAlpha = o.optDouble("alpha", 0.94).toFloat(),
                    textColor = o.optInt("text", 0xFFFFFFFF.toInt()),
                    buttonColor = o.optInt("btn", 0xFFE9EAF0.toInt()),
                    showArt = o.optBoolean("art", true),
                    showPrev = o.optBoolean("prev", true),
                    showPlay = o.optBoolean("play", true),
                    showNext = o.optBoolean("next", true),
                    showSwitch = o.optBoolean("open", true),
                )
            } ?: MusicSettings()
        } catch (e: Exception) {
            MusicSettings()
        }

        fun save(context: Context, s: MusicSettings) {
            Prefs.get(context).edit().putString(KEY, s.toJson()).apply()
        }
    }
}

data class NowPlaying(
    val packageName: String,
    val appLabel: String,
    val title: String?,
    val artist: String?,
    val art: Bitmap?,
    val isPlaying: Boolean,
    val canPrev: Boolean,
    val canNext: Boolean,
    val canPlayPause: Boolean,
)

/**
 * Reads the active media session through the public MediaSessionManager API.
 * Android only allows this for apps the user has granted Notification access
 * (MediaSessionManager.getActiveSessions requires an enabled NotificationListenerService).
 */
object MusicControl {
    private val _state = MutableStateFlow<NowPlaying?>(null)
    val state: StateFlow<NowPlaying?> = _state.asStateFlow()

    fun listenerComponent(context: Context) = ComponentName(context, MediaListenerService::class.java)

    fun hasAccess(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun isInstalled(context: Context, pkg: String): Boolean = try {
        context.packageManager.getPackageInfo(pkg, 0); true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    /** Picks the controller for the chosen source, or the most relevant one for "any". */
    fun pickController(context: Context, settings: MusicSettings = MusicSettings.load(context)): MediaController? {
        if (!hasAccess(context)) return null
        val manager = context.getSystemService(MediaSessionManager::class.java) ?: return null
        val sessions = try {
            manager.getActiveSessions(listenerComponent(context))
        } catch (e: SecurityException) {
            return null
        }
        val pkg = settings.source.packageName
        return if (pkg != null) sessions.firstOrNull { it.packageName == pkg }
        else sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: sessions.firstOrNull()
    }

    /** Reads the current session without touching widgets (safe to call while rendering one). */
    fun current(context: Context): NowPlaying? = pickController(context)?.let { snapshot(context, it) }

    fun refresh(context: Context) {
        _state.value = current(context)
        MusicWidgetProvider.updateAll(context)
    }

    /** App to open from the widget when there is nothing to control. */
    fun fallbackPackage(context: Context, settings: MusicSettings, playing: NowPlaying?): String =
        playing?.packageName
            ?: settings.source.packageName
            ?: listOfNotNull(MusicSource.SPOTIFY.packageName, MusicSource.YT_MUSIC.packageName)
                .firstOrNull { isInstalled(context, it) }
            ?: MusicSource.SPOTIFY.packageName!!

    private fun snapshot(context: Context, c: MediaController): NowPlaying {
        val md = c.metadata
        val ps = c.playbackState
        val actions = ps?.actions ?: 0L
        val art = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val label = try {
            context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(c.packageName, 0)).toString()
        } catch (e: Exception) {
            c.packageName
        }
        return NowPlaying(
            packageName = c.packageName,
            appLabel = label,
            title = md?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
            artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
            art = art?.let { scale(it) },
            isPlaying = ps?.state == PlaybackState.STATE_PLAYING || ps?.state == PlaybackState.STATE_BUFFERING,
            canPrev = actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L,
            canNext = actions and PlaybackState.ACTION_SKIP_TO_NEXT != 0L,
            canPlayPause = actions and (PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE) != 0L,
        )
    }

    /** Keeps the bitmap small: widget updates are limited in size (binder transaction). */
    private fun scale(b: Bitmap): Bitmap {
        val max = 256
        if (b.width <= max && b.height <= max) return b
        val ratio = max.toFloat() / maxOf(b.width, b.height)
        return Bitmap.createScaledBitmap(b, (b.width * ratio).toInt().coerceAtLeast(1), (b.height * ratio).toInt().coerceAtLeast(1), true)
    }

    /** Sends a transport command. Returns false when no controllable session exists. */
    fun send(context: Context, action: String): Boolean {
        val c = pickController(context) ?: return false
        val t = c.transportControls
        when (action) {
            ACTION_PREV -> t.skipToPrevious()
            ACTION_NEXT -> t.skipToNext()
            ACTION_PLAY_PAUSE -> if (c.playbackState?.state == PlaybackState.STATE_PLAYING) t.pause() else t.play()
        }
        return true
    }

    /** Package whose icon the widget's switch shows. */
    fun sourcePackage(s: MusicSettings, np: NowPlaying?): String = when (s.source) {
        MusicSource.SPOTIFY -> MusicSource.SPOTIFY.packageName!!
        MusicSource.YT_MUSIC -> MusicSource.YT_MUSIC.packageName!!
        MusicSource.ANY -> np?.packageName ?: MusicSource.SPOTIFY.packageName!!
    }

    /** Widget switch: flips between Spotify and YouTube Music. */
    fun toggleSource(context: Context) {
        val s = MusicSettings.load(context)
        val next = if (s.source == MusicSource.SPOTIFY) MusicSource.YT_MUSIC else MusicSource.SPOTIFY
        MusicSettings.save(context, s.copy(source = next))
    }

    const val ACTION_TOGGLE_SOURCE = "com.gonatice.widgetplanner.music.TOGGLE_SOURCE"
    const val ACTION_PREV = "com.gonatice.widgetplanner.music.PREV"
    const val ACTION_NEXT = "com.gonatice.widgetplanner.music.NEXT"
    const val ACTION_PLAY_PAUSE = "com.gonatice.widgetplanner.music.PLAY_PAUSE"
}

/**
 * Bound by Android once the user grants Notification access. We don't read notifications;
 * we only use the grant to watch media sessions and keep the widget current.
 */
class MediaListenerService : NotificationListenerService() {
    private val callbacks = HashMap<MediaSession.Token, MediaController.Callback>()
    private val controllers = HashMap<MediaSession.Token, MediaController>()

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        watch(list ?: emptyList())
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        val manager = getSystemService(MediaSessionManager::class.java) ?: return
        try {
            manager.addOnActiveSessionsChangedListener(sessionsListener, MusicControl.listenerComponent(this))
            watch(manager.getActiveSessions(MusicControl.listenerComponent(this)))
        } catch (e: SecurityException) {
            // Access revoked between connect and call.
        }
    }

    override fun onListenerDisconnected() {
        getSystemService(MediaSessionManager::class.java)?.removeOnActiveSessionsChangedListener(sessionsListener)
        unwatchAll()
        super.onListenerDisconnected()
    }

    private fun watch(list: List<MediaController>) {
        unwatchAll()
        list.forEach { c ->
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = MusicControl.refresh(this@MediaListenerService)
                override fun onMetadataChanged(metadata: MediaMetadata?) = MusicControl.refresh(this@MediaListenerService)
                override fun onSessionDestroyed() = MusicControl.refresh(this@MediaListenerService)
            }
            c.registerCallback(cb)
            callbacks[c.sessionToken] = cb
            controllers[c.sessionToken] = c
        }
        MusicControl.refresh(this)
    }

    private fun unwatchAll() {
        controllers.forEach { (token, c) -> callbacks[token]?.let { c.unregisterCallback(it) } }
        controllers.clear()
        callbacks.clear()
    }
}

/** Widget button target for previous / play-pause / next. */
class MusicActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == MusicControl.ACTION_TOGGLE_SOURCE) MusicControl.toggleSource(context)
        else MusicControl.send(context, action)
        MusicControl.refresh(context)
    }
}
