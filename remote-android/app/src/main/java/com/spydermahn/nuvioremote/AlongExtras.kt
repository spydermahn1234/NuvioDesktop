package com.spydermahn.nuvioremote
// FORK (Spyder): Nick's watch-along companion, phone-side extras. See CLAUDE.md.

/**
 * fork:watch-along extras - facts the phone looks up itself (Wikipedia and IMDb) and adds to the PC's notes, always,
 * whether the PC's track came from the AI, the offline rules, or is still being built. Pure, so it can be tested
 * without Android; the network side is AlongExtrasFetch.
 *
 * **Spoiler-safe by construction**, like the PC's track:
 * - only Wikipedia sections about making the film (Production, Casting, Filming, Music, Release and their kin) are
 *   read, never Plot, Synopsis, Themes, Reception or Legacy, and every sentence goes through [looksSpoilery];
 * - IMDb's trivia page is cut where its Spoilers section starts, and each item goes through [looksSpoilery] too;
 * - each fact is given a time across the running time ([placeExtras]) and is only shown once the film on the TV has
 *   reached it ([revealedExtras]), so the list fills as the film plays, like the PC's notes.
 */
data class AlongExtra(val kind: String, val text: String, val source: String)

/** What the Along tab holds for the film on the TV: the facts found, unplaced (the running time may not be known yet). */
data class AlongExtras(val title: String, val facts: List<AlongExtra>, val done: Boolean)

object AlongExtrasRules {
    const val WIKIPEDIA = "Wikipedia"
    const val IMDB = "IMDb"

    /** At most this many from each source, and never closer together than [MIN_GAP_MS] on the timeline. */
    const val MAX_PER_SOURCE = 12
    const val MIN_GAP_MS = 4 * 60_000L
    private const val MIN_CHARS = 40
    private const val MAX_CHARS = 320

    // The kinds match the PC's AlongKind labels, so the cards read the same.
    private const val MAKING = "Behind the scenes"
    private const val MUSIC = "Music"
    private const val PLACE = "Filmed at"
    private const val CAST = "Cast"
    private const val TRIVIA = "Trivia"

    /** Section headings that are about making the film; anything else (Plot above all) is never read. */
    private val SAFE_HEADINGS = listOf(
        "production", "development", "pre-production", "post-production", "writing", "screenplay", "casting",
        "filming", "principal photography", "shooting", "locations", "design", "special effects", "visual effects",
        "effects", "creature", "puppet", "animatronic", "music", "soundtrack", "score", "release", "box office",
        "marketing", "home media", "background", "conception",
    )

    /** Beats a safe heading: "Release" is fine, "Plot" or "Ending" under any heading is not. */
    private val UNSAFE_HEADINGS = listOf(
        "plot", "synopsis", "summary", "ending", "themes", "analysis", "interpretation", "reception",
        "critical", "legacy", "sequel", "cast list", "characters", "controversy", "accolades", "see also", "references",
        "notes", "external links", "further reading", "bibliography",
    )

    /** Words that give away what happens; a sentence or trivia item with any of these is dropped. */
    private val SPOILER_WORDS = listOf(
        "ended with", "end of the film", "end of the movie", "final scene", "last scene", "final shot", "climactic",
        "spoiler", "is revealed", "turns out", "reveals that", "died in the film", "death of", "death scene",
        "is killed", "are killed", "gets killed", "killed off", "murdered", "survives", "survive the", "at the end",
        "in the end", "post-credits", "after the credits", "epilogue", "storyline", "the sequel", "deleted scene",
    )

    /** Whole words only, so "studies", "skills" and "spending" are not caught. */
    private val UNSAFE_WORD_REGEX =
        Regex("\\b(dies|die|kills|killing|endings?|twists?|climax|finale|plot|plots)\\b", RegexOption.IGNORE_CASE)

    fun looksSpoilery(text: String): Boolean {
        val lower = text.lowercase()
        return SPOILER_WORDS.any { it in lower } || UNSAFE_WORD_REGEX.containsMatchIn(text)
    }

    /** "1984" out of the PC's subtitle line ("1984", "Released 1984", "1984 · Comedy"), if there is one. */
    fun yearOf(subtitle: String?): String? =
        subtitle?.let { Regex("\\b(19|20)\\d{2}\\b").find(it)?.value }

    /** What to search Wikipedia for. */
    fun searchQuery(title: String, year: String?): String =
        listOfNotNull(title.trim(), year, "film").joinToString(" ")

    /**
     * Which of Wikipedia's search results is the film: "Title (1984 film)" first, then "Title (film)", then the bare
     * title, then any "Title (...)" that is a film. Null rather than a guess, so a wrong article is never read.
     */
    fun pickArticle(results: List<String>, title: String, year: String?): String? {
        val wanted = norm(title)
        if (wanted.isEmpty()) return null
        fun base(t: String) = norm(t.substringBefore(" ("))
        fun suffix(t: String) = t.substringAfter(" (", "").substringBefore(")").lowercase()
        val same = results.filter { base(it) == wanted }
        return same.firstOrNull { year != null && suffix(it) == "$year film" }
            ?: same.firstOrNull { suffix(it) == "film" }
            ?: same.firstOrNull { year != null && suffix(it).startsWith(year) && "film" in suffix(it) }
            ?: same.firstOrNull { suffix(it).isEmpty() }
            ?: same.firstOrNull { "film" in suffix(it) }
    }

    private fun norm(s: String): String =
        s.lowercase().replace("&", "and").replace(Regex("[^a-z0-9]+"), " ").trim()

    /**
     * The safe facts in a Wikipedia plain-text extract (`exsectionformat=wiki`, so headings read `== Production ==`):
     * notes of one or two sentences from the making-of sections only. Text before the first heading (the lead, which
     * often sums up the plot) is skipped.
     */
    fun wikipediaFacts(extract: String): List<AlongExtra> {
        val heading = Regex("^(=+)\\s*(.*?)\\s*=+\\s*$")
        val path = ArrayList<String>() // headings from level 2 down
        val out = ArrayList<AlongExtra>()
        for (raw in extract.lines()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            val h = heading.find(line)
            if (h != null) {
                val level = h.groupValues[1].length.coerceAtLeast(2)
                while (path.size >= level - 1) path.removeAt(path.lastIndex)
                path.add(h.groupValues[2].lowercase())
                continue
            }
            if (path.isEmpty()) continue
            if (path.any { p -> UNSAFE_HEADINGS.any { it in p } }) continue
            if (path.none { p -> SAFE_HEADINGS.any { it in p } }) continue
            val kind = kindFor(path)
            out += paragraphNotes(line).map { AlongExtra(kind, it, WIKIPEDIA) }
        }
        return out.distinctBy { it.text }.take(MAX_PER_SOURCE * 2)
    }

    private fun kindFor(path: List<String>): String {
        val all = path.joinToString(" ")
        return when {
            listOf("music", "soundtrack", "score").any { it in all } -> MUSIC
            listOf("filming", "location", "photography", "shooting").any { it in all } -> PLACE
            "casting" in all -> CAST
            listOf("release", "box office", "marketing", "home media").any { it in all } -> TRIVIA
            else -> MAKING
        }
    }

    /** A paragraph's notes: safe sentences, joined in twos while that stays short, never starting mid-thought. */
    internal fun paragraphNotes(paragraph: String): List<String> {
        val notes = ArrayList<String>()
        var current = ""
        for (sentence in splitSentences(paragraph)) {
            if (looksSpoilery(sentence) || sentence.length > MAX_CHARS) {
                if (current.length >= MIN_CHARS) notes += current
                current = ""
                continue
            }
            current = when {
                current.isEmpty() -> if (startsMidThought(sentence)) "" else sentence
                current.length + 1 + sentence.length <= MAX_CHARS -> "$current $sentence"
                else -> {
                    if (current.length >= MIN_CHARS) notes += current
                    if (startsMidThought(sentence)) "" else sentence
                }
            }
        }
        if (current.length >= MIN_CHARS) notes += current
        return notes
    }

    private val DANGLING = listOf("however", "this ", "these ", "it ", "they ", "he ", "she ", "his ", "her ", "their ", "also", "instead")

    private fun startsMidThought(sentence: String): Boolean {
        val lower = sentence.lowercase()
        return DANGLING.any { lower.startsWith(it) }
    }

    internal fun splitSentences(text: String): List<String> =
        text.replace(Regex("\\s+"), " ")
            .split(Regex("(?<=[.!?])\\s+(?=[A-Z\"“‘(])"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    /**
     * IMDb's trivia page: the items before its Spoilers section, as plain text. Fails quietly (an empty list) when the
     * page is a block page or IMDb has changed its markup.
     */
    fun imdbTrivia(html: String): List<AlongExtra> {
        val cut = listOf(
            html.indexOf("sub-section-spoilers"),
            html.indexOf("id=\"spoilers\""),
            html.indexOf("may give away important plot points", ignoreCase = true),
        ).filter { it >= 0 }.minOrNull() ?: html.length
        val safe = html.substring(0, cut)
        val item = Regex("<div class=\"ipc-html-content-inner-div\"[^>]*>(.*?)</div>", RegexOption.DOT_MATCHES_ALL)
        return item.findAll(safe)
            .map { plainText(it.groupValues[1]) }
            .filter { it.length in MIN_CHARS..MAX_CHARS && !looksSpoilery(it) }
            .distinct()
            .take(MAX_PER_SOURCE)
            .map { AlongExtra(TRIVIA, it, IMDB) }
            .toList()
    }

    internal fun plainText(html: String): String =
        html.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<[^>]+>"), "")
            .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&#x27;", "'")
            .replace("&apos;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")
            .replace(Regex("&#(\\d+);")) { m -> m.groupValues[1].toIntOrNull()?.let { Char(it).toString() } ?: "" }
            .replace(Regex("\\s+"), " ")
            .trim()

    /** The tt-number in Wikidata's `wbgetclaims` answer for P345 (IMDb ID), if it has one. */
    fun imdbIdIn(wikidataJson: String): String? = Regex("\"value\"\\s*:\\s*\"(tt\\d{5,10})\"").find(wikidataJson)?.groupValues?.get(1)

    /**
     * Gives each fact a time: spread evenly from four minutes in to nine tenths of the way through, the sources taken
     * in turn (Wikipedia, IMDb, Wikipedia...), no two closer than [MIN_GAP_MS]. The same facts and running time always
     * give the same times, so the list never shuffles while the film plays.
     */
    fun placeExtras(facts: List<AlongExtra>, durationMs: Long): List<AlongNote> {
        if (durationMs <= 0L || facts.isEmpty()) return emptyList()
        val start = minOf(4 * 60_000L, durationMs / 10)
        val end = durationMs * 9 / 10
        val span = end - start
        if (span <= 0L) return emptyList()
        val room = (span / MIN_GAP_MS + 1).toInt().coerceAtLeast(1)
        val wiki = facts.filter { it.source == WIKIPEDIA }.take(MAX_PER_SOURCE)
        val imdb = facts.filter { it.source == IMDB }.take(MAX_PER_SOURCE)
        val interleaved = ArrayList<AlongExtra>()
        for (i in 0 until maxOf(wiki.size, imdb.size)) {
            wiki.getOrNull(i)?.let { interleaved += it }
            imdb.getOrNull(i)?.let { interleaved += it }
        }
        val chosen = interleaved.take(room)
        val step = if (chosen.size <= 1) 0L else span / (chosen.size - 1)
        return chosen.mapIndexed { i, fact ->
            AlongNote(atMs = start + step * i, kind = fact.kind, title = "", text = fact.text, source = fact.source)
        }
    }

    /** Only what the film has reached, oldest first. */
    fun revealedExtras(placed: List<AlongNote>, positionMs: Long): List<AlongNote> =
        placed.filter { it.atMs <= positionMs }

    /** The PC's notes and the phone's, in film order. */
    fun merged(pcNotes: List<AlongNote>, extras: List<AlongNote>): List<AlongNote> =
        (pcNotes + extras).sortedBy { it.atMs }
}

/** The quiet line under the status about the phone's own Wikipedia and IMDb facts; null when there is nothing to say. */
internal fun alongExtrasLine(extras: AlongExtras?, placed: Int, shown: Int): String? = when {
    extras == null -> null
    !extras.done -> "Looking it up on Wikipedia and IMDb…"
    extras.facts.isEmpty() -> null
    placed == 0 -> "${extras.facts.size} extras from ${alongExtrasSources(extras)}, waiting for the running time"
    else -> "Plus $shown of $placed extras from ${alongExtrasSources(extras)}"
}

private fun alongExtrasSources(extras: AlongExtras): String =
    extras.facts.map { it.source }.distinct().joinToString(" and ")
