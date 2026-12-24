package com.nuvio.app.features.home.fanart

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.abs
import kotlin.math.exp
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/*
 * fork:fanart-look motion - what makes the look smooth.
 *  - [FanartGlide]: a number that chases another as a spring. It keeps its speed when the target changes, so a held key
 *    is one movement; a tween starts again from standing still at every key repeat.
 *  - [FanartAlpha]: a fade that is read while drawing. A Float read in the composition composes the whole page again for
 *    every frame of the fade.
 */

/** A critically damped spring: no overshoot, and the same path whatever the frame rate is. */
internal object FanartSpring {
    /** Place and speed after [dt] seconds, from [x] moving at [v], drawn to [target]; [pull] is how fast it settles. */
    inline fun step(x: Float, v: Float, target: Float, pull: Float, dt: Float, done: (x: Float, v: Float) -> Unit) {
        val off = x - target
        val j = (v + pull * off) * dt
        val left = exp(-pull * dt)
        done(target + (off + j) * left, (v - pull * j) * left)
    }
}

@Stable
internal class FanartGlide(start: Float, private val pull: Float = PULL) : State<Float> {
    private var place by mutableFloatStateOf(start)

    /** In places a second; it leans the list while it moves. */
    var speed by mutableFloatStateOf(0f)
        private set
    var target = start
        private set

    /** Bumped while rows that follow later still have a way to go, although the place itself stands. */
    private var clock by mutableLongStateOf(0L)
    private val times = LongArray(PAST)
    private val places = FloatArray(PAST) { start }
    private var head = 0
    private val wake = Channel<Unit>(Channel.CONFLATED)

    override val value: Float get() = place

    fun aim(to: Float) {
        // A far jump (the gallery's return to the first title) starts close by instead of flying past everything.
        val far = to - place
        if (abs(far) > FAR) snap(to - FAR * if (far > 0f) 1f else -1f)
        if (target == to && place == to) return
        target = to
        wake.trySend(Unit)
    }

    fun snap(to: Float) {
        place = to
        target = to
        speed = 0f
        places.fill(to)
    }

    /** A push that the spring takes back: the end of a list. */
    fun kick(by: Float) {
        speed += by
        wake.trySend(Unit)
    }

    /** Where it was [ms] ago, at most [PAST] frames back. */
    fun ago(ms: Float): Float {
        val now = clock
        if (now == 0L || ms <= 0f) return place
        val then = now - (ms * 1_000_000f).toLong()
        for (k in 0 until PAST) {
            val i = (head - 1 - k + PAST * 2) % PAST
            if (times[i] == 0L) break
            if (times[i] <= then) return places[i]
        }
        return places[(head - 1 - (PAST - 1) + PAST * 2) % PAST]
    }

    suspend fun run() {
        while (true) {
            wake.receive()
            var last = 0L
            var still = 0L
            places.fill(place)
            times.fill(0L)
            while (true) {
                val going = withFrameNanos { now ->
                    // The first frame moves already: waiting for a second one is a frame of nothing after the key.
                    val dt = if (last == 0L) FIRST_S else ((now - last) / 1e9f).coerceIn(0f, MAX_S)
                    if (last == 0L) push(now - (FIRST_S * 1e9f).toLong(), place)
                    last = now
                    FanartSpring.step(place, speed, target, pull, dt) { x, v ->
                        val there = abs(x - target) < NEAR && abs(v) < SLOW
                        place = if (there) target else x
                        speed = if (there) 0f else v
                        still = if (!there) 0L else if (still == 0L) now else still
                    }
                    push(now, place)
                    clock = now
                    still == 0L || now - still < TRAIL_NS
                }
                if (!going) break
            }
            clock = 0L
        }
    }

    private fun push(at: Long, x: Float) {
        times[head] = at
        places[head] = x
        head = (head + 1) % PAST
    }

    companion object {
        const val PULL = 17f
        private const val FAR = 6f
        private const val PAST = 40
        private const val NEAR = 0.0008f
        private const val SLOW = 0.02f
        private const val FIRST_S = 0.008f
        private const val MAX_S = 0.05f
        private const val TRAIL_NS = 130_000_000L
    }
}

/** A glide that chases [target]. */
@Composable
internal fun rememberFanartGlide(target: Float, pull: Float = FanartGlide.PULL, resetKey: Any? = Unit): FanartGlide {
    val glide = remember(resetKey) { FanartGlide(target, pull) }
    LaunchedEffect(glide) { glide.run() }
    LaunchedEffect(glide, target) { glide.aim(target) }
    return glide
}

/** The same spring for a number or a place that Compose animates; `animateFloatAsState` keeps its speed by itself. */
internal fun <T> fanartSpring(pull: Float = FanartGlide.PULL): AnimationSpec<T> = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = pull * pull)

/**
 * [of] follows [target] and keeps its speed when the target changes: the new movement begins while the old one still
 * runs. (A LaunchedEffect keyed on the target ends the old one first, and with it the speed.)
 */
@Composable
internal fun <T, V : AnimationVector> FanartChase(of: Animatable<T, V>, target: T, pull: Float = FanartGlide.PULL) {
    val to by rememberUpdatedState(target)
    LaunchedEffect(of) {
        coroutineScope { snapshotFlow { to }.collect { if (it != of.targetValue || it != of.value) launch { of.animateTo(it, fanartSpring(pull)) } } }
    }
}

/** The same movement in another unit. */
@Composable
internal fun FanartGlide.map(to: (Float) -> Float): State<Float> = remember(this) { object : State<Float> { override val value: Float get() = to(this@map.value) } }

/** How much of something shows, 0..1. Comparing it with 0 or 1 composes again only when it gets there or leaves. */
@Stable
internal class FanartAlpha(
    /** Draws only what a slash has left of it, or uncovered (FanartCuts.kt). */
    val cut: (ContentDrawScope.() -> Unit)? = null,
    private val read: () -> Float,
) {
    val value: Float get() = read()
    private val some by derivedStateOf { read() > 0f }
    private val all by derivedStateOf { read() >= 1f }

    /** Only `> 0f` and `< 1f` are asked. */
    operator fun compareTo(edge: Float): Int = if (edge <= 0f) (if (some) 1 else 0) else (if (all) 0 else -1)
    operator fun times(other: FanartAlpha): FanartAlpha = FanartAlpha(cut ?: other.cut) { read() * other.read() }
}

@Composable
internal fun fanartAlpha(state: State<Float>): FanartAlpha = remember(state) { FanartAlpha { state.value } }

/** What is left of [a]. */
internal operator fun Float.minus(a: FanartAlpha): FanartAlpha = FanartAlpha { this - a.value }

/** `Modifier.alpha` that is read while drawing. */
internal fun Modifier.alpha(of: FanartAlpha): Modifier {
    val cut = of.cut
    return if (cut == null) graphicsLayer { alpha = of.value } else graphicsLayer { alpha = of.value }.drawWithContent(cut)
}
