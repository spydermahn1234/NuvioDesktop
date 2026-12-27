package com.nuvio.app.features.premiere
// FORK (Spyder): Nick's premiere, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.LocalPlatformContext
import com.nuvio.app.features.home.fanart.FanartClock
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.shelves.ShelfBackdropGrids
import com.nuvio.app.features.home.shelves.ShelfToneArea
import com.nuvio.app.features.home.shelves.ShelfToneRules
import com.nuvio.app.features.preroll.ShuffledQuestion
import kotlinx.coroutines.delay
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.premiere_continue
import nuvio.composeapp.generated.resources.premiere_name
import nuvio.composeapp.generated.resources.premiere_next_question
import nuvio.composeapp.generated.resources.premiere_reveal
import nuvio.composeapp.generated.resources.premiere_start_film
import nuvio.composeapp.generated.resources.trivia_not_right
import nuvio.composeapp.generated.resources.trivia_held_short
import nuvio.composeapp.generated.resources.trivia_skip
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/*
 * fork:premiere-trivia - a Premiere's trivia (Nick, 27 Dec 2026): the film's name at the top left, one very large thing with light words
 * under it at the left, the subject of the picture free at the right, and what can be done as one line of words at the foot.
 */

/** What can be done with a question that has no options. */
enum class PremiereChoice(internal val label: StringResource) {
    Reveal(Res.string.premiere_reveal),
    Next(Res.string.premiere_next_question),
    Continue(Res.string.premiere_continue),
    Start(Res.string.premiere_start_film),
}

/** The words' column; the picture's subject mostly stands to the right of it. */
private const val COLUMN = 900

/** Above the words: the number as tall as the page allows and what it counts, or else the heading. */
@Composable
private fun Lead(figure: PremiereRules.Figure?, unit: String?, heading: String?, clock: State<Long>) {
    if (figure != null) {
        val size = 330.coerceAtMost((COLUMN / (figure.at(1f).length * 0.64f)).toInt())
        Box(Modifier.drawWithContent { clipPath(edge(this.size.width, this.size.height)) { this@drawWithContent.drawContent() } }) {
            CountingText(figure, { clock.value.eased(0L, 1_500L) }, size, Modifier.graphicsLayer { translationY = this.size.height * (1f - clock.value.eased(0L, 700L)) })
        }
        if (unit != null) FanartText(unit, 84, FontWeight.Black, FanartInk.Light, Modifier.width(COLUMN.dp).rises(clock, 150, dy = 30f), shadow = true, maxLines = 2, lineHeight = 1f)
    } else if (heading != null) {
        FanartText(
            heading, if (heading.length <= 18) 124 else 96, FontWeight.Black, FanartInk.Light,
            Modifier.width(COLUMN.dp).rises(clock, 0, dy = 40f), shadow = true, maxLines = 3, lineHeight = 1.02f,
        )
    }
}

private fun wordsSize(length: Int, lead: Boolean): Int = when {
    lead -> if (length <= 100) 58 else 52
    length <= 70 -> 92
    else -> 72
}

/** A fact. The number to count up is the one that came with it, or else the one worth it in its words. */
@Composable
internal fun PremiereTold(text: String, clock: State<Long>, heading: String? = null, figure: String? = null, unit: String? = null) {
    val number = remember(text, figure) { PremiereRules.figure(figure ?: text) }
    Standing {
        Lead(number, unit, heading, clock)
        val lead = number != null || heading != null
        FanartText(
            text, wordsSize(text.length, lead), FontWeight.ExtraLight, FanartInk.Light,
            Modifier.width(COLUMN.dp).padding(top = if (lead) 26.dp else 0.dp).rises(clock, 250), shadow = true, maxLines = 7, lineHeight = 1.2f,
        )
    }
}

/**
 * A question to think about, and then its answer in the same place. Until [revealed] the answer is not on the page at all, not even
 * unseen: nothing that measures or reads the page can give it away.
 */
@Composable
internal fun PremiereReveal(question: ShuffledQuestion, revealed: Boolean, clock: State<Long>) {
    if (!revealed) {
        val number = remember(question) { question.figure?.let(PremiereRules::figure) }
        Standing {
            Lead(number, null, question.heading, clock)
            val lead = number != null || question.heading != null
            FanartText(
                question.question, wordsSize(question.question.length, lead), FontWeight.ExtraLight, FanartInk.Light,
                Modifier.width(COLUMN.dp).padding(top = if (lead) 26.dp else 0.dp).rises(clock, 250), shadow = true, maxLines = 6, lineHeight = 1.2f,
            )
        }
        return
    }
    val since = rememberCardClock(Unit)
    val answer = question.answer.orEmpty()
    // All three together have to fit between the two lines: many words take a wider column.
    val width = if (question.question.length + answer.length + question.explanation.orEmpty().length > 230) 1_240.dp else 1_000.dp
    Standing {
        FanartText(question.question, 50, FontWeight.ExtraLight, FanartInk.Light, Modifier.width(width), shadow = true, maxLines = 5, lineHeight = 1.18f)
        FanartText(
            answer, when { answer.length <= 24 -> 120; answer.length <= 60 -> 84; else -> 60 }, FontWeight.Black, FanartInk.Light,
            Modifier.width(width).padding(top = 28.dp).rises(since, 0, dy = 50f), shadow = true, maxLines = 5, lineHeight = 1.05f,
        )
        question.explanation?.let {
            FanartText(it, 50, FontWeight.ExtraLight, FanartInk.Light, Modifier.width(width).padding(top = 28.dp).rises(since, 250, dy = 30f), shadow = true, maxLines = 5, lineHeight = 1.18f)
        }
    }
}

/** At the left, in the middle of what is between the name and the line at the foot. */
@Composable
private fun Standing(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().padding(start = 60.dp, top = 130.dp, bottom = 150.dp), verticalArrangement = Arrangement.Center) { content() }
}

/** What stays while the cards change: the film's name, the clock where there is no hall, and the words at the foot. */
@Composable
internal fun BoxScope.PremiereFrame(
    title: String,
    clock: Boolean,
    held: Boolean,
    source: String?,
    notRight: (() -> Unit)?,
    skip: (() -> Unit)?,
    choices: List<PremiereChoice>,
    cursor: Int,
    onChoice: (PremiereChoice) -> Unit,
) {
    Row(Modifier.align(Alignment.TopStart).padding(start = 60.dp, top = 44.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        FanartText(stringResource(Res.string.premiere_name), 50, FontWeight.Black, FanartInk.Light, shadow = true)
        Slash(50)
        FanartText(title, 50, FontWeight.Light, FanartInk.Light, Modifier.widthIn(max = 1_150.dp), shadow = true)
    }
    if (clock) PremiereClock(Modifier.align(Alignment.TopEnd).padding(top = 40.dp, end = 60.dp))

    // The keys go through these; a click does the same.
    Row(Modifier.align(Alignment.BottomStart).padding(start = 60.dp, bottom = 54.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        choices.forEachIndexed { i, choice ->
            if (i > 0) Slash(50, Modifier.alignByBaseline())
            val lit = i == cursor
            FanartText(
                stringResource(choice.label), if (lit) 62 else 50, if (lit) FontWeight.Black else FontWeight.Light, FanartInk.Light,
                Modifier.alignByBaseline().pointerInput(choice) { detectTapGestures { onChoice(choice) } }, shadow = true,
            )
        }
    }
    // For the mouse only, as they were; Back does the last one.
    val aside = buildList<Pair<String, (() -> Unit)?>> {
        if (held) add(stringResource(Res.string.trivia_held_short) to null)
        if (source != null) add(source to null)
        if (notRight != null) add(stringResource(Res.string.trivia_not_right) to notRight)
        if (skip != null) add(stringResource(Res.string.trivia_skip) to skip)
    }
    Row(Modifier.align(Alignment.BottomEnd).padding(end = 60.dp, bottom = 60.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        aside.forEachIndexed { i, (words, act) ->
            if (i > 0) Slash(34)
            if (act == null) FanartText(words, 34, if (held && i == 0) FontWeight.Black else FontWeight.Light, FanartInk.Light, shadow = true)
            else PremiereWord(words, onClick = act)
        }
    }
}

@Composable
private fun Slash(size: Int, modifier: Modifier = Modifier) = FanartText("/", size, FontWeight.SemiBold, FanartInk.Accent, modifier, shadow = true)

@Composable
private fun PremiereClock(modifier: Modifier) {
    val minute by produceState(minuteNow()) {
        while (true) {
            delay(5_000)
            value = minuteNow()
        }
    }
    FanartClock(minute, FanartInk.Light, modifier, shadow = true)
}

private fun minuteNow(): Int = java.time.LocalTime.now().let { it.hour * 60 + it.minute }

/** Where words can stand: the column and the two lines. */
private val WORDS = listOf(
    ShelfToneArea(0.03f, 0.12f, 0.53f, 0.86f, 0f),
    ShelfToneArea(0.03f, 0.03f, 0.6f, 0.11f, 0f),
    ShelfToneArea(0.03f, 0.88f, 0.97f, 0.96f, 0f),
)

/** The cinema's own brightness of a picture: a little under the full one, so that the words lead. */
private const val CINEMA_BRIGHTNESS = 72

/** How far the whole picture is darkened: evenly, and only as far as the words on it need. */
@Composable
internal fun rememberPremiereDark(url: String?): Float {
    val context = LocalPlatformContext.current
    var level by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(url) {
        val grid = url?.let { ShelfBackdropGrids.cached(it) ?: ShelfBackdropGrids.load(context, it) }
        // 1 is white: until a picture is known it is as dark as it can get.
        level = grid?.let { g -> WORDS.mapNotNull { ShelfToneRules.level(g, it, 1920f, 1080f) }.maxOrNull() } ?: 1f
    }
    val dark by animateFloatAsState(1f - FanartRules.brightness(level ?: 1f, CINEMA_BRIGHTNESS), tween(600), label = "premiereDark")
    return dark
}
