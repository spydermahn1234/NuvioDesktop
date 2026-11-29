package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.lerp

/*
 * fork:auditorium screen-light - the hall's side: a [ScreenGlow] as the colours, filters and light-map terms the hall
 * draws with. Built once per frame in the hall's front pass; null everywhere means the hall exactly as before.
 */

internal class HallGlow(val glow: ScreenGlow) {
    val average: Color = glow.average.toColor()
    val left: Color = glow.left.toColor()
    val right: Color = glow.right.toColor()

    /** Tints the white-ish rim brushes (seat tops, the crowd's edges) with the screen's colour. */
    val rimFilter: ColorFilter = ColorFilter.tint(average, BlendMode.Modulate)

    /** [base] (a theme's own tint) turned [amount] of the way to the screen's average colour. */
    fun tinted(base: Color, amount: Float = 0.75f): Color = lerp(base, average, amount.coerceIn(0f, 1f))

    /** The light map lit by the screen: the spill takes the left and right colours and follows the level. */
    fun lit(map: AuditoriumLightMap): AuditoriumLightMap = map.copy(
        ambient = map.ambient + glow.ambientLift,
        spill = map.spill * glow.gain * glow.energy,
        spillTint = left,
        spillTintRight = right,
    )
}

/** The hall's glow for this frame, eased by [follower]; null without a screen light. */
internal fun hallGlowFor(light: ScreenLight?, follower: ScreenGlowFollower, timeSec: Float): HallGlow? {
    if (light == null) return null
    return HallGlow(ScreenGlowRules.of(follower.follow(light, timeSec)))
}

/**
 * The spill's tint at [x], exactly as the light shader mixes it (left colour on the left wall, right on the right),
 * for the crowd's own light. Without a right colour it is the one tint, as before.
 */
internal fun spillTintAt(map: AuditoriumLightMap, x: Float): Color {
    val right = map.spillTintRight ?: return map.spillTint
    val s = map.screen
    val t = ScreenLightRules.smoothstep(s.left - s.width * 0.25f, s.right + s.width * 0.25f, x)
    return lerp(map.spillTint, right, t)
}

private fun Rgb.toColor(): Color =
    Color(r.coerceIn(0f, 1f), g.coerceIn(0f, 1f), b.coerceIn(0f, 1f))
