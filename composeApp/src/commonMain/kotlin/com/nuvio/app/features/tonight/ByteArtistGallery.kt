// fork:byte - artist artwork is a separate, explicitly opted-in bridge request, not listening history.
package com.nuvio.app.features.tonight

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import java.net.URI
import java.time.Instant

@Serializable
internal data class ByteArtistIdentity(val name: String, val channel: String) {
    fun valid() = byteSafe(name) && channel.matches(Regex("UC[A-Za-z0-9_-]{22}"))
}

@Serializable
internal data class ByteArtistRequest(
    val id: String, val artist: ByteArtistIdentity, val requested: String, val expires: String,
    val posted: Boolean = false, val result: String = ""
) {
    fun pending(now: Instant) = result.isEmpty() && runCatching { Instant.parse(expires) > now }.getOrDefault(false)
    fun wire(target: String, at: Instant) = buildJsonObject {
        put("target", target); put("id", id); put("at", at.toString()); put("expires", expires)
        put("artist", buildJsonObject { put("name", artist.name); put("channel", artist.channel) })
    }
}

@Serializable
internal data class ByteCuratedPhoto(
    val image: String, val page: String, val author: String, val license: String, val licenseUrl: String
)

/** The only string the Stage loads is a local file URI produced by the Windows importer, not remote input. */
@Serializable
internal data class ByteLocalPhoto(
    val artist: ByteArtistIdentity, val localUri: String, val source: ByteCuratedPhoto,
    val personal: Boolean = false
)

internal data class ByteArtistImport(val photos: List<ByteLocalPhoto>, val result: String)

internal object ByteArtistGallery {
    const val REQUEST = "nuvio-artwork-request-v1"
    const val ACTION = "nuvio.artwork.set"
    const val MAX_REQUESTS = 4
    const val MAX_PHOTOS = 12
    const val MAX_TOTAL = 96
    const val REQUEST_SECONDS = 86400L
    private val requestId = Regex("[a-zA-Z0-9_-]{1,64}")
    // Exact, known public image CDNs. Never let a comment turn Nuvio into an arbitrary URL fetcher.
    private val imageHosts = setOf("upload.wikimedia.org", "live.staticflickr.com",
        "cdn.prod.website-files.com", "static1.squarespace.com", "images.squarespace-cdn.com",
        "www.nme.com", "amplifythenoise.com", "www.efestivals.co.uk", "spaces.rocksound.tv")
    private val sourceHosts = setOf("commons.wikimedia.org", "www.flickr.com", "flickr.com",
        "www.boomtownfair.co.uk", "www.song-bar.com", "www.nme.com", "amplifythenoise.com",
        "www.efestivals.co.uk", "rocksound.tv")
    private val imageExt = Regex("(?i)\\.(jpe?g|png)$")
    private val licensed = Regex("(?i)^(CC BY(?:-SA)? [1-4]\\.[0-9]|CC0 1\\.0|Public domain)$")
    private val ccLicensePath = Regex("/(?:licenses/(?:by|by-sa)/[1-4]\\.[0-9]/?|publicdomain/(?:zero|mark)/1\\.0/?)")
    private fun uri(value: String): URI? = runCatching {
        val u = URI(value)
        require(value.length in 9..1500 && value.none { it.isISOControl() || it.isWhitespace() || it == '\\' })
        require(u.scheme == "https" && u.host != null && u.rawUserInfo == null && u.port == -1 && u.rawFragment == null)
        require(u.rawAuthority == u.host && !u.rawPath.isNullOrBlank() && u.rawPath.startsWith("/")
            && u.normalize().rawPath == u.rawPath && !Regex("(?i)%2e|%2f|%5c|%00").containsMatchIn(u.rawPath))
        u
    }.getOrNull()

    fun imageUri(value: String): URI? = uri(value)?.takeIf {
        (it.host in imageHosts || it.host.matches(Regex("farm[0-9]{1,3}\\.staticflickr\\.com"))) &&
            it.rawQuery == null && imageExt.containsMatchIn(it.rawPath) &&
            (it.host != "spaces.rocksound.tv" || it.rawPath.startsWith("/uploads/"))
    }

    fun pageUri(value: String): URI? = uri(value)?.takeIf {
        it.host in sourceHosts && it.rawQuery == null
    }

    fun licensedPhoto(p: ByteCuratedPhoto): Boolean {
        val license = uri(p.licenseUrl) ?: return false
        val image = imageUri(p.image) ?: return false
        val page = pageUri(p.page) ?: return false
        if (!byteSafe(p.author)) return false
        val match = when (image.host) {
            "upload.wikimedia.org" -> page.host == "commons.wikimedia.org" && page.path.startsWith("/wiki/File:")
            "live.staticflickr.com" -> page.host in setOf("www.flickr.com","flickr.com") && page.path.startsWith("/photos/")
            "cdn.prod.website-files.com" -> page.host == "www.boomtownfair.co.uk"
            "static1.squarespace.com", "images.squarespace-cdn.com" -> page.host == "www.song-bar.com"
            "spaces.rocksound.tv" -> page.host == "rocksound.tv" && page.path.startsWith("/news/")
            "www.nme.com", "amplifythenoise.com", "www.efestivals.co.uk" -> page.host == image.host
            else -> image.host.matches(Regex("farm[0-9]{1,3}\\.staticflickr\\.com")) &&
                page.host in setOf("www.flickr.com","flickr.com") && page.path.startsWith("/photos/")
        }
        if (!match) return false
        if (p.license == "Press use permitted") {
            // A curator must verify an explicit grant; use the publisher's own terms page, not a generic assertion.
            return license.host == pageUri(p.page)?.host && license.rawQuery == null &&
                license.rawPath != pageUri(p.page)?.rawPath
        }
        return licensed.matches(p.license) && license.host == "creativecommons.org" &&
            license.rawQuery == null && ccLicensePath.matches(license.rawPath) &&
            when {
                p.license.equals("Public domain", true) -> license.rawPath.startsWith("/publicdomain/mark/")
                p.license.startsWith("CC0", true) -> license.rawPath.startsWith("/publicdomain/zero/")
                else -> license.rawPath.trimEnd('/').split('/').let {
                    it.size == 4 && it[2].equals(p.license.substringBeforeLast(' ').removePrefix("CC "), true) &&
                        it[3] == p.license.substringAfterLast(' ')
                }
            }
    }

    // Only the local file picker creates this provenance; a bridge reply cannot declare a local asset.
    val personalSource = ByteCuratedPhoto("", "", "Local artwork", "User-selected file", "")
    fun validStoredPhoto(photo: ByteLocalPhoto) =
        photo.artist.valid() && if (photo.personal) photo.source == personalSource else licensedPhoto(photo.source)

    fun enqueue(old: List<ByteArtistRequest>, artist: ByteArtistIdentity, id: String, now: Instant): List<ByteArtistRequest>? {
        if (!artist.valid() || !requestId.matches(id) || old.any { it.id == id }) return null
        // Same exact artist channel cannot be queued twice or manually hammered after reply.
        val pending = old.filter { it.pending(now) }
        if (pending.size >= MAX_REQUESTS || pending.any { it.artist.channel == artist.channel } ||
            old.any { it.artist.channel == artist.channel && !it.pending(now) &&
                runCatching { Instant.parse(it.requested) > now.minusSeconds(12 * 3600L) }.getOrDefault(false) }) return null
        val request = ByteArtistRequest(id, artist, now.toString(), now.plusSeconds(REQUEST_SECONDS).toString())
        return pending + request + old.filterNot { it in pending }.takeLast(12)
    }

    /** ByteWire already verifies owner, target, creation/update time, id and action expiry. Require our exact sent request as well. */
    fun reply(command: JsonObject, requests: List<ByteArtistRequest>, now: Instant): Pair<ByteArtistRequest, List<ByteCuratedPhoto>>? =
        runCatching {
            require(command.keys == setOf("target", "id", "type", "expires", "request", "artist", "photos"))
            require(command.str("type") == ACTION)
            val req = requests.single { it.id == command.str("request") && it.posted && it.pending(now) }
            require(Instant.parse(command.str("expires")) <= Instant.parse(req.expires))
            val artist = command.getValue("artist").jsonObject
            require(artist.keys == setOf("name", "channel") &&
                ByteArtistIdentity(artist.str("name"), artist.str("channel")) == req.artist)
            val photos = command.getValue("photos").jsonArray
            require(photos.size <= MAX_PHOTOS)
            val parsed = photos.map { element ->
                val p = element.jsonObject
                require(p.keys == setOf("image", "page", "author", "license", "licenseUrl"))
                ByteCuratedPhoto(p.str("image"),p.str("page"),p.str("author"),p.str("license"),p.str("licenseUrl"))
                    .also { require(licensedPhoto(it)) }
            }
            require(parsed.distinctBy { it.image }.size == parsed.size)
            req to parsed
        }.getOrNull()

    fun photosFor(view: ByteView, profile: Int, identity: String?, artist: ByteArtistIdentity?): List<ByteLocalPhoto> {
        if (artist == null || identity.isNullOrBlank() || view.profile != profile || view.identity != identity || !artist.valid() ||
            !view.options.containsAll(setOf(ByteOption.enabled, ByteOption.artistArtwork))) return emptyList()
        return view.artistPhotos.filter { it.artist == artist }
    }

    fun status(view: ByteView, artist: ByteArtistIdentity, now: Instant = Instant.now()): String =
        view.artistRequests.filter { it.artist == artist }.maxByOrNull { it.requested }?.let {
            when {
                it.pending(now) && it.posted -> "Waiting for Byte"
                it.pending(now) -> "Queued · next sync"
                it.result == "applied" -> "Gallery updated"
                it.result == "no_new_artwork" -> "No new qualifying pictures"
                it.result == "partial_artwork" -> "Some pictures could not be checked"
                it.result == "gallery_full" -> "Gallery limit reached"
                it.result == "unavailable" -> "Artwork sources unavailable"
                else -> "Request expired or incomplete"
            }
        } ?: "Share only this artist with Byte"
}
