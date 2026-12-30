// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.ArtistFanartRepository

/** fork:more-pictures - which of an artist's pictures the Stage shows. Tested by StageArtsTest. */
internal object StageArts {
    /** Every song begins with another picture, and the same song with the same one: so it can be got ready. */
    fun first(arts: List<String>, song: String?): String? = if (arts.isEmpty()) null else arts[((song?.hashCode() ?: 0) and Int.MAX_VALUE) % arts.size]

    fun after(arts: List<String>, now: String?): String? = if (arts.isEmpty()) null else arts[(arts.indexOf(now) + 1) % arts.size]

    private val kept = LinkedHashMap<String, List<String>>()
    private val complete = HashSet<String>()

    private fun key(name: String?, browseId: String?) = StageWork.artistKey(browseId, name)

    /** All that has been found of [name], so that the Stage does not begin with the few that came first. */
    fun known(name: String?, browseId: String? = null): List<String>? = synchronized(kept) { kept[key(name, browseId)] }

    /** fork:promo-pictures - whether that is all: with a source that did not answer it is not, and is asked for again. */
    fun whole(name: String?, browseId: String? = null): Boolean = synchronized(kept) { key(name, browseId) in complete }

    fun keep(name: String, arts: List<String>, whole: Boolean = true, browseId: String? = null) = synchronized(kept) {
        val k = key(name, browseId)
        kept.remove(k)
        kept[k] = arts
        if (whole) complete += k else complete -= k
        while (kept.size > 60) kept.keys.first().let { kept.remove(it); complete -= it }
    }

    /** All pictures of [name], those the library has ([own]) first. Null when there is none and TheAudioDB did not answer. */
    suspend fun load(name: String, browseId: String?, own: List<String>): List<String>? {
        val before = known(name, browseId)
        if (before != null && whole(name, browseId)) return before
        val wide = ArtistFanartRepository.lookup(name, browseId)
        val more = ArtistFanartRepository.more(name, browseId)
        val all = (before.orEmpty() + own + wide?.wide.orEmpty() + more).distinct()
        if (all.isEmpty() && wide == null) return null
        keep(name, all, whole = wide != null && ArtistFanartRepository.whole(name, browseId), browseId = browseId)
        return all
    }
}
