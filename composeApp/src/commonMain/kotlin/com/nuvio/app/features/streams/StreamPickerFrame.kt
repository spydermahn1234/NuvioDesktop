package com.nuvio.app.features.streams

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** The last request the picker faded in for; see StreamPickerFrame's animateInKey. */
private var lastRevealedKey: Any? = null

/**
 * The source picker over the whole window, on solid black: any see-through let the page under it show (Nick, Dec 17). Back or
 * the close button leaves it. [animateInKey] is the request on screen: it fades in once, and not again when the same request
 * redraws (its waiting page handing over to the list).
 */
@Composable
fun StreamPickerFrame(animateInKey: Any?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val reveal = remember(animateInKey) {
        Animatable(if (animateInKey != null && animateInKey == lastRevealedKey) 1f else 0f)
    }
    LaunchedEffect(animateInKey) {
        lastRevealedKey = animateInKey
        reveal.animateTo(1f, tween(durationMillis = 260, easing = FastOutSlowInEasing))
    }
    Box(
        modifier
            .fillMaxSize()
            .graphicsLayer { alpha = reveal.value }
            .drawBehind { drawRect(Color.Black) }
            .swallowPointerInput(),
    ) { content() }
}

private fun Modifier.swallowPointerInput(): Modifier = this
    // Swallow what the picker's own rows leave unconsumed, which would click the page underneath. Presses, releases and wheel only, never moves: a parent consuming a move cancels
    // the click of whatever is pressed below it, so any jitter during a click on a chip or a stream
    // card did nothing (2026-10-19 (ChipClick) trace: every failed click moved 2-18 px, every still
    // one worked). Nothing outside can click or scroll without a press or a wheel event anyway.
    .pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.type == PointerEventType.Press ||
                    event.type == PointerEventType.Release ||
                    event.type == PointerEventType.Scroll
                ) {
                    event.changes.forEach { it.consume() }
                }
            }
        }
    }
