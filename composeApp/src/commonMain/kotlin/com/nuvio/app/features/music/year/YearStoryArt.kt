// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.features.home.shelves.LocalShelfPalette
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

/** The gap between a slide's words and its card. */
internal const val YEAR_CARD_GAP = 80

/** A card's height beside the words: a 600 dp poster (400 wide), a 560 dp square cover. */
internal fun yearCardHeight(shape: YearCardShape): Dp = when (shape) {
    YearCardShape.Poster -> 600.dp
    YearCardShape.Square -> 560.dp
}

/**
 * A title card, as a premium TV title card: the picture at [url] cropped to [shape] at [height], with the Shelf home's
 * square-ish corners, a soft drop shadow lifting it off the ground and a thin edge in the slide's [accent]. The
 * palette's placeholder fills it until the picture loads.
 */
@Composable
internal fun YearCard(url: String, shape: YearCardShape, accent: Color, modifier: Modifier = Modifier, height: Dp = yearCardHeight(shape)) {
    val corners = RoundedCornerShape(2.dp)
    Box(
        modifier
            .size(width = height * shape.ratio, height = height)
            .shadow(24.dp, corners, clip = false)
            .clip(corners)
            .background(LocalShelfPalette.current.placeholder)
            .border(2.dp, accent.copy(alpha = 0.6f), corners),
    ) {
        LocalYearPicture.current.Draw(url, Modifier.fillMaxSize(), ContentScale.Crop)
    }
}

/** A ranked row's thumbnail height: a 108 dp poster (72 wide), a 96 dp square. */
internal fun yearThumbHeight(shape: YearCardShape): Dp = when (shape) {
    YearCardShape.Poster -> 108.dp
    YearCardShape.Square -> 96.dp
}

/** The gap between a ranked row's thumbnail and its words. */
internal const val YEAR_THUMB_GAP = 28

/**
 * A ranked row's thumbnail: the picture at [url] cropped to [shape] (an artist's portrait photo is cropped square) with
 * the cards' 2 dp corners, at [alpha] (an unlit Top songs row dims it with its words). Until its picture arrives, or
 * without one, the palette's placeholder tile with [title]'s first letter, as the Shelf home's cards with no poster,
 * so a list never looks half-filled.
 */
@Composable
internal fun YearThumb(url: String?, title: String, shape: YearCardShape, alpha: Float = 1f) {
    val height = yearThumbHeight(shape)
    val palette = LocalShelfPalette.current
    Box(
        Modifier.size(width = height * shape.ratio, height = height).alpha(alpha).clip(RoundedCornerShape(2.dp)).background(palette.placeholder),
        contentAlignment = Alignment.Center,
    ) {
        if (url != null) {
            LocalYearPicture.current.Draw(url, Modifier.fillMaxSize(), ContentScale.Crop)
        } else {
            title.trim().firstOrNull()?.let {
                Text(it.uppercase(), fontSize = 40.sp, fontWeight = FontWeight.Bold, color = palette.placeholderInk, maxLines = 1)
            }
        }
    }
}
