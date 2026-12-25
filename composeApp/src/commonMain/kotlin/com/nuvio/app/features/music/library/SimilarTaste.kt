package com.nuvio.app.features.music.library

import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/*
 * fork:music
 *
 * "Similar Taste" on the artist page: who people who listen to this artist also listen to. From
 * Last.fm's similar-artists chart when a Last.fm key is set (built from real listening, so a young
 * singer-songwriter gets her peers, not the genre's founders), else from Deezer's related artists,
 * which needs no key. One request either way, so it shows in a moment instead of waiting behind
 * MusicBrainz. Shown as round portraits under chips: All, the artist's own genres that the similar
 * artists share (from their Last.fm tags), and Library (similar artists already saved).
 */

/** One artist people also listen to: the name, how close Last.fm rates it (0..1, 0 from Deezer), and its genres. */
internal data class SimilarArtist(val name: String, val match: Double, val genres: Set<String> = emptySet())

/** How many similar artists the strip shows. */
private const val SIMILAR_LIMIT = 16

/** Similar artists from `artist.getSimilar`, closest first. Empty for an error answer. */
internal fun parseLastFmSimilar(body: String): List<SimilarArtist> {
    val root = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(body) }.getOrNull() as? kotlinx.serialization.json.JsonObject
        ?: return emptyList()
    if (root["error"] != null) return emptyList()
    val list = (root["similarartists"] as? kotlinx.serialization.json.JsonObject)?.get("artist")
    val items = when (list) {
        is kotlinx.serialization.json.JsonArray -> list.mapNotNull { it as? kotlinx.serialization.json.JsonObject }
        is kotlinx.serialization.json.JsonObject -> listOf(list)
        else -> emptyList()
    }
    return items.mapNotNull { item ->
        val name = (item["name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        val match = (item["match"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull() ?: 0.0
        SimilarArtist(name, match)
    }.distinctBy { genreKey(it.name) }
}

/** The session's similar-artist lists, by artist name, with their genres filled in as they arrive. */
internal object SimilarTaste {
    private val lock = Mutex()
    private val lists = HashMap<String, List<SimilarArtist>>()

    private val withGenres = HashMap<String, List<SimilarArtist>>()

    /** Who listeners of [name] also play, closest first, without genres yet; null when neither source could be reached. */
    suspend fun forArtist(name: String): List<SimilarArtist>? {
        val key = genreKey(name)
        lock.withLock { withGenres[key] ?: lists[key] }?.let { return it }
        val found = if (LastFmClient.isConfigured) {
            LastFmClient.similarArtists(name, SIMILAR_LIMIT)?.takeIf { it.isNotEmpty() }
        } else {
            null
        } ?: DeezerClient.relatedByName(name)?.map { SimilarArtist(it.name, 0.0) }
        val list = found?.filter { !sameArtistName(it.name, name) }?.take(SIMILAR_LIMIT) ?: return null
        lock.withLock { lists[key] = list }
        return list
    }

    /**
     * [list] (the answer of [forArtist] for [name]) with each artist's genres, for the chips: Last.fm tags cut down to
     * genres, one paced call each, so this comes a few seconds after the portraits. Without a key it is [list] as it is.
     */
    suspend fun withGenres(name: String, list: List<SimilarArtist>): List<SimilarArtist> {
        if (!LastFmClient.isConfigured || list.isEmpty()) return list
        val key = genreKey(name)
        lock.withLock { withGenres[key] }?.let { return it }
        val filled = coroutineScope {
            list.map { artist -> async { artist.copy(genres = LastFmClient.artistTags(artist.name)?.tags?.keys.orEmpty()) } }.awaitAll()
        }
        lock.withLock { withGenres[key] = filled }
        return filled
    }
}
