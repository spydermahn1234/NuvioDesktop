package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium, not in UmbraProjects. See CLAUDE.md.

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/*
 * fork:auditorium screen-light - the pure maths of "the screen lights the room": a picture boiled down to a tiny grid,
 * the grid to a [ScreenLight] (colours, level, flash), the light smoothed over time, and what the hall and the real
 * room do with it. No Compose here (the hall's side is AuditoriumScreenLightDraw.kt), so it is tested on its own.
 */

/** One sampled picture before smoothing: the raw mean colours (0..1, not normalised) and its perceived luminance. */
internal data class ScreenSample(val average: Rgb, val left: Rgb, val right: Rgb, val luma: Float)

internal object ScreenLightRules {
    /** The grid a picture is boiled down to. The left and right walls take the outer columns' thirds. */
    const val COLS = 6
    const val ROWS = 3

    /** Level smoothing: quick to rise, slower to fall (a cut to black lingers a moment, as a real room's eyes do). */
    const val LEVEL_UP_MS = 150f
    const val LEVEL_DOWN_MS = 400f

    /** The colours ease over this, so a cut changes the room's hue at once but never in one hard step. */
    const val COLOUR_MS = 220f

    /** A flash decays over this. */
    const val FLASH_DECAY_MS = 300f

    /** How far above the smoothed level a new picture must jump to count as a flash, and how hard it flashes. */
    const val FLASH_JUMP = 0.16f
    const val FLASH_GAIN = 2.2f

    /** The luminance that reads as a "normal" picture (level ~0.6, the hall's look before sampling). */
    const val NORMAL_LUMA = 0.5f

    /** Below this brightest channel a picture's hue is noise: its colour leans to [Rgb.Neutral]. */
    const val DARK_HUE_FROM = 0.015f
    const val DARK_HUE_TO = 0.09f

    /** What a drawn card without a picture throws: a dim warm glow. */
    val CardSample = ScreenSample(
        average = Rgb(0.16f, 0.13f, 0.10f),
        left = Rgb(0.15f, 0.12f, 0.10f),
        right = Rgb(0.15f, 0.12f, 0.10f),
        luma = 0.13f,
    )

    /** A drawn card's type and its slashes: the light there is even over a black picture. */
    const val CARD_FLOOR = 0.05f

    /** How much of a card's darkening the hall takes over: less than all of it, or the picture's colour would not be seen. */
    const val CARD_DARK = 0.7f

    /**
     * The light of a card with [art] behind its words, darkened by [dark] (0..1) and uncovered as far as [shown]
     * (0: only the words). The colours stay the picture's own; only how bright it is changes.
     */
    fun card(art: ScreenSample, dark: Float, shown: Float): ScreenSample =
        art.copy(luma = clamp01(CARD_FLOOR + art.luma * (1f - CARD_DARK * clamp01(dark)) * clamp01(shown)))

    fun clamp01(x: Float): Float = if (x.isNaN()) 0f else x.coerceIn(0f, 1f)

    /** Perceived luminance (Rec. 709 weights) of an RGB in 0..1. */
    fun luma(r: Float, g: Float, b: Float): Float = 0.2126f * r + 0.7152f * g + 0.0722f * b

    fun luma(c: Rgb): Float = luma(c.r, c.g, c.b)

    /**
     * Box-averages an ARGB picture of [width] x [height] down to [cols] x [rows] cells. Returns cols*rows*3 floats
     * (r, g, b, 0..1, row by row). Alpha is ignored. An empty or short picture gives an all-black grid.
     */
    fun cells(argb: IntArray, width: Int, height: Int, cols: Int = COLS, rows: Int = ROWS): FloatArray {
        val out = FloatArray(cols * rows * 3)
        if (width <= 0 || height <= 0 || cols <= 0 || rows <= 0 || argb.size < width * height) return out
        val counts = IntArray(cols * rows)
        for (y in 0 until height) {
            val row = min(rows - 1, y * rows / height)
            val base = y * width
            for (x in 0 until width) {
                val col = min(cols - 1, x * cols / width)
                val cell = row * cols + col
                val p = argb[base + x]
                out[cell * 3] += ((p shr 16) and 0xFF) / 255f
                out[cell * 3 + 1] += ((p shr 8) and 0xFF) / 255f
                out[cell * 3 + 2] += (p and 0xFF) / 255f
                counts[cell]++
            }
        }
        for (cell in counts.indices) {
            val n = counts[cell]
            if (n > 0) for (k in 0..2) out[cell * 3 + k] /= n
        }
        return out
    }

    /** The whole grid's mean, its left and right thirds' means, and the mean luminance. */
    fun sample(cells: FloatArray, cols: Int = COLS, rows: Int = ROWS): ScreenSample {
        if (cols <= 0 || rows <= 0 || cells.size < cols * rows * 3) return ScreenSample(Rgb.Black, Rgb.Black, Rgb.Black, 0f)
        val third = max(1, cols / 3)
        fun mean(fromCol: Int, toCol: Int): Rgb {
            var r = 0f
            var g = 0f
            var b = 0f
            var n = 0
            for (row in 0 until rows) for (col in fromCol until toCol) {
                val i = (row * cols + col) * 3
                r += cells[i]
                g += cells[i + 1]
                b += cells[i + 2]
                n++
            }
            return if (n == 0) Rgb.Black else Rgb(r / n, g / n, b / n)
        }
        val all = mean(0, cols)
        return ScreenSample(all, mean(0, third), mean(cols - third, cols), clamp01(luma(all)))
    }

    /** A picture's luminance as the hall's level: [NORMAL_LUMA] reads as ~0.6, white as 1, black as 0. */
    fun levelOf(luma: Float): Float = clamp01(luma / NORMAL_LUMA).pow(0.75f).coerceIn(0f, 1f)

    /**
     * The hue and saturation of [c]: scaled so its brightest channel is 1. A near-black picture has no reliable hue, so
     * it leans to [Rgb.Neutral] the darker it is.
     */
    fun normalise(c: Rgb): Rgb {
        val hi = max(c.r, max(c.g, c.b))
        val toNeutral = 1f - smoothstep(DARK_HUE_FROM, DARK_HUE_TO, hi)
        val n = if (hi <= 1e-6f) Rgb.Neutral else Rgb(c.r / hi, c.g / hi, c.b / hi)
        return mix(n, Rgb.Neutral, toNeutral)
    }

    /** [c] moved [amount] of the way to its own grey, then scaled back so its brightest channel is 1. */
    fun desaturate(c: Rgb, amount: Float): Rgb {
        val a = clamp01(amount)
        val grey = luma(c)
        val d = Rgb(c.r + (grey - c.r) * a, c.g + (grey - c.g) * a, c.b + (grey - c.b) * a)
        val hi = max(d.r, max(d.g, d.b))
        return if (hi <= 1e-6f) Rgb.Neutral else Rgb(d.r / hi, d.g / hi, d.b / hi)
    }

    fun mix(a: Rgb, b: Rgb, t: Float): Rgb {
        val k = clamp01(t)
        return Rgb(a.r + (b.r - a.r) * k, a.g + (b.g - a.g) * k, a.b + (b.b - a.b) * k)
    }

    fun smoothstep(e0: Float, e1: Float, x: Float): Float {
        if (e1 <= e0) return if (x < e0) 0f else 1f
        val t = clamp01((x - e0) / (e1 - e0))
        return t * t * (3f - 2f * t)
    }

    /** The share of the way an exponential ease with time constant [tauMs] covers in [dtMs]. */
    fun ease(dtMs: Float, tauMs: Float): Float = if (tauMs <= 0f) 1f else (1f - exp(-max(0f, dtMs) / tauMs)).coerceIn(0f, 1f)
}

/**
 * Turns samples (which arrive irregularly: a trailer frame every ~250 ms, the art once) into a smooth [ScreenLight]
 * at any moment. [feed] gives a new picture; [at] advances the smoothing to a moment and reads the light. One per hall.
 */
internal class ScreenLightSmoother {
    private var targetLevel = 0f
    private var targetAvg = Rgb.Neutral
    private var targetLeft = Rgb.Neutral
    private var targetRight = Rgb.Neutral
    private var level = 0f
    private var avg = Rgb.Neutral
    private var left = Rgb.Neutral
    private var right = Rgb.Neutral
    private var flash = 0f
    private var lastMs = Long.MIN_VALUE
    private var fed = false

    /** A new picture at [nowMs]. The first one is taken as it is (no flash for the hall's first light); a drawn card never flashes. */
    fun feed(sample: ScreenSample, nowMs: Long, flashes: Boolean = true) {
        advance(nowMs)
        val next = ScreenLightRules.levelOf(sample.luma)
        val jump = next - level
        if (flashes && fed && jump > ScreenLightRules.FLASH_JUMP) {
            flash = max(flash, ScreenLightRules.clamp01(0.35f + (jump - ScreenLightRules.FLASH_JUMP) * ScreenLightRules.FLASH_GAIN))
        }
        targetLevel = next
        targetAvg = ScreenLightRules.normalise(sample.average)
        targetLeft = ScreenLightRules.normalise(sample.left)
        targetRight = ScreenLightRules.normalise(sample.right)
        if (!fed) {
            fed = true
            level = targetLevel
            avg = targetAvg
            left = targetLeft
            right = targetRight
        }
    }

    /** The light at [nowMs]; null until the first [feed]. */
    fun at(nowMs: Long): ScreenLight? {
        advance(nowMs)
        if (!fed) return null
        return ScreenLight(avg, left, right, ScreenLightRules.clamp01(level), ScreenLightRules.clamp01(flash))
    }

    private fun advance(nowMs: Long) {
        if (lastMs == Long.MIN_VALUE) {
            lastMs = nowMs
            return
        }
        val dt = (nowMs - lastMs).toFloat()
        if (dt <= 0f) return
        lastMs = nowMs
        val tau = if (targetLevel > level) ScreenLightRules.LEVEL_UP_MS else ScreenLightRules.LEVEL_DOWN_MS
        level += (targetLevel - level) * ScreenLightRules.ease(dt, tau)
        val c = ScreenLightRules.ease(dt, ScreenLightRules.COLOUR_MS)
        avg = ScreenLightRules.mix(avg, targetAvg, c)
        left = ScreenLightRules.mix(left, targetLeft, c)
        right = ScreenLightRules.mix(right, targetRight, c)
        flash *= exp(-dt / ScreenLightRules.FLASH_DECAY_MS)
        if (flash < 0.002f) flash = 0f
    }
}

/** True when [b] would look the same as [a] in the hall (so it is not worth publishing). */
internal fun ScreenLight.sameAs(b: ScreenLight, eps: Float = 0.004f): Boolean {
    fun near(x: Float, y: Float) = kotlin.math.abs(x - y) <= eps
    fun near(x: Rgb, y: Rgb) = near(x.r, y.r) && near(x.g, y.g) && near(x.b, y.b)
    return near(level, b.level) && near(flash, b.flash) && near(average, b.average) && near(left, b.left) && near(right, b.right)
}

/**
 * What the hall does with a [ScreenLight], as plain numbers. [gain] scales the screen's spill, the seat-top and crowd
 * rims and the haze's glow (1 = the hall's look before sampling, at [ScreenLight.Default]); [beamGain] the projector
 * beam; [ambientLift] adds to the house light on a flash. The tints are bounced light: a little desaturated (brightest
 * channel 1), and [energy] lifts the spill so a saturated colour does not also make the room darker (the level already
 * says how bright the picture is).
 */
internal data class ScreenGlow(
    val gain: Float,
    /** The spill's lift for a saturated tint, so a red picture does not also darken the room (1..[ScreenGlowRules.MAX_LIFT]). */
    val energy: Float,
    val beamGain: Float,
    val ambientLift: Float,
    val average: Rgb,
    val left: Rgb,
    val right: Rgb,
    val flash: Float,
)

internal object ScreenGlowRules {
    /** Bounced light is never neon. */
    const val BOUNCE_DESATURATE = 0.35f

    /** The hall never goes fully dark or blown out from the screen. */
    const val MIN_GAIN = 0.35f
    const val MAX_GAIN = 1.6f

    /** A saturated tint's spill is lifted towards this luminance, at most by [MAX_LIFT]. */
    const val TINT_LUMA = 0.62f
    const val MAX_LIFT = 1.5f

    /** How much of a flash turns the tints towards white (an explosion is mostly white light). */
    const val FLASH_WHITE = 0.45f

    fun gainOf(level: Float, flash: Float): Float =
        (0.25f + 1.25f * ScreenLightRules.clamp01(level) + 0.7f * ScreenLightRules.clamp01(flash)).coerceIn(MIN_GAIN, MAX_GAIN)

    /** A sampled colour as bounced light (brightest channel 1). */
    fun bounce(c: Rgb, flash: Float): Rgb {
        val soft = ScreenLightRules.desaturate(ScreenLightRules.normalise(c), BOUNCE_DESATURATE)
        return ScreenLightRules.mix(soft, Rgb(1f, 1f, 1f), FLASH_WHITE * ScreenLightRules.clamp01(flash))
    }

    /** How much a tint's spill is lifted so it carries about [TINT_LUMA]'s worth of light. */
    fun energyOf(tint: Rgb): Float {
        val l = ScreenLightRules.luma(tint)
        return if (l <= 1e-4f) MAX_LIFT else (TINT_LUMA / l).coerceIn(1f, MAX_LIFT)
    }

    fun of(light: ScreenLight): ScreenGlow {
        val flash = ScreenLightRules.clamp01(light.flash)
        val gain = gainOf(light.level, flash)
        val average = bounce(light.average, flash)
        return ScreenGlow(
            gain = gain,
            energy = energyOf(average),
            beamGain = (0.55f + 0.45f * gain).coerceIn(0.6f, 1.3f),
            ambientLift = 0.10f * flash,
            average = average,
            left = bounce(light.left, flash),
            right = bounce(light.right, flash),
            flash = flash,
        )
    }
}

/**
 * The drawing side's own smoothing: the light arrives ~10 times a second, the hall draws every frame, so each frame
 * eases towards the latest light (~90 ms) and never steps. A flash is taken at once (it must hit), then eases off.
 */
internal class ScreenGlowFollower {
    private var shown: ScreenLight? = null
    private var lastSec = 0f

    fun follow(target: ScreenLight, timeSec: Float): ScreenLight {
        val was = shown
        val dtMs = ((timeSec - lastSec) * 1000f).let { if (it < 0f || it > 1_000f) 1_000f else it }
        lastSec = timeSec
        if (was == null) {
            shown = target
            return target
        }
        val k = ScreenLightRules.ease(dtMs, FOLLOW_MS)
        fun f(a: Float, b: Float) = a + (b - a) * k
        val flash = if (target.flash > was.flash) target.flash else f(was.flash, target.flash)
        val next = ScreenLight(
            average = ScreenLightRules.mix(was.average, target.average, k),
            left = ScreenLightRules.mix(was.left, target.left, k),
            right = ScreenLightRules.mix(was.right, target.right, k),
            level = f(was.level, target.level),
            flash = flash,
        )
        shown = next
        return next
    }

    private companion object {
        const val FOLLOW_MS = 90f
    }
}

/**
 * fork:auditorium screen-light - the real room (the art lights' bulbs) following the screen: a much slower colour (bulbs
 * cannot follow cuts, and must not strobe), pushed at most every [PUSH_GAP_MS]; the art lights' own engine then holds
 * it steady and fades as it always does.
 */
internal object ScreenRoomRules {
    const val COLOUR_MS = 2_500f
    const val PUSH_GAP_MS = 500L

    /** Bulbs are never fully off from the screen, and a little desaturated. */
    const val MIN_BRIGHTNESS = 0.25f
    const val DESATURATE = 0.25f

    /** The bulbs' brightness as a share of the art lights' cap. */
    fun brightnessScale(level: Float): Float = (MIN_BRIGHTNESS + (1f - MIN_BRIGHTNESS) * ScreenLightRules.clamp01(level)).coerceIn(MIN_BRIGHTNESS, 1f)

    /** The colour the bulbs are asked for (0..1 RGB, brightest channel 1). */
    fun bulbColour(average: Rgb): Rgb = ScreenLightRules.desaturate(ScreenLightRules.normalise(average), DESATURATE)
}

/** Eases a colour and level slowly for the room. */
internal class ScreenRoomSmoother {
    private var colour: Rgb? = null
    private var level = 0f
    private var lastMs = Long.MIN_VALUE

    fun step(light: ScreenLight, nowMs: Long): Pair<Rgb, Float> {
        val c = colour
        if (c == null || lastMs == Long.MIN_VALUE) {
            colour = light.average
            level = light.level
        } else {
            val k = ScreenLightRules.ease((nowMs - lastMs).toFloat(), ScreenRoomRules.COLOUR_MS)
            colour = ScreenLightRules.mix(c, light.average, k)
            level += (light.level - level) * k
        }
        lastMs = nowMs
        return ScreenRoomRules.bulbColour(colour ?: light.average) to ScreenRoomRules.brightnessScale(level)
    }
}
