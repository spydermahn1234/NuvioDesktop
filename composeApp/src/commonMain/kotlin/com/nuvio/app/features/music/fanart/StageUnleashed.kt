package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.nuvio.app.features.music.library.MusicLibrarySettings
import com.nuvio.app.features.music.fanart.StageCinema.Beat
import com.nuvio.app.features.music.fanart.StagePersonality.Signature
import kotlin.math.sin

internal object StageUnleashed {
    // A render-time preset. Only the switch is persisted, never this copy.
    fun effective(saved: MusicLibrarySettings, paused: Boolean): MusicLibrarySettings {
        if (!saved.stageUnleashed || paused) return saved
        return saved.copy(lyricsOn = true, lyricShow = true, stageDirectorProfiles = true,
            stageCueSheets = true, stageListening = true, stageTypography = true, stageInterludes = true,
            stageLivingArt = LivingArtMode.read(saved.stageLivingArt).takeUnless { it == LivingArtMode.Off }?.name
                ?: LivingArtMode.Director.name,
            stageEnvironment = StageEnvironment.read(saved.stageEnvironment).takeUnless { it == StageEnvironment.Off }?.name
                ?: StageEnvironment.Director.name)
    }

    fun phrase(c: StageStory.Cue, beat: Beat, fast: Boolean): StageStory.Cue {
        if (fast || c.mark == StageStory.Mark.Quiet || c.mark == StageStory.Mark.Breath ||
            c.mark == StageStory.Mark.Strong || c.mark == StageStory.Mark.Sustain) return c
        return when (beat) {
            Beat.Chorus, Beat.Finale -> c.copy(mark = StageStory.Mark.Strong, weight = 900, size = 1f)
            Beat.Build -> c.copy(weight = 800, size = .96f)
            Beat.Verse, Beat.Outro -> c.copy(weight = 500, size = .82f)
            else -> c
        }
    }

    // Fill open poster slots only. The normal rehearsal still checks each choice.
    fun enrich(scenes: List<FanartShowRules.Scene>, story: StageCinema.Plan, signature: Signature?,
               taste: StageTaste, original: FanartDirector.Show, reserved: Map<Int, FanartDirector.Act>): FanartDirector.Show {
        if (story.still) return original
        val palette = when (signature) {
            Signature.Theatre -> listOf(FanartDirector.Act.Rise, FanartDirector.Act.Echo)
            Signature.Noir, Signature.Abstract -> listOf(FanartDirector.Act.Wave, FanartDirector.Act.Fall)
            Signature.Monument, Signature.Industrial -> listOf(FanartDirector.Act.Weight, FanartDirector.Act.Grow)
            else -> listOf(FanartDirector.Act.Grow, FanartDirector.Act.Rise)
        }
        val result = original.acts.toMutableList()
        var n = -1
        var last: Long? = null
        var count = 0
        for ((index, scene) in scenes.withIndex()) {
            if (scene.kind != FanartShowRules.Kind.Line) continue
            n++
            if (result[index] != FanartDirector.Act.Poster || result.getOrNull(index - 1)?.let { it != FanartDirector.Act.Poster } == true ||
                result.getOrNull(index + 1)?.let { it != FanartDirector.Act.Poster } == true ||
                original.cuts.any { it.atMs < scene.outMs + 950L && it.endMs > scene.inMs - 950L }) continue
            if (scene.words.size !in 2..8 || StageReview.fast(scene)) continue
            val onset = scene.words.first().fromMs
            if ((n - 2..n + 2).any { it in reserved } || !story.allowsAccent(onset, scene.words.last().toMs, last)) continue
            val act = palette[count % palette.size].takeIf { taste.takes(it, index) }
                ?: palette.firstOrNull { taste.takes(it, index) }
            if (act != null) {
                result[index] = act
                last = onset
                count++
            }
        }
        return FanartDirector.Show(result, original.cuts, original.portrait)
    }

    fun strength(beat: Beat, still: Boolean, clearance: Float): Float {
        val amount = when (beat) {
            Beat.Intro, Beat.Break -> .42f
            Beat.Verse -> .18f
            Beat.Build -> .31f
            Beat.Chorus, Beat.Finale -> .38f
            Beat.Outro -> .14f
        }
        return (if (still) .10f else amount) * clearance.coerceIn(0f, 1f)
    }
}

// A soft light crossing the photo behind the type. Positions follow playback, including seeks.
internal fun DrawScope.stageWings(bounds: Size, now: Long, start: Long, signature: Signature?,
                                  ink: Color, gain: Float, quiet: Boolean) {
    if (gain <= 0f || bounds.height <= 0f) return
    val w = bounds.width
    val h = bounds.height
    val drift = if (quiet) 0f else sin(now / 4200f) * .13f
    val soft = ink.copy(alpha = 0f)
    val angle = when (signature) {
        Signature.Noir, Signature.Abstract -> .09f
        Signature.Monument, Signature.Industrial -> -.42f
        else -> .34f
    }
    for (side in 0..1) {
        val x = if (side == 0) w * (.08f + drift) else w * (.92f + drift)
        val end = x + w * (if (side == 0) angle else -angle)
        val radius = w * .19f
        val dx = radius * (x - end) / h
        val beam = Brush.linearGradient(listOf(soft, ink, soft),
            start = Offset(x - radius, -dx), end = Offset(x + radius, dx))
        drawRect(beam, size = bounds, alpha = gain * .78f)
    }
    val phase = (now - start) / 1650f
    if (!quiet && phase > 0f && phase < 1f) {
        val x = w * (StageChoreography.smooth(phase) * 2f - .5f)
        drawRect(Brush.linearGradient(listOf(soft, ink, soft), start = Offset(x - .32f*w, 0f),
            end = Offset(x + .32f*w, h * .35f)), size = bounds,
            alpha = gain * sin(phase * 3.1415927f))
    }
}
