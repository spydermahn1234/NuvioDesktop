package com.nuvio.app.features.preroll
// FORK (Spyder): fork:film-guide - readings of the ending and the Director's notebook, not in UmbraProjects. See CLAUDE.md.

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** The part of a film's pack that Explore ending and the Director's notebook read. Optional: an older pack has none. */
@Serializable
data class FilmGuide(
    val guideVersion: Int = VERSION,
    val readings: List<FilmReading> = emptyList(),
    val craft: List<FilmCraft> = emptyList(),
) {
    val isEmpty: Boolean get() = readings.isEmpty() && craft.isEmpty()

    companion object {
        const val VERSION = 1
    }
}

/** One way to read the ending: what it may mean, and what on the screen it rests on. */
@Serializable
data class FilmReading(val id: String, val heading: String, val claim: String, val evidence: String)

/** One choice of the film makers: what can be seen or heard, and what it may do to who watches. */
@Serializable
data class FilmCraft(
    val id: String,
    val topic: CraftTopic,
    val heading: String,
    val observation: String,
    val effect: String,
    /** What to look for when it comes by. Null when it says no more than the observation. */
    val cue: String? = null,
)

/** Named in English in the reply, whatever the language of the words, so that the screen can name it in the app's own. */
@Serializable
enum class CraftTopic {
    Camera, Sound, Editing, Design, Effects, Performance;

    companion object {
        fun from(raw: String?): CraftTopic? = entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
    }
}

/** What the parser may know of the film, to tell a claim about it from one about its makers or about another film. */
internal data class FilmGuideContext(
    val title: String = "",
    val directors: List<String> = emptyList(),
    /** The other films of the set: a text that names one of them may give it away. */
    val otherFilms: List<String> = emptyList(),
)

internal object FilmGuideRules {
    const val MAX_READINGS = 2
    const val MAX_CRAFT = 4
    const val MAX_BYTES = 12 * 1024
    const val MAX_ID = 32
    const val MAX_HEADING = 48
    const val MAX_CUE = 90
    const val MAX_TEXT = 150

    /** Two texts that share this much say the same thing. */
    private const val SAME = 0.7f

    private val ID = Regex("[A-Za-z0-9_-]{1,$MAX_ID}")
    private val TIMECODE = Regex("""\b\d{1,2}:\d{2}(:\d{2})?\b|\b\d+ ?(minutes?|mins?|hours?) (in|into|before|from)\b""", RegexOption.IGNORE_CASE)
    private val QUOTED = Regex("""["“”„«»][^"“”„«»]*\s[^"“”„«»]*\s[^"“”„«»]*["“”„«»]""")
    private val SETTLED = Regex(
        """\b(definitively|definitely|undeniabl[ey]|unquestionabl[ey]|indisputabl[ey]|without (a )?doubt|no doubt|proves?|proved|proven|confirms?|confirmed|the (real|true|correct|only) (answer|meaning|ending))\b""",
        RegexOption.IGNORE_CASE,
    )
    private val OTHER_PARTS = Regex("""\b(sequels?|prequels?|next (film|movie|instal+ment)|follow-up|spin-?offs?)\b""", RegexOption.IGNORE_CASE)
    private const val SAYS = "(has |had |once |later |himself |herself )?(said|says|explain(s|ed)|confirm(s|ed)|stated|states|revealed|reveals|admitted|told|tells us in|intend(s|ed)|meant|want(s|ed) (us|the|to)|insist(s|ed))"

    /** Null when there is nothing usable: a wrong version, too much of it, or no entry that holds. The rest of the pack is not touched. */
    fun parse(root: JsonObject, context: FilmGuideContext = FilmGuideContext()): FilmGuide? {
        if ((root["guideVersion"] as? JsonPrimitive)?.intOrNull != FilmGuide.VERSION) return null
        val readings = root["readings"] as? JsonArray
        val craft = root["craft"] as? JsonArray
        if (listOfNotNull(readings, craft).sumOf { it.toString().encodeToByteArray().size } > MAX_BYTES) return null
        val intent = intentOf(context.directors)
        val others = otherNames(context)
        fun fine(text: String?): String? = text?.takeUnless { t ->
            TIMECODE.containsMatchIn(t) || QUOTED.containsMatchIn(t) || OTHER_PARTS.containsMatchIn(t) ||
                intent.containsMatchIn(t) || others.any { PlainWords.names(t, it) }
        }
        fun JsonObject.words(key: String, max: Int): String? = fine(PlainWords.clean(text(key), max))

        val ids = mutableSetOf<String>()
        val shownReadings = mutableListOf<FilmReading>()
        for (item in readings.objects()) {
            if (shownReadings.size == MAX_READINGS) break
            val reading = FilmReading(
                id = item.id() ?: continue,
                heading = item.words("heading", MAX_HEADING) ?: continue,
                claim = item.words("claim", MAX_TEXT) ?: continue,
                evidence = item.words("evidence", MAX_TEXT) ?: continue,
            )
            if (listOf(reading.heading, reading.claim, reading.evidence).any { SETTLED.containsMatchIn(it) }) continue
            // Another wording of the same thing is not another reading.
            if (shownReadings.any { PlainWords.shared(it.claim, reading.claim) >= SAME }) continue
            if (ids.add(reading.id)) shownReadings += reading
        }
        ids.clear()
        val shownCraft = mutableListOf<FilmCraft>()
        for (item in craft.objects()) {
            if (shownCraft.size == MAX_CRAFT) break
            val observation = item.words("observation", MAX_TEXT) ?: continue
            val detail = FilmCraft(
                id = item.id() ?: continue,
                topic = CraftTopic.from(item.text("topic")) ?: continue,
                heading = item.words("heading", MAX_HEADING) ?: continue,
                observation = observation,
                effect = item.words("effect", MAX_TEXT) ?: continue,
                cue = item.words("cue", MAX_CUE)?.takeIf { PlainWords.shared(it, observation) < SAME },
            )
            if (shownCraft.any { PlainWords.shared(it.observation, detail.observation) >= SAME }) continue
            if (ids.add(detail.id)) shownCraft += detail
        }
        return FilmGuide(readings = shownReadings, craft = shownCraft).takeUnless { it.isEmpty }
    }

    private fun JsonArray?.objects(): List<JsonObject> = orEmpty().mapNotNull { it as? JsonObject }

    /** Only a real string: a number or a list in its place is a malformed entry. */
    private fun JsonObject.text(key: String): String? = (this[key] as JsonElement? as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
    private fun JsonObject.id(): String? = text("id")?.takeIf { ID.matches(it) }

    /** "Nolan has confirmed", "the director wanted": what the makers meant is not known here. */
    private fun intentOf(directors: List<String>): Regex {
        val names = directors.flatMap { listOf(it.trim(), it.trim().substringAfterLast(' ')) }.filter { it.length >= 3 }.distinct().map { Regex.escape(it) }
        val who = (names + listOf("(the )?(director|film-?makers?|screenwriter|writer)")).joinToString("|")
        return Regex("""\b($who)\b[ ,]+$SAYS\b|\baccording to ($who)\b|\b(in an )?interviews?\b""", RegexOption.IGNORE_CASE)
    }

    /** The other films by name. A single plain word ("Alien", "Rocky") is as likely a character, so it does not count. */
    private fun otherNames(context: FilmGuideContext): List<String> = context.otherFilms.map { it.trim() }.filter { other ->
        other.length >= 4 && other.any { it == ' ' || it.isDigit() } && !context.title.contains(other, ignoreCase = true)
    }

    // ---- where it can be opened from ----

    private val CRAFT_CARDS = setOf(PostShowCardKind.BehindTheScenes, PostShowCardKind.WatchAgain, PostShowCardKind.EasterEgg, PostShowCardKind.Themes)
    private val SIGNPOSTS = setOf(PostShowCardKind.Motivation, PostShowCardKind.Themes, PostShowCardKind.Connection)

    /** What [card] offers. Explore ending stands on the ending, and on another card only when that speaks of the same evidence. */
    fun offers(cards: List<PostShowCard>, card: PostShowCard, guide: FilmGuide?): List<GuideDoor> {
        if (guide == null) return emptyList()
        val out = mutableListOf<GuideDoor>()
        when {
            guide.readings.isEmpty() -> Unit
            card.kind == PostShowCardKind.Ending -> out += GuideDoor.Ending(guide.readings.first().id)
            card.kind in SIGNPOSTS ->
                guide.readings.firstOrNull { (PlainWords.significant(it.evidence) intersect PlainWords.significant(card.text)).size >= 2 }
                    ?.let { out += GuideDoor.Ending(it.id) }
        }
        if (guide.craft.isNotEmpty()) {
            val own = cards.any { it.kind in CRAFT_CARDS }
            // With no card about how it was made, the notebook stands on the ending, or else on the first card.
            val here = if (own) card.kind in CRAFT_CARDS else card == (cards.firstOrNull { it.kind == PostShowCardKind.Ending } ?: cards.first())
            if (here) out += GuideDoor.Notebook(guide.craft.first().id)
        }
        return out
    }
}

/** A word on a card that opens a part of the guide. */
sealed interface GuideDoor {
    val itemId: String

    data class Ending(override val itemId: String) : GuideDoor
    data class Notebook(override val itemId: String) : GuideDoor
}
