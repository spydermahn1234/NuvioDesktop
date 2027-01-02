// FORK UI (Spyder): verified official artist profiles; no name search, account or paid API.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.addons.httpRequestRaw
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal object ArtistProfileRules {
    // An album/track link is not an artist-profile link. Never turn Ren's release shop into the Inpatient portrait.
    private val BAND = Regex("""https://([a-z0-9][a-z0-9-]{0,62})\.bandcamp\.com(?:/music)?/?""", RegexOption.IGNORE_CASE)
    private val DEEZER = Regex("""https://(?:www\.)?deezer\.com/(?:[a-z]{2}/)?artist/([1-9][0-9]{0,17})/?""", RegexOption.IGNORE_CASE)
    private val BC_IMAGE = Regex("""https://[a-z0-9-]+\.bcbits\.com/img/[A-Za-z0-9_./%-]+\.(?:jpg|jpeg|png|webp)""", RegexOption.IGNORE_CASE)
    private val DZ_IMAGE = Regex("""https://[a-z0-9-]+\.dzcdn\.net/images/artist/[a-zA-Z0-9/_-]+\.(?:jpg|jpeg|png|webp)""", RegexOption.IGNORE_CASE)

    fun bandcamp(url: String): String? = BAND.matchEntire(url)?.groupValues?.get(1)?.lowercase()
        ?.takeUnless { it in setOf("www", "daily", "blog", "help", "get", "artists", "discover") }?.let { "https://$it.bandcamp.com/" }
    fun deezer(url: String): String? = DEEZER.matchEntire(url)?.groupValues?.get(1)

    // The artist header or bio image only, never the album grid, track artwork or OG album preview.
    fun bandcampPictures(html: String): List<String> {
        val header = Regex("""(?is)id=["']customHeader["'][^>]*>(.{0,16000}?)</div>""").find(html)?.groupValues?.get(1)
        val bio = Regex("""(?is)class=["'][^"']*artists-bio-pic[^"']*["'][^>]*>(.{0,16000}?)</div>""").find(html)?.groupValues?.get(1)
        fun photos(block: String?): List<String> = block?.let { body ->
            Regex("""(?is)(?:src|href)=["']([^"']+)["']""").findAll(body).map { it.groupValues[1].replace("&amp;", "&").let { u -> if (u.startsWith("//")) "https:$u" else u } }
                .filter(BC_IMAGE::matches).toList()
        }.orEmpty()
        return (photos(header) + photos(bio)).distinct().take(4)
    }

    /** Confirm the API answered for the exact requested artist ID and expose only an artist image URL. */
    fun deezerPictures(raw: String, id: String): List<String>? {
        val root = runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
        fun text(key: String) = (root[key] as? JsonPrimitive)?.contentOrNull
        if (text("id") != id || text("type") != "artist" || "error" in root) return null
        return listOfNotNull(text("picture_xl")?.takeIf(DZ_IMAGE::matches))
    }
}

internal object ArtistVerifiedProfiles {
    private suspend fun request(url: String, accept: String): String {
        val response = httpRequestRaw(method = "GET", url = url, headers = mapOf("Accept" to accept, "User-Agent" to "NuvioDesktop-ArtistArt/1.0 (https://github.com/UmbraProjects/NuvioDesktop)"), body = "", callTimeoutMs = 8_000, connectTimeoutMs = 4_000)
        return response.body.takeIf { response.status in 200..299 && it.length <= 2_000_000 } ?: throw ArtistPhotoUnavailable()
    }

    /** Call only after a verified MusicBrainz/channel identity association. */
    suspend fun bandcampCandidates(identity: ArtistIdentity): List<String> =
        identity.bandcampUrl?.let(ArtistProfileRules::bandcamp)?.let {
            ArtistProfileRules.bandcampPictures(request(it, "text/html,application/xhtml+xml"))
        }.orEmpty()

    suspend fun deezerCandidates(identity: ArtistIdentity): List<String> =
        identity.deezerId?.takeIf { it.matches(Regex("[1-9][0-9]{0,17}")) }?.let { id ->
            ArtistProfileRules.deezerPictures(request("https://api.deezer.com/artist/$id", "application/json"), id) ?: throw ArtistPhotoUnavailable()
        }.orEmpty()
    // Existing strict helpers remain strict; only the verified gallery collector may admit sparse portraits.
    suspend fun bandcamp(identity: ArtistIdentity): List<String> =
        bandcampCandidates(identity).filter { ArtistGalleryFingerprints.acceptOfficial(it) }

    suspend fun deezer(identity: ArtistIdentity): List<String> =
        deezerCandidates(identity).filter { ArtistGalleryFingerprints.acceptOfficial(it) }
}
