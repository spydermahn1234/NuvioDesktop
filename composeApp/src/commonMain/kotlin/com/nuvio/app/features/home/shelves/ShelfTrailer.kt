package com.nuvio.app.features.home.shelves

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.home.components.HomeHeroTrailerSurface
import com.nuvio.app.features.home.isOffCatalogHeroItem
import com.nuvio.app.features.trailer.HeroTrailerMetadataService

/*
 * fork:shelf-home v3 - phase 5, the trailer behind the art (board V3Art; plan in design-notes/home-shelves-v3.md).
 *
 * After 4 s still on a title in Browse, the title's hero trailer plays, always muted, with a 4 dp progress line along
 * the very top in the accent and "● TRAILER · MUTED" under the clock. It reuses the home hero's trailer: the same
 * lookup and ranking (HeroTrailerMetadataService: season-1-safe trailers, rankHeroTrailers, cached for the session)
 * and the same native surface (HomeHeroTrailerSurface, chromeless).
 *
 * The surface is a native mpv window: Compose can neither fade it nor draw over it, so a full-bleed trailer would
 * cover the breadcrumb, clock, title block and row. It therefore plays in the open part of the art, right of the title
 * block and between the status lines and the row (ShelfTrailerRules.window), fades in by starting black and lifting
 * (revealFadeMs), and is taken out of composition (so the player is released) the moment it should stop.
 */

/** The title whose trailer is looked up: a catalog type and id. */
internal data class ShelfTrailerSubject(val type: String, val id: String) {
    val key: String get() = "$type:$id"
}

/** Where the trailer window sits, in dp from the home's top left. */
internal data class ShelfTrailerWindow(val left: Float, val top: Float, val width: Float, val height: Float)

internal object ShelfTrailerRules {
    /** Still on one title this long (after the art's own 250 ms settle) before the trailer is looked up. */
    const val WAIT_MS = 4_000L

    /** The picture lifts from black over this long; the window's shade and the top line fade in as long. */
    const val FADE_MS = 600

    /** The progress line along the very top. */
    const val LINE_DP = 4

    // The 1080p frame's fixed places (ShelfHome.kt): the title block runs from x 96 to 1096, the status lines under
    // the clock from y 120 (up to three lines), the row's header at y 790 (840 with logos) counted from the bottom.
    private const val LEFT_DP = 1136f
    private const val RIGHT_MARGIN_DP = 96f
    private const val TOP_DP = 236f
    private const val ROW_HEADER_FROM_BOTTOM_DP = 1080f - 790f
    private const val GAP_ABOVE_ROW_DP = 40f
    private const val MIN_WIDTH_DP = 320f
    private const val MIN_HEIGHT_DP = 180f

    /** The title to ask about, or null for cards that have no trailer (folders, collections, music, live TV). */
    fun subject(card: ShelfCard?): ShelfTrailerSubject? = when (card) {
        null -> null
        is ShelfCard.Meta -> card.item.takeIf { it.id.isNotBlank() && it.type.isNotBlank() && !it.isOffCatalogHeroItem() && !ShelfLiveRules.isLive(card) }
            ?.let { ShelfTrailerSubject(it.type, it.id) }
        // An episode's card plays its show's trailer (the lookup keeps to season 1, so no spoilers).
        is ShelfCard.Progress -> card.item.takeIf { it.parentMetaId.isNotBlank() && it.parentMetaType.isNotBlank() }
            ?.let { ShelfTrailerSubject(it.parentMetaType, it.parentMetaId) }
        is ShelfCard.Folder -> null
    }

    /**
     * Whether the 4 s wait may start: browsing (active), a title with a trailer to ask about, somewhere to show it, and
     * not the title whose trailer already ended or failed while it stayed focused.
     */
    fun shouldArm(active: Boolean, key: String?, spentKey: String?, hasWindow: Boolean): Boolean =
        active && hasWindow && key != null && key != spentKey

    /** The line's filled share: position over duration, 0 while the length is unknown. */
    fun progress(positionMs: Long, durationMs: Long): Float =
        if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

    /**
     * The trailer's window, 16:9, right-aligned with the clock (96 from the right), from under the status lines down to
     * at most 40 above the row's header. Null when the home is too small for one; then no trailer starts.
     */
    fun window(widthDp: Float, heightDp: Float, topShiftDp: Float = 0f): ShelfTrailerWindow? {
        val right = widthDp - RIGHT_MARGIN_DP
        val top = TOP_DP + topShiftDp
        val bottomLimit = heightDp - ROW_HEADER_FROM_BOTTOM_DP - GAP_ABOVE_ROW_DP
        var width = right - LEFT_DP
        var height = width * 9f / 16f
        if (top + height > bottomLimit) {
            height = bottomLimit - top
            width = height * 16f / 9f
        }
        if (width < MIN_WIDTH_DP || height < MIN_HEIGHT_DP) return null
        return ShelfTrailerWindow(left = right - width, top = top, width = width, height = height)
    }
}
