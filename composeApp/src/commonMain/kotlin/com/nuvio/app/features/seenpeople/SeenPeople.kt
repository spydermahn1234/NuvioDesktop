package com.nuvio.app.features.seenpeople
// FORK (Spyder): "You know this face", not in UmbraProjects. See CLAUDE.md.

import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaPerson
import com.nuvio.app.features.library.libraryHistoryTitles
import com.nuvio.app.features.tmdb.TmdbMetadataService
import com.nuvio.app.features.tmdb.TmdbService
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * fork:seen-people - the look-ups behind "You saw him in ...": a person's roles and what TMDB says of the titles that
 * may be one of yours. Two requests or so a person, kept for the session; ids once found are kept on disk by TmdbService.
 */
internal object SeenPeople {
    private fun isShow(type: String): Boolean = TmdbService.normalizeMediaType(type) == "tv"
    private fun isTitle(type: String): Boolean = TmdbService.normalizeMediaType(type).let { it == "tv" || it == "movie" }

    /** Everything finished here: watched marks (this PC's, Trakt's, Simkl's) and films played to their end. */
    fun seenTitles(
        items: List<WatchedItem> = WatchedRepository.uiState.value.items,
        progress: List<WatchProgressEntry> = WatchProgressRepository.uiState.value.entries,
        names: (List<WatchedItem>) -> Map<Pair<String, String>, String> = ::showNames,
    ): List<SeenTitle> {
        val year = Regex("""\d{4}""")
        val named = names(items)
        val marked = items.filter { isTitle(it.type) }.groupBy { it.type to it.id }.map { (key, rows) ->
            val (type, id) = key
            val show = isShow(type)
            val own = rows.firstOrNull { it.season == null && it.episode == null }
            SeenTitle(
                id = id,
                isShow = show,
                name = own?.name ?: named[key] ?: rows.first().name,
                year = own?.releaseInfo?.let { year.find(it)?.value?.toIntOrNull() },
                lastSeenMs = rows.maxOf { it.markedAtEpochMs },
                episodes = rows.filter { (it.season ?: 0) > 0 && it.episode != null }.distinctBy { it.season to it.episode }.size,
                whole = show && own != null,
            )
        }
        val known = marked.mapTo(HashSet()) { it.isShow to it.id }
        val played = progress
            .filter { isTitle(it.parentMetaType) && !isShow(it.parentMetaType) && it.isEffectivelyCompleted }
            .filterNot { (false to it.parentMetaId) in known }
            .map { SeenTitle(it.parentMetaId, isShow = false, name = it.title, lastSeenMs = it.lastUpdatedEpochMs) }
            .distinctBy { it.id }
        return marked + played
    }

    /** An episode's row carries the episode's name; the history knows the show's. */
    private fun showNames(items: List<WatchedItem>): Map<Pair<String, String>, String> =
        libraryHistoryTitles(items, cached = { type, id -> MetaDetailsRepository.peekAny(type, id) })
            .associate { (it.type to it.id) to it.name }

    /** The line for [person] in the title playing now, or null when there is nothing certain to say. */
    suspend fun line(person: MetaPerson, playingTmdbId: Int, playingIsShow: Boolean, seen: List<SeenTitle>): SeenLine? {
        if (seen.isEmpty()) return null
        val id = person.tmdbId?.takeIf { it > 0 } ?: TmdbService.findPersonId(person.name, "Acting") ?: return null
        val found = TmdbMetadataService.fetchPersonRoles(id) ?: return null
        // Found by name only: it is this person when the title that plays is among their roles.
        if (person.tmdbId == null && found.roles.none { it.tmdbId == playingTmdbId && it.isShow == playingIsShow }) return null
        val titles = mutableListOf<String>()
        for (candidate in SeenPeopleRules.candidates(found.roles, seen, playingTmdbId, playingIsShow)) {
            if (!certain(candidate)) continue
            titles += candidate.role.title
            if (titles.size == SeenPeopleRules.TITLES_MAX) break
        }
        return SeenPeopleRules.line(found.gender, titles)
    }

    /** fork:whole-career - a person's films and which of them you finished. */
    suspend fun career(personId: Int, directs: Boolean, today: String): Career? = withContext(Dispatchers.Default) {
        WatchedRepository.ensureLoaded()
        val person = TmdbMetadataService.fetchPersonRoles(personId) ?: return@withContext null
        val films = CareerRules.films(person, directs, today)
        val roles = films.map { PersonRole(it.tmdbId, isShow = false, title = it.title, year = it.date.take(4).toIntOrNull(), order = 0) }
        val seen = SeenPeopleRules.candidates(roles, seenTitles(), playingTmdbId = null, playingIsShow = false)
            .filter { certain(it) }.mapTo(HashSet()) { it.role.tmdbId }
        Career(films, seen)
    }

    private suspend fun certain(candidate: SeenRole): Boolean {
        val media = if (candidate.role.isShow) "tv" else "movie"
        if (TmdbService.ensureTmdbId(candidate.seen.id, media)?.toIntOrNull() != candidate.role.tmdbId) return false
        if (!candidate.role.isShow) return true
        val episodes = if (candidate.seen.whole) null else TmdbMetadataService.fetchTitleProfile(candidate.role.tmdbId, "tv")?.numberOfEpisodes
        return SeenPeopleRules.surelySeen(candidate.role.episodes, candidate.seen, episodes)
    }
}
