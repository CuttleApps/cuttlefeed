@file:OptIn(androidx.media3.common.util.UnstableApi::class, ExperimentalMaterial3Api::class)

package io.github.shoalapps.blobfish.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ClosedCaptionDisabled
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import io.github.shoalapps.blobfish.data.PlayableMedia
import io.github.shoalapps.common.player.ControlButton
import io.github.shoalapps.common.player.FullscreenVideo
import io.github.shoalapps.common.player.VideoControls
import io.github.shoalapps.common.player.cast.CastButton
import io.github.shoalapps.common.player.cast.CastSource
import io.github.shoalapps.common.player.cast.CastVideo
import io.github.shoalapps.common.player.cast.OnTvCover
import io.github.shoalapps.common.player.cast.castable
import io.github.shoalapps.common.player.rememberVideoHandle
import io.github.shoalapps.common.ui.LocalisedIcon as Icon
import io.github.shoalapps.common.ui.LocalisedText as Text

/** Muting one video keeps the next one quiet too, until the app is closed. */
internal var videosMuted by mutableStateOf(false)

private fun Context.activity(): Activity? = generateSequence(this) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()

internal fun clock(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

/**
 * A video or sound, full screen, with the controls every Cuttle app shares. Swipe up or down to close. The
 * phone stays awake while it plays, and only then. Shown by [VideoActivity], which [window] stands for.
 */
@Composable
internal fun VideoPlayer(media: PlayableMedia, originalUrl: String, window: VideoWindow, close: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val player = remember(media) { player(context, media) }
    var failed by remember(player) { mutableStateOf(false) }
    var tracks by remember(player) { mutableStateOf(Tracks.EMPTY) }
    var aspect by remember(player) { mutableFloatStateOf(media.aspect ?: 0f) }
    var speed by remember(player) { mutableFloatStateOf(1f) }
    var captions by remember(player) { mutableStateOf(false) }
    // A looping clip has no sound worth starting with.
    var silent by remember(player) { mutableStateOf(media.loop || videosMuted) }
    var controls by remember { mutableStateOf(true) }
    var menu by remember { mutableStateOf(false) }
    var casting by remember { mutableStateOf(false) }
    var fills by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }

    DisposableEffect(player, lifecycle) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) { if (playbackState != Player.STATE_IDLE) failed = false }
            override fun onPlayerError(error: PlaybackException) { failed = true }
            override fun onTracksChanged(now: Tracks) { tracks = now }
            override fun onVideoSizeChanged(size: VideoSize) { if (size.height > 0) aspect = size.width * size.pixelWidthHeightRatio / size.height }
        }
        player.addListener(listener)
        tracks = player.currentTracks
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) player.pause() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); player.release() }
    }
    LaunchedEffect(player, silent) { player.volume = if (silent) 0f else 1f }
    LaunchedEffect(player, speed) { player.setPlaybackSpeed(speed) }
    LaunchedEffect(player, captions) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !captions).setSelectUndeterminedTextLanguage(true)
            .setPreferredTextLanguage(java.util.Locale.getDefault().language).build()
    }
    val small = window.small
    LaunchedEffect(small) { if (small) menu = false }

    val here = rememberVideoHandle(player)
    val url = remember(media) { media.source(false)?.url }
    val video = castable(url, here) {
        media.source(false)?.let { CastVideo(media.alt.ifBlank { "CuttleFeed" }, CastSource.Web(it.url, it.mimeType), artwork = media.thumbnail) }
    }
    val onTv = video !== here

    val activity = remember(context) { context.activity() }
    // Awake while it plays or loads; once paused, finished or broken, the phone may sleep as usual.
    val awake = here.playing || here.waiting
    SideEffect { window.toggle = video::toggle }
    // Leaving the app shrinks a video that's playing. Sound alone and silent loops just stop.
    LaunchedEffect(awake) { window.playing(awake && !media.audio && !media.loop, awake) }
    val view = LocalView.current
    DisposableEffect(view, awake) {
        view.keepScreenOn = awake
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(view, controls) {
        WindowCompat.getInsetsController(activity?.window ?: return@LaunchedEffect, view).run {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
            if (controls) show(WindowInsetsCompat.Type.systemBars()) else hide(WindowInsetsCompat.Type.systemBars())
        }
    }
    val leave by rememberUpdatedState(close)
    Box(
        Modifier.fillMaxSize().background(Color.Black).testTag("media-player")
            .pointerInput(player) {
                detectVerticalDragGestures(
                    onDragEnd = { if (kotlin.math.abs(drag) > size.height * .15f) leave() else drag = 0f },
                    onDragCancel = { drag = 0f },
                ) { change, by -> change.consume(); drag += by }
            },
        contentAlignment = Alignment.Center,
    ) {
        FullscreenVideo(aspect, fills, { fills = it }, picture = { zoom ->
            if (media.audio) Icon(Icons.Rounded.MusicNote, null, Modifier.align(Alignment.Center).padding(bottom = 220.dp).size(96.dp), tint = Color.White.copy(alpha = .6f))
            AndroidView(
                factory = { PlayerView(it).apply { useController = false; setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER); this.player = player } },
                update = { it.player = player }, onRelease = { it.player = null },
                modifier = Modifier.fillMaxSize().graphicsLayer { translationY = drag; scaleX = zoom(); scaleY = zoom() }
                    .then(if (media.alt.isBlank()) Modifier else Modifier.semantics { contentDescription = media.alt }),
            )
            if (onTv) OnTvCover()
        }) {
            if (!small) VideoControls(
                video,
                fullscreen = true,
                onLeave = close,
                leaveIcon = Icons.Rounded.Close,
                leaveLabel = "Close",
                stay = media.audio || menu || casting || failed || onTv,
                padding = WindowInsets.safeDrawing.asPaddingValues(),
                onVisible = { controls = it },
                top = {
                    CastButton { casting = it }
                    if (window.canShrink && !media.audio && !onTv) ControlButton(Icons.Rounded.PictureInPictureAlt, "Small window") { window.shrink() }
                    ControlButton(Icons.AutoMirrored.Rounded.OpenInNew, "Open original post") { player.pause(); window.playing(shrinks = false, playing = false); openOriginalMedia(context, originalUrl) }
                },
                bottom = { poke ->
                    // These are the phone's own; a TV has its remote.
                    if (!onTv) {
                        ControlButton(if (silent) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, if (silent) "Unmute" else "Mute") { silent = !silent; if (!media.loop) videosMuted = silent; poke() }
                        if (tracks.containsType(C.TRACK_TYPE_TEXT)) ControlButton(if (captions) Icons.Rounded.ClosedCaption else Icons.Rounded.ClosedCaptionDisabled, if (captions) "Turn off captions" else "Turn on captions") { captions = !captions; poke() }
                        Box {
                            ControlButton(Icons.Rounded.Settings, "Speed and quality") { menu = true }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                PlayerMenu(player, tracks, speed, onSpeed = { speed = it; menu = false }, onDone = { menu = false })
                            }
                        }
                    }
                    if (!media.audio && activity != null) ControlButton(Icons.Rounded.ScreenRotation, "Turn the screen") {
                        val wide = context.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                        activity.requestedOrientation = if (wide) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        poke()
                    }
                },
            )
        }
        // The button in the middle tries again.
        if (failed && !small && !onTv) Text(
            "This stream could not be played. Try again or open the original post.", color = Color.White,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp).padding(bottom = 200.dp),
        )
        if (small && here.waiting) CircularProgressIndicator(color = Color.White)
    }
}

@Composable
private fun PlayerMenu(player: ExoPlayer, tracks: Tracks, speed: Float, onSpeed: (Float) -> Unit, onDone: () -> Unit) {
    @Composable
    fun choice(label: String, selected: Boolean, localise: Boolean = false, onClick: () -> Unit) = DropdownMenuItem(
        text = { Text(label, localise = localise, fontWeight = if (selected) FontWeight.Bold else null) },
        trailingIcon = if (selected) { { Icon(Icons.Rounded.Check, "Selected") } } else null, onClick = onClick,
    )
    MenuHeading("Speed")
    listOf(.5f, 1f, 1.25f, 1.5f, 2f).forEach { s -> choice((if (s % 1f == 0f) "${s.toInt()}" else "$s") + "×", s == speed) { onSpeed(s) } }
    // The sizes this video comes in; most of Bluesky's have two or three.
    val group = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO } ?: return
    val sizes = (0 until group.length).filter { group.isTrackSupported(it) }.map { it to group.getTrackFormat(it) }
        .filter { it.second.height > 0 }.sortedByDescending { it.second.height }.distinctBy { it.second.height }
    if (sizes.size < 2) return
    val chosen = player.trackSelectionParameters.overrides[group.mediaTrackGroup]?.trackIndices?.firstOrNull()
    fun choose(track: Int?) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .apply { if (track != null) setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, track)) }.build()
        onDone()
    }
    HorizontalDivider()
    MenuHeading("Quality")
    choice("Automatic", chosen == null, localise = true) { choose(null) }
    sizes.forEach { (track, format) -> choice("${minOf(format.height, format.width.takeIf { it > 0 } ?: format.height)}p", chosen == track) { choose(track) } }
}

@Composable
private fun MenuHeading(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
}

private fun player(context: Context, media: PlayableMedia): ExoPlayer {
    return VideoLoading.player(context).apply {
        setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
        setHandleAudioBecomingNoisy(true)
        repeatMode = if (media.loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        media.source(VideoLoading.saving(context))?.let {
            setMediaItem(MediaItem.Builder().setUri(it.url).setMimeType(it.mimeType).build())
            prepare()
            playWhenReady = true
        }
    }
}
