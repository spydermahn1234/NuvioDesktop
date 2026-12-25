package com.nuvio.app.features.search.fanart

import com.nuvio.app.features.discover.BrowseLanguages
import com.nuvio.app.features.discover.TmdbBrowseAnime
import com.nuvio.app.features.discover.TmdbBrowseMedia
import com.nuvio.app.features.discover.TmdbBrowseQuery
import com.nuvio.app.features.discover.TmdbBrowseSort
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.fanart.FanartKind
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.shelves.ShelfCard
import com.nuvio.app.features.home.shelves.ShelfFrameRules
import com.nuvio.app.features.home.shelves.fanartUrl
import com.nuvio.app.features.search.DiscoverEmptyStateReason
import com.nuvio.app.features.search.DiscoverUiState
import com.nuvio.app.features.search.SearchEmptyStateReason
import kotlin.math.floor

/** What the results are narrowed to. */
internal enum class SeekKind(val label: String, val kind: FanartKind?) {
    Everything("Everything", null), Films("Films", FanartKind.Films), Series("Series", FanartKind.Series)
}

/** One thing a word of the sentence can be. */
internal data class SeekOption(val key: String, val label: String)

/** One word of the sentence, with all it can be; [at] is the key of the one it is. */
internal data class SeekPart(val id: String, val options: List<SeekOption>, val at: String) {
    val index: Int get() = options.indexOfFirst { it.key == at }.coerceAtLeast(0)
    val label: String get() = options.getOrNull(index)?.label.orEmpty()
}

/** Where a slice of the results is: its middle line's left edge and its width, in the design's units. */
internal data class SeekSlice(val x: Float, val w: Float)

/** The pure part of Search and of Discover's "Make your own"; tested in FanartSeekRulesTest. */
internal object FanartSeekRules {
    // ---- Results. ----

    /** The searches of before, without one that was only the start of another ("room for rome", "room for romeo"). */
    fun past(searches: List<String>): List<String> =
        searches.filter { one -> searches.none { it.length > one.length && it.startsWith(one, ignoreCase = true) } }

    /** Every row's titles as one list, each once, the names that fit [query] best first; the rows' own order within that. */
    fun hits(sections: List<HomeCatalogSection>, query: String): List<ShelfCard.Meta> {
        val rows = sections.map { it.items }
        val mixed = buildList {
            for (i in 0 until (rows.maxOfOrNull { it.size } ?: 0)) for (row in rows) row.getOrNull(i)?.let(::add)
        }
        val found = once(mixed).map { it to fit(it.item.name, query) }.sortedBy { it.second }
        // A name that fits: of the rest only the first few stay. They can be the title under another name ("La casa de
        // papel" for "Money Heist"), which an add-on puts first; what it lists after them only shares a word.
        val fitting = found.count { it.second < LOOSE_FIT }
        return (if (fitting == 0) found else found.take(fitting + LOOSE_KEPT)).map { it.first }
    }

    private const val LOOSE_FIT = 4
    const val LOOSE_KEPT = 4
    private val small = setOf("a", "an", "the", "of", "and", "in", "on", "for", "to", "at", "s")

    /** Titles as cards, the same title from a second place left out. */
    fun once(items: List<MetaPreview>): List<ShelfCard.Meta> {
        val ids = HashSet<String>()
        val names = HashSet<String>()
        val pictures = HashSet<String>()
        return items.map { ShelfCard.Meta(it) }.filter { card ->
            val item = card.item
            val year = ShelfFrameRules.year(card)
            // Two addons can know a title by different ids; without a year a name alone proves nothing.
            val named = year == null || names.add("${words(item.name)}|$year|${FanartRules.kindOf(card)}")
            // Nor can they be told apart by eye when they have the very same picture.
            val pictured = card.fanartUrl()?.let { pictures.add("$it|${FanartRules.kindOf(card)}") } ?: true
            ids.add("${item.type.lowercase()}|${item.id}") && named && pictured
        }
    }

    private val signs = Regex("[^\\p{L}\\p{N}]+")
    private fun words(text: String): String = text.lowercase().replace("'", "").replace("’", "").replace(signs, " ").trim()

    /** 0: the name itself, 1: starts with it, 2: a word of it starts with it, 3: it has every word that says
     * something, 4: anything else. "The" in front does not count. */
    fun fit(name: String, query: String): Int {
        val wanted = words(query)
        val whole = words(name)
        val bare = whole.removePrefix("the ")
        return when {
            wanted.isEmpty() -> 4
            whole == wanted || bare == wanted -> 0
            whole.startsWith(wanted) || bare.startsWith(wanted) -> 1
            " $whole".contains(" $wanted") -> 2
            wanted.split(' ').filter { it !in small }.let { said -> said.isNotEmpty() && said.all { " $whole".contains(" $it") } } -> 3
            else -> 4
        }
    }

    fun ofKind(kind: SeekKind, hits: List<ShelfCard.Meta>): List<ShelfCard.Meta> =
        if (kind.kind == null) hits else hits.filter { FanartRules.kindOf(it) == kind.kind }

    /** The words under the results; none when there is nothing to choose between. */
    fun kinds(hits: List<ShelfCard.Meta>): List<Pair<SeekKind, Int>> {
        val all = SeekKind.entries.map { it to ofKind(it, hits).size }
        return if (all.drop(1).all { it.second > 0 }) all else emptyList()
    }

    // ---- Where the slices are. ----

    const val LEAN = 42f
    const val TOP = 410
    const val HEIGHT = 400
    const val FIRST = 70f
    const val WIDE = 672f
    private const val NARROW = 338f
    private const val STEP = 350f

    private fun sliceAt(offset: Int): SeekSlice = when {
        offset < 0 -> SeekSlice(-290f + (offset + 1) * STEP, NARROW)
        offset == 0 -> SeekSlice(FIRST, WIDE)
        else -> SeekSlice(FIRST + WIDE + 18f + (offset - 1) * STEP, NARROW)
    }

    /** Where the result [offset] places from the one in focus is; between places while they move. */
    fun slice(offset: Float): SeekSlice {
        val from = floor(offset).toInt()
        val t = offset - from
        val a = sliceAt(from)
        if (t <= 0f) return a
        val b = sliceAt(from + 1)
        return SeekSlice(a.x + (b.x - a.x) * t, a.w + (b.w - a.w) * t)
    }

    /** The results worth drawing around [index]. */
    fun window(index: Int, count: Int): IntRange = (index - 2).coerceAtLeast(0)..(index + 5).coerceAtMost(count - 1)

    // ---- The sentence. ----

    private const val ANY = ""
    private val sorts = listOf(
        TmdbBrowseSort.Popular to "Popular", TmdbBrowseSort.Trending to "Trending", TmdbBrowseSort.TopRated to "Best rated", TmdbBrowseSort.Newest to "New",
    )
    private val medias = listOf(TmdbBrowseMedia.Movie to "films", TmdbBrowseMedia.Tv to "series", TmdbBrowseMedia.All to "films and series")
    private val filmLengths = listOf("0-90" to "under 90 minutes", "0-120" to "under two hours", "120-0" to "over two hours")
    private val episodeLengths = listOf("15-35" to "half an hour each", "40-75" to "an hour each")

    private fun years(thisYear: Int): List<SeekOption> = buildList {
        add(SeekOption(ANY, "from any year"))
        add(SeekOption("$thisYear-$thisYear", "from $thisYear"))
        add(SeekOption("${thisYear - 1}-${thisYear - 1}", "from ${thisYear - 1}"))
        for (decade in thisYear / 10 * 10 downTo 1950 step 10) add(SeekOption("$decade-${decade + 9}", "from the ${decade}s"))
        add(SeekOption("0-1949", "from before 1950"))
    }

    private fun lengths(media: TmdbBrowseMedia): List<Pair<String, String>> = when (media) {
        TmdbBrowseMedia.Movie -> filmLengths
        TmdbBrowseMedia.Tv -> episodeLengths
        // A film's length and an episode's have nothing to do with each other.
        TmdbBrowseMedia.All -> emptyList()
    }

    private fun span(from: Int?, to: Int?): String = if (from == null && to == null) ANY else "${from ?: 0}-${to ?: 0}"
    private fun ends(key: String): Pair<Int?, Int?> =
        key.takeIf { it != ANY }?.split('-')?.let { (a, b) -> a.toInt().takeIf { it > 0 } to b.toInt().takeIf { it > 0 } } ?: (null to null)

    /** TMDB's genre names as they stand in the middle of a sentence. */
    private fun said(genre: String): String = genre.lowercase().replace("sci-fi", "science fiction")

    /**
     * What Discover's browser is set to, as words that can be changed: "Best rated / crime / films / from the 1990s /
     * in any language / on any service / any length". Without a TMDB key it is an addon's catalog: "films / Popular / any kind".
     */
    fun sentence(state: DiscoverUiState, thisYear: Int): List<SeekPart> = if (state.tmdbSelected) {
        val q = state.tmdbQuery
        buildList {
            add(SeekPart("sort", sorts.map { SeekOption(it.first.name, it.second) }, q.sort.name))
            val genres = state.tmdbOptions.genres.filterNot { it.name.equals("TV Movie", ignoreCase = true) }.map { SeekOption("${it.id}", said(it.name)) }
            val kinds = listOf(SeekOption(ANY, "any kind")) + (genres + SeekOption(ANIME, "anime")).sortedBy { it.label }
            add(SeekPart("genre", kinds, if (q.anime == TmdbBrowseAnime.Only) ANIME else q.genres.firstOrNull()?.toString() ?: ANY))
            add(SeekPart("media", medias.map { SeekOption(it.first.name, it.second) }, q.media.name))
            add(SeekPart("year", years(thisYear), span(q.yearFrom, q.yearTo)))
            add(SeekPart("language", listOf(SeekOption(ANY, "in any language")) + BrowseLanguages.map { SeekOption(it.first, "in ${it.second}") }, q.language ?: ANY))
            val services = state.tmdbOptions.providers
            if (services.isNotEmpty()) add(SeekPart("service", listOf(SeekOption(ANY, "on any service")) + services.map { SeekOption("${it.id}", "on ${it.name}") }, q.providers.firstOrNull()?.toString() ?: ANY))
            val lengths = lengths(q.media)
            if (lengths.isNotEmpty()) add(SeekPart("length", listOf(SeekOption(ANY, "any length")) + lengths.map { SeekOption(it.first, it.second) }, span(q.runtimeMin, q.runtimeMax)))
        }
    } else {
        buildList {
            val catalog = state.selectedCatalog
            if (state.typeOptions.isNotEmpty()) add(SeekPart("type", state.typeOptions.map { SeekOption(it, typeName(it)) }, state.selectedType.orEmpty()))
            if (state.catalogOptions.isNotEmpty()) {
                val twice = state.catalogOptions.groupingBy { it.catalogName }.eachCount()
                add(SeekPart("catalog", state.catalogOptions.map { SeekOption(it.key, if (twice[it.catalogName] == 1) it.catalogName else "${it.catalogName}, ${it.addonName}") }, state.selectedCatalogKey.orEmpty()))
            }
            if (catalog != null && catalog.genreOptions.isNotEmpty()) {
                val any = if (catalog.genreRequired) emptyList() else listOf(SeekOption(ANY, "any kind"))
                add(SeekPart("genre", any + catalog.genreOptions.map { SeekOption(it, it) }, state.selectedGenre ?: ANY))
            }
        }
    }

    private fun typeName(type: String): String = when (type) {
        "movie" -> "films"
        "series" -> "series"
        else -> type.replaceFirstChar { it.uppercase() }
    }

    const val ANIME = "anime"

    /** TMDB's film genres and the series genre that stands for each; the others are the same on both sides. */
    private val toSeries = mapOf(28 to 10759, 12 to 10759, 878 to 10765, 14 to 10765, 10752 to 10768)
    private val toFilms = mapOf(10759 to 28, 10765 to 878, 10768 to 10752)
    private val onBoth = setOf(16, 35, 80, 99, 18, 10751, 9648, 37)

    private fun genreFor(media: TmdbBrowseMedia, id: Int): Int? = when {
        id in onBoth || media == TmdbBrowseMedia.All -> id
        media == TmdbBrowseMedia.Tv -> toSeries[id] ?: id.takeIf { it in toFilms || it > 10760 }
        else -> toFilms[id] ?: id.takeIf { it in toSeries || it in filmOnly }
    }

    private val filmOnly = setOf(36, 27, 10402, 10749, 53)

    /** [query] with the word [part] changed to the option [key]. */
    fun chosen(query: TmdbBrowseQuery, part: String, key: String): TmdbBrowseQuery = when (part) {
        "sort" -> query.copy(sort = TmdbBrowseSort.valueOf(key))
        "genre" -> when (key) {
            ANIME -> query.copy(genres = emptyList(), anime = TmdbBrowseAnime.Only)
            else -> query.copy(genres = listOfNotNull(key.toIntOrNull()), anime = if (query.anime == TmdbBrowseAnime.Only) TmdbBrowseAnime.Include else query.anime)
        }
        "media" -> TmdbBrowseMedia.valueOf(key).let { media ->
            if (media == query.media) query
            else query.copy(media = media, genres = query.genres.mapNotNull { genreFor(media, it) }.distinct(), runtimeMin = null, runtimeMax = null)
        }
        "year" -> ends(key).let { query.copy(yearFrom = it.first, yearTo = it.second) }
        "language" -> query.copy(language = key.ifEmpty { null })
        "service" -> query.copy(providers = listOfNotNull(key.toIntOrNull()))
        "length" -> ends(key).let { query.copy(runtimeMin = it.first, runtimeMax = it.second) }
        else -> query
    }

    /** [query] without what the sentence cannot say (set on the old filter bar): nothing may narrow the results unseen. */
    fun sayable(query: TmdbBrowseQuery, thisYear: Int): TmdbBrowseQuery = TmdbBrowseQuery(
        media = query.media,
        sort = query.sort.takeIf { s -> sorts.any { it.first == s } } ?: TmdbBrowseSort.Popular,
        genres = if (query.anime == TmdbBrowseAnime.Only) emptyList() else query.genres.take(1),
        language = query.language?.takeIf { l -> BrowseLanguages.any { it.first == l } },
        providers = query.providers.take(1),
        anime = query.anime,
    ).let { base ->
        val year = span(query.yearFrom, query.yearTo).takeIf { y -> years(thisYear).any { it.key == y } } ?: ANY
        val length = span(query.runtimeMin, query.runtimeMax).takeIf { l -> lengths(query.media).any { it.first == l } } ?: ANY
        chosen(chosen(base, "year", year), "length", length)
    }

    /** The sentence without the words that narrow nothing: where a title was opened from. */
    fun short(parts: List<SeekPart>): String =
        parts.filterNot { it.at == ANY }.joinToString(" ") { it.label }

    /** Which options stand over and under a word that can be [count] things: two each way, but none of them twice. */
    fun around(count: Int): List<Int> = when {
        count < 2 -> emptyList()
        count == 2 -> listOf(1)
        count < 5 -> listOf(-1, 1)
        else -> listOf(-2, -1, 1, 2)
    }

    // ---- Words. ----

    /** Two letters are enough to search for. */
    const val SEARCH_FROM = 2

    fun searchNote(typed: String, asked: Boolean, loading: Boolean, state: SearchEmptyStateReason?): String? = when {
        typed.isBlank() -> null
        typed.trim().length < SEARCH_FROM -> "One more letter"
        !asked || loading -> null
        state == SearchEmptyStateReason.NoActiveAddons || state == SearchEmptyStateReason.NoSearchCatalogs ->
            "None of your addons can search"
        state == SearchEmptyStateReason.RequestFailed -> "The search got no answer"
        else -> "Nothing found"
    }

    fun mixNote(loading: Boolean, parts: List<SeekPart>, state: DiscoverEmptyStateReason?): String? = when {
        loading -> null
        parts.isEmpty() -> "Add a TMDB key in Settings, or an addon with catalogs"
        state == DiscoverEmptyStateReason.RequestFailed -> "No answer. Change a word to try again"
        else -> "Nothing found. Change a word"
    }
}
