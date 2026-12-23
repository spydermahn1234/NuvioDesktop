// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.home.fanart

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.UiMotion
import com.nuvio.app.features.tonight.TonightClock
import kotlin.math.max

/** The splash's geometry and timing, on the page of 1920; tested in FanartSplashRulesTest. */
internal object FanartSplashRules {
    /** The whole way out. */
    const val OPEN_MS = 1_050
    /** The slash's lean: across for each unit up. */
    const val LEAN = 316f / 1080f
    private const val MIDDLE = 960f
    /** Half the slash's height beside the name. */
    private const val SHORT = 104f
    /** Each half goes this far: past the edge, lean and all. */
    fun travel(height: Float): Float = MIDDLE + height * LEAN / 2f + 20f

    /** Where the slash's middle line is at [y] on a page [height] high. */
    fun slashAt(y: Float, height: Float): Float = MIDDLE + (height / 2f - y) * LEAN

    /** Half the slash's height, [open] 0..1: it reaches both edges in the first quarter. */
    fun reach(open: Float, height: Float): Float {
        val p = (open / 0.28f).coerceIn(0f, 1f)
        return SHORT + (height / 2f + 2f - SHORT) * p * p
    }

    /** How far the halves have gone, 0..1: they wait for the slash to reach the edges. */
    fun parted(open: Float): Float {
        val p = ((open - 0.24f) / 0.76f).coerceIn(0f, 1f)
        // Slow away, fast through the middle, a long settle.
        return Halves.transform(p)
    }

    /** The slash goes as the picture comes through it. */
    fun slash(open: Float): Float = 1f - ((open - 0.3f) / 0.22f).coerceIn(0f, 1f)

    private val Halves = CubicBezierEasing(0.6f, 0f, 0.1f, 1f)
}

/** One side of the slash. The two overlap by a hair, so nothing shows through while they are shut. */
private class SplashHalf(val left: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val unit = size.width / 1920f
        val h = size.height / unit
        val seam = if (left) 3f else -3f
        val top = (FanartSplashRules.slashAt(0f, h) + seam) * unit
        val foot = (FanartSplashRules.slashAt(h, h) + seam) * unit
        val edge = if (left) 0f else size.width
        return Outline.Generic(Path().apply {
            moveTo(edge, 0f)
            lineTo(top, 0f)
            lineTo(foot, size.height)
            lineTo(edge, size.height)
            close()
        })
    }
}

/**
 * fork:fanart-look - what covers the app while it starts (approved mockup: canvas "Nuvio from scratch", page "Splash", A):
 * Nuvio / Home Theatre on the flat page. Starting blocks the UI thread, so it stands still until [up] goes false and Home
 * has been painted under it. Then the slash grows to both edges and the page opens along it.
 */
@Composable
internal fun FanartSplash(up: Boolean, modifier: Modifier = Modifier, whileUp: @Composable () -> Unit = {}) {
    val open = remember { Animatable(0f) }
    var gone by remember { mutableStateOf(false) }
    LaunchedEffect(up) {
        if (up) {
            gone = false
            open.snapTo(0f)
        } else if (!gone) {
            // Nothing decodes or cleans up in the background while it moves.
            UiMotion.markBusy(FanartSplashRules.OPEN_MS + 200L)
            open.animateTo(1f, tween(FanartSplashRules.OPEN_MS, easing = { it }))
            gone = true
        }
    }
    // A new cover (a change of profile) is there in the same frame, not one later.
    if (gone && !up) return
    if (up) whileUp()
    remember { FanartSettingsRepository.ensureLoaded() }
    val settings by FanartSettingsRepository.state.collectAsStateWithLifecycle()
    FanartSplashPage(if (settings.light) FanartPalette.Day else FanartPalette.Oled, { if (up) 0f else open.value }, modifier)
}

/** The page itself, [open] 0..1 read while drawing. */
@Composable
internal fun FanartSplashPage(palette: FanartPalette, open: () -> Float, modifier: Modifier = Modifier) {
    val minute = remember { TonightClock.now().minuteOfDay }
    BoxWithConstraints(modifier) {
        val unit = max(1f, with(LocalDensity.current) { maxWidth.toPx() }) / 1920f
        val height = with(LocalDensity.current) { maxHeight.toPx() } / unit
        CompositionLocalProvider(LocalDensity provides Density(unit, 1f), LocalFanartFont provides fanartFontFamily()) {
            fun half(left: Boolean) = Modifier.fillMaxSize().graphicsLayer {
                translationX = FanartSplashRules.parted(open()) * FanartSplashRules.travel(height) * unit * if (left) -1f else 1f
                shape = if (left) LeftHalf else RightHalf
                clip = true
            }.background(palette.page)
            Box(half(true)) {
                FanartText(
                    "Nuvio", 260, FontWeight.Black, palette.text,
                    Modifier.align(Alignment.CenterStart).width(892.dp), lineHeight = 1f, align = TextAlign.End,
                )
            }
            Box(half(false)) {
                FanartText(
                    "Home Theatre", 108, FontWeight.ExtraLight, palette.text,
                    Modifier.align(Alignment.CenterStart).offset(1030.dp, 55.dp), lineHeight = 1f,
                )
            }
            Canvas(Modifier.fillMaxSize()) {
                val p = open()
                val strength = FanartSplashRules.slash(p)
                if (strength <= 0f) return@Canvas
                val reach = FanartSplashRules.reach(p, height)
                val top = height / 2f - reach
                val foot = height / 2f + reach
                fun at(x: Float, y: Float) = Offset(x * unit, y * unit)
                val a = FanartSplashRules.slashAt(top, height)
                val b = FanartSplashRules.slashAt(foot, height)
                drawPath(
                    Path().apply {
                        at(a - SLASH / 2f, top).let { moveTo(it.x, it.y) }
                        at(a + SLASH / 2f, top).let { lineTo(it.x, it.y) }
                        at(b + SLASH / 2f, foot).let { lineTo(it.x, it.y) }
                        at(b - SLASH / 2f, foot).let { lineTo(it.x, it.y) }
                        close()
                    },
                    FanartInk.Accent, alpha = strength,
                )
            }
            // Home has its clock in the same place: this one hands over to it.
            FanartClock(
                minute, palette.text,
                Modifier.align(Alignment.TopEnd).offset((-60).dp, 56.dp).graphicsLayer { alpha = 1f - (FanartSplashRules.parted(open()) * 3f).coerceIn(0f, 1f) },
            )
        }
    }
}

private val LeftHalf = SplashHalf(left = true)
private val RightHalf = SplashHalf(left = false)
private const val SLASH = 27f
