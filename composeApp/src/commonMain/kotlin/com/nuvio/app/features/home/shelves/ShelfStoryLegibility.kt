// fork:shelf-details legibility
package com.nuvio.app.features.home.shelves

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import coil3.compose.LocalPlatformContext

/*
 * fork:shelf-details legibility - the story over any backdrop (Nick, Nov 29: Modern Family's party photo ran white
 * shirts and fairy lights through the synopsis). The page keeps the story inside the scrim (a 760 measure), sets it in
 * Regular with a soft shadow, and reads the art behind the hero block like the clock's ink does: on a calm, dark
 * frame nothing more is drawn; the brighter or busier the frame, the deeper an extra scrim behind the text column
 * (up to [MAX_BOOST]), eased over [FADE_MS].
 */
internal object ShelfStoryRules {
    /** The hero block from the credit to the pills (x 96..900, y 330..720 of 1920x1080), under the left scrim. */
    val AREA = ShelfToneArea(left = 0.05f, top = 0.30f, right = 0.47f, bottom = 0.67f, scrimAlpha = 0.55f)

    /** The story's measure: about 60 characters a line, inside the scrim's dark part. */
    const val MEASURE_DP = 760

    /** The bright end at or under [CALM_LEVEL] needs nothing; at [BRIGHT_LEVEL] it gets the full boost. */
    const val CALM_LEVEL = 0.06f
    const val BRIGHT_LEVEL = 0.28f

    /** Busyness: the spread between the bright end and the dark end ([LOW_PERCENTILE]) of the area. */
    const val LOW_PERCENTILE = 0.2f
    const val CALM_SPREAD = 0.06f
    const val BUSY_SPREAD = 0.16f
    const val BUSY_WEIGHT = 1f

    const val MAX_BOOST = 0.8f
    const val FADE_MS = 600

    /** The extra scrim's alpha for an area whose bright end is [high] and dark end [low]; 0 when unknown. */
    fun boost(high: Float?, low: Float?): Float {
        if (high == null) return 0f
        val bright = ((high - CALM_LEVEL) / (BRIGHT_LEVEL - CALM_LEVEL)).coerceIn(0f, 1f)
        val spread = (high - (low ?: high)).coerceAtLeast(0f)
        val busy = ((spread - CALM_SPREAD) / (BUSY_SPREAD - CALM_SPREAD)).coerceIn(0f, 1f) * BUSY_WEIGHT
        return (MAX_BOOST * maxOf(bright, busy)).coerceIn(0f, MAX_BOOST)
    }
}

/** The extra scrim behind the story for the picture at [imageUrl], eased; 0 when [enabled] is off or it is unknown. */
@Composable
internal fun rememberShelfStoryBoost(imageUrl: String?, enabled: Boolean, viewWidth: Float, viewHeight: Float): State<Float> {
    val context = LocalPlatformContext.current
    var target by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(imageUrl, enabled, viewWidth, viewHeight) {
        if (!enabled || imageUrl.isNullOrBlank()) {
            target = 0f
            return@LaunchedEffect
        }
        // The previous boost stays until the new picture is read, so the scrim never blinks between pictures.
        val grid = ShelfBackdropGrids.cached(imageUrl) ?: ShelfBackdropGrids.load(context, imageUrl) ?: return@LaunchedEffect
        val area = ShelfStoryRules.AREA
        target = ShelfStoryRules.boost(
            high = ShelfToneRules.level(grid, area, viewWidth, viewHeight),
            low = ShelfToneRules.level(grid, area, viewWidth, viewHeight, ShelfStoryRules.LOW_PERCENTILE),
        )
    }
    return animateFloatAsState(target, tween(ShelfStoryRules.FADE_MS), label = "shelfStoryBoost")
}
