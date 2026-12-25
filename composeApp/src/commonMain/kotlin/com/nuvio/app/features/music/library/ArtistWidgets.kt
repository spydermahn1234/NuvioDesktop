package com.nuvio.app.features.music.library

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.nuvio

/**
 * HTPC phase 8: the artist page's widgets, sized for a TV.
 *
 *  - [ArtistStatTiles]: fans, releases, playable and rating as large tiles (left rail, replacing the small stat row).
 *  - [ArtistWidgets]: the artist's top albums (the five ranked or starred ones) as large cards that open the release,
 *    a short bio that opens out on focus or click, and the "found through" line. Placed above the "Where next?" strip.
 */

/** The releases the page calls the artist's top ones, in rank order: [LibraryArtist.topAlbumKeys] that still exist, at most [limit]. */
internal fun artistTopReleases(artist: LibraryArtist, limit: Int = 5): List<LibraryRelease> =
    artist.topAlbumKeys.mapNotNull { key -> artist.releases.firstOrNull { it.key == key } }.distinctBy { it.key }.take(limit)

/** "8.3 / 10" style rating text, or null with no rating. */
internal fun ratingText(rating: Double?): String? =
    rating?.takeIf { it > 0.0 }?.let { "${(kotlin.math.round(it * 10) / 10.0)}" }

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun ArtistStatTiles(artist: LibraryArtist, totalCount: Int, playableCount: Int, modifier: Modifier = Modifier) {
    val tiles = buildList {
        artist.fans?.let { add(formatCount(it) to "fans") }
        add("$totalCount" to "releases")
        add("$playableCount" to "playable")
        ratingText(artist.rating)?.let { add("★ $it" to "rating") }
    }
    androidx.compose.foundation.layout.FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val colors = MaterialTheme.nuvio.colors
        tiles.forEach { (value, label) ->
            Column(
                Modifier.width(96.dp).clip(RoundedCornerShape(14.dp)).background(colors.surfaceCard).padding(vertical = 12.dp, horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(value, fontSize = 30.sp, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(label, fontSize = 20.sp, color = colors.textSecondary, maxLines = 1)
            }
        }
    }
}
