package com.nuvio.app.features.home.shelves

import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.painter.Painter
import coil3.compose.AsyncImagePainter
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import com.nuvio.app.core.ui.nuvio
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.features.tonight.clockLabel
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CompletableDeferred

/*
 * fork:shelf-home - the fan-art-first home (mockups V2Browse, V2Logos, V2Idle, V2Flow and V2Prototype;
 * plan in design-notes/home-shelves.md).
 *
 * The focused card's fan-art fills the screen and is never covered by a panel. Words sit lower left
 * over two soft scrims: a breadcrumb (tab / row) top left, the clock top right, the focused title's
 * block, then ONE row of cards along the bottom (Posters, or Logos) with "i OF n · ROW r OF m" above
 * it and the next row's name below. Left/Right move along the row and the art follows (after the
 * selection has been still for 250 ms, cross-fading 600 ms); Up/Down swap the whole row in place
 * (old one slides down and fades, the new one rises: 300 ms) and each row remembers its card.
 *
 * Everything else appears only when asked for: the Shelves overlay (Up on the first row, Menu, or
 * Back on a row's first card; ShelfShelvesOverlay.kt), Info (I or hold OK; ShelfInfoOverlay.kt), the
 * view picker and the shelf builder. After 12 s untouched the screen becomes a gallery: everything
 * but the title and the clock fades away, the art drifts and moves on to the next card every 20 s.
 *
 * The screen is one focusable root that owns the selection and every key (Compose Desktop moves
 * focus on Tab only); the rows draw the selection and never take focus.
 */

/** Where the shelf home was, kept for the session so coming back to Home lands in the same place. */
internal object ShelfHomeMemory {
    var tabId: String = ShelfHomeRules.HOME_TAB
    val shelfByTab = HashMap<String, String>()

    /** The focused card of each row, by [rowId]. */
    val cardByRow = HashMap<String, Int>()

    fun rowId(tabId: String?, shelfKey: String?): String = "${tabId.orEmpty()}|${shelfKey.orEmpty()}"

    /** fork:shelf-details - the row a title's page was opened from (type, id, row title), for its crumb. */
    var detailsFrom: Triple<String, String, String>? = null

    /*
     * fork:shelf-details motion - the hand-off to a title's page (ShelfDetailsMotion.kt). The frame keeps what it
     * shows now ([shownArt], [shownLogo]); OK on a card copies the ones for that title into the details* fields,
     * which the page reads to open on the same picture and glide the logo up from where it was.
     */
    /** The title id and backdrop the frame is showing now. */
    var shownArt: Pair<String, String?>? = null

    /** The title id and the window bounds of the title block's logo (Logos view only). */
    var shownLogo: Pair<String, Rect>? = null

    /** The backdrop url and its decoded picture, as last drawn by the frame (the page draws it under its own load). */
    var shownArtPainter: Pair<String, Painter>? = null

    /** The home frame's bounds in the window (px), for the cover over the switch to a title's page. */
    var homeBounds: Rect? = null

    /** For the page: the title id and a snapshot of the home's art layer as OK was pressed (drawn under the page's art). */
    var detailsSnapshot: Pair<String, ImageBitmap>? = null

    /** The page takes the snapshot once, for its own title. */
    fun takeDetailsSnapshot(id: String): ImageBitmap? = detailsSnapshot?.takeIf { it.first == id }?.second.also { detailsSnapshot = null }

    /** For the page: the title id and the backdrop it opens on. */
    var detailsArt: Pair<String, String?>? = null

    /** For the page: where the home's logo was, in window pixels (null: no glide, the logo rises with the rest). */
    var detailsLogo: Rect? = null

    /** For the page: the card the home opened it from, so the logo and art are there from the first frame. */
    var detailsCard: ShelfCard.Meta? = null

    /** fork:fanart-look - the title's own page (Play, Trailer, its story) was on the screen already, and was left through "Details". */
    var detailsPageSeen = false

    /** Set by the page as Back leaves it: the home's row rises back in once. Snapshot state, so a kept home sees it. */
    var returningFromDetails: Boolean by mutableStateOf(false)

    /**
     * The page takes the hand-off once, for its own title: coming back to the page from the player (a new
     * composition) must not glide the logo up from the home again.
     */
    fun takeDetailsHandoff(id: String): ShelfDetailsHandoff? {
        val card = detailsCard?.takeIf { it.item.id == id }
        val handoff = card?.let { ShelfDetailsHandoff(it, detailsArt?.takeIf { art -> art.first == id }, detailsLogo, detailsPageSeen) }
        detailsCard = null
        detailsArt = null
        detailsLogo = null
        detailsPageSeen = false
        return handoff
    }
}

/** fork:shelf-details motion - what the home hands a title's page: its card, the picture it showed, the logo's place. */
internal data class ShelfDetailsHandoff(val card: ShelfCard.Meta, val art: Pair<String, String?>?, val logo: Rect?, val pageSeen: Boolean = false)

/** The mockups' scrim colour, rgba(6,9,10). */
internal val MockScrim = Color(0xFF06090A)

/** The dark band under the row (fix 1 of the Nov 27 review). */
internal object ShelfBand {
    /** The band starts this far above the row's header... */
    const val FADE_DP = 200
    /** ...and is fully dark from this far above it. */
    const val FULL_ABOVE_DP = 20
    const val DARK = 0.92f

    /** Gradient stops (position 0..1 in the band, alpha): smoothstep up to [full], then [DARK] to the end. */
    fun stops(full: Float): List<Pair<Float, Float>> {
        val f = full.coerceIn(0.05f, 1f)
        val eased = (0..STEPS).map { i ->
            val t = i / STEPS.toFloat()
            (t * f) to DARK * t * t * (3f - 2f * t)
        }
        return if (f < 1f) eased + (1f to DARK) else eased
    }

    /** Enough steps that an 8-bit screen shows no step in a ramp this long. */
    const val STEPS = 24

    /**
     * An eased ramp from [from] to [to] alpha over 0..[end] of the box (then [to] to the end), as stops: a cosine ease
     * in [STEPS] steps, so neither end shows as a line and no band appears in between.
     */
    fun eased(from: Float, to: Float, end: Float = 1f): List<Pair<Float, Float>> {
        val e = end.coerceIn(0.05f, 1f)
        val ramp = (0..STEPS).map { i ->
            val t = i / STEPS.toFloat()
            val k = (1f - kotlin.math.cos(kotlin.math.PI.toFloat() * t)) / 2f
            (t * e) to (from + (to - from) * k)
        }
        return if (e < 1f) ramp + (1f to to) else ramp
    }
}

/** fork:shelf-home text-tone - the areas whose ink follows the art: the breadcrumb, then the clock and its lines. */
internal val ShelfTextAreas = listOf(ShelfToneRules.CRUMB, ShelfToneRules.CLOCK)

internal fun scrimOf(palette: ShelfPalette, alpha: Float): Color =
    // Dark uses the mockups' near-black; Paper keeps its own page colour.
    // fork:home-style - pure black on the dark palette (a tinted near-black bands more readily over dark art).
    (if (palette.backdropAlpha > 0f) Color.Black else palette.scrim).copy(alpha = alpha)

/**
 * One card's art: its fan-art over its own poster enlarged and blurred, so a missing or failed
 * backdrop still leaves a picture (never black). Nothing at all (no poster either): a soft accent wash.
 */
@Composable
internal fun ShelfArt(
    card: ShelfCard?,
    fanart: String?,
    nowMinute: Int,
    /** fork:shelf-details motion - told the decoded picture once [fanart] has drawn, for the page's hand-off. */
    onFanartPainter: ((Painter) -> Unit)? = null,
    /** fork:shelf-details motion - the home's already-decoded picture, drawn under [fanart] while it loads (no flash). */
    underlay: Painter? = null,
) {
    val palette = LocalShelfPalette.current
    if (palette.backdropAlpha <= 0f) return
    Box(Modifier.fillMaxSize().alpha(palette.backdropAlpha)) {
        val poster = card?.posterUrl()
        if (ShelfLiveRules.isLive(card)) {
            // fork:shelf-home live-tv - a channel: the time of day's sky in the channel's colour, under what is on now.
            ShelfLiveSky(nowMinute, palette.accent)
        } else if (poster != null) {
            NuvioAsyncImage(
                model = poster,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.25f
                        scaleY = 1.25f
                    }
                    .blur(40.dp, BlurredEdgeTreatment.Rectangle),
            )
        } else if (fanart == null) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(listOf(palette.accent.copy(alpha = 0.35f), palette.page)),
                ),
            )
        }
        if (fanart != null) {
            if (underlay != null) {
                Image(
                    painter = underlay,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            NuvioAsyncImage(
                model = fanart,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onSuccess = onFanartPainter?.let { report -> { state: AsyncImagePainter.State.Success -> report(state.painter) } },
            )
        }
    }
}

/** The mockups' clock: the hour SemiBold, a dim colon, the minutes Light (Tonight's 12-hour setting respected). */
@Composable
internal fun ShelfClock(nowMinute: Int, hourSize: Int, minuteSize: Int, color: Color, modifier: Modifier = Modifier) {
    val label = clockLabel(nowMinute)
    val hour = label.substringBefore(':')
    val rest = label.substringAfter(':', "")
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(hour, fontSize = hourSize.sp, lineHeight = hourSize.sp, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1, modifier = Modifier.alignByBaseline())
        // A dim colon, so "07 03" never reads as a date and matches the "Finish by 07:09" line.
        Text(":", fontSize = minuteSize.sp, lineHeight = minuteSize.sp, fontWeight = FontWeight.Light, color = color.copy(alpha = color.alpha * 0.5f), maxLines = 1, modifier = Modifier.alignByBaseline())
        Text(rest, fontSize = minuteSize.sp, lineHeight = minuteSize.sp, fontWeight = FontWeight.Light, color = color, maxLines = 1, modifier = Modifier.alignByBaseline())
    }
}

/** fork:shelf-details motion - OK's request for the home's pictures, answered by the next frame's draw. */
internal class ShelfSnapshotRequest {
    var serial by mutableIntStateOf(0)
    var pending: CompletableDeferred<ShelfSnapshots>? = null

    companion object {
        const val WAIT_MS = 250L
    }
}

internal class ShelfSnapshots(val art: ImageBitmap?, val whole: ImageBitmap?)
