// FORK (Spyder): fork:curator, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.curator

import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.underground.UgDraft
import com.nuvio.app.features.underground.UgKind
import com.nuvio.app.features.underground.UgReader
import com.nuvio.app.features.underground.UgStop
import com.nuvio.app.features.underground.UndergroundMemory

/**
 * fork:underground - takes the stops of a journey for an issue. It only puts them on The Curator's own form: what is sent, and when, is
 * the reader's word there, and Back leads to the journey again.
 */
internal object CuratorReader : UgReader {
    override val minimum: Int get() = CuratorRules.CHOSEN.first
    override val maximum: Int get() = CuratorRules.CHOSEN.last
    override val asksItself: Boolean get() = true

    /** An artist is no work: one of their records is. */
    override fun takes(kind: UgKind): Boolean = kind != UgKind.Artist

    override fun open(draft: UgDraft): Boolean {
        val wish = wish(draft) ?: return false
        Curator.archive.open(ProfileRepository.activeProfileId)
        Curator.archive.change { it.copy(handed = wish) }
        Curator.nav.clear()
        Curator.nav.go(CuratorPlace.Form)
        // On the words at the foot: all that is left to do is to say yes.
        Curator.nav.setRow(CuratorPlace.Form, FORM_WORDS)
        Curator.fromUnderground = true
        Curator.open = true
        UndergroundMemory.open = false
        return true
    }

    /** [draft] as the form has it; null when a stop is not a work that can be opened, or when one is there twice. */
    fun wish(draft: UgDraft): CuratorDraft? {
        val works = draft.stops.map { ref(it) ?: return null }
        if (works.distinctBy { it.mediaId }.size != works.size) return null
        return CuratorDraft(CuratorRules.subject(draft.title), works.map { it.kind }.distinct().sorted(), works.size, works).takeIf(CuratorRules::ready)
    }

    private fun ref(stop: UgStop): CuratorRef? {
        val of = stop.ref
        val year = (stop.album?.year ?: of.year)?.take(4)?.toIntOrNull()
        val album = stop.album
        return when {
            album != null -> CuratorRef("", album.title, album.year?.take(4)?.toIntOrNull(), CuratorKind.Album, of.name, null, "ytmusic", album.id, "album", poster = album.cover)
            of.kind == UgKind.Artist -> null
            of.kind == UgKind.Album -> if (!of.id.startsWith("ytm:")) null else CuratorRef("", of.name, year, CuratorKind.Album, of.by, null, "ytmusic", of.id.removePrefix("ytm:"), "album", poster = of.poster)
            else -> CuratorRef(
                "", of.name, year,
                if (of.genres.any { it.startsWith("Documentar", ignoreCase = true) }) CuratorKind.Documentary else if (of.kind == UgKind.Series) CuratorKind.Series else CuratorKind.Film,
                provider = "meta", mediaId = of.id, type = if (of.kind == UgKind.Series) "series" else "movie", art = of.art, poster = of.poster,
            )
        }
    }

    private const val FORM_WORDS = 3
}
