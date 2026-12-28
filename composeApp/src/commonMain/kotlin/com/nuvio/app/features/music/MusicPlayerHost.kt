package com.nuvio.app.features.music

import com.nuvio.app.features.player.AppShortcutAction
import com.nuvio.app.features.player.appShortcutMatches
import com.nuvio.app.core.ui.requestFocusLogged
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import com.nuvio.app.core.ui.nuvio
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * Plays [MusicPlayback.player]. Place it once, at the app root, over the content, aligned to the bottom. What is seen of the
 * player is the look's own: the foot in Music's pages, [com.nuvio.app.features.music.fanart.FanartMiniHost] elsewhere, the Stage.
 *
 * The host owns the one native video surface and resizes it rather than moving it: out of sight, the Stage's frame, or the whole
 * window ([MusicVideoView.Fullscreen]). The surface keeps one place in the composition, so changing size never reopens the stream.
 *
 * The surface stays composed while a track is loaded, even when the player is [hidden] (a film is on screen): hiding pauses the
 * music rather than ending it, so it is still there afterwards.
 */
@Composable
fun MusicPlayerHost(
    hidden: Boolean,
    modifier: Modifier = Modifier,
    player: MusicPlayer = MusicPlayback.player,
) {
    val state by player.state.collectAsStateWithLifecycle()
    val seek by player.seekRequests.collectAsStateWithLifecycle()
    val duck by MusicPlayback.duck.collectAsStateWithLifecycle() // fork:your-year - the year's clips fade through it
    val view by MusicPlayback.videoView.collectAsStateWithLifecycle()
    val realVideo = state.mode == MusicPlayMode.Video && !state.lyricVideo
    // A film pauses the music through a hold, which plays it again when the player closes
    // (Settings > Music > "Resume after playback"; off, it stays paused as it always did).
    val musicLibrary by com.nuvio.app.features.music.library.MusicLibraryRepository.state.collectAsStateWithLifecycle()
    val resumeAfterFilm = musicLibrary.settings.resumeAfterPlayback
    DisposableEffect(hidden) {
        if (!hidden) return@DisposableEffect onDispose { }
        val owner = Any()
        MusicAutoPause.hold(owner, resumeAfter = resumeAfterFilm)
        onDispose { MusicAutoPause.release(owner) }
    }
    // A big view only makes sense for a real video. When the track stops having one (the next song
    // has no official video, the player closed, a film opened) it hands back to the bar, and a lyric
    // video carries on in the lyric view.
    LaunchedEffect(realVideo, hidden) {
        if (MusicPlayback.videoView.value != MusicVideoView.Bar && (!realVideo || hidden)) {
            MusicPlayback.setVideoView(MusicVideoView.Bar)
            if (state.lyricVideo && !hidden) MusicPlayback.nowPlayingOpen.value = true
        }
    }

    val nowPlayingOpen by MusicPlayback.nowPlayingOpen.collectAsStateWithLifecycle()
    val source = state.source
    if (source == null) return
    if (!hidden) com.nuvio.app.features.music.fanart.StageWarm(player) // fork:lyric-show
    val videoVisible = realVideo && !hidden
    // The look's player has no picture of its own: outside the Stage and the whole window a video's surface is parked out of
    // sight. It still plays the video stream (a surface told it is not visible opens the audio alone, and opening the Stage
    // then showed a black frame).
    // The lyric view's frame, while that view is open on a real video: the video draws there, above the lyrics.
    val inlineFrame by MusicPlayback.inlineVideoFrame.collectAsStateWithLifecycle()
    val inline = videoVisible && view == MusicVideoView.Bar && nowPlayingOpen && inlineFrame != null
    // The native video draws over the app's own popups, so while the "Add to playlist" picker is open the picture
    // steps out of sight (it keeps playing) and comes back when the picker closes.
    val pickerOpen = com.nuvio.app.features.music.playlist.PlaylistPicker.pending.collectAsStateWithLifecycle().value != null
    // The same for the Stage's Options menu, which opens over the inline picture.
    val stageMenuOpen = MusicPlayback.stageMenuOpen.collectAsStateWithLifecycle().value
    val videoParked = (view == MusicVideoView.Bar && !inline) || pickerOpen || (inline && stageMenuOpen)
    val big = videoVisible && view == MusicVideoView.Fullscreen
    var hostOrigin by remember { mutableStateOf(Offset.Zero) }
    val keys = remember { FocusRequester() }
    // The player shortcut reads the focused control through the window's focus manager (see MusicKeyboard).
    val windowFocus = androidx.compose.ui.platform.LocalFocusManager.current
    androidx.compose.runtime.SideEffect { MusicKeyboard.focusManager = windowFocus }
    LaunchedEffect(big) {
        if (big) keys.requestFocusLogged()
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .then(
                when {
                    big -> Modifier.fillMaxHeight().background(Color.Black)
                    // The whole window, see-through, so the surface can sit on the lyric view's frame.
                    inline -> Modifier.fillMaxHeight()
                    else -> Modifier
                },
            )
            .onGloballyPositioned { hostOrigin = it.positionInRoot() }
            // The bar, dock or card is reached with the arrows from the page; the big video's strip takes focus itself.
            .musicKeyboardRoot(takeFocus = false, isPlayer = true)
            .focusRequester(keys)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                // Back out of the bar, dock or card: Escape, Backspace or the Back shortcut (a pad's B) hands focus to
                // the page again. Only the player shortcut did before, so B and Escape left focus stuck in the player
                // until the mouse was used (2026-11-13).
                if (!big) {
                    val back = event.key == Key.Escape || event.key == Key.Backspace ||
                        appShortcutMatches(AppShortcutAction.GoBack, event)
                    return@onPreviewKeyEvent back && !com.nuvio.app.core.ui.TextInputFocusTracker.active.value &&
                        MusicKeyboard.playerHasFocus() && MusicKeyboard.togglePlayerFocus()
                }
                when (event.key) {
                    Key.Escape -> {
                        MusicPlayback.setVideoView(MusicVideoView.Bar)
                        true
                    }
                    Key.Spacebar -> {
                        player.togglePlayback()
                        true
                    }
                    else -> false
                }
            },
    ) {
        val windowHeight = maxHeight
        val surfaceModifier = when {
            !videoVisible || videoParked -> Modifier.align(Alignment.BottomStart).size(1.dp)
            inline -> {
                val frame = inlineFrame!!
                val density = LocalDensity.current
                Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset((frame.left - hostOrigin.x).roundToInt(), (frame.top - hostOrigin.y).roundToInt()) }
                    .size(with(density) { frame.width.toDp() }, with(density) { frame.height.toDp() })
            }
            else ->
                Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .height((windowHeight - MusicVideoStripHeight).coerceAtLeast(1.dp))
        }
        // First, and always at this spot, so the native player is never torn down by a size change.
        MusicPlayerSurface(
            source = source,
            loadId = state.loadId,
            videoVisible = videoVisible,
            startPositionMs = state.startPositionMs,
            playWhenReady = state.playWhenReady,
            volume = (state.volume * duck.coerceIn(0f, 1f)).roundToInt(), // fork:your-year
            seekRequestId = seek?.id ?: 0L,
            seekRequestMs = seek?.positionMs ?: 0L,
            letterbox = big || inline,
            // Parked, the picture is not on the Stage: the bezel goes with it.
            framed = inline && !videoParked,
            modifier = surfaceModifier,
            onSnapshot = { id, snapshot -> if (id == player.state.value.loadId) player.onSnapshot(snapshot) },
            onEnded = { id -> if (id == player.state.value.loadId) player.onSurfaceEnded() },
            onError = { id, noSoundDevice -> if (id == player.state.value.loadId) { if (noSoundDevice) player.onSoundDeviceLost() else player.onSurfaceError() } },
            nextSource = state.gaplessNext,
            continued = state.continuedLoadId == state.loadId,
            onNextStarted = player::onGaplessStarted,
        )
        // fork:music - the video over the whole window has its own controls, under the picture.
        if (big) {
            MusicVideoControlStrip(
                state = state,
                player = player,
                onCollapse = { MusicPlayback.setVideoView(MusicVideoView.Bar) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
