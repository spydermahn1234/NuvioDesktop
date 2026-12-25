package com.nuvio.app.features.music.nebula

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicPlayMode
import com.nuvio.app.features.music.MusicPlayer
import com.nuvio.app.features.music.library.MusicLibraryRepository
import com.nuvio.app.features.music.library.addonLinks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Where an album's audio comes from. */
internal enum class MusicSource { YouTube, Addon }

/** What the album page knows about the music addon for this album. */
internal sealed interface NebulaOffer {
    data object Checking : NebulaOffer
    data class Available(val match: StoredLookup) : NebulaOffer {
        val matched: Int get() = match.trackIds.count { it != null }
    }
    data object NotFound : NebulaOffer
    data class LookupFailed(val reason: String) : NebulaOffer
}

/**
 * The album page's addon state: the lookup, which source is chosen, and starting playback from the
 * addon. YouTube Music playback stays exactly as it was; this only decides which album the Play,
 * Shuffle and track taps hand to the player.
 */
@Stable
internal class NebulaAlbumController(
    private val album: MusicAlbum,
    private val player: MusicPlayer,
    private val scope: CoroutineScope,
) {
    var offer by mutableStateOf<NebulaOffer>(NebulaOffer.Checking)
        private set
    var chosen by mutableStateOf(MusicSource.YouTube)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var job: Job? = null

    /** The album with its tracks pointed at the addon, once the addon has it. Its availability is the addon's. */
    val preparedAlbum: MusicAlbum?
        get() = (offer as? NebulaOffer.Available)?.let { NebulaMusicSource.prepare(album, it.match) }

    /** True while the player holds this album's addon copy, whichever source the switch now shows. */
    val playingFromAddon: Boolean
        get() = player.state.value.let { s -> s.album?.browseId == album.browseId && s.track?.let(NebulaMusicSource::owns) == true }

    /** True when Play, Shuffle and track taps should use the addon. */
    val active: Boolean get() = chosen == MusicSource.Addon && offer is NebulaOffer.Available

    fun choose(source: MusicSource) {
        chosen = source
        // Chosen by hand: the whole of Music's own choice leaves this album alone.
        NebulaMusicSource.keepOnYouTube(album.browseId, source == MusicSource.YouTube)
        error = null
    }

    suspend fun check() {
        offer = NebulaOffer.Checking
        offer = when (val found = NebulaMusicSource.find(album)) {
            is NebulaAlbumLookup.Found -> NebulaOffer.Available(found.match).also {
                // An album YouTube Music has no playable track for is only playable from the addon: start there.
                if (album.tracks.none { t -> t.isAvailable } || (MusicLibraryRepository.state.value.settings.preferAddon && !NebulaMusicSource.keptOnYouTube(album.browseId))) chosen = MusicSource.Addon
            }
            NebulaAlbumLookup.NotFound -> NebulaOffer.NotFound.also { chosen = MusicSource.YouTube }
            is NebulaAlbumLookup.Failed -> NebulaOffer.LookupFailed(found.reason).also { chosen = MusicSource.YouTube }
        }
    }

    fun play(trackIndex: Int, mode: MusicPlayMode, shuffled: Boolean) {
        val available = offer as? NebulaOffer.Available ?: return
        job?.cancel()
        job = scope.launch {
            error = null
            player.play(NebulaMusicSource.prepare(album, available.match), trackIndex = trackIndex, mode = mode, shuffled = shuffled)
        }
    }
}

/**
 * The controller for [album], or null when no addon link is set (the album page then looks exactly as
 * it did). It looks the album up once the page opens, and again when [retry] changes.
 */
@Composable
internal fun rememberNebulaAlbumController(album: MusicAlbum, player: MusicPlayer, retry: Int): NebulaAlbumController? {
    remember { MusicLibraryRepository.ensureLoaded() }
    val links = MusicLibraryRepository.state.collectAsState().value.settings.addonLinks()
    val scope = rememberCoroutineScope()
    val controller = remember(album.browseId, links) { NebulaAlbumController(album, player, scope) }
    if (nebulaAddons(links).isEmpty()) return null
    // fork:music-source - only YouTube Music, unless it has nothing of this album to play.
    if (MusicLibraryRepository.state.collectAsState().value.settings.addonOff && album.tracks.any { it.isAvailable }) return null
    // An album only the addon has is already the addon's copy: no search, no YouTube Music / Addon switch.
    if (parseAddonAlbumId(album.browseId) != null) return null
    LaunchedEffect(controller, retry) { controller.check() }
    return controller
}
