package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * fork:auditorium walk - one person as a jointed figure in three dimensions, drawn flat.
 *
 * Hips, a spine that bends, shoulders that turn against the hips, elbows, knees and feet are worked out in space (with
 * two-bone reaches for every arm and leg, so that a foot is where the floor says and a hand is on the hat) and then
 * looked at from your seat. That is what lets anyone be seen from behind, from the side or face on, and turn between.
 *
 * Units: one is about a shoulder's width and a bit (the figure's scale); y goes up from the floor they stand on, x to the
 * right and z toward you.
 */

internal class V3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: V3) = V3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: V3) = V3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Float) = V3(x * k, y * k, z * k)
    infix fun dot(o: V3): Float = x * o.x + y * o.y + z * o.z
    val length: Float get() = sqrt(x * x + y * y + z * z)
}

private val UP = V3(0f, 1f, 0f)
private const val RAD = (PI / 180.0).toFloat()

/** The way a [degrees] heading points, and the right hand of it. */
private fun forward(degrees: Float) = V3(sin(degrees * RAD), 0f, -cos(degrees * RAD))
private fun rightOf(degrees: Float) = V3(cos(degrees * RAD), 0f, sin(degrees * RAD))

/** Where the elbow or knee is between [a] and [b], for bones [l1] and [l2], bending toward [pole]. */
private fun bend(a: V3, b: V3, l1: Float, l2: Float, pole: V3): V3 {
    val d = b - a
    val len = d.length.coerceIn(0.05f, (l1 + l2) * 0.999f)
    val dir = if (d.length < 1e-4f) V3(0f, -1f, 0f) else d * (1f / d.length)
    val along = (l1 * l1 - l2 * l2 + len * len) / (2f * len)
    val out = sqrt(max(0f, l1 * l1 - along * along))
    val p = pole - dir * (pole dot dir)
    val pl = p.length
    return a + dir * along + (if (pl < 1e-4f) V3(0f, 0f, 0f) else p * (out / pl))
}

/** What a part is made of; [CrowdDraw] gives each its flat colour. */
internal enum class BodyInk { Hair, Skin, Cloth, Sleeve, Skirt, Leg, Shoe, Prop, Corn, Accent }

/** What they came in: worked out once from who they are. */
internal enum class Outfit { Suit, Coat, Dress, Slacks, Usher }

/** One figure's pose for a frame, everything [CrowdBody] needs. Feet are places on the floor in figure units. */
internal class BodyPose(
    val shape: PatronShape,
    val outfit: Outfit,
    /** 0.92..1.1 how broad they are. */
    val build: Float,
    val headScale: Float,
    val prop: PatronProp,
    /** The tub is empty: it is all over the stairs. */
    val spilt: Boolean,
    val scarf: Boolean,
    /** 1 holds things on the right, -1 on the left. */
    val side: Float,
    val rise: Float,
    val heading: Float,
    val turn: Float,
    val lean: Float,
    val bob: Float,
    val torch: Float,
    /** The whole upper body this much higher (the tall one). */
    val lift: Float,
    val act: PatronAct,
    val step: Float,
    val effort: Float,
    /** The seat they sit on (their hips, over the floor). */
    val seatHip: Float,
    /** Where each foot is (x, the floor's y there going up, z) and how far off the floor; null: nothing below the seat shows. */
    val left: FootAt?,
    val right: FootAt?,
    /** 0..1 how far they have to bend to keep out of the picture. */
    val duck: Float,
    /** Seconds, for what swings by itself. */
    val time: Float,
)

internal class FootAt(val x: Float, val ground: Float, val z: Float, val lift: Float, val heading: Float)

internal const val HIP_UP = 1.45f
private const val SPINE = 0.93f
private const val HEAD_OVER = 0.33f
private const val THIGH = 0.71f
private const val SHIN = 0.68f
private const val UPPER_ARM = 0.50f
private const val FOREARM = 0.50f
/** What lies further from you is seen a little higher: the hall is looked at from over the seats. */
internal const val TILT = 0.2f

/** The joints that decide how tall a pose is. */
internal class Frame3(
    val hips: V3, val spine: V3, val neck: V3, val head: V3,
    val fwd: V3, val right: V3, val headYaw: Float,
) {
    val headFwd = forward(headYaw)
    val headRight = rightOf(headYaw)
}

internal fun frameOf(p: BodyPose, duck: Float): Frame3 {
    val fwd = forward(p.heading)
    val right = rightOf(p.heading)
    val rise = p.rise.coerceIn(0f, 1f) * (1f - 0.42f * duck)
    val stand = HIP_UP - 0.03f * p.effort
    val swing = p.step
    val hipY = p.seatHip + (stand - p.seatHip) * rise + p.lift + p.bob * 0.42f +
        0.028f * p.effort * cos(2f * PI.toFloat() * swing) - 0.12f * p.act.trip
    // Over the foot that is down.
    val sway = -0.045f * p.effort * cos(PI.toFloat() * swing)
    val crouch = if (p.left != null) (1f - p.rise).coerceIn(0f, 0.5f) else 0f
    val pitch = (4f * p.effort + 62f * duck + 34f * p.act.trip + 30f * p.act.bow + 62f * crouch - 7f * p.act.stretch).coerceAtMost(78f) * RAD
    val side = p.lean * 10f * RAD
    val spine = (UP * cos(pitch) + fwd * sin(pitch)) * cos(side) + right * sin(side)
    val hips = V3(0f, hipY, 0f) + right * sway - fwd * (0.16f * sin(pitch))
    val neck = hips + spine * SPINE
    // The head stays more upright than the back.
    val up = UP * 0.55f + spine * 0.45f
    val head = neck + up * (HEAD_OVER / up.length) + fwd * 0.03f
    return Frame3(hips, spine, neck, head, fwd, right, p.heading + p.turn.coerceIn(-1f, 1f) * 62f)
}

/** From the middle of the head to the top of the hair or hat. */
internal fun headTop(shape: PatronShape, hatOff: Float): Float = when (shape) {
    PatronShape.Hat -> if (hatOff > 0.2f) 0.25f else 0.38f
    PatronShape.Bun -> 0.32f
    PatronShape.Beanie, PatronShape.Hood -> 0.3f
    else -> 0.26f
}

/** The figure's flat outlines for one pose, reused from person to person. Build, then draw [parts] in order. */
internal class CrowdBody {
    class Part(val path: Path) {
        var ink = BodyInk.Cloth
    }

    private val pool = ArrayList<Part>()
    var count = 0
        private set
    /** Every part as one, for the lit edge and the shadow. */
    val outline = Path()
    /** The hand that holds the torch, on the figure's plane. */
    var torchHand = Offset.Zero
        private set

    fun part(i: Int): Part = pool[i]

    private lateinit var pen: Path

    private fun begin(ink: BodyInk): Path {
        if (count == pool.size) pool.add(Part(Path()))
        val part = pool[count++]
        part.path.rewind()
        part.ink = ink
        pen = part.path
        return part.path
    }

    private fun sx(p: V3) = p.x
    private fun sy(p: V3) = -p.y + p.z * TILT

    // Every outline goes round the same way, so that parts joined in one path never cancel each other out.

    private fun limb(a: V3, ra: Float, b: V3, rb: Float) = capsule(sx(a), sy(a), ra, sx(b), sy(b), rb)

    private fun capsule(ax: Float, ay: Float, ra: Float, bx: Float, by: Float, rb: Float) {
        var dx = bx - ax
        var dy = by - ay
        val l = hypot(dx, dy)
        if (l < 1e-4f) { dx = 0f; dy = 1f } else { dx /= l; dy /= l }
        val nx = -dy
        val ny = dx
        val k = 1.3333f
        with(pen) {
            moveTo(ax - nx * ra, ay - ny * ra)
            lineTo(bx - nx * rb, by - ny * rb)
            cubicTo(bx - nx * rb + dx * rb * k, by - ny * rb + dy * rb * k, bx + nx * rb + dx * rb * k, by + ny * rb + dy * rb * k, bx + nx * rb, by + ny * rb)
            lineTo(ax + nx * ra, ay + ny * ra)
            cubicTo(ax + nx * ra - dx * ra * k, ay + ny * ra - dy * ra * k, ax - nx * ra - dx * ra * k, ay - ny * ra - dy * ra * k, ax - nx * ra, ay - ny * ra)
            close()
        }
    }

    private fun oval(cx: Float, cy: Float, rx: Float, ry: Float, tilt: Float = 0f) {
        val c = cos(tilt)
        val s = sin(tilt)
        fun px(x: Float, y: Float) = cx + x * c - y * s
        fun py(x: Float, y: Float) = cy + x * s + y * c
        val k = 0.5523f
        with(pen) {
            moveTo(px(-rx, 0f), py(-rx, 0f))
            cubicTo(px(-rx, -ry * k), py(-rx, -ry * k), px(-rx * k, -ry), py(-rx * k, -ry), px(0f, -ry), py(0f, -ry))
            cubicTo(px(rx * k, -ry), py(rx * k, -ry), px(rx, -ry * k), py(rx, -ry * k), px(rx, 0f), py(rx, 0f))
            cubicTo(px(rx, ry * k), py(rx, ry * k), px(rx * k, ry), py(rx * k, ry), px(0f, ry), py(0f, ry))
            cubicTo(px(-rx * k, ry), py(-rx * k, ry), px(-rx, ry * k), py(-rx, ry * k), px(-rx, 0f), py(-rx, 0f))
            close()
        }
    }

    /** A smooth outline up the left side and down the right; [n] levels from the bottom in [lx], [rx], [ly], [ry]. */
    private val lx = FloatArray(12)
    private val rx = FloatArray(12)
    private val ly = FloatArray(12)
    private val ry = FloatArray(12)

    private fun hull(n: Int) {
        with(pen) {
            moveTo(lx[0], ly[0])
            for (i in 1 until n) curve(lx, ly, i - 1, i, n)
            lineTo(rx[n - 1], ry[n - 1])
            for (i in n - 2 downTo 0) curve(rx, ry, i + 1, i, n)
            close()
        }
    }

    private fun Path.curve(xs: FloatArray, ys: FloatArray, i: Int, j: Int, n: Int) {
        val d = j - i
        val h = (i - d).coerceIn(0, n - 1)
        val m = (j + d).coerceIn(0, n - 1)
        cubicTo(
            xs[i] + (xs[j] - xs[h]) / 6f, ys[i] + (ys[j] - ys[h]) / 6f,
            xs[j] - (xs[m] - xs[i]) / 6f, ys[j] - (ys[m] - ys[i]) / 6f,
            xs[j], ys[j],
        )
    }

    fun build(p: BodyPose) {
        count = 0
        outline.rewind()
        val f = frameOf(p, p.duck)
        val away = -f.fwd.z // 1: seen from behind; -1: face on
        val wave = sin(PI.toFloat() * p.step) * p.effort

        // ---- behind the body: what is on its far side ----
        val hairBehind = f.headFwd.z > 0.1f
        if (hairBehind) hairAtTheBack(p, f)

        val arms = ArrayList<() -> Unit>(2)
        val farArms = ArrayList<() -> Unit>(2)
        val twist = -0.16f * wave
        for (s in intArrayOf(-1, 1)) {
            val sideF = s.toFloat()
            val shoulder = f.hips + f.spine * (SPINE - 0.12f) + f.right * (sideF * 0.315f * p.build) + f.fwd * (sideF * twist)
            val hand = handOf(p, f, shoulder, sideF, wave)
            val elbow = elbowOf(p, f, shoulder, hand, sideF)
            val draw = {
                val wide = if (p.outfit == Outfit.Dress) 0.86f else 1f
                begin(BodyInk.Sleeve)
                limb(shoulder, 0.105f * wide * p.build, elbow, 0.08f * wide)
                limb(elbow, 0.08f * wide, hand + (elbow - hand) * 0.12f, 0.06f * wide)
                val holds = sideF == p.side
                if (holds) props(p, f, hand)
                begin(BodyInk.Skin)
                oval(sx(hand), sy(hand), 0.06f, 0.066f)
                if (!holds) hatInHand(p, f, hand)
            }
            // An arm whose elbow and hand are further from you than the chest goes behind it.
            val depth = (elbow.z + hand.z) * 0.5f - (f.hips.z + f.spine.z * 0.6f)
            if (depth < -0.02f || (abs(away) < 0.6f && f.right.z * sideF < 0f)) farArms.add(draw) else arms.add(draw)
            if (sideF == -p.side || p.prop == PatronProp.None) torchHand = Offset(sx(hand), sy(hand))
        }

        // ---- legs, the further one first ----
        val kneeL = p.left?.let { knee(p, f, it, -1f) }
        val kneeR = p.right?.let { knee(p, f, it, 1f) }
        for (d in farArms) d()
        if (p.left != null && p.right != null && kneeL != null && kneeR != null) {
            val leftFirst = p.left.z < p.right.z
            if (leftFirst) { leg(p, f, p.left, kneeL, -1f); leg(p, f, p.right, kneeR, 1f) }
            else { leg(p, f, p.right, kneeR, 1f); leg(p, f, p.left, kneeL, -1f) }
            skirt(p, f, kneeL, kneeR, wave)
        }

        // ---- the body and the head ----
        neck(p, f)
        torso(p, f)
        if (p.scarf) scarf(p, f, wave)
        head(p, f, wave, hairBehind)
        for (d in arms) d()

        for (i in 0 until count) outline.addPath(pool[i].path)
    }

    // ---- arms ----

    private fun lerp(a: V3, b: V3, t: Float): V3 = a + (b - a) * t

    internal fun handOf(p: BodyPose, f: Frame3, shoulder: V3, side: Float, wave: Float): V3 {
        val out = f.right * side
        val holds = side == p.side && p.prop != PatronProp.None && p.prop != PatronProp.Phone
        val seated = 1f - p.rise.coerceIn(0f, 1f)
        val mouth = f.head + f.headFwd * 0.22f - UP * 0.08f
        // Hanging: swinging against the legs. In the lap once they sit.
        val swing = -side * wave
        val hang = shoulder + out * 0.07f - UP * (0.93f - 0.06f * abs(swing)) + f.fwd * (0.06f + 0.33f * swing)
        val lap = shoulder - UP * 0.72f + f.fwd * 0.42f - out * 0.12f
        var hand = lerp(hang, lap, seated)
        if (holds) {
            // In front of them on the way in; up beside the shoulder in the seat, where it can be got at.
            val carried = shoulder - UP * 0.44f + f.fwd * 0.42f - out * 0.02f
            val high = shoulder + UP * 0.0f + f.fwd * 0.2f + out * 0.14f
            hand = lerp(carried, high, seated)
            if (p.prop == PatronProp.Drink) hand = lerp(hand, mouth - UP * 0.12f, p.act.bite)
        } else if (p.prop == PatronProp.Popcorn && p.act.bite > 0f) {
            hand = lerp(hand, mouth, p.act.bite)
        }
        if (p.torch > 0f && side == -p.side) hand = lerp(hand, shoulder - UP * 0.42f + f.fwd * 0.5f, p.torch)
        val a = p.act
        if (a.clap > 0f && !holds) {
            val apart = 0.05f + 0.2f * a.clapOpen
            hand = lerp(hand, f.neck - UP * 0.1f + f.fwd * 0.42f + out * apart, a.clap)
        }
        if (a.hands > 0f && !holds) hand = lerp(hand, f.head + f.fwd * 0.16f + out * 0.2f - UP * 0.02f, a.hands)
        if (a.stretch > 0f && !holds) hand = lerp(hand, f.head - f.fwd * 0.12f + out * 0.1f, a.stretch)
        if (a.trip > 0f) hand = lerp(hand, shoulder + f.fwd * 0.6f + out * 0.36f + UP * 0.02f, a.trip)
        if (a.point > 0f && f.right.x * side < 0f) hand = lerp(hand, shoulder + V3(-0.85f, -0.22f, 0.25f), a.point)
        if (p.outfit == Outfit.Usher && a.point <= 0f && p.effort <= 0f) hand = shoulder - UP * 0.72f - f.fwd * 0.2f - out * 0.26f
        // Hat off: up to the brim, then down onto the knee.
        if (p.shape == PatronShape.Hat && !holds && side == -p.side && a.hatOff > 0f && a.hatOff < 1f) {
            val brim = f.head + UP * 0.1f + out * 0.24f + f.fwd * 0.05f
            hand = if (a.hatOff < HAT_LIFTS) lerp(hand, brim, a.hatOff / HAT_LIFTS)
            else lerp(brim, hand, ease((a.hatOff - HAT_LIFTS) / (1f - HAT_LIFTS)))
        }
        return hand
    }

    private fun ease(v: Float): Float { val u = v.coerceIn(0f, 1f); return u * u * (3f - 2f * u) }

    internal fun elbowOf(p: BodyPose, f: Frame3, shoulder: V3, hand: V3, side: Float): V3 =
        bend(shoulder, hand, UPPER_ARM, FOREARM, elbowPole(p, f, side))

    private fun elbowPole(p: BodyPose, f: Frame3, side: Float): V3 {
        val a = p.act
        val wide = max(max(a.clap * 0.25f, a.hands), max(a.stretch, a.trip))
        val rest = f.right * (side * (0.35f + 1.2f * wide)) - f.fwd * (0.8f - 0.7f * wide) - UP * (0.5f - 0.4f * wide)
        // To the mouth or the hat (Nick, Dec 25): only the forearm comes up. The elbow stays low, in front of the ribs and a
        // little out; it was turned out and back before, which put it beside the head.
        val eats = when (p.prop) { PatronProp.Drink -> side == p.side; PatronProp.Popcorn -> side == -p.side; else -> false }
        val brim = if (p.shape == PatronShape.Hat && side == -p.side && a.hatOff > 0f && a.hatOff < 1f) ease(min(a.hatOff / HAT_LIFTS, (1f - a.hatOff) / (1f - HAT_LIFTS)) * 2f) else 0f
        val up = max(if (eats) ease(a.bite * 2f) else 0f, brim)
        return lerp(rest, f.right * (side * 0.5f) + f.fwd * 0.05f - UP, up)
    }

    // ---- legs ----

    private fun ankle(foot: FootAt): V3 = V3(foot.x, foot.ground + foot.lift + 0.1f, foot.z)

    private fun hipOf(f: Frame3, side: Float): V3 = f.hips + f.right * (side * 0.125f) - UP * 0.02f

    /** The heel comes up as the body goes ahead of the foot. */
    private fun heel(f: Frame3, foot: FootAt): Float {
        val ahead = (f.hips - V3(foot.x, 0f, foot.z)) dot forward(foot.heading)
        return ((ahead - 0.12f) * 0.42f).coerceIn(0f, 0.17f) + foot.lift * 0.25f
    }

    private fun knee(p: BodyPose, f: Frame3, foot: FootAt, side: Float): V3 {
        val toes = forward(foot.heading)
        return bend(hipOf(f, side), ankle(foot) + UP * heel(f, foot), THIGH, SHIN, toes * 0.75f + f.fwd * 0.45f)
    }

    private fun leg(p: BodyPose, f: Frame3, foot: FootAt, knee: V3, side: Float) {
        val up = heel(f, foot)
        val toes = forward(foot.heading)
        // A leg that cannot reach leaves its foot on the floor and stretches: never a gap.
        val ankle = ankle(foot) + UP * up
        val bare = p.outfit == Outfit.Dress
        begin(if (bare) BodyInk.Skin else BodyInk.Leg)
        val w = if (bare) 0.8f else 1f
        limb(hipOf(f, side), 0.15f * w, knee, 0.105f * w)
        limb(knee, 0.105f * w, ankle, (if (bare) 0.05f else 0.078f))
        begin(BodyInk.Shoe)
        val heelAt = ankle - UP * (0.045f + 0.0f * up) - toes * 0.05f
        val toeAt = V3(ankle.x, foot.ground + foot.lift * 0.8f + 0.045f, ankle.z) + toes * 0.2f
        limb(heelAt, 0.062f, toeAt, 0.05f)
    }

    /** A skirt or the tails of a coat: from the waist round both knees, swinging a little behind them. */
    private fun skirt(p: BodyPose, f: Frame3, kneeL: V3, kneeR: V3, wave: Float) {
        val long = when (p.outfit) { Outfit.Dress -> 1f; Outfit.Coat -> 0.82f; Outfit.Suit, Outfit.Usher -> 0.2f; Outfit.Slacks -> return }
        begin(if (p.outfit == Outfit.Dress) BodyInk.Skirt else BodyInk.Cloth)
        val b = p.build
        val flare = if (p.outfit == Outfit.Dress) 0.15f else 0.1f
        val swish = f.right * (-0.035f * wave)
        val levels = 5
        for (i in 0 until levels) {
            // From the hem up to the waist.
            val u = 1f - i / (levels - 1f)
            val d = u * long
            val mid = lerp(f.hips + f.spine * 0.28f, (kneeL + kneeR) * 0.5f - UP * 0.16f, d) + swish * (u * u)
            val waist = if (p.outfit == Outfit.Dress) 0.222f else 0.272f
            val half = hypot(f.right.x * (waist + 0.05f * min(1f, 3f * u)), f.fwd.x * 0.2f) * b + flare * d * d
            // Never inside a knee.
            val reach = d * d * 0.9f
            val l = min(mid.x - half, mid.x + (min(kneeL.x, kneeR.x) - 0.11f - mid.x) * reach)
            val r = max(mid.x + half, mid.x + (max(kneeL.x, kneeR.x) + 0.11f - mid.x) * reach)
            lx[i] = l; rx[i] = r
            val y = sy(mid)
            ly[i] = y; ry[i] = y
        }
        hull(levels)
    }

    // ---- the body ----

    private fun torso(p: BodyPose, f: Frame3) {
        val slim = p.outfit == Outfit.Dress
        begin(if (slim) BodyInk.Skirt else BodyInk.Cloth)
        val b = p.build
        val n = TORSO_U.size
        val s = f.spine
        // Across the body on the screen, whichever way it is turned, leaning with the spine.
        val len = max(0.25f, hypot(s.x, s.y - s.z * TILT))
        val ax = (s.y - s.z * TILT) / len
        val ay = s.x / len
        for (i in 0 until n) {
            val c = f.hips + s * TORSO_U[i]
            val wide = (if (slim) TORSO_W_SLIM[i] else TORSO_W[i]) * b
            val deep = TORSO_D[i] * b
            val half = hypot(f.right.x * wide, f.fwd.x * deep)
            lx[i] = sx(c) - half * ax; ly[i] = sy(c) - half * ay
            rx[i] = sx(c) + half * ax; ry[i] = sy(c) + half * ay
        }
        hull(n)
        // The round of the back, when it is bent over away from you or toward you.
        val stoop = hypot(s.z, 0f)
        if (stoop > 0.4f) {
            val c = f.hips + s * 0.62f
            oval(sx(c), sy(c), hypot(f.right.x * (if (slim) 0.25f else 0.29f), f.fwd.x * 0.22f) * b, 0.1f + 0.24f * stoop)
        }
    }

    private fun neck(p: BodyPose, f: Frame3) {
        begin(BodyInk.Skin)
        limb(f.neck - f.spine * 0.02f, 0.085f, f.head - UP * 0.1f - f.headFwd * 0.02f, 0.078f)
    }

    /**
     * A knitted scarf (Nick, Dec 25: one round end down the back did not read as one): two folds round the neck, and two flat ends
     * down the back, one longer than the other, square, striped and fringed.
     */
    private fun scarf(p: BodyPose, f: Frame3, wave: Float) {
        val c = f.neck + f.spine * 0.02f
        val drift = p.effort * (0.1f + 0.04f * sin(p.time * 5f))
        fun end(across: Float, long: Float, late: Float) {
            val sway = 0.03f * wave * late
            val root = c - f.fwd * 0.12f + f.right * across
            val mid = root - UP * (long * 0.5f) - f.fwd * (0.07f + drift * 0.4f) + f.right * (across * 0.3f + sway * 0.5f)
            val tip = root - UP * (long - drift * 0.3f) - f.fwd * (0.06f + drift) + f.right * (across * 0.6f + sway)
            begin(BodyInk.Accent)
            strip(root, 0.062f, mid, 0.074f)
            strip(mid, 0.074f, tip, 0.086f)
            // The fringe: threads with air between them.
            val dx = sx(tip) - sx(mid)
            val dy = sy(tip) - sy(mid)
            val l = hypot(dx, dy).coerceAtLeast(1e-4f)
            for (k in -2..2) {
                val ox = -dy / l * 0.036f * k
                val oy = dx / l * 0.036f * k
                quad(sx(tip) + ox - dx / l * 0.01f, sy(tip) + oy - dy / l * 0.01f, 0.011f, sx(tip) + ox * 1.1f + dx / l * 0.06f, sy(tip) + oy * 1.1f + dy / l * 0.06f, 0.009f)
            }
            begin(BodyInk.Leg)
            strip(lerp(mid, tip, 0.5f), 0.08f, lerp(mid, tip, 0.6f), 0.081f)
            strip(lerp(mid, tip, 0.74f), 0.082f, lerp(mid, tip, 0.84f), 0.084f)
        }
        end(0.075f, 0.62f, 1f)
        end(-0.065f, 0.46f, 0.6f)
        // Round the neck, the upper fold a little askew over the lower one.
        val wide = hypot(f.right.x * 0.185f, f.fwd.x * 0.165f)
        begin(BodyInk.Accent)
        oval(sx(c), sy(c) + 0.035f, wide, 0.066f, -0.06f)
        begin(BodyInk.Leg)
        oval(sx(c), sy(c) - 0.012f, wide * 0.93f, 0.05f, 0.07f)
        begin(BodyInk.Accent)
        oval(sx(c), sy(c) - 0.032f, wide * 0.92f, 0.054f, 0.07f)
    }

    /** A flat piece with square ends, [wa] and [wb] half as wide, on the screen's own plane. */
    private fun strip(a: V3, wa: Float, b: V3, wb: Float) = quad(sx(a), sy(a), wa, sx(b), sy(b), wb)

    private fun quad(ax: Float, ay: Float, wa: Float, bx: Float, by: Float, wb: Float) {
        val l = hypot(bx - ax, by - ay)
        if (l < 1e-4f) return
        val nx = -(by - ay) / l
        val ny = (bx - ax) / l
        with(pen) {
            moveTo(ax - nx * wa, ay - ny * wa)
            lineTo(bx - nx * wb, by - ny * wb)
            lineTo(bx + nx * wb, by + ny * wb)
            lineTo(ax + nx * wa, ay + ny * wa)
            close()
        }
    }

    // ---- the head ----

    /** An egg of a head part, seen whichever way the head is turned: [r] right, [u] up, [d] forward of the middle. */
    private fun egg(p: BodyPose, f: Frame3, r: Float, u: Float, d: Float, a: Float, b: Float, c: Float) {
        val k = p.headScale
        val m = f.head + f.headRight * (r * k) + UP * (u * k) + f.headFwd * (d * k)
        oval(sx(m), sy(m), hypot(f.headRight.x * a, f.headFwd.x * c) * k, b * k)
    }

    private fun at(p: BodyPose, f: Frame3, r: Float, u: Float, d: Float): V3 =
        f.head + (f.headRight * r + UP * u + f.headFwd * d) * p.headScale

    /** Hair that hangs down the back: in front of the shoulders from behind, behind them face on. */
    private fun hairAtTheBack(p: BodyPose, f: Frame3) {
        when (p.shape) {
            PatronShape.Long -> {
                begin(BodyInk.Hair)
                longHair(p, f)
            }
            PatronShape.Ponytail -> {
                begin(BodyInk.Hair)
                tail(p, f)
            }
            else -> Unit
        }
    }

    private fun longHair(p: BodyPose, f: Frame3) {
        val sway = 0.03f * sin(p.time * 2.2f) * p.effort + 0.05f * sin(PI.toFloat() * p.step) * p.effort
        // Down over the shoulders, a little wider at the ends.
        for (i in 0 until HAIR_U.size) {
            val down = 1f - i / (HAIR_U.size - 1f)
            val c = at(p, f, sway * down, HAIR_U[i], -0.035f - 0.05f * down)
            val half = hypot(f.headRight.x * HAIR_W[i], f.headFwd.x * HAIR_W[i] * 0.72f) * p.headScale
            lx[i] = sx(c) - half; rx[i] = sx(c) + half
            ly[i] = sy(c); ry[i] = sy(c)
        }
        hull(HAIR_U.size)
    }

    private fun tail(p: BodyPose, f: Frame3) {
        val swing = 0.13f * sin(PI.toFloat() * p.step) * p.effort
        val root = at(p, f, 0f, 0.05f, -0.19f)
        val mid = at(p, f, swing * 0.5f, -0.12f, -0.23f)
        val end = at(p, f, swing, -0.35f, -0.17f)
        limb(root, 0.045f, mid, 0.07f)
        limb(mid, 0.07f, end, 0.022f)
    }

    private fun head(p: BodyPose, f: Frame3, wave: Float, hairBehind: Boolean) {
        val toward = f.headFwd.z // how much of the face shows
        val profile = f.headFwd.x
        val shape = p.shape
        val hatOn = shape == PatronShape.Hat && p.act.hatOff < HAT_LIFTS
        val hooded = shape == PatronShape.Hood
        val hairless = shape == PatronShape.Bald

        fun ears(size: Float) {
            if (hooded || shape == PatronShape.Long || size <= 0f) return
            egg(p, f, -0.158f, -0.02f, -0.01f, 0.022f, 0.05f * size, 0.03f * size)
            egg(p, f, 0.158f, -0.02f, -0.01f, 0.022f, 0.05f * size, 0.03f * size)
        }

        fun skull() {
            begin(BodyInk.Skin)
            egg(p, f, 0f, -0.015f, 0.005f, 0.148f, 0.2f, 0.165f)
            egg(p, f, 0f, -0.1f, 0.05f, 0.105f, 0.115f, 0.12f)
            ears(1f)
        }

        // The face itself, on the front of the head: it comes round from the edge as they turn to you.
        fun face() {
            val g = ease((toward + 0.85f) / 0.75f)
            if (g <= 0f) return
            begin(BodyInk.Skin)
            egg(p, f, 0f, -0.03f, 0.145f - 0.09f * g, 0.05f + 0.092f * g, 0.13f + 0.055f * g, 0.02f + 0.085f * g)
            egg(p, f, 0f, -0.1f, 0.12f - 0.065f * g, 0.03f + 0.075f * g, 0.115f, 0.04f + 0.075f * g)
            if (abs(profile) > 0.12f) {
                val tip = at(p, f, 0f, -0.035f, 0.205f)
                val top = at(p, f, 0f, 0.055f, 0.15f)
                val under = at(p, f, 0f, -0.075f, 0.155f)
                limb(top, 0.018f, tip, 0.024f)
                limb(tip, 0.024f, under, 0.02f)
            }
            // Over the hair only once the face is beside them.
            ears(ease((toward + 0.3f) / 0.3f))
        }

        fun hair() {
            when (shape) {
                PatronShape.Bald -> {
                    // What is left of it, round the back from ear to ear, with the crown bare over it.
                    begin(BodyInk.Hair)
                    egg(p, f, 0f, -0.04f, -0.035f, 0.166f, 0.13f, 0.15f)
                    begin(BodyInk.Skin)
                    egg(p, f, 0f, 0.07f, -0.005f, 0.152f, 0.138f, 0.162f)
                }
                PatronShape.Curly -> {
                    begin(BodyInk.Hair)
                    curls(p, f)
                }
                PatronShape.Hood -> {
                    begin(BodyInk.Cloth)
                    egg(p, f, 0f, 0f, -0.05f, 0.225f, 0.28f, 0.2f)
                    limb(at(p, f, 0f, -0.08f, -0.06f), 0.2f, f.neck - f.spine * 0.06f, 0.25f)
                }
                PatronShape.Long -> {
                    begin(BodyInk.Hair)
                    egg(p, f, 0f, 0.035f, -0.03f, 0.178f, 0.203f, 0.178f)
                    if (!hairBehind) longHair(p, f)
                }
                else -> {
                    begin(BodyInk.Hair)
                    val tight = if (shape == PatronShape.Bun || shape == PatronShape.Ponytail) 0.95f else 1f
                    egg(p, f, 0f, 0.035f, -0.03f, 0.172f * tight, 0.2f * tight, 0.172f * tight)
                    // Down the nape.
                    egg(p, f, 0f, -0.07f, -0.07f, 0.135f * tight, 0.1f, 0.1f)
                    if (shape == PatronShape.Bun) egg(p, f, 0f, 0.225f, -0.075f, 0.088f, 0.082f, 0.088f)
                    if (shape == PatronShape.Ponytail && !hairBehind) tail(p, f)
                    if (shape == PatronShape.Kid) { egg(p, f, -0.05f, 0.22f, 0f, 0.05f, 0.035f, 0.05f); egg(p, f, 0.04f, 0.225f, 0.02f, 0.04f, 0.035f, 0.04f) }
                }
            }
        }

        skull()
        hair()
        face()
        if (toward > -0.2f && !hairless && !hooded) {
            // The hairline over the forehead.
            begin(BodyInk.Hair)
            egg(p, f, 0f, 0.145f, 0.035f, 0.146f, 0.07f, 0.115f)
            if (shape == PatronShape.Curly) { egg(p, f, -0.09f, 0.15f, 0.07f, 0.07f, 0.06f, 0.06f); egg(p, f, 0.08f, 0.16f, 0.07f, 0.075f, 0.06f, 0.06f) }
        }
        if (hatOn) {
            val lift = ease(((p.act.hatOff - HAT_LIFTS * 0.8f) / (HAT_LIFTS * 0.2f)).coerceIn(0f, 1f)) * 0.08f
            val c = at(p, f, 0f, 0.085f + lift, 0.0f)
            hat(sx(c), sy(c), p.headScale, f.headRight.x)
        }
        when {
            p.outfit == Outfit.Usher -> pillbox(p, f)
            shape == PatronShape.Cap || shape == PatronShape.Beanie -> {
                begin(BodyInk.Cloth)
                egg(p, f, 0f, 0.1f, -0.015f, 0.185f, 0.165f, 0.185f)
                if (shape == PatronShape.Cap) limb(at(p, f, 0f, 0.07f, 0.1f), 0.03f, at(p, f, 0f, 0.055f, 0.29f), 0.024f)
            }
        }
    }

    /** The usher's pillbox hat: straight sides, a flat top seen a little from above, a dark band, a button and a chin strap. */
    private fun pillbox(p: BodyPose, f: Frame3) {
        val k = p.headScale
        val lo = at(p, f, 0.015f, 0.105f, -0.01f)
        val hi = at(p, f, 0.035f, 0.265f, -0.015f)
        // The strap runs from under the hat, before the ear, round the chin: seen from the side and from the front.
        if (f.headFwd.z > -0.5f) {
            begin(BodyInk.Leg)
            for (s in intArrayOf(-1, 1)) if (f.headRight.z * s > -0.35f) {
                val ear = at(p, f, 0.15f * s, 0.08f, 0.05f)
                val jaw = at(p, f, 0.125f * s, -0.12f, 0.08f)
                limb(ear, 0.009f * k, jaw, 0.009f * k)
                limb(jaw, 0.009f * k, at(p, f, 0.02f * s, -0.205f, 0.1f), 0.009f * k)
            }
        }
        fun drum(ax: Float, ay: Float, aw: Float, bx: Float, by: Float, bw: Float, round: Float) {
            with(pen) {
                moveTo(ax + aw, ay)
                cubicTo(ax + aw * 0.6f, ay + round, ax - aw * 0.6f, ay + round, ax - aw, ay)
                lineTo(bx - bw, by)
                lineTo(bx + bw, by)
                close()
            }
        }
        val wide = 0.17f * k
        val top = 0.182f * k
        val bx = sx(lo) + (sx(hi) - sx(lo)) * 0.3f
        val by = sy(lo) + (sy(hi) - sy(lo)) * 0.3f
        begin(BodyInk.Accent)
        drum(sx(lo), sy(lo), wide, sx(hi), sy(hi), top, 0.045f * k)
        oval(sx(hi), sy(hi), top, 0.036f * k)
        begin(BodyInk.Leg)
        drum(sx(lo), sy(lo), wide * 1.01f, bx, by, wide * 1.03f, 0.045f * k)
        // The rim of the flat top, and its button.
        begin(BodyInk.Leg)
        oval(sx(hi), sy(hi), top * 0.93f, 0.025f * k)
        begin(BodyInk.Accent)
        oval(sx(hi), sy(hi) - 0.002f, top * 0.88f, 0.021f * k)
        oval(sx(hi), sy(hi) - 0.024f * k, 0.022f * k, 0.018f * k)
    }

    private fun curls(p: BodyPose, f: Frame3) {
        val c = at(p, f, 0f, 0.035f, -0.03f)
        val k = p.headScale
        val n = 72
        with(pen) {
            for (j in 0 until n) {
                val t = j / n.toFloat() * 2f * PI.toFloat()
                val rr = (0.212f + 0.017f * sin(9 * t) + 0.0077f * sin(17 * t + 1.3f)) * k
                val x = sx(c) + sin(t) * rr * 1.06f
                val y = sy(c) - cos(t) * rr
                if (j == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
    }

    /** A felt hat with its middle at the band; [k] its size. */
    private fun hat(x: Float, y: Float, k: Float, across: Float) {
        begin(BodyInk.Hair)
        with(pen) {
            moveTo(x - 0.315f * k, y - 0.03f * k)
            cubicTo(x - 0.25f * k, y - 0.02f * k, x - 0.19f * k, y - 0.045f * k, x - 0.172f * k, y - 0.06f * k)
            cubicTo(x - 0.18f * k, y - 0.17f * k, x - 0.155f * k, y - 0.27f * k, x - 0.10f * k, y - 0.285f * k)
            cubicTo(x - 0.05f * k, y - 0.297f * k, x - 0.03f * k, y - 0.262f * k, x, y - 0.264f * k)
            cubicTo(x + 0.03f * k, y - 0.262f * k, x + 0.05f * k, y - 0.297f * k, x + 0.10f * k, y - 0.285f * k)
            cubicTo(x + 0.155f * k, y - 0.27f * k, x + 0.18f * k, y - 0.17f * k, x + 0.172f * k, y - 0.06f * k)
            cubicTo(x + 0.19f * k, y - 0.045f * k, x + 0.25f * k, y - 0.02f * k, x + 0.315f * k, y - 0.03f * k)
            cubicTo(x + 0.29f * k, y + 0.045f * k, x + 0.15f * k, y + 0.07f * k, x, y + 0.07f * k)
            cubicTo(x - 0.15f * k, y + 0.07f * k, x - 0.29f * k, y + 0.045f * k, x - 0.315f * k, y - 0.03f * k)
            close()
        }
        begin(BodyInk.Leg)
        with(pen) {
            moveTo(x - 0.174f * k, y - 0.045f * k)
            lineTo(x - 0.176f * k, y - 0.095f * k)
            cubicTo(x - 0.10f * k, y - 0.08f * k, x + 0.10f * k, y - 0.08f * k, x + 0.176f * k, y - 0.095f * k)
            lineTo(x + 0.174f * k, y - 0.045f * k)
            cubicTo(x + 0.10f * k, y - 0.028f * k, x - 0.10f * k, y - 0.028f * k, x - 0.174f * k, y - 0.045f * k)
            close()
        }
    }

    /** On its way from the head to the knee, and there. */
    private fun hatInHand(p: BodyPose, f: Frame3, hand: V3) {
        if (p.shape != PatronShape.Hat || p.act.hatOff < HAT_LIFTS) return
        val c = hand - f.right * (-p.side * 0.2f)
        hat(sx(c), sy(c) + 0.02f, 0.95f, f.right.x)
    }

    // ---- what they carry ----

    private fun props(p: BodyPose, f: Frame3, hand: V3) {
        val x = sx(hand)
        val y = sy(hand)
        when (p.prop) {
            PatronProp.Popcorn -> {
                begin(BodyInk.Prop)
                with(pen) { moveTo(x - 0.095f, y + 0.09f); lineTo(x - 0.125f, y - 0.15f); lineTo(x + 0.125f, y - 0.15f); lineTo(x + 0.095f, y + 0.09f); close() }
                if (!p.spilt) {
                    begin(BodyInk.Corn)
                    oval(x - 0.1f, y - 0.165f, 0.045f, 0.038f)
                    oval(x - 0.05f, y - 0.19f, 0.046f, 0.042f)
                    oval(x + 0.005f, y - 0.2f, 0.048f, 0.044f)
                    oval(x + 0.058f, y - 0.185f, 0.046f, 0.04f)
                    oval(x + 0.1f, y - 0.163f, 0.042f, 0.036f)
                }
            }
            PatronProp.Drink -> {
                begin(BodyInk.Corn)
                with(pen) { moveTo(x - 0.05f, y + 0.12f); lineTo(x - 0.068f, y - 0.12f); lineTo(x + 0.068f, y - 0.12f); lineTo(x + 0.05f, y + 0.12f); close() }
                begin(BodyInk.Prop)
                oval(x, y - 0.122f, 0.076f, 0.022f)
                capsule(x + 0.005f, y - 0.12f, 0.009f, x + 0.04f, y - 0.29f, 0.009f)
            }
            else -> Unit
        }
    }

    fun bounds(): Rect = outline.getBounds()

    private companion object {
        /** Up to here the hand is on its way to the hat; from here the hat is in it. */
        const val HAT_LIFTS = 0.35f
        val HAIR_U = floatArrayOf(-0.50f, -0.46f, -0.3f, -0.12f, 0.05f)
        val HAIR_W = floatArrayOf(0.14f, 0.2f, 0.196f, 0.178f, 0.174f)
        val TORSO_U = floatArrayOf(-0.13f, 0f, 0.26f, 0.52f, 0.74f, 0.85f, 0.92f, 0.99f, 1.04f)
        val TORSO_W = floatArrayOf(0.29f, 0.3f, 0.285f, 0.315f, 0.36f, 0.365f, 0.31f, 0.18f, 0.085f)
        val TORSO_W_SLIM = floatArrayOf(0.27f, 0.27f, 0.222f, 0.262f, 0.315f, 0.325f, 0.27f, 0.145f, 0.07f)
        val TORSO_D = floatArrayOf(0.2f, 0.21f, 0.175f, 0.2f, 0.21f, 0.18f, 0.15f, 0.11f, 0.08f)
    }
}
