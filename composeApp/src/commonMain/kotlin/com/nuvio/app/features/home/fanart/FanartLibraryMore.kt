// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.home.fanart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.loadLibraryServerSections
import com.nuvio.app.features.home.loadMoreLibraryServerSection
import com.nuvio.app.features.library.LibraryItem
import com.nuvio.app.features.library.libraryHistorySection
import com.nuvio.app.features.library.libraryHistoryTitles
import com.nuvio.app.features.playlist.PlaylistRepository
import com.nuvio.app.features.playlist.playlistLibrarySection
import com.nuvio.app.features.servers.ServerRepository
import com.nuvio.app.features.watched.WatchedItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the Library holds besides the saved titles: your playlists, what you watched, and your media servers' libraries. */
internal class LibraryMore(val rows: List<HomeCatalogSection>, val loadMore: (HomeCatalogSection) -> Unit)

/** The rows the Library of before had and the look's did not (Nick, Dec 24, with the old pages removed). */
@Composable
internal fun rememberLibraryMore(saved: List<LibraryItem>, watched: Collection<WatchedItem>): LibraryMore {
    val playlists by remember {
        PlaylistRepository.ensureLoaded()
        PlaylistRepository.playlists
    }.collectAsStateWithLifecycle()
    // Off the UI thread: it goes through the whole watched history, which can be thousands of items.
    val history by produceState<HomeCatalogSection?>(null, watched, saved) {
        value = withContext(Dispatchers.Default) {
            libraryHistorySection(libraryHistoryTitles(watched.toList(), saved.associateBy { it.id }, cached = MetaDetailsRepository::peekAny))
        }
    }
    val servers by remember {
        ServerRepository.ensureLoaded()
        ServerRepository.uiState
    }.collectAsStateWithLifecycle()
    var serverRows by remember { mutableStateOf<List<HomeCatalogSection>>(emptyList()) }
    LaunchedEffect(servers.revision) { serverRows = loadLibraryServerSections() }
    val scope = rememberCoroutineScope()
    return LibraryMore(
        rows = remember(playlists, history, serverRows) { listOfNotNull(playlistLibrarySection(playlists), history) + serverRows },
        loadMore = { asked ->
            val current = serverRows.firstOrNull { it.key == asked.key }
            if (current != null && current.hasMore && !current.isLoadingMore) {
                serverRows = serverRows.map { if (it.key == current.key) it.copy(isLoadingMore = true) else it }
                scope.launch {
                    val next = loadMoreLibraryServerSection(current)
                    // Failed: it stops there, and is not asked again at every scroll to the end.
                    serverRows = serverRows.map { if (it.key != current.key) it else next ?: it.copy(isLoadingMore = false, hasMore = false) }
                }
            }
        },
    )
}
