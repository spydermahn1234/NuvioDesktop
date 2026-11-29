// fork:shelf-home text-tone
package com.nuvio.app.features.home.shelves

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import coil3.Image
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/*
 * fork:shelf-home text-tone - colour-aware type over the art (Nov 29 2026). The left and bottom scrims keep the title
 * and the row readable, but the clock and the status lines top right sit on the bare art, so a white or pale grey
 * backdrop (a studio cast photo, an aeroplane cabin) washed them out. The art on screen is sampled in each area that
 * carries type, with the scrim that lies over it blended in; when the bright end of that area is too light for white
 * type it turns near-black, and back again, eased over 600 ms. Dark look only: Paper draws no backdrop.
 */

enum class ShelfTone { Light, Dark }

/**
 * An area of the screen that carries type, in fractions of the screen (0..1), with the scrim's alpha over it
 * ([scrimAlpha], 0 = the bare art).
 */
internal data class ShelfToneArea(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val scrimAlpha: Float,
)

/** The picture, sampled on a grid across all of it: ARGB per cell, row by row. */
internal class ShelfPixelGrid(val columns: Int, val rows: Int, val argb: IntArray, val width: Int, val height: Int)

internal object ShelfToneRules {
    /** The clock and the status lines under it, top right (1920x1080 mock: x 1480..1860, y 30..240). */
    val CLOCK = ShelfToneArea(left = 0.76f, top = 0.03f, right = 0.97f, bottom = 0.22f, scrimAlpha = 0f)

    /** The breadcrumb, top left, under the left scrim (0.82 at the edge, 0.45 at 30% across). */
    val CRUMB = ShelfToneArea(left = 0.04f, top = 0.08f, right = 0.27f, bottom = 0.13f, scrimAlpha = 0.6f)

    /** Type over this end of an area: the brightest 20% is what makes white type vanish, not the average. */
    const val PERCENTILE = 0.8f

    /**
     * White type turns dark above this luminance (white on 0.30 is 3:1, near-black on it is over 6:1) and back below
     * [LIGHT_BELOW]; the gap keeps a picture near the line from flicking between the two.
     */
    const val DARK_ABOVE = 0.30f
    const val LIGHT_BELOW = 0.22f

    /** The ink on a light picture: near-black, a touch warm so it sits in the art rather than on it. */
    val DARK_INK = Color(0xFF121314)

    const val FADE_MS = 600
    const val SAMPLE_PX = 192
    const val GRID = 64

    /** The picture's part that ContentScale.Crop shows in a [viewWidth] x [viewHeight] box: x0, y0, x1, y1 in 0..1. */
    fun visibleWindow(imageWidth: Int, imageHeight: Int, viewWidth: Float, viewHeight: Float): FloatArray {
        if (imageWidth <= 0 || imageHeight <= 0 || viewWidth <= 0f || viewHeight <= 0f) return floatArrayOf(0f, 0f, 1f, 1f)
        val imageAspect = imageWidth.toFloat() / imageHeight
        val viewAspect = viewWidth / viewHeight
        return if (imageAspect > viewAspect) {
            val shown = viewAspect / imageAspect
            val x0 = (1f - shown) / 2f
            floatArrayOf(x0, 0f, x0 + shown, 1f)
        } else {
            val shown = imageAspect / viewAspect
            val y0 = (1f - shown) / 2f
            floatArrayOf(0f, y0, 1f, y0 + shown)
        }
    }

    /** WCAG relative luminance of an sRGB colour given as 0..1 channels. */
    fun luminance(r: Float, g: Float, b: Float): Float {
        fun lin(c: Float): Float = if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
        return 0.2126f * lin(r) + 0.7152f * lin(g) + 0.0722f * lin(b)
    }

    /**
     * The [PERCENTILE] luminance of [area] as it shows on a [viewWidth] x [viewHeight] screen, each cell blended
     * with the scrim (rgba(6,9,10)) at the area's alpha. Null when the area holds no cell.
     */
    fun level(
        grid: ShelfPixelGrid,
        area: ShelfToneArea,
        viewWidth: Float,
        viewHeight: Float,
        /** fork:shelf-details legibility - which end of the area (the story also reads the dark end, for busyness). */
        percentile: Float = PERCENTILE,
    ): Float? {
        val window = visibleWindow(grid.width, grid.height, viewWidth, viewHeight)
        val x0 = window[0] + area.left * (window[2] - window[0])
        val x1 = window[0] + area.right * (window[2] - window[0])
        val y0 = window[1] + area.top * (window[3] - window[1])
        val y1 = window[1] + area.bottom * (window[3] - window[1])
        val scrim = ShelfAccentRules.SCRIM
        val a = area.scrimAlpha.coerceIn(0f, 1f)
        val levels = ArrayList<Float>()
        for (row in 0 until grid.rows) {
            val fy = (row + 0.5f) / grid.rows
            if (fy < y0 || fy > y1) continue
            for (column in 0 until grid.columns) {
                val fx = (column + 0.5f) / grid.columns
                if (fx < x0 || fx > x1) continue
                val c = grid.argb[row * grid.columns + column]
                val r = ((c shr 16) and 0xFF) / 255f
                val g = ((c shr 8) and 0xFF) / 255f
                val b = (c and 0xFF) / 255f
                levels += luminance(
                    r + (scrim.red - r) * a,
                    g + (scrim.green - g) * a,
                    b + (scrim.blue - b) * a,
                )
            }
        }
        if (levels.isEmpty()) return null
        levels.sort()
        val at = ((levels.size - 1) * percentile.coerceIn(0f, 1f)).toInt().coerceIn(0, levels.size - 1)
        return levels[at]
    }

    /** The tone for an area at [level], keeping [previous] inside the gap between the two thresholds. */
    fun tone(level: Float?, previous: ShelfTone = ShelfTone.Light): ShelfTone = when {
        level == null -> ShelfTone.Light
        level >= DARK_ABOVE -> ShelfTone.Dark
        level <= LIGHT_BELOW -> ShelfTone.Light
        else -> previous
    }

    fun ink(tone: ShelfTone, light: Color): Color = if (tone == ShelfTone.Dark) DARK_INK else light

    /** Grid cells for an image of [width] x [height]: [GRID] across its long side, at least one on the short. */
    fun gridSize(width: Int, height: Int): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 0 to 0
        val long = max(width, height).toFloat()
        val cols = max(1, min(width, (GRID * width / long).toInt()))
        val rows = max(1, min(height, (GRID * height / long).toInt()))
        return cols to rows
    }
}

/** Samples the decoded picture on a [ShelfToneRules.gridSize] grid; null when it cannot be read. */
internal expect fun sampleShelfBackdrop(image: Image): ShelfPixelGrid?

/** One grid per picture url, for the session (failed pictures remembered as failed). UI coroutines only. */
internal object ShelfBackdropGrids {
    private val grids = HashMap<String, ShelfPixelGrid>()
    private val failed = HashSet<String>()

    fun cached(url: String): ShelfPixelGrid? = grids[url]

    suspend fun load(context: PlatformContext, url: String): ShelfPixelGrid? {
        grids[url]?.let { return it }
        if (url in failed) return null
        val grid = try {
            withContext(Dispatchers.Default) {
                val result = SingletonImageLoader.get(context).execute(
                    ImageRequest.Builder(context).data(url).size(ShelfToneRules.SAMPLE_PX, ShelfToneRules.SAMPLE_PX).build(),
                )
                (result as? SuccessResult)?.image?.let(::sampleShelfBackdrop)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            null
        }
        if (grid != null) grids[url] = grid else failed += url
        return grid
    }
}

/** The ink for type in [areas] (one each), eased; [light] when [enabled] is off or the picture is unknown. */
@Composable
internal fun rememberShelfTextInks(
    imageUrl: String?,
    enabled: Boolean,
    light: Color,
    viewWidth: Float,
    viewHeight: Float,
    areas: List<ShelfToneArea>,
): List<State<Color>> {
    val context = LocalPlatformContext.current
    var tones by remember { mutableStateOf(List(areas.size) { ShelfTone.Light }) }
    LaunchedEffect(imageUrl, enabled, viewWidth, viewHeight) {
        if (!enabled || imageUrl.isNullOrBlank()) {
            tones = List(areas.size) { ShelfTone.Light }
            return@LaunchedEffect
        }
        // The previous tones stay until the new picture is read, so the type never flashes between pictures.
        val grid = ShelfBackdropGrids.cached(imageUrl) ?: ShelfBackdropGrids.load(context, imageUrl)
        val before = tones
        tones = areas.mapIndexed { i, area ->
            ShelfToneRules.tone(grid?.let { ShelfToneRules.level(it, area, viewWidth, viewHeight) }, before.getOrElse(i) { ShelfTone.Light })
        }
    }
    return areas.indices.map { i ->
        animateColorAsState(
            targetValue = ShelfToneRules.ink(tones.getOrElse(i) { ShelfTone.Light }, light),
            animationSpec = tween(ShelfToneRules.FADE_MS),
            label = "shelfTextInk$i",
        )
    }
}
