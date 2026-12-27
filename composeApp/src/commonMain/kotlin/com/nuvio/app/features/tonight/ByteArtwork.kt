package com.nuvio.app.features.tonight

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.home.fanart.FanartArt
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartPicture
import com.nuvio.app.features.tmdb.TmdbService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** An artwork lookup is never just a search by title, or the previous selection's picture. */
internal data class ByteArtworkKey(val type: String, val ref: String, val name: String) {
    companion object {
        fun from(page: BytePage?): ByteArtworkKey? {
            if (page == null || page.type !in setOf("movie", "series") ||
                !ByteWire.mediaId.matches(page.ref) || page.title.isBlank()) return null
            return ByteArtworkKey(page.type, page.ref, page.title.trim().lowercase())
        }
    }
}

internal object ByteArtworkRules {
    private fun picture(backdrop: String?, poster: String?): FanartPicture? =
        backdrop?.takeIf(String::isNotBlank)?.let { FanartPicture(it.replace("/t/p/w780/", "/t/p/w1280/")) }
            ?: poster?.takeIf(String::isNotBlank)?.let { FanartPicture(it, blurred = true) }

    /** Only a unique, exact typed media id AND title can reuse the pool's cached art. */
    fun local(key: ByteArtworkKey, titles: List<TonightTitle>): FanartPicture? =
        titles.singleOrNull { it.type == key.type && it.id == key.ref && it.name.trim().lowercase() == key.name }
            ?.let { picture(it.backdrop, it.poster) }

    private data class Refs(val imdb: Set<String>, val tmdb: Set<String>)

    private fun refs(key: ByteArtworkKey, meta: MetaDetails): Refs? {
        if (!meta.imdbTmdbIdentityTrusted || meta.type != key.type || meta.name.trim().lowercase() != key.name) return null
        val imdb = listOfNotNull(meta.id, meta.imdbId).filter {
            it.startsWith("tt") && ByteWire.mediaId.matches(it)
        }.toSet()
        val tmdb = listOfNotNull(meta.id, meta.tmdbId?.takeIf { it > 0 }?.let { "tmdb:$it" }).filter {
            it.startsWith("tmdb:") && ByteWire.mediaId.matches(it)
        }.toSet()
        // A conflicting identity is not a valid alias, even if one of the values matches.
        if (imdb.size > 1 || tmdb.size > 1) return null
        return Refs(imdb, tmdb)
    }

    /** An existing canonical mapping can bridge namespaces only when no contradictory id was returned. */
    fun needsAlias(key: ByteArtworkKey, meta: MetaDetails): Boolean {
        val refs = refs(key, meta) ?: return false
        return if (key.ref.startsWith("tt")) refs.imdb.isEmpty() && refs.tmdb.size == 1
        else refs.tmdb.isEmpty() && refs.imdb.size == 1
    }

    fun metadata(key: ByteArtworkKey, meta: MetaDetails?, verifiedAlias: String? = null): FanartPicture? {
        val record = meta ?: return null
        val refs = refs(key, record) ?: return null
        val direct = key.ref in refs.imdb || key.ref in refs.tmdb
        val viaAlias = needsAlias(key, record) && verifiedAlias != null &&
            (if (key.ref.startsWith("tt")) verifiedAlias in refs.tmdb else verifiedAlias in refs.imdb)
        if (!direct && !viaAlias) return null
        return picture(record.background, record.poster)
    }

    /** A pending, failed or unrecognised current selection has no artwork, not yesterday's art. */
    fun current(key: ByteArtworkKey?, local: FanartPicture?, cache: Map<ByteArtworkKey, FanartPicture?>): FanartPicture? =
        if (key == null) null else local ?: cache[key]
}

private suspend fun fetchByteArtwork(key: ByteArtworkKey): FanartPicture? {
    // Same cached/single-flighted, lightweight metadata path used by Home's focused hero.
    // It honors the configured providers and never opens a stream.
    val meta = MetaDetailsRepository.fetchLightweightMeta(key.type, key.ref, preferTmdbImages = true)
        ?: return null
    ByteArtworkRules.metadata(key, meta)?.let { return it }
    if (!ByteArtworkRules.needsAlias(key, meta)) return null

    // TMDB-only metadata can legitimately answer an IMDb request with its own namespace.
    // This must be the resolver's exact mapping, not a second title search.
    val alias = if (key.ref.startsWith("tt")) {
        TmdbService.ensureTmdbId(key.ref, key.type)?.let { "tmdb:$it" }
    } else {
        key.ref.removePrefix("tmdb:").toIntOrNull()?.let { id -> TmdbService.tmdbToImdb(id, key.type) }
    }
    return ByteArtworkRules.metadata(key, meta, alias)
}

/**
 * Byte's guide can describe a title that isn't in Tonight's local pool. On settled focus,
 * resolve only that id and cache misses for this paired screen session. The regular Tonight
 * gallery deliberately keeps old art during transitions; Byte instead owns an opaque,
 * selection-scoped layer, since juxtaposing another programme with this guide is misleading.
 */
@Composable
internal fun ByteArtwork(
    page: BytePage?,
    titles: List<TonightTitle>,
    profile: Int,
    identity: String,
    target: String,
) {
    val cache = remember(profile, identity, target) { mutableStateMapOf<ByteArtworkKey, FanartPicture?>() }
    val selection = ByteArtworkKey.from(page)
    val local = selection?.let { ByteArtworkRules.local(it, titles) }
    LaunchedEffect(cache, selection, local) {
        val current = selection ?: return@LaunchedEffect
        if (local != null || current in cache) return@LaunchedEffect
        // A held remote key can pass many entries. Only the one that stays focused needs a lookup.
        delay(250)
        cache[current] = try {
            fetchByteArtwork(current)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    val picture = ByteArtworkRules.current(selection, local, cache)
    Box(Modifier.fillMaxSize().background(FanartInk.Dark)) {
        // Recreate the art layer for each exact selection/picture. If the URL is loading,
        // missing or fails, FanartArt starts empty and cannot keep a different title's image.
        key(profile, identity, target, selection, picture) {
            FanartArt(picture, Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.68f }.background(FanartInk.Dark))
    }
}
