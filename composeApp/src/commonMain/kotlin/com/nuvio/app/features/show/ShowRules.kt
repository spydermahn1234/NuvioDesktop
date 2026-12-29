// FORK (Spyder): fork:the-show, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.show

import kotlin.math.abs

/*
 * fork:the-show (Nick, Dec 29 2026; mockup: the page "Nuvio: the new features show") - new features and the first setup, as one
 * full-screen show. This file is the pure part: what is new for whom, which pages there are, and where the trailer cuts.
 */

/** What a feature needs before it can do anything. A scene for something that cannot work is left out. */
internal enum class ShowNeed { Nothing, LiveTv, Lights }

/**
 * The features that have a scene. **A new feature gets its entry here**, a branch in [ShowHands] for its switch, and its picture in
 * ShowScenes.kt. The order is that of the show. The name is what is remembered as seen: never change it.
 */
internal enum class ShowItem(val label: String, val part: String, val lines: List<String>, val need: ShowNeed = ShowNeed.Nothing, /** There without a switch. */ val ready: Boolean = false, val serif: Boolean = false) {
    Matchday("Matchday", "Live TV", listOf("Your match has pages of its own,", "from the build-up to the report."), ShowNeed.LiveTv),
    Room("Read the Room", "What to watch", listOf("Three picks that end before you want", "to stop. Or a plan for the evening.")),
    Guide("Intelligent guide", "Live TV", listOf("It reads the whole guide for you,", "and keeps three programmes."), ShowNeed.LiveTv),
    Sleep("Sleep check", "Player", listOf("You fall asleep. The series stops,", "and your place is kept.")),
    Goal("Goal lights", "Lights", listOf("Your team scores,", "and the room says so."), ShowNeed.Lights),
    Morning("The Morning After", "Home", listOf("A magazine about each match.", "It hides the score until you ask."), ShowNeed.LiveTv, serif = true),
    Stage("Words in the picture", "Music", listOf("The Stage sets lyrics into the photograph, behind whoever sings."), ready = true),
    Curator("The Curator", "Discover", listOf("A magazine of films and albums.", "Each issue has one idea."), ready = true),
    Underground("The Underground", "Discover", listOf("Choose how little known a film may be,", "and go down from there."), ready = true),
}

/** What this Nuvio has already. Everything that makes the show aware of its user is decided from this. */
internal data class ShowFacts(
    /** This Nuvio was installed new, and the first setup was neither finished nor left out. */
    val fresh: Boolean = false,
    val addons: Int = 0,
    val watched: Int = 0,
    val playlists: Int = 0,
    val tmdb: Boolean = false,
    val ratings: Boolean = false,
    val history: Boolean = false,
    val youTube: Boolean = false,
    val ai: Boolean = false,
    val debrid: Boolean = false,
    val lights: Int = 0,
    val phone: Boolean = false,
)

internal enum class ShowStep { Titles, Colour, Places, Links, Film, Evening }

/** One page of the show. */
internal sealed interface ShowPage {
    data object Trailer : ShowPage
    data class Setup(val step: ShowStep) : ShowPage
    data class Scene(val item: ShowItem) : ShowPage
    data object Reveal : ShowPage
}

/** What the Home line says. */
internal data class ShowNews(val setup: Boolean = false, val count: Int = 0) {
    val any: Boolean get() = setup || count > 0
}

internal object ShowRules {
    /**
     * Somebody who knows Nuvio: an installation from before, or a new one that already has a user's things in it (they came with the
     * account, or were put in by hand). Two such things are enough; a watch history alone is too. They never get the first setup.
     */
    fun seasoned(f: ShowFacts): Boolean {
        if (!f.fresh || f.watched >= KNOWS_NUVIO) return true
        return listOf(f.addons > 0, f.playlists > 0, f.tmdb, f.history, f.debrid, f.youTube, f.watched > 0).count { it } >= 2
    }

    private const val KNOWS_NUVIO = 10

    fun can(item: ShowItem, f: ShowFacts): Boolean = when (item.need) {
        ShowNeed.Nothing -> true
        ShowNeed.LiveTv -> f.playlists > 0
        ShowNeed.Lights -> f.lights > 0
    }

    /** What is new for this user: it can work here, was not shown yet, and is not in use already. */
    fun news(f: ShowFacts, seen: Set<String>, on: (ShowItem) -> Boolean): List<ShowItem> = ShowItem.entries.filter { can(it, f) && it.name !in seen && (it.ready || !on(it)) }

    /** Everything again, from Settings: only what cannot work here is left out. */
    fun all(f: ShowFacts): List<ShowItem> = ShowItem.entries.filter { can(it, f) }

    fun newsPages(items: List<ShowItem>): List<ShowPage> = if (items.isEmpty()) emptyList() else listOf(ShowPage.Trailer) + items.map(ShowPage::Scene) + ShowPage.Reveal

    /** [asked]: from Settings, so nothing is left out. A step that has nothing left to do is not shown by itself. */
    fun setupPages(f: ShowFacts, on: (ShowItem) -> Boolean, asked: Boolean): List<ShowPage> {
        val steps = ShowStep.entries.filter { asked || it != ShowStep.Links || !linked(f) }
        // Sleep check is a line of the film's page.
        val scenes = ShowItem.entries.filter { it != ShowItem.Sleep && !it.ready && can(it, f) && !on(it) }
        return steps.map(ShowPage::Setup) + scenes.map(ShowPage::Scene) + ShowPage.Reveal
    }

    fun linked(f: ShowFacts): Boolean = f.addons > 0 && f.playlists > 0 && f.tmdb && f.ratings && f.history && f.youTube && f.ai && f.debrid

    private val numbers = listOf("No", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten", "Eleven", "Twelve")

    /** "Seven new things", as the Home line says it. */
    fun count(n: Int): String = "${numbers.getOrElse(n) { "$n" }} new ${if (n == 1) "thing" else "things"}"
}

/** Where the trailer cuts, counted in beats: words, two beats for each feature, faster and faster, a stop, and the drop. */
internal class ShowCuts(val features: Int) {
    val build = WORDS + features * 2
    val rest = build + 4
    val drop = rest + 2
    val end = drop + 10

    /** The feature at beat [b], or null outside of that part. */
    fun feature(b: Float): Int? = if (b < WORDS || b >= build) null else ((b - WORDS) / 2).toInt().coerceIn(0, features - 1)

    /** Fewer than three changes a second, whatever the song: pictures that flash faster can harm. */
    fun quick(b: Float): Int = ((b - build) / QUICK).toInt().coerceIn(0, 4)

    companion object {
        const val WORDS = 8
        const val QUICK = 0.8f
    }
}

/** What the trailer needs of a song: when its beats are, from the one the trailer begins on. */
internal class ShowSong(val beatsMs: DoubleArray) {
    val startMs: Long get() = beatsMs.first().toLong()

    /** The beat at [ms] of the song, in parts; before the first one below 0. */
    fun beat(ms: Double): Float {
        val n = beatsMs.size
        if (ms <= beatsMs[0]) return ((ms - beatsMs[0]) / (beatsMs[1] - beatsMs[0])).toFloat()
        var lo = 0
        var hi = n - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (beatsMs[mid] <= ms) lo = mid else hi = mid - 1
        }
        if (lo == n - 1) return lo + ((ms - beatsMs[lo]) / (beatsMs[lo] - beatsMs[lo - 1])).toFloat()
        return lo + ((ms - beatsMs[lo]) / (beatsMs[lo + 1] - beatsMs[lo])).toFloat()
    }

    companion object {
        /** Beats a minute that the cuts can follow. */
        val TEMPO = 82.0..150.0

        /**
         * The piece of a song for a trailer of [cuts]: its drop is where the song gets loud most, on the first beat of a bar, with enough of the
         * song before and after. A fast song is taken at every other beat. Null when the song has no such place.
         */
        fun of(beats: DoubleArray, first: (Int) -> Boolean, level: (fromMs: Double, toMs: Double) -> Float, cuts: ShowCuts): ShowSong? {
            if (beats.size < 16) return null
            val gaps = DoubleArray(beats.size - 1) { beats[it + 1] - beats[it] }.also { it.sort() }
            val tempo = 60_000.0 / gaps[gaps.size / 2]
            val every = when (tempo) { in TEMPO -> 1; in TEMPO.endInclusive..TEMPO.endInclusive * 1.5 -> 2; else -> return null }
            var best = -1
            var most = LEAST_RISE
            for (i in beats.indices) {
                if (!first(i) || i - cuts.drop * every < 0 || i + (cuts.end - cuts.drop + 1) * every >= beats.size) continue
                val before = level(beats[i - 4 * every], beats[i])
                val after = level(beats[i], beats[i + 8 * every])
                val worth = (after - before) + after * 0.35f
                if (after > before && worth > most) { most = worth; best = i }
            }
            if (best < 0) return null
            val from = best - cuts.drop * every
            val picked = DoubleArray(cuts.end + 2) { beats[(from + it * every).coerceAtMost(beats.lastIndex)] }
            // A hole in the beats (a song that stops) would freeze the pictures.
            for (k in 1 until picked.size) if (picked[k] - picked[k - 1] !in 200.0..1_200.0) return null
            return ShowSong(picked)
        }

        private const val LEAST_RISE = 0.12f
    }
}

/** The song's place between two reports of the player, which come a few times a second only. It never runs back. */
internal class ShowClock {
    private var at = -1L
    private var said = -1L
    private var last = 0.0

    fun now(positionMs: Long, playing: Boolean, clockMs: Long): Double {
        if (positionMs != said) { said = positionMs; at = clockMs }
        val guess = positionMs + if (playing) (clockMs - at).coerceIn(0L, 1_500L).toDouble() else 0.0
        // A small step back is only the player being less exact; a large one is another place.
        last = if (guess < last && abs(guess - last) < 700.0) last else guess
        return last
    }
}
