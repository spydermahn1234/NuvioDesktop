// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv

import androidx.compose.runtime.Immutable
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/*
 * fork:fanart-look - Live TV's Fewer channels: what its places know (canvas page "Fewer channels"). What the answers do is
 * still IptvTriage.kt's; here every channel is looked at once ([FewBook]), so that each tick after that is only counting.
 */

/** The places side by side: three questions, the favourites, and what to do with the answers. */
internal enum class FewPlace(val label: String, val ask: String) {
    Countries("Countries", "Which countries do you watch?"),
    Languages("Languages", "Which languages do you watch in?"),
    Kinds("Kinds", "Which kinds of channel?"),
    Ten("First ten", "Your first ten. They become your favourites."),
    Done("Done", ""),
}

/** What is chosen. [languages] null: the chosen countries' own, until somebody changes them. */
@Immutable
internal data class FewAnswers(val regions: Set<String> = emptySet(), val languages: Set<String>? = null, val kinds: Set<String> = emptySet())

/** One choice of a question, with how many channels it stands for and a few of them by name. */
@Immutable
internal data class FewOption(val id: String, val name: String, val channels: Int, val on: Boolean, val such: List<String>)

/** What one slash of the field says. */
internal enum class FewSlash { Out, In, HereOut, HereIn }

internal enum class FewDeed(val label: String) { Save("Save"), All("Show every channel"), Leave("Leave it") }

/** Every channel of a playlist with its country, language and kind, looked up once. Slow to make (names are read with regexes). */
internal class FewBook private constructor(private val rows: List<Row>, val total: Int) {
    private class Row(val name: String, val num: Int, val region: String, val language: String, val kind: String)

    companion object {
        /** So many channels are named for a choice. */
        private const val SUCH = 3

        fun of(content: IptvPlaylistContent, categoryRegions: Map<String, String>): FewBook {
            val languages = IptvTriageRules.languagesIn(content, content.categories, categoryRegions)
            val rows = content.categories.flatMap { category ->
                val region = categoryRegions[category.id] ?: IptvTriageRules.NO_REGION
                val kind = IptvTriageRules.kindOf(category.name).name
                content.byCategory[category.id].orEmpty().map { Row(it.name, it.num, region, languages[it.key] ?: IptvLanguages.OTHER, kind) }
            }
            return FewBook(rows, content.channels.size)
        }
    }

    /** The languages that count: only those the chosen countries have. */
    fun languages(answers: FewAnswers): Set<String> {
        val there = rows.asSequence().filter { it.region in answers.regions }.mapTo(HashSet()) { it.language }
        return (answers.languages ?: IptvTriageRules.defaultLanguages(answers.regions)).filterTo(LinkedHashSet()) { it in there }
    }

    private fun options(all: Sequence<Row>, of: (Row) -> String, chosen: Set<String>, name: (String) -> String, order: Comparator<FewOption>): List<FewOption> {
        val counts = LinkedHashMap<String, Int>()
        val names = HashMap<String, LinkedHashSet<String>>()
        all.forEach { row ->
            val id = of(row)
            counts[id] = (counts[id] ?: 0) + 1
            val some = names.getOrPut(id) { LinkedHashSet() }
            if (some.size < SUCH && FanartFewRules.isName(row.name)) some += FanartTvRules.cleanName(row.name, row.num)
        }
        return counts.map { (id, n) -> FewOption(id, name(id), n, id in chosen, names[id].orEmpty().toList()) }.sortedWith(order)
    }

    /** What [place] asks about, counted inside the answers before it. Empty for the places that are not questions. */
    fun options(place: FewPlace, answers: FewAnswers): List<FewOption> {
        val biggest = compareByDescending<FewOption> { it.channels }.thenBy { it.name }
        return when (place) {
            FewPlace.Countries -> options(
                rows.asSequence(), { it.region }, answers.regions, { iptvRegionName(it, "No country") },
                compareBy<FewOption> { it.id == IptvTriageRules.NO_REGION }.then(biggest),
            )
            FewPlace.Languages -> options(
                rows.asSequence().filter { it.region in answers.regions }, { it.language }, languages(answers), IptvLanguages::label,
                compareBy<FewOption> { it.id == IptvLanguages.OTHER }.then(biggest),
            )
            FewPlace.Kinds -> {
                val spoken = languages(answers)
                options(
                    rows.asSequence().filter { it.region in answers.regions && it.language in spoken }, { it.kind }, answers.kinds,
                    { IptvChannelKind.byName(it)?.label ?: it }, compareBy { IptvChannelKind.byName(it.id)?.ordinal ?: Int.MAX_VALUE },
                )
            }
            FewPlace.Ten, FewPlace.Done -> emptyList()
        }
    }

    /** What is left after the question of [place]; after the last one for the places that follow it. */
    fun left(place: FewPlace, answers: FewAnswers): Int {
        val spoken = if (place == FewPlace.Countries) emptySet() else languages(answers)
        return rows.count {
            it.region in answers.regions && (place == FewPlace.Countries || it.language in spoken) && (place <= FewPlace.Languages || it.kind in answers.kinds)
        }
    }

    /** The answers as they are saved: only what is really there. */
    fun triage(answers: FewAnswers): IptvTriage =
        IptvTriage(answers.regions, options(FewPlace.Kinds, answers).filter { it.on }.mapTo(HashSet()) { it.id }, languages(answers).toHashSet())
}

/** The pure part; tested in FanartFewRulesTest. */
internal object FanartFewRules {
    const val COLUMNS = 52
    const val LINES = 4
    /** The playlist as this many slashes. */
    const val FIELD = COLUMNS * LINES
    const val TEN = 10

    fun count(n: Int): String = NumberFormat.getIntegerInstance(Locale.UK).format(n)

    fun channels(n: Int): String = if (n == 1) "1 channel" else "${count(n)} channels"

    /** A provider's own heading between channels ("##### UK SPORT #####") is no example of a channel. */
    fun isName(raw: String): Boolean = raw.count { it.isLetterOrDigit() } >= 2 && !HEADING.containsMatchIn(raw)

    private val HEADING = Regex("""([#=*\-_~•|])\1{2}""")

    /** "A, B and C"; with more than [most]: "A, B, C and 4 more". */
    fun join(names: List<String>, most: Int = Int.MAX_VALUE): String = when {
        names.size > most -> names.take(most).joinToString(", ") + " and ${names.size - most} more"
        names.size < 2 -> names.joinToString("")
        else -> names.dropLast(1).joinToString(", ") + " and " + names.last()
    }

    /** What the choice in focus stands for: "2,140 channels, such as BBC One, Dave and Film4." */
    fun foot(option: FewOption): String = channels(option.channels) + (if (option.such.isEmpty()) "" else ", such as " + join(option.such)) + "."

    /** The answers in plain words. */
    fun sentence(countries: List<FewOption>, languages: List<FewOption>, kinds: List<FewOption>): String {
        val from = countries.filter { it.on }.map { if (it.id == IptvTriageRules.NO_REGION) "no named country" else article(it.name) }
        if (from.isEmpty()) return "No country is chosen, so no channel is left."
        val spoken = languages.filter { it.on }.map { if (it.id == IptvLanguages.OTHER) "other languages" else it.name }
        if (spoken.isEmpty()) return "No language is chosen, so no channel is left."
        val what = kinds.filter { it.on }.map { it.name }
        if (what.isEmpty()) return "No kind of channel is chosen, so no channel is left."
        return "Channels from ${join(from, 3)}, in ${join(spoken, 3)}. ${join(what, 4)}."
    }

    private val WITH_THE = setOf("Netherlands", "Philippines", "Bahamas", "Maldives", "Gambia")

    private fun article(country: String) = if (country.startsWith("United ") || country in WITH_THE) "the $country" else country

    /**
     * The playlist as [FIELD] slashes, in the order of the first question's choices. Each question deals the slashes that
     * are still in to its choices, by their size; the choices left out put theirs out. [questions]: the choices of the questions
     * up to where one is; [here]: the choice in focus, of the last of them.
     */
    fun field(questions: List<List<FewOption>>, here: String?): List<FewSlash> {
        val out = MutableList(FIELD) { FewSlash.Out }
        var mine = (0 until FIELD).toList()
        questions.forEachIndexed { q, options ->
            val pool = options.sumOf { it.channels }
            val next = ArrayList<Int>()
            var run = 0
            if (pool > 0 && mine.isNotEmpty()) options.forEach { option ->
                val from = (run.toFloat() / pool * mine.size).roundToInt().coerceAtMost(mine.size - 1)
                run += option.channels
                // Even the smallest choice has a slash, or it would seem to do nothing.
                val to = (run.toFloat() / pool * mine.size).roundToInt().coerceAtLeast(from + 1).coerceAtMost(mine.size)
                val focused = q == questions.lastIndex && option.id == here
                for (k in from until to) {
                    if (option.on) next += mine[k]
                    if (focused) out[mine[k]] = if (option.on) FewSlash.HereIn else FewSlash.HereOut
                }
            }
            mine = next.distinct()
        }
        mine.forEach { if (out[it] == FewSlash.Out) out[it] = FewSlash.In }
        return out
    }

    /** The large number keeps one size on a page: that of the longest it can be. */
    fun numberSize(total: Int): Int = when (count(total).length) {
        in 0..3 -> 400
        in 4..5 -> 280
        6 -> 240
        else -> 205
    }

    /** The favourites after OK on [uid]: off, or on at the end while there is room. */
    fun pick(chosen: List<Int>, uid: Int): List<Int> = when {
        uid in chosen -> chosen - uid
        chosen.size < TEN -> chosen + uid
        else -> chosen
    }

    /** What can be done with the answers; the first is where the page opens. */
    fun deeds(left: Int, saved: Boolean): List<FewDeed> = buildList {
        if (left > 0) add(FewDeed.Save)
        if (saved) add(FewDeed.All)
        add(FewDeed.Leave)
    }

    fun deedFact(deed: FewDeed): String = when (deed) {
        FewDeed.Save -> "Live TV shows only these"
        FewDeed.All -> "as before the questions"
        FewDeed.Leave -> "nothing changes"
    }
}
