package com.nuvio.app.features.preroll
// FORK (Spyder): fork:catch-up, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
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
import com.nuvio.app.features.premiere.PremiereLine
import com.nuvio.app.features.premiere.PremiereList
import com.nuvio.app.features.premiere.PremiereListLine
import com.nuvio.app.features.premiere.StoryActions
import com.nuvio.app.features.premiere.StoryRules
import com.nuvio.app.features.premiere.StoryText
import com.nuvio.app.features.premiere.StoryTop
import com.nuvio.app.features.premiere.StoryWords
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.catchup_characters
import nuvio.composeapp.generated.resources.catchup_event
import nuvio.composeapp.generated.resources.catchup_mins_secs
import nuvio.composeapp.generated.resources.catchup_next
import nuvio.composeapp.generated.resources.catchup_play
import nuvio.composeapp.generated.resources.catchup_relationship
import nuvio.composeapp.generated.resources.catchup_resume
import nuvio.composeapp.generated.resources.catchup_secs
import nuvio.composeapp.generated.resources.catchup_thread
import nuvio.composeapp.generated.resources.catchup_through
import nuvio.composeapp.generated.resources.catchup_title
import nuvio.composeapp.generated.resources.trivia_held
import org.jetbrains.compose.resources.stringResource

private const val WIDTH = 1_300

/**
 * The recap: one memory at a time over the series' own picture. It goes on by itself and then starts the episode; Left and Right
 * choose a word, OK does it, Up and Down (or P, pad X) hold it, Back starts the episode at once.
 */
@Composable
internal fun CatchUpScreen(deck: CatchUpDeck, title: String, art: String?, onFinished: () -> Unit, modifier: Modifier = Modifier) {
    var view by remember(deck) { mutableStateOf(CatchUpViewRules.start(deck)) }
    val finish by rememberUpdatedState(onFinished)
    val focus = remember { FocusRequester() }
    val cutter = remember { FanartCutter() }
    val scope = rememberCoroutineScope()

    fun go(to: CatchUpView) {
        if (to.memory != view.memory || (to.person == null) != (view.person == null)) {
            cutter.start(scope, FanartCutKind.Slash, if (to.person == null && view.person != null) -1 else 1)
        }
        view = to
    }

    var elapsedMs by remember(deck, view.memory) { mutableLongStateOf(0L) }
    val memory = deck.memories[view.memory]
    val readingMs = slideReadingTimeMs(memory.text, TRIVIA_SLIDE_DURATION_MS)
    LaunchedEffect(deck, view.memory, view.waits) {
        if (view.waits) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (elapsedMs < readingMs) {
            val now = withFrameMillis { it }
            elapsedMs += now - last
            last = now
        }
        go(CatchUpViewRules.timeUp(view, deck))
    }
    LaunchedEffect(view.finished) { if (view.finished) finish() }
    LaunchedEffect(Unit) { focus.requestFocusLogged() }

    Box(
        modifier.fillMaxSize().background(Color.Black).focusRequester(focus).focusable().onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val key = when (event.key) {
                Key.Escape, Key.ButtonB, Key.Back -> PostShowKey.Back
                Key.DirectionUp -> PostShowKey.Up
                Key.DirectionDown -> PostShowKey.Down
                Key.DirectionLeft -> PostShowKey.Left
                Key.DirectionRight -> PostShowKey.Right
                Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.ButtonA, Key.DirectionCenter -> PostShowKey.Select
                Key.P, Key.MediaPlayPause, Key.ButtonX -> {
                    if (view.person == null) go(view.copy(held = !view.held))
                    return@onPreviewKeyEvent true
                }
                else -> return@onPreviewKeyEvent false
            }
            go(CatchUpViewRules.press(view, key, deck))
            true
        },
    ) {
        PremiereArt(art, dark = 0.62f, lights = { 1f }, drift = { (elapsedMs.toFloat() / readingMs).coerceIn(0f, 1f) * 0.5f })
        FanartCutHost(view, if (view.person != null) "people" else "m${view.memory}", cutter, Modifier.fillMaxSize()) { shown ->
            PremiereCanvas(Modifier.fillMaxSize()) {
                val person = shown.person
                if (person != null) People(deck, person, shown.told) { i -> go(if (i == view.person) view.copy(told = true) else view.copy(person = i, told = false)) }
                else deck.memories.getOrNull(shown.memory)?.let { Memory(it, deck) }
            }
        }
        FanartCutLines(cutter)
        PremiereCanvas(Modifier.fillMaxSize()) {
            StoryTop(stringResource(Res.string.catchup_title), title)
            if (view.person == null) {
                if (view.held) FanartText(stringResource(Res.string.trivia_held), 34, FontWeight.Light, FanartInk.Light, Modifier.offset(60.dp, 780.dp), shadow = true)
                val actions = CatchUpViewRules.actions(view, deck)
                StoryActions(
                    words = actions.map {
                        when (it) {
                            CatchUpAction.Next -> stringResource(Res.string.catchup_next)
                            CatchUpAction.Characters -> stringResource(Res.string.catchup_characters)
                            CatchUpAction.Play -> stringResource(if (deck.resume) Res.string.catchup_resume else Res.string.catchup_play, deck.playLabel)
                        }
                    },
                    focus = actions.indexOf(view.focus),
                    onWord = { go(CatchUpViewRules.act(view, actions[it], deck)) },
                    width = 1_800,
                    modifier = Modifier.offset(60.dp, 930.dp),
                    most = 66,
                )
                PremiereLine({ elapsedMs.toFloat() / readingMs })
            }
        }
    }
}

@Composable
private fun Memory(memory: CatchUpMemory, deck: CatchUpDeck) {
    val seconds = CatchUpRules.roundedSeconds(deck.durationMs)
    StoryWords(
        small = stringResource(Res.string.catchup_through, deck.through),
        facts = listOf(if (seconds < 60) stringResource(Res.string.catchup_secs, seconds) else stringResource(Res.string.catchup_mins_secs, seconds / 60, seconds % 60)),
        heading = when (memory.kind) {
            CatchUpKind.Event -> stringResource(Res.string.catchup_event)
            CatchUpKind.Relationship -> stringResource(Res.string.catchup_relationship)
            CatchUpKind.Thread -> stringResource(Res.string.catchup_thread)
            null -> memory.label
        },
        width = WIDTH,
        top = 290,
    ) { StoryText(memory.text, StoryRules.textSize(memory.text.length, WIDTH)) }
}

/** Who the memories name, and what was last said of the one in focus. */
@Composable
private fun People(deck: CatchUpDeck, person: Int, told: Boolean, onPerson: (Int) -> Unit) {
    Box(Modifier.fillMaxSize()) {
        FanartText(stringResource(Res.string.catchup_characters), 48, FontWeight.Black, FanartInk.Light, Modifier.offset(60.dp, 130.dp), shadow = true)
        PremiereList(remember(deck) { deck.characters.map { PremiereListLine(it.name, it.name, it.label) } }, person, onPerson, width = 860)
        val shown = deck.characters.getOrNull(person)
        if (told && shown != null) Column(Modifier.offset(1_040.dp, 500.dp).width(820.dp)) {
            StoryText(shown.text, StoryRules.textSize(shown.text.length, 820), Modifier.padding(top = 4.dp), maxLines = 6)
        }
    }
}
