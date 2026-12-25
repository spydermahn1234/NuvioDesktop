package com.nuvio.app.features.music.library

import com.nuvio.app.core.ui.collectIsKeyboardFocusedAsState
import com.nuvio.app.core.ui.smoothBorder
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicAlbumSummary
import com.nuvio.app.features.music.MusicArtist
import com.nuvio.app.features.music.MusicArtistSummary
import com.nuvio.app.features.music.MusicCover
import kotlinx.coroutines.delay

/**
 * HTPC search split view (drawing part; the choices are in SearchPreviewModel.kt). Results sit in a left column and
 * this pane, on the right, follows the focused or hovered row:
 *
 *  - **Artist:** picture, name, their top releases (open the album), Add to library, Ladder from here, Open artist page.
 *  - **Album:** cover, title line, track list with lengths, Play, Climb into the sound of it, Open album.
 *
 * Nothing is fetched until focus has rested on a row for [PREVIEW_SETTLE_MS]; answers are kept in a small memo, so going
 * back to a row is instant. A failed fetch shows the basics already known from the result row and still offers Open.
 */
internal sealed interface SearchPreviewTarget {
    val id: String

    data class Artist(val summary: MusicArtistSummary) : SearchPreviewTarget {
        override val id: String get() = summary.browseId
    }

    data class Album(val summary: MusicAlbumSummary) : SearchPreviewTarget {
        override val id: String get() = summary.browseId
    }
}

private sealed interface Fetch<out T> {
    data object Loading : Fetch<Nothing>
    data object Failed : Fetch<Nothing>
    data class Ready<T>(val value: T) : Fetch<T>
}

private val artistMemo = PreviewMemo<String, MusicArtist>()
private val albumMemo = PreviewMemo<String, MusicAlbum>()

/** Wraps a result row: hovering or focusing it makes it the previewed one, and the previewed row is tinted. */
@Composable
internal fun PreviewRowFrame(selected: Boolean, onSelect: () -> Unit, content: @Composable (Modifier) -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    LaunchedEffect(hovered) { if (hovered) onSelect() }
    Box(
        Modifier
            .hoverable(source)
            .clip(RoundedCornerShape(8.dp))
            .then(if (selected) Modifier.background(colors.accent.copy(alpha = 0.14f)) else Modifier),
    ) {
        content(Modifier.onFocusChanged { if (it.hasFocus) onSelect() })
    }
}

/** Most tracks the album preview lists; the album page has the rest. */
private const val PREVIEW_TRACK_LIMIT = 12

@Composable
private fun PreviewLine(title: String, detail: String, art: String?, onClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsKeyboardFocusedAsState()
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (focused) colors.surfaceElevated else colors.surfaceCard)
            .then(if (focused) Modifier.smoothBorder(3.dp, colors.accent, shape) else Modifier)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        MusicCover(art, title, size = 72.dp)
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 26.sp, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detail.isNotBlank()) Text(detail, fontSize = 22.sp, color = colors.textSecondary)
        }
    }
}
