package com.nuvio.app.features.home.fanart

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/*
 * fork:fanart-look motion - the cuts: how one picture becomes the next (Nick, Dec 23 2026, after the motion lab).
 * A key always has the same cut: Up and Down are Depth, Left and Right the Slash; going into a word and back is Dive;
 * the slideshow takes turns with Slices, Doors and Dive. Settle is the plain one, for a picture that changes by itself.
 *
 * Nothing is a picture of the screen: what was there is still composed under what comes, so both go on moving, and a key
 * pressed during a cut starts the next one on top of it.
 */

internal enum class FanartCutKind(val ms: Int) { Settle(700), Depth(950), Slash(760), Slices(1_050), Doors(950), Dive(950) }

/** One cut on its way. [p] goes from 0 to 1 evenly; every part of it has its own curve in [FanartCutRules]. */
@Stable
internal class FanartCutRun(val kind: FanartCutKind, val dir: Int = 1) {
    var p by mutableFloatStateOf(0f)
        private set

    /** The picture it brings is decoded. */
    val ready = CompletableDeferred<Unit>()

    /** The screen has asked for another picture. */
    val asked = CompletableDeferred<Unit>()
    private val began = TimeSource.Monotonic.markNow()

    /** False: too long ago for a picture that comes now to be its answer. */
    val fresh: Boolean get() = began.elapsedNow() < FRESH_MS.milliseconds

    /** [quick]: it begins at once when no other picture is asked for, so a page that keeps its picture does not wait. */
    suspend fun play(waitMs: Long = 0L, quick: Boolean = false) {
        if (waitMs > 0L && (!quick || withTimeoutOrNull(ASK_MS) { asked.await() } != null)) withTimeoutOrNull(waitMs) { ready.await() }
        animate(0f, 1f, animationSpec = tween(kind.ms, easing = LinearEasing)) { value, _ -> p = value }
        p = 1f
    }

    suspend fun done() {
        snapshotFlow { p >= 1f }.first { it }
    }

    private companion object {
        const val FRESH_MS = 2_500
        /** A few frames: enough for the page to be composed. */
        const val ASK_MS = 50L
    }
}

/** The cuts of one screen: what a key started, for the words and the picture to take part in. */
@Stable
internal class FanartCutter {
    val running = mutableStateListOf<FanartCutRun>()
    private var forWords: FanartCutRun? = null
    private var forPicture: FanartCutRun? = null
    private var planned: FanartCutRun? = null

    /** A cut of the whole screen, words and picture together. It waits a moment for the picture, never long; [quick]: only when one is asked for. */
    fun start(scope: CoroutineScope, kind: FanartCutKind, dir: Int, quick: Boolean = false) {
        val run = FanartCutRun(kind, dir)
        forWords = run
        forPicture = run
        planned = null
        running += run
        // At once, so that a page that closes before the next frame still takes its line away.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                run.play(WAIT_MS, quick)
            } finally {
                running -= run
            }
        }
    }

    /** Plays a picture's own cut, with its pink line. */
    suspend fun play(run: FanartCutRun) {
        running += run
        try {
            run.play()
        } finally {
            running -= run
        }
    }

    /** The next picture comes in this way; the words stay. */
    fun plan(kind: FanartCutKind, dir: Int = 1) {
        planned = FanartCutRun(kind, dir)
        forPicture = null
        forWords = null
    }

    /** The screen has asked for another picture. */
    fun asked() { forPicture?.asked?.complete(Unit) }

    /** True from the key until the picture has been asked for: the picture then follows at once. */
    val hurried: Boolean get() = forPicture?.fresh == true

    /** The slash the words that change now belong to. All of them have the same one: a list, its number, the page behind it. */
    fun takeWords(): FanartCutRun? = forWords?.takeIf { it.kind == FanartCutKind.Slash && it.fresh && it.p <= FanartCutRules.YOUNG }

    /** The cut the next picture belongs to; second is true when the picture must play it itself. */
    fun takePicture(): Pair<FanartCutRun, Boolean> {
        val shared = forPicture?.takeIf { it.fresh }
        forPicture = null
        shared?.let { run ->
            if (run.p <= FanartCutRules.LATE) return run to false
            return FanartCutRun(FanartCutKind.Depth, run.dir) to true
        }
        val own = planned?.takeIf { it.fresh } ?: FanartCutRun(FanartCutKind.Settle)
        planned = null
        return own to true
    }

    private companion object {
        const val WAIT_MS = 140L
    }
}

internal object FanartCutRules {
    /** The slash's lean over the full height, as a part of it: 300 on a screen 1080 high. */
    const val LEAN = 300f / 1080f
    const val SLICES = 7
    /** A picture that is ready later than this into a cut comes in by itself afterwards. */
    const val LATE = 0.04f
    /** Words that change later than this into a cut only fade. */
    const val YOUNG = 0.25f

    /** The slideshow's cuts, taking turns. */
    fun gallery(turn: Int): FanartCutKind = GALLERY[((turn % GALLERY.size) + GALLERY.size) % GALLERY.size]
    private val GALLERY = listOf(FanartCutKind.Slices, FanartCutKind.Doors, FanartCutKind.Dive)

    private val Out = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    private val Both = CubicBezierEasing(0.62f, 0f, 0.12f, 1f)
    private val Soft = CubicBezierEasing(0.3f, 0f, 0.2f, 1f)
    fun unit(x: Float): Float = x.coerceIn(0f, 1f)
    fun out(p: Float): Float = Out.transform(unit(p))
    fun both(p: Float): Float = Both.transform(unit(p))
    fun soft(p: Float): Float = Soft.transform(unit(p))

    /** Where the middle of the slash is. Right brings it in from the right, and what is new follows behind it. */
    fun slashX(p: Float, dir: Int, width: Float, height: Float): Float {
        val lean = height * LEAN
        val e = both(p)
        return if (dir > 0) width + lean - (width + lean * 2f) * e else -lean + (width + lean * 2f) * e
    }

    /** The slash grows with its speed, on a page 1920 wide. */
    fun slashWidth(p: Float): Float = if (p <= 0f || p >= 1f) 0f else 14f + 90f * sin(PI.toFloat() * both(p))

    /** How far slice [k] has turned. */
    fun slice(k: Int, p: Float, dir: Int): Float = both(p * 1.55f - (if (dir > 0) SLICES - 1 - k else k) * 0.09f)

    /** Half the opening of the doors. */
    fun doors(p: Float, width: Float, height: Float): Float = both(p) * (width / 2f + height * LEAN)

    /** How much of what comes in shows. Two pictures through one another are soon a muddle: 400 and 300 ms (Nick, Dec 25). */
    fun shown(kind: FanartCutKind, p: Float): Float = when (kind) {
        FanartCutKind.Settle -> unit(p * 1.75f)
        FanartCutKind.Depth -> unit(p * 2.2f)
        FanartCutKind.Dive -> unit(p * 3.2f - 0.7f)
        else -> if (p <= 0f) 0f else 1f
    }

    /** The side of a leaning line whose middle is at [x]. */
    fun half(x: Float, right: Boolean, width: Float, height: Float): Path {
        val lean = height * LEAN / 2f
        val far = if (right) width * 2f + lean else -width - lean
        return Path().apply {
            moveTo(x + lean, 0f)
            lineTo(far, 0f)
            lineTo(far, height)
            lineTo(x - lean, height)
            close()
        }
    }

    /** What lies between two leaning lines. */
    fun band(from: Float, to: Float, height: Float): Path {
        val lean = height * LEAN / 2f
        return Path().apply {
            moveTo(from + lean, 0f)
            lineTo(to + lean, 0f)
            lineTo(to - lean, height)
            lineTo(from - lean, height)
            close()
        }
    }
}

/** Moves the picture without showing its edge: it grows by as much as it moves. */
private inline fun DrawScope.shifted(dx: Float, dy: Float, grow: Float = 0f, crossinline draw: () -> Unit) {
    if (dx == 0f && dy == 0f && grow == 0f) return draw()
    val room = 1f + grow + maxOf(2f * abs(dx) / size.width, 2f * abs(dy) / size.height)
    withTransform({
        translate(dx, dy)
        scale(room, room)
    }) { draw() }
}

/** The picture that comes in with [run]. */
internal fun ContentDrawScope.comeIn(run: FanartCutRun, draw: () -> Unit) {
    val p = run.p
    if (p >= 1f) return draw()
    val w = size.width
    val h = size.height
    val u = w / 1920f
    val e = FanartCutRules.out(p)
    when (run.kind) {
        FanartCutKind.Settle -> draw()
        FanartCutKind.Depth -> shifted(0f, run.dir * 70f * u * (1f - e), grow = 0.07f * (1f - e)) { draw() }
        FanartCutKind.Slash -> if (p > 0f) clipPath(FanartCutRules.half(FanartCutRules.slashX(p, run.dir, w, h), run.dir > 0, w, h)) {
            shifted(run.dir * 110f * u * (1f - FanartCutRules.both(p)), 0f) { draw() }
        }
        FanartCutKind.Slices -> slices(run) { up, t -> if (t > 0f) translate(0f, -up * h * (1f - t)) { draw() } }
        FanartCutKind.Doors -> if (p > 0f) {
            val gap = FanartCutRules.doors(p, w, h)
            clipPath(FanartCutRules.band(w / 2f - gap, w / 2f + gap, h)) { shifted(0f, 0f, grow = 0.16f * (1f - e)) { draw() } }
        }
        FanartCutKind.Dive -> shifted(0f, 0f, grow = 0.14f * (1f - e)) { draw() }
    }
}

/** The picture that [run] takes away. */
internal fun ContentDrawScope.goOut(run: FanartCutRun, draw: () -> Unit) {
    val p = run.p
    if (p <= 0f) return draw()
    val w = size.width
    val h = size.height
    val u = w / 1920f
    when (run.kind) {
        FanartCutKind.Settle -> draw()
        FanartCutKind.Depth -> shifted(0f, -run.dir * 50f * u * FanartCutRules.out(p)) { draw() }
        FanartCutKind.Slash -> shifted(-run.dir * 110f * u * FanartCutRules.both(p), 0f) { draw() }
        FanartCutKind.Slices -> slices(run) { up, t -> if (t < 1f) translate(0f, up * h * t) { draw() } }
        FanartCutKind.Doors -> {
            val gap = FanartCutRules.doors(p, w, h)
            clipPath(FanartCutRules.half(w / 2f - gap, right = false, w, h)) { translate(-gap, 0f) { draw() } }
            clipPath(FanartCutRules.half(w / 2f + gap, right = true, w, h)) { translate(gap, 0f) { draw() } }
        }
        FanartCutKind.Dive -> FanartCutRules.soft(p).let { e -> shifted(0f, 0f, grow = 0.9f * e * e) { draw() } }
    }
}

private inline fun DrawScope.slices(run: FanartCutRun, crossinline draw: DrawScope.(up: Float, t: Float) -> Unit) {
    val lean = size.height * FanartCutRules.LEAN
    val wide = (size.width + lean) / FanartCutRules.SLICES
    for (k in 0 until FanartCutRules.SLICES) {
        val from = k * wide - lean / 2f
        // A pixel more, so no line shows between two slices that both stand still.
        clipPath(FanartCutRules.band(from, from + wide + 1f, size.height)) { draw(if (k % 2 == 0) -1f else 1f, FanartCutRules.slice(k, run.p, run.dir)) }
    }
}

/** The pink of the slash and the doors, over everything. */
@Composable
internal fun FanartCutLines(cutter: FanartCutter, modifier: Modifier = Modifier) {
    if (cutter.running.isEmpty()) return
    Canvas(modifier.fillMaxSize()) {
        val u = size.width / 1920f
        for (run in cutter.running) {
            if (run.kind != FanartCutKind.Slash) continue
            val half = FanartCutRules.slashWidth(run.p) * u / 2f
            if (half <= 0f) continue
            val x = FanartCutRules.slashX(run.p, run.dir, size.width, size.height)
            drawPath(FanartCutRules.band(x - half, x + half, size.height), FanartInk.Accent)
        }
    }
}

private class CutLayer<T>(val key: Any, val run: FanartCutRun?, val own: Boolean, target: T) {
    var target by mutableStateOf(target)
}

/**
 * Words that change with a cut: a new [key] lies over the old one, and the slash uncovers it. With no slash asked for it
 * is a plain fade. What is under keeps its last state and goes on moving until it is covered.
 */
@Composable
internal fun <T> FanartCutHost(target: T, key: Any, cutter: FanartCutter, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    val layers = remember { ArrayList<CutLayer<T>>() }
    var turn by remember { mutableIntStateOf(0) }
    // Read so that a covered layer is let go.
    turn
    val top = layers.lastOrNull()
    if (top == null) {
        layers += CutLayer(key, null, false, target)
    } else if (top.key != key) {
        val run = cutter.takeWords()
        layers += CutLayer(key, run ?: FanartCutRun(FanartCutKind.Settle), run == null, target)
        if (layers.size > MAX_LAYERS) layers.removeAt(0)
    } else {
        top.target = target
    }
    Box(modifier) {
        layers.forEachIndexed { i, layer ->
            key(layer) {
                val over = layers.drop(i + 1).mapNotNull { it.run }
                Box(
                    Modifier.fillMaxSize()
                        .graphicsLayer {
                            var a = 1f
                            if (layer.run?.kind == FanartCutKind.Settle) a = fast(layer.run.p)
                            for (run in over) if (run.kind == FanartCutKind.Settle) a *= 1f - fast(run.p)
                            alpha = a
                        }
                        .drawWithContent {
                            uncovered(over.filter { it.kind == FanartCutKind.Slash }, 0) {
                                val run = layer.run?.takeIf { it.kind == FanartCutKind.Slash && it.p < 1f }
                                if (run == null) drawContent()
                                else if (run.p > 0f) clipPath(half(run)) { this@drawWithContent.drawContent() }
                            }
                        },
                ) { content(layer.target) }
                if (layer.run != null) LaunchedEffect(layer) {
                    if (layer.own) layer.run.play() else layer.run.done()
                    val at = layers.indexOf(layer)
                    if (at > 0) {
                        repeat(at) { layers.removeAt(0) }
                        turn++
                    }
                }
            }
        }
    }
}

private const val MAX_LAYERS = 4

/** What the slashes have done to one part of a page: after each of them it is there ([on]) on the side already passed. */
private class CutSteps(val before: Boolean, val steps: List<Pair<FanartCutRun, Boolean>>) {
    val moving: Boolean get() = steps.any { it.first.p < 1f }

    fun draw(scope: ContentDrawScope, at: Int = steps.lastIndex) {
        val (run, on) = steps.getOrNull(at) ?: return if (before) scope.drawContent() else Unit
        with(scope) {
            when {
                run.p >= 1f -> if (on) drawContent()
                run.p <= 0f -> draw(this, at - 1)
                else -> {
                    val new = half(run)
                    if (on) clipPath(new) { this@with.drawContent() }
                    clipPath(new, ClipOp.Difference) { draw(this@with, at - 1) }
                }
            }
        }
    }
}

/**
 * A part of a page that comes or goes ([on]) as a whole, for pages that fade between such parts: with a slash on its way
 * it is uncovered or covered by it, else it fades as this says. `Modifier.alpha` does both, on something as large as the
 * page: the slash is measured in what it is put on.
 */
@Composable
internal fun FanartAlpha.withCut(on: Boolean, cutter: FanartCutter): FanartAlpha {
    val was = remember { booleanArrayOf(on) }
    var cut by remember { mutableStateOf<CutSteps?>(null) }
    if (was[0] != on) {
        val run = cutter.takeWords()
        // One pressed during another goes on from what that one has uncovered.
        val old = cut?.takeIf { it.moving }
        cut = if (run == null) null else CutSteps(old?.before ?: was[0], old?.steps.orEmpty() + (run to on))
        was[0] = on
    }
    val now = cut ?: return this
    return remember(this, now) { FanartAlpha({ now.draw(this) }) { if (now.moving) 1f else value } }
}

/** Words fade faster than a picture. */
private fun fast(p: Float): Float = FanartCutRules.unit(p * (FanartCutKind.Settle.ms / FanartMotion.FADE_MS.toFloat()))

private fun DrawScope.half(run: FanartCutRun): Path =
    FanartCutRules.half(FanartCutRules.slashX(run.p, run.dir, size.width, size.height), run.dir > 0, size.width, size.height)

/** Draws outside of what the later slashes have uncovered already. */
private fun DrawScope.uncovered(runs: List<FanartCutRun>, from: Int, draw: () -> Unit) {
    val run = runs.getOrNull(from) ?: return draw()
    if (run.p <= 0f) uncovered(runs, from + 1, draw)
    else if (run.p < 1f) clipPath(half(run), ClipOp.Difference) { uncovered(runs, from + 1, draw) }
}
