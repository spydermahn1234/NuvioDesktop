package com.nuvio.app.features.music.fanart

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.nuvio.app.features.music.fanart.StageTreatmentProfile.Atmosphere
import kotlin.math.sin

/** Behind words and cutouts. No animation loop, bitmap copies or per-frame random state. */
@Composable
internal fun StageAtmosphere(
    profile: StageTreatmentProfile,
    position: State<Long>,
    story: StageCinema.Plan,
    direction: StageDirection,
    listening: StageListening? = null,
    choreography: StageChoreography.Plan = StageChoreography.Plan(),
) {
    Box(Modifier.fillMaxSize().drawWithCache {
        val w = size.width
        val h = size.height
        val px = w / 1920f
        val ink = Color(profile.light)
        val lines = profile.atmosphere == Atmosphere.Lines
        val wash = Brush.radialGradient(
            listOf(ink, ink.copy(alpha = 0f)),
            center = Offset(if (lines) w * .14f else w * .5f, 0f),
            radius = maxOf(1f, h * .91f)
        )
        onDrawBehind {
            val now = position.value.coerceAtLeast(0L)
            val cue = story.cue(now)
            val energy = cue?.tone(now)?.energy?.coerceIn(0f, 1f) ?: .3f
            val intensity = if (listening == null) 1f else 1f + (listening.frame(now).light - 1f) *
                LivingArtRules.clearance(now, choreography.spans)
            val gain = direction.decor(now) * minOf(1f, (.38f + .62f * energy) * intensity) *
                (now / 1600f).coerceIn(0f, 1f)
            if (gain <= 0f) return@onDrawBehind
            drawRect(wash, alpha = .19f * gain)
            val seconds = now / 1000f
            for (i in 0 until if (lines) 7 else 42) {
                val speed = .7f + (i * 13 % 17) / 23f
                val x = w * ((i * 37 + 2) % 101 / 101f)
                val rate = when (profile.atmosphere) {
                    Atmosphere.Rain -> .46f
                    Atmosphere.Embers -> .11f
                    else -> .036f
                }
                val phase = (seconds * speed * rate + i * .618034f) % 1f
                val opacity = gain * sin(phase * 3.1415927f)
                val y = h * (1f - phase)
                when (profile.atmosphere) {
                    Atmosphere.Rain -> {
                        val start = Offset(x - phase * w * .06f, h * phase)
                        drawLine(ink, start, start + Offset(-3f, 28f) * px, px, alpha = opacity * .29f)
                    }
                    Atmosphere.Lines -> {
                        val edge = w * phase
                        drawLine(ink, Offset(edge, h), Offset(edge * .6f + w * .2f, 0f),
                            px * 2f, alpha = opacity * .18f)
                    }
                    else -> {
                        val drift = sin(seconds * .35f + i) * px * 36f
                        drawCircle(ink, px * speed * 2f, Offset(x + drift, y), alpha = opacity * .49f)
                    }
                }
            }
        }
    })
}
