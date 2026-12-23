package com.nuvio.app.features.preroll

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.requestFocusLogged
import com.nuvio.app.features.home.fanart.FanartCutHost
import com.nuvio.app.features.home.fanart.FanartCutKind
import com.nuvio.app.features.home.fanart.FanartCutLines
import com.nuvio.app.features.home.fanart.FanartCutter
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.premiere.PremiereArt
import com.nuvio.app.features.premiere.PremiereCanvas
import com.nuvio.app.features.premiere.PremiereFact
import com.nuvio.app.features.premiere.PremiereLine
import com.nuvio.app.features.premiere.PremiereQuiz
import com.nuvio.app.features.premiere.PremiereWord
import com.nuvio.app.features.premiere.rememberCardClock
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.trivia_held
import nuvio.composeapp.generated.resources.trivia_not_right
import nuvio.composeapp.generated.resources.trivia_origin_ai
import nuvio.composeapp.generated.resources.trivia_origin_metadata
import nuvio.composeapp.generated.resources.trivia_origin_wikipedia
import nuvio.composeapp.generated.resources.trivia_skip
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The least time a slide stays before the next one, unless the viewer advances first. Longer slides
 * stay longer: see [slideReadingTimeMs].
 */
const val TRIVIA_SLIDE_DURATION_MS = 7_000L

/**
 * The pre-show: trivia slides that advance on their own, then a short multiple-choice quiz, in the fan-art look
 * (fork:premiere): the film's own art, darkened, a fact with its number as tall as the page, and the slash between two.
 *
 * Purely presentational: it is handed a ready [pack] and reports back through [onFinished] (the
 * viewer reached the end *or* pressed skip). Fetching, caching and deciding *when* to show it are
 * the caller's job, so this can be dropped into the player's opening overlay without knowing
 * anything about playback.
 *
 * Keys: Enter / Space / Right / pad A advance a slide, or pick the highlighted answer on a question
 * (Up / Down move the highlight, 1-4 answer directly), and Enter / Space / Right / pad A go to the next
 * question once answered. Left goes back a slide. On a slide, Up / Down, P, play/pause or pad X hold it
 * (the clock stops) and press again to release. Escape or pad B / Back skips the whole pre-show, like it
 * does on a trailer.
 */
@Composable
fun TriviaPreShow(
    pack: TriviaPack,
    title: String,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    artwork: TriviaArtwork = TriviaArtwork(),
    slideDurationMs: Long = TRIVIA_SLIDE_DURATION_MS,
    /**
     * Called when the viewer says these facts are wrong. The pre-show ends right after; what to
     * forget is the caller's business. Offered only for packs that can be wrong (not details-only).
     */
    onNotRight: (() -> Unit)? = null,
    /** True while a quiz question is on screen, false on the slides; lets a caller lower background music. */
    onQuestionActive: (Boolean) -> Unit = {},
    /**
     * Escape and pad B / Back. The pre-show gate passes "skip everything" here so the keys mean the
     * same thing as they do over a trailer; null falls back to ending just the trivia.
     */
    onSkipAll: (() -> Unit)? = null,
    /** Lets a caller that also reclaims focus (the pre-show gate, after a native surface) aim it here. */
    focusRequester: FocusRequester? = null,
) {
    val questions = remember(pack) { pack.askableQuestions() }
    val slides = pack.slides
    var stage by remember(pack) {
        mutableStateOf(initialPreShowStage(slides.size, questions.size))
    }
    val finish by rememberUpdatedState(onFinished)
    val skipAll by rememberUpdatedState(onSkipAll ?: onFinished)
    // The answer under the d-pad cursor; starts at the top for each question.
    var cursor by remember(stage) { mutableStateOf(0) }
    val reportQuestionActive by rememberUpdatedState(onQuestionActive)
    val focus = remember(focusRequester) { focusRequester ?: FocusRequester() }
    val cutter = remember { FanartCutter() }
    val scope = rememberCoroutineScope()

    /** The slash uncovers what comes next; an answer changes nothing but the answers. */
    fun go(to: PreShowStage) {
        if (to == stage) return
        if (keyOf(to) != keyOf(stage) && to != PreShowStage.Finished) {
            cutter.start(scope, FanartCutKind.Slash, if (to is PreShowStage.Slide && (stage as? PreShowStage.Slide)?.let { it.index > to.index } != false) -1 else 1)
        }
        stage = to
    }

    fun next() {
        go(stage.advance(slides.size, questions.size))
    }

    LaunchedEffect(stage) {
        if (stage == PreShowStage.Finished) finish()
    }
    LaunchedEffect(stage is PreShowStage.Question) { reportQuestionActive(stage is PreShowStage.Question) }
    // How long the current slide has been on screen. One clock drives both the auto-advance and the
    // progress bar, so they cannot drift apart, and holding a slide just stops the clock.
    var elapsedMs by remember(stage) { mutableStateOf(0L) }
    var held by remember(stage) { mutableStateOf(false) }
    val currentSlideMs = (stage as? PreShowStage.Slide)?.let { shown ->
        slides.getOrNull(shown.index)?.let { slideReadingTimeMs(it.text, slideDurationMs) }
    } ?: slideDurationMs
    // Slides advance by themselves, at a pace that follows their length; questions never do, since
    // the viewer is mid-thought.
    LaunchedEffect(stage, held) {
        val current = stage
        if (current !is PreShowStage.Slide || held) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (elapsedMs < currentSlideMs) {
            val now = withFrameMillis { it }
            elapsedMs += now - last
            last = now
        }
        go(current.advance(slides.size, questions.size))
    }
    LaunchedEffect(Unit) { focus.requestFocusLogged() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val current = stage
                val optionCount = (current as? PreShowStage.Question)
                    ?.let { questions.getOrNull(it.index)?.options?.size } ?: 0
                val unanswered = current is PreShowStage.Question && current.picked == null
                when (event.key) {
                    Key.Escape, Key.ButtonB, Key.Back -> { skipAll(); true }
                    // On a question these move the answer cursor; on a slide they hold or release it.
                    Key.DirectionUp -> when {
                        unanswered -> { cursor = moveAnswerCursor(cursor, -1, optionCount); true }
                        current is PreShowStage.Slide -> { held = !held; true }
                        else -> false
                    }
                    Key.DirectionDown -> when {
                        unanswered -> { cursor = moveAnswerCursor(cursor, 1, optionCount); true }
                        current is PreShowStage.Slide -> { held = !held; true }
                        else -> false
                    }
                    Key.P, Key.MediaPlayPause, Key.ButtonX ->
                        { if (current is PreShowStage.Slide) held = !held; true }
                    Key.DirectionLeft -> { go(stage.back(slides.size)); true }
                    Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.ButtonA ->
                        { if (unanswered) go(stage.answer(cursor)) else next(); true }
                    Key.DirectionRight -> { next(); true }
                    Key.One, Key.NumPad1 -> { go(stage.answer(0)); true }
                    Key.Two, Key.NumPad2 -> { go(stage.answer(1)); true }
                    Key.Three, Key.NumPad3 -> { go(stage.answer(2)); true }
                    Key.Four, Key.NumPad4 -> { go(stage.answer(3)); true }
                    else -> false
                }
            },
    ) {
        val at = when (val s = stage) {
            is PreShowStage.Slide -> s.index
            is PreShowStage.Question -> slides.size + s.index
            PreShowStage.Finished -> 0
        }
        // Each slide and question gets its own picture, working through the title's fan-art.
        PremiereArt(
            artwork.backdrops.takeIf { it.isNotEmpty() }?.let { it[at % it.size] }, dark = 0.62f, cuts = cutter, lights = { 1f },
            drift = { if (stage is PreShowStage.Slide) (elapsedMs.toFloat() / currentSlideMs).coerceIn(0f, 1f) else 0.5f },
        )
        FanartCutHost(stage, keyOf(stage), cutter, Modifier.fillMaxSize()) { shown ->
            PremiereCanvas(Modifier.fillMaxSize()) {
                val clock = rememberCardClock(Unit)
                when (shown) {
                    is PreShowStage.Slide -> slides.getOrNull(shown.index)?.let { PremiereFact(it.text, clock, heading = it.heading?.let(::sentence)) }
                    is PreShowStage.Question -> questions.getOrNull(shown.index)?.let {
                        PremiereQuiz(it, shown.picked, cursor, clock, onPick = { option -> go(stage.answer(option)) }, onNext = ::next)
                    }
                    PreShowStage.Finished -> Unit
                }
            }
        }
        FanartCutLines(cutter)
        PremiereCanvas(Modifier.fillMaxSize()) {
            // Where the facts came from, on every one of them; these are for the mouse, OK and Back do the same.
            Row(Modifier.align(Alignment.TopEnd).padding(top = 40.dp, end = 60.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (held) FanartText(stringResource(Res.string.trivia_held), 34, FontWeight.Black, FanartInk.Light, shadow = true)
                if (held) FanartText("/", 34, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
                FanartText(stringResource(pack.origin.label()), 34, FontWeight.Light, FanartInk.Light, shadow = true)
                if (onNotRight != null && pack.origin != TriviaOrigin.Metadata) {
                    FanartText("/", 34, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
                    PremiereWord(stringResource(Res.string.trivia_not_right)) { onNotRight(); finish() }
                }
                FanartText("/", 34, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
                PremiereWord(stringResource(Res.string.trivia_skip)) { finish() }
            }
            if (stage is PreShowStage.Slide) PremiereLine({ elapsedMs.toFloat() / currentSlideMs })
        }
    }
}

/** What an answer does not change. */
private fun keyOf(stage: PreShowStage): String = when (stage) {
    is PreShowStage.Slide -> "s${stage.index}"
    is PreShowStage.Question -> "q${stage.index}"
    PreShowStage.Finished -> "end"
}

/** "LAST TIME" as the look writes it: "Last time". */
internal fun sentence(heading: String): String = heading.lowercase().replaceFirstChar { it.uppercase() }

private fun TriviaOrigin.label(): StringResource = when (this) {
    TriviaOrigin.Ai -> Res.string.trivia_origin_ai
    TriviaOrigin.Wikipedia -> Res.string.trivia_origin_wikipedia
    TriviaOrigin.Metadata -> Res.string.trivia_origin_metadata
}
