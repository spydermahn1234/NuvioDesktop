// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.navigationKey
import com.nuvio.app.core.ui.requestFocusLogged
import com.nuvio.app.features.home.fanart.FanartArt
import com.nuvio.app.features.home.fanart.FanartClock
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartPicture
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.home.fanart.fanartLookOn
import com.nuvio.app.features.home.shelves.ShelfToneArea
import com.nuvio.app.features.music.ArtistPictures
import com.nuvio.app.features.music.MusicKeyboard
import com.nuvio.app.features.music.MusicPlayback
import com.nuvio.app.features.music.MusicPlayer
import com.nuvio.app.features.music.MusicPlayerState
import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.music.albumTitle
import com.nuvio.app.features.music.coverUrl
import com.nuvio.app.features.music.defaultMusicCatalog
import com.nuvio.app.features.music.identity.playingArtist
import com.nuvio.app.features.music.library.MusicAccountShelves
import com.nuvio.app.features.music.library.MusicLibraryRepository
import com.nuvio.app.features.music.library.MusicLikedSongs
import com.nuvio.app.features.music.rememberSmoothPositionMs
import com.nuvio.app.features.music.stageSongTitle
import com.nuvio.app.features.tonight.rememberTonightBright
import java.time.LocalTime
import kotlinx.coroutines.delay

/*
 * fork:fanart-mini - the player outside Music (Nick, Dec 23 2026, chosen from drawings: "pink line only", "the new page of
 * words"). At rest it is a pink line on the bottom edge of the screen; a song that starts says its name under the clock for a
 * few seconds. The music key, or a click on the line, opens a page over the artist's picture: the song, what can be done with it as words, and what
 * plays next. In Music itself the pages have their own foot, and the key goes to the Stage.
 */

internal object FanartMiniRules {
    /** How long a new song's name is there. */
    const val NAME_MS = 6_000L
    /** Songs of the queue that can be walked through, and how many of them are seen at once. */
    const val AHEAD = 40
    const val ROWS = 6

    enum class Word { Play, Next, Previous, Like, Queue, Stage }

    fun label(word: Word, playing: Boolean, liked: Boolean): String = when (word) {
        Word.Play -> if (playing) "Pause" else "Play"
        Word.Like -> if (liked) "Liked" else "Like"
        else -> word.name
    }

    /** [signedIn]: a heart needs the account. [ahead]: there is a queue to go to. */
    fun words(signedIn: Boolean, ahead: Boolean): List<Word> = Word.entries.filter { (it != Word.Like || signedIn) && (it != Word.Queue || ahead) }

    /** The first row of the queue that is seen, with row [at] in focus: it stays off the edges while there is more. */
    fun top(at: Int, size: Int): Int = (at - 2).coerceIn(0, (size - ROWS).coerceAtLeast(0))
}

/** The player outside Music, over the app's screens. [hidden]: a film is on. */
@Composable
internal fun FanartMiniHost(hidden: Boolean, player: MusicPlayer, modifier: Modifier = Modifier) {
    if (!fanartLookOn()) return
    val state by player.state.collectAsStateWithLifecycle()
    val pages by MusicPlayback.fanartPages.collectAsStateWithLifecycle()
    val stage by MusicPlayback.nowPlayingOpen.collectAsStateWithLifecycle()
    val open by MusicPlayback.miniOpen.collectAsStateWithLifecycle()
    val away = hidden || !state.isActive || pages > 0 || stage
    LaunchedEffect(away) { if (away) MusicPlayback.miniOpen.value = false }
    // The keyboard goes back to where it was, also when the Stage was opened from here and closes.
    LaunchedEffect(open, stage) {
        if (open || stage) return@LaunchedEffect
        delay(60)
        MusicKeyboard.comeBack()
    }
    var naming by remember { mutableStateOf(false) }
    LaunchedEffect(state.track?.videoId) {
        naming = state.track != null
        delay(FanartMiniRules.NAME_MS)
        naming = false
    }
    AnimatedVisibility(!away && !open, modifier, enter = fadeIn(tween(FanartMotion.FADE_MS)), exit = fadeOut(tween(FanartMotion.FADE_MS))) {
        FanartMiniLine(state, naming, onOpen = { MusicKeyboard.togglePlayerFocus() }, modifier = Modifier.fillMaxSize())
    }
    AnimatedVisibility(open && !away, modifier, enter = fadeIn(tween(FanartMotion.FADE_MS)), exit = fadeOut(tween(FanartMotion.FADE_MS))) {
        com.nuvio.app.core.ui.TabBackHandler { MusicPlayback.miniOpen.value = false }
        val catalog = remember { defaultMusicCatalog() }
        val account by MusicAccountShelves.state.collectAsStateWithLifecycle()
        val overrides by MusicLikedSongs.overrides.collectAsStateWithLifecycle()
        val next = remember(state.loadId, state.shuffled, state.repeat, state.trackIndex, state.hasNext) { player.upNext(FanartMiniRules.AHEAD) }
        val id = state.track?.videoId
        val liked = if (account.signedIn && id != null) MusicLikedSongs.isLiked(id, account.liked, overrides) else null
        // The picture the Stage has: it was looked up when the song began.
        val library by MusicLibraryRepository.state.collectAsStateWithLifecycle()
        val leftOut = library.settings.leftOutPictures
        var picture by remember { mutableStateOf<FanartPicture?>(null) }
        val artist = (state.track?.artists?.firstOrNull() ?: state.album?.artists?.firstOrNull())?.name
        LaunchedEffect(artist, state.coverUrl.takeIf { artist == null }, leftOut) {
            val known = playingArtist(state.track, state.album, MusicLibraryRepository.state.value)
            musicPictures(state.coverUrl, leftOut, { if (artist.isNullOrBlank()) ArtistPictures(emptyList()) else musicArtOf(artist, known, leftOut) }) { picture = it }
        }
        FanartMini(
            state = state, next = next, liked = liked, picture = picture,
            onWord = { word ->
                when (word) {
                    FanartMiniRules.Word.Play -> player.togglePlayback()
                    FanartMiniRules.Word.Next -> player.next()
                    FanartMiniRules.Word.Previous -> player.previous()
                    FanartMiniRules.Word.Like -> if (id != null && liked != null) MusicLikedSongs.toggle(catalog, id, liked)
                    FanartMiniRules.Word.Queue -> Unit
                    FanartMiniRules.Word.Stage -> MusicPlayback.nowPlayingOpen.value = true
                }
            },
            onSong = player::playUpNext, onSeek = player::seekTo, onVolume = { by -> player.setVolume((player.state.value.volume + by).coerceIn(0, 100)) },
            onClose = { MusicPlayback.miniOpen.value = false }, modifier = Modifier.fillMaxSize(),
        )
    }
}

/** A page 1920 wide with the look's type, [content] is given its height. */
@Composable
private fun MiniPage(modifier: Modifier, content: @Composable BoxScope.(height: Dp) -> Unit) {
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val unit = with(density) { maxWidth.toPx() } / 1920f
        if (unit <= 0f) return@BoxWithConstraints
        val height = (with(density) { maxHeight.toPx() } / unit).dp
        CompositionLocalProvider(LocalDensity provides Density(unit, 1f), LocalFanartFont provides fanartFontFamily()) {
            Box(Modifier.size(1920.dp, height).clipToBounds()) { content(height) }
        }
    }
}

private fun artistOf(state: MusicPlayerState): String =
    (state.track?.artists?.takeIf { it.isNotEmpty() } ?: state.album?.artists.orEmpty()).joinToString(", ") { it.name }

/** At rest: how far the song is, on the bottom edge. [naming]: and what it is, under the clock. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun FanartMiniLine(state: MusicPlayerState, naming: Boolean, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val position = rememberSmoothPositionMs(state.positionMs, state.isPlaying)
    var over by remember { mutableStateOf(false) }
    val name by animateFloatAsState(if (naming || over) 1f else 0f, tween(FanartMotion.ART_FADE_MS), label = "miniName")
    // Music that does not play is at half strength.
    val strength by animateFloatAsState(if (state.playWhenReady) 1f else 0.5f, tween(FanartMotion.FADE_MS), label = "miniLine")
    MiniPage(modifier) {
        if (name > 0f) Row(
            Modifier.align(Alignment.TopEnd).padding(top = 134.dp, end = 60.dp).widthIn(max = 1100.dp).graphicsLayer { alpha = name },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FanartText(stageSongTitle(state.track?.title.orEmpty()), 34, FontWeight.Black, FanartInk.Light, Modifier.weight(1f, fill = false), shadow = true)
            val artist = artistOf(state)
            if (artist.isNotBlank()) {
                FanartText("/", 34, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
                FanartText(artist, 34, FontWeight.Light, FanartInk.Light, Modifier.widthIn(max = 420.dp), shadow = true)
            }
        }
        Box(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().height(24.dp)
                .onPointerEvent(PointerEventType.Enter) { over = true }
                .onPointerEvent(PointerEventType.Exit) { over = false }
                .pointerInput(Unit) { detectTapGestures { onOpen() } },
        ) {
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).graphicsLayer { alpha = strength * 0.4f }.background(FanartInk.Light))
            Box(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().height(8.dp).graphicsLayer {
                    alpha = strength
                    scaleX = FanartMusicRules.progress(position.value, state.durationMs)
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }.background(FanartInk.Accent),
            )
        }
    }
}

/** Opened: the song, what can be done with it, and what is [next]. [liked] is null where there is no account. */
@Composable
internal fun FanartMini(
    state: MusicPlayerState,
    next: List<MusicTrack>,
    liked: Boolean?,
    picture: FanartPicture?,
    onWord: (FanartMiniRules.Word) -> Unit,
    onSong: (MusicTrack) -> Unit,
    onSeek: (Long) -> Unit,
    onVolume: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val words = FanartMiniRules.words(liked != null, next.isNotEmpty())
    var word by remember { mutableStateOf(FanartMiniRules.Word.Play) }
    val at = words.indexOf(word).coerceAtLeast(0)
    /** The song of the queue in focus; -1 while the words are. */
    var row by remember { mutableIntStateOf(-1) }
    val song = if (row < 0 || next.isEmpty()) -1 else FanartRules.clamp(row, next.size)
    var loud by remember { mutableIntStateOf(0) }
    LaunchedEffect(loud) {
        if (loud == 0) return@LaunchedEffect
        delay(1_800)
        loud = 0
    }
    fun play(i: Int) {
        next.getOrNull(i)?.let(onSong)
        row = -1
        word = FanartMiniRules.Word.Play
    }
    fun ok(w: FanartMiniRules.Word) {
        word = w
        if (w == FanartMiniRules.Word.Queue) row = 0 else onWord(w)
    }
    val root = remember { FocusRequester() }
    var backDown by remember { mutableStateOf(false) }
    // The key that opened the page comes up over it.
    var okDown by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf<Key?>(null) }
    fun onKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown && event.type != KeyEventType.KeyUp) return false
        val nav = event.navigationKey()
        val down = event.type == KeyEventType.KeyDown
        val repeat = down && pressed == event.key
        pressed = if (down) event.key else null
        if (event.key == Key.Back || nav == Key.Backspace || nav == Key.Escape) {
            if (down) backDown = true else if (backDown) {
                backDown = false
                if (song >= 0) row = -1 else onClose()
            }
            return true
        }
        if (nav == Key.Enter || nav == Key.NumPadEnter) {
            if (down) okDown = true else if (okDown) {
                okDown = false
                if (song >= 0) play(song) else ok(words[at])
            }
            return true
        }
        if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return false
        fun side(by: Int) {
            if (song >= 0) { if (by < 0 && !repeat) row = -1 }
            else word = words[if (repeat) FanartRules.clamp(at + by, words.size) else FanartRules.wrap(at + by, words.size)]
        }
        fun volume(by: Int) {
            onVolume(by)
            loud++
        }
        val act: () -> Unit = when (nav) {
            Key.DirectionLeft -> { { side(-1) } }
            Key.DirectionRight -> { { side(1) } }
            // The queue is over the words: up into it, and down past its last song out of it.
            Key.DirectionUp -> { { if (song < 0) { if (!repeat && next.isNotEmpty()) row = 0 } else row = (song - 1).coerceAtLeast(0) } }
            Key.DirectionDown -> { { if (song >= 0) { if (song < next.lastIndex) row = song + 1 else if (!repeat) row = -1 } } }
            Key.Spacebar -> { { if (!repeat) onWord(FanartMiniRules.Word.Play) } }
            Key.Equals, Key.Plus, Key.NumPadAdd -> { { volume(5) } }
            Key.Minus, Key.NumPadSubtract -> { { volume(-5) } }
            else -> return false
        }
        if (down) act()
        return true
    }
    LaunchedEffect(Unit) {
        repeat(8) {
            if (root.requestFocusLogged()) return@LaunchedEffect
            delay(40)
        }
    }
    val position = rememberSmoothPositionMs(state.positionMs, state.isPlaying)
    Box(modifier.focusRequester(root).onPreviewKeyEvent(::onKey).focusable().background(FanartInk.Dark).pointerInput(Unit) { detectTapGestures { onClose() } }) {
        val readable = rememberTonightBright(picture, MiniAreas)
        val bright by animateFloatAsState(minOf(readable, BRIGHT), tween(FanartMotion.FADE_MS), label = "miniBright")
        val clock by produceState(LocalTime.now()) {
            while (true) {
                delay(5_000)
                value = LocalTime.now()
            }
        }
        MiniPage(Modifier.fillMaxSize()) { height ->
            FanartArt(picture, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - bright }.background(FanartInk.Dark))
            FanartClock(clock.hour * 60 + clock.minute, FanartInk.Light, Modifier.align(Alignment.TopEnd).padding(top = 52.dp, end = 60.dp), shadow = true)
            MusicHead("Music", listOfNotNull(state.albumTitle?.takeIf { it.isNotBlank() }), FanartInk.Light, shadow = true)
            Column(Modifier.offset(60.dp, height - 780.dp).size(1140.dp, 500.dp), verticalArrangement = Arrangement.Bottom) {
                val title = stageSongTitle(state.track?.title.orEmpty())
                FanartText(title, FanartMusicRules.titleSize(title, 150), FontWeight.Black, FanartInk.Light, shadow = true, maxLines = 2, lineHeight = 1.05f)
                FanartText(artistOf(state), 42, FontWeight.Light, FanartInk.Light, Modifier.padding(top = 10.dp), shadow = true)
            }
            // What is next: the place is the same however many there are.
            Column(Modifier.offset(1230.dp, height - 780.dp).size(630.dp, 500.dp), horizontalAlignment = Alignment.End) {
                FanartText(if (next.isEmpty()) "The last song" else "Next", 38, FontWeight.SemiBold, FanartInk.Light, Modifier.padding(bottom = 12.dp), shadow = true)
                val top = FanartMiniRules.top(song.coerceAtLeast(0), next.size)
                next.drop(top).take(FanartMiniRules.ROWS).forEachIndexed { i, t ->
                    val lit = top + i == song
                    Box(Modifier.height(70.dp).pointerInput(t.videoId, top + i) { detectTapGestures { play(top + i) } }, contentAlignment = Alignment.CenterEnd) {
                        FanartText(t.title, if (lit) 50 else 38, if (lit) FontWeight.Black else FontWeight.ExtraLight, FanartInk.Light, shadow = true, align = TextAlign.End)
                    }
                }
            }
            Row(Modifier.offset(38.dp, height - 236.dp).height(110.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                // As tall as a word in focus, so that the line stays where it is when the queue has the focus.
                Box(Modifier.alignByBaseline().width(0.dp)) { FanartText("I", 78, FontWeight.Black, FanartInk.Light, Modifier.graphicsLayer { alpha = 0f }) }
                words.forEachIndexed { i, w ->
                    val lit = i == at && song < 0
                    if (i > 0) FanartText("/", 50, FontWeight.SemiBold, FanartInk.Accent, Modifier.alignByBaseline(), shadow = true)
                    FanartText(
                        FanartMiniRules.label(w, state.playWhenReady, liked == true), if (lit) 78 else 52, if (lit) FontWeight.Black else FontWeight.ExtraLight, FanartInk.Light,
                        Modifier.alignByBaseline().pointerInput(w) { detectTapGestures { ok(w) } }, shadow = true,
                    )
                }
            }
            val second by remember { derivedStateOf { position.value / 1_000L } }
            val said = state.notice?.takeIf { it.isNotBlank() }
            Row(Modifier.align(Alignment.BottomEnd).padding(end = 60.dp, bottom = 151.dp).widthIn(max = 640.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    loud > 0 -> FanartText("Volume ${state.volume}", 36, FontWeight.Light, FanartInk.Light, shadow = true)
                    said != null -> FanartText(said, 36, FontWeight.Light, FanartInk.Light, shadow = true)
                    state.isLoading -> FanartText("Loading", 36, FontWeight.Light, FanartInk.Light, shadow = true)
                    else -> {
                        FanartText(FanartMusicRules.time(second * 1_000L), 36, FontWeight.Light, FanartInk.Light, shadow = true)
                        FanartText("/", 36, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
                        FanartText(FanartMusicRules.time(state.durationMs), 36, FontWeight.Light, FanartInk.Light, shadow = true)
                    }
                }
            }
            MusicProgress(
                { FanartMusicRules.progress(position.value, state.durationMs) }, FanartInk.Light,
                Modifier.offset(60.dp, height - 86.dp).pointerInput(state.loadId, state.durationMs) { detectTapGestures { tap -> if (state.durationMs > 0) onSeek((tap.x / size.width * state.durationMs).toLong()) } },
            )
        }
    }
}

private const val BRIGHT = 0.34f
private val MiniAreas = listOf(ShelfToneArea(0.03f, 0.3f, 0.55f, 0.9f, 0f), ShelfToneArea(0.6f, 0.28f, 0.97f, 0.9f, 0f))
