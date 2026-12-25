package com.nuvio.app.features.music.playlist

import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.FanartMenu
import com.nuvio.app.core.ui.FanartWordButton
import com.nuvio.app.core.ui.NuvioAlertDialog
import com.nuvio.app.core.ui.NuvioTextField
import com.nuvio.app.core.ui.PosterZoomOverlayAction
import com.nuvio.app.core.ui.TextButton
import com.nuvio.app.core.ui.secondaryClick
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.music.MusicPlayMode
import com.nuvio.app.features.music.MusicPlayback
import com.nuvio.app.features.music.MusicPlayer
import com.nuvio.app.features.music.formatMusicTime
import com.nuvio.app.features.settings.EditorInset
import com.nuvio.app.features.settings.FanartEditorPage

/**
 * fork:music-playlists - changing one playlist, in the look (fork:fanart-look): what can be done with it as words, then its
 * songs. OK on a song says what can be done with that one: play from it, move it, take it out, its album, its artist.
 */
@Composable
fun MusicPlaylistScreen(
    playlistId: String,
    onBack: () -> Unit,
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    player: MusicPlayer = MusicPlayback.player,
) {
    val playlists by MusicPlaylistRepository.playlists.collectAsStateWithLifecycle()
    val playlist = playlists.firstOrNull { it.id == playlistId }
    val state by player.state.collectAsStateWithLifecycle()
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var chosenMode by rememberSaveable(playlistId) { mutableStateOf(player.state.value.mode) }

    if (playlist == null) {
        FanartEditorPage(listOf("Music", "Playlist"), onBack, modifier, answers = { FanartWordButton(onBack) { Text("Back") } }) {
            item { Text("This playlist is gone.", Modifier.padding(start = EditorInset), style = MaterialTheme.typography.bodyLarge) }
        }
        return
    }
    val loaded = state.album?.browseId == playlistAlbumId(playlist.id)
    val mode = if (loaded) state.mode else chosenMode
    fun start(index: Int, shuffled: Boolean) {
        if (playlist.tracks.isEmpty()) return
        player.play(playlist.asAlbum(), trackIndex = index, mode = mode, shuffled = shuffled)
    }
    fun playFrom(index: Int) = if (loaded) player.jumpTo(index) else start(index, shuffled = false)

    FanartEditorPage(
        crumbs = listOf("Music", playlist.name),
        onBack = onBack,
        modifier = modifier,
        answers = {
            val some = playlist.tracks.isNotEmpty()
            FanartWordButton({ if (loaded) player.togglePlayback() else start(0, shuffled = false) }, enabled = some) {
                Text(if (!loaded) "Play" else if (state.playWhenReady) "Pause" else "Go on")
            }
            FanartWordButton({
                if (loaded) player.setShuffled(!state.shuffled) else start(playlist.tracks.indices.random(), shuffled = true)
            }, enabled = some) { Text(if (loaded && state.shuffled) "In order" else "Shuffle") }
            FanartWordButton({
                val next = if (mode == MusicPlayMode.Video) MusicPlayMode.Audio else MusicPlayMode.Video
                chosenMode = next
                if (loaded) player.switchMode(next)
            }) { Text(if (mode == MusicPlayMode.Video) "Sound only" else "With video") }
            FanartWordButton({ renaming = true }) { Text("Rename") }
            FanartWordButton({ deleting = true }) { Text("Delete") }
            FanartWordButton(onBack) { Text("Back") }
        },
    ) {
        item(key = "facts") {
            Text(
                if (playlist.tracks.isEmpty()) "No songs yet. Add them from the menu of any song."
                else listOfNotNull(playlistSummary(playlist), playlist.importedFrom?.let { "from $it" }).joinToString(", "),
                Modifier.padding(start = EditorInset),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        itemsIndexed(playlist.tracks, key = { _, t -> t.videoId }) { index, track ->
            PlaylistSongRow(track, index + 1, current = loaded && state.track?.videoId == track.videoId) { menuFor = track.videoId }
        }
    }

    val at = playlist.tracks.indexOfFirst { it.videoId == menuFor }
    if (at >= 0) {
        val track = playlist.tracks[at]
        FanartMenu(
            title = track.title,
            actions = listOfNotNull(
                PosterZoomOverlayAction(Icons.Rounded.PlayArrow, "Play from here", onSelected = { playFrom(at) }),
                PosterZoomOverlayAction(Icons.Rounded.KeyboardArrowUp, "Move up", onSelected = { MusicPlaylistRepository.move(playlist.id, at, at - 1) }).takeIf { at > 0 },
                PosterZoomOverlayAction(Icons.Rounded.KeyboardArrowDown, "Move down", onSelected = { MusicPlaylistRepository.move(playlist.id, at, at + 1) })
                    .takeIf { at < playlist.tracks.lastIndex },
                PosterZoomOverlayAction(Icons.Rounded.Close, "Take it out", onSelected = { MusicPlaylistRepository.remove(playlist.id, at) }),
                track.albumBrowseId?.let { id -> PosterZoomOverlayAction(Icons.Rounded.PlayArrow, "Its album", onSelected = { onAlbumClick(id) }) },
                track.artists.firstOrNull()?.browseId?.let { id -> PosterZoomOverlayAction(Icons.Rounded.PlayArrow, "Its artist", onSelected = { onArtistClick(id) }) },
            ),
            onDismiss = { menuFor = null },
        )
    }
    if (renaming) RenamePlaylistDialog(playlist.name, onDismiss = { renaming = false }) { MusicPlaylistRepository.rename(playlist.id, it) }
    if (deleting) {
        NuvioAlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete “${playlist.name}”?") },
            text = { Text("The playlist goes; the songs stay on YouTube Music.") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    MusicPlaylistRepository.delete(playlist.id)
                    onBack()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } },
        )
    }
}

/** A song: light, very heavy with the keys or the mouse on it; the one that plays has the accent's number. */
@Composable
internal fun PlaylistSongRow(track: PlaylistTrack, number: Int, current: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val focused by source.collectIsFocusedAsState()
    val lit = hovered || focused
    val type = MaterialTheme.typography.bodyLarge
    Row(
        Modifier
            .fillMaxWidth()
            .hoverable(source)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .secondaryClick(onClick)
            .padding(start = EditorInset)
            .heightIn(min = 34.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$number", Modifier.width(44.dp), color = if (current) FanartInk.Accent else FanartInk.Light.copy(alpha = 0.6f), style = type)
        Text(
            track.title, Modifier.weight(1f, fill = false), color = FanartInk.Light, style = type, fontSize = 24.sp, lineHeight = 30.sp,
            fontWeight = if (lit) FontWeight.Black else FontWeight.ExtraLight, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(
            listOfNotNull(track.artists.joinToString(", ") { it.name }.ifEmpty { null }, track.albumTitle, formatMusicTime(track.durationSeconds * 1000L).takeIf { track.durationSeconds > 0 }).joinToString(", "),
            Modifier.weight(1f, fill = false), color = FanartInk.Light.copy(alpha = 0.75f), style = type, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun RenamePlaylistDialog(current: String, onDismiss: () -> Unit, onRename: (String) -> Unit) {
    var name by remember { mutableStateOf(current) }
    NuvioAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename playlist") },
        text = { NuvioTextField(value = name, onValueChange = { name = it }, modifier = Modifier.fillMaxWidth()) },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onRename(name); onDismiss() }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
