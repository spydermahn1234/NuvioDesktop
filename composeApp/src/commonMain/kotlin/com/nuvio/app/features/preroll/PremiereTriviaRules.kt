// FORK (Spyder): Nick's premiere, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll

/**
 * fork:premiere-trivia - which of a pack's facts and questions one Premiere shows, and what they are called on this PC.
 * All of it is pure. One answer of the model lasts for several evenings: what was not shown yet comes first, then what was
 * shown longest ago, and nothing here ever asks for more.
 */
internal object PremiereTriviaRules {
    const val FACTS = 2
    const val QUESTIONS = 2

    /** How many of the last answers say how hard the next questions are. */
    const val OUTCOMES_KEPT = 6

    /** The least time a question stays hidden, and its answer stays in sight, when nobody touches anything. */
    const val HIDDEN_MS = 10_000L
    const val REVEALED_MS = 6_000L

    /** A question with options is thought about for longer; a key starts this again. */
    const val CHOICE_MS = 20_000L

    enum class Level { Easy, Hard, Mixed }

    /** Letters and digits only, in lower case: the same words are the same item, however they were set. */
    fun plain(text: String): String = buildString {
        for (c in text) if (c.isLetterOrDigit()) append(c.lowercaseChar()) else if (isNotEmpty() && last() != ' ') append(' ')
    }.trim()

    /** A name made from the words themselves (FNV-1a), so that it is the same after every start. Never one that the model sent. */
    private fun idOf(kind: String, text: String): String {
        var hash = -0x340d631b7bdddcdbL
        for (c in "$kind|${plain(text)}") {
            hash = hash xor c.code.toLong()
            hash *= 0x100000001b3L
        }
        return hash.toULong().toString(16)
    }

    fun id(fact: TriviaSlide): String = idOf("fact", fact.text)
    fun id(question: TriviaQuestion): String = idOf("question", question.question)

    /** Which pack this is: another answer about the same film has its own list of what was shown. */
    fun revision(pack: TriviaPack): String =
        idOf("pack", (pack.slides.map(::id) + pack.questions.map(::id)).sorted().joinToString(" "))

    /** What the last [outcomes] ask for: harder after right answers, easier after misses, both when they say nothing. */
    fun level(outcomes: List<Boolean>): Level {
        val last = outcomes.takeLast(3)
        val right = last.count { it }
        return when {
            last.size < 2 || right * 2 == last.size -> Level.Mixed
            right * 2 > last.size -> Level.Hard
            else -> Level.Easy
        }
    }

    /** One evening's part of [pack]. [shown]: when each item was last on the screen, by its id. */
    fun choose(pack: TriviaPack, shown: Map<String, Long>, outcomes: List<Boolean>, facts: Int = FACTS, questions: Int = QUESTIONS): TriviaPack {
        val told = pack.slides.filter { it.text != TriviaWikipedia.ATTRIBUTION } // Said beside the cards instead.
        val chosen = pick(told, facts, shown, ::id, { it.topic }, null) { _, _ -> 0 }
        val level = level(outcomes)
        val asked = pick(pack.questions.filter { it.canBeAsked }, questions, shown, ::id, { it.topic }, chosen.lastOrNull()?.topic) { question, place ->
            val wanted = when (level) {
                Level.Easy -> "easy"
                Level.Hard -> "hard"
                Level.Mixed -> if (place % 2 == 0) "easy" else "hard"
            }
            if (question.difficulty == null || question.difficulty == wanted) 0 else 1
        }
        return pack.copy(slides = chosen, questions = asked)
    }

    /** Unseen first, then the one shown longest ago; among those what [miss] likes best, and not the topic of the one before. */
    private fun <T> pick(
        from: List<T>, most: Int, shown: Map<String, Long>, id: (T) -> String, topic: (T) -> String?, before: String?, miss: (T, Int) -> Int,
    ): List<T> {
        val left = from.toMutableList()
        val out = mutableListOf<T>()
        var last = before
        while (left.isNotEmpty() && out.size < most) {
            val next = left.minWith(
                compareBy<T> { shown[id(it)] ?: Long.MIN_VALUE }.thenBy { miss(it, out.size) }.thenBy { if (topic(it) != null && topic(it) == last) 1 else 0 },
            )
            left -= next
            out += next
            last = topic(next)
        }
        return out
    }
}
