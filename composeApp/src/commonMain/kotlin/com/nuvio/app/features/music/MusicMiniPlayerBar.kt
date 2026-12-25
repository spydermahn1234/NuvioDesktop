package com.nuvio.app.features.music

import com.nuvio.app.core.ui.collectIsKeyboardFocusedAsState
import androidx.compose.foundation.layout.offset
import com.nuvio.app.core.ui.ditheredBackground
import com.nuvio.app.core.ui.NuvioGlass
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import com.nuvio.app.core.ui.nuvio

/** The addon's quality tag ("FLAC") while its audio is what plays; a real video carries YouTube's own sound. */
internal fun qualityTag(state: MusicPlayerState): String? =
    state.track?.videoId?.let(com.nuvio.app.features.music.nebula.NebulaMusicSource::qualityOf)
        ?.takeUnless { state.mode == MusicPlayMode.Video && !state.lyricVideo }

/** [withQuality] false leaves the quality tag out, for a player that shows it as a pill of its own. (fork: upstream dropped the tag; kept here.) */
internal fun subtitle(state: MusicPlayerState, withQuality: Boolean = true): String {
    val artist = (state.track?.artists?.takeIf { it.isNotEmpty() } ?: state.album?.artists.orEmpty())
        .joinToString(", ") { it.name }
    val quality = if (withQuality) qualityTag(state) else null
    // fork:music-radio - a radio, mix or playlist says which one it is playing from.
    return listOf(artist, state.albumTitle.orEmpty(), playingFromLabel(state.album).orEmpty(), quality.orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")
}

/**
 * A thick, rounded bar you can click, drag or step with the d-pad. [fraction] and what [onSeek] receives are both
 * 0..1; [onNudge] gets -1 or +1 for Left and Right. Focused or dragged, the track grows and a handle appears.
 */
@Composable
internal fun SeekBar(
    fraction: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onNudge: ((Int) -> Unit)? = null,
    /** The app's glass for the track (a faint fill and a light edge) instead of the flat grey. */
    glass: Boolean = false,
    /** fork:music - the text shown above the pointer while it hovers the bar (a time), given the place as 0..1. */
    hoverLabel: ((Float) -> String)? = null,
    /** fork:music - the colour of the played part; the app's accent when null (the dock tints it from the cover). */
    fill: Color? = null,
) {
    val colors = MaterialTheme.nuvio.colors
    // The pointer handlers below are set up once (keyed on [enabled] only), so they read the latest [onSeek] through this:
    // the caller's lambda holds the song's length, and a stale one seeked a new song by the old song's length.
    val seekNow by androidx.compose.runtime.rememberUpdatedState(onSeek)
    var hover by remember { mutableStateOf<Float?>(null) }
    var widthPx by remember { mutableIntStateOf(0) }
    // While dragging, follow the finger rather than the (older) playback position.
    var dragging by remember { mutableStateOf<Float?>(null) }
    val shown = (dragging ?: fraction).coerceIn(0f, 1f)
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsKeyboardFocusedAsState()
    val active = focused || dragging != null
    val trackHeight by animateDpAsState(if (active) 10.dp else 6.dp)
    val track = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .height(28.dp)
            .onSizeChanged { widthPx = it.width }
            .pointerInput(hoverLabel != null && enabled) {
                if (hoverLabel == null || !enabled) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        hover = if (event.type == PointerEventType.Exit) null
                        else event.changes.firstOrNull()?.position?.x?.let { (it / size.width).coerceIn(0f, 1f) }
                    }
                }
            }
            .focusable(enabled = enabled, interactionSource = source)
            .onKeyEvent { event ->
                if (onNudge == null || event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionLeft -> { onNudge(-1); true }
                    Key.DirectionRight -> { onNudge(1); true }
                    else -> false
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset -> seekNow((offset.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                var last = 0f
                detectDragGestures(
                    onDragStart = { offset: Offset ->
                        last = (offset.x / size.width).coerceIn(0f, 1f)
                        dragging = last
                    },
                    onDrag = { change, _ ->
                        last = (change.position.x / size.width).coerceIn(0f, 1f)
                        dragging = last
                    },
                    onDragEnd = {
                        seekNow(last)
                        dragging = null
                    },
                    onDragCancel = { dragging = null },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.fillMaxWidth().height(trackHeight).clip(track).then(
                if (glass) Modifier.ditheredBackground(NuvioGlass.Fill, track).border(1.dp, NuvioGlass.EdgeColor, track)
                else Modifier.background(Color.White.copy(alpha = 0.20f)),
            ),
        )
        Box(Modifier.fillMaxWidth(shown).height(trackHeight).clip(track).background(fill ?: colors.accent))
        if (active && enabled) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(shown.coerceIn(0.001f, 0.999f)))
                Box(Modifier.size(20.dp).clip(CircleShape).background(Color.White))
                Spacer(Modifier.weight((1f - shown).coerceIn(0.001f, 0.999f)))
            }
        }
        val at = hover
        if (at != null && hoverLabel != null && enabled) {
            val lift = with(androidx.compose.ui.platform.LocalDensity.current) { 26.dp.roundToPx() }
            val half = with(androidx.compose.ui.platform.LocalDensity.current) { 22.dp.roundToPx() }
            Text(
                hoverLabel(at),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textPrimary,
                maxLines = 1,
                modifier = Modifier
                    .offset { androidx.compose.ui.unit.IntOffset((at * widthPx).toInt().minus(half).coerceIn(0, (widthPx - 2 * half).coerceAtLeast(0)), -lift) }
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}
