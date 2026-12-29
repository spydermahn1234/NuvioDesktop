// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.touchlab.kermit.Logger
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.music.LyricLine
import com.nuvio.app.features.music.MusicPlayback
import com.nuvio.app.features.music.library.MusicLibraryRepository
import com.nuvio.app.features.music.library.MusicPlayLog
import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongSection
import com.nuvio.app.features.music.visualiser.SongShape
import com.nuvio.app.features.sleepcheck.SleepCheckInput
import com.nuvio.app.features.watchprogress.WatchProgressClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * fork:stage-rehearsal - the Stage's large drawings are made once before anybody sees the Stage. The first time each is drawn, Windows builds a
 * program for the graphics card, and the picture stood still for 0.3 to 0.8 seconds in the middle of a song (Dec 28 2026: at the first drop, the
 * slash through the video). Here they are drawn into a layer that lets nothing through, one at a time, while nobody touches a key.
 */

/** What is drawn, one after another. */
internal enum class StageRehearsalPart(val atMs: Long) { Video(2_600), Flash(3_030), Cut(3_150), Rest(12_000), Place(0), PlacePeople(0), /** fork:words-inside */ PlaceWords(0) }

internal object StageRehearsalRules {
    /** So long nobody has touched anything: a key would have to wait for the drawing. */
    const val STILL_MS = 1_200L
    const val POLL_MS = 300L

    /** How long to wait still; 0: now. A clock that was set back counts as still. */
    fun waits(nowMs: Long, touchedMs: Long): Long = (STILL_MS - (nowMs - touchedMs)).takeIf { it in 1..STILL_MS } ?: 0L
}

/** A video of one still frame with somebody in it. */
internal expect fun rehearsalFilm(): StageFilm?

/** A small picture with its depth, and whoever is in it. */
internal expect fun rehearsalPlace(): Pair<StagePlace, StageCutout>?

private val log = Logger.withTag("StageRehearsal")

/** Once in the app's life, for somebody who plays music. Leaves off when the Stage opens: it draws them itself then. */
@Composable
internal fun StageRehearsal(hidden: Boolean) {
    var part by remember { mutableStateOf<StageRehearsalPart?>(null) }
    var film by remember { mutableStateOf<StageFilm?>(null) }
    var place by remember { mutableStateOf<Pair<StagePlace, StageCutout>?>(null) }
    val library by MusicLibraryRepository.state.collectAsStateWithLifecycle()
    val settings = library.settings
    val wanted = settings.tabEnabled && settings.lyricShow && settings.lyricsOn
    val covered by rememberUpdatedState(hidden)
    LaunchedEffect(wanted) {
        if (!wanted || StageRehearsalMemory.done) return@LaunchedEffect
        delay(StageRehearsalMemory.AFTER_START_MS)
        try {
            if (withContext(Dispatchers.Default) { MusicPlayLog.entries.value.isEmpty() }) return@LaunchedEffect
            withContext(Dispatchers.Default) {
                film = rehearsalFilm()
                place = rehearsalPlace()
            }
            for (next in StageRehearsalPart.entries) {
                while (true) {
                    if (MusicPlayback.nowPlayingOpen.value) return@LaunchedEffect
                    val wait = if (covered) StageRehearsalRules.STILL_MS else StageRehearsalRules.waits(WatchProgressClock.nowEpochMs(), SleepCheckInput.lastAtMs())
                    if (wait == 0L) break
                    delay(minOf(wait, StageRehearsalRules.POLL_MS))
                }
                val from = withFrameNanos { it }
                part = next
                // The first frame lays it out and draws it; the one after the next comes once the card has it.
                repeat(3) { withFrameNanos { } }
                val took = withFrameNanos { it } - from
                part = null
                log.i { "${next.name}: ${took / 1_000_000} ms" }
            }
        } finally {
            StageRehearsalMemory.done = true
            part = null
            film?.close()
            film = null
            place = null
        }
    }
    part?.let { StageRehearsalPage(it, film, place) }
}

private object StageRehearsalMemory {
    const val AFTER_START_MS = 4_000L
    var done = false
}

private val LINES = listOf(LyricLine(2_000, "Hold the light until the morning"), LyricLine(20_000, "One more boat"))
private val SHAPE = SongShape(listOf(SongSection(0L, 60_000L, SectionKind.Verse)), drops = listOf(3_000L))

/** One part, drawn as the Stage draws it, into a layer whose every colour is taken away. */
@Composable
internal fun StageRehearsalPage(part: StageRehearsalPart, film: StageFilm?, place: Pair<StagePlace, StageCutout>?) {
    val nothing = remember { Paint().apply { colorFilter = ColorFilter.colorMatrix(ColorMatrix(FloatArray(20))) } }
    Box(
        Modifier.fillMaxSize().drawWithContent {
            drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), nothing) }
            drawContent()
            drawIntoCanvas { it.restore() }
        },
    ) {
        when (part) {
            StageRehearsalPart.Video, StageRehearsalPart.Flash, StageRehearsalPart.Cut, StageRehearsalPart.Rest -> if (film != null) {
                val position = remember(part) { mutableStateOf(part.atMs) }
                CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) { FanartVideoShow(film, "Nuvio", LINES, 60_000, position, null, null, SHAPE, reduced = false) }
            }
            StageRehearsalPart.Place, StageRehearsalPart.PlacePeople, StageRehearsalPart.PlaceWords -> if (place != null) Canvas(Modifier.fillMaxSize()) {
                val unit = size.width / PAGE
                if (unit <= 0f) return@Canvas
                val tall = size.height / unit
                val camera = StageCamera(0.05f, 6f, 3f)
                val look = PlaceLook(0.5f, 0.2f, StageLight(500f, 200f, 1.6f, 1f, 1_400f, 400f, 0.4f), listOf(0.5f), 1f)
                val people = part == StageRehearsalPart.PlacePeople
                val brush = if (people) place.first.people(place.second, camera, tall, PictureFrame.NONE, look) else place.first.picture(camera, tall, PictureFrame.NONE, look)
                scale(unit, Offset.Zero) {
                    // They come and go, so half seen is drawn too: that is a program of its own.
                    if (part == StageRehearsalPart.PlaceWords) for (kind in PlaceMask.entries) {
                        drawContext.canvas.saveLayer(Rect(0f, 0f, PAGE, tall), Paint())
                        drawRect(androidx.compose.ui.graphics.Color.Gray, Offset(200f, 200f), Size(600f, 300f))
                        drawRect(place.first.mask(camera, tall, PictureFrame.NONE, 0.5f, kind), Offset.Zero, Size(PAGE, tall), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
                        drawContext.canvas.restore()
                    } else if (brush != null) for (alpha in if (people) listOf(0.5f, 1f) else listOf(1f)) drawRect(brush, Offset.Zero, Size(PAGE, tall), alpha = alpha)
                    // fork:third-act - their shape filled with words, the old film and the page without colour: each is a program of its own.
                    if (people && brush != null) {
                        drawContext.canvas.saveLayer(Rect(0f, 0f, PAGE, tall), Paint())
                        drawRect(androidx.compose.ui.graphics.Color.Black, Offset.Zero, Size(PAGE, tall))
                        drawRect(brush, Offset.Zero, Size(PAGE, tall), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
                        drawContext.canvas.restore()
                        drawRect(androidx.compose.ui.graphics.Color.Gray, Offset.Zero, Size(PAGE, tall), blendMode = androidx.compose.ui.graphics.BlendMode.Color)
                        drawRect(androidx.compose.ui.graphics.Color.Gray, Offset.Zero, Size(PAGE, tall), blendMode = androidx.compose.ui.graphics.BlendMode.Saturation)
                    }
                }
            }
        }
    }
}
