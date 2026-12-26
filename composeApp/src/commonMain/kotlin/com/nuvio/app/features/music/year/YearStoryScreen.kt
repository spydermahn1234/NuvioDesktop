// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import com.nuvio.app.features.home.fanart.FanartClock
import com.nuvio.app.features.home.fanart.FanartFacts
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import com.nuvio.app.core.ui.nuvioArtworkRequestSize
import com.nuvio.app.features.player.AppShortcutAction
import com.nuvio.app.features.player.appShortcutMatches

// fork:your-year: the story's slides, drawn in the Shelf home's dark look (its 96 dp margins, its spaced-capitals
// breadcrumb with the accent slash, the accent taken from the art). [YearStoryHost] draws it while a story is open.

internal object YearStoryLayout {
    /** Each slide's share played, for the progress row: past slides full, later ones empty, the current by step and clock. */
    fun progress(s: YearStoryState): List<Float> {
        val firsts = s.steps.indices.filter { s.steps[it].stepInSlide == 0 }
        val current = firsts.indexOfLast { it <= s.index }
        return firsts.mapIndexed { n, start ->
            when {
                n < current -> 1f
                n > current -> 0f
                else -> {
                    val count = (firsts.getOrNull(n + 1) ?: s.steps.size) - start
                    val d = s.step.durationMs
                    val inStep = if (d > 0) (s.elapsedMs.toFloat() / d).coerceIn(0f, 1f) else 1f
                    ((s.index - start + inStep) / count).coerceIn(0f, 1f)
                }
            }
        }
    }

    /** The title whose art goes behind the slide at [step], when it has one. */
    fun line(slide: YearSlide, step: Int): YearLine? = when (slide) {
        is YearSlide.TopArtists -> slide.artists.firstOrNull()
        is YearSlide.TopSongs -> slide.songAt(step)
        is YearSlide.MusicTopDay -> slide.song
        is YearSlide.FirstAndLast -> slide.first
        is YearSlide.Rewatched -> slide.film
        is YearSlide.LateNight -> slide.film
        is YearSlide.TopShows -> slide.shows.firstOrNull()
        is YearSlide.Binge -> slide.show
        is YearSlide.Finished -> slide.shows.firstOrNull()
        is YearSlide.Dropped -> slide.show
        else -> null
    }
}

/**
 * The story at [state]: OK pauses, Left and Right step, Back leaves. [picturesFor] gives a title's pictures: by default
 * the looked-up ones once they arrive ([rememberYearPictures]), the title's own art until then. Every picture is drawn
 * through [LocalYearPicture].
 */
@Composable
fun YearStoryScreen(
    state: YearStoryState,
    picturesFor: @Composable (YearSlide, YearLine) -> YearPictures = { s, l -> rememberYearPictures(s, l) },
    modifier: Modifier = Modifier,
) {
    val step = state.step
    val slide = step.slide
    val pictures = YearStoryLayout.line(slide, step.stepInSlide)?.let { picturesFor(slide, it) }
    val sharp = pictures != null && pictures.sharp && pictures.backdrop != null
    // fork:your-year: the poster or cover beside the words, on the slides that have a card shape.
    val cardShape = YearArtRules.cardShape(slide)
    val card = pictures?.card?.takeIf { cardShape != null }
    // fork:your-year: the summary's wall of the year's pictures, from every slide's titles; shown with four or more.
    val wallLines = remember(state.steps) { YearArtRules.wallLines(state.steps) }
    val wall = if (slide is YearSlide.Summary) {
        wallLines.mapNotNull { (s, l) -> (picturesFor(s, l).card ?: l.art)?.let { it to YearArtRules.wallShape(s) } }
            .distinctBy { it.first }
            .take(YearArtRules.WALL_MAX)
    } else {
        emptyList()
    }
    val walled = YearArtRules.wallShown(wall.size)
    val accent = FanartInk.Accent
    LaunchedEffect(Unit) {
        var last = withFrameMillis { it }
        while (true) {
            val now = withFrameMillis { it }
            YearStory.tick(now - last)
            last = now
        }
    }
    // fork:your-year: each slide slides its words in (fade up, ENTER_DP from the right); keyed on the slide's first
    // step, so stepping between slides and Left/Right onto another slide replay it, but Top songs' clip steps do not.
    // The breadcrumb, progress row and backdrop stay put.
    val slideStart = state.index - step.stepInSlide
    val enter = remember(slideStart) { Animatable(0f) }
    LaunchedEffect(slideStart) { enter.animateTo(1f, tween(YearMotionRules.ENTER_MS, easing = FastOutSlowInEasing)) }
    val enterShiftPx = with(LocalDensity.current) { YearMotionRules.ENTER_DP.dp.toPx() }
    // fork:fanart-look (Nick, Dec 26): a page of the look. Flat black, Inter, the one accent, small type, no gradients: the wash
    // of the art's colour that was here had rings on the TV. On the look's page of 1920.
    val minute = remember(state.index) { com.nuvio.app.features.tonight.TonightClock.now().minuteOfDay }
    BoxWithConstraints(modifier.fillMaxSize().background(FanartInk.Dark).onPreviewKeyEvent(::yearStoryKey).focusable()) {
        val unit = with(LocalDensity.current) { maxWidth.toPx() }.coerceAtLeast(1f) / 1920f
        CompositionLocalProvider(LocalDensity provides Density(unit, 1f), LocalFanartFont provides fanartFontFamily()) {
        pictures?.let { YearBackdrop(it, state) }
        if (walled) YearWall(wall)

        Row(Modifier.fillMaxWidth().padding(start = 96.dp, end = 96.dp, top = 40.dp).height(4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            YearStoryLayout.progress(state).forEach { played ->
                Box(Modifier.weight(1f).fillMaxHeight().background(FanartInk.Light.copy(alpha = 0.4f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(played).background(accent))
                }
            }
        }
        // Where we are, as on every page: the act heavy, the slash, what the slide is.
        Row(Modifier.padding(start = 96.dp, top = 78.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            FanartText(slide.act.name, 40, FontWeight.Black, FanartInk.Light, Modifier.alignByBaseline(), shadow = true)
            FanartText("/", 40, FontWeight.SemiBold, accent, Modifier.alignByBaseline())
            FanartText(YearWords.say(slide.kicker), 40, FontWeight.Light, FanartInk.Light, Modifier.alignByBaseline(), shadow = true)
            if (state.paused) {
                FanartText("/", 40, FontWeight.SemiBold, accent, Modifier.alignByBaseline())
                FanartText("Paused", 40, FontWeight.Light, FanartInk.Light, Modifier.alignByBaseline(), shadow = true)
            }
        }
        FanartClock(minute, FanartInk.Light, Modifier.align(Alignment.TopEnd).padding(top = 64.dp, end = 96.dp), shadow = true)

        Box(
            Modifier.fillMaxSize().padding(start = 96.dp, end = 96.dp, top = 180.dp, bottom = 120.dp).graphicsLayer {
                alpha = enter.value
                translationX = enterShiftPx * (1f - enter.value)
            },
            contentAlignment = Alignment.CenterStart,
        ) {
            // The words of a slide with a picture end before the slash.
            val kept = if (yearWordsKept(slide)) YEAR_WORDS_WIDTH else null
            when (slide) {
                is YearSlide.MusicMinutes -> Figure(slide.figure, accent, state.index, slide.source)
                is YearSlide.FilmHours -> Figure(slide.figure, accent, state.index)
                is YearSlide.SeriesEpisodes -> Figure(slide.figure, accent, state.index)
                is YearSlide.TopArtists -> Ranked(slide.artists, accent, thumbs = slide.artists.map { picturesFor(slide, it).card }, thumbShape = YearArtRules.thumbShape(slide), width = kept)
                is YearSlide.TopSongs -> {
                    // Every song's cover, so the slot stays put for a step whose song has none; each row's thumbnail too.
                    val covers = slide.songs.map { picturesFor(slide, it).card }
                    val rank = slide.rankAt(step.stepInSlide)
                    WithCard(covers.any { it != null }, words = { Ranked(slide.songs, accent, rank, upTo = rank, thumbs = covers, thumbShape = YearArtRules.thumbShape(slide)) }) {
                        Crossfade(targetState = covers.getOrNull(rank - 1), animationSpec = tween(600), label = "yearSongCover") { url ->
                            if (url != null) YearCard(url, YearCardShape.Square)
                            else Spacer(Modifier.size(yearCardHeight(YearCardShape.Square)))
                        }
                    }
                }
                is YearSlide.FilmGenres -> Ranked(slide.genres, accent)
                is YearSlide.TopShows -> Ranked(slide.shows, accent, thumbs = slide.shows.map { picturesFor(slide, it).card }, thumbShape = YearArtRules.thumbShape(slide), width = kept)
                is YearSlide.Finished -> Ranked(slide.shows, accent, thumbs = slide.shows.map { picturesFor(slide, it).card }, thumbShape = YearArtRules.thumbShape(slide), width = kept)
                is YearSlide.MusicEra -> Title(YearLine(YearWords.say(slide.era), detail = slide.detail), accent)
                is YearSlide.MusicTopDay -> TitleCard(card, cardShape, accent) { Title(slide.song, accent) }
                is YearSlide.Rewatched -> TitleCard(card, cardShape, accent) { Title(slide.film, accent, width = kept) }
                is YearSlide.LateNight -> TitleCard(card, cardShape, accent) { Title(slide.film, accent, width = kept) }
                is YearSlide.BusiestMonth -> Title(YearLine(YearWords.say(slide.month)), accent)
                is YearSlide.Binge -> TitleCard(card, cardShape, accent) { Title(slide.show, accent, width = kept) }
                is YearSlide.Dropped -> TitleCard(card, cardShape, accent) { Title(slide.show, accent, width = kept) }
                is YearSlide.UsualHour -> Title(YearLine(slide.time), accent)
                is YearSlide.FirstAndLast -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(96.dp)) {
                    val sides = listOf("First" to slide.first, "Last" to slide.last)
                    // Each song's own cover above its label; when only one has a cover, the other keeps its space.
                    val covers = sides.map { (_, line) -> picturesFor(slide, line).card }
                    sides.forEachIndexed { i, (label, line) ->
                        Column(Modifier.weight(1f)) {
                            if (covers.any { it != null }) {
                                val url = covers[i]
                                if (url != null) YearCard(url, YearCardShape.Square, height = 300.dp)
                                else Spacer(Modifier.size(300.dp))
                                Spacer(Modifier.height(40.dp))
                            }
                            FanartText(label, 38, FontWeight.Light, FanartInk.Light, shadow = true)
                            Spacer(Modifier.height(20.dp))
                            Title(line, accent, large = 72)
                        }
                    }
                }
                is YearSlide.Summary -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(96.dp)) {
                    listOfNotNull(slide.music, slide.films, slide.series).forEach { figure ->
                        Column(Modifier.weight(1f)) { Figure(figure, accent, state.index, size = 140) }
                    }
                }
            }
        }
    }    }
}

/** The open story over the app, focused so its keys reach it; nothing while [YearStory] is closed. */
@Composable
fun YearStoryHost(modifier: Modifier = Modifier) {
    val state by YearStory.state.collectAsStateWithLifecycle()
    val story = state ?: return
    val focus = remember { FocusRequester() }
    YearStoryScreen(story, modifier = modifier.focusRequester(focus))
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    // fork:your-year: the Top songs clips; leaving the story cancels this, which stops its clip and resets the duck.
    LaunchedEffect(Unit) { YearClips.follow(YearStory.state) }
    // fork:your-year: this slide's and the next slide's pictures, looked up a slide ahead and their bytes warmed.
    val platformContext = LocalPlatformContext.current
    val imageLoader = SingletonImageLoader.get(platformContext)
    LaunchedEffect(Unit) {
        val warmed = HashSet<String>()
        YearArt.follow(YearStory.state) { pictures ->
            listOfNotNull(pictures.card, pictures.backdrop).filter { warmed.add(it) }.forEach { url ->
                imageLoader.enqueue(ImageRequest.Builder(platformContext).data(url).nuvioArtworkRequestSize().build())
            }
        }
    }
}

/**
 * A big number, its unit in the accent, the line under it. The number counts up from zero over COUNT_MS each time the
 * story reaches [index]; by time, not the step's clock, as the Summary waits at duration 0.
 */
@Composable
private fun Figure(figure: YearFigure, accent: Color, index: Int, source: String? = null, size: Int = 240) {
    val share = remember(index) { Animatable(0f) }
    LaunchedEffect(index) { share.animateTo(1f, tween(YearMotionRules.COUNT_MS, easing = FastOutSlowInEasing)) }
    Column {
        FanartText(YearMotionRules.countUp(figure.number, share.value), size, FontWeight.Black, FanartInk.Light, shadow = true, lineHeight = 1f)
        FanartText(YearWords.say(figure.unit), size / 5 + 4, FontWeight.Light, FanartInk.Light, shadow = true)
        figure.detail?.let { Spacer(Modifier.height(20.dp)); FanartText(YearWords.say(it), 38, FontWeight.SemiBold, FanartInk.Light, shadow = true) }
        source?.let { Spacer(Modifier.height(24.dp)); FanartText(it, 32, FontWeight.Light, FanartInk.Light, shadow = true) }
    }
}

/**
 * #1 first; with [upTo], only ranks from the bottom up to it are shown, and [current] is lit. With a [thumbShape] and
 * at least one of [thumbs] (each row's picture, by index), every row gets a thumbnail between its rank and its words
 * ([YearThumb]: a placeholder tile for a row whose picture is missing, dimmed with an unlit row's words), so the words
 * stay aligned; without, the rows are exactly as before. The 22 dp gap is kept: five 108 dp poster rows take
 * 5 x 108 + 4 x 22 = 628 dp of the 780 dp content height, and the words ellipsize in what is left of the width (with
 * Top songs' cover beside them too).
 */
@Composable
private fun Ranked(lines: List<YearLine>, accent: Color, current: Int? = null, upTo: Int = 1, thumbs: List<String?> = emptyList(), thumbShape: YearCardShape? = null, width: Int? = null) {
    val thumbed = thumbShape?.takeIf { thumbs.any { it != null } }
    // One size for the whole list, so a long name makes no row smaller than the others. Room for the thumbnail is kept before it is there.
    val beside = 120f + (thumbShape?.let { yearThumbHeight(it).value * it.ratio + YEAR_THUMB_GAP } ?: 0f)
    val size = if (width == null) 52 else yearTitleSize(lines.map { it.title }, 52, 38, width - beside, 1)
    Column(if (width != null) Modifier.widthIn(max = width.dp) else Modifier, verticalArrangement = Arrangement.spacedBy(22.dp)) {
        lines.forEachIndexed { i, line ->
            val rank = i + 1
            if (rank < upTo) return@forEachIndexed
            val lit = current == null || current == rank
            Row(verticalAlignment = Alignment.CenterVertically) {
                FanartText("$rank", 64, if (lit) FontWeight.Black else FontWeight.ExtraLight, FanartInk.Light.copy(alpha = if (lit) 1f else 0.55f), Modifier.width(120.dp), shadow = true)
                if (thumbed != null) {
                    YearThumb(thumbs.getOrNull(i), line.title, thumbed, alpha = if (lit) 1f else 0.55f)
                    Spacer(Modifier.width(YEAR_THUMB_GAP.dp))
                }
                Column {
                    val ink = FanartInk.Light.copy(alpha = if (lit) 1f else 0.55f)
                    FanartText(line.title, size, if (lit) FontWeight.Black else FontWeight.ExtraLight, ink, shadow = true, lineHeight = 1.12f)
                    listOfNotNull(line.subtitle, line.detail?.let(YearWords::say)).takeIf { it.isNotEmpty() }?.let { FanartFacts(it, 32, FontWeight.Light, ink, shadow = true) }
                }
            }
        }
    }
}

/**
 * [words] on the left, then, when [card] is set, the poster or cover on the right: [YEAR_CARD_GAP] apart, both centred
 * vertically, the words taking what is left (their lines ellipsize before the card). Without a card, just [words],
 * exactly as before.
 */
@Composable
private fun TitleCard(card: String?, shape: YearCardShape?, accent: Color, words: @Composable () -> Unit) {
    if (card == null || shape == null) {
        words()
        return
    }
    WithCard(true, words) { YearCard(card, shape) }
}

/** [words] beside [side] (on the right, [YEAR_CARD_GAP] apart, centred vertically) when [shown]; else [words] alone. */
@Composable
private fun WithCard(shown: Boolean, words: @Composable () -> Unit, side: @Composable () -> Unit) {
    if (!shown) {
        words()
        return
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { words() }
        Spacer(Modifier.width(YEAR_CARD_GAP.dp))
        side()
    }
}

/** One title, big, with its subtitle and its detail in the accent. */
@Composable
private fun Title(line: YearLine, accent: Color, large: Int = 120, width: Int? = null) {
    val size = if (width == null) large else yearTitleSize(listOf(line.title), large, 56, width.toFloat(), 2)
    Column(if (width != null) Modifier.widthIn(max = width.dp) else Modifier) {
        FanartText(line.title, size, FontWeight.Black, FanartInk.Light, shadow = true, maxLines = 2, lineHeight = 1.04f)
        line.subtitle?.let { Spacer(Modifier.height(12.dp)); FanartText(it, large / 3, FontWeight.Light, FanartInk.Light, shadow = true) }
        line.detail?.let {
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FanartText("/", 38, FontWeight.SemiBold, accent, Modifier.alignByBaseline())
                FanartText(YearWords.say(it), 38, FontWeight.SemiBold, FanartInk.Light, Modifier.alignByBaseline(), shadow = true)
            }
        }
    }
}

/** The slides are written in capitals (the phone shows them so); the look has none: "12 PLAYS ON 3 MARCH" is "12 plays on 3 March". */
internal object YearWords {
    private val names = setOf("january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december")
    private val kept = Regex("""S\d+|E\d+|AM|PM""")

    fun say(text: String): String = text.split(' ').joinToString(" ") { w ->
        val low = w.lowercase()
        when {
            kept.matches(w) -> w
            low in names -> low.replaceFirstChar { it.uppercase() }
            else -> low
        }
    }.replaceFirstChar { it.uppercase() }
}

/** OK pauses, Left and Right step, Back or Escape leaves; the key's release is taken too. */
private fun yearStoryKey(event: KeyEvent): Boolean {
    val action: (() -> Unit) = when {
        event.key == Key.Enter || event.key == Key.NumPadEnter || event.key == Key.DirectionCenter -> YearStory::ok
        event.key == Key.DirectionLeft -> YearStory::left
        event.key == Key.DirectionRight -> YearStory::right
        event.key == Key.Back || event.key == Key.Escape || appShortcutMatches(AppShortcutAction.GoBack, event) -> YearStory::close
        else -> return false
    }
    if (event.type == KeyEventType.KeyDown) action()
    return true
}
