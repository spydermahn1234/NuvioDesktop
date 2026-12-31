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

/** Look up at most one current artist and one album, only while Connection is open. Reuse successful session answers. */
internal object DiscoverConnectionBook {
    private val cache = LinkedHashMap<String, List<DiscoverConnection>>()

    suspend fun load(artist: MusicArtist, library: LibraryArtist?, mbid: String?): List<DiscoverConnection>? {
        val cacheKey = artist.browseId + "|" + (mbid ?: library?.musicBrainzId).orEmpty()
        cache[cacheKey]?.let { return it }
        val identity = discoverMbId(mbid)
            ?: library?.takeUnless { it.channelMismatch }?.musicBrainzId?.let(::discoverMbId)
            ?: withTimeoutOrNull(8_000) { discoverArtistIdentity(artist.name, MusicBrainzClient.searchArtist(artist.name)) }
        val direct = identity?.let { withTimeoutOrNull(12_000) { MusicBrainzClient.discoverConnections(it) } }
        val album = DiscoverExperienceRules.crate(artist, emptySet()).firstOrNull()
        val kept = album?.let { withContext(Dispatchers.IO) { PeopleCreditsBook.peek(artist.name, it.title) } }
        // When there are already meaningful direct links, use cached credits only. Otherwise one paced album lookup.
        val credit = kept ?: if (direct.isNullOrEmpty() && album != null)
            withTimeoutOrNull(16_000) { PeopleCreditsBook.load(artist.name, album.title, album.browseId) } else null
        val out = (direct.orEmpty() + discoverCreditConnections(credit, artist.name)).distinctBy { it.mbid ?: genreKey(it.artist) }.take(24)
        if (out.isNotEmpty() || (direct != null && (album == null || credit != null))) {
            if (cache.size >= 100) cache.remove(cache.keys.first())
            cache[cacheKey] = out
        }
        return out.takeIf { it.isNotEmpty() || direct != null || credit != null }
    }
}
