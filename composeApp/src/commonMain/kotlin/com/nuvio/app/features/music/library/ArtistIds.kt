package com.nuvio.app.features.music.library

import com.nuvio.app.features.music.MusicArtist
import com.nuvio.app.features.music.MusicCatalog
import com.nuvio.app.features.music.MusicRateLimit
import com.nuvio.app.features.music.YouTubeAsk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * fork:discover - an artist's page on YouTube Music by name, without a search wherever one is not needed. YouTube refuses searches after
 * a burst of them, but goes on answering pages, so an id once known is worth keeping: from the library, from what was played, from
 * "Fans might also like" on a page read before, and from every answer to its name (kept on disk).
 */
internal object ArtistIds {
    private const val PREFIX = "ytartist1|"

    sealed interface Answer {
        data class Found(val id: String) : Answer
        /** YouTube Music answered, and has nobody by that name. */
        data object Nobody : Answer
        /** It was not asked, or did not answer: try again later. */
        data object NoAnswer : Answer
    }

    private fun good(id: String?): String? = id?.takeIf { it.startsWith("UC") }

    /** What is known without asking anybody. */
    fun known(name: String): String? {
        val library = MusicLibraryRepository.state.value
        return good(library.artists.firstOrNull { sameArtistName(it.name, name) }?.id)
            ?: good(CreditsStorage.get(PREFIX + genreKey(name)))
            ?: played(name, MusicPlayLog.entries.value)
    }

    /** The id most of the plays of [name] carry: a guest's song can carry another's. */
    fun played(name: String, entries: List<PlayEntry>): String? =
        entries.filter { e -> good(e.artistId) != null && e.artist?.let { sameArtistName(it, name) } == true }
            .groupingBy { it.artistId!! }.eachCount().maxByOrNull { it.value }?.key

    fun note(name: String, id: String?) {
        val key = PREFIX + genreKey(name)
        if (genreKey(name).isNotEmpty() && good(id) != null && CreditsStorage.get(key) != id) CreditsStorage.put(key, id)
    }

    /** Everybody named on a page that was read. */
    fun note(page: MusicArtist) {
        note(page.name, page.browseId)
        page.related.forEach { note(it.name, it.browseId) }
    }

    suspend fun find(catalog: MusicCatalog, name: String): Answer {
        // The play log is long: not on the thread that draws.
        withContext(Dispatchers.Default) { known(name) }?.let { return Answer.Found(it) }
        // Asked while searches are paused too: what YouTube Music suggests for a name is not a search (MusicSuggested).
        val hits = runCatching { catalog.artistsNamed(name) }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrDefault(emptyList())
        val hit = pickRungArtist(name, hits)
        if (hit != null) return Answer.Found(hit.browseId).also { note(name, hit.browseId) }
        return if (hits.isEmpty() && MusicRateLimit.isBlocked(YouTubeAsk.Search)) Answer.NoAnswer else Answer.Nobody
    }
}
