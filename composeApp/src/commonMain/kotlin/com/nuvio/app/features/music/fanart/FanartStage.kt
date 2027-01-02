// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import co.touchlab.kermit.Logger
import com.nuvio.app.features.home.fanart.minus
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.padding
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.keyLayer
import com.nuvio.app.core.ui.navigationKey
import com.nuvio.app.core.ui.requestFocusLogged
import coil3.compose.LocalPlatformContext
import com.nuvio.app.features.home.fanart.FanartCutRules
import com.nuvio.app.features.home.fanart.FanartCutLines
import com.nuvio.app.features.home.fanart.FanartCutKind
import com.nuvio.app.features.home.fanart.FanartCutter
import com.nuvio.app.features.home.fanart.FanartArt
import com.nuvio.app.features.home.fanart.alpha
import com.nuvio.app.features.home.fanart.fanartAlpha
import com.nuvio.app.features.home.fanart.FanartAlpha
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartList
import com.nuvio.app.features.home.fanart.FanartListPlace
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartPicture
import com.nuvio.app.features.home.fanart.FanartRow
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.home.fanart.rememberFanartPosition
import com.nuvio.app.features.home.shelves.ShelfToneArea
import com.nuvio.app.features.music.ArtistFanartRepository
import com.nuvio.app.features.music.BookletUi
import com.nuvio.app.features.music.LyricLine
import com.nuvio.app.features.music.LyricStyle
import com.nuvio.app.features.music.LyricSyncState
import com.nuvio.app.features.music.Lyrics
import com.nuvio.app.features.music.LyricsPane
import com.nuvio.app.features.music.LyricsUi
import com.nuvio.app.features.music.MusicInlineVideoFrame
import com.nuvio.app.features.music.MusicLyricSync
import com.nuvio.app.features.music.MusicPlayMode
import com.nuvio.app.features.music.MusicPlayback
import com.nuvio.app.features.music.MusicPlayer
import com.nuvio.app.features.music.MusicPlayerState
import com.nuvio.app.features.music.MusicQueueEntry
import com.nuvio.app.features.music.MusicRadioStarter
import com.nuvio.app.features.music.MusicRepeat
import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.music.MusicVideoView
import com.nuvio.app.features.music.StageLyrics
import com.nuvio.app.features.music.activeLyricIndex
import com.nuvio.app.features.music.albumTitle
import com.nuvio.app.features.music.booklet.cutAtSentence
import com.nuvio.app.features.music.coverUrl
import com.nuvio.app.features.music.defaultMusicCatalog
import com.nuvio.app.features.music.gapProgress
import com.nuvio.app.features.music.genius.GeniusLink
import com.nuvio.app.features.music.genius.GeniusNotes
import com.nuvio.app.features.music.genius.GeniusParse
import com.nuvio.app.features.music.identity.playingArtist
import com.nuvio.app.features.music.library.MusicAccountShelves
import com.nuvio.app.features.music.library.MusicLibraryRepository
import com.nuvio.app.features.music.library.MusicLibrarySettings
import com.nuvio.app.features.music.library.MusicLikedSongs
import com.nuvio.app.features.music.lineProgress
import com.nuvio.app.features.music.lineWords
import com.nuvio.app.features.music.parts.Heard
import com.nuvio.app.features.music.parts.SongParts
import com.nuvio.app.features.music.parts.SongPartsLive
import com.nuvio.app.features.music.playlist.PlaylistPicker
import com.nuvio.app.features.music.playlist.toPlaylistTrack
import com.nuvio.app.features.music.record.RecordStage
import com.nuvio.app.features.music.rememberBookletUi
import com.nuvio.app.features.music.rememberMusicReducedMotion
import com.nuvio.app.features.music.rememberSmoothPositionMs
import com.nuvio.app.features.music.rememberStageLyrics
import com.nuvio.app.features.music.stageSongTitle
import com.nuvio.app.features.music.visualiser.LiveTrackMap
import com.nuvio.app.features.music.visualiser.TrackMapLive
import com.nuvio.app.features.music.visualiser.VisualiserStyle
import com.nuvio.app.features.music.VisualiserView
import com.nuvio.app.features.music.visualiser.songShape
import com.nuvio.app.features.tonight.rememberTonightBright
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first

/*
 * fork:fanart-look - the Stage (what is playing) in the fan-art look (Nick, Dec 22 2026; approved mockup: canvas "Nuvio
 * from scratch", page "Music", boards 4 to 6). The page is symmetrical about its middle, and every box on it has one
 * place and one size: a missing note, a long line or a short title never moves or resizes another (Nick's rule for the
 * Stage). Up and Down go through the views (Words / Cover / Record / Visual, and Video while there is one), Left and
 * Right through the songs, OK pauses, holding OK opens the menu.
 */

/** The view last used, for the session. */
internal object FanartStageMemory {
    val history = StagePersonality.History()
    var commentary by mutableStateOf(false)
    var view by mutableStateOf(FanartMusicRules.View.Words)
    /** The artist's picture on the Stage now, for its menu; null while the cover stands in. */
    var art by mutableStateOf<String?>(null)
    /** Set by the menu: the next picture now. */
    var further by mutableIntStateOf(0)
    /** The page is pink for a chorus: the picture does not change by itself. */
    var pink by mutableStateOf(false)
    /** fork:stage-director - how much of the dark over the picture the show takes away now, 0..1; read while drawing. */
    var light by mutableStateOf<(() -> Float)?>(null)
    /** fork:stage-taste - what the show does now, by its name in [StageTaste]; and what it did when the menu was opened. */
    var doing: (() -> String?)? = null
    var did by mutableStateOf<String?>(null)
}

/** fork:stage-taste - [what] comes more or less often from now on, in every song. */
private fun teachStage(what: String?, by: Int) {
    if (what == null) return NuvioToastController.show("Nothing special is on the page now")
    val settings = MusicLibraryRepository.state.value.settings
    val before = settings.stageTaste[what] ?: 0
    if (by < 0 && before <= 1 - StageTaste.MOST)
        return NuvioToastController.show("Already at minimum frequency")
    val next = StageTaste.changed(settings.stageTaste, what, by)
    MusicLibraryRepository.updateSettings(settings.copy(stageTaste = next))
    val score = next[what] ?: 0
    NuvioToastController.show(when { score <= -StageTaste.MOST -> "Never again: "; by > 0 -> "More: "; else -> "Less: " } + StageTaste.label(what))
}

private val stageLog = Logger.withTag("StageShow")

private enum class StagePage { Stage, Menu, Queue, /** fork:pop-ups */ Story, Review }

private val StageAreas = listOf(ShelfToneArea(0.03f, 0.2f, 0.97f, 0.75f, 0f), ShelfToneArea(0.03f, 0.86f, 0.97f, 0.97f, 0f))

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun FanartStage(
    state: MusicPlayerState,
    player: MusicPlayer,
    lyrics: StageLyrics,
    /** The artist's fan-art; it changes now and then. */
    arts: List<String>,
    note: String,
    settings: MusicLibrarySettings,
    map: LiveTrackMap?,
    /** fork:the-band - the song taken apart, as far as that is done. */
    parts: SongParts?,
    /** fork:it-remembers and fork:album-film */
    memory: SongMemory,
    film: AlbumFilm?,
    reduced: Boolean,
    /** fork:pop-ups */
    facts: StageFacts,
    onLink: (GeniusLink) -> Unit,
    items: (toQueue: () -> Unit, toStory: () -> Unit) -> List<MusicMenuItem>,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    performance: StagePersonality.Run? = null,
    cursorEnabled: Boolean = true,
    chosenProduction: StagePersonality.Production? = null,
    savedTake: StageTake? = null,
    takeSession: StageTake.Session? = null,
    profile: StageTreatmentProfile? = null,
    studioCues: List<com.nuvio.app.features.tonight.StudioCue> = emptyList(),
) {
    val realVideo = state.mode == MusicPlayMode.Video && !state.lyricVideo
    val artistRef = state.track?.artists?.firstOrNull() ?: state.album?.artists?.firstOrNull()
    val artistKey = StageWork.artistKey(artistRef?.browseId, artistRef?.name)
    val views = FanartMusicRules.views(realVideo)
    val view = FanartStageMemory.view.takeIf { it in views } ?: FanartMusicRules.View.Words
    var page by remember { mutableStateOf(StagePage.Stage) }
    // A video that starts is shown, one that ends gives the words back; a record goes on the turntable.
    LaunchedEffect(realVideo) {
        if (realVideo) FanartStageMemory.view = FanartMusicRules.View.Video
        else if (FanartStageMemory.view == FanartMusicRules.View.Video) FanartStageMemory.view = FanartMusicRules.View.Words
    }
    val record = state.record
    LaunchedEffect(record != null) { if (record != null) FanartStageMemory.view = FanartMusicRules.View.Record }
    // The native picture is over everything Compose draws, so it steps aside for the menu.
    LaunchedEffect(page) {
        MusicPlayback.stageMenuOpen.value = page != StagePage.Stage
    }
    DisposableEffect(Unit) { onDispose { MusicPlayback.stageMenuOpen.value = false } }

    val reviewScope = rememberCoroutineScope()
    val reviewScroll = androidx.compose.foundation.rememberScrollState()
    val aiSettings by com.nuvio.app.features.discover.DiscoverAiSettingsRepository.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { com.nuvio.app.features.discover.DiscoverAiSettingsRepository.ensureLoaded() }
    val profileState by com.nuvio.app.features.profiles.ProfileRepository.state.collectAsStateWithLifecycle()
    val authState by com.nuvio.app.core.auth.AuthRepository.state.collectAsStateWithLifecycle()
    val coachOwner = remember(profileState.activeProfile, authState) { StageCoachOwner.current() }
    // Freeze a local preference snapshot once per track/owner. Approval/undo/reset cannot move an
    // already planned lyric or bubble on this track; the next load of a song reads the new history.
    val coachedForTrack by produceState<Pair<Pair<Long, StageCoachOwner>, StageCoachRules.History>?>(null, state.loadId, coachOwner) {
        value = null
        val who = coachOwner ?: return@produceState
        val key = state.loadId to who
        val kept = withContext(Dispatchers.IO) { runCatching { stageCoachRepository.forTrack(who, state.loadId, state.track?.videoId.orEmpty()) }.getOrDefault(StageCoachRules.History()) }
        if (StageCoachOwner.current() == who) value = key to kept
    }
    val coaching = coachedForTrack?.takeIf { it.first == (state.loadId to coachOwner) }?.second
    val review = remember(state.loadId, com.nuvio.app.features.profiles.ProfileRepository.activeProfileId,
        coachOwner, aiSettings.provider, aiSettings.chatGptAccount, aiSettings.chatGptModel, aiSettings.consentGiven) { StageAiReviewSession(reviewScope) }
    DisposableEffect(review) { onDispose { review.close() } }
    LaunchedEffect(review) {
        if (page == StagePage.Review && review.shot == null) page = StagePage.Stage
        review.loadCoaching()
    }
    LaunchedEffect(page, review) {
        if (page != StagePage.Review) review.close() else reviewScroll.scrollTo(0)
        if (page == StagePage.Menu) review.loadCoaching()
    }
    var cursorState by remember(state.loadId) { mutableStateOf(StageMenuCursor()) }
    fun openMenu() {
        cursorState = StageMenuCursor()
        FanartStageMemory.did = FanartStageMemory.doing?.invoke()
        review.freeze() // take the local measurement before Words fades away
        page = StagePage.Menu
    }
    var at by remember { mutableIntStateOf(0) }
    var resetCoach by remember(page, coachOwner, cursorState.category) { mutableStateOf(false) }
    val vision = key(state.loadId, coachOwner) { rememberByteVision() }
    val actions = if (page == StagePage.Menu) {
        items({ page = StagePage.Queue }, { page = StagePage.Story }) + buildList {
            if (!realVideo) {
                vision.offer?.let { request ->
                    val label = if (request.motion) "4s clip" else "still"
                    add(MusicMenuItem(StageAction.VisionRequest, "Byte requested a $label", "OK saves locally only") {
                        vision.approve(request)
                    })
                }
                add(MusicMenuItem(StageAction.VisionMotion, "Byte Vision · 4s clip", "Silent · saved in Downloads") {
                    vision.local(true)
                })
                add(MusicMenuItem(StageAction.VisionStill, "Byte Vision · still", "Stage only · saved in Downloads") {
                    vision.local(false)
                })
            }
            add(MusicMenuItem(StageAction.Review, "AI shot review", "Optional · geometry only · ChatGPT plan", stays = true) { page = StagePage.Review })
            review.coaching?.let { learned ->
                if (learned.count > 0) {
                    add(MusicMenuItem(StageAction.Undo, "Coach · undo last lesson", review.coachMessage.ifBlank { "${learned.count} local lessons · next tracks" }, stays = true) {
                        resetCoach = false; review.undoCoaching()
                    })
                }
                if (learned.count > 0 || learned.observations > 0) {
                    add(MusicMenuItem(StageAction.Reset, if (resetCoach) "Confirm clear coaching" else "Coach · reset learning",
                        if (resetCoach) "Press OK again · only coaching" else "Clear ${learned.count} lessons and ${learned.observations} delivery observations", stays = true) {
                        if (resetCoach) { resetCoach = false; review.resetCoaching() } else resetCoach = true
                    })
                }
            }
        }
    } else emptyList()
    val menu = if (page == StagePage.Menu) cursorState.rows(actions) { cursorState = it } else emptyList()
    val queue: Pair<List<MusicQueueEntry>, Int> = remember(page, state.loadId, state.shuffled) { if (page == StagePage.Queue) player.queueView() else emptyList<MusicQueueEntry>() to -1 }
    LaunchedEffect(page) { at = if (page == StagePage.Queue) queue.second.coerceAtLeast(0) else 0 }
    val size = when (page) { StagePage.Queue -> queue.first.size; StagePage.Story -> facts.story.size; else -> menu.size }
    val index = if (page == StagePage.Menu) cursorState.index(menu) else FanartRules.clamp(at, size)
    fun focusRow(i: Int) {
        if (page == StagePage.Menu) {
            val row = menu.getOrNull(i) ?: return
            cursorState = cursorState.copy(selected = row.id)
        } else at = i
    }
    if (page == StagePage.Menu && menu.isNotEmpty() && cursorState.selected != menu[index].id) {
        SideEffect { focusRow(index) }
    }

    // ---- Left alone, only the art and what is sung are left. ----
    var input by remember { mutableIntStateOf(0) }
    var idle by remember { mutableStateOf(false) }
    LaunchedEffect(input, page, settings.fadeQueue, state.isPlaying) {
        idle = false
        if (page != StagePage.Stage || !settings.fadeQueue || !state.isPlaying) return@LaunchedEffect
        delay(FanartMotion.IDLE_AFTER_MS)
        idle = true
    }

    // Another song's picture comes in behind the slash, the gallery's next one with the slideshow's cuts (FanartCuts.kt).
    val cuts = remember { FanartCutter() }
    var galleryTurn by remember { mutableIntStateOf(0) }

    // ---- Keys. ----
    fun look(delta: Int) { if (MusicPlayback.videoView.value != MusicVideoView.Fullscreen) FanartStageMemory.view = views[FanartRules.wrap(views.indexOf(view) + delta, views.size)] }
    fun ok() { if (record?.awaitingFlip == true) player.flip() else player.togglePlayback() }
    fun jump(i: Int) {
        val entry = queue.first.getOrNull(i) ?: return
        if (entry.inAlbum) player.jumpTo(entry.albumIndex) else if (i > queue.second) player.playUpNext(entry.track)
        page = StagePage.Stage
    }
    fun run(i: Int) {
        val item = menu.getOrNull(i)?.item ?: return
        val was = page
        item.run()
        if (!item.stays && page == was) page = StagePage.Stage
    }
    /** A line of the story: the song goes there, or the other song plays. */
    fun tell(i: Int) {
        val row = facts.story.getOrNull(i) ?: return
        if (row.atMs != null) player.seekTo((row.atMs - 400L).coerceAtLeast(0L)) else onLink(row.link ?: return)
        page = StagePage.Stage
    }
    fun chosen(i: Int) = when (page) { StagePage.Queue -> jump(i); StagePage.Story -> tell(i); StagePage.Review -> review.primary(); else -> run(i) }
    val root = remember { FocusRequester() }
    fun backOneLevel() {
        when (page) {
            StagePage.Queue, StagePage.Story, StagePage.Review -> {
                if (page == StagePage.Review) {
                    review.close()
                    root.requestFocusLogged()
                }
                page = StagePage.Menu
            }
            StagePage.Menu -> if (cursorState.category == null) page = StagePage.Stage
                else cursorState = cursorState.parent()
            StagePage.Stage -> if (MusicPlayback.videoView.value == MusicVideoView.Fullscreen)
                MusicPlayback.setVideoView(MusicVideoView.Bar) else onClose()
        }
    }
    com.nuvio.app.core.ui.TabBackHandler { backOneLevel() }
    var enterAt by remember { mutableLongStateOf(0L) }
    var held by remember { mutableStateOf(false) }
    var backDown by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf<Key?>(null) }
    var openingArrow by remember { mutableStateOf<Key?>(null) }
    var sought by remember { mutableStateOf(false) }
    /** The arrow whose press began on the Stage itself, when it came up last, and the last step of a seek. */
    var sideDown by remember { mutableStateOf<Key?>(null) }
    var sideUpAt by remember { mutableLongStateOf(0L) }
    var soughtAt by remember { mutableLongStateOf(0L) }
    fun onKey(event: KeyEvent): Boolean {
        // A key with a character also sends a "typed" event, which is neither.
        if (event.type != KeyEventType.KeyDown && event.type != KeyEventType.KeyUp) return false
        val nav = event.navigationKey()
        val down = event.type == KeyEventType.KeyDown
        if (down) input++
        val repeat = down && pressed == event.key
        pressed = if (down) event.key else null
        if (event.key == Key.Back || nav == Key.Backspace || nav == Key.Escape) {
            if (down) backDown = true else if (backDown) {
                backDown = false
                backOneLevel()
            }
            return true
        }
        if (nav == Key.Enter || nav == Key.NumPadEnter) {
            val now = System.currentTimeMillis()
            if (down) {
                if (enterAt == 0L) {
                    enterAt = now
                    held = false
                } else if (!held && page == StagePage.Stage && now - enterAt >= FanartMotion.HOLD_MS) {
                    held = true
                    openMenu()
                }
            } else if (enterAt != 0L) {
                val long = now - enterAt >= FanartMotion.HOLD_MS
                enterAt = 0L
                if (!held) when {
                    page != StagePage.Stage -> chosen(index)
                    long -> openMenu()
                    else -> ok()
                }
            }
            return true
        }
        if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return false
        val side = when (nav) {
            Key.DirectionLeft -> -1
            Key.DirectionRight -> 1
            else -> 0
        }
        if (side != 0) {
            // A held Right that opened Playback must not start raising the volume.
            if (openingArrow == event.key && (repeat || !down)) {
                if (!down) openingArrow = null
                return true
            }
            openingArrow = null
            if (page == StagePage.Stage) {
                // A press changes the song as the key comes up; held down it goes through the song.
                val now = System.currentTimeMillis()
                if (down && repeat) {
                    if (sideDown == event.key && now - soughtAt >= SEEK_EVERY_MS) {
                        sought = true
                        soughtAt = now
                        player.seekTo((player.state.value.positionMs + side * SEEK_MS).coerceIn(0L, (state.durationMs - 1_000L).coerceAtLeast(0L)))
                    }
                } else if (down) {
                    // A pad repeats a held arrow as whole presses, one after another: those do not run through the songs.
                    sideDown = event.key.takeIf { now - sideUpAt >= PAD_REPEAT_MS }
                    sought = false
                } else {
                    if (sideDown == event.key && !sought) {
                        cuts.plan(FanartCutKind.Slash, side)
                        if (side > 0) player.next() else player.previous()
                    }
                    sideDown = null
                    sideUpAt = now
                }
            } else if (down) {
                val row = menu.getOrNull(index)
                val step = row?.item?.step
                when {
                    step != null -> step(side)
                    side < 0 && !repeat -> backOneLevel()
                    side > 0 && !repeat && row?.opens != null -> { openingArrow = event.key; run(index) }
                }
            }
            return true
        }
        val act: () -> Unit = when (nav) {
            Key.DirectionUp -> { { if (page == StagePage.Review) reviewScope.launch { reviewScroll.scrollTo((reviewScroll.value - 100).coerceAtLeast(0)) } else if (page == StagePage.Stage) { if (!repeat) look(-1) } else focusRow(if (repeat) FanartRules.clamp(index - 1, size) else FanartRules.wrap(index - 1, size)) } }
            Key.DirectionDown -> { { if (page == StagePage.Review) reviewScope.launch { reviewScroll.scrollTo((reviewScroll.value + 100).coerceAtMost(reviewScroll.maxValue)) } else if (page == StagePage.Stage) { if (!repeat) look(1) } else focusRow(if (repeat) FanartRules.clamp(index + 1, size) else FanartRules.wrap(index + 1, size)) } }
            Key.PageUp -> { { if (page == StagePage.Queue || page == StagePage.Story) at = FanartRules.clamp(index - 7, size) else if (page == StagePage.Stage && !repeat) teachStage(FanartStageMemory.doing?.invoke(), 1) } }
            Key.PageDown -> { { if (page == StagePage.Queue || page == StagePage.Story) at = FanartRules.clamp(index + 7, size) else if (page == StagePage.Stage && !repeat) teachStage(FanartStageMemory.doing?.invoke(), -1) } }
            Key.Spacebar -> { { if (!repeat) ok() } }
            Key.Menu -> { { if (!repeat) { if (page == StagePage.Stage) openMenu() else { review.close(); page = StagePage.Stage } } } }
            Key.Equals, Key.Plus, Key.NumPadAdd -> { { player.setVolume((player.state.value.volume + 5).coerceAtMost(100)) } }
            Key.Minus, Key.NumPadSubtract -> { { player.setVolume((player.state.value.volume - 5).coerceAtLeast(0)) } }
            else -> return false
        }
        if (down) act()
        return true
    }
    LaunchedEffect(Unit) {
        // The page fades in over the one that had the keyboard.
        repeat(8) {
            if (root.requestFocusLogged()) return@LaunchedEffect
            delay(40)
        }
    }

    val position = key(state.loadId) { rememberSmoothPositionMs(state.positionMs, state.isPlaying) }
    // fork:lyric-show - the words as a show, where they have times.
    val showLines = ((lyrics.shown as? LyricsUi.Ready)?.lyrics as? Lyrics.Synced)?.lines?.takeIf { settings.lyricShow && settings.lyricsOn && it.isNotEmpty() }
        ?.let { l -> remember(l) { l.takeIf(FanartShowRules::canShow) } }
    // fork:album-film - near its end a song of an album opens the next: that one's picture is already there, under the black page.
    val showScenes = showLines?.let { l -> stageSongTitle(state.track?.title.orEmpty()).let { t -> remember(t, l, state.durationMs) { FanartShowRules.scenes(t, l, state.durationMs) } } }
    val endsAt = remember(showScenes, film, state.durationMs, reduced) { if (reduced) null else showScenes?.let { FilmRules.ending(it, state.durationMs, film) } }
    var choreography by remember(state.loadId, showScenes, reduced) { mutableStateOf(StageChoreography.Plan()) }
    var choreographyReady by remember(state.loadId, showScenes, reduced) { mutableStateOf(false) }
    // A world reservation is not an artwork hold. Only a rehearsed composition
    // acquires the automatic shot, and its time range cannot survive a seek.
    var worldHold by remember(state.loadId,showScenes,reduced) { mutableStateOf<StageWorldDelivery.ArtHold?>(null) }
    val shotHeld by remember(position, choreography, view, showLines,worldHold) { derivedStateOf {
        val clock=position.value
        showLines != null && view == FanartMusicRules.View.Words &&
            (choreography.spans.any { !it.world && it.owns(clock) } || worldHold?.owns(clock)==true)
    } }
    val opening by remember(endsAt, film, position, shotHeld) { derivedStateOf { !shotHeld && endsAt != null && film?.follows == true && position.value >= endsAt + 300L } }

    // Keep History's Run (including the listen clock and saved edition) alive on a toggle.
    val production = remember(performance, chosenProduction, profile, reduced, showLines != null) {
        (chosenProduction ?: performance?.production)?.takeUnless { reduced }?.let { base ->
            if (profile == null || showLines == null) base else base.copy(profile = profile)
        }
    }
    val gallery = remember(arts, production) { production?.gallery(arts) ?: arts }
    // ---- The picture. ----
    val song = if (opening && view == FanartMusicRules.View.Words) player.upNext(1).firstOrNull()?.videoId ?: state.track?.videoId else state.track?.videoId
    var pinned by remember { mutableStateOf<Pair<String?, String>?>(null) }
    // More pictures may still come in; the one on the screen stays.
    val looked by StagePictures.facts.collectAsStateWithLifecycle()
    val heldPicture = pinned?.takeIf { it.first == song && it.second in arts }?.second
    val now = heldPicture ?: if (showLines != null && !reduced && view == FanartMusicRules.View.Words)
        StageCameraPlan.opening(if (opening) arts else gallery, looked, song) else StageArts.first(arts, song)
    SideEffect { if (now != null && pinned != song to now) pinned = song to now }
    fun nextPicture() { StageArts.after(arts, now)?.let { cuts.plan(FanartCutRules.gallery(galleryTurn++)); pinned = song to it } }
    val timed = ((lyrics.shown as? LyricsUi.Ready)?.lyrics as? Lyrics.Synced)?.lines
    // fork:song-shape - the parts of the song, from its words and, once it has been read, its sound.
    val whole = map?.map?.takeIf { it.complete }
    val shape = remember(timed, whole, state.durationMs) { songShape(whole, timed.orEmpty(), state.durationMs) }
    val showing = showLines != null && view == FanartMusicRules.View.Words
    var committedPop by remember(state.loadId) { mutableStateOf<TimedPop?>(null) }
    val plannedPops = remember(facts.pops, committedPop) {
        val active = committedPop
        if (active == null) facts.pops else (facts.pops.filterNot { it.pop.text == active.pop.text } + active).sortedBy { it.fromMs }
    }
    // One shared shot/animation timeline; analysis arriving mid-song only changes a future section.
    val storyHistory = remember(state.loadId) { arrayOfNulls<StageCinema.Plan>(1) }
    val story = remember(shape, state.durationMs, position) {
        val at = Snapshot.withoutReadObservation { position.value }
        StageCinema.revise(storyHistory[0], StageCinema.plan(shape, state.durationMs), at).also { storyHistory[0] = it }
    }
    // Build once per completed analysis, off the UI thread. A new load never inherits the last score.
    val finishedParts = parts?.takeIf { it.complete }
    val environmentMode = if (reduced || realVideo) StageEnvironment.Off else
        StageEnvironment.read(settings.stageEnvironment).resolve((chosenProduction ?: performance?.production)?.copy(profile = profile))
    val fullScene = view == FanartMusicRules.View.Visual && environmentMode != StageEnvironment.Off
    val renderer by key(environmentMode) {
        produceState<EnvironmentRenderer?>(null) {
            if (environmentMode != StageEnvironment.Off)
                value = withContext(Dispatchers.Default) { environmentRenderer(environmentMode) }
        }
    }
    val sceneInk = Color(profile?.light ?: production?.accent ?: 0xFFB99AFB)
    val listen = settings.stageListening && (showing || fullScene) && !reduced && !realVideo && !story.still
    val listening by key(state.loadId, listen, whole, finishedParts, shape, state.durationMs) {
        produceState<StageListening?>(null) {
            if (listen && whole != null) value = withContext(Dispatchers.Default) {
                StageListening.plan(whole, finishedParts, shape, state.durationMs)
            }
        }
    }
    val pastStory = remember(state.loadId, showScenes, reduced, production?.profile) { arrayOfNulls<StageStory.Plan>(1) }
    val baseNarrative = remember(showScenes, story, production, whole, parts?.complete, plannedPops, settings.popUps, reduced, state.loadId) {
        if (showScenes == null || reduced) null else {
            val clock = Snapshot.withoutReadObservation { position.value }
            val blocked = if (settings.popUps) plannedPops.map { it.fromMs until it.toMs } else emptyList()
            StageStory.plan(showScenes, story, whole, parts?.takeIf { it.complete }, blocked, pastStory[0],
                PlanRules.from(showScenes, shape, clock), clock, production)
        }
    }
    SideEffect { pastStory[0] = baseNarrative }
    val sheet = remember(state.loadId, settings.stageCueSheets, studioCues, showScenes, showing, reduced,
        realVideo, story, plannedPops, settings.popUps, state.durationMs) {
        if (!settings.stageCueSheets || !showing || reduced || realVideo || showScenes == null) null
        else StageCueSheet.plan(studioCues.ifEmpty { StageCueSheet.local(story) }
            .filter { !story.still || it.action == "Hush" || it.action == "Lift" }, showScenes, state.durationMs,
            if (settings.popUps) plannedPops.map { it.fromMs until it.toMs } else emptyList())
    }
    val narrative = remember(baseNarrative, sheet) {
        baseNarrative?.let { sheet?.direct(it) ?: it }
    }
    val direction = remember(story, plannedPops, settings.popUps, reduced, showing, narrative) {
        StageDirection.plan(story, if (settings.popUps && showing) plannedPops else emptyList(), reduced || !showing, narrative)
    }
    // fork:shot-list - in the show the Director says which picture is there when; it changes between two lines, not by the clock.
    val looks by key(artistKey) {
        produceState(emptyMap<String, PictureFacts>(), arts, looked) { value = withContext(Dispatchers.Default) { StagePictures.known(arts) } }
    }
    val directions = showLines?.let { l -> rememberDirections(stageSongTitle(state.track?.title.orEmpty()), state.track?.artists?.firstOrNull()?.name.orEmpty(), remember(l) { l.map { it.text }.filter { it.isNotBlank() } }).value }
    val planned = remember(state.loadId, state.track?.videoId, production?.code, sheet?.acts, savedTake) { arrayOfNulls<ShotList>(1) }
    val grid = remember(whole, reduced) {
        if (reduced) emptyList() else whole?.beat?.beatsMs?.map { it.toLong() }.orEmpty()
    }
    var qualityHeight by remember { mutableFloatStateOf(StageQuality.HEIGHT) }
    val monitor = remember(state.loadId) { StageQualityMonitor() }
    val frames = remember(looks, qualityHeight) {
        val matched = MatchRules.frames(looks)
        looks.mapValues { (url, facts) -> StageQuality.frame(facts, matched[url] ?: PictureFrame.NONE, qualityHeight) }
    }
    val baseShots = remember(planned, sheet?.acts, position, showScenes, shape, gallery, production, looks, directions, now == null, reduced, grid, frames, qualityHeight, story, narrative) {
        val s = showScenes
        if (s == null || now == null) null else {
            val at = Snapshot.withoutReadObservation { position.value }
            // The picture that is there when the first plan is made stays until the next change.
            val before = planned[0] ?: ShotList(listOf(Shot(0L, now, "opening")))
            val lines = s.indices.filter { s[it].kind == FanartShowRules.Kind.Line }
            val says = directions?.acts.orEmpty().mapNotNull { (n, act) -> lines.getOrNull(n)?.let { it to act } }.toMap() +
                sheet?.acts.orEmpty().mapNotNull { (n, act) -> lines.getOrNull(n)?.let { it to act } }.toMap()
            val plannedShots = ShotRules.plan(s, shape, gallery, before.shots.first().url.takeIf { it in arts } ?: now, looks, says, cinematic = !reduced, production = production)
            val aligned = StageChoreography.photos(plannedShots, grid)
            val reviewed = if (reduced) aligned else StageReview.photos(aligned, gallery, looks, frames, qualityHeight)
            val edited = if (reduced) reviewed else StageCameraPlan.edit(reviewed, gallery, looks, frames, qualityHeight, story, narrative, s)
            ShotRules.join(before, edited, at, arts)?.also { planned[0] = it }
        }
    }
    val replay = remember(savedTake, arts, state.durationMs, reduced) {
        if (reduced) null else savedTake?.timeline(arts, state.durationMs)
    }
    val shots = remember(replay, baseShots, sheet, gallery, direction.peak) {
        replay ?: baseShots?.let { sheet?.edit(it, gallery, direction.peak) ?: it }
    }
    SideEffect {
        if (takeSession != null && showing && !opening && !reduced && !realVideo)
            takeSession.timeline = shots ?: now?.let { ShotList(listOf(Shot(0L, it, "opening"))) }
    }
    LaunchedEffect(shots) { if (shots != null && looks.isNotEmpty()) stageLog.i { "${state.track?.title}: pictures ${shots.describe(arts, looks)}" } }
    val directing = shots != null && showing && !opening
    val cued = remember(state.loadId, state.track?.videoId, savedTake, production?.code) { arrayOfNulls<Shot>(1) }
    LaunchedEffect(shots, directing, page, song, position, shotHeld) {
        if (shotHeld) return@LaunchedEffect
        if (shots == null || !directing || page != StagePage.Stage) return@LaunchedEffect
        snapshotFlow { shots.at(position.value) }.collectLatest { shot ->
            // A picture that was chosen by hand stays until the next change.
            if (shot == null || shot == cued[0] || shot.url !in arts) return@collectLatest
            snapshotFlow { shotHeld || FanartStageMemory.pink }.first { !it }
            cued[0] = shot
            pinned = song to shot.url
        }
    }
    // It waits while the menu is open: "Not this picture" is about the one you see.
    LaunchedEffect(now, arts, page, directing, state.isPlaying, shotHeld) {
        if (shotHeld) return@LaunchedEffect
        if (arts.size < 2 || page != StagePage.Stage || directing || !state.isPlaying) return@LaunchedEffect
        delay(FanartMotion.GALLERY_STEP_MS)
        snapshotFlow { shotHeld || FanartStageMemory.pink }.first { !it }
        nextPicture()
    }
    LaunchedEffect(FanartStageMemory.further) {
        if (FanartStageMemory.further == 0) return@LaunchedEffect
        FanartStageMemory.further = 0
        nextPicture()
    }
    val cover = state.coverUrl
    // fork:match-cut - a picture keeps the place it came in, also when more is known of the others by then.
    // Known faces are checked before the shot; if a new detection arrives, allow one corrected framing.
    val frame = remember(song, now, showLines != null, qualityHeight, looks[now]) {
        now?.takeIf { showLines != null }?.let { frames[it] } ?: PictureFrame.NONE
    }
    val picture = now?.let { FanartPicture(it, scale = frame.scale, x = frame.x, y = frame.y, stageCrop = showLines != null) } ?: cover?.let { FanartPicture(FanartMusicRules.sized(it, 1080f) ?: it, blurred = true) }
    SideEffect {
        FanartStageMemory.art = picture?.takeIf { !it.blurred }?.url
        // Read only, and only when opening the menu. Rehearsal continues to own the actual shot and clock.
        review.capture = capture@{
            if (!showing || opening || picture?.blurred != false) return@capture null
            val songId = state.track?.videoId ?: return@capture null
            val asset = now ?: return@capture null
            val fact = looks[asset] ?: return@capture null
            val clock = position.value
            val until = (clock + 1_500L).coerceAtMost(state.durationMs.coerceAtLeast(clock))
            val occupied = monitor.inspect(clock, until) ?: return@capture null
            val next = shots?.after(clock)
            StageAiReviewRules.capture(songId, asset + "|" + fact.hashCode(), clock, qualityHeight,
                occupied, fact, frame, story.beat(clock), choreography.at(clock)?.lead,
                reserved = reduced || direction.reserved(clock, until) || choreography.busy(clock, until) ||
                    (next != null && next.fromMs <= until),
                chrome = true, activeEffect = FanartStageMemory.doing?.invoke(),
                popupAllowed = settings.popUps && !choreography.busy(clock, until))
        }
    }
    val readable = rememberTonightBright(picture, StageAreas)
    val cutout = key(artistKey) { rememberShowCutout(picture?.takeIf { showing && !it.blurred }?.url, planned = directing, frame = frame) }
    // fork:stage-place - the same picture with its depth: the show's camera goes into it.
    val place = key(artistKey) { rememberStagePlace(picture?.takeIf { showing && !it.blurred && !reduced && frame.scale >= 1f }?.url, frame) }
    // The next picture of the gallery, while this one is looked at.
    val context = LocalPlatformContext.current
    val nextShot by remember(shots, position, choreography, now) { derivedStateOf {
        val clock = position.value
        val release = choreography.at(clock)?.end
        val landing = release?.let { shots?.at(it)?.url }
        landing?.takeIf { it != now } ?: shots?.after(release ?: clock)?.url
    } }
    val coming = (if (directing) nextShot else StageArts.after(arts, now))?.takeIf { it != now }
    LaunchedEffect(coming, showing, state.isPlaying, page, reduced) {
        if (!showing || coming == null || !StageWork.prepare(state.isPlaying, page != StagePage.Stage, settings.lyricShow, settings.lyricsOn)) return@LaunchedEffect
        delay(3_000)
        StageCutouts.of(context, coming)
        if (!reduced) StagePlaces.of(context, coming)
    }
    val bright by animateFloatAsState(
        when {
            page != StagePage.Stage -> minOf(readable, 0.34f)
            // Whoever is in the picture is drawn over the words again, brighter.
            showing -> minOf(readable, StageReview.ceiling(looks[now]?.light))
            view == FanartMusicRules.View.Words -> minOf(readable, 0.46f)
            view == FanartMusicRules.View.Video || view == FanartMusicRules.View.Visual -> 0.16f
            else -> minOf(readable, 0.32f)
        },
        tween(600), label = "stageBright",
    )

    @Composable
    fun fade(on: Boolean, label: String, ms: Int = FanartMotion.FADE_MS): FanartAlpha = fanartAlpha(animateFloatAsState(if (on) 1f else 0f, tween(ms), label = label))
    val stageOn = page == StagePage.Stage
    LaunchedEffect(performance, showing, stageOn, state.isPlaying, reduced, position) {
        if (performance == null || !showing || !stageOn || !state.isPlaying || reduced) return@LaunchedEffect
        var last = position.value
        while (true) {
            delay(300L)
            val clock = position.value
            if (performance.observe(clock - last, performance.visible)) {
                val prefs = MusicLibraryRepository.state.value.settings
                MusicLibraryRepository.updateSettings(prefs.copy(
                    stageListens = StagePersonality.increment(prefs.stageListens, performance.key)))
            }
            last = clock
        }
    }
    val stageAlpha = fade(stageOn, "stagePage")
    val listAlpha = fade(!stageOn, "stageList")
    val chrome = fade(stageOn && !idle, "stageChrome", if (idle) FanartMotion.IDLE_FADE_MS else FanartMotion.FADE_MS)
    var wheel by remember { mutableFloatStateOf(0f) }
    var pointer by remember { mutableStateOf<Offset?>(null) }
    val cursor = rememberStageCursorModifier(cursorEnabled && stageOn)

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(FanartInk.Dark)
            .then(cursor)
            .keyLayer("FanartStage", active = true) { root.requestFocusLogged() }
            .focusProperties { onExit = { cancelFocusChange() } }
            .focusGroup()
            .focusRequester(root)
            .onPreviewKeyEvent(::onKey)
            .onKeyEvent { it.key == Key.Enter || it.key == Key.NumPadEnter }
            .focusable()
            .onPointerEvent(PointerEventType.Move, PointerEventPass.Initial) { event ->
                val to = event.changes.firstOrNull()?.position ?: return@onPointerEvent
                val before = pointer
                pointer = to
                if (before != null && (abs(to.x - before.x) > 2f || abs(to.y - before.y) > 2f)) input++
            }
            .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) {
                input++
                root.requestFocusLogged()
            }
            .onPointerEvent(PointerEventType.Scroll, PointerEventPass.Main) { event ->
                input++
                wheel += event.changes.firstOrNull()?.scrollDelta?.let { it.y + it.x } ?: return@onPointerEvent
                if (abs(wheel) < 1f) return@onPointerEvent
                val by = if (wheel > 0) 1 else -1
                wheel = 0f
                if (page == StagePage.Review) Unit // the preview owns its scrolling
                else if (page != StagePage.Stage) focusRow(FanartRules.clamp(index + by, size))
                else player.setVolume((player.state.value.volume - by * 5).coerceIn(0, 100))
            }
            // Nothing under the Stage is clicked through it.
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        val density = LocalDensity.current
        val unit = with(density) { maxWidth.toPx() } / 1920f
        if (unit <= 0f) return@BoxWithConstraints
        val height: Dp = (with(density) { maxHeight.toPx() } / unit).dp
        SideEffect { if (kotlin.math.abs(qualityHeight - height.value) > 1f) qualityHeight = height.value }
        CompositionLocalProvider(LocalDensity provides Density(unit, 1f), LocalFanartFont provides fanartFontFamily()) {
            val capture = visionLayer(vision, stageOn && !realVideo && !opening, view.name, position,
                { player.state.value.positionMs }, state.isPlaying, { story.beat(it).name })
            Box(Modifier.size(1920.dp, height).clipToBounds().then(capture)) {
                // In the show somebody of this picture stands among the words, drawn apart from it: there it only fades.
                key(artistKey) {
                    // A modest flat camera fallback only when there is no separately drawn person or ready depth;
                    // overscan bounds avoid exposed edges. Depth-backed shots keep their real parallax instead.
                    FanartArt(picture, Modifier.fillMaxSize().graphicsLayer {
                        val pose = if (showing && !reduced && picture?.blurred == false && cutout.cut == null && frame.scale >= 1f && (looks[now]?.faces?.size ?: 0) <= 1)
                            story.frame(position.value).let { f ->
                                f.copy(lens = StageCameraPlan.lens(f.lens, story, shots, position.value))
                                    .flat((production?.camera ?: 1f) *
                                        (if (stageOn && !opening) listening?.cameraAt(position.value, direction, choreography) ?: 1f else 1f) *
                                        direction.travel(position.value) * choreography.travel(position.value) * (1f-place.there.value) * (1f-cutout.alpha.value))
                            } else StageCinema.Lens.Still
                        scaleX = 1f + pose.push
                        scaleY = scaleX
                        val ax = this.size.width * pose.push / 2f
                        val ay = this.size.height * pose.push / 2f
                        translationX = (pose.x * this.size.width / 1920f).coerceIn(-ax, ax)
                        translationY = (pose.y * this.size.height / 1080f).coerceIn(-ay, ay)
                    }, cuts = cuts.takeIf { !showing })
                }
                Box(Modifier.fillMaxSize().graphicsLayer {
                    alpha = (1f - bright.coerceIn(0f,1f)) * (1f - if (page == StagePage.Stage && showing) FanartStageMemory.light?.invoke() ?: 0f else 0f)
                }.background(FanartInk.Dark))
                if (stageOn && showing && !opening && !story.still && !shotHeld && !realVideo) {
                    production?.profile?.let { StageAtmosphere(it, position, story, direction, listening, choreography) }
                }
                FanartCutLines(cuts)

                val wordsAlpha = fade(view == FanartMusicRules.View.Words, "stageWords") * stageAlpha
                val visualAlpha = fade(view == FanartMusicRules.View.Visual, "stageVisual") * stageAlpha
                val coverOn = view == FanartMusicRules.View.Cover || view == FanartMusicRules.View.Record
                val sidesAlpha = fade(coverOn, "stageSides") * stageAlpha
                if (wordsAlpha > 0f) Box(Modifier.fillMaxSize().alpha(wordsAlpha)) {
                    if (showLines != null) key(state.loadId) { FanartShow(stageSongTitle(state.track?.title.orEmpty()), state.track?.artists?.firstOrNull()?.name.orEmpty(), showLines, state.durationMs, position, map?.map, parts, shape, memory, film, endsAt, cutout, picture?.takeIf { !it.blurred }?.url, place, { bright }, { chrome.value }, reduced, wordSigns = settings.wordSigns, shots = shots, looks = looks, frame = frame, arts = arts, frames = frames, taste = remember(settings.stageTaste) { StageTaste(settings.stageTaste) }, cinema = story, quality = monitor, direction = direction, narrative = narrative, performance = performance, directedProduction = production,
                        listening = listening.takeIf { stageOn && !opening },
                        cueActs = sheet?.acts.orEmpty(),
                        visionTrace = vision.takeIf { it.approved != null && showing },
                        auditVisible = showing && stageOn && !opening && wordsAlpha >= .95f,
                        unleashed = settings.stageUnleashed && !reduced && !realVideo && showing && !opening,
                        smartTypography = settings.stageTypography && stageOn && !opening,
                        interludeRenderer = renderer.takeIf { settings.stageInterludes && stageOn && showing && !opening && !story.still },
                        livingArt = if (stageOn && showing && !opening && !realVideo)
                            LivingArtMode.read(settings.stageLivingArt) else LivingArtMode.Off,
                        onPlan = { choreography = it; choreographyReady = true }, onWorldHold = { worldHold = it }, academy = coaching,
                        academyActive = showing && page == StagePage.Stage && wordsAlpha >= .95f,
                        onWorldEvidence = { signals ->
                            val owner = coachOwner
                            val load = state.loadId
                            val trackId = state.track?.videoId.orEmpty()
                            if (owner != null && coaching != null && trackId.isNotBlank() && page == StagePage.Stage &&
                                showing && wordsAlpha >= .95f && !reduced) withContext(Dispatchers.IO) {
                                runCatching { stageCoachRepository.observe(owner, load, trackId, signals) {
                                    StageCoachOwner.current() == owner && player.state.value.loadId == load &&
                                        player.state.value.track?.videoId == trackId
                                } }
                            }
                        }) }
                    else key(state.loadId) {
                        // Keep plain lyrics and titles intact when there is no usable timing map.
                        if (settings.stageUnleashed && !realVideo && !reduced && stageOn && !opening) {
                            val fallbackRenderer = renderer
                            Canvas(Modifier.fillMaxSize()) {
                                val clock = position.value
                                val section = story.cue(clock)
                                val power = StageUnleashed.strength(story.beat(clock), story.still, direction.decor(clock))
                                val ink = Color(profile?.light ?: production?.signature?.ink ?: 0xFFB99AFBL)
                                val gpu = fallbackRenderer != null && !story.still &&
                                    environment(fallbackRenderer, this.size, clock, map?.map, parts, 1f, ink, power)
                                stageWings(this.size, clock, section?.startMs ?: 0L, production?.signature, ink,
                                    if (gpu) power * .65f else power, story.still)
                            }
                        }
                        StageWords(state, lyrics, settings, position, unit, reduced, player::seekTo)
                    }
                }
                if (sidesAlpha > 0f) Box(Modifier.fillMaxSize().alpha(sidesAlpha)) {
                    StageDisc(state, player, view == FanartMusicRules.View.Record, reduced, unit)
                    // Two columns of the same size at the same height, whatever is in them.
                    Column(Modifier.offset(60.dp, 330.dp).size(500.dp, 440.dp), horizontalAlignment = Alignment.End) {
                        FanartText("Notes", 44, FontWeight.Black, FanartInk.Light, shadow = true)
                        FanartText(note, 34, FontWeight.Light, FanartInk.Light, Modifier.width(500.dp).offset(y = 20.dp), shadow = true, maxLines = 8, lineHeight = 1.36f, align = TextAlign.End)
                    }
                    val next = remember(state.loadId, state.shuffled, state.repeat, state.trackIndex) { player.upNext(NEXT) }
                    Column(Modifier.offset(1360.dp, 330.dp).size(500.dp, 440.dp)) {
                        FanartText("Next", 44, FontWeight.Black, FanartInk.Light, shadow = true)
                        Column(Modifier.offset(y = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            next.forEach { t -> FanartText(t.title, 34, FontWeight.Light, FanartInk.Light, Modifier.width(500.dp).pointerInput(t) { detectTapGestures { player.playUpNext(t) } }, shadow = true, lineHeight = 1.3f) }
                            if (next.isEmpty()) FanartText("The last song", 34, FontWeight.Light, FanartInk.Light, shadow = true)
                        }
                    }
                }
                var failedScene by remember(environmentMode, state.loadId) { mutableStateOf(false) }
                val visualScene = renderer
                if (visualAlpha > 0f && visualScene != null && !failedScene) {
                    Canvas(Modifier.fillMaxSize()) {
                        val clock = position.value
                        val opacity = visualAlpha.value
                        if (opacity > 0f && !environment(visualScene, this.size, clock, map?.map, parts,
                                listening?.frame(clock)?.light ?: 1f, sceneInk, opacity)) failedScene = true
                    }
                } else if (visualAlpha > 0f) Box(Modifier.offset(360.dp, 170.dp).size(1200.dp, 680.dp).alpha(visualAlpha)) {
                    // Its own lettering is made for a panel; here it is on a whole screen.
                    CompositionLocalProvider(LocalDensity provides Density(unit * VISUAL_SCALE, 1f)) {
                        VisualiserView(
                            settings.visualiserStyle, map, position, state.durationMs, shape.parts,
                            cover, FanartInk.Accent, reduced, Modifier.fillMaxSize(), plain = LocalFanartFont.current,
                        )
                    }
                }
                if (view == FanartMusicRules.View.Video && realVideo) Box(Modifier.fillMaxSize().alpha(stageAlpha)) {
                    // fork:inside-the-video - the player's own picture until the Stage can draw it, and whenever it cannot.
                    val words = remember(timed) { timed?.takeIf { it.isNotEmpty() && FanartShowRules.canShow(it) } }
                    val drawn = key(state.loadId) { rememberStageFilm(state.source, stageOn && settings.lyricShow && settings.songParts && settings.lyricsOn && words != null, position) }
                    if (drawn != null && words != null) key(state.loadId) { FanartVideoShow(drawn, stageSongTitle(state.track?.title.orEmpty()), words, state.durationMs, position, map?.map, parts, shape, reduced, wordSigns = settings.wordSigns, taste = remember(settings.stageTaste) { StageTaste(settings.stageTaste) }) }
                    else key(state.loadId) { StageVideo(lyrics, position) }
                }

                // ---- The title, the views and the time: the same place on every view. ----
                // While the title itself is what fills the page, only the artist stands over it.
                val scenes = showScenes
                val large by remember(scenes, lyrics.shown, settings.lyricsOn, settings.lyricStyle, position) {
                    derivedStateOf {
                        if (scenes != null) scenes.getOrNull(FanartShowRules.sceneAt(scenes, position.value))?.kind == FanartShowRules.Kind.Title
                        else !wordsShown(lyrics, settings)
                    }
                }
                val named = fade(view != FanartMusicRules.View.Words || !large, "stageNamed")
                if (chrome > 0f) {
                    val artist = (state.track?.artists?.takeIf { it.isNotEmpty() } ?: state.album?.artists.orEmpty()).joinToString(", ") { it.name }
                    Box(Modifier.offset(160.dp, 50.dp).width(1600.dp).alpha(chrome), contentAlignment = Alignment.Center) {
                        FanartText(artist, 38, FontWeight.Light, FanartInk.Light, Modifier.widthIn(max = 1200.dp).alpha(1f - named), shadow = true)
                        Row(Modifier.alpha(named), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            FanartText(stageSongTitle(state.track?.title.orEmpty()), 52, FontWeight.Black, FanartInk.Light, Modifier.alignByBaseline().weight(1f, fill = false), shadow = true)
                            if (artist.isNotBlank()) {
                                FanartText("/", 40, FontWeight.SemiBold, FanartInk.Accent, Modifier.alignByBaseline(), shadow = true)
                                FanartText(artist, 38, FontWeight.Light, FanartInk.Light, Modifier.alignByBaseline().widthIn(max = 640.dp), shadow = true)
                            }
                        }
                    }
                    Box(Modifier.offset(60.dp, 930.dp).size(1800.dp, 110.dp).alpha(chrome)) {
                        val second by remember(position) { derivedStateOf { position.value / 1_000L } }
                        val left = state.notice?.takeIf { it.isNotBlank() } ?: when {
                            record?.awaitingFlip == true -> "Press OK to turn it over"
                            state.isLoading -> "Loading"
                            !state.playWhenReady -> "Paused"
                            else -> FanartMusicRules.time(second * 1_000L)
                        }
                        FanartText(left, 36, FontWeight.Light, FanartInk.Light, Modifier.width(560.dp), shadow = true)
                        // Four words, always in the middle. Video, while there is one, is after them, and as much room is kept before them.
                        Row(Modifier.align(Alignment.TopCenter), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            val video = FanartMusicRules.View.Video
                            Box(Modifier.alpha(0f)) { MusicWords(listOf(video.label, ""), 0, FanartInk.Light, shadow = false, onWord = {}) }
                            MusicWords(FanartMusicRules.views(false).map { it.label }, views.indexOf(view).takeIf { view != video } ?: -1, FanartInk.Light, shadow = true, onWord = { FanartStageMemory.view = views[it] })
                            Box(Modifier.alpha(if (realVideo) 1f else 0f)) { MusicWords(listOf("", video.label), if (view == video) 1 else -1, FanartInk.Light, shadow = true, onWord = { if (realVideo) FanartStageMemory.view = video }) }
                        }
                        val right = record?.sides?.sides?.getOrNull(record.side)?.let { "Side ${it.letter}" } ?: FanartMusicRules.time(state.durationMs)
                        FanartText(right, 36, FontWeight.Light, FanartInk.Light, Modifier.align(Alignment.TopEnd).width(400.dp), shadow = true, align = TextAlign.End)
                        MusicProgress(
                            { FanartMusicRules.progress(position.value, state.durationMs) }, FanartInk.Light,
                            Modifier.offset(y = 74.dp).pointerInput(state.loadId, state.durationMs) { detectTapGestures { tap -> if (state.durationMs > 0) player.seekTo((tap.x / this.size.width * state.durationMs).toLong()) } },
                        )
                    }
                }

                // fork:pop-ups - over all of it, and under the menu.
                // Keep the admission session mounted even when metadata briefly has no candidates.
                if (settings.popUps) Box(Modifier.fillMaxSize().alpha(stageAlpha)) {
                    key(state.loadId) {
                        FanartPops(facts.pops, position, state.isPlaying && stageOn, if (settings.popSound) state.volume / 100f else 0f,
                            { if (MusicPlayback.inlineVideoFrame.value != null) 0f else chrome.value }, reduced, height, quality = monitor.takeIf { showing },
                            coachAnchor = { pop -> coaching?.anchor(story.beat(pop.fromMs)) },
                            enabled = stageOn,
                            onAdmission = { committedPop = it },
                            readyRevision = Triple(choreography, choreographyReady, lyrics.shown),
                            ready = { from, to ->
                                val loadingShow = view == FanartMusicRules.View.Words && settings.lyricShow && settings.lyricsOn &&
                                    lyrics.shown == LyricsUi.Loading
                                !loadingShow && (!showing || (choreographyReady && !choreography.busy(from, to)))
                            })
                    }
                }

                if (FanartStageMemory.commentary && showing && page == StagePage.Stage && stageAlpha > 0f) {
                    DirectorCommentary(monitor)
                }
                // ---- The menu and the queue, over the art. ----
                if (page == StagePage.Review) {
                    StageAiReviewPanel(review, reviewScroll) { backOneLevel() }
                } else if (listAlpha > 0f) {
                    var last by remember { mutableStateOf("" to emptyList<FanartRow>()) }
                    if (page == StagePage.Menu) last = (cursorState.category?.label ?: stageSongTitle(state.track?.title.orEmpty())) to
                        menu.map { row -> FanartRow(row.id, row.item.title, listOfNotNull(row.item.fact?.takeIf { it.isNotBlank() })) }
                    if (page == StagePage.Queue) last = "Queue" to queue.first.mapIndexed { i, e ->
                        FanartRow("$i:${e.track.videoId}", e.track.title, listOfNotNull(if (i == queue.second) "now" else e.track.artists.firstOrNull()?.name ?: state.album?.artists?.firstOrNull()?.name))
                    }
                    if (page == StagePage.Story) last = stageSongTitle(state.track?.title.orEmpty()) to facts.story.mapIndexed { i, it -> FanartRow("$i", it.title, listOfNotNull(it.fact.takeIf { f -> f.isNotBlank() })) }
                    var told by remember { mutableStateOf<StoryRow?>(null) }
                    if (page != StagePage.Stage) told = facts.story.getOrNull(index)?.takeIf { page == StagePage.Story }
                    Box(Modifier.fillMaxSize().alpha(listAlpha)) {
                        MusicHead(last.first, listOfNotNull(when (page) {
                            StagePage.Queue -> FanartMusicRules.count(queue.first.size, "song")
                            StagePage.Story -> "the story, from Genius"
                            StagePage.Menu -> if (cursorState.category != null) stageSongTitle(state.track?.title.orEmpty()) else null
                            else -> null
                        }), FanartInk.Light, shadow = true)
                        FanartList(
                            last.second, rememberFanartPosition(index, page to cursorState.category),
                            onRow = { i -> if (page != StagePage.Stage) {
                                if (page == StagePage.Menu && menu.getOrNull(i)?.let { it.opens != null || it.id == "back" } == true) run(i)
                                else if (i != index) focusRow(i) else chosen(i)
                            } },
                            onRowSecondary = { if (page != StagePage.Stage) backOneLevel() }, modifier = Modifier.fillMaxSize(),
                            place = if (told != null) StoryList else FanartListPlace.Middle,
                        )
                        // All that is said about the line in focus, always in the same place.
                        told?.let { row ->
                            Box(Modifier.offset(140.dp, 660.dp).size(1640.dp, 370.dp)) {
                                Bubble(
                                    when { row.link != null -> PopKind.Sample; row.fact == "by the artist" -> PopKind.Artist; row.atMs != null -> PopKind.Meaning; else -> PopKind.Story },
                                    cutAtSentence(row.text, 560), width = 1640, rows = 7,
                                )
                            }
                        }
                    }
                }
            }
            // A sibling of the captured layer, never baked into the review.
            if (stageOn && !realVideo && (vision.approved != null || vision.offer != null)) {
                val label = when {
                    vision.approved != null -> "●  Byte Vision · saving locally"
                    else -> "Byte Vision request · Hold OK → Director"
                }
                FanartText(label, 28, FontWeight.Black, FanartInk.Light,
                    Modifier.align(Alignment.TopEnd).offset(x = (-40).dp, y = 32.dp)
                        .background(Color(0xEC311D43)).padding(14.dp), shadow = true)
            }
        }
    }
}

/** Over the bubble that tells the line in focus. */
private val StoryList = FanartListPlace(420.dp, 3, 2)
private const val SEEK_MS = 5_000L
private const val SEEK_EVERY_MS = 150L
private const val PAD_REPEAT_MS = 200L
private const val NEXT = 5
private const val VISUAL_SCALE = 1.7f
private const val UNSUNG = 0.34f

/** False while [StageWords] has only the song's name to show. */
private fun wordsShown(lyrics: StageLyrics, settings: MusicLibrarySettings): Boolean {
    val found = (lyrics.shown as? LyricsUi.Ready)?.lyrics
    return settings.lyricsOn && (found is Lyrics.Synced || found is Lyrics.Plain)
}

/** The words: the line being sung in the largest type its box takes, the ones before and after it thin. */
@Composable
private fun StageWords(state: MusicPlayerState, lyrics: StageLyrics, settings: MusicLibrarySettings, position: State<Long>, unit: Float, reduced: Boolean, onSeek: (Long) -> Unit) {
    val found = (lyrics.shown as? LyricsUi.Ready)?.lyrics
    val timed = (found as? Lyrics.Synced)?.lines?.takeIf { it.isNotEmpty() }
    when {
        !settings.lyricsOn || lyrics.shown == LyricsUi.Loading -> StageTitle(state, "")
        timed != null && settings.lyricStyle == LyricStyle.Scroll -> {
            val at by remember(timed) { derivedStateOf { activeLyricIndex(timed, position.value) } }
            // New lyrics (a version timed to this stream) start afresh: the line that fades out belongs to the old ones.
            key(timed) { Crossfade(at, animationSpec = tween(if (reduced) 0 else 220), label = "stageLine") { i ->
                Box(Modifier.fillMaxSize()) {
                    // The lines before and after are the ones with words: a rest between them is not one.
                    val before = (i - 1 downTo 0).firstOrNull { timed[it].text.isNotBlank() }
                    val after = (i + 1..timed.lastIndex).firstOrNull { timed[it].text.isNotBlank() }
                    ThinLine(before?.let { timed[it] }, 250, onSeek)
                    if (i >= 0 && timed[i].text.isNotBlank()) SungLine(timed, i, position)
                    else StageRest { if (i < 0) FanartMusicRules.progress(position.value, timed.first().timeMs) else gapProgress(timed, i, position.value) }
                    ThinLine(after?.let { timed[it] }, 730, onSeek)
                }
            } }
        }
        found is Lyrics.Synced || found is Lyrics.Plain -> {
            // Calm, Loud and words without times, as they were, in the room between the title and the foot.
            Box(Modifier.offset(160.dp, 150.dp).size(1600.dp, 690.dp)) {
                CompositionLocalProvider(LocalDensity provides Density(unit * if (found is Lyrics.Plain) PLAIN_SCALE else LYRIC_SCALE, 1f)) {
                    LyricsPane(
                        lyrics.shown, position.value, state.isPlaying, onSeek, reduced, Modifier.fillMaxSize(), style = settings.lyricStyle, syncState = lyrics.sync,
                        onNudge = { by -> lyrics.syncKey?.let { MusicLyricSync.nudge(it, by) } }, onResetSync = { lyrics.syncKey?.let { MusicLyricSync.reset(it) } },
                        onTapSync = { line, heard -> lyrics.syncKey?.let { MusicLyricSync.tapSync(it, line, heard) } }, centredSync = true,
                    )
                }
            }
        }
        found == Lyrics.Instrumental -> StageTitle(state, "Instrumental")
        lyrics.shown == LyricsUi.Unreachable -> StageTitle(state, "Can’t reach the words. Trying again soon.")
        else -> StageTitle(state, "No words for this song")
    }
}

private const val LYRIC_SCALE = 1.35f
private const val PLAIN_SCALE = 1.9f

/** With no words to show, the song's name has their place. */
@Composable
private fun StageTitle(state: MusicPlayerState, note: String) {
    val title = stageSongTitle(state.track?.title.orEmpty())
    val size = FanartMusicRules.lineSize(title)
    BigLine(FanartMusicRules.balanced(title, size), size)
    FanartText(note, 54, FontWeight.ExtraLight, FanartInk.Light, Modifier.offset(60.dp, 730.dp).width(1800.dp), shadow = true, align = TextAlign.Center)
}

@Composable
private fun ThinLine(line: LyricLine?, y: Int, onSeek: (Long) -> Unit) {
    val text = line?.text ?: return
    FanartText(
        text, if (text.length <= 66) 54 else 40, FontWeight.ExtraLight, FanartInk.Light,
        Modifier.offset(60.dp, y.dp).width(1800.dp).pointerInput(line) { detectTapGestures { onSeek(line.timeMs) } }, shadow = true, align = TextAlign.Center,
    )
}

@Composable
private fun BigLine(rows: List<String>, size: Int, word: (@Composable (index: Int, text: String) -> Unit)? = null) {
    Column(
        Modifier.offset(60.dp, 350.dp).size(FanartMusicRules.LINE_W.dp, FanartMusicRules.LINE_H.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        var n = 0
        rows.forEach { row ->
            val first = n
            val words = row.split(' ').filter { it.isNotEmpty() }
            n += words.size
            // A row is as high as its place in the line; the letters' own box is higher, for their tails.
            Row(Modifier.height((size * FanartMusicRules.LINE_LEAD).dp).wrapContentSize(unbounded = true), horizontalArrangement = Arrangement.spacedBy((size * 0.24f).dp)) {
                words.forEachIndexed { i, text -> if (word != null) word(first + i, text) else FanartText(text, size, FontWeight.Black, FanartInk.Light, shadow = true, lineHeight = 1.3f) }
            }
        }
    }
}

@Composable
private fun SungLine(lines: List<LyricLine>, index: Int, position: State<Long>) {
    // The words as the timing has them, which is not always how the line is written.
    val words = remember(lines, index) { lineWords(lines, index).flatMap { w -> w.text.trim().split(' ').filter { it.isNotEmpty() }.map { it to w } } }
    val text = remember(words) { words.joinToString(" ") { it.first } }
    val size = remember(text) { FanartMusicRules.lineSize(text) }
    val rows = remember(text, size) { FanartMusicRules.balanced(text, size) }
    BigLine(rows, size) { i, word ->
        val part = words.getOrNull(i)?.second
        // The weight never changes, only how bright it is: a word that is sung moves nothing.
        FanartText(
            word, size, FontWeight.Black, FanartInk.Light,
            Modifier.graphicsLayer {
                val at = lineProgress(lines, index, position.value)
                val span = if (part == null) 1f else ((at - part.from) / (part.to - part.from).coerceAtLeast(0.0001f)).coerceIn(0f, 1f)
                alpha = UNSUNG + (1f - UNSUNG) * span
            },
            shadow = true, lineHeight = 1.3f,
        )
    }
}

/** A rest: three slashes that light up one after another until the singing starts. */
@Composable
private fun StageRest(progress: () -> Float) {
    val at by rememberUpdatedState(progress)
    Box(Modifier.offset(60.dp, 350.dp).size(FanartMusicRules.LINE_W.dp, FanartMusicRules.LINE_H.dp), contentAlignment = Alignment.Center) {
        Row(horizontalArrangement = Arrangement.spacedBy(34.dp)) {
            repeat(3) { i ->
                FanartText("/", 120, FontWeight.SemiBold, FanartInk.Accent, Modifier.graphicsLayer { alpha = 0.22f + 0.78f * (at() * 3f - i).coerceIn(0f, 1f) }, shadow = true)
            }
        }
    }
}

/** The cover in the middle; on Record it becomes the label of the record that turns. A record that is being played has its own turntable. */
@Composable
private fun StageDisc(state: MusicPlayerState, player: MusicPlayer, record: Boolean, reduced: Boolean, unit: Float) {
    val on by animateFloatAsState(if (record) 1f else 0f, tween(FanartMotion.MOVE_MS, easing = FanartMotion.Ease), label = "stageDisc")
    val played = state.record
    if (record && played != null) {
        Box(Modifier.offset(640.dp, 170.dp).size(640.dp)) {
            CompositionLocalProvider(LocalDensity provides Density(unit * 2f, 1f)) { RecordStage(state, played, reduced, 320.dp, player::flip) }
        }
        return
    }
    // 33 turns and a third in a minute.
    val angle = remember { mutableFloatStateOf(0f) }
    val turns = record && state.isPlaying && !reduced
    LaunchedEffect(turns) {
        var last = withFrameNanos { it }
        while (turns) withFrameNanos { now ->
            angle.floatValue = (angle.floatValue + (now - last) / 1_800_000_000f * 360f) % 360f
            last = now
        }
    }
    if (on > 0f) Canvas(Modifier.offset(640.dp, 170.dp).size(640.dp).graphicsLayer { alpha = on }) {
        drawCircle(Color(0xFF050505))
        for (r in 142 until 312 step 9) drawCircle(Color(0xFF2A2C2D), radius = r.dp.toPx(), style = Stroke(2.dp.toPx()))
        // The light on the grooves stays where it is while the record turns.
        val inset = 40.dp.toPx()
        val area = Size(this.size.width - inset * 2, this.size.height - inset * 2)
        for (from in listOf(-90f, 90f)) drawArc(Color(0xFF6E7274), from, 24f, false, Offset(inset, inset), area, style = Stroke(3.dp.toPx()))
    }
    Box(
        Modifier
            .layout { measurable, _ ->
                val side = (560f + (240f - 560f) * on).dp.roundToPx()
                val placeable = measurable.measure(Constraints.fixed(side, side))
                layout(side, side) { placeable.place((960.dp.roundToPx() - side / 2), 490.dp.roundToPx() - side / 2) }
            }
            .graphicsLayer {
                rotationZ = if (on > 0.5f) angle.floatValue else 0f
                clip = true
                shape = androidx.compose.foundation.shape.RoundedCornerShape(percent = (50 * on).toInt())
            }
            .background(Color(0xFF24272A))
            .pointerInput(Unit) { detectTapGestures { player.togglePlayback() } },
    ) {
        state.coverUrl?.let { url -> NuvioAsyncImage(FanartMusicRules.sized(url, 1080f), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

/** The video's place: the player draws its picture there. The line being sung is under it, small. */
@Composable
private fun StageVideo(lyrics: StageLyrics, position: State<Long>) {
    Box(
        Modifier.offset(352.dp, 134.dp).size(1216.dp, 684.dp).background(FanartInk.Dark).onGloballyPositioned { c ->
            val at = c.positionInRoot()
            MusicPlayback.inlineVideoFrame.value = MusicInlineVideoFrame(at.x, at.y, c.size.width.toFloat(), c.size.height.toFloat())
        },
    )
    DisposableEffect(Unit) { onDispose { MusicPlayback.inlineVideoFrame.value = null } }
    val lines = ((lyrics.shown as? LyricsUi.Ready)?.lyrics as? Lyrics.Synced)?.lines ?: return
    val at by remember(lines) { derivedStateOf { activeLyricIndex(lines, position.value) } }
    FanartText(lines.getOrNull(at)?.text.orEmpty(), 44, FontWeight.Black, FanartInk.Light, Modifier.offset(60.dp, 844.dp).width(1800.dp), shadow = true, align = TextAlign.Center)
}

/** [FanartStage] with the player, the lyrics, the artist's fan-art, the album's notes and everything the menu does. */
@Composable
internal fun FanartStageScreen(player: MusicPlayer, onClose: () -> Unit, onOpenArtist: (String) -> Unit, onOpenAlbum: (String) -> Unit, modifier: Modifier = Modifier, cursorEnabled: Boolean = true) {
    val state by player.state.collectAsStateWithLifecycle()
    val library by MusicLibraryRepository.state.collectAsStateWithLifecycle()
    val reducedMotion = rememberMusicReducedMotion()
    val videoPlaying = state.mode == MusicPlayMode.Video && !state.lyricVideo
    val byteProfileState by com.nuvio.app.features.profiles.ProfileRepository.state.collectAsStateWithLifecycle()
    val stageAuth by com.nuvio.app.core.auth.AuthRepository.state.collectAsStateWithLifecycle()
    val owner = remember(byteProfileState.activeProfile, stageAuth) { StageCoachOwner.current() }
    val trackKey = StageTake.key(owner, state.track?.videoId)
    val rawTake = trackKey?.let { library.settings.stagePerformances[it] }
    val saved = remember(rawTake) { StageTake.decode(rawTake) }
    var useLive by remember(state.loadId, trackKey) { mutableStateOf(false) }
    var previewEdition by remember(state.loadId, trackKey) { mutableStateOf<Int?>(null) }
    val activeTake = saved?.takeUnless { useLive || videoPlaying || reducedMotion }
    val settings = remember(library.settings, activeTake, reducedMotion, videoPlaying) {
        StageUnleashed.effective(activeTake?.settings(library.settings) ?: library.settings, reducedMotion || videoPlaying)
    }
    val unleashed = settings.stageUnleashed && !reducedMotion && !videoPlaying
    var priorView by remember { mutableStateOf<FanartMusicRules.View?>(null) }
    val track = state.track
    val album = state.album
    val artist = remember(track, album, library.artists, library.preview) { playingArtist(track, album, library) }
    val ref = track?.artists?.firstOrNull() ?: album?.artists?.firstOrNull()
    val leftOut = settings.leftOutPictures
    val posterScope = androidx.compose.runtime.rememberCoroutineScope()
    val posterContext = LocalPlatformContext.current
    val artworkUri = LocalUriHandler.current
    val posterResolver = androidx.compose.ui.platform.LocalFontFamilyResolver.current
    val posterFont = com.nuvio.app.features.home.fanart.LocalFanartFont.current
    // All there are, the ones left out too: the menu can bring those back.
    val artistKey = StageWork.artistKey(ref?.browseId, ref?.name)
    val known = artist?.art?.backgrounds.orEmpty().ifEmpty { listOfNotNull(artist?.art?.wideThumb) }
    val name = ref?.name?.takeIf { it.isNotBlank() }
    // produceState retains its previous value on key changes. A new artist gets a new state immediately.
    val loadedArts by key(artistKey) {
        produceState(StageArts.known(name, ref?.browseId) ?: known, artist?.id, artist?.art, ref?.name, ref?.browseId, leftOut) {
            value = StageArts.known(name, ref?.browseId) ?: known
            if (name == null || StageArts.whole(name, ref?.browseId)) return@produceState
            // What comes later goes behind what is there, so that the picture on the screen stays.
            if (value.isEmpty()) ArtistFanartRepository.lookup(name, ref?.browseId)?.let { value = it.wide }
            for (wait in ArtistFanartRepository.TRIES_MS) {
                delay(wait)
                StageArts.load(name, ref?.browseId, known)?.let { value = (value + it).distinct() }
                if (StageArts.whole(name, ref?.browseId)) break
            }
        }
    }
    // An app-local refresh updates only this artist's gallery; old visible pictures stay in their original order.
    val byteGallery by com.nuvio.app.features.tonight.ByteNuvio.state.collectAsStateWithLifecycle()
    val byteArtist = ref?.browseId?.let { id ->
        com.nuvio.app.features.tonight.ByteArtistIdentity(ref?.name.orEmpty(), id)
            .takeIf { it.valid() && artist?.channelMismatch != true }
    }
    val bytePhotos = com.nuvio.app.features.tonight.ByteArtistGallery.photosFor(byteGallery,
        com.nuvio.app.features.profiles.ProfileRepository.activeProfileId,
        byteProfileState.activeProfile?.id, byteArtist)
    val galleryRevision by StageArts.revision.collectAsStateWithLifecycle()
    // The StageArts cache is shared. Never feed profile-private Byte images into its refresh/observe path.
    val sourceArts = remember(loadedArts, galleryRevision, artistKey) {
        (loadedArts + StageArts.known(name, ref?.browseId).orEmpty()).distinct()
    }
    val allArts = remember(sourceArts, bytePhotos) { (sourceArts + bytePhotos.map { it.localUri }).distinct() }
    val refreshTarget = name?.let { ArtistRefreshTarget(com.nuvio.app.features.profiles.ProfileRepository.activeProfileId, it, ref?.browseId) }
    val refreshStatus by ArtistArtworkRefresh.status.collectAsStateWithLifecycle()
    LaunchedEffect(refreshTarget, sourceArts, leftOut) {
        val target = refreshTarget ?: return@LaunchedEffect
        // Initial loading already sought new pictures. Observe first to establish the persisted due clock.
        delay(3_000L)
        ArtistArtworkRefresh.observe(target, known, sourceArts)
    }
    // fork:prove-it - after three seconds, so that a picture on its way out does not count.
    LaunchedEffect(FanartStageMemory.art, leftOut) {
        delay(3_000)
        FanartStageMemory.art?.let { StageProof.onStage(it, allArts, leftOut) }
    }
    // Review fingerprint families before admitting a new source/size. Existing checked art stays on screen while more arrives.
    val reviewed by key(artistKey) {
        produceState<GalleryReview?>(null, allArts, leftOut) {
            value = ArtistGalleryFingerprints.review(allArts, leftOut) { value = it }
        }
    }
    val arts = remember(allArts, leftOut, reviewed) {
        if (leftOut.isEmpty()) allArts
        else reviewed?.takeIf { it.rejected == leftOut }?.let { r -> allArts.filter { it in r.checked && it !in r.hidden } }.orEmpty()
    }
    val realVideo = state.mode == MusicPlayMode.Video && !state.lyricVideo
    val lyrics = key(track?.videoId) { rememberStageLyrics(state, realVideo) }
    val booklet = (key(album?.browseId) { rememberBookletUi(album, artist, allowAi = false) } as? BookletUi.Ready)?.booklet
    val note = remember(booklet, state.trackIndex) {
        val own = booklet?.trackNotes?.get(state.trackIndex + 1)?.takeIf { it.isNotBlank() }
        (own ?: booklet?.intro)?.let { cutAtSentence(it.replace('\n', ' '), 230) }
    } ?: listOfNotNull(state.albumTitle?.let { "From $it" }, album?.year).joinToString(", ")
    val map = TrackMapLive.state.collectAsStateWithLifecycle().value?.takeIf { it.loadId == state.loadId }
    val live = SongPartsLive.state.collectAsStateWithLifecycle().value?.takeIf { it.loadId == state.loadId && settings.songParts }
    val memory by key(state.loadId) {
        produceState(SongMemory.NEW) {
            value = withContext(Dispatchers.Default) { track?.let { StageMemory.of(it.title, ref?.name) } ?: SongMemory.NEW }
        }
    }
    val film = remember(state.loadId, state.trackIndex, state.shuffled, state.repeat, state.mode, state.record != null, state.hasNext) {
        album?.takeIf {
            it.browseId.startsWith("MPRE") && !state.shuffled && state.repeat != MusicRepeat.One && state.mode == MusicPlayMode.Audio && state.record == null &&
                it.tracks.size >= 4 && it.tracks.getOrNull(state.trackIndex)?.videoId == track?.videoId
        }?.let { a -> AlbumFilm(state.trackIndex + 1, a.tracks.size, state.trackIndex < a.tracks.lastIndex, a.tracks.map { it.videoId to it.durationSeconds }) }
    }
    // fork:pop-ups
    val timedLines = ((lyrics.shown as? LyricsUi.Ready)?.lyrics as? Lyrics.Synced)?.lines
    val facts = key(state.loadId, track?.videoId) { rememberStageFacts(stageSongTitle(track?.title.orEmpty()), ref?.name.orEmpty(), timedLines, state.durationMs, settings.popUps, settings.geniusApiKey, allowAi = false) { player.state.value.positionMs } }
    val refusedKey by GeniusNotes.refusedKey.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val heardNow by SongPartsLive.heard.collectAsStateWithLifecycle()
    val catalog = remember { defaultMusicCatalog() }
    val account by MusicAccountShelves.state.collectAsStateWithLifecycle()
    val overrides by MusicLikedSongs.overrides.collectAsStateWithLifecycle()
    fun change(edit: (MusicLibrarySettings) -> MusicLibrarySettings) = MusicLibraryRepository.updateSettings(edit(MusicLibraryRepository.state.value.settings))
    val artistChoiceKey = StageTake.key(owner, byteArtist?.channel)
    val artistChoice = artistChoiceKey?.let { settings.stageArtistEditions[it] }?.takeIf { it in 0..3 }
    val legacy = track?.videoId?.let { settings.stageEditions[it] }
    val performance = remember(state.loadId, track?.videoId) {
        track?.let { current ->
            val id = current.videoId
            FanartStageMemory.history.begin(state.loadId, id) { recent ->
                StagePersonality.choose(ref?.name.orEmpty(),
                    current.albumBrowseId ?: album?.browseId ?: current.albumTitle,
                    film?.number ?: current.trackNumber, settings.stageListens[id] ?: 0,
                    MusicLikedSongs.isLiked(id, account.liked, overrides), null, recent)
            }
        }
    }

    val chosen = performance?.let {
        StageTake.select(it.production, activeTake, legacy.takeUnless { useLive }, artistChoice, previewEdition)
    }
    val session = remember(state.loadId, trackKey, chosen) { StageTake.Session() }

    /** Another song of the story: looked for by its name, and the queue goes on after it. */
    fun playLink(link: GeniusLink) {
        NuvioToastController.show("Looking for “${link.title}”…")
        scope.launch {
            val hits = runCatching { catalog.searchSongs("${link.title} ${link.artist}") }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrDefault(emptyList())
            val wanted = GeniusParse.squash(stageSongTitle(link.title))
            val found = hits.firstOrNull { t -> t.isAvailable && GeniusParse.squash(stageSongTitle(t.title)).let { it == wanted || it.startsWith(wanted) } && t.artists.any { a -> GeniusParse.squash(a.name).let { it.isNotEmpty() && it in GeniusParse.squash(link.artist) } } }
            if (found == null) NuvioToastController.show("“${link.title}” was not found")
            else {
                player.playTrackNext(found)
                player.playUpNext(found)
            }
        }
    }

    val studioEnabled = byteGallery.profile == com.nuvio.app.features.profiles.ProfileRepository.activeProfileId &&
        byteGallery.identity == byteProfileState.activeProfile?.id &&
        com.nuvio.app.features.tonight.ByteOption.enabled in byteGallery.options &&
        com.nuvio.app.features.tonight.ByteOption.studio in byteGallery.options
    val studioLoad = state.loadId
    var checkingSong by remember(studioLoad, track?.videoId, byteGallery.target, studioEnabled, settings.stageDirectorProfiles) {
        mutableStateOf(false)
    }
    var studioHits by remember(state.loadId, track?.videoId, byteGallery.target, studioEnabled) {
        mutableStateOf<List<MusicTrack>?>(null)
    }
    val studioIdentity = remember(studioEnabled, track, album, artist, byteGallery.studio, studioHits) {
        if (!studioEnabled || track == null) null else
            com.nuvio.app.features.tonight.StudioIdentity.resolve(track, album, artist, byteGallery.studio, studioHits)
    }
    val studioSong = studioIdentity?.song
    fun queueDirection(candidate: com.nuvio.app.features.tonight.StudioSong) {
        if (player.state.value.loadId != studioLoad || player.state.value.track?.videoId != track?.videoId) return
        val queued = com.nuvio.app.features.tonight.ByteNuvio.requestStudio(byteGallery.target, candidate)
        NuvioToastController.show(if (queued) "Direction queued for Byte" else "Queue full or Byte busy")
    }
    LaunchedEffect(checkingSong, state.loadId, track, album, artist, byteGallery.target, studioEnabled) {
        if (!checkingSong || !studioEnabled || track == null) return@LaunchedEffect
        try {
            val query = studioIdentity?.query
            val found = if (query == null) emptyList() else withContext(Dispatchers.IO) {
                catalog.searchSongs(query)
            }
            if (player.state.value.loadId != studioLoad) return@LaunchedEffect
            studioHits = found
            val match = com.nuvio.app.features.tonight.StudioIdentity.resolve(track, album, artist, byteGallery.studio, found)
            if (match.song != null) queueDirection(match.song) else NuvioToastController.show(match.hint)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            NuvioToastController.show("Song lookup unavailable · try again")
        } finally {
            checkingSong = false
        }
    }
    val studioProfile = remember(studioSong, byteGallery.studio) {
        studioSong?.let { byteGallery.studio.resolve(it) }
    }
    val studioCues = remember(studioSong, byteGallery.studio, settings.stageDirectorProfiles) {
        if (settings.stageDirectorProfiles && studioSong != null) byteGallery.studio.cuesFor(studioSong) else emptyList()
    }
    val profile = remember(ref?.name, state.albumTitle, track?.albumTitle, track?.title, settings.stageDirectorProfiles, studioProfile) {
        if (!settings.stageDirectorProfiles) null else studioProfile ?: StageTreatmentProfile.resolve(
            ref?.name, track?.albumTitle?.takeIf { it.isNotBlank() } ?: state.albumTitle,
            stageSongTitle(track?.title.orEmpty()))
    }
    FanartStage(
        state = state, player = player, lyrics = lyrics, arts = arts, note = note, settings = settings, map = map, parts = live?.parts, memory = memory, film = film, reduced = reducedMotion, profile = profile, studioCues = studioCues,
        facts = facts, onLink = ::playLink, performance = performance, cursorEnabled = cursorEnabled,
        chosenProduction = chosen, savedTake = activeTake?.takeIf { previewEdition == null }, takeSession = session,
        items = { toQueue, toStory ->
            buildList {
                val song: MusicTrack = track ?: return@buildList
                val menuLoad = state.loadId
                if (account.signedIn) {
                    val liked = MusicLikedSongs.isLiked(song.videoId, account.liked, overrides)
                    add(MusicMenuItem(StageAction.Like, if (liked) "Take the heart away" else "Like", if (liked) null else "it goes in Liked songs", stays = true) { MusicLikedSongs.toggle(catalog, song.videoId, liked) })
                }
                add(MusicMenuItem(StageAction.Queue, "Queue", "what plays next", stays = true) { toQueue() })
                add(MusicMenuItem(StageAction.Radio, "Radio", "songs like this") { MusicRadioStarter.song(song.videoId, song.title, song.artists) })
                (song.albumBrowseId ?: album?.browseId)?.takeIf { it.startsWith("MPRE") }?.let { id -> add(MusicMenuItem(StageAction.Album, "Album", state.albumTitle) { onClose(); onOpenAlbum(id) }) }
                (ref?.browseId ?: artist?.id)?.let { id -> add(MusicMenuItem(StageAction.Artist, "Artist", ref?.name ?: artist?.name) { onClose(); onOpenArtist(id) }) }
                // fork:discover - whoever is heard is one step from the library.
                ref?.browseId?.takeIf { it.startsWith("UC") && !library.contains(it) && !library.working.containsKey(it) }?.let { id ->
                    add(MusicMenuItem(StageAction.AddArtist, "Add ${ref.name}", "to your library") { MusicLibraryRepository.add(id, catalog); NuvioToastController.show("${ref.name} is now in your library") })
                }
                add(MusicMenuItem(StageAction.Playlist, "Add to a playlist") { PlaylistPicker.request(listOf(song.toPlaylistTrack(album))) })
                if (realVideo) add(MusicMenuItem(StageAction.FillScreen, "Fill the screen", "with the video") { MusicPlayback.setVideoView(MusicVideoView.Fullscreen) })
                // Also where a song has no video of its own: the player would go on looking for the next one's.
                if (state.mode == MusicPlayMode.Video) {
                    add(MusicMenuItem(StageAction.Video, "Back to the song", "without the video") { player.switchMode(MusicPlayMode.Audio) })
                } else add(MusicMenuItem(StageAction.Video, "Watch the video") {
                    NuvioToastController.show("Looking for the video…")
                    player.switchMode(MusicPlayMode.Video)
                })
                add(MusicMenuItem(StageAction.Volume, "Volume", "${state.volume}   ‹ ›", stays = true, step = { by -> player.setVolume((player.state.value.volume + by * 5).coerceIn(0, 100)) }) {})
                add(MusicMenuItem(StageAction.Shuffle, "Shuffle", if (state.shuffled) "on" else "off", stays = true) { player.setShuffled(!state.shuffled) })
                add(
                    MusicMenuItem(StageAction.Repeat, "Repeat", when (state.repeat) { MusicRepeat.Off -> "off"; MusicRepeat.All -> "everything"; MusicRepeat.One -> "this song" }, stays = true) {
                        player.setRepeat(MusicRepeat.entries[(state.repeat.ordinal + 1) % MusicRepeat.entries.size])
                    },
                )
                if (!realVideo && chosen != null) {
                    performanceControls(settings, chosen, session, state.durationMs, song.videoId,
                        trackKey, artistChoiceKey, artistChoice, ref?.name, saved, legacy, useLive, previewEdition,
                        reducedMotion, { player.state.value.loadId == menuLoad &&
                            player.state.value.track?.videoId == song.videoId && StageCoachOwner.current() == owner },
                        { previewEdition = it }, { useLive = it })
                }
                if (!realVideo && activeTake == null) add(MusicMenuItem(StageAction.Unleashed, "Director Unleashed", when {
                    !settings.stageUnleashed -> "Off"
                    reducedMotion -> "Paused for reduced motion"
                    ((lyrics.shown as? LyricsUi.Ready)?.lyrics as? Lyrics.Synced)?.lines
                        ?.takeIf { it.isNotEmpty() && FanartShowRules.canShow(it) } == null -> "On · artwork only"
                    else -> "On · " + (profile?.label ?: chosen?.signature?.name ?: "Director")
                }, stays = true) {
                    if (!settings.stageUnleashed && !reducedMotion) {
                        priorView = FanartStageMemory.view
                        FanartStageMemory.view = FanartMusicRules.View.Words
                    } else if (settings.stageUnleashed) {
                        priorView?.let { FanartStageMemory.view = it }
                        priorView = null
                    }
                    change { it.copy(stageUnleashed = !it.stageUnleashed) }
                })
                val timing = ((lyrics.shown as? LyricsUi.Ready)?.lyrics as? Lyrics.Synced)?.let { if (lyrics.listening) ", timing the words…" else if (it.isWordTimed) ", timed by word" else ", timed by line" }.orEmpty()
                val style = when { !settings.lyricsOn -> "off"; settings.lyricShow -> "the show$timing"; settings.lyricStyle == LyricStyle.Scroll -> "one large line"; else -> settings.lyricStyle.label }
                if (!unleashed && activeTake == null) add(
                    MusicMenuItem(StageAction.Words, "Words", style, stays = true) {
                        change { s ->
                            when {
                                !s.lyricsOn -> s.copy(lyricsOn = true, lyricShow = true)
                                s.lyricShow -> s.copy(lyricShow = false, lyricStyle = LyricStyle.Scroll)
                                s.lyricStyle == LyricStyle.entries.last() -> s.copy(lyricsOn = false)
                                else -> s.copy(lyricStyle = s.lyricStyle.next())
                            }
                        }
                    },
                )
                // fork:pop-ups
                if (facts.story.isNotEmpty()) add(MusicMenuItem(StageAction.Story, "The story", "what the lines mean, and other songs", stays = true) { toStory() })
                // fork:stage-taste
                if (settings.lyricShow) {
                    if (!unleashed && activeTake == null) add(MusicMenuItem(StageAction.Profiles, "Director 2.0 profiles", when {
                        !settings.stageDirectorProfiles -> "off · experimental"
                        reducedMotion -> "on · paused for reduced motion"
                        else -> "on · " + (profile?.label ?: "standard direction")
                    }, stays = true) { change { it.copy(stageDirectorProfiles = !it.stageDirectorProfiles) } })
                    if (settings.stageDirectorProfiles && studioEnabled) {
                        val pending = byteGallery.studio.requests.firstOrNull {
                            it.song.video == studioSong?.video && it.live(java.time.Instant.now())
                        }
                        val hint = when {
                            pending != null -> if (pending.posted) "Awaiting Byte" else "Queued for sync"
                            checkingSong -> "Checking song ID…"
                            studioSong == null -> studioIdentity?.hint ?: "Song details unavailable"
                            studioProfile != null -> "Using " + studioProfile.label + " · OK to request a new direction"
                            else -> "Send this song, artist and album to Byte"
                        }
                        add(MusicMenuItem(StageAction.Direction, "Request Byte direction", hint, stays = true) {
                            when {
                                pending != null || checkingSong -> NuvioToastController.show(hint)
                                studioSong != null -> queueDirection(studioSong)
                                studioIdentity?.query != null -> checkingSong = true
                                else -> NuvioToastController.show(hint)
                            }
                        })
                    }
                    if (!unleashed && activeTake == null) add(MusicMenuItem(StageAction.Cues, "Track cue sheets", when {
                        !settings.stageCueSheets -> "Off"
                        reducedMotion -> "Paused for reduced motion"
                        studioCues.isNotEmpty() -> "Byte · " + studioCues.size + " cues"
                        else -> "Local · song sections"
                    }, stays = true) { change { it.copy(stageCueSheets = !it.stageCueSheets) } })
                    if (!unleashed && activeTake == null) add(MusicMenuItem(StageAction.Type, "Intelligent typography", if (settings.stageTypography) "On" else "Off", stays = true) {
                        change { it.copy(stageTypography = !it.stageTypography) }
                    })
                    val audioHint = when {
                        !settings.stageListening -> "Off"
                        reducedMotion -> "Paused for reduced motion"
                        map?.unavailable == true -> "Audio analysis unavailable"
                        map?.map?.complete != true -> "Waiting for audio analysis"
                        live?.parts?.complete == true -> "On · audio and stems"
                        else -> "On · audio"
                    }
                    if (!unleashed && activeTake == null) add(MusicMenuItem(StageAction.Listening, "Musical anticipation", audioHint, stays = true) {
                        change { it.copy(stageListening = !it.stageListening) }
                    })
                    val living = LivingArtMode.read(settings.stageLivingArt)
                    fun moveLight(by: Int) = change { current ->
                        current.copy(stageLivingArt = LivingArtMode.read(current.stageLivingArt).step(by).name)
                    }
                    val lightLabel = when {
                        living == LivingArtMode.Off -> "Off"
                        reducedMotion -> "Paused for reduced motion"
                        living == LivingArtMode.Director -> "Director · " +
                            living.resolve(chosen?.copy(profile = profile)).label
                        else -> living.label
                    }
                    if (!unleashed && activeTake == null) add(MusicMenuItem(StageAction.Living, "Living artwork", "$lightLabel   ‹ ›", stays = true,
                        step = { by -> moveLight(by) }) { moveLight(1) })
                    add(MusicMenuItem(StageAction.Commentary, "Director’s commentary", if (FanartStageMemory.commentary) "on" else "off", stays = true) {
                        FanartStageMemory.commentary = !FanartStageMemory.commentary
                    })
                    FanartStageMemory.did?.let { what ->
                        add(MusicMenuItem(StageAction.More, "More of this", "${StageTaste.label(what)}, also Page Up", stays = true) { teachStage(what, 1) })
                        add(MusicMenuItem(StageAction.Less, "Less of this", "${StageTaste.label(what)}, also Page Down", stays = true) { teachStage(what, -1) })
                    }
                    if (settings.stageTaste.isNotEmpty()) add(MusicMenuItem(StageAction.Forget, "Forget what I like", "the Stage does everything again") { change { it.copy(stageTaste = emptyMap()) } })
                }
                // fork:word-signs
                if (settings.lyricShow && activeTake == null) add(MusicMenuItem(StageAction.Pictures, "Word pictures", if (settings.wordSigns) "on: a heart with love, a moon with midnight" else "off", stays = true) { change { it.copy(wordSigns = !it.wordSigns) } })
                add(
                    MusicMenuItem(StageAction.Pops,
                        "Pop-ups",
                        when {
                            settings.geniusApiKey.isBlank() -> "need a Genius key: Settings, Keys"
                            settings.geniusApiKey.trim().removePrefix("Bearer ").trim() == refusedKey -> "Genius did not accept the key"
                            !settings.popUps -> "off"
                            settings.popSound -> "with a plop"
                            else -> "without a sound"
                        },
                        stays = true,
                    ) {
                        change { s ->
                            when {
                                !s.popUps -> s.copy(popUps = true, popSound = true)
                                s.popSound -> s.copy(popSound = false)
                                else -> s.copy(popUps = false)
                            }
                        }
                    },
                )
                // fork:the-band - the voice taken out, or one part alone. A song that is not apart yet is asked for when it is chosen.
                if (state.mode != MusicPlayMode.Video) {
                    val heard = heardNow?.takeIf { it.first == state.loadId }?.second ?: Heard.All
                    val word = when {
                        !settings.songParts -> "off"
                        heard != Heard.All && live?.audible != true -> "${heard.word}, in a moment   ‹ ›"
                        else -> "${heard.word}   ‹ ›"
                    }
                    add(MusicMenuItem(StageAction.Hear, "Hear", word, stays = true, step = { by ->
                        if (settings.songParts) SongPartsLive.hear(state.loadId, Heard.entries[(heard.ordinal + by + Heard.entries.size) % Heard.entries.size])
                    }) {
                        if (settings.songParts) SongPartsLive.hear(state.loadId, Heard.All)
                        change { it.copy(songParts = !it.songParts) }
                    })
                }
                val key = lyrics.syncKey
                if (key != null && (lyrics.shown as? LyricsUi.Ready)?.lyrics is Lyrics.Synced) {
                    val moved = (lyrics.sync as? LyricSyncState.Offset)?.offsetMs ?: 0L
                    val word = if (moved == 0L) "in time" else "${abs(moved) / 100 / 10f} s ${if (moved < 0) "earlier" else "later"}"
                    add(MusicMenuItem(StageAction.Timing, "Words earlier or later", "$word   ‹ ›", stays = true, step = { by -> MusicLyricSync.nudge(key, by * 100L) }) { MusicLyricSync.reset(key) })
                }
                if (!realVideo && !unleashed && activeTake == null) {
                    val environment = StageEnvironment.read(settings.stageEnvironment)
                    fun selectEnvironment(by: Int) {
                        change { it.copy(stageEnvironment = StageEnvironment.read(it.stageEnvironment).step(by).name) }
                        FanartStageMemory.view = FanartMusicRules.View.Visual
                    }
                    val sceneName = when {
                        reducedMotion && environment != StageEnvironment.Off -> "Paused for reduced motion"
                        environment == StageEnvironment.Director -> "Director · " +
                            environment.resolve(chosen?.copy(profile = profile)).label
                        else -> environment.label
                    }
                    add(MusicMenuItem(StageAction.Environment, "Stage environment", "$sceneName   ‹ ›", stays = true,
                        step = { by -> selectEnvironment(by) }) { selectEnvironment(1) })
                    if (environment != StageEnvironment.Off && settings.lyricShow) {
                        add(MusicMenuItem(StageAction.Interludes, "Scenes between lyrics", if (settings.stageInterludes) "On" else "Off", stays = true) {
                            change { it.copy(stageInterludes = !it.stageInterludes) }
                            FanartStageMemory.view = FanartMusicRules.View.Words
                        })
                    }
                }
                add(
                    MusicMenuItem(StageAction.Visual, "Visual", if (unleashed) "Director environment" else settings.visualiserStyle.title, stays = true) {
                        if (!unleashed && activeTake == null) change { it.copy(stageEnvironment = StageEnvironment.Off.name, visualiserStyle = VisualiserStyle.entries[(it.visualiserStyle.ordinal + 1) % VisualiserStyle.entries.size]) }
                        FanartStageMemory.view = FanartMusicRules.View.Visual
                    },
                )
                FanartStageMemory.art?.let { art ->
                    ArtistOpenArt.creditOf(art)?.let { credit ->
                        add(MusicMenuItem(StageAction.Credit, "Artwork credit", "${credit.author.take(55)} / ${credit.license}", stays = true) {
                            runCatching { artworkUri.openUri(credit.page) }.onFailure { NuvioToastController.show("Could not open the artwork source") }
                        })
                    }
                    bytePhotos.firstOrNull { it.localUri == art }?.let { photo ->
                        val credit = photo.source
                        if (photo.personal) {
                            add(MusicMenuItem(StageAction.PersonalCredit, "Personal artwork", "Local photo · stays on this PC", stays = true) {})
                        } else {
                            add(MusicMenuItem(StageAction.ByteCredit, "Byte artwork credit", "${credit.author.take(55)} / ${credit.license}", stays = true) {
                                runCatching { artworkUri.openUri(credit.page) }.onFailure { NuvioToastController.show("Could not open the artwork source") }
                            })
                        }
                    }
                    val left = (arts - art).size
                    if (left > 0) add(MusicMenuItem(StageAction.NextPicture, "Next picture", "${arts.indexOf(art) + 1} of ${arts.size}", stays = true) { FanartStageMemory.further++ })
                    add(
                        MusicMenuItem(StageAction.Exclude, "Not this picture", if (left == 0) "the cover comes in its place" else "never shown again") {
                            change { it.copy(leftOutPictures = it.leftOutPictures + art) }
                            ArtistGalleryFingerprints.rememberRejectedInBackground(art)
                        },
                    )
                }
                // fork:third-act - the words of the whole song as its picture, to keep.
                val said = ((lyrics.shown as? LyricsUi.Ready)?.lyrics as? Lyrics.Synced)?.lines?.map { it.text }?.filter { it.isNotBlank() }.orEmpty()
                FanartStageMemory.art?.takeIf { said.isNotEmpty() }?.let { art ->
                    add(MusicMenuItem(StageAction.SavePicture, "Save the word picture", "this picture, made of the words of the song") {
                        val name = stageSongTitle(song.title)
                        val by = ref?.name.orEmpty()
                        NuvioToastController.show("Writing the picture…")
                        posterScope.launch {
                            val file = runCatching { StagePoster.make(posterContext, art, said.joinToString(" "), name, by, posterResolver, posterFont, com.nuvio.app.features.home.fanart.FanartInk.Accent)?.let { savePicture(it, StagePoster.fileName(name, by)) } }.getOrNull()
                            NuvioToastController.show(if (file == null) "The picture could not be made" else "Saved in Pictures, Nuvio")
                        }
                    })
                }
                refreshTarget?.let { target ->
                    add(MusicMenuItem(StageAction.Refresh, "Refresh artist artwork", refreshStatus[target.key] ?: "Find new pictures", stays = true) {
                        val admission = ArtistArtworkRefresh.request(target, known, sourceArts)
                        NuvioToastController.show(when (admission) {
                            ArtistRefreshAdmission.Queued -> "Searching for new artist pictures"
                            ArtistRefreshAdmission.Already -> "Artist artwork is already being checked"
                            ArtistRefreshAdmission.CoolingDown -> "Please wait before refreshing again"
                            ArtistRefreshAdmission.Busy -> "Artwork refresh is busy; try again later"
                        })
                    })
                }
                byteArtist?.let { exact ->
                    if (byteGallery.profile == com.nuvio.app.features.profiles.ProfileRepository.activeProfileId &&
                        byteGallery.identity == byteProfileState.activeProfile?.id &&
                        byteGallery.options.containsAll(setOf(com.nuvio.app.features.tonight.ByteOption.enabled,
                            com.nuvio.app.features.tonight.ByteOption.artistArtwork))) {
                        add(MusicMenuItem(StageAction.AddPhoto, "Add personal artwork", "Choose JPEG or PNG photos", stays = true) {
                            com.nuvio.app.features.tonight.ByteNuvio.importPersonalArtwork(byteGallery.target, exact)
                        })
                        add(MusicMenuItem(StageAction.RequestPhoto, "Request Byte artwork",
                            com.nuvio.app.features.tonight.ByteArtistGallery.status(byteGallery, exact), stays = true) {
                            val queued = com.nuvio.app.features.tonight.ByteNuvio.requestArtist(byteGallery.target, exact)
                            NuvioToastController.show(if (queued) "Artist request queued for Byte" else "Already requested, cooling down, or Byte busy")
                        })
                    }
                }
                val restore = allArts.filter { it in leftOut }.toSet() + reviewed?.takeIf { it.rejected == leftOut }?.restore.orEmpty()
                val out = restore.size
                if (out > 0) add(MusicMenuItem(StageAction.Restore, "Bring pictures back", if (out == 1) "1 left out" else "$out left out") { change { it.copy(leftOutPictures = it.leftOutPictures - restore) } })
                add(MusicMenuItem(StageAction.HideTitle, "Hide the title and time", if (settings.fadeQueue) "when nothing is pressed" else "never", stays = true) { change { it.copy(fadeQueue = !it.fadeQueue) } })
                add(MusicMenuItem(StageAction.Stop, "Stop the music") { player.stop() })
            }
        },
        onClose = onClose, modifier = modifier,
    )
}

@Composable
private fun DirectorCommentary(monitor: StageQualityMonitor) {
    val report by produceState(monitor.commentary, monitor) {
        while (true) {
            value = monitor.commentary
            delay(200L)
        }
    }
    if (report.isBlank()) return
    Box(Modifier.fillMaxSize().padding(48.dp), contentAlignment = Alignment.TopStart) {
        Column(Modifier.width(548.dp).background(Color(0xE6111018)).padding(20.dp)) {
            androidx.compose.foundation.text.BasicText("DIRECTOR’S COMMENTARY",
                style = androidx.compose.ui.text.TextStyle(color = Color(0xFFCAA7FF), fontSize = 18.sp, letterSpacing = 2.sp))
            androidx.compose.foundation.text.BasicText(report, Modifier.padding(top = 10.dp),
                style = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 23.sp, lineHeight = 31.sp))
        }
    }
}

private fun MutableList<MusicMenuItem>.performanceControls(
    settings: MusicLibrarySettings, chosen: StagePersonality.Production, session: StageTake.Session,
    duration: Long, video: String, trackKey: String?, artistKey: String?, artist: Int?, name: String?,
    saved: StageTake?, legacy: Int?, live: Boolean, preview: Int?, reduced: Boolean,
    current: () -> Boolean, audition: (Int?) -> Unit, useLive: (Boolean) -> Unit,
) {
    val labels = StageTake.editions
    val pinned = saved != null || legacy != null
    fun write(message: String, edit: (MusicLibrarySettings) -> MusicLibrarySettings): Boolean {
        if (trackKey == null || !current()) {
            NuvioToastController.show("Check the active profile and song")
            return false
        }
        val ok = MusicLibraryRepository.saveStageChoice(edit)
        NuvioToastController.show(if (ok) message else "Could not save Stage changes")
        return ok
    }
    fun cycle(by: Int) {
        if (current()) audition((chosen.edition + by).mod(labels.size))
    }
    if (!reduced) {
        val source = when {
            preview != null -> "Preview"
            pinned && !live -> "Saved"
            artist != null -> "Artist"
            else -> "Director"
        }
        add(MusicMenuItem(StageAction.Edition, "Performance edition", "$source · ${labels[chosen.edition]}   ‹ ›",
            stays = true, step = { by -> cycle(by) }) { cycle(1) })
        if (preview != null) add(MusicMenuItem(StageAction.EndPreview, "End preview", "Return to the previous edition", stays = true) {
            audition(null)
        })
        if (saved != null) add(MusicMenuItem(StageAction.UseLive, if (live) "Play saved performance" else "Try current settings",
            if (live) labels[saved.code and 3] else "Keep the saved version", stays = true) {
            audition(null)
            useLive(!live)
        })
        if (saved == null || live || preview != null) {
            add(MusicMenuItem(StageAction.Save, if (saved == null) "Save this performance" else "Update saved performance",
                if (trackKey == null) "Waiting for active profile" else labels[chosen.edition] + " · this song",
                stays = true) {
                if (trackKey == null || video.isBlank()) {
                    NuvioToastController.show("A profile and song ID are required")
                } else {
                    val take = StageTake.capture(chosen, settings, duration, session.timeline)
                    if (write("Saved · " + labels[chosen.edition]) { prefs ->
                        prefs.copy(stagePerformances = prefs.stagePerformances + (trackKey to take.encode()),
                            stageEditions = prefs.stageEditions - video)
                    }) {
                        audition(null)
                        useLive(false)
                    }
                }
            })
        }
    }
    if (pinned) add(MusicMenuItem(StageAction.Release, "Release saved performance", "Use artist or automatic direction", stays = true) {
        if (write("Saved performance released") { prefs ->
            prefs.copy(stagePerformances = prefs.stagePerformances - requireNotNull(trackKey), stageEditions = prefs.stageEditions - video)
        }) {
            audition(null)
            useLive(false)
        }
    })
    if (artistKey != null) {
        fun prefer(by: Int) {
            val next = ((artist ?: -1) + 1 + by).mod(5) - 1
            val label = labels.getOrNull(next) ?: "Automatic"
            if (write("Artist preference · $label") { prefs ->
                prefs.copy(stageArtistEditions = if (next < 0) prefs.stageArtistEditions - artistKey
                    else prefs.stageArtistEditions + (artistKey to next))
            }) audition(null)
        }
        val label = artist?.let { labels[it] } ?: "Automatic"
        add(MusicMenuItem(StageAction.ArtistEdition, "Artist edition", "${name.orEmpty().take(24)} · $label   ‹ ›",
            stays = true, step = { by -> prefer(by) }) { prefer(1) })
    }
}
