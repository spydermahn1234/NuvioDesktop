package com.nuvio.app.features.seenpeople
// FORK (Spyder): "Whole career", not in UmbraProjects. See CLAUDE.md.

/** One film of a career, in the order they came out. */
data class CareerFilm(val tmdbId: Int, val title: String, val date: String)

/** fork:whole-career - "14 of 52": the films in order of their date, and which of them you finished. */
data class Career(val films: List<CareerFilm>, val seenIds: Set<Int>) {
    val seen: Int = films.count { it.tmdbId in seenIds }
}

object CareerRules {
    /** A person with fewer films than this has no career to count. */
    const val FILMS_MIN = 3
    private val uncredited = Regex("""\buncredited\b""", RegexOption.IGNORE_CASE)

    /** What counts: films that are out, credited, each once; what they directed for a director, else what they play in. */
    fun films(person: PersonRoles, directs: Boolean, today: String): List<CareerFilm> =
        (if (directs) person.directed.ifEmpty { person.roles } else person.roles.ifEmpty { person.directed })
            .asSequence()
            .filterNot { it.isShow || uncredited.containsMatchIn(it.part.orEmpty()) }
            .mapNotNull { role -> role.date?.takeIf { it.length >= 4 && it <= today }?.let { CareerFilm(role.tmdbId, role.title, it) } }
            .distinctBy { it.tmdbId }
            .sortedWith(compareBy<CareerFilm> { it.date }.thenBy { it.tmdbId })
            .toList()

    /** Nothing is said of a person of whom you saw nothing. */
    fun shows(career: Career?): Boolean = career != null && career.films.size >= FILMS_MIN && career.seen > 0

    /** A line per film over [width]: the step from one to the next, and how thick each is. */
    fun lines(count: Int, width: Float): Pair<Float, Float> {
        if (count <= 1) return 0f to MOST_THICK
        // Few films stand close together at the left rather than far apart.
        val step = minOf(width / (count - 1), MOST_STEP)
        return step to minOf(step * 0.42f, MOST_THICK)
    }

    private const val MOST_THICK = 8f
    private const val MOST_STEP = 40f
}
