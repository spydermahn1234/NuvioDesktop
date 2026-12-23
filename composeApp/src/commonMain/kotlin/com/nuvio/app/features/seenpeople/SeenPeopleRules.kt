package com.nuvio.app.features.seenpeople
// FORK (Spyder): "You know this face", not in UmbraProjects. See CLAUDE.md.

/*
 * fork:seen-people - which titles you finished a person is in. Pure. A title is found by name and year or by its TMDB id,
 * and is only said once its id agrees (SeenPeople), so two films of one name are never mixed up.
 */

/** One title a person plays in, from TMDB. [order] is their place in a film's cast; [episodes] how many of a show they are in. */
data class PersonRole(
    val tmdbId: Int,
    val isShow: Boolean,
    val title: String,
    val year: Int? = null,
    val order: Int? = null,
    val episodes: Int? = null,
    /** When it came out, as 2026-12-23. */
    val date: String? = null,
    /** Who they play. */
    val part: String? = null,
)

/** What a person plays in and what they directed. [gender] is TMDB's: 1 female, 2 male, 3 non-binary, 0 not set. */
data class PersonRoles(val gender: Int, val roles: List<PersonRole>, val directed: List<PersonRole> = emptyList())

/** One title you have watched. [episodes] is how many different ones of a show; [whole] a show that is marked as a whole. */
data class SeenTitle(
    val id: String,
    val isShow: Boolean,
    val name: String,
    val year: Int? = null,
    val lastSeenMs: Long = 0L,
    val episodes: Int = 0,
    val whole: Boolean = false,
)

data class SeenRole(val role: PersonRole, val seen: SeenTitle)

/** The line on Who is this: "You saw him in" and the titles, which stand heavier. */
data class SeenLine(val lead: String, val titles: List<String>)

object SeenPeopleRules {
    const val TITLES_MAX = 2

    /** Further down a film's cast than this and nobody remembers them from it. */
    const val ORDER_MAX = 25

    /** A show's regulars have no place in a cast list here; they stand beside a film's third name. */
    private const val SHOW_RANK = 2

    /** Letters and digits only, "&" as "and", a leading "The" left out: how two sources write one title. */
    fun nameKey(name: String): String {
        val words = name.lowercase().replace("&", " and ").split(Regex("""[^\p{L}\p{N}]+""")).filter { it.isNotEmpty() }
        return (if (words.size > 1 && words.first() == "the") words.drop(1) else words).joinToString("")
    }

    private fun tmdbIdOf(id: String): Int? =
        id.trim().takeIf { it.startsWith("tmdb:", ignoreCase = true) }?.substringAfterLast(':')?.toIntOrNull()

    /** May [seen] be the title of [role]? Only a first look: the ids decide afterwards. */
    fun looksLike(role: PersonRole, seen: SeenTitle): Boolean {
        if (role.isShow != seen.isShow) return false
        tmdbIdOf(seen.id)?.let { return it == role.tmdbId }
        val name = nameKey(role.title)
        if (name.isEmpty() || name != nameKey(seen.name)) return false
        // A festival year and a cinema year are often one apart.
        return role.year == null || seen.year == null || kotlin.math.abs(role.year - seen.year) <= 1
    }

    /**
     * Whether you must have seen them in the show: all of it, or so many episodes that the ones you saw and the ones they
     * are in cannot miss each other. A guest in one episode is not somebody you know from it.
     */
    fun surelySeen(theirEpisodes: Int?, seen: SeenTitle, showEpisodes: Int?): Boolean {
        val theirs = theirEpisodes ?: return false
        if (theirs < 2) return false
        if (seen.whole) return true
        val all = showEpisodes ?: return false
        return seen.episodes > 0 && seen.episodes + theirs > all
    }

    /** What may be said of a person, the best first; [SeenPeople] stops as soon as two of them are certain. */
    fun candidates(roles: List<PersonRole>, seen: List<SeenTitle>, playingTmdbId: Int?, playingIsShow: Boolean): List<SeenRole> =
        roles.asSequence()
            .filterNot { it.tmdbId == playingTmdbId && it.isShow == playingIsShow }
            .filter { it.isShow || (it.order ?: Int.MAX_VALUE) <= ORDER_MAX }
            .mapNotNull { role -> seen.filter { looksLike(role, it) }.maxByOrNull { it.lastSeenMs }?.let { SeenRole(role, it) } }
            .distinctBy { it.role.isShow to it.role.tmdbId }
            .sortedWith(compareBy<SeenRole> { rank(it.role) }.thenByDescending { it.seen.lastSeenMs })
            .toList()

    private fun rank(role: PersonRole): Int = if (role.isShow) SHOW_RANK else role.order ?: ORDER_MAX

    fun line(gender: Int, titles: List<String>): SeenLine? {
        val shown = titles.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(TITLES_MAX)
        if (shown.isEmpty()) return null
        val who = when (gender) { 1 -> "her"; 2 -> "him"; else -> "them" }
        return SeenLine("You saw $who in", shown)
    }
}
