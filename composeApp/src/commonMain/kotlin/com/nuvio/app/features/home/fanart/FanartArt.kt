package com.nuvio.app.features.home.fanart

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.UiMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The look's timings: one curve (fast away, long settle) for everything that moves. */
internal object FanartMotion {
    val Ease = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    const val MOVE_MS = 420
    const val FADE_MS = 300
    const val ART_FADE_MS = 700
    /** A title's page is this much nearer than the list. */
    const val NEAR = 0.07f
    const val ART_SETTLE_MS = 1_800
    /** Longer than any cut. */
    /** As long as the page takes to go dark. */
    const val BARE_MS = 650L
    const val CUT_OVER_MS = 1_300L
    /** Longer than a held key's repeat, so the picture waits for the last one. */
    const val ART_WAIT_MS = 70L
    const val IDLE_AFTER_MS = 14_000L
    const val IDLE_FADE_MS = 1_500
    const val GALLERY_STEP_MS = 20_000L
    const val MENU_ART_MS = 14_000L
    const val TOAST_MS = 1_600L
    const val HOLD_MS = 500L
    /** A row starts this much later for each place away from the one in focus. */
    const val FOLLOW_MS = 14f
    /** How far a row leans out for each row a second, and at most. */
    const val LEAN = 1.9f
    const val LEAN_MOST = 20f
    /** How fast a title's page opens. */
    const val OPEN_PULL = 8.5f
    /** The art starts this much larger and settles to its own size. */
    const val SETTLE = 0.06f
    /** The gallery's drift. */
    const val DRIFT = 0.05f
    const val DRIFT_MS = 24_000
}

/** One picture. [blurred]: a poster standing in for a title with no fan-art. */
internal data class FanartPicture(
    val url: String, val blurred: Boolean = false,
    /** fork:match-cut - so much larger, and moved by so much of the page's own units. */
    val scale: Float = 1f, val x: Float = 0f, val y: Float = 0f,
    val stageCrop: Boolean = false,
)

// Coil clips its crop to the viewport. Pan through spare source pixels inside that
// clip first. Only the travel paid for by additional zoom belongs on the outer layer.
private class StageAlignment(val photo: FanartPicture, val density: Float) : Alignment {
    override fun align(size: IntSize, space: IntSize, layoutDirection: LayoutDirection): IntOffset {
        fun offset(source: Int, viewport: Int, pan: Float): Int {
            val spare = (source - viewport).coerceAtLeast(0)
            val travel = viewport * (photo.scale - 1f) / 2f
            val residual = pan * density - (pan * density).coerceIn(-travel, travel)
            return (residual / photo.scale - spare / 2f).roundToInt().coerceIn(-spare, 0)
        }
        return IntOffset(offset(size.width, space.width, photo.x), offset(size.height, space.height, photo.y))
    }
}

private class FanartArtItem(val picture: FanartPicture) {
    val settle = Animatable(0f)
    var run by mutableStateOf<FanartCutRun?>(null)
    /** This picture plays its cut itself; false: a key's cut, which the words are part of as well. */
    var own = true
    /** Drawn from here on. */
    var loaded by mutableStateOf(false)
    var failed by mutableStateOf(false)
}

/**
 * The art: the new picture is drawn over the old one only once it has loaded, so there is never a black frame between
 * them; it comes in with the cut its key asked for ([cuts]), or fades in while settling from slightly larger, and the old
 * one is then dropped. A picture that fails is never shown and the old one stays.
 */
@Composable
internal fun FanartArt(
    picture: FanartPicture?,
    modifier: Modifier = Modifier,
    /** 0..1 along the gallery's slow drift, read while drawing. */
    drift: () -> Float = { 0f },
    /** The camera's step forward, 0..1, read while drawing: a title's page is nearer. */
    near: () -> Float = { 0f },
    cuts: FanartCutter? = null,
    /** Which part is kept where the place has another shape than the picture. */
    alignment: Alignment = Alignment.Center,
    /** Nothing belongs here now: the picture that is there goes, once the page is dark. */
    bare: Boolean = false,
    onFailed: ((String) -> Unit)? = null,
    onShown: ((String, Painter) -> Unit)? = null,
) {
    val items = remember { mutableStateListOf<FanartArtItem>() }
    LaunchedEffect(picture) {
        if (picture == null || items.lastOrNull()?.picture == picture) return@LaunchedEffect
        // Pictures passed over before they had loaded are not worth keeping.
        items.removeAll { !it.loaded }
        if (items.lastOrNull()?.picture != picture) {
            items += FanartArtItem(picture)
            cuts?.asked()
        }
    }
    LaunchedEffect(bare) {
        if (!bare) return@LaunchedEffect
        delay(FanartMotion.BARE_MS)
        items.clear()
    }
    Box(modifier.clipToBounds()) {
        items.forEachIndexed { i, item ->
            // What lies over this one and has begun to show.
            val over = items.getOrNull(i + 1)?.takeIf { it.loaded }
            key(item) {
                LaunchedEffect(item.loaded, item.failed) {
                    when {
                        item.failed -> items.remove(item)
                        item.loaded -> {
                            val run = item.run ?: return@LaunchedEffect
                            // One that comes by itself waits until the one before it stands: through a slash it would show on both sides.
                            if (item.own && run.kind == FanartCutKind.Settle) items.getOrNull(items.indexOf(item) - 1)?.run?.let { before ->
                                withTimeoutOrNull(FanartMotion.CUT_OVER_MS) { before.done() }
                            }
                            // Nothing decodes or cleans up in the background while it moves.
                            UiMotion.markBusy(run.kind.ms + 200L)
                            if (run.kind == FanartCutKind.Settle) launch { item.settle.animateTo(1f, tween(FanartMotion.ART_SETTLE_MS, easing = FanartMotion.Ease)) }
                            if (!item.own) run.done() else if (cuts != null) cuts.play(run) else run.play()
                            val at = items.indexOf(item)
                            if (at > 0) items.removeRange(0, at)
                        }
                    }
                }
                val density = LocalDensity.current.density
                val cropAlignment = if (item.picture.stageCrop) remember(item, density) {
                    StageAlignment(item.picture, density)
                } else alignment
                NuvioAsyncImage(
                    model = item.picture.url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = cropAlignment,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = item.run?.takeIf { item.loaded }?.let { FanartCutRules.shown(it.kind, it.p) } ?: 0f }
                        .drawWithContent {
                            val out = over?.run
                            val run = item.run
                            if (out == null) { if (run == null) drawContent() else comeIn(run) { drawContent() } }
                            else goOut(out) { if (run == null) drawContent() else comeIn(run) { drawContent() } }
                        }
                        .graphicsLayer {
                            val d = drift()
                            val settling = if (!item.picture.stageCrop && item.run?.kind == FanartCutKind.Settle) 1f - item.settle.value else 0f
                            val grown = 1f + FanartMotion.SETTLE * settling + FanartMotion.DRIFT * d + FanartMotion.NEAR * near() +
                                if (item.picture.blurred) 0.2f else 0f
                            scaleX = grown * item.picture.scale
                            scaleY = grown * item.picture.scale
                            translationX = -28.dp.toPx() * d + item.picture.x.dp.toPx() * grown
                            translationY = -12.dp.toPx() * d + item.picture.y.dp.toPx() * grown
                            if (item.picture.stageCrop) {
                                val dx = size.width * (scaleX - 1f) / 2f
                                val dy = size.height * (scaleY - 1f) / 2f
                                translationX = translationX.coerceIn(-dx, dx)
                                translationY = translationY.coerceIn(-dy, dy)
                            }
                        }
                        .then(if (item.picture.blurred) Modifier.blur(48.dp, BlurredEdgeTreatment.Rectangle) else Modifier),
                    onSuccess = { state ->
                        if (item.run == null) {
                            val (run, own) = cuts?.takePicture() ?: (FanartCutRun(FanartCutKind.Settle) to true)
                            run.ready.complete(Unit)
                            item.run = run
                            item.own = own
                        }
                        item.loaded = true
                        onShown?.invoke(item.picture.url, state.painter)
                    },
                    onError = {
                        item.failed = true
                        onFailed?.invoke(item.picture.url)
                    },
                )
            }
        }
    }
}
