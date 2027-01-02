// FORK UI (Spyder): verified Apple Music identity, not a name-only cache.
package com.nuvio.app.features.music.fanart

internal class ArtistPhotoUnavailable : IllegalStateException("Artist artwork identity or page is not available yet")

internal object ArtistAppleIdentity {
    private val channel = Regex("UC[A-Za-z0-9_-]{22}")
    private val apple = Regex("[0-9]{1,18}")

    /** Keep only identity-bound answers across sessions, never a name-only guess or a miss. */
    fun cacheKey(name: String, browseId: String?): String? {
        val id = browseId?.takeIf(channel::matches) ?: return null
        val key = name.trim().lowercase().filter { it.isLetterOrDigit() }
        return key.takeIf { it.isNotEmpty() }?.let { "apple-artist-v1|$id|$it" }
    }

    private fun valid(id: String?) = id?.takeIf(apple::matches)
    data class Choice(val id: String, val remember: Boolean)

    /**
     * A fresh verified provider link beats a prior answer. An unverified link may be used as before,
     * but is never persisted against a channel. Track-title proof may be remembered only when
     * that proof came from an exact channel whose identity is the cache key.
     */
    suspend fun resolve(
        linked: String?,
        linkedVerified: Boolean,
        remembered: String?,
        proveByTracks: suspend () -> String?,
    ): Choice {
        val link = valid(linked)
        if (linkedVerified && link != null) return Choice(link, true)
        valid(remembered)?.let { return Choice(it, false) }
        if (link != null) return Choice(link, false)
        val proven = valid(proveByTracks()) ?: throw ArtistPhotoUnavailable()
        return Choice(proven, true)
    }

    /** Failure to parse is not a completed, empty provider result. */
    fun <T : Any> answered(page: T?): T = page ?: throw ArtistPhotoUnavailable()
}
