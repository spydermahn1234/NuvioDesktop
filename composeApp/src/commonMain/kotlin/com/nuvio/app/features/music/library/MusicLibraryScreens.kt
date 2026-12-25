package com.nuvio.app.features.music.library

import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.nuvio

// region Library tab

@Composable
private fun LibraryTileFrame(onClick: (() -> Unit)?, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.musicKeyFocusRing(RoundedCornerShape(12.dp)).clickable(onClick = onClick) else Modifier)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

@Composable
internal fun LibraryIconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.nuvio.colors
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .musicKeyFocusRing(CircleShape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = if (enabled) colors.textSecondary else colors.textDisabled, modifier = Modifier.size(22.dp))
    }
}

// endregion

// region Add button

/**
 * The Add / Saved control of an artist page, the one difference between the two doors to it.
 * Add saves the artist (a previewed one is kept as it is, not fetched again); Saved is its
 * filled-in state and, when [onSavedClick] is given, takes it back out. While a saved artist is
 * being filled in it shows the step it is on; a merely previewed artist's background look-up
 * is not "adding", so the button stays a plain Add.
 */
@Composable
fun MusicAddToLibraryButton(
    artistId: String,
    modifier: Modifier = Modifier,
    onSavedClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.nuvio.colors
    LaunchedEffect(Unit) { MusicLibraryRepository.ensureLoaded() }
    val state by MusicLibraryRepository.state.collectAsStateWithLifecycle()
    val inLibrary = state.contains(artistId)
    val adding = inLibrary && state.working[artistId] != null
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = modifier
            .height(44.dp)
            .clip(shape)
            .then(
                if (inLibrary) Modifier.border(1.dp, colors.accent, shape)
                else Modifier.background(colors.accent),
            )
            .musicKeyFocusRing(shape).clickable(enabled = !inLibrary || (onSavedClick != null && !adding)) {
                if (inLibrary) onSavedClick?.invoke() else MusicLibraryRepository.add(artistId)
            }
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val tint = if (inLibrary) colors.accent else colors.onAccent
        Icon(
            imageVector = if (inLibrary) Icons.Rounded.Check else Icons.Rounded.Add,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = when {
                adding -> "Adding…"
                inLibrary -> "Saved"
                else -> "Add to library"
            },
            style = MaterialTheme.typography.titleMedium,
            color = tint,
        )
    }
}

// endregion

// region Artist page

// region rail

@Composable
internal fun InfoChip(text: String) {
    val colors = MaterialTheme.nuvio.colors
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = colors.textPrimary,
        modifier = Modifier
            .musicGlass(RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 5.dp),
    )
}

@Composable
internal fun OutlinedAction(icon: ImageVector, text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val shape = RoundedCornerShape(22.dp)
    val tint = if (enabled) colors.textPrimary else colors.textDisabled
    Row(
        modifier = Modifier
            .height(44.dp)
            .musicGlass(shape)
            .musicKeyFocusRing(shape).clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Text(text, style = MaterialTheme.typography.titleMedium, color = tint)
    }
}

// endregion

// region pane

/** A single (or any one-track release) plays on a click; anything longer opens its album page. */
internal fun LibraryRelease.playsOnClick(): Boolean = kind == ReleaseKind.Single || trackCount == 1

// endregion

// region dialogs

// endregion

// region shared bits

internal fun formatCount(n: Long): String = when {
    n >= 1_000_000 -> "${n / 100_000 / 10.0}M"
    n >= 1_000 -> "${n / 100 / 10.0}K"
    else -> n.toString()
}

// endregion

// endregion

// region Release details

// endregion

// region CD art lookup

/**
 * What the library knows about the album with YouTube Music id `albumBrowseId`: the release (label,
 * genres, mood, description, CD art...) and the artist it belongs to. [artist] may be an unsaved,
 * previewed artist: an album opened from Search shows the same details once its artist is looked up.
 */
data class LibraryAlbumInfo(val artist: LibraryArtist, val release: LibraryRelease) {
    /** The artist's other releases YouTube Music can play, one per record, newest first. */
    val more: List<LibraryRelease>
        get() = artist.releases
            .filter { it.isPlayable && it.ytBrowseId != release.ytBrowseId && !it.isDemo() }
            .distinctBy { it.dedupeKey() }
            // fork:essentials - the artist's best first (the Top albums ranking), then the newest.
            .sortedWith(
                compareBy<LibraryRelease> { r -> artist.topAlbumKeys.indexOf(r.key).takeIf { it >= 0 } ?: Int.MAX_VALUE }
                    .thenByDescending { it.releaseDate ?: it.year ?: "" },
            )
            .take(10)
}

// endregion
