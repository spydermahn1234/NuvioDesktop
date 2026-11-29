// fork:shelf-details motion
package com.nuvio.app.features.home.shelves

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/*
 * fork:shelf-details motion - the cover over the switch from the Shelf home to a title's page (Nick, Nov 29: a black
 * blink survived the art hand-off, so it is the navigation's own frame between the two screens). OK on a home card
 * snapshots the whole home; the app draws that snapshot over everything (ShelfTransitionCoverLayer, mounted after the
 * NavHost in App.kt) until the page has drawn its first frames and lifts it ([lift]). The page's logo starts where the
 * snapshot's is, so the hand-over shows nothing. A cover nobody lifts goes after [MAX_MS].
 */
internal object ShelfTransitionCover {
    /** The home as OK was pressed, and where it sat in the window (px). */
    var cover: Pair<ImageBitmap, Rect>? by mutableStateOf(null)
        private set

    fun show(snapshot: ImageBitmap, boundsInWindow: Rect) {
        cover = snapshot to boundsInWindow
    }

    fun lift() {
        cover = null
    }

    /** Frames the page draws under the cover before lifting it, then a short wait for the navigation to settle. */
    const val PAGE_FRAMES = 3
    const val SETTLE_MS = 60L
    const val MAX_MS = 900L
}

/** The page's side: lift the cover once it has drawn a few frames of its own. */
@Composable
internal fun LiftShelfTransitionCover() {
    LaunchedEffect(Unit) {
        if (ShelfTransitionCover.cover == null) return@LaunchedEffect
        repeat(ShelfTransitionCover.PAGE_FRAMES) { withFrameNanos { } }
        delay(ShelfTransitionCover.SETTLE_MS)
        ShelfTransitionCover.lift()
    }
}

/** The app's side: the snapshot over everything while it is up. */
@Composable
internal fun ShelfTransitionCoverLayer() {
    val current = ShelfTransitionCover.cover ?: return
    LaunchedEffect(current) {
        delay(ShelfTransitionCover.MAX_MS)
        if (ShelfTransitionCover.cover === current) ShelfTransitionCover.lift()
    }
    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    val (snapshot, bounds) = current
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }) {
        Image(
            bitmap = snapshot,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .offset { IntOffset((bounds.left - origin.x).roundToInt(), (bounds.top - origin.y).roundToInt()) }
                .size(with(density) { bounds.width.toDp() }, with(density) { bounds.height.toDp() }),
        )
    }
}
