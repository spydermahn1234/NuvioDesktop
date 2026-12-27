package com.nuvio.app.features.preroll

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.nuvio.app.features.premiere.StoryTop
import com.nuvio.app.features.premiere.rememberCardClock
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.guide_explainers
import nuvio.composeapp.generated.resources.guide_post_show
import org.jetbrains.compose.resources.stringResource

/**
 * The post-show cards, drawn around the corner box the video has shrunk into.
 *
 * Reads [PostShowController] and draws; every decision is in the controller. The reading column
 * stops short of the right-hand side, where the video sits on top of this screen, so no text ever
 * runs under it. Keys normally arrive through the controls page (it holds keyboard focus while the
 * video plays) and reach the controller from there; this screen also takes them directly, for the
 * moments Compose has focus. With a mouse, clicking a card moves on and Close closes.
 */
@Composable
fun PostShowScreen(
    modifier: Modifier = Modifier,
    /** The player's skip-credits prompt, drawn here because the controls page is hidden while the cards are up. Null: none. */
    skipLabel: String? = null,
    skipKeyLabel: String = "",
    onSkip: () -> Unit = {},
) {
    val pack = PostShowController.pack ?: return
    val view = PostShowController.view
    val questions = PostShowController.questions
    val stage = view.stage
    val cutter = remember { FanartCutter() }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocusLogged() }

    // How long the current card has been up. Holding a card stops the clock; questions never advance by themselves.
    var elapsedMs by remember(stage) { mutableStateOf(0L) }
    val readingMs = (stage as? PreShowStage.Slide)
        ?.let { pack.cards.getOrNull(it.index) }
        ?.let { slideReadingTimeMs(it.text, TRIVIA_SLIDE_DURATION_MS) }
        ?: TRIVIA_SLIDE_DURATION_MS
    // fork:film-guide - nor while a page is read or a word of the card is chosen.
    LaunchedEffect(stage, view.waits) {
        if (stage !is PreShowStage.Slide || view.waits) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (elapsedMs < readingMs) {
            val now = withFrameMillis { it }
            elapsedMs += now - last
            last = now
        }
        PostShowController.autoAdvance()
    }

    val imageIndex = when (stage) {
        is PreShowStage.Slide -> stage.index
        is PreShowStage.Question -> pack.cards.size + stage.index
        PreShowStage.Finished -> 0
    }

    // The controller moves on by itself, so the slash is asked for as the card changes.
    val guideContext = PostShowController.guideContext()
    val page = view.guide?.takeIf { guideContext != null }
    val shownIndex = remember { intArrayOf(imageIndex) }
    val shownPage = remember { arrayOf(page?.key) }
    if (shownIndex[0] != imageIndex || shownPage[0] != page?.key) {
        // Out of a page is the way back; into one, and on to the next of its entries, is on.
        val back = if (shownPage[0] != page?.key) page == null || page.parent == null && page.page == GuidePage.Ending && shownPage[0]?.startsWith("Notebook") == true else imageIndex < shownIndex[0]
        cutter.start(scope, FanartCutKind.Slash, if (back) -1 else 1)
        shownIndex[0] = imageIndex
        shownPage[0] = page?.key
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val mapped = when (event.key) {
                    Key.Escape, Key.ButtonB, Key.Back -> PostShowKey.Back
                    Key.DirectionUp -> PostShowKey.Up
                    Key.DirectionDown -> PostShowKey.Down
                    Key.DirectionLeft -> PostShowKey.Left
                    Key.DirectionRight -> PostShowKey.Right
                    Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.ButtonA -> PostShowKey.Select
                    Key.One, Key.NumPad1 -> PostShowKey.Option1
                    Key.Two, Key.NumPad2 -> PostShowKey.Option2
                    Key.Three, Key.NumPad3 -> PostShowKey.Option3
                    Key.Four, Key.NumPad4 -> PostShowKey.Option4
                    else -> null
                } ?: return@onPreviewKeyEvent false
                PostShowController.press(mapped)
                true
            },
    ) {
        // The film's own picture under an open page, evenly dark; the film goes on in its corner over it.
        if (page != null) PremiereArt(PostShowController.art, dark = 0.7f)
        FanartCutHost(stage to page, page?.key ?: "$imageIndex", cutter, Modifier.fillMaxSize()) { (shown, open) ->
            if (open != null) {
                PremiereCanvas(Modifier.fillMaxSize()) { pack.guide?.let { GuideWords(open, it) } }
                return@FanartCutHost
            }
            PremiereCanvas(
                Modifier.fillMaxSize().then(
                    // A click on a card moves on; a question has its own answers.
                    if (shown is PreShowStage.Slide) {
                        Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { if (PostShowController.view.guide == null) PostShowController.press(PostShowKey.Right) }
                    } else {
                        Modifier
                    },
                ),
            ) {
                val clock = rememberCardClock(Unit)
                // Set against the left edge: the picture plays on at the right.
                when (shown) {
                    is PreShowStage.Slide -> pack.cards.getOrNull(shown.index)?.let {
                        PremiereFact(it.text, clock, heading = sentence(it.kind.heading(PostShowController.isFinale)), left = true, width = 1_060)
                    }
                    is PreShowStage.Question -> questions.getOrNull(shown.index)?.let {
                        PremiereQuiz(
                            it, shown.picked, view.cursor, clock, left = true, width = 1_060,
                            onPick = { option -> PostShowController.press(optionKey(option)) },
                            onNext = { PostShowController.press(PostShowKey.Select) },
                        )
                    }
                    PreShowStage.Finished -> Unit
                }
            }
        }
        FanartCutLines(cutter)
        PremiereCanvas(Modifier.fillMaxSize()) {
            if (page != null && guideContext != null) {
                StoryTop(stringResource(if (page.page == GuidePage.Ending) Res.string.guide_post_show else Res.string.guide_explainers), PostShowController.title)
                if (!page.previewing) GuideActions(page, guideContext)
            } else {
                Row(Modifier.offset(60.dp, 40.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    FanartText(PostShowController.title, 40, FontWeight.Black, FanartInk.Light)
                    if (view.held) FanartText("/", 40, FontWeight.SemiBold, FanartInk.Accent)
                    if (view.held) FanartText("Held", 40, FontWeight.ExtraLight, FanartInk.Light)
                }
                PremiereWord("Close", Modifier.align(Alignment.TopEnd).padding(top = 40.dp, end = 60.dp)) { PostShowController.press(PostShowKey.Back) }
                val doors = PostShowController.doors
                if (doors.isNotEmpty()) GuideDoors(doors, view.door)
            }
            if (skipLabel != null) {
                Row(Modifier.offset(60.dp, 980.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    PremiereWord(skipLabel, size = 44, weight = FontWeight.Black, onClick = onSkip)
                    if (skipKeyLabel.isNotBlank()) {
                        FanartText("/", 44, FontWeight.SemiBold, FanartInk.Accent)
                        FanartText(skipKeyLabel, 44, FontWeight.ExtraLight, FanartInk.Light)
                    }
                }
            }
            if (stage is PreShowStage.Slide && page == null) PremiereLine({ elapsedMs.toFloat() / readingMs })
        }
    }
}

/** What makes it another page to the eye; showing the clue does not. */
private val GuideView.key: String get() = "$page:$itemId"

private fun optionKey(index: Int): PostShowKey = when (index) {
    0 -> PostShowKey.Option1
    1 -> PostShowKey.Option2
    2 -> PostShowKey.Option3
    else -> PostShowKey.Option4
}

internal fun PostShowCardKind.heading(finale: Boolean = false): String = when (this) {
    PostShowCardKind.Ending -> if (finale) "THE FINALE" else "THE ENDING"
    PostShowCardKind.EasterEgg -> "HIDDEN DETAIL"
    PostShowCardKind.WatchAgain -> "WATCH AGAIN"
    PostShowCardKind.Motivation -> "WHY THEY DID IT"
    PostShowCardKind.Connection -> "CONNECTIONS"
    PostShowCardKind.BehindTheScenes -> "BEHIND THE SCENES"
    PostShowCardKind.Themes -> "THEMES"
    PostShowCardKind.Source -> "SOURCE"
}
