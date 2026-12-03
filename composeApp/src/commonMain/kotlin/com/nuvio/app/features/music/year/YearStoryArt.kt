// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.features.home.shelves.ShelfAccentRules

// fork:your-year: how the story draws a picture. Every picture on a slide goes through [LocalYearPicture], so the
// render test can swap in local bitmaps (NuvioAsyncImage only loads URLs asynchronously).

/** Draws the picture at [url]. */
internal fun interface YearPictureDrawer {
    @Composable
    fun Draw(url: String, modifier: Modifier, contentScale: ContentScale)
}

/** The app's drawer: the URL through NuvioAsyncImage. */
private object AsyncYearPicture : YearPictureDrawer {
    @Composable
    override fun Draw(url: String, modifier: Modifier, contentScale: ContentScale) {
        NuvioAsyncImage(model = url, contentDescription = null, modifier = modifier, contentScale = contentScale)
    }
}

internal val LocalYearPicture = staticCompositionLocalOf<YearPictureDrawer> { AsyncYearPicture }

/** The sharp backdrop's share of the screen's width, on the right; the words keep the dark left. */
internal const val YEAR_BACKDROP_WIDTH = 0.68f

/** How far the Ken Burns push has gone at [state]: 1 at the step's start to 1.08 at its end, from its clock. */
internal fun yearBackdropScale(state: YearStoryState): Float {
    val d = state.step.durationMs
    val played = if (d > 0) (state.elapsedMs.toFloat() / d).coerceIn(0f, 1f) else 0f
    return 1f + 0.08f * played
}

/**
 * The slide's backdrop. A sharp one (a film's, a show's or an artist's, looked up) is a cinematic hero on the right
 * [YEAR_BACKDROP_WIDTH] of the screen, pushing slowly in from its centre-right as the step plays (its scale comes from
 * the story's clock, so a pause freezes it and Left or Right restart it), under the Shelf home's left scrim stops
 * (0.82, 0.45, clear) led in from the ground so its left edge never shows, and a soft fade along the bottom. Anything
 * else (album covers, or before a look-up lands) keeps the full-screen blurred wash.
 */
@Composable
internal fun YearBackdrop(pictures: YearPictures, state: YearStoryState) {
    val url = pictures.backdrop ?: return
    val drawer = LocalYearPicture.current
    if (!pictures.sharp) {
        drawer.Draw(url, Modifier.fillMaxSize().blur(72.dp).graphicsLayer { alpha = 0.4f }, ContentScale.Crop)
        return
    }
    val ground = ShelfAccentRules.SCRIM
    val scale = yearBackdropScale(state)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
        Box(Modifier.fillMaxWidth(YEAR_BACKDROP_WIDTH).fillMaxHeight().clipToBounds()) {
            drawer.Draw(
                url,
                Modifier.fillMaxSize().graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(1f, 0.5f)
                },
                ContentScale.Crop,
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(
                        0f to ground,
                        0.12f to ground.copy(alpha = 0.82f),
                        0.28f to ground.copy(alpha = 0.45f),
                        0.45f to ground.copy(alpha = 0f),
                    ),
                ),
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0f to ground.copy(alpha = 0.35f), 0.2f to ground.copy(alpha = 0f), 0.6f to ground.copy(alpha = 0f), 1f to ground.copy(alpha = 0.75f)),
                ),
            )
        }
    }
}
