// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import co.touchlab.kermit.Logger
import coil3.Image
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.nuvio.app.features.addons.httpGetTextWithHeaders
import com.nuvio.app.features.music.library.sameArtistName
import com.nuvio.app.features.music.library.CreditsStorage
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/*
 * fork:promo-pictures - an artist's press pictures (Nick, Dec 28 2026: "there must be thousands of good quality photos of
 * Tupac"). Apple Music's page of the artist has the large picture the label chose and a still of every music video; which page
 * it is comes from MusicBrainz, or from the songs on it, never from the name alone (there are sixteen artists called Ren).
 * Some stills are covers and title cards, so one is taken only when there is a face in it. No source here costs money (Nick:
 * "I'm not paying").
 */

/** Who somebody is: their other names, and the number of their page on Apple Music. */
internal class ArtistIdentity(val names: List<String>, val appleId: String?, val wikidataId: String? = null, val youtubeIds: Set<String> = emptySet(), val mbid: String? = null, val bandcampUrl: String? = null, val deezerId: String? = null)

internal object ArtistPhotoRules {
    /** Apple Music's picture, before its size. */
    data class ApplePicture(val template: String, val width: Int, val height: Int) {
        /** The whole picture, no wider than a 4K screen; [wide] cuts a square one to the screen's shape. */
        fun url(wide: Boolean = false): String {
            val w = minOf(width, 3840)
            val size = if (wide) "${w}x${w * 9 / 16}sr-90.jpg" else "${w}x${(height.toLong() * w / width).toInt()}bb-90.jpg"
            return template.substringBefore("{w}") + size
        }
    }

    class ApplePage(val hero: String?, val stills: List<String>, val address: String?)

    private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    private fun JsonObject.int(key: String) = text(key)?.toDoubleOrNull()?.toInt()
    private fun JsonObject.obj(key: String) = this[key] as? JsonObject
    private fun JsonObject.list(key: String) = (this[key] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    private fun root(body: String?): JsonElement? = body?.let { runCatching { Json.parseToJsonElement(it) }.getOrNull() }

    fun parseIdentity(body: String?): ArtistIdentity? {
        val a = root(body) as? JsonObject ?: return null
        val urls = a.list("relations").filter { it.text("ended") != "true" }.mapNotNull { it.obj("url")?.text("resource") }
        val apple = urls.firstNotNullOfOrNull { APPLE.find(it)?.groupValues?.get(1) }
        val wiki = urls.mapNotNull(ArtistOpenArtRules::wikidata).distinct().singleOrNull()
        val youtube = urls.mapNotNull(ArtistOpenArtRules::youtube).toSet()
        return ArtistIdentity(
            (listOfNotNull(a.text("name")) + a.list("aliases").mapNotNull { it.text("name") }).distinct(),
            apple, wiki, youtube, ArtistOpenArtRules.mbid(a.text("id")),
            urls.mapNotNull(ArtistProfileRules::bandcamp).distinct().singleOrNull(),
            urls.mapNotNull(ArtistProfileRules::deezer).distinct().singleOrNull(),
        )
    }

    private val APPLE = Regex("""(?:music|itunes)\.apple\.com/.*?artist/(?:[^/]+/)?(?:id)?(\d+)""")

    /**
     * The artist's names to ask for: [name], then those TheAudioDB and MusicBrainz know that can be looked up, whole names
     * before single words. "2Pac" is "Tupac Shakur" for a part of the web, and "Ren" is nobody without "Ren Gill".
     */
    fun names(name: String, others: List<String>): List<String> {
        val more = others.map { it.trim() }.filter { n -> n.length >= 3 && n.none { it == '(' || it.code > 0x24F } }
        return (listOf(name.trim()) + more.sortedByDescending { ' ' in it }).distinctBy { n -> n.lowercase().filter { it.isLetterOrDigit() } }.take(5)
    }

    private fun picture(o: JsonObject?): ApplePicture? = sized(o?.obj("dictionary"))

    private fun sized(d: JsonObject?): ApplePicture? {
        if (d == null) return null
        val url = d.text("url")?.takeIf { it.startsWith("https://") && "{w}x{h}" in it } ?: return null
        return ApplePicture(url, d.int("width")?.takeIf { it > 0 } ?: return null, d.int("height")?.takeIf { it > 0 } ?: return null)
    }

    /** What Apple Music's page of an artist (or the page with all their videos) says, in the data it is drawn from. */
    fun parseApplePage(html: String?): ApplePage? {
        val at = html?.indexOf("id=\"serialized-server-data\">") ?: return null
        if (at < 0) return null
        val data = html.substring(html.indexOf('>', at) + 1).substringBefore("</script>")
        val pages = when (val r = root(data)) {
            is JsonObject -> r.list("data")
            is JsonArray -> r.mapNotNull { it as? JsonObject }
            else -> return null
        }
        val sections = pages.firstOrNull()?.obj("data")?.list("sections") ?: return null
        val header = sections.firstOrNull { it.text("itemKind") == "artistDetailHeader" }?.list("items")?.firstOrNull()
        val wide = picture(header?.obj("wideArtwork"))?.takeIf { it.width >= WIDTH && it.width >= it.height * 1.5f }?.url()
        // Else the first frame of their moving picture, which is as large.
        val frame = header?.obj("wideVideoArtwork")?.obj("dictionary")?.values.orEmpty().mapNotNull { sized((it as? JsonObject)?.obj("previewFrame")) }
            .firstOrNull { it.width >= WIDTH && fits(it.width, it.height) }?.url()
        // A square one is cut to the page; a small one would be a blur.
        val square = picture(header?.obj("circleArtwork"))?.takeIf { it.width >= 1600 && it.height >= it.width }?.url(wide = true)
        val stills = sections.flatMap { it.list("items") }.filter { it.obj("contentDescriptor")?.text("kind") == "musicVideo" }
            .mapNotNull { picture(it.obj("artwork")) }.filter { it.width >= WIDTH && fits(it.width, it.height) }.map { it.url() }.distinct()
        return ApplePage(wide ?: frame ?: square, stills, header?.obj("contentDescriptor")?.text("url"))
    }

    /** The one artist called one of [names] who has at least two of [songs] in a search on iTunes; null: nobody surely. */
    fun appleArtistOf(body: String?, names: List<String>, songs: List<String>): String? {
        val wanted = songs.map(::songKey).filter { it.isNotEmpty() }.toSet()
        return (root(body) as? JsonObject)?.list("results").orEmpty()
            .filter { r -> r.text("artistId") != null && r.text("artistName")?.let { a -> names.any { sameArtistName(it, a) } } == true }
            .groupBy { it.text("artistId") }
            .mapValues { (_, rows) -> rows.mapNotNull { it.text("trackName") }.map(::songKey).filter { it in wanted }.distinct().size }
            .filterValues { it >= 2 }.maxByOrNull { it.value }?.key
    }

    private fun songKey(title: String) = title.lowercase().substringBefore(" (").substringBefore(" [").substringBefore(" - ").filter { it.isLetterOrDigit() }

    private fun fits(w: Int, h: Int) = w.toFloat() / h in 1.45f..2.4f
    private const val WIDTH = 1280
}

/** Each asked for once a session and artist. No answer is an exception, so that it is asked again; nothing there is an empty list. */
internal object ArtistPhotos {
    private val log = Logger.withTag("ArtistPhotos")

    private suspend fun page(url: String): String = httpGetTextWithHeaders(url, mapOf("Accept" to "text/html,application/xhtml+xml", "Accept-Language" to "en"))

    /** Apple Music: the label's picture, then the stills of the videos somebody is in. [songs]: some of the artist's own, for proof. */
    suspend fun fromApple(
        names: List<String>,
        appleId: String?,
        cacheKey: String?,
        linkedVerified: Boolean,
        onPartial: () -> Unit = {},
        songs: suspend () -> List<String>,
    ): List<String> {
        val choice = try {
            ArtistAppleIdentity.resolve(appleId, linkedVerified, cacheKey?.let(CreditsStorage::get)) {
                songs().takeIf { it.size >= 2 }?.let { own ->
                    ArtistPhotoRules.appleArtistOf(httpGetTextWithHeaders("https://itunes.apple.com/search?term=${names.first().encodeURLParameter()}&entity=song&limit=200", mapOf("Accept" to "application/json")), names, own)
                }
            }
        } catch (unavailable: ArtistPhotoUnavailable) {
            log.i { "Apple Music: ${names.first()}: identity unresolved; will retry" }
            throw unavailable
        }
        val first = ArtistAppleIdentity.answered(
            ArtistPhotoRules.parseApplePage(page("https://music.apple.com/us/artist/${choice.id}"))
                ?.takeIf { it.address != null || it.hero != null || it.stills.isNotEmpty() },
        )
        // Only retain a verified ID after its page responded. The gallery itself is still fetched and face-tested.
        if (choice.remember && cacheKey != null) CreditsStorage.put(cacheKey, choice.id)
        val all = first.address?.takeIf { first.stills.size >= 10 }?.let { address ->
            try {
                ArtistPhotoRules.parseApplePage(page("$address/see-all?section=music-videos"))?.stills.also { if (it == null) onPartial() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                onPartial()
                null
            }
        }.orEmpty()
        val stills = (first.stills + all).distinct()
        val seen = withFaces(stills, onPartial) { it.replace(SIZE, "/640x360bb.jpg") }
        log.i { "Apple Music: ${names.first()}: ${if (first.hero != null) "their picture" else "no picture"}, ${seen.size} of ${stills.size} stills" }
        return listOfNotNull(first.hero) + seen
    }

    private val SIZE = Regex("""/\d+x\d+bb-90\.jpg$""")

    /** Those of [urls] with a face in them, looked at in a [small] copy, a few at a time. */
    private suspend fun withFaces(urls: List<String>, onPartial: () -> Unit, small: (String) -> String): List<String> = coroutineScope {
        val turns = Semaphore(4)
        urls.map { url -> async {
            val face = turns.withPermit { hasFace(small(url)) }
            if (face == null) onPartial()
            url.takeIf { face == true }
        } }.mapNotNull { it.await() }
    }

    // No detectable face is a valid negative. Failure to decode/inspect is not.
    private suspend fun hasFace(url: String): Boolean? = withContext(Dispatchers.Default) {
        try {
            val context = PlatformContext.INSTANCE
            val request = ImageRequest.Builder(context).data(url).size(640, 640).memoryCachePolicy(CachePolicy.DISABLED).build()
            val image = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image ?: return@withContext null
            somebodyIn(image)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            null
        }
    }
}

/** Whether there is a face in [image] that is not one of a crowd. */
internal expect fun somebodyIn(image: Image): Boolean
