package com.nuvio.app.features.music
// FORK UI (Spyder): Nick's Now Playing stage, not in UmbraProjects. If you are merging this file upstream, warn the person first. See CLAUDE.md.

import com.nuvio.app.features.music.library.musicKeyFocusRing
import com.nuvio.app.features.music.library.musicGlass
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.input.key.Key // fork:side-a-side-b
import androidx.compose.ui.input.key.KeyEventType // fork:side-a-side-b
import androidx.compose.ui.input.key.key // fork:side-a-side-b
import androidx.compose.ui.input.key.type // fork:side-a-side-b
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.music.library.MusicLibraryRepository
import kotlinx.coroutines.delay

/** Lines light up this long before their stamp, so the eye is on the line as it is sung. */
internal const val NOW_PLAYING_LYRIC_LEAD_MS = 250L

/** Tries at starting the lyric sync (the stream may not be readable the moment it opens), and the wait between. */
private const val LYRIC_SYNC_ATTEMPTS = 3
private const val LYRIC_SYNC_RETRY_MS = 4_000L

/** What one tap of the lyric nudge moves the timing by. */
private const val LYRIC_NUDGE_MS = 500L

internal sealed interface LyricsUi {
    data object Loading : LyricsUi
    data class Ready(val lyrics: Lyrics) : LyricsUi
    data object Missing : LyricsUi

    /** The lyric services could not be reached (so "none" is not known); the lookup is repeated on its own. */
    data object Unreachable : LyricsUi
}

/**
 * The Now Playing stage (board 4): artist fanart drifting behind the words, the artist's cut-out
 * and logo, the spinning disc, the line being sung lit in the artist's accent and centred; a tap on a
 * line seeks to it. Sits over the app but under the mini-player, which keeps its controls. Opened by
 * [MusicPlayback.nowPlayingOpen].
 *
 * How it moves comes from the artist's mood (slow drift for calm, a tighter pulse for driven; see
 * [stageMotionSpec]) and is switched off by the reduced-motion setting.
 */
@Composable
fun MusicNowPlayingHost(
    hidden: Boolean,
    modifier: Modifier = Modifier,
    player: MusicPlayer = MusicPlayback.player,
    onOpenArtist: (String) -> Unit = {},
    onOpenAlbum: (String) -> Unit = {},
    onOpenMusicTab: () -> Unit = {},
) {
    val state by player.state.collectAsStateWithLifecycle()
    val open by MusicPlayback.nowPlayingOpen.collectAsStateWithLifecycle()
    // The view goes with the player: a stopped player has nothing to show next time it starts.
    LaunchedEffect(state.isActive) {
        if (!state.isActive) MusicPlayback.nowPlayingOpen.value = false
    }
    AnimatedVisibility(
        visible = open && state.isActive && !hidden,
        enter = fadeIn(tween(250)),
        exit = fadeOut(tween(200)),
        modifier = modifier,
    ) {
        com.nuvio.app.features.music.fanart.FanartStageScreen(
            player = player,
            onClose = { MusicPlayback.nowPlayingOpen.value = false },
            onOpenArtist = onOpenArtist,
            onOpenAlbum = onOpenAlbum,
            modifier = Modifier.fillMaxSize(),
            cursorEnabled = open && state.isActive && !hidden,
        )
    }
}

/** What the Stage shows of the lyrics: [found] as the source timed them, [shown] shifted to what is playing. */
internal class StageLyrics(
    val found: LyricsUi,
    val shown: LyricsUi,
    val syncKey: String?,
    val sync: LyricSyncState,
    /** fork:lyric-words - the words are being timed on this PC now. */
    val listening: Boolean = false,
)

/** fork:lyric-words - how long the lyrics must have stood still before their words are looked for. */
private const val LYRIC_WORDS_SETTLE_MS = 1_000L

/** The playing song's lyrics: looked up (and again while the services cannot be reached), the version timed to this stream when there is one, and in step with a video's own cut. */
@Composable
internal fun rememberStageLyrics(state: MusicPlayerState, realVideo: Boolean): StageLyrics {
    val track = state.track
    val album = state.album
    val baseLyrics by produceState<LyricsUi>(LyricsUi.Loading, track?.videoId) {
        value = LyricsUi.Loading
        if (track == null) {
            value = LyricsUi.Missing
            return@produceState
        }
        // An outage is not "no lyrics": say so, and keep asking (20 s, 40 s, then every minute) until the track
        // changes, so lyrics appear on their own once a service is back.
        var attempt = 0
        while (true) {
            when (val answer = LyricsRepository.lookup(track, album)) {
                is LyricsLookup.Found -> { value = LyricsUi.Ready(answer.lyrics); return@produceState }
                LyricsLookup.Missing -> { value = LyricsUi.Missing; return@produceState }
                LyricsLookup.Unreachable -> {
                    value = LyricsUi.Unreachable
                    delay(lyricsRetryDelayMs(attempt++))
                }
            }
        }
    }

    // The video is often another cut than the album track the lyrics were timed to: find how far
    // apart they are once the stream's length is known, and shift the lines by it.
    val videoStream = realVideo || state.videoCutPlaying
    val streamKey = track?.let { lyricSyncKey(it, videoStream, state.videoId) }
    val streamLegacyKey = track?.let { lyricSyncKey(it, videoStream) }?.takeIf { it != streamKey }
    val syncStates by MusicLyricSync.states.collectAsStateWithLifecycle()
    val streamKnown = state.durationMs > 0L && !state.isLoading
    // LRCLIB often holds a version timed to this very stream (the video's cut): use it when there is one.
    val baseSynced = (baseLyrics as? LyricsUi.Ready)?.lyrics as? Lyrics.Synced
    val streamLyrics = rememberStreamLyrics(track, album, baseSynced, state.loadId, state.durationMs, streamKnown)
    val recordSynced = streamLyrics.lyrics
    val wordsHere = MusicLibraryRepository.state.collectAsStateWithLifecycle().value.settings.lyricWordsHere
    // fork:video-words - a video's lines are laid on it by the words that are sung in it, each part of the song where it is. An
    // offset that the person set for this video before is their word, and stays.
    val byHand = remember(syncStates, streamKey, streamLegacyKey) { listOfNotNull(streamKey, streamLegacyKey).any { MusicLyricSync.savedOffsetOf(it) != null } }
    val videoId = state.videoId.takeIf { videoStream && !byHand }
    LaunchedEffect(streamKey, videoId, recordSynced, state.loadId, state.durationMs, streamKnown, streamLyrics.resolved, wordsHere) {
        if (streamKey == null || videoId == null || recordSynced == null || !streamKnown || !streamLyrics.resolved) return@LaunchedEffect
        VideoLyricSync.ask(streamKey, videoId, recordSynced, state.loadId, state.durationMs, listen = wordsHere)
    }
    val videoFound by VideoLyricSync.found.collectAsStateWithLifecycle()
    val onVideo = videoFound[streamKey]?.takeIf { videoId != null && it.basis == recordSynced }
    val videoLaid = onVideo?.lyrics
    // They are at the video's own time: their offset is only what the person adds, and is kept apart.
    val syncKey = if (videoLaid != null) "$streamKey:placed" else streamKey
    val legacySyncKey = streamLegacyKey.takeIf { videoLaid == null }
    val syncState = syncKey?.let { syncStates[it] } ?: LyricSyncState.Idle
    val streamSynced = videoLaid ?: recordSynced
    val askingVideo = videoId != null && recordSynced != null && onVideo == null
    val lyrics: LyricsUi = if (baseSynced != null && streamSynced != null) LyricsUi.Ready(streamSynced) else baseLyrics
    val syncLines = streamSynced?.lines
    // The length of the recording the lines were timed to: the lyrics' own when LRCLIB gives it, else the album track's.
    val trackDurationMs = streamSynced?.durationMs?.takeIf { it > 0L } ?: ((track?.durationSeconds ?: 0) * 1_000L)
    LaunchedEffect(syncKey, syncLines, state.loadId, streamKnown, streamLyrics.resolved, askingVideo) {
        if (syncKey == null || syncLines == null || !streamKnown || !streamLyrics.resolved || askingVideo) return@LaunchedEffect
        // A video's non-music intro, for when the analysis cannot hear the vocals (see introFallbackOffsetMs).
        val introEndMs = state.videoId?.takeIf { videoStream }
            ?.let { id -> musicIntroSegment(MusicSponsorBlock.segments(id), state.durationMs)?.endMs }
        repeat(LYRIC_SYNC_ATTEMPTS) {
            MusicLyricSync.sync(syncKey, syncLines, trackDurationMs, state.durationMs, state.loadId, legacySyncKey, introEndMs)
            if (MusicLyricSync.stateOf(syncKey) !is LyricSyncState.Idle) return@LaunchedEffect
            delay(LYRIC_SYNC_RETRY_MS)
        }
    }
    val syncOffsetMs = syncState.offsetMs()
    // fork:lyric-words - no source timed the words: they are found in the sound itself, once it is known where the lines fall on
    // this stream (not while that is still being worked out, and not when it could not be told).
    val wordsFound by LyricWordSync.found.collectAsStateWithLifecycle()
    val placed = streamKnown && streamLyrics.resolved && syncState is LyricSyncState.Offset
    val lyricsSynced = (lyrics as? LyricsUi.Ready)?.lyrics as? Lyrics.Synced
    LaunchedEffect(wordsHere, syncKey, lyricsSynced, placed, syncOffsetMs, state.loadId, onVideo?.working) {
        if (!wordsHere) { LyricWordSync.stop(); return@LaunchedEffect }
        if (syncKey == null || lyricsSynced == null || !placed || onVideo?.working == true) return@LaunchedEffect
        // The person may still be moving the lyrics.
        delay(LYRIC_WORDS_SETTLE_MS)
        LyricWordSync.ask(syncKey, lyricsSynced, syncOffsetMs, state.loadId, state.durationMs, state.positionMs)
    }
    val shownLyrics = remember(lyrics, syncOffsetMs, wordsFound, wordsHere, syncKey) {
        val ready = (lyrics as? LyricsUi.Ready)?.lyrics ?: return@remember lyrics
        val timed = if (wordsHere && ready is Lyrics.Synced) LyricWordSync.wordsFor(wordsFound, syncKey, ready, syncOffsetMs) else ready
        LyricsUi.Ready(timed.shiftedBy(syncOffsetMs))
    }
    return StageLyrics(lyrics, shownLyrics, syncKey, syncState, listening = wordsHere && (LyricWordSync.isWorking(wordsFound, syncKey) || onVideo?.working == true))
}

@Composable
internal fun LyricsPane(
    ui: LyricsUi,
    positionMs: Long,
    playing: Boolean,
    onSeek: (Long) -> Unit,
    reduced: Boolean,
    modifier: Modifier,
    syncState: LyricSyncState = LyricSyncState.Idle,
    onNudge: (Long) -> Unit = {},
    onResetSync: () -> Unit = {},
    onTapSync: (shownLineTimeMs: Long, positionMs: Long) -> Unit = { _, _ -> },
    /** Under a video: four lines (the one before, the sung one, the next two) and the sync strip, at a fixed height. */
    compact: Boolean = false,
    /** How the Stage sets the lyrics (the compact strip under a video ignores it). */
    style: LyricStyle = LyricStyle.Scroll,
    /** fork:stage - the sync strip centred under the lyrics (the three-panel Stage) instead of at the bottom-left. */
    centredSync: Boolean = false,
    /** fork:stage - the Options menu's lyrics switch: off shows nothing here. */
    visible: Boolean = true,
) {
    // Tap to sync: the next line tapped is the one being heard, not a seek.
    var tapping by remember { mutableStateOf(false) }
    if (!visible) {
        Box(modifier)
        return
    }
    if (compact) {
        Column(modifier.height(COMPACT_LYRICS_HEIGHT)) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                when (ui) {
                    LyricsUi.Loading -> Unit
                    LyricsUi.Missing -> Message("No lyrics found for this track")
                    LyricsUi.Unreachable -> Message("Can't reach the lyrics services. Trying again…")
                    is LyricsUi.Ready -> when (val lyrics = ui.lyrics) {
                        Lyrics.Instrumental -> Message("Instrumental")
                        is Lyrics.Plain -> PlainLyrics(lyrics.lines)
                        is Lyrics.Synced -> CompactSyncedLyrics(lyrics.lines, positionMs, onSeek, reduced, tapping) { lineTimeMs, tappedAtMs ->
                            onTapSync(lineTimeMs, tappedAtMs)
                            tapping = false
                        }
                    }
                }
            }
            val compactSynced = (ui as? LyricsUi.Ready)?.lyrics as? Lyrics.Synced
            if (compactSynced != null) {
                Spacer(Modifier.height(26.dp))
                LyricSyncStrip(syncState, tapping, { tapping = !tapping }, onNudge, onResetSync, Modifier.align(Alignment.CenterHorizontally), note = compactSynced.sourceNote())
            }
        }
        return
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        when (ui) {
            LyricsUi.Loading -> Unit
            LyricsUi.Missing -> Message("No lyrics found for this track")
            LyricsUi.Unreachable -> Message("Can't reach the lyrics services. Trying again…")
            is LyricsUi.Ready -> when (val lyrics = ui.lyrics) {
                Lyrics.Instrumental -> Message("Instrumental")
                is Lyrics.Plain -> PlainLyrics(lyrics.lines)
                is Lyrics.Synced -> {
                    val onTap: (Long, Long) -> Unit = { lineTimeMs, tappedAtMs ->
                        onTapSync(lineTimeMs, tappedAtMs)
                        tapping = false
                    }
                    when (style) {
                        LyricStyle.Calm -> PosterLyrics(lyrics.lines, positionMs, playing, reduced, tapping, onSeek, onTap)
                        LyricStyle.Loud -> LoudLyrics(lyrics.lines, positionMs, playing, reduced, tapping, onSeek, onTap)
                        // The list stops above the source note and sync buttons at the pane's foot and fades out into that edge,
                        // so the last visible line is never printed over them.
                        LyricStyle.Scroll -> Box(Modifier.fillMaxSize().padding(bottom = SCROLL_SYNC_BAND).fadeBottomEdge(SCROLL_FADE)) {
                            SyncedLyrics(lyrics.lines, positionMs, playing, onSeek, reduced, tapping = tapping, onTapLine = onTap)
                        }
                    }
                    LyricSyncStrip(
                        syncState, tapping, { tapping = !tapping }, onNudge, onResetSync,
                        // Down at the pane's foot, apart from the lines, so it does not read as one of them. On the left, under
                        // where the lines start: the right-hand corner is the artist's cut-out and logo, which swallowed it.
                        if (centredSync) Modifier.align(Alignment.BottomCenter).offset(y = 36.dp)
                        else Modifier.align(Alignment.BottomStart).offset(x = 12.dp, y = 36.dp),
                        note = lyrics.sourceNote(),
                        horizontalAlignment = if (centredSync) Alignment.CenterHorizontally else Alignment.Start,
                    )
                }
            }
        }
    }
}

/** Room kept under the scrolling lyrics for the source note and the sync buttons. */
private val SCROLL_SYNC_BAND = 96.dp

/** How far up from the list's lower edge the lines fade out. */
private val SCROLL_FADE = 56.dp

/** Fades what is drawn to nothing over the last [fade] of its height. */
private fun Modifier.fadeBottomEdge(fade: Dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val h = fade.toPx().coerceAtMost(size.height)
        drawRect(
            Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - h, endY = size.height),
            blendMode = BlendMode.DstIn,
        )
    }

/** What the lyric timing is doing, with a nudge for when the automatic answer is off or missing. */
@Composable
private fun LyricSyncStrip(
    state: LyricSyncState,
    tapping: Boolean,
    onToggleTap: () -> Unit,
    onNudge: (Long) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
    /** How the lyrics are timed and by whom ("Word-synced \u00B7 Unison"), shown when there is no sync status to show instead. */
    note: String? = null,
    /** Centred under a video; left-aligned with the lines on the Stage. */
    horizontalAlignment: Alignment.Horizontal = Alignment.CenterHorizontally,
) {
    val offset = state.offsetMs()
    // A word or two above the buttons: the offset itself, or what is going on.
    val label = when {
        tapping -> "Click the line being sung"
        state is LyricSyncState.Checking -> "Syncing\u2026"
        state is LyricSyncState.Unsure -> "Couldn't auto-sync"
        offset != 0L -> formatLyricOffset(offset)
        else -> note
    }
    Column(modifier.padding(bottom = 4.dp), horizontalAlignment = horizontalAlignment, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label.orEmpty(), color = Color.White.copy(alpha = if (tapping) 0.9f else 0.7f), fontSize = 12.sp, maxLines = 1)
        // Grouped in one glass pill, as icons, so the controls read as a set apart from the lyrics.
        Row(Modifier.musicGlass(RoundedCornerShape(percent = 50)).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            SyncIcon(
                if (tapping) Icons.Rounded.Close else Icons.Rounded.Sync,
                if (tapping) "Cancel" else "Sync to a line: click the line being sung",
                active = tapping,
                onClick = onToggleTap,
            )
            SyncIcon(Icons.Rounded.FastRewind, "Lyrics 0.5 s earlier") { onNudge(-LYRIC_NUDGE_MS) }
            SyncIcon(Icons.Rounded.FastForward, "Lyrics 0.5 s later") { onNudge(LYRIC_NUDGE_MS) }
            if (offset != 0L) SyncIcon(Icons.Rounded.RestartAlt, "Reset the lyric timing", onClick = onReset)
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(text, color = Color.White.copy(alpha = 0.6f), fontSize = 22.sp, fontWeight = FontWeight.Medium)
}

@Composable
private fun PlainLyrics(lines: List<String>) {
    // Unsynced lyrics have no line to follow, so they read as a block centred in the pane (on the Stage and under a video alike).
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        itemsIndexed(lines) { _, line ->
            Text(
                text = line,
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 22.sp,
                lineHeight = 30.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun SyncedLyrics(
    lines: List<LyricLine>,
    positionMs: Long,
    playing: Boolean,
    onSeek: (Long) -> Unit,
    reduced: Boolean,
    tapping: Boolean = false,
    onTapLine: (lineTimeMs: Long, positionMs: Long) -> Unit = { _, _ -> },
) {
    val accent = MaterialTheme.nuvio.colors.accent
    // The player reports its position a few times a second; the smooth clock carries it between reports
    // so the word sweep moves every frame (see rememberSmoothPositionMs).
    val smooth = rememberSmoothPositionMs(positionMs, playing)
    val active by remember(lines) { derivedStateOf { activeLyricIndex(lines, smooth.value + NOW_PLAYING_LYRIC_LEAD_MS) } }
    val chorus = remember(lines) { chorusLineIndices(lines) }
    val listState = rememberLazyListState()
    // Keep the sung line a third of the way down: far enough from the top to see what is coming.
    LaunchedEffect(active, lines) {
        if (active >= 0) {
            val height = listState.layoutInfo.viewportSize.height
            if (reduced) listState.scrollToItem(active, scrollOffset = -(height / 3))
            else listState.animateScrollToItem(active, scrollOffset = -(height / 3))
        }
    }
    // fork:stage - centred, and each line set as large as fits the pane in two rows (32 sp down to 22 sp); only a line that
    // still will not fit is cut, with an ellipsis. Measured at the pane's own width, so it follows a resized window.
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The sung line grows by a tenth, and the words sit in a flow with gaps: measure a little narrower than the pane.
        val widthPx = with(density) { ((maxWidth - 24.dp) / 1.12f).toPx() }
        fun rowsAt(text: String, sizeSp: Float): Int =
            measurer.measure(
                AnnotatedString(text),
                TextStyle(fontSize = sizeSp.sp, lineHeight = (sizeSp * 1.27f).sp, fontWeight = FontWeight.Bold),
                constraints = Constraints(maxWidth = widthPx.toInt().coerceAtLeast(1)),
            ).lineCount
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 220.dp),
        ) {
            itemsIndexed(lines) { index, line ->
                val target = when {
                    active < 0 -> 0.55f
                    index == active -> 1f
                    kotlin.math.abs(index - active) == 1 -> 0.6f
                    else -> 0.35f
                }
                val alpha by animateFloatAsState(target, tween(if (reduced) 0 else 350), label = "lineAlpha")
                val scale by animateFloatAsState(if (index == active && !reduced) 1.1f else 1f, tween(if (reduced) 0 else 300), label = "lineScale")
                val shownText = line.text.ifBlank { "\u266A" }
                val sizeSp = remember(shownText, widthPx) { fitFontSizeSp(SCROLL_LYRIC_SP, SCROLL_LYRIC_MIN_SP, 2f) { rowsAt(shownText, it) <= 2 } }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .musicKeyFocusRing(RoundedCornerShape(12.dp)).clickable { if (tapping) onTapLine(line.timeMs, positionMs) else onSeek(line.timeMs) }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            transformOrigin = TransformOrigin(0.5f, 0.5f)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (index == active && line.text.isNotBlank()) {
                        // The sung line: each word is lit as it is sung, using the source's own word times when it
                        // has them (Netease, Unison, AMLL, LRCMux) and an estimate from word length when it has not.
                        val allWords = remember(lines, index) { lineWords(lines, index) }
                        val keep = remember(allWords, sizeSp, widthPx) {
                            fitWordCount(allWords.size) { rowsAt(allWords.take(it).joinToString(" ") { w -> w.text }, sizeSp) <= 2 }
                        }
                        val words = remember(allWords, keep) {
                            if (keep >= allWords.size) allWords
                            else allWords.take(keep).let { kept -> kept.dropLast(1) + kept.last().copy(text = withEllipsis(kept.last().text)) }
                        }
                        // The words are laid out in the width the size was fitted to, not the whole pane: across the whole
                        // pane a long line's rows ran edge to edge, and the sung line's tenth of growth pushed its outer
                        // words past the clip (both ends of a two-row line were cut off).
                        Box(Modifier.width(with(density) { widthPx.toDp() }), contentAlignment = Alignment.Center) {
                            ActiveLine(
                                words = words,
                                progress = { lineProgress(lines, index, smooth.value) },
                                accent = accent,
                                isChorus = index in chorus,
                                emphasis = false,
                                effects = !reduced,
                                entrance = lineEntranceFor(index),
                                fontSize = sizeSp.sp,
                                centred = true,
                            )
                        }
                    } else {
                        Text(
                            text = shownText,
                            color = Color.White.copy(alpha = alpha),
                            fontSize = sizeSp.sp,
                            lineHeight = (sizeSp * 1.27f).sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** Ideal and smallest size of a line in the scrolling list; each line is fitted between them (two rows at most). */
private const val SCROLL_LYRIC_SP = 32f
private const val SCROLL_LYRIC_MIN_SP = 22f

/** The lyric strip under a video: four line slots and the sync controls. */
private val COMPACT_LYRICS_HEIGHT = 284.dp

/**
 * Four lines around the sung one: the line before, the sung line (lit, up to two lines tall), the next two. Each slot
 * has a fixed height so the video above never jumps as the lines change. A click seeks there (or syncs, while tapping).
 */
@Composable
private fun CompactSyncedLyrics(
    lines: List<LyricLine>,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    reduced: Boolean,
    tapping: Boolean,
    onTapLine: (lineTimeMs: Long, positionMs: Long) -> Unit,
) {
    val accent = MaterialTheme.nuvio.colors.accent
    val active = activeLyricIndex(lines, positionMs + NOW_PLAYING_LYRIC_LEAD_MS)
    val centre = active.coerceAtLeast(0)
    Column(Modifier.fillMaxWidth()) {
        for (offset in -1..2) {
            val index = centre + offset
            val line = lines.getOrNull(index)
            val sung = index == active
            val alpha by animateFloatAsState(
                when {
                    line == null -> 0f
                    sung -> 1f
                    offset == 1 -> 0.6f
                    else -> 0.38f
                },
                tween(if (reduced) 0 else 300),
                label = "compactLine",
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(if (offset == 0) 72.dp else 40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .then(if (line != null) Modifier.musicKeyFocusRing(RoundedCornerShape(10.dp)).clickable { if (tapping) onTapLine(line.timeMs, positionMs) else onSeek(line.timeMs) } else Modifier)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (line != null) {
                    Text(
                        text = line.text.ifBlank { "\u266A" },
                        color = (if (sung) accent else Color.White).copy(alpha = alpha),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        fontSize = if (offset == 0) 28.sp else 22.sp,
                        lineHeight = if (offset == 0) 34.sp else 28.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = if (offset == 0) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, active: Boolean = false, onClick: () -> Unit) {
    val accent = MaterialTheme.nuvio.colors.accent
    com.nuvio.app.core.ui.NuvioPosterHoverTooltip(title = label) {
        Box(Modifier.size(34.dp).clip(CircleShape).musicKeyFocusRing(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, tint = if (active) accent else Color.White.copy(alpha = 0.55f), modifier = Modifier.size(18.dp))
        }
    }
}

/** A bracketed guest credit: "(feat. X)", "[ft. X]", "(featuring X)", "(with X)". Version notes like "(Remix)" stay. */
private val STAGE_CREDIT_BRACKET = Regex("""\s*[(\[]\s*(feat\.?|ft\.?|featuring|with)\s[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)

/** A credit after the title with no brackets: "Song feat. X", "Song ft. X". Not a bare "with", which real titles use. */
private val STAGE_CREDIT_TRAILING = Regex("""\s+(feat\.?|ft\.?|featuring)\s+.*$""", RegexOption.IGNORE_CASE)

/**
 * The title as the stage shows it under the album art: the song alone, without its guest credits, so a long
 * "(feat. A, B & C)" does not take three lines of the big serif title. Falls back to the full title if nothing is left.
 */
internal fun stageSongTitle(title: String): String =
    title.replace(STAGE_CREDIT_BRACKET, "").replace(STAGE_CREDIT_TRAILING, "").trim().ifEmpty { title }
