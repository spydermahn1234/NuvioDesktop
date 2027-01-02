package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.nuvio.app.features.music.parts.Part
import com.nuvio.app.features.music.parts.SongParts
import com.nuvio.app.features.music.visualiser.Onset
import com.nuvio.app.features.music.visualiser.TrackMap

internal enum class StageEnvironment(val label: String) {
    Off("Off"), Director("Director"), Aurora("Aurora"), Orbit("Orbit"), Grid("Neon grid");

    fun step(by: Int) = StageEnvironment.entries[(ordinal + by).mod(StageEnvironment.entries.size)]
    fun resolve(production: StagePersonality.Production?): StageEnvironment {
        if (this != Director) return this
        return when (LivingArtMode.Director.resolve(production)) {
            LivingArtMode.Amber -> Orbit
            LivingArtMode.Glass -> Grid
            else -> Aurora
        }
    }

    companion object {
        fun read(value: String) = entries.firstOrNull { it.name == value } ?: Off
    }
}

internal data class EnvironmentFrame(val time: Float, val bass: Float, val treble: Float, val drive: Float)

internal fun interface EnvironmentRenderer {
    fun brush(size: Size, frame: EnvironmentFrame, ink: Color): Brush?
}

internal expect fun environmentRenderer(mode: StageEnvironment): EnvironmentRenderer?

internal object EnvironmentRules {
    fun frame(now: Long, map: TrackMap?, parts: SongParts?, anticipation: Float): EnvironmentFrame {
        val at = now.coerceAtLeast(0L)
        val audio = map?.takeIf { it.has(it.frameAt(at)) }
        val stems = parts?.takeIf { it.has(at) }
        val low = stems?.level(Part.Bass, at) ?: audio?.heldBand(2, at) ?: 0f
        val hats = audio?.heldBand(13, at) ?: 0f
        val kick = audio?.sinceLast(Onset.KICK, at, 450L)?.let { 1f - it / 450f } ?: 0f
        val power = audio?.meanOver(audio.level, at, 420L) ?: .35f
        return EnvironmentFrame(at / 1000f, (.78f * low + .22f * kick).coerceIn(0f,1f),
            hats.coerceIn(0f,1f), (power * anticipation).coerceIn(0f,1f))
    }

    // Keep both ends of the gap clear for outgoing and incoming words.
    fun interlude(now: Long, start: Long, stop: Long): Float {
        if (stop - start < 6500L || now !in start until stop) return 0f
        return StageChoreography.smooth((minOf(now - start, stop - now) - 700L) / 1400f)
    }
}

internal fun DrawScope.environment(
    renderer: EnvironmentRenderer, bounds: Size, now: Long, map: TrackMap?, parts: SongParts?,
    anticipation: Float, ink: Color, opacity: Float
): Boolean {
    if (opacity <= 0f || bounds.width <= 0f || bounds.height <= 0f) return false
    val frame = EnvironmentRules.frame(now, map, parts, anticipation)
    val brush = renderer.brush(bounds, frame, ink) ?: return false
    drawRect(brush, size = bounds, alpha = opacity.coerceIn(0f, 1f))
    return true
}
