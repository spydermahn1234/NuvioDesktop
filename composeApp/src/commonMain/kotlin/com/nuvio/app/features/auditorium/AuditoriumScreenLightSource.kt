package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import coil3.PlatformContext
import coil3.compose.LocalPlatformContext
import com.nuvio.app.features.home.shelves.ShelfArtLights
import com.nuvio.app.features.home.shelves.ShelfBackdropGrids
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.time.TimeSource

/*
 * fork:auditorium screen-light - where the screen's light comes from while a hall is up:
 * - the pre-show's trailer (mpv): a frame grabbed about four times a second by [ScreenFrameGrabber] (desktop: mpv's
 *   own `async screenshot-to-file`, decoded small off the UI thread);
 * - the film's art (the opening, the glide): sampled once through the shelf home's picture grids;
 * - a drawn card (trivia, the quiz, the rating, the film's name): the picture behind its words, which the card puts in
 *   [HallScreenArt]; a card without a picture: a dim warm light.
 * Everything runs on a background dispatcher; the hall gets at most [PUBLISH_MS]-spaced updates, and only when the
 * light visibly changed. While the pre-show plays and [AuditoriumSettings.roomFollowsScreen] is on, the art lights'
 * bulbs follow it too (ShelfArtLights' hall mode); the room is handed back when the pre-show ends or the hall goes.
 */

/** desktop: grabs the pre-show trailer's current picture. Blocking calls; never call them on the UI thread. */
internal expect object ScreenFrameGrabber {
    /** A pre-show trailer surface is up (whether or not it has a picture yet). */
    fun hasTrailer(): Boolean

    /**
     * The trailer's picture as [ScreenLightRules.COLS] x [ScreenLightRules.ROWS] cells (see [ScreenLightRules.cells]),
     * from the frame asked for on the previous call; null when there is none yet. Each call also asks for the next one.
     */
    fun grab(): FloatArray?

    /** Forgets any frame asked for and tidies its files (the hall left the pre-show or went). */
    fun reset()
}

/** What a drawn card has behind its words, for the hall around it. Written by the card, read by the hall's light. */
internal object HallScreenArt {
    /** [sample]: null while the picture loads (the hall keeps the light it has). [shown] may be read on any thread. */
    class Card(val sample: ScreenSample?, val dark: Float, val shown: () -> Float)

    var card by mutableStateOf<Card?>(null)
        private set

    fun show(next: Card) {
        card = next
    }

    /** Takes [gone] away, unless another card is there already. */
    fun clear(gone: Card) {
        if (card === gone) card = null
    }
}

/** This card's picture lights the hall for as long as it is on the page. */
@Composable
internal fun HallScreenArtLight(url: String?, dark: Float, shown: () -> Float) {
    val context = LocalPlatformContext.current
    val read = rememberUpdatedState(shown)
    var sample by remember { mutableStateOf<ScreenSample?>(null) }
    LaunchedEffect(url) {
        // The picture before stays until the next one is known, so that a cut goes from colour to colour.
        sample = sampleArt(context, url) ?: ScreenLightRules.CardSample
    }
    val now = sample
    DisposableEffect(now, dark) {
        val card = HallScreenArt.Card(now, dark) { read.value() }
        HallScreenArt.show(card)
        onDispose { HallScreenArt.clear(card) }
    }
}

/** A picture's colours, through the shelf home's grids (kept for the session); null when it cannot be read. */
private suspend fun sampleArt(context: PlatformContext, url: String?): ScreenSample? {
    if (url.isNullOrBlank()) return null
    val grid = ShelfBackdropGrids.load(context, url) ?: return null
    return ScreenLightRules.sample(ScreenLightRules.cells(grid.argb, grid.columns, grid.rows))
}

/** How often the light is published to the hall (10 a second at most). */
private const val PUBLISH_MS = 100L

/** How often a trailer frame is asked for. */
private const val GRAB_MS = 250L

/**
 * The light the hall's screen throws, for one launch; its value stays null while [enabled] is off (the hall exactly
 * as before). [preshowOnScreen] says whether the pre-show is laid on the hall's screen right now (read off the UI
 * thread, so it must only read snapshot state).
 */
@Composable
internal fun rememberAuditoriumScreenLight(
    launchKey: String,
    enabled: Boolean,
    roomFollows: Boolean,
    artUrl: String?,
    preshowOnScreen: () -> Boolean,
): State<ScreenLight?> {
    val light: MutableState<ScreenLight?> = remember(launchKey) { mutableStateOf(null) }
    val inPreshow = rememberUpdatedState(preshowOnScreen)
    val context = LocalPlatformContext.current
    LaunchedEffect(launchKey, enabled) {
        if (!enabled) {
            light.value = null
            return@LaunchedEffect
        }
        // The art: sampled once (cached for the session by the shelf home's grids).
        val artLight = sampleArt(context, artUrl) ?: ScreenLightRules.CardSample
        withContext(Dispatchers.Default) {
            val clock = TimeSource.Monotonic.markNow()
            val smoother = ScreenLightSmoother()
            val room = ScreenRoomSmoother()
            var published: ScreenLight? = null
            var nextGrab = 0L
            var nextRoom = 0L
            var roomDriving = false
            try {
                while (isActive) {
                    val now = clock.elapsedNow().inWholeMilliseconds
                    val preshow = runCatching { inPreshow.value() }.getOrDefault(false)
                    val card = HallScreenArt.card
                    if (preshow && card != null) {
                        ScreenFrameGrabber.reset()
                        card.sample?.let { smoother.feed(ScreenLightRules.card(it, card.dark, card.shown()), now, flashes = false) }
                    } else if (preshow) {
                        if (now >= nextGrab) {
                            nextGrab = now + GRAB_MS
                            if (ScreenFrameGrabber.hasTrailer()) {
                                ScreenFrameGrabber.grab()?.let { smoother.feed(ScreenLightRules.sample(it), now) }
                            } else {
                                ScreenFrameGrabber.reset()
                                // Between two items: the film's own colours, turned down.
                                smoother.feed(ScreenLightRules.card(artLight, dark = 0.6f, shown = 1f), now, flashes = false)
                            }
                        }
                    } else {
                        ScreenFrameGrabber.reset()
                        smoother.feed(artLight, now)
                    }
                    val next = smoother.at(now)
                    if (next != null && (published == null || !next.sameAs(published))) {
                        published = next
                        light.value = next
                    }
                    if (preshow && roomFollows && next != null) {
                        if (now >= nextRoom) {
                            nextRoom = now + ScreenRoomRules.PUSH_GAP_MS
                            val (rgb, scale) = room.step(next, now)
                            ShelfArtLights.showFromHall(Color(rgb.r.coerceIn(0f, 1f), rgb.g.coerceIn(0f, 1f), rgb.b.coerceIn(0f, 1f)), scale)
                            roomDriving = true
                        }
                    } else if (roomDriving) {
                        ShelfArtLights.releaseHall()
                        roomDriving = false
                    }
                    delay(PUBLISH_MS)
                }
            } finally {
                ScreenFrameGrabber.reset()
                if (roomDriving) ShelfArtLights.releaseHall()
            }
        }
    }
    return light
}
