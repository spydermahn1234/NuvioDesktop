// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.music.LyricLine
import com.nuvio.app.features.music.parts.SongParts
import com.nuvio.app.features.music.visualiser.Onset
import com.nuvio.app.features.music.visualiser.SongShape
import com.nuvio.app.features.music.visualiser.TrackMap
import com.nuvio.app.features.trailer.TrailerPlaybackSource
import kotlinx.coroutines.delay

/*
 * fork:inside-the-video - the words stand in the music video itself, behind whoever moves in it (Nick, Dec 27 2026; mockup:
 * "Nuvio Stage: second act"). The player goes on playing the video for its sound; its picture is a window of its own that
 * nothing can be drawn into, so the Stage reads the same video a second time, a little ahead, has a model cut the people out
 * of every frame on the graphics card, and draws all three: the picture, the words, the people.
 */

/** One moment of the video. */
internal interface FilmFrame {
    /** The picture filling a page of [tall], as bright as [bright]. */
    fun picture(tall: Float, bright: Float): Brush

    /** Only the people in it, clear where nobody is. */
    fun people(tall: Float): Brush
}

/** The video, read a little ahead of where it is played. */
internal interface StageFilm {
    /** The frame that is on at [ms]; null while it is not there yet. Says where the video is, too: call it for every frame drawn. */
    fun at(ms: Long): FilmFrame?

    /** Readiness polling must not take ownership of the frame being drawn. */
    fun availableAt(ms: Long): Boolean = at(ms) != null

    /** Where the people are between two moments, as far as that is read: [COLS] x [ROWS], 0..1. */
    fun covers(fromMs: Long, toMs: Long): FloatArray?

    /** It cannot be done on this computer, or not fast enough. */
    val failed: Boolean

    fun close()

    companion object {
        const val COLS = 48
        const val ROWS = 27
    }
}

/** Null where it cannot be done at all. */
internal expect fun openStageFilm(source: TrailerPlaybackSource): StageFilm?

/** The video for the Stage while [on]; null until it can be shown at the place it is played at, and when it cannot be. */
@Composable
internal fun rememberStageFilm(source: TrailerPlaybackSource?, on: Boolean, position: State<Long>): StageFilm? {
    var film by remember { mutableStateOf<StageFilm?>(null) }
    var ready by remember { mutableStateOf(false) }
    DisposableEffect(source, on) {
        val opened = if (on && source != null) openStageFilm(source) else null
        film = opened
        ready = false
        onDispose { film = null; ready = false; opened?.close() }
    }
    LaunchedEffect(film) {
        val now = film ?: return@LaunchedEffect
        var missing = 0
        while (true) {
            if (now.failed) { ready = false; return@LaunchedEffect }
            // After a jump the last frame stays for a moment; a video that has lost its way gives the player's own picture back.
            missing = if (now.availableAt(position.value)) 0 else missing + 1
            ready = if (missing == 0) true else ready && missing < 25
            delay(100)
        }
    }
    return film.takeIf { on && ready }
}

private const val DARK = 0.68f
private const val LOOK_MS = 900L

/** [FanartShow] in a video: lines as posters, some of them on the kick, and at a drop the slash cuts the video. */
@Composable
internal fun FanartVideoShow(
    film: StageFilm,
    title: String,
    lines: List<LyricLine>,
    durationMs: Long,
    position: State<Long>,
    map: TrackMap?,
    parts: SongParts?,
    shape: SongShape,
    reduced: Boolean,
    modifier: Modifier = Modifier,
    wordSigns: Boolean = true,
    taste: StageTaste = StageTaste(),
) {
    val font = LocalFanartFont.current
    val resolver = LocalFontFamilyResolver.current
    val measurer = remember(resolver) { TextMeasurer(resolver, Density(1f), LayoutDirection.Ltr, 96) }
    val heavy = remember(font) { TextStyle(fontFamily = font, fontWeight = FontWeight.Black, fontSize = SET.sp, letterSpacing = (SET * -0.035f).sp) }
    val scenes = remember(title, lines, durationMs) { FanartShowRules.scenes(title, lines, durationMs) }
    val storyHistory = remember(title, lines, film) { arrayOfNulls<StageCinema.Plan>(1) }
    val story = remember(shape, durationMs, position, storyHistory) {
        val at = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { position.value }
        StageCinema.revise(storyHistory[0], StageCinema.plan(shape, durationMs), at).also { storyHistory[0] = it }
    }
    val show = remember(scenes, shape, map, reduced, story) {
        // Real footage uses the same typography system; no photo-only illustrative acts.
        FanartDirector.Show(List(scenes.size) { FanartDirector.Act.Poster }, emptyList(), null)
    }
    val signed = remember(scenes, show, story, wordSigns, reduced) {
        if (!wordSigns || reduced) emptyMap() else SignRules.plan(scenes, show.acts).filterKeys { i ->
            val s = scenes[i]
            HybridLyrics.canIllustrate(s, story.beat(s.words.firstOrNull()?.fromMs ?: s.inMs))
        }
    }
    // Video gets the same fixed-glyph treatment; photo contact sheets and depth focus never replace real footage.
    val treatmentHistory = remember(scenes, reduced) { arrayOfNulls<List<StageTreatments.Cue>>(1) }
    val treatments = remember(scenes, show, story, signed, reduced, taste) {
        val fresh = StageTreatments.plan(scenes, show.acts, story, signed.keys, reduced = reduced, allowLetters = taste.score(StageTaste.LETTER_MATCH) > -StageTaste.MOST, allowSheet = false, allowFocus = false)
        val atMs = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { position.value }
        StageTreatments.revise(treatmentHistory[0], fresh, atMs).also { treatmentHistory[0] = it }
    }
    val matchLayouts = remember(treatments, scenes, heavy, measurer) {
        treatments.associateWith { cue ->
            (scenes[cue.first].words.single().text + scenes[cue.last].words.single().text).toSet()
                .associateWith { ch -> measurer.measure(ch.toString(), heavy, softWrap = false, maxLines = 1) }
        }
    }
    val at by remember(scenes) { derivedStateOf { FanartShowRules.sceneAt(scenes, position.value) } }
    val set = remember(film, scenes, show, heavy, measurer) { HashMap<Int, ShowScene>() }
    val last = remember(film) { arrayOfNulls<FilmFrame>(1) }
    var high by remember { mutableStateOf(1080f) }
    val pages = remember(film, scenes, high, heavy, measurer, reduced) { LinkedHashMap<Int, HybridPage>() }
    fun page(i: Int, now: Long): HybridPage? {
        val s = scenes.getOrNull(i) ?: return null
        if (s.kind != FanartShowRules.Kind.Line) return null
        pages[i]?.takeIf { it.tall == high }?.let { return it }
        if (i in signed) return null
        return run {
            val from = maxOf(s.inMs, now)
            val seen = film.covers(from, from + LOOK_MS) ?: film.covers(now - LOOK_MS, now + LOOK_MS)
            hybridPage(s, story.beat(s.words.firstOrNull()?.fromMs ?: s.inMs), high,
                seen?.let { people(it, high)?.faces }.orEmpty(), measurer, heavy)?.also {
                if (pages.size >= 12) pages.remove(pages.keys.first())
                pages[i] = it
            }
        }
    }
    // Prepare on the lyric-index transition, not on every decoded video frame.
    remember(at, pages, story) {
        page(at, androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { position.value })
        scenes.getOrNull(at + 1)?.takeIf { it.kind == FanartShowRules.Kind.Line && at + 1 !in signed }?.let {
            measureHybrid(it, story.beat(it.words.firstOrNull()?.fromMs ?: it.inMs), measurer, heavy)
        }
    }

    Canvas(modifier.fillMaxSize()) {
        val unit = size.width / PAGE
        if (unit <= 0f) return@Canvas
        val tall = size.height / unit
        if (tall != high) high = tall
        val now = position.value
        val frame = film.at(now)?.also { last[0] = it } ?: last[0]
        // Where the words can stand is settled when a line comes, from where the people will be in the next second.
        fun scene(i: Int): ShowScene? = scenes.getOrNull(i)?.let { s ->
            set.getOrPut(i) {
                val laid = s.words.map { measurer.measure(it.text, heavy, softWrap = false, maxLines = 1) }
                val firsts = s.words.mapIndexed { n, w -> if (w.text.isEmpty()) 0f else laid[n].getBoundingBox(0).width / SET }
                // After a jump into the middle of a line its beginning was never read: from where the video is, then.
                val from = maxOf(s.inMs, now)
                val seen = film.covers(from, from + LOOK_MS) ?: film.covers(now - LOOK_MS, now + LOOK_MS)
                val who = seen?.let { people(it, tall) }
                val cells = FanartShowRules.poster(laid.map { it.size.width / SET }, firsts, who, s.words.map { FanartShowRules.hasTail(it.text) })
                // Nobody knows yet where they are: behind them all is never on a face.
                ShowScene(s, s.words.mapIndexed { n, w -> ShowWord(w, if (seen == null) cells[n].copy(front = false) else cells[n], laid[n], landing(w, map)) }, if (show.acts[i] == FanartDirector.Act.Weight) FanartDirector.Act.Weight else FanartDirector.Act.Poster)
            }
        }
        val music = parts?.takeIf { it.has(now) }
        val motion = story.frame(now, if (reduced) 0f else FanartShowRules.pulse(map?.sinceLast(Onset.KICK, now, 500L)), music?.level(com.nuvio.app.features.music.parts.Part.Bass, now) ?: 0f, music?.level(com.nuvio.app.features.music.parts.Part.Voice, now) ?: 0f, reduced)
        val kick = motion.kick
        val match = treatments.firstOrNull { now in it.fromMs until it.toMs && it in matchLayouts && story.impactAt(now, CUT_MS) == null && taste.score(StageTaste.LETTER_MATCH) > -StageTaste.MOST &&
            show.acts.getOrNull(it.first) == FanartDirector.Act.Poster && show.acts.getOrNull(it.last) == FanartDirector.Act.Poster }
        val lyric = page(at, now)?.takeIf { HybridLyrics.owns(it.scene, now) }
        val prior = scenes.getOrNull(at - 1)
        val priorHybrid = prior?.kind == FanartShowRules.Kind.Line && (at - 1 !in signed || pages.containsKey(at - 1))
        val ordinary = HybridLyrics.legacy(lyric != null, priorHybrid,
            previous = { scene(at - 1)?.takeIf { FanartShowRules.gone(it.scene, now) < 1f } },
            current = { scene(at) },
        ).filter { it.scene.kind != FanartShowRules.Kind.Rest }
        val here = if (match == null) ordinary else emptyList()
        fun DrawScope.whole() {
            drawRect(FanartInk.Dark, Offset.Zero, Size(PAGE, tall))
            val bright = if (lyric != null) 1f else if (ordinary.isEmpty()) 1f else 1f - (1f - DARK) * ordinary.maxOf { FanartShowRules.come(it.scene, now) * (1f - FanartShowRules.gone(it.scene, now)) }
            frame?.let { drawRect(it.picture(tall, bright), Offset.Zero, Size(PAGE, tall)) }
            // fork:word-signs
            fun named(over: Boolean) = here.forEach { h -> signed[scenes.indexOf(h.scene)]?.let { sign(it, h, now, 1f, onPink = false, kick, tall, over) } }
            named(over = false)
            here.forEach { act(it, now, 1f, front = false, onPink = false, kick, map, reduced, tall, parts, cinemaBeat = motion.beat) }
            named(over = true)
            if (here.isNotEmpty()) frame?.let { drawRect(it.people(tall), Offset.Zero, Size(PAGE, tall)) }
            here.forEach { act(it, now, 1f, front = true, onPink = false, kick, map, reduced, tall, parts, cinemaBeat = motion.beat) }
            if (match == null && lyric != null) drawHybrid(lyric, now, onPink = false, reduced = reduced)
            if (match != null) matchLayouts[match]?.let { laid ->
                letterMatch(match, scenes[match.first].words.single().text, scenes[match.last].words.single().text, laid, now, tall)
            }
        }
        scale(unit, Offset.Zero) {
            val drop = if (reduced || lyric != null) null else story.impactAt(now, CUT_MS)
            if (drop == null) whole() else {
                com.nuvio.app.core.ui.FirstDraws.saw("the slash through the video") // fork:stage-rehearsal
                val since = now - drop
                val apart = 150f * (1f - FanartDirector.smooth((since - 250L) / 650f)) * (since / 60f).coerceAtMost(1f)
                val lean = SLASH_LEAN * tall / 2f
                drawRect(FanartInk.Dark, Offset.Zero, Size(PAGE, tall))
                for (side in intArrayOf(-1, 1)) {
                    val x = PAGE / 2f + side * apart * 0.3f
                    val half = Path().apply { moveTo(x + lean, 0f); lineTo(x + side * PAGE, 0f); lineTo(x + side * PAGE, tall); lineTo(x - lean, tall); close() }
                    clipPath(half) { withTransform({ translate(side * apart * 0.3f, -side * apart) }) { whole() } }
                }
                if (apart > 1f) drawLine(FanartInk.Accent, Offset(PAGE / 2f + lean, 0f), Offset(PAGE / 2f - lean, tall), maxOf(4f, apart * 0.26f))
            }
        }
    }
}

private const val CUT_MS = 900L

/** Whoever is in the video for the next second, as the show knows the singer in a picture. */
private fun people(map: FloatArray, tall: Float): FanartShowRules.Singer? {
    if (map.none { it > 0.5f }) return null
    val sums = CutoutRules.sums(map, StageFilm.COLS, StageFilm.ROWS)
    val head = CutoutRules.head(map, StageFilm.COLS, StageFilm.ROWS)
    return FanartShowRules.Singer(
        listOfNotNull(head?.let { FanartShowRules.Box(it.left * PAGE, it.top * tall, it.right * PAGE, it.bottom * tall) }),
        behind = { b -> CutoutRules.cover(sums, StageFilm.COLS, StageFilm.ROWS, b.left / PAGE, b.top / tall, b.right / PAGE, b.bottom / tall) },
    )
}
