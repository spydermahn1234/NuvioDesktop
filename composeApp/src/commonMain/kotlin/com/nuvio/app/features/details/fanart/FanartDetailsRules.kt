package com.nuvio.app.features.details.fanart

import androidx.compose.runtime.Immutable
import com.nuvio.app.features.home.fanart.FanartPicture
import com.nuvio.app.features.home.fanart.FanartRules
import kotlin.math.roundToInt

/*
 * fork:fanart-look - a title's full page (RELEASE.md phase 6): places side by side (Seasons / Season 2 / Cast / Like this /
 * Trailers / Facts), each a list over one picture. This file is what the page knows and the rules it goes by.
 */

/** The places of the page, in the order Left and Right go through them. */
internal enum class DetailPlace(val label: String) {
    Page(""), Seasons("Seasons"), Episodes("Episodes"), Cast("Cast"), Collection("Collection"), Like("Like this"), Trailers("Trailers"), Facts("Facts"), Insights("Insights"), Comments("Comments"),
    /** One person's titles, and what can be done with an episode: opened from a place, not walked to. */
    Person(""), Menu(""), Comment(""),
}

/** Whose menu holding OK opens. */
internal enum class DetailMenu { Episode, Season, Title }

/** One line of a list, and what the page shows while it is in focus. */
@Immutable
internal data class DetailLine(
    val key: String,
    val title: String,
    /** Beside the title while it is in focus: "33 mins left". */
    val fact: String? = null,
    /** Before the title: an episode's number. */
    val number: String? = null,
    /** Seen already. */
    val faint: Boolean = false,
    val picture: FanartPicture? = null,
    val story: String = "",
    val facts: List<String> = emptyList(),
    /** 0..1 along the pink line at the foot, or null for no line. */
    val share: Float? = null,
    /** Shown in columns beside every line, not only the one in focus (Sources). */
    val columns: List<String> = emptyList(),
    /** A few small words over the title ("Best match"); only for the first line, which has nothing above it. */
    val over: String? = null,
)

@Immutable
internal data class DetailSeason(val number: Int, val label: String, val line: DetailLine, val episodes: List<DetailLine>, /** The number shown large, per episode. */ val numbers: List<Int>)

@Immutable
internal data class DetailPerson(val name: String, val role: String = "", val photo: String? = null, val tmdbId: Int? = null, val facts: List<String> = emptyList(), val crew: Boolean = false) {
    val key: String get() = "${tmdbId ?: 0}:$name"
}

/** A person's own page; null [works] while they are being looked up. */
@Immutable
internal data class DetailPersonPage(val key: String, val born: String? = null, val photo: String? = null, val works: List<DetailLine>? = null)

@Immutable
internal data class DetailScore(val value: String, val from: String)

internal object FanartDetailsRules {
    private val seriesTypes = setOf("series", "show", "tv", "tvshow", "anime")

    /**
     * Whether Play can be pressed for the user, on a page that was opened to play: a film as soon as it is known. A series
     * is known before its episodes are, and then only its own id could be played: it waits for the episode to go on with.
     */
    fun canPlayNow(type: String, hasEpisodes: Boolean, hasNext: Boolean): Boolean =
        hasNext || !hasEpisodes && type.trim().lowercase() !in seriesTypes

    /** Where the page can go for a title: a place with nothing in it is left out, and Seasons where there is only one. */
    fun places(seasons: Int, cast: Int, collection: Int, like: Int, trailers: Int, facts: Int, comments: Int = 0, insights: Int = 0): List<DetailPlace> = buildList {
        if (seasons > 1) add(DetailPlace.Seasons)
        if (seasons > 0) add(DetailPlace.Episodes)
        if (cast > 0) add(DetailPlace.Cast)
        if (collection > 1) add(DetailPlace.Collection)
        if (like > 0) add(DetailPlace.Like)
        if (trailers > 0) add(DetailPlace.Trailers)
        if (facts > 0) add(DetailPlace.Facts)
        if (insights > 0) add(DetailPlace.Insights)
        if (comments > 0) add(DetailPlace.Comments)
    }

    /**
     * Where the page opens: on the title itself, with Play first, which is the way to the sources. Only where that was
     * [seen] already (Home's own page of it) on what comes after it: null, the first of its places.
     */
    fun opensOn(seen: Boolean): DetailPlace? = if (seen) null else DetailPlace.Page

    /** An episode and a season have their own menu; where the line in focus is no title, it is that of the page's title. */
    fun menuOf(under: DetailPlace?): DetailMenu? = when (under) {
        DetailPlace.Episodes -> DetailMenu.Episode
        DetailPlace.Seasons -> DetailMenu.Season
        DetailPlace.Page, DetailPlace.Cast, DetailPlace.Trailers, DetailPlace.Facts, DetailPlace.Comments -> DetailMenu.Title
        DetailPlace.Collection, DetailPlace.Like, DetailPlace.Insights, DetailPlace.Person, DetailPlace.Menu, DetailPlace.Comment, null -> null
    }

    /** Left and Right on "Your rating": from nothing it starts at 7, and below 1 is none. */
    fun ratingStep(shown: Int?, by: Int): Int = if (shown == null) 7 else (shown + by).coerceIn(0, 10)

    /** What stands beside "Your rating". */
    fun ratingFact(saved: Int?, chosen: Int?, saving: Boolean, on: String): String = when {
        saving -> "saving"
        chosen == null && saved == null -> "none yet, Left and Right choose"
        chosen == null || chosen == saved -> "$saved of 10 on $on"
        chosen == 0 -> if (saved == null) "none" else "none, OK takes it off $on"
        else -> "$chosen of 10, OK saves it"
    }

    /** "directed it", "directed and wrote it", "directed, wrote and produced it". */
    fun didIt(did: List<String>): String = (if (did.size < 2) did.joinToString("") else did.dropLast(1).joinToString(", ") + " and " + did.last()) + " it"

    fun seasonLabel(number: Int): String = if (number == 0) "Specials" else "Season $number"

    /**
     * An episode's own picture, but only once it has been started: a still can give the story away, so until then the
     * series' own picture is there (Nick, Dec 23).
     */
    fun episodePicture(still: String?, series: String?, poster: String?, started: Boolean): FanartPicture? =
        still?.takeIf { started && it.isNotBlank() }?.let { FanartPicture(large(it)) } ?: series?.takeIf { it.isNotBlank() }?.let { FanartPicture(large(it)) }
            ?: poster?.takeIf { it.isNotBlank() }?.let { FanartPicture(it, blurred = true) }

    private val tmdbSize = Regex("""(image\.tmdb\.org/t/p)/(w\d+|h\d+)/""")

    /** TMDB's own full-size file of a picture asked for at card size. */
    fun large(url: String): String = tmdbSize.replace(url) { "${it.groupValues[1]}/original/" }

    /** Beside an episode: how it stands. [date] when it is not out yet. */
    fun episodeFact(watched: Boolean, minutesLeft: Int?, minutes: Int?, date: String?): String? = when {
        date != null -> date
        watched -> "watched"
        minutesLeft != null -> "${minutes(minutesLeft)} left"
        else -> minutes?.let(::minutes)
    }

    fun minutes(m: Int): String = FanartRules.minutes(m)

    fun toWatch(left: Int, total: Int): String = when {
        total == 0 -> "no episodes yet"
        left == 0 -> "watched"
        left == total && total == 1 -> "1 episode"
        left == total -> "$total episodes"
        else -> "$left to watch"
    }

    private val months = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

    /** "2023-10-29T00:00:00Z" as "29 October 2023"; null for anything else. */
    fun date(raw: String?): String? {
        val parts = raw?.trim()?.take(10)?.split('-')?.mapNotNull(String::toIntOrNull)?.takeIf { it.size == 3 } ?: return null
        val month = months.getOrNull(parts[1] - 1) ?: return null
        return "${parts[2]} $month ${parts[0]}"
    }

    /** The large number's size: one digit fills its place, three still fit in it. */
    fun numberSize(number: Int): Int = when {
        number < 10 -> 720
        number < 100 -> 600
        number < 1000 -> 410
        else -> 300
    }

    /** Scores are out of ten (IMDb) or a hundred; one that is missing is left out. */
    fun scores(imdb: Double?, tomatoes: Double?, metacritic: Double?): List<DetailScore> = buildList {
        imdb?.takeIf { it > 0 }?.let { v -> add(DetailScore(((v * 10).roundToInt() / 10.0).toString(), "IMDb")) }
        tomatoes?.takeIf { it > 0 }?.let { add(DetailScore(it.roundToInt().toString(), "Rotten Tomatoes")) }
        metacritic?.takeIf { it > 0 }?.let { add(DetailScore(it.roundToInt().toString(), "Metacritic")) }
    }

    // ---- The faces. ----

    /** One face's place: its left edge and width along the middle of the page. */
    data class Slice(val x: Float, val w: Float, val strength: Float)

    /** How far a slice leans: the shift of its top against its foot, over 1080. */
    const val LEAN = 113f
    private val slices = listOf(Slice(1080f, 490f, 1f), Slice(1580f, 150f, 1f), Slice(1740f, 105f, 1f), Slice(1855f, 270f, 1f))
    private val right = Slice(2130f, 200f, 0f)
    private val gone = Slice(880f, 160f, 0f)
    private val alone = Slice(-120f, 800f, 1f)
    /** Where the pink slash stands: beside the open face, or beside the person's own page. */
    const val SLASH = 1068f
    const val SLASH_ALONE = 677f

    /** The faces are a ring: after the last comes the first, so the right side is never empty while there are four or more. */
    fun slice(index: Int, at: Int, count: Int, person: Boolean): Slice {
        val away = FanartRules.wrap(index - at, count)
        return when {
            person -> if (away == 0) alone else right
            count > slices.size && away == count - 1 -> gone
            count <= slices.size && index < at -> gone
            else -> slices.getOrNull(if (count <= slices.size) index - at else away) ?: right
        }
    }

    /** The faces that are drawn: the ones on the page and one more each side. */
    fun sliceWindow(at: Int, count: Int): List<Int> =
        if (count <= 0) emptyList() else (-1..slices.size).map { FanartRules.wrap(at + it, count) }.distinct().sorted()

    fun initials(name: String): String = name.split(' ').filter { it.isNotBlank() }.let { w -> listOfNotNull(w.firstOrNull()?.first(), w.drop(1).lastOrNull()?.first()).joinToString("").uppercase() }

    /** A person's name on their page, two lines at most. */
    fun nameSize(name: String): Int {
        val word = name.split(' ').maxOfOrNull { it.length } ?: 1
        return minOf(140, 980 * 100 / (word.coerceAtLeast(1) * 62)).coerceAtLeast(72)
    }
}
