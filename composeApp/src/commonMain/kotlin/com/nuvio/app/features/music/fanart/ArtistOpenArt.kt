// FORK UI (Spyder): no API keys or paid services; artist-art metadata and previews only.
package com.nuvio.app.features.music.fanart

import co.touchlab.kermit.Logger
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.nuvio.app.features.addons.httpRequestRaw
import com.nuvio.app.features.music.library.CreditsStorage
import com.nuvio.app.features.streams.epochMs
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal object ArtistOpenArt {
    private const val CACHE = "open-artist-art-v1|"
    private const val CREDIT = "open-artist-credit-v1|"
    private const val BACKOFF = 10 * 60_000L
    private val log = Logger.withTag("ArtistOpenArt")
    private val lock = Mutex()
    private val blocked = mutableMapOf<String, Long>()
    private val headers = mapOf("Accept" to "application/json",
        "User-Agent" to "NuvioDesktop-ArtistArt/1.0 (https://github.com/UmbraProjects/NuvioDesktop)")

    fun creditOf(url: String): OpenArtistPhoto? = ArtistOpenArtRules.credit(CreditsStorage.get(CREDIT + url))

    /** This is called only with an already verified MusicBrainz/channel association. */
    suspend fun load(id: String, qid: String?, names: List<String>, refresh: Boolean = false, onPartial: () -> Unit = {}): List<String> {
        val mbid = ArtistOpenArtRules.mbid(id) ?: return emptyList()
        val key = CACHE + mbid
        val now = epochMs()
        val old = ArtistOpenArtRules.cache(CreditsStorage.get(key))
        if (!refresh && old != null && now < old.until) return old.photos.map { it.url }

        val result = ArtistOpenArtRules.discover(mbid, qid, names, ::fetch, ::inspect)
        if (!result.complete) onPartial()
        // A service outage, decode failure or local model not ready never erases the last good art.
        val kept = if (!result.complete && old != null) (old.photos + result.photos).distinctBy { it.url } else result.photos
        if (!result.complete && kept.isEmpty()) error("Open artist artwork not ready")
        val cache = OpenArtCache(ArtistOpenArtRules.expiry(now, result), kept.take(24))
        for (p in kept) CreditsStorage.put(CREDIT + p.url, p.json().toString())
        CreditsStorage.put(key, ArtistOpenArtRules.encodeCache(cache))
        log.i { "Open artist photos: ${kept.size} cinematic candidates, ${if (result.complete) "complete" else "partial"}" }
        return kept.map { it.url }
    }

    // Pace the queries; after a blocked/rate-limited response, do not keep hitting that host.
    private suspend fun fetch(endpoint: String, args: Map<String, String>): String? = lock.withLock {
        if (endpoint !in setOf(ArtistOpenArtRules.WIKIDATA, ArtistOpenArtRules.COMMONS, ArtistOpenArtRules.OPENVERSE)) return@withLock null
        if (epochMs() < (blocked[endpoint] ?: 0L)) return@withLock null
        val url = endpoint + "?" + args.entries.joinToString("&") { (k, v) -> "${k.encodeURLParameter()}=${v.encodeURLParameter()}" }
        try {
            val response = httpRequestRaw(method = "GET", url = url, headers = headers, body = "", callTimeoutMs = 7_000, connectTimeoutMs = 4_000)
            if (response.status == 429 || response.status == 403) blocked[endpoint] = epochMs() + BACKOFF
            response.body.takeIf { response.status in 200..299 && it.length <= 2_000_000 }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    /** A small local preview is enough for the existing face detector, light map and perceptual duplicate filter. */
    private suspend fun inspect(p: OpenArtistPhoto): OpenArtVisual? = withTimeoutOrNull(4_000L) {
        withContext(Dispatchers.Default) {
            try {
                val context = PlatformContext.INSTANCE
                val request = ImageRequest.Builder(context).data(p.preview).size(720, 720).memoryCachePolicy(CachePolicy.DISABLED).build()
                val image = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image ?: return@withContext null
                if (p.width.toFloat() / p.height in .65f..0.9f) return@withContext cinematicArtistPortrait(image)
                val face = cinematicArtistFace(image)
                val luma = lightOf(image, 64, 36, 16f / 9f) ?: return@withContext null
                ArtistOpenArtRules.visual(face, luma)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) { null }
        }
    }
}

/** A face of useful screen size, still in the centre widescreen crop, not a tiny figure in the distance. */
internal expect fun cinematicArtistFace(image: coil3.Image): Boolean

/** A tall image can be panned vertically through real source pixels; inspect only that safe crop. */
internal expect fun cinematicArtistPortrait(image: coil3.Image): OpenArtVisual?
