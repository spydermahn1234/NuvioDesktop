package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import com.nuvio.app.features.music.fanart.StageTreatmentProfile.Atmosphere
import kotlin.math.sin

/** The name is persisted. Unknown settings keep the original photograph. */
internal enum class LivingArtMode(val label: String) {
    Off("Off"), Director("Director"), Noir("Noir"), Amber("Golden hour"),
    Glass("Prism glass"), Theatre("Stage wings");

    fun step(by: Int) = LivingArtMode.entries[(ordinal + by).mod(LivingArtMode.entries.size)]

    fun resolve(production: StagePersonality.Production?): LivingArtMode {
        if (this != Director) return this
        return when (production?.profile?.atmosphere) {
            Atmosphere.Dust -> Theatre
            Atmosphere.Rain -> Noir
            Atmosphere.Embers -> Amber
            Atmosphere.Lines -> Glass
            null -> when (production?.signature) {
                StagePersonality.Signature.Noir, StagePersonality.Signature.Industrial -> Noir
                StagePersonality.Signature.Abstract, StagePersonality.Signature.Geometry -> Glass
                StagePersonality.Signature.Grunge, StagePersonality.Signature.Monument -> Amber
                else -> Theatre
            }
        }
    }

    companion object {
        fun read(value: String) = entries.firstOrNull { it.name == value } ?: Off
    }
}

internal object LivingArtRules {
    data class Margin(val right: Boolean, val width: Float)

    // Leave generous room for parallax and hair. Never change the face-safe crop.
    fun margin(heads: List<Box>, preferRight: Boolean): Margin? {
        val left = heads.minOfOrNull { it.left } ?: PAGE
        val right = PAGE - (heads.maxOfOrNull { it.right } ?: 0f)
        val useRight = if (left == right) preferRight else right > left
        val available = (if (useRight) right else left) - 150f
        if (!available.isFinite() || available < 170f) return null
        return Margin(useRight, minOf(available, if (heads.isEmpty()) 490f else 850f))
    }

    /** Fade into and out of protected lyric phrases, photo edits and montage spans. */
    fun clearance(now: Long, spans: List<StageChoreography.Span>): Float {
        var gap = 750L
        for (span in spans) {
            gap = minOf(gap, maxOf(span.start - now, now - span.end))
            if (gap <= 0L) return 0f
        }
        val t = gap / 750f
        return t * t * (3f - 2f * t)
    }

    fun strength(now: Long, duration: Long, energy: Float, decor: Float): Float {
        if (now < 0L || duration <= now || !decor.isFinite() || !energy.isFinite()) return 0f
        val envelope = minOf(now / 1800f, (duration - now) / 1600f, 1f)
        return envelope * decor.coerceIn(0f, 1f) * (.58f + .42f * energy.coerceIn(0f, 1f))
    }
}

/** Brushes are created per framed shot. Only their position and opacity change on the song clock.
 * Paint after the depth plane, before any typography, trivia or foreground people. */
internal class StageLivingArt(
    val mode: LivingArtMode, private val margin: LivingArtRules.Margin,
    private val height: Float, accent: Color
) {
    private val w = margin.width
    private val tint = when (mode) {
        LivingArtMode.Noir -> Color(0xFF98B5CB)
        LivingArtMode.Amber -> Color(0xFFFFAE64)
        else -> accent
    }
    private val extent = Size(w, height)
    private val edge = Brush.horizontalGradient(listOf(tint, tint.copy(alpha = .42f), tint.copy(alpha = 0f)), 0f, w)
    private val spill = Brush.radialGradient(listOf(tint, tint.copy(alpha = 0f)),
        center = Offset(0f, 0f), radius = w * .78f)
    private val bands = Brush.linearGradient(
        colors = when (mode) {
            LivingArtMode.Noir -> List(17) { if (it % 4 in 1..2) Color.Black else Color.Transparent }
            LivingArtMode.Glass -> listOf(Color.Transparent, tint, Color.Transparent, Color.Transparent,
                Color(0xFF8ADFFF), Color(0xFFC79EFF), Color.Transparent, Color.Transparent)
            else -> listOf(Color.Transparent, tint, tint.copy(alpha = .22f), Color.Transparent)
        },
        start = Offset(0f, height), end = Offset(w * .60f, height + minOf(w * .07f, w * w * .045f / height))
    )

    fun paint(scope: DrawScope, now: Long, amount: Float) = with(scope) {
        val drift = sin((now % 30000L) / 30000f * 6.2831855f)
        scale(if (margin.right) -1f else 1f, 1f, Offset(PAGE / 2f, 0f)) {
            drawRect(edge, size = extent, alpha = amount * if (mode == LivingArtMode.Noir) .08f else .14f)
            if (mode == LivingArtMode.Amber || mode == LivingArtMode.Theatre) {
                translate(0f, height * (.38f + .17f * drift)) {
                    drawRect(spill, Offset(0f, -w), Size(w, 2f * w), alpha = amount * .22f)
                }
            }
            if (mode != LivingArtMode.Amber) {
                translate(w * (.15f + .11f * drift), 0f) {
                    drawRect(bands, size = Size(w * .72f, height),
                        alpha = amount * if (mode == LivingArtMode.Noir) .36f else .16f)
                }
            }
        }
    }
}
