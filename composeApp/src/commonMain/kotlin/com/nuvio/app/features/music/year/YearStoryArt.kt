// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.LocalFanartFont
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.NuvioAsyncImage
import kotlin.math.roundToInt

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

/** The sharp backdrop's share of the screen's width, on the right: it begins where the words' column ends. */
internal const val YEAR_BACKDROP_WIDTH = 0.56f

/** The words' column on a slide with a picture behind the slash, from the page's margin: it ends clear of the slash even at the last row. */
internal const val YEAR_WORDS_WIDTH = 740

/**
 * The slides whose words keep to [YEAR_WORDS_WIDTH]. By the kind of slide and not by the picture, so the words do not change
 * their size when the look-up lands.
 */
internal fun yearWordsKept(slide: YearSlide): Boolean = when (slide) {
    is YearSlide.TopArtists, is YearSlide.TopShows, is YearSlide.Finished, is YearSlide.Rewatched, is YearSlide.LateNight,
    is YearSlide.Binge, is YearSlide.Dropped -> true
    else -> false
}

/** The largest size from [large] down to [least] at which every one of [titles] stands whole in [width] page units on [lines] lines. */
@Composable
internal fun yearTitleSize(titles: List<String>, large: Int, least: Int, width: Float, lines: Int): Int {
    val measurer = rememberTextMeasurer()
    val font = LocalFanartFont.current
    return remember(titles, large, least, width, lines, font, measurer) {
        fun wide(text: String, size: Int) = measurer.measure(
            text,
            TextStyle(fontFamily = font, fontSize = size.sp, fontWeight = FontWeight.Black, letterSpacing = (size * -0.022f).sp),
            softWrap = false,
            maxLines = 1,
            density = Density(1f, 1f),
        ).size.width
        fun fits(title: String, size: Int): Boolean {
            // Words go on a line until it is full, as the text itself breaks.
            var used = 1
            var line = ""
            for (word in title.split(' ')) {
                val longer = if (line.isEmpty()) word else "$line $word"
                if (wide(longer, size) <= width) { line = longer; continue }
                if (line.isEmpty() || wide(word, size) > width) return false
                used++
                line = word
            }
            return used <= lines
        }
        (large downTo least step 2).firstOrNull { size -> titles.all { fits(it, size) } } ?: least
    }
}

/** How far the Ken Burns push has gone at [state]: 1 at the step's start to 1.08 at its end, from its clock. */
internal fun yearBackdropScale(state: YearStoryState): Float {
    val d = state.step.durationMs
    val played = if (d > 0) (state.elapsedMs.toFloat() / d).coerceIn(0f, 1f) else 0f
    return 1f + 0.08f * played
}

/** The words' side of the page is flat; the picture begins at the slash. How far it leans over the page's height. */
private const val YEAR_LEAN = 113f

private object YearBackdropShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Generic(Path().apply {
        moveTo(YEAR_LEAN * density.density, 0f)
        lineTo(size.width, 0f)
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        close()
    })
}

/**
 * The slide's backdrop. A sharp one (a film's, a show's or an artist's, looked up) stands on the right [YEAR_BACKDROP_WIDTH] of
 * the page behind the look's slash, evenly darkened, pushing slowly in as the step plays (its scale comes from the story's
 * clock, so a pause freezes it and Left or Right restart it). Anything else (album covers, or before a look-up lands) is the
 * full-screen blurred picture, as the look shows a small one.
 */
@Composable
internal fun YearBackdrop(pictures: YearPictures, state: YearStoryState) {
    val url = pictures.backdrop ?: return
    val drawer = LocalYearPicture.current
    if (!pictures.sharp) {
        drawer.Draw(url, Modifier.fillMaxSize().blur(72.dp).graphicsLayer { alpha = 0.3f }, ContentScale.Crop)
        return
    }
    val scale = yearBackdropScale(state)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
        Box(Modifier.fillMaxWidth(YEAR_BACKDROP_WIDTH).fillMaxHeight()) {
            Box(Modifier.fillMaxSize().clip(YearBackdropShape)) {
                drawer.Draw(
                    url,
                    Modifier.fillMaxSize().graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(1f, 0.5f)
                    },
                    ContentScale.Crop,
                )
                Box(Modifier.fillMaxSize().background(FanartInk.Dark.copy(alpha = 0.45f)))
            }
            Canvas(Modifier.fillMaxSize()) {
                drawLine(FanartInk.Accent, Offset(YEAR_LEAN * density, 0f), Offset(0f, size.height), strokeWidth = 8f * density)
            }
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

/** The picture at [url] cropped to [shape] at [height]: square corners, no edge and no shadow. Grey until it is there. */
@Composable
internal fun YearCard(url: String, shape: YearCardShape, modifier: Modifier = Modifier, height: Dp = yearCardHeight(shape)) {
    Box(modifier.size(width = height * shape.ratio, height = height).clipToBounds().background(YearEmpty)) {
        LocalYearPicture.current.Draw(url, Modifier.fillMaxSize(), ContentScale.Crop)
    }
}

/** Where a picture is still to come. */
private val YearEmpty = Color(0xFF1B1B1B)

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
    Box(
        Modifier.size(width = height * shape.ratio, height = height).alpha(alpha).clipToBounds().background(YearEmpty),
        contentAlignment = Alignment.Center,
    ) {
        if (url != null) {
            LocalYearPicture.current.Draw(url, Modifier.fillMaxSize(), ContentScale.Crop)
        } else {
            title.trim().firstOrNull()?.let {
                FanartText(it.uppercase(), 40, FontWeight.Black, FanartInk.Light.copy(alpha = 0.6f))
            }
        }
    }
}

/** The wall's tiles share one height, 16 dp apart; posters are 200 dp wide, covers and photos 300. */
internal const val YEAR_WALL_TILE = 300
internal const val YEAR_WALL_GAP = 16
private const val YEAR_WALL_ROWS = 4
/** The unturned wall, centred on the screen: turned -8 degrees and scaled 1.25 it still overfills 1920 x 1080. */
private const val YEAR_WALL_WIDTH = 2100
private const val YEAR_WALL_HEIGHT = 1300
internal const val YEAR_WALL_ROTATION = -8f
internal const val YEAR_WALL_SCALE = 1.25f
/** The reveal: the wall fades up and settles from a little closer over this long. */
internal const val YEAR_WALL_REVEAL_MS = 1600

/** One tile of the wall: picture [index], at ([x], [y]) dp in the unturned wall. */
internal data class YearWallTile(val index: Int, val x: Int, val y: Int, val width: Int, val height: Int)

/**
 * The wall's tiles for pictures of [shapes]: [YEAR_WALL_ROWS] rows, bricked (every other row starts half a tile to the
 * left) and filled past [YEAR_WALL_WIDTH], so no edge shows on screen. The pictures repeat in order along each row, each
 * row starting further on, so a picture rarely sits beside or above itself.
 */
internal fun yearWallLayout(shapes: List<YearCardShape>): List<YearWallTile> {
    val n = shapes.size
    if (n == 0) return emptyList()
    val h = YEAR_WALL_TILE
    val g = YEAR_WALL_GAP
    val top = (YEAR_WALL_HEIGHT - (YEAR_WALL_ROWS * h + (YEAR_WALL_ROWS - 1) * g)) / 2
    val shift = n / 2 + 1
    return buildList {
        for (row in 0 until YEAR_WALL_ROWS) {
            var x = -(row % 2) * (h / 2 + g)
            var i = (row * shift) % n
            while (x < YEAR_WALL_WIDTH) {
                val w = (h * shapes[i].ratio).roundToInt()
                add(YearWallTile(i, x, top + row * (h + g), w, h))
                x += w + g
                i = (i + 1) % n
            }
        }
    }
}

/**
 * The summary's finale: a wall of the year's [tiles] (each a picture and its shape: posters, covers and photos at one
 * height, 2 dp corners), turned [YEAR_WALL_ROTATION] degrees and scaled to overfill the screen. It fades up while
 * settling from a little closer ([YEAR_WALL_REVEAL_MS], by time, as the summary waits). It is dimmed to half and laid
 * under even black, so the figures stay light on dark.
 */
@Composable
internal fun YearWall(tiles: List<Pair<String, YearCardShape>>) {
    if (tiles.isEmpty()) return
    val drawer = LocalYearPicture.current
    val placed = remember(tiles) { yearWallLayout(tiles.map { it.second }) }
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, tween(YEAR_WALL_REVEAL_MS, easing = FastOutSlowInEasing)) }
    Box(Modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.requiredSize(YEAR_WALL_WIDTH.dp, YEAR_WALL_HEIGHT.dp).graphicsLayer {
                rotationZ = YEAR_WALL_ROTATION
                val scale = YEAR_WALL_SCALE + 0.12f * (1f - reveal.value)
                scaleX = scale
                scaleY = scale
                alpha = 0.5f * reveal.value
            },
        ) {
            placed.forEach { tile ->
                Box(Modifier.offset(tile.x.dp, tile.y.dp).requiredSize(tile.width.dp, tile.height.dp).clipToBounds().background(YearEmpty)) {
                    drawer.Draw(tiles[tile.index].first, Modifier.fillMaxSize(), ContentScale.Crop)
                }
            }
        }
        Box(Modifier.fillMaxSize().background(FanartInk.Dark.copy(alpha = 0.55f)))
    }
}
