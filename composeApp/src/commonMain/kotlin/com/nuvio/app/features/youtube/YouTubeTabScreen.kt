package com.nuvio.app.features.youtube

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Queue
import com.nuvio.app.core.ui.nuvio
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.NuvioModalDialog
import androidx.compose.ui.input.key.key
import com.nuvio.app.features.player.PlayerLaunch
import kotlinx.coroutines.flow.distinctUntilChanged

/*
 * fork:youtube-mode
 *
 * The YouTube tab: the signed-in account's home feed and subscriptions as a grid. Picking a video
 * resolves it through the music resolver (restricted-client retry plus a stream probe) and hands it
 * to the ordinary player. First version: no channels, search, Shorts, live or watch-history sync.
 */

/** Whether the YouTube tab is in the navigation. */
@Composable
fun rememberYouTubeTabVisible(): Boolean {
    val enabled by remember { YouTubeFeedRepository.tabEnabled }.collectAsStateWithLifecycle()
    return enabled == true
}

@Composable
fun YouTubeTabScreen(
    onPlay: (PlayerLaunch) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    com.nuvio.app.features.youtube.fanart.FanartTubeScreen(onPlay, onOpenSettings, modifier)
}

/** [YouTubeTabScreen]'s selection for the subscribed-channels list, beside the feed kinds' names. */
internal const val CHANNELS_VIEW = "Channels"

/** [YouTubeTabScreen]'s selection for the playlist library. */
internal const val PLAYLISTS_VIEW = "Playlists"

/** [YouTubeTabScreen]'s selection for the queue ([YouTubeWatchQueue]). */
internal const val QUEUE_VIEW = "Queue"

/** [video]'s top comments, read-only, a page at a time as the list is scrolled. */
@Composable
internal fun CommentsDialog(video: YouTubeVideo, title: String, onDismiss: () -> Unit) {
    var comments by remember(video.videoId) { mutableStateOf<List<YouTubeComment>>(emptyList()) }
    var continuation by remember(video.videoId) { mutableStateOf<String?>(null) }
    var loading by remember(video.videoId) { mutableStateOf(true) }
    var failed by remember(video.videoId) { mutableStateOf(false) }
    // How many pages have been asked for; the first has no token, so it is told apart by this.
    var requested by remember(video.videoId) { mutableStateOf(1) }
    LaunchedEffect(video.videoId, requested) {
        loading = true
        val page = YouTubeFeedRepository.comments(video.videoId, continuation.takeIf { requested > 1 })
        if (page == null) {
            failed = true
        } else {
            failed = false
            val seen = comments.mapTo(HashSet()) { it.id }
            comments = comments + page.comments.filter { it.id !in seen }
            continuation = page.continuation
        }
        loading = false
    }
    val listState = rememberLazyListState()
    LaunchedEffect(listState) {
        snapshotFlow {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            last >= listState.layoutInfo.totalItemsCount - 4
        }.distinctUntilChanged().collect { nearEnd ->
            if (nearEnd && !loading && !failed && continuation != null) requested++
        }
    }
    NuvioModalDialog(
        onDismissRequest = onDismiss,
        title = "Comments",
        subtitle = title,
        maxWidth = 720.dp,
        actions = { FilledTonalButton(onClick = onDismiss) { Text("Close") } },
    ) {
        when {
            comments.isEmpty() && loading -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            comments.isEmpty() && failed -> Text(
                "YouTube didn't send the comments. Try again shortly.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            comments.isEmpty() -> Text(
                "No comments, or comments are turned off for this video.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                lazyItems(comments, key = { it.id }) { comment -> CommentRow(comment) }
                if (loading || (failed && continuation != null)) {
                    item(key = "more") {
                        Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                            if (loading) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            } else {
                                FilledTonalButton(onClick = { failed = false; requested++ }) { Text("Couldn't load more. Try again") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentRow(comment: YouTubeComment) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        NuvioAsyncImage(
            model = comment.avatarUrl,
            contentDescription = null,
            modifier = Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
            contentScale = ContentScale.Crop,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = listOfNotNull(
                    "Pinned".takeIf { comment.pinned },
                    comment.author.takeIf { it.isNotBlank() },
                    comment.published,
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(comment.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            // Likes only: the replies are not loaded, so their count would point at nothing to read.
            val counts = listOfNotNull(comment.likes?.let { "$it likes" })
            if (counts.isNotEmpty()) {
                Text(
                    text = counts.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** "Save to playlist": the account's playlists with a tick on those already holding [video]; a click adds or removes. */
@Composable
internal fun SaveToPlaylistDialog(
    video: YouTubeVideo,
    onDismiss: () -> Unit,
    onToggle: (YouTubePlaylistOption, Boolean) -> Unit,
) {
    var options by remember(video.videoId) { mutableStateOf<List<YouTubePlaylistOption>?>(null) }
    var failed by remember(video.videoId) { mutableStateOf(false) }
    LaunchedEffect(video.videoId) {
        val found = YouTubeFeedRepository.playlistOptions(video.videoId)
        if (found == null) failed = true else options = found
    }
    NuvioModalDialog(
        onDismissRequest = onDismiss,
        title = "Save to playlist",
        subtitle = video.title,
        maxWidth = 480.dp,
        actions = { FilledTonalButton(onClick = onDismiss) { Text("Done") } },
    ) {
        val current = options
        when {
            failed -> Text(
                "YouTube didn't list your playlists. Try again shortly.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            current == null -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            current.isEmpty() -> Text(
                "This account has no playlists to save to.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> current.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            val add = !option.containsVideo
                            onToggle(option, add)
                            options = current.map { if (it.playlistId == option.playlistId) it.copy(containsVideo = add) else it }
                        }
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = if (option.containsVideo) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                        contentDescription = null,
                        tint = if (option.containsVideo) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(option.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}
