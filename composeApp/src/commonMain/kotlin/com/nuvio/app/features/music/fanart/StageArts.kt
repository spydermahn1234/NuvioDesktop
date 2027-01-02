// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.ArtistFanartRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** fork:more-pictures - which of an artist's pictures the Stage shows. Tested by StageArtsTest. */
internal object StageArts {
    /** Every song begins with another picture, and the same song with the same one: so it can be got ready. */
    fun first(arts: List<String>, song: String?): String? = if (arts.isEmpty()) null else arts[((song?.hashCode() ?: 0) and Int.MAX_VALUE) % arts.size]

    fun after(arts: List<String>, now: String?): String? = if (arts.isEmpty()) null else arts[(arts.indexOf(now) + 1) % arts.size]

    private val kept = LinkedHashMap<String, List<String>>()
    private val complete = HashSet<String>()
    private val _revision = MutableStateFlow(0L)
    val revision = _revision.asStateFlow()

    private fun key(name: String?, browseId: String?) = StageWork.artistKey(browseId, name)

    /** All that has been found of [name], so that the Stage does not begin with the few that came first. */
    fun known(name: String?, browseId: String? = null): List<String>? = synchronized(kept) { kept[key(name, browseId)] }

    /** fork:promo-pictures - whether that is all: with a source that did not answer it is not, and is asked for again. */
    fun whole(name: String?, browseId: String? = null): Boolean = synchronized(kept) { key(name, browseId) in complete }

    fun keep(name: String, arts: List<String>, whole: Boolean = true, browseId: String? = null) = synchronized(kept) {
        val k = key(name, browseId)
        val previous = kept.remove(k)
        kept[k] = arts
        if (previous != arts) _revision.update { it + 1L }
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
        // A user refresh may have completed while this original lookup was pending. Never overwrite its additional art.
        val answered = wide != null && ArtistFanartRepository.whole(name, browseId)
        return synchronized(kept) {
            val retained = (known(name, browseId).orEmpty() + all).distinct()
            keep(name, retained, whole = answered || whole(name, browseId), browseId = browseId)
            retained
        }
    }

    suspend fun refresh(name: String, browseId: String?, own: List<String>, current: List<String>, rejected: Set<String>, manual: Boolean, stillCurrent: () -> Boolean): ArtistRefreshResult {
        if (!stillCurrent()) return ArtistRefreshResult(0, false)
        val fresh = ArtistFanartRepository.refresh(name, browseId, manual)
        if (!stillCurrent()) return ArtistRefreshResult(0, false)
        val before = (known(name, browseId).orEmpty() + current).distinct()
        val incomplete = MutableStateFlow(false)
        val accepted = ArtistGalleryFingerprints.acceptedNew(before, own + fresh.urls, rejected) { incomplete.value = true }
        if (!stillCurrent()) return ArtistRefreshResult(0, false)
        return synchronized(kept) {
            val latest = (known(name, browseId).orEmpty() + before).distinct()
            val added = accepted - latest.toSet()
            // Preserve the whole flag from the earlier successful gallery when one fresh source was unavailable.
            if (stillCurrent() && added.isNotEmpty()) keep(name, latest + added, whole = fresh.answered || whole(name, browseId), browseId = browseId)
            ArtistRefreshResult(if (stillCurrent()) added.size else 0, fresh.answered && !incomplete.value && stillCurrent(), fresh.musicBrainzBusy && stillCurrent())
        }
    }
}
