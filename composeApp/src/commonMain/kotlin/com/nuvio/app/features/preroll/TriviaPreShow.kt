package com.nuvio.app.features.preroll

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.nuvio.app.features.premiere.PremiereChoice
import com.nuvio.app.features.premiere.PremiereFact
import com.nuvio.app.features.premiere.PremiereFrame
import com.nuvio.app.features.premiere.PremiereLine
import com.nuvio.app.features.premiere.PremiereQuiz
import com.nuvio.app.features.premiere.PremiereReveal
import com.nuvio.app.features.premiere.PremiereTold
import com.nuvio.app.features.premiere.PremiereWord
import com.nuvio.app.features.premiere.rememberCardClock
import com.nuvio.app.features.premiere.rememberPremiereDark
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
    /** fork:premiere-trivia - drawn as a Premiere's own trivia, whose questions go on by themselves; null keeps the page as it was. */
    premiere: PremiereTriviaLook? = null,
) {
    val questions = remember(pack) { pack.askableQuestions() }
    val slides = pack.slides
    var stage by remember(pack) {
        mutableStateOf(initialPreShowStage(slides.size, questions.size))
    }
    val finished by rememberUpdatedState(onFinished)
    val skipped by rememberUpdatedState(onSkipAll ?: onFinished)
    // Whoever waits for this has moved on after the first word; a second one would end what comes next.
    val over = remember(pack) { booleanArrayOf(false) }
    val reportQuestionActive by rememberUpdatedState(onQuestionActive)
    fun finish() {
        if (over[0]) return
        over[0] = true
        reportQuestionActive(false)
        finished()
    }
    fun skipAll() {
        if (over[0]) return
        over[0] = true
        reportQuestionActive(false)
        skipped()
    }
    // The answer under the d-pad cursor; starts at the top for each question.
    var cursor by remember(stage) { mutableStateOf(0) }
    val focus = remember(focusRequester) { focusRequester ?: FocusRequester() }
    val cutter = remember { FanartCutter() }
    val scope = rememberCoroutineScope()

    /** The slash uncovers what comes next; an answer changes nothing but the answers. */
    fun go(to: PreShowStage) {
        if (to == stage || over[0]) return
        if (keyOf(to) != keyOf(stage) && to != PreShowStage.Finished) {
            cutter.start(scope, FanartCutKind.Slash, if (to is PreShowStage.Slide && (stage as? PreShowStage.Slide)?.let { it.index > to.index } != false) -1 else 1)
        }
        stage = to
    }

    fun next() {
        go(stage.advance(slides.size, questions.size))
    }

    fun asked(): ShuffledQuestion? = (stage as? PreShowStage.Question)?.let { questions.getOrNull(it.index) }

    fun pick(option: Int) {
        val question = asked() ?: return
        if ((stage as PreShowStage.Question).picked != null || option !in question.options.indices) return
        premiere?.onAnswered?.invoke(option == question.correctIndex)
        go(stage.answer(option))
    }

    /** The words at the foot of a question without options; [cursor] is the one in focus. */
    fun choices(): List<PremiereChoice> {
        val at = stage as? PreShowStage.Question ?: return emptyList()
        if (premiere == null || questions.getOrNull(at.index)?.isReveal != true) return emptyList()
        val onward = if (at.index + 1 < questions.size) PremiereChoice.Next else PremiereChoice.Continue
        return if (at.revealed) listOf(onward, PremiereChoice.Start) else listOf(PremiereChoice.Reveal, onward, PremiereChoice.Start)
    }

    fun act(choice: PremiereChoice) = when (choice) {
        PremiereChoice.Reveal -> go(stage.reveal())
        PremiereChoice.Next, PremiereChoice.Continue -> go(stage.skip(questions.size))
        PremiereChoice.Start -> skipAll()
    }

    LaunchedEffect(stage) {
        if (stage == PreShowStage.Finished) finish()
    }
    // Written down once it stands there, never for what was skipped.
    LaunchedEffect(keyOf(stage)) {
        val id = when (val at = stage) {
            is PreShowStage.Slide -> slides.getOrNull(at.index)?.let(PremiereTriviaRules::id)
            is PreShowStage.Question -> questions.getOrNull(at.index)?.id
            PreShowStage.Finished -> null
        }
        if (id != null && !over[0]) premiere?.onShown?.invoke(id)
    }
    DisposableEffect(Unit) { onDispose { if (!over[0]) reportQuestionActive(false) } }
    LaunchedEffect(stage is PreShowStage.Question) { reportQuestionActive(stage is PreShowStage.Question) }
    // How long the current slide has been on screen. One clock drives both the auto-advance and the
    // progress bar, so they cannot drift apart, and holding a slide just stops the clock.
    // On a question a key that moves the focus starts it again: somebody is there.
    val moved = if (stage is PreShowStage.Question) cursor else 0
    var elapsedMs by remember(stage, moved) { mutableStateOf(0L) }
    var held by remember(keyOf(stage)) { mutableStateOf(false) }
    val currentSlideMs = when (val shown = stage) {
        is PreShowStage.Slide -> slides.getOrNull(shown.index)?.let { slideReadingTimeMs(it.text, slideDurationMs) }
        is PreShowStage.Question -> questions.getOrNull(shown.index)?.takeIf { premiere != null }?.timeMs(shown)
        PreShowStage.Finished -> null
    } ?: slideDurationMs
    val timed = stage is PreShowStage.Slide || premiere != null && stage is PreShowStage.Question
    // Slides advance by themselves, at a pace that follows their length; questions never do, since
    // the viewer is mid-thought. A Premiere's do, so that the film also starts with nobody at the keys.
    LaunchedEffect(stage, moved, held) {
        val current = stage
        if (!timed || held) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (elapsedMs < currentSlideMs) {
            val now = withFrameMillis { it }
            elapsedMs += now - last
            last = now
        }
        go(
            when {
                current is PreShowStage.Question && current.picked == null && !current.revealed ->
                    if (questions[current.index].isReveal) current.reveal() else current.skip(questions.size)
                else -> current.advance(slides.size, questions.size)
            },
        )
    }
    val down = remember { HeldKeys() }
    LaunchedEffect(Unit) { focus.requestFocusLogged() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                val repeat = down.repeats(event.key, event.type == KeyEventType.KeyDown)
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val current = stage
                val menu = choices()
                if (menu.isNotEmpty()) {
                    val did = when (event.key) {
                        Key.DirectionLeft -> { cursor = (cursor - 1).coerceAtLeast(0); true }
                        Key.DirectionRight -> { cursor = (cursor + 1).coerceAtMost(menu.lastIndex); true }
                        // A key that is still held from the card before must neither tell the answer nor start the film.
                        Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.ButtonA -> { if (!repeat) menu.getOrNull(cursor)?.let(::act); true }
                        Key.DirectionUp, Key.DirectionDown, Key.P, Key.MediaPlayPause, Key.ButtonX -> { if (!repeat) held = !held; true }
                        else -> null
                    }
                    if (did != null) return@onPreviewKeyEvent true
                }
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
                        { if (timed) held = !held; true }
                    Key.DirectionLeft -> { go(stage.back(slides.size)); true }
                    Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.ButtonA ->
                        { if (unanswered) pick(cursor) else next(); true }
                    Key.DirectionRight -> { next(); true }
                    Key.One, Key.NumPad1 -> { pick(0); true }
                    Key.Two, Key.NumPad2 -> { pick(1); true }
                    Key.Three, Key.NumPad3 -> { pick(2); true }
                    Key.Four, Key.NumPad4 -> { pick(3); true }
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
        val art = artwork.backdrops.takeIf { it.isNotEmpty() }?.let { it[at % it.size] }
        PremiereArt(
            art, dark = if (premiere != null) rememberPremiereDark(art) else 0.62f, cuts = cutter, lights = { 1f },
            drift = { if (stage is PreShowStage.Slide) (elapsedMs.toFloat() / currentSlideMs).coerceIn(0f, 1f) else 0.5f },
        )
        FanartCutHost(stage, keyOf(stage), cutter, Modifier.fillMaxSize()) { shown ->
            PremiereCanvas(Modifier.fillMaxSize()) {
                val clock = rememberCardClock(Unit)
                if (premiere != null) {
                    when (shown) {
                        is PreShowStage.Slide -> slides.getOrNull(shown.index)?.let { PremiereTold(it.text, clock, heading = it.heading, figure = it.figure, unit = it.unit) }
                        is PreShowStage.Question -> questions.getOrNull(shown.index)?.let {
                            if (it.isReveal) PremiereReveal(it, shown.revealed, clock)
                            else PremiereQuiz(it, shown.picked, cursor, clock, onPick = ::pick, onNext = ::next, left = true, width = 1_300, least = 50)
                        }
                        PreShowStage.Finished -> Unit
                    }
                } else when (shown) {
                    is PreShowStage.Slide -> slides.getOrNull(shown.index)?.let { PremiereFact(it.text, clock, heading = it.heading?.let(::sentence)) }
                    is PreShowStage.Question -> questions.getOrNull(shown.index)?.let {
                        PremiereQuiz(it, shown.picked, cursor, clock, onPick = ::pick, onNext = ::next)
                    }
                    PreShowStage.Finished -> Unit
                }
            }
        }
        FanartCutLines(cutter)
        if (premiere != null) {
            PremiereCanvas(Modifier.fillMaxSize()) {
                PremiereFrame(
                    title = title,
                    clock = premiere.clock,
                    held = held,
                    // Wikipedia's licence asks for its name; the rest needs none.
                    source = if (pack.origin == TriviaOrigin.Wikipedia) "Wikipedia, CC BY-SA 4.0" else null,
                    notRight = if (onNotRight != null && pack.origin != TriviaOrigin.Metadata) ({ onNotRight(); finish() }) else null,
                    skip = if (choices().isEmpty()) ({ finish() }) else null,
                    choices = choices(),
                    cursor = cursor,
                    onChoice = ::act,
                )
                if (timed) PremiereLine({ elapsedMs.toFloat() / currentSlideMs })
            }
        } else PremiereCanvas(Modifier.fillMaxSize()) {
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

/** fork:premiere-trivia - what a Premiere's trivia has besides the cards, and whom it tells. */
class PremiereTriviaLook(
    val clock: Boolean,
    /** The id of a card, as it comes up. */
    val onShown: (String) -> Unit = {},
    /** A question with options was answered, rightly or not. Never for one that was revealed or skipped. */
    val onAnswered: (Boolean) -> Unit = {},
)

/** How long a Premiere's question stands by itself: long enough to read what is on it. */
private fun ShuffledQuestion.timeMs(at: PreShowStage.Question): Long = when {
    at.revealed || at.picked != null -> slideReadingTimeMs(listOfNotNull(answer, explanation).joinToString(" "), PremiereTriviaRules.REVEALED_MS)
    isReveal -> slideReadingTimeMs(question, PremiereTriviaRules.HIDDEN_MS)
    else -> PremiereTriviaRules.CHOICE_MS
}

/** Which keys are down, to tell a held key's repeats from presses. A lost key-up is forgotten after a while. */
private class HeldKeys {
    private val since = HashMap<Key, kotlin.time.TimeSource.Monotonic.ValueTimeMark>()

    fun repeats(key: Key, isDown: Boolean): Boolean {
        val before = since.remove(key)
        if (isDown) since[key] = kotlin.time.TimeSource.Monotonic.markNow()
        return isDown && before != null && before.elapsedNow().inWholeMilliseconds < LOST_MS
    }

    private companion object {
        /** Longer than Windows' longest wait before the first repeat. */
        const val LOST_MS = 1_200L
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
