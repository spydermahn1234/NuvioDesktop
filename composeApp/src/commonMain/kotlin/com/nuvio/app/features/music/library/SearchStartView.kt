package com.nuvio.app.features.music.library

import com.nuvio.app.core.ui.collectIsKeyboardFocusedAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.nuvio

/**
 * The Music search screen before anything is typed. Rows of artwork cards: ladders to continue, ladder starters, the
 * genres the library holds, and recent searches as chips.
 *
 * Cards are sized from the width of the screen so a whole row is always on screen and none is cut off: 5 across on a
 * wide display, 4 or 3 on a narrower one. Each card is built from what the library already knows: the artists' own
 * pictures laid out as a collage, the colour their artwork gave, the genre's neighbours and the artists' names. A ladder
 * being continued looks its climbed artists' pictures up. Everything is reachable by d-pad (a focus ring and a small
 * scale), nothing is hover-only, and the rows keep 5% margins.
 */
private object StartType {
    val section = 34.sp
    val sectionNote = 20.sp
    val eyebrow = 16.sp
    val cardTitle = 30.sp
    val cardLine = 20.sp
    val chip = 24.sp
    const val FOCUS_SCALE = 1.05f
    const val CARD_ASPECT = 1.18f // width over height
}

@Composable
private fun StartSection(title: String, note: String, cards: @Composable () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    Column {
        Text(title, fontSize = StartType.section, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
        Text(note, fontSize = StartType.sectionNote, color = colors.textSecondary)
        // Vertical room for a focused card to grow without being clipped.
        Row(
            modifier = Modifier.padding(top = 14.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) { cards() }
    }
}

@Composable
private fun RecentChip(text: String, onClick: () -> Unit) {
    val colors = MaterialTheme.nuvio.colors
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsKeyboardFocusedAsState()
    val hovered by source.collectIsHoveredAsState()
    val scale by animateFloatAsState(if (focused) 1.06f else 1f)
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .height(56.dp)
            .musicGlass(shape, raised = hovered, keyFocused = focused)
            .hoverable(source)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(24.dp))
        Text(text, fontSize = StartType.chip, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The pictures filling the card's upper part: one large, two side by side, one large with two stacked, or a 2 by 2. */
@Composable
private fun Collage(pictures: List<String>, description: String, tint: Color) {
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(tint.copy(alpha = 0.55f), tint.copy(alpha = 0.15f))))) {
        @Composable
        fun tile(url: String, modifier: Modifier) = NuvioAsyncImage(
            model = url,
            contentDescription = description,
            modifier = modifier,
            contentScale = ContentScale.Crop,
        )
        when (pictures.size) {
            0 -> Unit
            1 -> tile(pictures[0], Modifier.fillMaxSize())
            2 -> Row(Modifier.fillMaxSize()) {
                tile(pictures[0], Modifier.weight(1f).fillMaxHeight())
                tile(pictures[1], Modifier.weight(1f).fillMaxHeight())
            }
            3 -> Row(Modifier.fillMaxSize()) {
                tile(pictures[0], Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    tile(pictures[1], Modifier.weight(1f).fillMaxWidth())
                    tile(pictures[2], Modifier.weight(1f).fillMaxWidth())
                }
            }
            else -> Column(Modifier.fillMaxSize()) {
                Row(Modifier.weight(1f)) {
                    tile(pictures[0], Modifier.weight(1f).fillMaxHeight())
                    tile(pictures[1], Modifier.weight(1f).fillMaxHeight())
                }
                Row(Modifier.weight(1f)) {
                    tile(pictures[2], Modifier.weight(1f).fillMaxHeight())
                    tile(pictures[3], Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

/** The colour an artist's artwork gave, else a steady one per name, so a genre keeps its colour wherever it shows up. */
private fun tintFor(name: String, palette: Long?): Color =
    palette?.let { Color(it) } ?: run {
        val hash = genreKey(name).fold(7) { acc, c -> acc * 31 + c.code }
        Color.hsv(((hash % 360) + 360) % 360f, 0.55f, 0.62f)
    }

private fun Color.lighten(): Color = Color(
    red = red + (1f - red) * 0.35f, green = green + (1f - green) * 0.35f, blue = blue + (1f - blue) * 0.35f, alpha = 1f,
)
