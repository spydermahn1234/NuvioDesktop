package com.nuvio.app.features.home.fanart

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioAsyncImage
import kotlinx.coroutines.launch

/** The look's timings: one curve (fast away, long settle) for everything that moves. */
internal object FanartMotion {
    val Ease = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    const val MOVE_MS = 420
    const val FADE_MS = 300
    const val ART_FADE_MS = 700
    const val ART_SETTLE_MS = 1_800
    const val ART_WAIT_MS = 180L
    const val IDLE_AFTER_MS = 14_000L
    const val IDLE_FADE_MS = 1_500
    const val GALLERY_STEP_MS = 20_000L
    const val MENU_ART_MS = 14_000L
    const val TOAST_MS = 1_600L
    const val HOLD_MS = 500L
    /** The art starts this much larger and settles to its own size. */
    const val SETTLE = 0.06f
    /** The gallery's drift. */
    const val DRIFT = 0.05f
    const val DRIFT_MS = 24_000
}

/** One picture. [blurred]: a poster standing in for a title with no fan-art. */
internal data class FanartPicture(val url: String, val blurred: Boolean = false)

private class FanartArtItem(val picture: FanartPicture) {
    val alpha = Animatable(0f)
    val settle = Animatable(0f)
    var loaded by mutableStateOf(false)
    var failed by mutableStateOf(false)
}

/**
 * The art: the new picture is drawn over the old one only once it has loaded, so there is never a black frame between
 * them; it fades in while settling from slightly larger, and the old one is then dropped. A picture that fails is never
 * shown and the old one stays.
 */
@Composable
internal fun FanartArt(
    picture: FanartPicture?,
    modifier: Modifier = Modifier,
    /** 0..1 along the gallery's slow drift, read while drawing. */
    drift: () -> Float = { 0f },
    onFailed: ((String) -> Unit)? = null,
    onShown: ((String, Painter) -> Unit)? = null,
) {
    val items = remember { mutableStateListOf<FanartArtItem>() }
    LaunchedEffect(picture) {
        if (picture == null || items.lastOrNull()?.picture == picture) return@LaunchedEffect
        // Pictures passed over before they had loaded are not worth keeping.
        items.removeAll { !it.loaded }
        if (items.lastOrNull()?.picture != picture) items += FanartArtItem(picture)
    }
    Box(modifier.clipToBounds()) {
        for (item in items) {
            key(item) {
                LaunchedEffect(item.loaded, item.failed) {
                    when {
                        item.failed -> items.remove(item)
                        item.loaded -> {
                            launch { item.settle.animateTo(1f, tween(FanartMotion.ART_SETTLE_MS, easing = FanartMotion.Ease)) }
                            item.alpha.animateTo(1f, tween(FanartMotion.ART_FADE_MS, easing = LinearEasing))
                            val at = items.indexOf(item)
                            if (at > 0) items.removeRange(0, at)
                        }
                    }
                }
                NuvioAsyncImage(
                    model = item.picture.url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val d = drift()
                            val grown = 1f + FanartMotion.SETTLE * (1f - item.settle.value) + FanartMotion.DRIFT * d +
                                if (item.picture.blurred) 0.2f else 0f
                            alpha = item.alpha.value
                            scaleX = grown
                            scaleY = grown
                            translationX = -28.dp.toPx() * d
                            translationY = -12.dp.toPx() * d
                        }
                        .then(if (item.picture.blurred) Modifier.blur(48.dp, BlurredEdgeTreatment.Rectangle) else Modifier),
                    onSuccess = { state ->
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
