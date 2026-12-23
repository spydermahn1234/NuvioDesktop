package com.nuvio.app.features.premiere
// FORK (Spyder): Nick's premiere, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.auditorium.HallScreenArtLight
import com.nuvio.app.features.home.fanart.FanartArt
import com.nuvio.app.features.home.fanart.FanartCutRules
import com.nuvio.app.features.home.fanart.FanartCutter
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartPicture
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily

/**
 * A page of 1920 x 1080 units laid out once and only scaled to the room there is. The hall's screen grows and shrinks as
 * the camera moves, and words that were laid out again at every size on the way would tremble.
 */
@Composable
internal fun PremiereCanvas(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    CompositionLocalProvider(LocalDensity provides Density(1f, 1f), LocalFanartFont provides fanartFontFamily()) {
        Box(
            modifier.layout { measurable, limits ->
                val w = if (limits.hasBoundedWidth) limits.maxWidth else W
                val h = if (limits.hasBoundedHeight) limits.maxHeight else H
                val page = measurable.measure(Constraints.fixed(W, H))
                layout(w, h) {
                    val s = minOf(w / W.toFloat(), h / H.toFloat())
                    page.placeWithLayer(((w - W * s) / 2f).toInt(), ((h - H * s) / 2f).toInt()) {
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = s
                        scaleY = s
                    }
                }
            },
            content = content,
        )
    }
}

private const val W = 1920
private const val H = 1080

/**
 * The film's art behind a card, darkened evenly; it fills all of the room. [lights]: how much of it can be seen, for a
 * card on the hall's screen (the hall takes the picture's colours); null where there is no hall.
 */
@Composable
internal fun PremiereArt(url: String?, dark: Float, modifier: Modifier = Modifier, drift: () -> Float = { 0f }, cuts: FanartCutter? = null, lights: (() -> Float)? = null) {
    if (lights != null) HallScreenArtLight(url, dark, lights)
    val picture = remember(url) { url?.takeIf { it.isNotBlank() }?.let { FanartPicture(it) } }
    FanartArt(
        picture,
        modifier.fillMaxSize().drawWithContent {
            drawContent()
            drawRect(Color.Black, alpha = dark)
        },
        drift = drift,
        cuts = cuts,
    )
}

/** Milliseconds since [key] came up, ticking every frame while [running]. Read it while drawing. */
@Composable
internal fun rememberCardClock(key: Any?, running: Boolean = true): State<Long> {
    val clock = remember(key) { mutableLongStateOf(0L) }
    LaunchedEffect(key, running) {
        if (!running) return@LaunchedEffect
        val before = clock.longValue
        val start = withFrameNanos { it }
        while (true) withFrameNanos { now -> clock.longValue = before + (now - start) / 1_000_000L }
    }
    return clock
}

/** 0..1 between two times, eased out. */
internal fun Long.eased(from: Long, to: Long): Float = FanartCutRules.out((this - from).toFloat() / (to - from))

/** Comes up from [dy] below as it fades in, from [at] on. */
internal fun Modifier.rises(clock: State<Long>, at: Long, ms: Long = 650L, dy: Float = 60f, dx: Float = 0f): Modifier = graphicsLayer {
    val q = clock.value.eased(at, at + ms)
    alpha = q
    translationY = dy * (1f - q)
    translationX = dx * (1f - q)
}

/** A word that can be clicked; the keys do not go through these. */
@Composable
internal fun PremiereWord(text: String, modifier: Modifier = Modifier, size: Int = 34, weight: FontWeight = FontWeight.Light, color: Color = FanartInk.Light, onClick: () -> Unit) {
    FanartText(text, size, weight, color, modifier.pointerInput(text) { detectTapGestures { onClick() } }, shadow = true)
}

/** How far a card's own time has gone: a pink line along the foot. */
@Composable
internal fun PremiereLine(share: () -> Float, modifier: Modifier = Modifier, width: Float = 1920f) {
    Canvas(modifier.fillMaxSize()) { drawRect(FanartInk.Accent, Offset(0f, 1074f), Size(width * share().coerceIn(0f, 1f), 6f)) }
}

/** "Trailers / Trivia / Rating / Film": what plays now is heavy, what was is faint. */
@Composable
internal fun PremiereOrderLine(words: List<String>, at: Int, shown: () -> Float, modifier: Modifier = Modifier) {
    if (words.isEmpty()) return
    Row(
        modifier.offset(y = 998.dp).width(1920.dp).graphicsLayer {
            alpha = shown()
            translationY = 60f * (1f - shown())
        },
        horizontalArrangement = Arrangement.spacedBy(22.dp, androidx.compose.ui.Alignment.CenterHorizontally),
    ) {
        words.forEachIndexed { i, word ->
            if (i > 0) FanartText("/", 40, FontWeight.SemiBold, FanartInk.Accent)
            // The heavy and the thin word take the same room, so that nothing moves when the evening goes on.
            Box {
                FanartText(word, 40, FontWeight.Black, if (i == at) FanartInk.Light else Color.Transparent)
                if (i != at) FanartText(word, 40, FontWeight.ExtraLight, FanartInk.Light.copy(alpha = if (i < at) 0.55f else 1f), Modifier.align(androidx.compose.ui.Alignment.Center))
            }
        }
    }
}
