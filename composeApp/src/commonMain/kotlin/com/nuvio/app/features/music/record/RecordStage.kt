// FORK (Spyder): Nick's Side A, side B, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.record

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.features.music.MusicPlayerState
import com.nuvio.app.features.music.booklet.SongStories
import com.nuvio.app.features.music.coverUrl
import kotlinx.coroutines.delay

/**
 * fork:side-a-side-b - the Stage's case slot while a record plays: the [RecordTurntable] at the same [size], one fixed line of
 * liner notes across its top, and "Turn it over" over it while the side has ended ([onFlip]; OK does the same, see
 * MusicNowPlaying). Nothing here changes size: the line is always there, empty without a story.
 */
@Composable
internal fun RecordStage(
    state: MusicPlayerState,
    record: RecordPlayState,
    reduced: Boolean,
    size: Dp,
    onFlip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tracks = state.album?.tracks.orEmpty()
    val side = record.sides.sides.getOrNull(record.side)
    fun lengthOf(index: Int): Long = (tracks.getOrNull(index)?.durationSeconds ?: 0) * 1_000L
    val sideLengthMs = side?.trackIndices?.sumOf { lengthOf(it) } ?: 0L
    val sideElapsedMs = (side?.trackIndices?.takeWhile { it != state.trackIndex }?.sumOf { lengthOf(it) } ?: 0L) + state.positionMs
    val title = state.track?.title.orEmpty()
    val label = RecordSideRules.labelText(record.sides, state.trackIndex, title)
    val artist = (state.track?.artists?.firstOrNull() ?: state.album?.artists?.firstOrNull())?.name.orEmpty()
    // The kept story only, never a request: the booklet panel asks for it.
    val liner = remember(artist, title) {
        runCatching { SongStories.peek(artist, title) }.getOrNull()?.let { it.made ?: it.meaning ?: it.after }.orEmpty()
    }

    // Dropped on when the record starts; lifted at the end of a side; turned over and dropped again on flip.
    var phase by remember(state.album?.browseId) { mutableStateOf(RecordTurntablePhase.Dropping) }
    LaunchedEffect(state.album?.browseId, record.awaitingFlip, reduced) {
        if (record.awaitingFlip) {
            phase = RecordTurntablePhase.Lifted
            return@LaunchedEffect
        }
        if (phase == RecordTurntablePhase.Lifted) {
            phase = RecordTurntablePhase.Flipping
            if (!reduced) delay(RecordTurntableRules.durationMs(RecordTurntablePhase.Flipping))
        }
        if (phase != RecordTurntablePhase.Playing) {
            phase = RecordTurntablePhase.Dropping
            if (!reduced) delay(RecordTurntableRules.durationMs(RecordTurntablePhase.Dropping))
        }
        phase = RecordTurntablePhase.Playing
    }

    Box(modifier.size(size)) {
        RecordTurntable(
            coverUrl = state.coverUrl,
            labelText = label,
            phase = phase,
            spinning = state.isPlaying && !reduced,
            reduced = reduced,
            sideElapsedMs = sideElapsedMs,
            sideLengthMs = sideLengthMs,
            size = size,
        )
        Text(
            liner,
            Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 8.dp, end = size * 0.25f),
            color = Color(0xFFE8DFD2),
            fontSize = 11.sp,
            fontFamily = FontFamily.Serif,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (record.awaitingFlip) {
            val next = record.sides.sides.getOrNull(record.side + 1)?.letter
            Column(
                Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .clickable(onClick = onFlip)
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Turn it over", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Serif)
                Text(
                    if (next != null) "Side $next next · press OK" else "Press OK",
                    color = Color(0xFFCFC6B8),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
