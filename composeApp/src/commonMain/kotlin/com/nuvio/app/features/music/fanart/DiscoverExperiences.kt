package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicAlbumSummary
import com.nuvio.app.features.music.MusicArtist
import com.nuvio.app.features.music.library.DiscoverConnection
import com.nuvio.app.features.music.library.LibraryArtist
import com.nuvio.app.features.music.library.MusicBrainzClient
import com.nuvio.app.features.music.library.PeopleCreditsBook
import com.nuvio.app.features.music.library.discoverArtistIdentity
import com.nuvio.app.features.music.library.discoverCreditConnections
import com.nuvio.app.features.music.library.discoverMbId
import com.nuvio.app.features.music.library.genreKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Independent presentations on the same curator queue, not replacement ranking algorithms. */
internal enum class DiscoverExperience(val label: String, val fact: String) {
    Meet("Meet", "Original artist discovery"),
    Audition("The Audition", "Three sides of an artist"),
    Connection("The Connection", "Follow documented music credits"),
    Crate("The Crate", "Discover complete records");

    companion object {
        fun from(value: String): DiscoverExperience = entries.firstOrNull { it.name == value } ?: Meet
    }
}

internal data class DiscoverAudition(val index: Int, val title: String, val label: String)

internal object DiscoverExperienceRules {
    /** Use the existing top tracks, prefer different releases for the second and third choices. No invented acoustic traits. */
    fun auditions(album: MusicAlbum?): List<DiscoverAudition> {
        val tracks = album?.tracks ?: return emptyList()
        val available = tracks.indices.filter { tracks[it].isAvailable }
        val unique = FanartDiscoverRules.songs(available.map { tracks[it].title }).map { available[it] }
        val first = unique.firstOrNull() ?: return emptyList()
        val choices = mutableListOf(first)
        val remaining = unique.drop(1).toMutableList()
        while (remaining.isNotEmpty() && choices.size < 3) {
            val known = choices.mapNotNull { tracks[it].albumBrowseId }.toSet()
            val different = remaining.filter { tracks[it].albumBrowseId?.let { id -> id !in known } == true }
            val pool = different.ifEmpty { remaining }
            val next = if (choices.size == 1) pool.first() else pool.last()
            choices += next
            remaining.remove(next)
        }
        return choices.mapIndexed { slot, index ->
            DiscoverAudition(index, tracks[index].title, listOf("The signature", "Another side", "Wildcard")[slot])
        }
    }

    /** Prefer album releases you haven't played, not arbitrary popularity claims. */
    fun crate(artist: MusicArtist?, heard: Set<String>): List<MusicAlbumSummary> =
        artist?.albums.orEmpty().filter { release ->
            release.browseId.startsWith("MPREb_") && release.title.isNotBlank() &&
                (release.kind == null || release.kind.equals("Album", true)) &&
                (release.artists.isEmpty() || release.artists.any { it.browseId == artist?.browseId || genreKey(it.name) == genreKey(artist?.name.orEmpty()) })
        }.distinctBy { it.browseId }
            .distinctBy { genreKey(it.title) }
            .sortedBy { it.browseId in heard }
            .take(12)

    fun step(at: Int, delta: Int, size: Int): Int = if (size == 0) 0 else ((at + delta) % size + size) % size

    fun links(all: List<DiscoverConnection>, path: Set<String>, rejected: Set<String>): List<DiscoverConnection> =
        all.filter { genreKey(it.artist) !in path && genreKey(it.artist) !in rejected }
            .distinctBy { it.mbid ?: genreKey(it.artist) }
}

internal enum class DiscoverConnectionStatus {
    Loading, Found, Empty, Unavailable, IdentityUnverified, Filtered
}

internal data class DiscoverConnectionAnswer(
    val links: List<DiscoverConnection> = emptyList(),
    val status: DiscoverConnectionStatus,
)

/** Injected lookups also exercise the real screen's load path without fetching music or calling the network in tests. */
internal class DiscoverConnectionLoader(
    private val search: suspend (String) -> List<com.nuvio.app.features.music.library.MbArtistHit>?,
    private val directLookup: suspend (String) -> List<DiscoverConnection>?,
    private val cachedCredits: suspend (String, String) -> com.nuvio.app.features.music.library.AlbumCredits?,
    private val liveCredits: suspend (String, String, String) -> com.nuvio.app.features.music.library.AlbumCredits?,
) {
    private val cache = LinkedHashMap<String, DiscoverConnectionAnswer>()

    suspend fun load(artist: MusicArtist, library: LibraryArtist?, mbid: String?): DiscoverConnectionAnswer {
        val trusted = discoverMbId(mbid)
            ?: library?.takeUnless { it.channelMismatch }?.musicBrainzId?.let(::discoverMbId)
        val cacheKey = artist.browseId + "|" + trusted.orEmpty()
        cache[cacheKey]?.let { return it }
        // The existing client retries 429/503 at 2s, 4s and 6s. Do not time it out before those retries can finish.
        val hits = if (trusted == null && library?.channelMismatch != true)
            withTimeoutOrNull(32_000) { search(artist.name) } else null
        val identity = trusted ?: hits?.let { discoverArtistIdentity(artist.name, it) }
        if (identity == null) return DiscoverConnectionAnswer(status =
            if (hits == null && library?.channelMismatch != true) DiscoverConnectionStatus.Unavailable else DiscoverConnectionStatus.IdentityUnverified)

        val direct = withTimeoutOrNull(32_000) { directLookup(identity) }
        val albums = DiscoverExperienceRules.crate(artist, emptySet())
        val kept = albums.mapNotNull { cachedCredits(artist.name, it.title) }.flatMap { discoverCreditConnections(it, artist.name) }
        val album = albums.firstOrNull()
        // A cached answer from any album is useful; otherwise allow one live album lookup.
        val credit = if (direct.isNullOrEmpty() && kept.isEmpty() && album != null)
            withTimeoutOrNull(32_000) { liveCredits(artist.name, album.title, album.browseId) } else null
        val out = (direct.orEmpty() + kept + discoverCreditConnections(credit, artist.name))
            .distinctBy { it.mbid ?: genreKey(it.artist) }.take(24)
        val answer = DiscoverConnectionAnswer(out, when {
            out.isNotEmpty() -> DiscoverConnectionStatus.Found
            direct == null || (album != null && credit == null) -> DiscoverConnectionStatus.Unavailable
            else -> DiscoverConnectionStatus.Empty
        })
        // Do not cache an incomplete response; revisiting allows another paced lookup.
        if (answer.status == DiscoverConnectionStatus.Found || answer.status == DiscoverConnectionStatus.Empty) {
            if (cache.size >= 100) cache.remove(cache.keys.first())
            cache[cacheKey] = answer
        }
        return answer
    }
}

internal object DiscoverConnectionBook {
    private val loader = DiscoverConnectionLoader(
        MusicBrainzClient::searchDiscoverArtist,
        MusicBrainzClient::discoverConnections,
        { artist, album -> withContext(Dispatchers.IO) { PeopleCreditsBook.peek(artist, album) } },
        PeopleCreditsBook::load,
    )

    suspend fun load(artist: MusicArtist, library: LibraryArtist?, mbid: String?) = loader.load(artist, library, mbid)
}
