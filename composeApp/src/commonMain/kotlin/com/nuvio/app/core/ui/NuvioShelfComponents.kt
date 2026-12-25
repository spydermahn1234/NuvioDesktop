package com.nuvio.app.core.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex

// --- Shuffle deal animation -------------------------------------------------------------------
//
// The driver runs 0 -> ShuffleDealSettled over ShuffleDealDurationMs. Each card maps that to its
// own 0..1 window, offset by its index, so the row deals left-to-right instead of every poster
// popping at once. The driver's range extends past 1 by exactly the largest stagger, which is what
// guarantees the last staggered card still reaches a full 1 before the animation ends.

private const val ShuffleDealStartScale = 0.88f
private const val ShuffleDealStartAlpha = 0f
private const val ShuffleDealStartRotation = -68f
private const val ShuffleDealCameraDistance = 14f

// Below-poster labels are centered and capped to this fraction of the poster width;
// anything truncated is readable in full via NuvioPosterHoverTooltip.
const val PosterLabelWidthFraction = 0.65f

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun NuvioShelfItemSlot(
    focused: Boolean,
    onHover: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    // Read inside graphicsLayer so the deal animates without recomposing the card. Null on shelves
    // that never shuffle, which skips the work entirely.
    dealProgress: (() -> Float)? = null,
    content: @Composable () -> Unit,
) {
    // Glow marks the highlighted card with its glow alone (enlarged as well, the glow ran over the next poster), but
    // only on a card that draws the glow; any other keeps the enlarge so the row never loses its place.
    val report = remember { NuvioShelfHighlightReport() }
    val enlarge = rememberPosterCardStyleUiState().posterHighlightMode != PosterHighlightMode.Glow || !report.drawsGlow
    var pressed by remember { mutableStateOf(false) }
    val targetScale = when {
        pressed -> if (focused && enlarge) 0.99f else 0.975f
        focused && enlarge -> 1.04f
        else -> 1f
    }
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = if (pressed) Spring.StiffnessHigh else Spring.StiffnessMedium,
        ),
        label = "shelf_item_scale",
    )
    Box(
        modifier = modifier
            .zIndex(if (focused) 1f else 0f)
            .graphicsLayer {
                // dealProgress is already clamped to 0..1 per card; 1 means "fully dealt", which is
                // also what a shelf that never shuffles reports.
                val deal = dealProgress?.invoke() ?: 1f
                if (deal >= 1f) {
                    scaleX = scale
                    scaleY = scale
                } else {
                    val eased = FastOutSlowInEasing.transform(deal)
                    // Cards turn edge-on and drop back before righting themselves — a riffle rather
                    // than a crossfade. rotationY needs a camera distance or the perspective is so
                    // extreme the poster folds through itself at the midpoint.
                    cameraDistance = ShuffleDealCameraDistance * density
                    rotationY = lerp(ShuffleDealStartRotation, 0f, eased)
                    val dealScale = lerp(ShuffleDealStartScale, 1f, eased)
                    scaleX = scale * dealScale
                    scaleY = scale * dealScale
                    alpha = lerp(ShuffleDealStartAlpha, 1f, eased)
                }
            }
            .onPointerEvent(PointerEventType.Press) { pressed = true }
            .onPointerEvent(PointerEventType.Release) { pressed = false }
            .onPointerEvent(PointerEventType.Exit) { pressed = false }
            .then(
                if (onHover != null) {
                    // Move as well as Enter: after the keyboard (or a wheel step) took focus elsewhere, the card already
                    // under the cursor is picked as soon as the mouse moves, not only after leaving it and coming back
                    // (user, Nov 23). Only while the mouse is in charge: KeyboardInputMode clears on a real mouse move, click
                    // or wheel, never on the moves Compose makes up when content scrolls under a still cursor, which would
                    // otherwise pull focus back to the card under it on every keyboard step.
                    Modifier
                        .onPointerEvent(PointerEventType.Enter) { onHover() }
                        .onPointerEvent(PointerEventType.Move) { if (!KeyboardInputMode.active) onHover() }
                } else {
                    Modifier
                },
            ),
    ) {
        // Poster cards read this to draw their highlight ring — see nuvioPosterHighlight.
        CompositionLocalProvider(
            LocalNuvioShelfItemHighlighted provides focused,
            LocalNuvioShelfHighlightReport provides report,
        ) {
            content()
        }
    }
}

/**
 * When the mouse last really moved. Compose also reports hover moves when content moves under a
 * still cursor (a row scrolling, a page returning); those must not drive anything meant to follow
 * the user's hand. Stamped by the desktop input listener from the OS's own mouse-move events.
 */
object PointerMotionClock {
    @kotlin.concurrent.Volatile
    var lastRealMoveAtMs: Long = 0L

    fun movedWithin(windowMs: Long): Boolean = System.currentTimeMillis() - lastRealMoveAtMs <= windowMs
}
