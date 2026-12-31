package com.nuvio.app.features.music.fanart

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/** All distances are in the Stage's 1920-wide design space. No integration across frames. */
internal object StageDynamics {
    // Minimum jerk at the endpoints of a move, so holds have zero velocity and acceleration.
    fun ease(t: Float): Float {
        val u = t.coerceIn(0f, 1f)
        return (u*u*u*(10f + u*(6f*u - 15f))).coerceIn(0f, 1f)
    }

    // Free fall followed by two progressively smaller arcs. The floor is never penetrated.
    fun fall(t: Float): Float {
        val u = t.coerceAtLeast(0f)
        if (u <= 1f) return u*u
        if (u >= 1.52f) return 1f
        val d = if (u < 1.4f) u - 1f else u - 1.4f
        return 1f - d * ((if (u < 1.4f) .4f else .12f) - d)
    }

    fun contact(ms: Float): Float {
        if (ms <= 0f || ms >= 480f) return 0f
        return exp(-ms * .012f) * sin(ms * .034f) * (1f - ease((ms - 320f) / 160f))
    }

    fun pressure(ms: Long): Float = if (ms <= 0L) ease(1f + ms / 420f) else 1f - ease(ms / 115f)

    data class Flight(val x: Float, val y: Float, val angle: Float, val zoom: Float,
                      val smearX: Float, val smearY: Float)

    fun flight(seed: Int, x: Float, seconds: Float): Flight {
        val t = seconds.coerceIn(0f, 3f)
        val depth = FanartDirector.chance(seed + 170)
        val vx = (x - 960f) * 1.45f + (FanartDirector.chance(seed + 60) - .5f) * 1300f
        val vy = -1150f - 1450f * FanartDirector.chance(seed + 30)
        val speed = exp(-.85f * t)
        val glide = (1f - speed) / .85f
        val zoom = 1f / (1f - (.16f + .53f * depth) * (1f - exp(-2.2f * t)))
        val shutter = .009f * ease(t / .055f)
        return Flight(vx * glide, vy*t + 1700f*t*t,
            (FanartDirector.chance(seed + 90) - .5f) * 620f * glide, zoom,
            (vx * speed * shutter).coerceIn(-22f,22f), ((vy + 3400f*t) * shutter).coerceIn(-22f,22f))
    }

    // Transfer a small impulse only to settled neighbours within the contact radius.
    fun transfer(dx: Float, dy: Float, age: Float): Float {
        if (age <= 0f || age >= 420f || abs(dx) >= 240f || abs(dy) >= 105f) return 0f
        return (1f - abs(dx)/240f) * (1f - abs(dy)/105f) * contact(age - abs(dx)*.29f)
    }
}
