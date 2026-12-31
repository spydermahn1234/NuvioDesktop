// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.library.LibraryArtist
import com.nuvio.app.features.music.library.PlayEntry
import com.nuvio.app.features.music.library.genreKey
import kotlin.math.pow
import kotlin.math.sqrt

/** An artist to meet, and why. */
internal data class DiscoverFind(val name: String, val why: String, val mbid: String? = null, val linked: Boolean = false) {
    val key: String get() = genreKey(name)
}

/** An artist the suggestions start from: how much they count, and how often they were played (0: only saved). */
internal data class DiscoverSeed(val name: String, val weight: Double, val plays: Int, val liked: Boolean = false)

/** A deeper pick is farther down a related-artist list, not a claim about its actual audience size. */
internal enum class DiscoverCurator(val label: String, val exploration: Int, val detail: String) {
    Familiar("Familiar", 0, "Closest to your taste"),
    Adventurous("Adventurous", 65, "65% room for further discoveries"),
    DeepCuts("Deep cuts", 90, "Explore further down related artists");

    companion object {
        fun from(saved: String): DiscoverCurator = entries.firstOrNull { it.name == saved } ?: Adventurous
    }
}

/** fork:discover - who to meet next; the pure part, tested in FanartDiscoverRulesTest. */
internal object FanartDiscoverRules {
    private const val DAY_MS = 24L * 60 * 60 * 1000
    /** A play counts half after this long: what is heard now says more than what was heard in spring. */
    private const val HALF_LIFE_DAYS = 45.0
    const val SEEDS = 12
    /** Heard this often without being in the library: they come first. */
    private const val KNOWN_FROM = 3
    private const val KNOWN_MOST = 4

    private val NOBODY = setOf("variousartists", "various", "unknownartist", "soundtrack", "")

    /** The same for a whole day, another the next day: 0.5 to 1.5. */
    private fun luck(name: String, day: Long): Double {
        var h = day * 1_000_003L + 7
        for (c in genreKey(name)) h = h * 31 + c.code
        h = h xor (h ushr 17)
        return 0.5 + (h and 0xFFFF).toDouble() / 0xFFFF
    }

    /** Whose neighbours to ask for: those played most and lately, favourites, and a few that are only saved. Other ones each day. */
    fun seeds(
        entries: List<PlayEntry>, library: List<LibraryArtist>, nowMs: Long,
        likedArtists: List<String> = emptyList(), affinity: List<String> = emptyList(), rejected: Set<String> = emptySet(),
    ): List<DiscoverSeed> {
        val day = nowMs / DAY_MS
        val names = LinkedHashMap<String, String>()
        val weight = HashMap<String, Double>()
        val plays = HashMap<String, Int>()
        for (e in entries) {
            val name = e.artist?.trim() ?: continue
            val key = genreKey(name)
            if (key in NOBODY || key in rejected) continue
            names.getOrPut(key) { name }
            // In whole days, so that the order stays the same all day.
            val days = (day - e.atMs / DAY_MS).coerceAtLeast(0L).toDouble()
            weight[key] = (weight[key] ?: 0.0) + 0.5.pow(days / HALF_LIFE_DAYS)
            plays[key] = (plays[key] ?: 0) + 1
        }
        for (a in library) {
            val key = genreKey(a.name)
            if (key in NOBODY || key in rejected) continue
            names.getOrPut(key) { a.name }
            weight[key] = (weight[key] ?: 0.0) + if (a.favourite) 4.0 else 0.4
        }
        // The account's already-loaded liked songs add bounded evidence; repeated likes cannot monopolise the deck.
        val liked = HashSet<String>()
        likedArtists.filter { genreKey(it) !in NOBODY && genreKey(it) !in rejected }
            .groupBy(::genreKey).forEach { (key, all) ->
                names.getOrPut(key) { all.first() }
                weight[key] = (weight[key] ?: 0.0) + 2.0 * all.size.coerceAtMost(3)
                liked += key
            }
        // Explicit local "like this sound" / keep votes are durable and idempotent.
        affinity.distinctBy(::genreKey).forEach { name ->
            val key = genreKey(name)
            if (key !in NOBODY && key !in rejected) {
                names.getOrPut(key) { name }
                weight[key] = (weight[key] ?: 0.0) + 8.0
                liked += key
            }
        }
        // The root keeps one artist who is always on from being every seed's weight.
        return names.map { (key, name) -> DiscoverSeed(name, sqrt(weight[key] ?: 0.0) * luck(name, day), plays[key] ?: 0, key in liked) }
            .sortedByDescending { it.weight }.take(SEEDS)
    }

    /** Played again and again, and still not in the library. [left]: keys of who is saved or was turned down. */
    fun known(entries: List<PlayEntry>, left: Set<String>): List<DiscoverFind> =
        entries.mapNotNull { it.artist?.trim() }.groupBy(::genreKey)
            .filter { (key, all) -> key !in NOBODY && key !in left && all.size >= KNOWN_FROM }
            .entries.sortedByDescending { it.value.size }.take(KNOWN_MOST)
            .map { (_, all) -> DiscoverFind(all.first(), "You played them ${all.size} times, and they are not in your library") }

    fun because(seeds: List<DiscoverSeed>): String {
        val likes = seeds.take(2).filter { it.liked }
        if (likes.isNotEmpty()) return "Because you like " + likes.joinToString(" and ") { it.name }
        val names = seeds.take(2).joinToString(" and ") { it.name }
        return if (seeds.take(2).all { it.plays > 0 }) "Because you play $names" else "Because you have $names"
    }

    /**
     * The deck: every seed's neighbours ([similar], closest first) in one order. Who is near to two of yours comes before who
     * is near to one; two after one another are seldom from the same one; who was [seen] on another day comes last.
     */
    fun deck(
        seeds: List<DiscoverSeed>, similar: Map<String, List<String>>, left: Set<String>,
        seen: Set<String> = emptySet(), mode: DiscoverCurator = DiscoverCurator.Familiar,
    ): List<DiscoverFind> {
        class Found(val name: String) {
            var score = 0.0
            var discovery = 0.0
            var strongestRank = Int.MAX_VALUE
            val by = ArrayList<Pair<DiscoverSeed, Double>>()
        }
        val all = LinkedHashMap<String, Found>()
        for (seed in seeds) similar[seed.name].orEmpty().forEachIndexed { rank, name ->
            val key = genreKey(name)
            if (key in NOBODY || key in left || key == genreKey(seed.name)) return@forEachIndexed
            val points = seed.weight / (1.0 + rank * 0.15)
            // Two spellings from one seed must not become two votes.
            all.getOrPut(key) { Found(name) }.takeIf { f -> f.by.none { it.first == seed } }?.let { f ->
                f.score += points
                f.strongestRank = minOf(f.strongestRank, rank)
                f.discovery += seed.weight * (rank + 1).coerceAtMost(16) / 16.0
                f.by += seed to points
            }
        }
        val out = ArrayList<DiscoverFind>()
        var last: String? = null
        fun append(group: List<Found>) {
            val rest = group.toMutableList()
            var slot = 0
            while (rest.isNotEmpty()) {
                // 65/100 adventurous slots target the wider neighbourhood; never invent a popularity figure.
                val explore = mode.exploration > 0 &&
                    ((slot + 1) * mode.exploration / 100 > slot * mode.exploration / 100)
                val ranked = if (explore) rest.sortedWith(compareByDescending<Found> { it.strongestRank >= 4 }.thenByDescending { it.discovery })
                    else rest.sortedByDescending { it.score }
                val near = ranked.take(6)
                val next = near.firstOrNull { f -> f.by.maxBy { it.second }.first.name != last } ?: near.first()
                rest.remove(next)
                val by = next.by.sortedByDescending { it.second }.map { it.first }
                last = by.first().name
                val why = because(by)
                out += DiscoverFind(next.name, if (explore && next.strongestRank >= 4) "Further discovery · $why" else why)
                slot++
            }
        }
        // Fresh candidates have absolute priority over older ones, regardless of mode.
        append(all.filterKeys { it !in seen }.values.toList())
        append(all.filterKeys { it in seen }.values.toList())
        return out
    }

    /** Rerank only unseen cards: never pull the current card (or Back history) out from under the user. */
    fun rerank(shown: List<DiscoverFind>, visitedThrough: Int, ranked: List<DiscoverFind>): List<DiscoverFind> =
        added(if (shown.isEmpty()) emptyList() else shown.take(visitedThrough.coerceIn(0, shown.lastIndex) + 1), ranked)

    /** A bounded, reversible, explicit affinity list. Skips do not call this function. */
    fun affinity(names: List<String>, name: String, like: Boolean): List<String> {
        val key = genreKey(name)
        if (key in NOBODY) return names
        val rest = names.filterNot { genreKey(it) == key }
        return (if (like) rest + name.trim() else rest).takeLast(200)
    }

    /** [more] behind [shown], without anybody twice. What is on the page stays where it is. */
    fun added(shown: List<DiscoverFind>, more: List<DiscoverFind>): List<DiscoverFind> = (shown + more).distinctBy { it.key }

    /** One name on one line, as large as it goes. */
    fun nameSize(name: String): Int = (1700f / (name.length.coerceAtLeast(1) * 0.6f)).toInt().coerceIn(84, 190)

    /** "folk, Wales, since 2009, 4 albums": what is known, short. */
    fun facts(genre: String?, country: String?, born: String?, formed: String?, albums: Int): List<String> = listOfNotNull(
        genre?.trim()?.takeIf { it.isNotEmpty() && it != "..." }?.lowercase(),
        country?.substringAfterLast(',')?.trim()?.takeIf { it.length > 1 },
        born?.takeIf { it.length == 4 && it != "0000" }?.let { "born $it" } ?: formed?.takeIf { it.length == 4 && it != "0000" }?.let { "since $it" },
        albums.takeIf { it > 0 }?.let { FanartMusicRules.count(it, "album") },
    )

    /** The best known songs once each: the same one is often listed again as a video or a live take. */
    fun songs(titles: List<String>): List<Int> {
        val had = HashSet<String>()
        return titles.indices.filter { i -> had.add(genreKey(titles[i].substringBefore('(').substringBefore('[').substringBefore(" - ")).ifEmpty { titles[i] }) }
    }
}
