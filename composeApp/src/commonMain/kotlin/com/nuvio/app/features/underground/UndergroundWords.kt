// FORK UI (Spyder): The Underground, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.underground

import com.nuvio.app.features.home.fanart.FanartRules
import kotlin.math.roundToInt

/** fork:underground - what the pages say. Only what is known, in the words of a TV guide. */
internal object UgWords {
    private val BUCKETS = listOf(100 to "Deepest available", 95 to "Rare finds", 80 to "Underground", 65 to "Hidden gems", 45 to "Cult favourites", 30 to "Overlooked", 15 to "Familiar", 0 to "Mainstream")

    fun bucket(depth: Int): String = BUCKETS.first { depth >= it.first }.second

    /** 0 for Mainstream, 7 for the deepest: a new picture comes with a new bucket. */
    fun bucketIndex(depth: Int): Int = BUCKETS.size - 1 - BUCKETS.indexOfFirst { depth >= it.first }

    fun percent(depth: Double): String = "${depth.roundToInt()}%"

    fun count(n: Int, one: String, many: String = one + "s"): String = "$n ${if (n == 1) one else many}"

    /** The line over a list. */
    fun over(type: UgType, target: Int, ranking: UgRanking?, seed: UgRef?): List<String> {
        val from = seed?.let { "From ${it.name}" }
        return when (ranking?.mode) {
            UgMode.Personal -> listOfNotNull("New to you", "$target% wanted", from)
            UgMode.Related -> listOfNotNull("Related picks", "depth data unavailable", from)
            else -> listOfNotNull("$target%", from ?: bucket(target))
        }
    }

    /** What stands small at the foot of a list: what it was measured against, and that it was looked further. */
    fun under(ranking: UgRanking?, cohort: UgCohort?, target: Int): String? = when {
        ranking == null || ranking.all.isEmpty() -> null
        ranking.mode == UgMode.Measured && cohort != null -> {
            val wide = if (ranking.widened) ". Few there, so it goes from ${(target - ranking.band).coerceAtLeast(0)}% to ${(target + ranking.band).coerceAtMost(100)}%" else ""
            "Relative to ${cohort.size} ${cohort.metric}$wide"
        }
        ranking.mode == UgMode.Personal -> "By how far each is from what you opened here lately, not by how well known it is"
        else -> "In the order of the source. How well known they are is not known"
    }

    private fun and(names: List<String>): String = if (names.size < 2) names.joinToString("") else names.dropLast(1).joinToString(", ") + " and " + names.last()

    /** One thing that ties [c] to where it came from. Never that somebody liked anything. */
    fun reason(c: UgCandidate, seed: UgRef?, depth: Double?, cohort: UgCohort?, names: Map<String, String> = emptyMap()): String {
        if (seed != null) {
            if (seed.key in c.near) return if (c.ref.music) "Deezer lists ${c.ref.name} among the artists related to ${seed.name}." else "TMDB recommends it beside ${seed.name}."
            val shared = c.tags.filter { it in seed.genres }
            if (shared.isNotEmpty()) return "It shares ${and(shared.take(3).map { it.lowercase() })} with ${seed.name}."
        }
        c.near.entries.filter { it.key in names }.maxWithOrNull(compareBy<Map.Entry<String, Double>> { it.value }.thenByDescending { it.key })?.let {
            val by = names.getValue(it.key)
            return if (c.ref.music) "Deezer lists ${c.ref.name} among the artists related to $by." else "TMDB recommends it beside $by."
        }
        if (depth != null && cohort != null) return "${depth.roundToInt()} in 100 of these ${cohort.size} ${cohort.metric.substringBeforeLast(" by ")} have more ${cohort.metric.substringAfterLast(" by ")}."
        return if (c.tags.isNotEmpty()) and(c.tags.take(3).toList()).lowercase().replaceFirstChar { it.uppercase() } + "." else "It is in the same list."
    }

    /** One thing worth knowing before; null when there is nothing. */
    fun caveat(c: UgCandidate, minutes: Int?, language: (String) -> String): String? = when {
        c.ref.music -> null
        c.rating != null && c.votes != null && c.votes < 30 -> "Its score rests on ${count(c.votes, "vote")}"
        c.rating != null && c.rating < 5.5 -> "Rated ${tenth(c.rating)} of 10 on TMDB"
        minutes != null && minutes >= 150 -> "It runs ${FanartRules.minutes(minutes)}"
        c.language != null && c.language != "en" -> "In ${language(c.language)}"
        else -> null
    }

    fun tenth(rating: Double): String = ((rating * 10).roundToInt() / 10.0).toString()

    /** "2013 / 1 h 29 mins / Science fiction"; a missing one is left out. */
    fun facts(ref: UgRef, minutes: Int?): List<String> = listOfNotNull(ref.year?.take(4), minutes?.takeIf { it > 0 }?.let(FanartRules::minutes), ref.genres.firstOrNull())

    fun journeyName(root: UgRef): String = "From ${root.name}"

    /** What was found here, for The Vault. Only what this PC has seen. */
    fun statistics(history: List<UgSeen>): List<String> {
        if (history.isEmpty()) return emptyList()
        val once = history.distinctBy { it.ref.key }
        val genre = once.flatMap { it.ref.genres }.groupingBy { it }.eachCount().entries.maxWithOrNull(compareBy<Map.Entry<String, Int>> { it.value }.thenByDescending { it.key })
        val deepest = once.filter { it.depth != null && it.measuredBy != null }.maxByOrNull { it.depth!! }
        return listOfNotNull(
            count(once.size, "discovery", "discoveries"),
            genre?.let { "most of them ${it.key.lowercase()}" },
            deepest?.let { "deepest ${it.ref.name}, ${percent(it.depth!!)} of ${it.measuredBy}" },
        )
    }
}

/** One row of the controls. */
internal enum class UgControl(val label: String) {
    Depth("Depth"), Similarity("Similarity"), Experimentation("Experimentation"), Country("Country"), Rating("Minimum rating"), Watched("Already watched"),
    Decade("Decade"), Language("Language"), Votes("Minimum votes"), Playable("Prefer playable")
}

/** fork:underground - the values of the controls. */
internal object UgControls {
    /** What the films' source can answer; the music's knows none of country, score, language and year. */
    fun front(type: UgType): List<UgControl> =
        if (type == UgType.Music) listOf(UgControl.Depth, UgControl.Similarity, UgControl.Experimentation, UgControl.Watched)
        else listOf(UgControl.Depth, UgControl.Similarity, UgControl.Experimentation, UgControl.Country, UgControl.Rating, UgControl.Watched)

    fun more(type: UgType): List<UgControl> = if (type == UgType.Music) listOf(UgControl.Playable) else listOf(UgControl.Decade, UgControl.Language, UgControl.Votes, UgControl.Playable)

    val COUNTRIES = listOf(null to "Worldwide", "GB" to "United Kingdom", "IE" to "Ireland", "US" to "United States", "CA" to "Canada", "AU" to "Australia", "FR" to "France", "DE" to "Germany", "IT" to "Italy", "ES" to "Spain",
        "DK" to "Denmark", "SE" to "Sweden", "NO" to "Norway", "FI" to "Finland", "PL" to "Poland", "CZ" to "Czechia", "JP" to "Japan", "KR" to "South Korea", "HK" to "Hong Kong", "IN" to "India", "IR" to "Iran", "BR" to "Brazil", "MX" to "Mexico", "AR" to "Argentina")
    val LANGUAGES = listOf(null to "Any", "en" to "English", "fr" to "French", "de" to "German", "it" to "Italian", "es" to "Spanish", "pt" to "Portuguese", "da" to "Danish", "sv" to "Swedish", "no" to "Norwegian", "fi" to "Finnish", "pl" to "Polish",
        "cs" to "Czech", "ru" to "Russian", "ja" to "Japanese", "ko" to "Korean", "zh" to "Chinese", "cn" to "Cantonese", "hi" to "Hindi", "fa" to "Persian", "tr" to "Turkish", "ar" to "Arabic")
    private val VOTES = listOf(null, 10, 25, 50, 100, 250, 500, 1000)
    private val DECADES = listOf<Int?>(null) + (2020 downTo 1920 step 10)
    private val RATINGS = listOf<Int?>(null) + (1..9)

    fun language(code: String): String = LANGUAGES.firstOrNull { it.first == code }?.second ?: code

    private fun <T> List<T>.step(now: T, by: Int): T = this[(indexOf(now).coerceAtLeast(0) + by).coerceIn(0, lastIndex)]

    fun stepped(c: UgControl, s: UgSettings, by: Int): UgSettings = when (c) {
        UgControl.Depth -> s.copy(depth = (s.depth + by * 5).coerceIn(0, 100))
        UgControl.Similarity -> s.copy(similarity = (s.similarity + by * 5).coerceIn(0, 100))
        UgControl.Experimentation -> s.copy(experimentation = (s.experimentation + by * 5).coerceIn(0, 100))
        UgControl.Country -> s.copy(country = COUNTRIES.map { it.first }.step(s.country, by))
        UgControl.Rating -> s.copy(minRating = RATINGS.step(s.minRating, by))
        UgControl.Watched -> s.copy(excludeWatched = !s.excludeWatched)
        UgControl.Decade -> s.copy(decade = DECADES.step(s.decade, by))
        UgControl.Language -> s.copy(language = LANGUAGES.map { it.first }.step(s.language, by))
        UgControl.Votes -> s.copy(minVotes = VOTES.step(s.minVotes, by))
        UgControl.Playable -> s.copy(preferPlayable = !s.preferPlayable)
    }

    fun label(c: UgControl, type: UgType): String = if (c == UgControl.Watched && type == UgType.Music) "In your library" else c.label

    fun value(c: UgControl, s: UgSettings): String = when (c) {
        UgControl.Depth -> "${s.depth}%"
        UgControl.Similarity -> "${s.similarity}%"
        UgControl.Experimentation -> "${s.experimentation}%"
        UgControl.Country -> COUNTRIES.firstOrNull { it.first == s.country }?.second ?: s.country.orEmpty()
        UgControl.Rating -> s.minRating?.let { "$it out of 10" } ?: "Off"
        UgControl.Watched -> if (s.excludeWatched) "Exclude" else "Include"
        UgControl.Decade -> s.decade?.let { "${it}s" } ?: "All"
        UgControl.Language -> s.language?.let(::language) ?: "Any"
        UgControl.Votes -> s.minVotes?.let { "$it" } ?: "Off"
        UgControl.Playable -> if (s.preferPlayable) "On" else "Off"
    }
}
