// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.ArtistFanartRepository

/** fork:more-pictures - which of an artist's pictures the Stage shows. Tested by StageArtsTest. */
internal object StageArts {
    /** Every song begins with another picture, and the same song with the same one: so it can be got ready. */
    fun first(arts: List<String>, song: String?): String? = if (arts.isEmpty()) null else arts[((song?.hashCode() ?: 0) and Int.MAX_VALUE) % arts.size]

    fun after(arts: List<String>, now: String?): String? = if (arts.isEmpty()) null else arts[(arts.indexOf(now) + 1) % arts.size]

    private val whole = LinkedHashMap<String, List<String>>()

    /** All there are of [name], once they are known; the Stage then does not begin with the few that came first. */
    fun known(name: String?): List<String>? = synchronized(whole) { whole[name?.trim()?.lowercase()] }

    fun keep(name: String, arts: List<String>) = synchronized(whole) {
        whole.remove(name.trim().lowercase())
        whole[name.trim().lowercase()] = arts
        while (whole.size > 60) whole.remove(whole.keys.first())
    }

    /** All pictures of [name], those the library has ([own]) first. Null when TheAudioDB did not answer. */
    suspend fun load(name: String, browseId: String?, own: List<String>): List<String>? {
        known(name)?.let { return it }
        val wide = if (own.isEmpty()) (ArtistFanartRepository.lookup(name) ?: return null).wide else emptyList()
        return (own + wide + ArtistFanartRepository.more(name, browseId)).distinct().also { keep(name, it) }
    }
}
