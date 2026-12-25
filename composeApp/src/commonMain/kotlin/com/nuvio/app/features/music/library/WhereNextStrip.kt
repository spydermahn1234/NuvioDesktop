package com.nuvio.app.features.music.library

import com.nuvio.app.core.ui.collectIsKeyboardFocusedAsState
import com.nuvio.app.core.ui.smoothBorder
import com.nuvio.app.core.ui.NuvioGlass
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.hoverable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.music.MusicCover
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * HTPC phase 3: "Where next from X?" on the artist page, under the release eras. It builds by itself, but lazily (the
 * artist's own other genres decide the direction; [ladderOutFrom] does the work): about [WHERE_NEXT_START_DELAY_MS]
 * after the page opens, or as soon as focus reaches the strip's heading, and only if the person is still on the page.
 * The build queues behind other MusicBrainz calls ([BackgroundWork]). A built ladder is kept per artist and direction in
 * memory and on disk for a week ([WhereNextLadders]), so coming back to the page is instant and costs no call. Refresh
 * rebuilds it; a setting (Music settings) turns automatic building off, and then the strip waits for "Show where next".
 *
 *  - Five rung cards (empty shapes while loading, so the layout does not jump).
 *  - Direction chips, from the ladder's own destination and its alternatives; focusing or clicking one rebuilds the strip.
 *  - A "Similar in your library" row from the constellation links.
 *  - Enter or a click on a rung opens an audition panel under the strip: its hook starts playing, with Save and Close.
 */

/** The saved artists most like [artist] by the library's tag similarity ([buildConstellationGraph]), best first. */
internal fun similarInLibrary(artist: LibraryArtist, all: List<LibraryArtist>, limit: Int = 8): List<LibraryArtist> {
    val byId = all.associateBy { it.id }
    return buildConstellationGraph(all).neighbours(artist.id).mapNotNull { byId[it.first] }.take(limit)
}

/** How long the artist page stays open before its ladder is built, when focus has not reached the strip sooner. */
internal const val WHERE_NEXT_START_DELAY_MS = 1_500L

/** An artist from the Library as a round portrait with the name under it; a ring on hover or focus. */
@Composable
private fun SimilarPortrait(artist: LibraryArtist, onOpen: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsKeyboardFocusedAsState()
    val hovered by source.collectIsHoveredAsState()
    Column(
        Modifier
            .width(140.dp)
            .hoverable(source)
            .clickable(interactionSource = source, indication = null, onClick = onOpen),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.smoothBorder(2.dp, if (hovered || focused) colors.accent else NuvioGlass.EdgeColor, CircleShape).padding(3.dp)) {
            MusicCover(artist.art.thumb, artist.name, size = 120.dp, circle = true)
        }
        Text(
            artist.name,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** A pill the d-pad can reach: the glass, a ring on focus, Enter or click to activate. */
@Composable
private fun FocusPill(text: String, selected: Boolean, onActivate: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsKeyboardFocusedAsState()
    val hovered by source.collectIsHoveredAsState()
    val shape = RoundedCornerShape(24.dp)
    Text(
        text = text,
        fontSize = 22.sp,
        color = if (selected) colors.onAccent else colors.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .musicGlass(shape, raised = hovered, selected = selected, keyFocused = focused)
            .hoverable(source)
            .clickable(interactionSource = source, indication = null, onClick = onActivate)
            .padding(horizontal = 18.dp, vertical = 8.dp),
    )
}

private val CARD_WIDTH = 190.dp

/** An empty card shape while the strip builds, the same size as a real one so nothing jumps. */
@Composable
private fun PlaceholderCard() {
    val colors = MaterialTheme.nuvio.colors
    Box(Modifier.width(CARD_WIDTH).height(CARD_WIDTH + 64.dp).musicGlass(RoundedCornerShape(14.dp)))
}
