// Positive, expiring MusicBrainz channel links; no name-only ID cache.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.library.CreditsStorage
import kotlinx.serialization.json.*

internal object ArtistVerifiedIdentityStore {
    const val TTL = 30L * 24 * 60 * 60_000
    private val channel = Regex("UC[A-Za-z0-9_-]{22}")
    private val number = Regex("[1-9][0-9]{0,17}")
    private val wiki = Regex("Q[1-9][0-9]*")
    private fun key(name: String, browseId: String?): String? =
        ArtistAppleIdentity.cacheKey(name, browseId)?.replace("apple-artist-v1|", "verified-mb-identity-v1|")

    private fun safe(identity: ArtistIdentity, browseId: String): ArtistIdentity? {
        val id = ArtistOpenArtRules.mbid(identity.mbid) ?: return null
        val links = identity.youtubeIds.filter(channel::matches).toSet()
        // Only a MusicBrainz link naming this exact YTM channel proves a persistent association;
        // a previously saved library MBID can be a namesake that lacked enough tracks to compare.
        if (browseId !in links) return null
        return ArtistIdentity(identity.names.filter { it.isNotBlank() && it.length <= 200 }.distinct().take(12),
            identity.appleId?.takeIf(number::matches), identity.wikidataId?.takeIf(wiki::matches),
            links, id, identity.bandcampUrl?.let(ArtistProfileRules::bandcamp),
            identity.deezerId?.takeIf(number::matches))
    }
    fun remember(name: String, browseId: String?, identity: ArtistIdentity, now: Long, savedId: String? = null, rejected: Boolean = false): Boolean {
        if (rejected || now < 0L) return false
        val storage = key(name, browseId) ?: return false
        val positive = safe(identity, requireNotNull(browseId)) ?: return false
        if (savedId != null && ArtistOpenArtRules.mbid(savedId) != positive.mbid) return false
        val body = buildJsonObject {
            put("when", now); put("channel", browseId); put("mbid", positive.mbid)
            positive.appleId?.let { put("apple", it) }; positive.wikidataId?.let { put("wiki", it) }
            positive.bandcampUrl?.let { put("bandcamp", it) }; positive.deezerId?.let { put("deezer", it) }
            put("names", JsonArray(positive.names.map(::JsonPrimitive)))
            put("channels", JsonArray(positive.youtubeIds.map(::JsonPrimitive)))
        }
        CreditsStorage.put(storage, body.toString())
        return true
    }
    fun read(name: String, browseId: String?, now: Long, savedId: String? = null, rejected: Boolean = false): ArtistIdentity? {
        if (rejected) return null
        val storage = key(name, browseId) ?: return null
        val raw = CreditsStorage.get(storage) ?: return null
        val obj = runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
        fun str(key: String) = (obj[key] as? JsonPrimitive)?.contentOrNull
        fun list(key: String) = (obj[key] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        val whenSaved = str("when")?.toLongOrNull() ?: return null
        if (whenSaved < 0 || now < whenSaved || now - whenSaved >= TTL || str("channel") != browseId) return null
        val identity = safe(ArtistIdentity(list("names"), str("apple"), str("wiki"), list("channels").toSet(), str("mbid"), str("bandcamp"), str("deezer")), requireNotNull(browseId)) ?: return null
        if (savedId != null && ArtistOpenArtRules.mbid(savedId) != identity.mbid) return null
        return identity
    }
}
