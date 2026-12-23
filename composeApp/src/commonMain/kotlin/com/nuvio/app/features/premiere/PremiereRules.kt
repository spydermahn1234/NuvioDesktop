package com.nuvio.app.features.premiere
// FORK (Spyder): Nick's premiere (the pre-show and the hall in the fan-art look), not in UmbraProjects. See CLAUDE.md.

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nuvio.app.features.auditorium.AuditoriumRules
import com.nuvio.app.features.auditorium.AuditoriumSettingsRepository
import com.nuvio.app.features.preroll.PreshowSlot
import com.nuvio.app.features.preroll.preshowHasAnythingToShow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlin.time.Clock

/**
 * fork:premiere - which start is a premiere. A film's page has a second word beside Play: Premiere. Play goes straight to
 * the film; Premiere plays the pre-show, and the hall around it, first. Between the word and the player lie the sources, so
 * the wish is kept here until the film's player route asks for it.
 */
object Premiere {
    private class Ask(val id: String, val title: String, val atMs: Long)

    private var asked: Ask? = null
    private val launches = LinkedHashSet<String>()

    /** The film that plays as a premiere now; null when what plays last was started plainly. */
    var film: String? by mutableStateOf(null)
        private set

    /** Premiere was chosen on the page of [id]. */
    fun ask(id: String, title: String, nowMs: Long = Clock.System.now().toEpochMilliseconds()) {
        asked = Ask(id, title, nowMs)
    }

    /** Play was chosen: what was asked for before does not count any more. */
    fun forget() {
        asked = null
    }

    /** Asked once by each launch as it opens; the answer stays the same for that launch. */
    fun claims(launchKey: String, id: String, title: String, nowMs: Long = Clock.System.now().toEpochMilliseconds()): Boolean {
        if (launchKey in launches) return true
        val ask = asked
        asked = null
        val yes = ask != null && nowMs - ask.atMs in 0..KEEP_MS && (ask.id == id || ask.title.equals(title, ignoreCase = true))
        film = id.takeIf { yes }
        if (yes) {
            launches += launchKey
            while (launches.size > KEEP) launches.remove(launches.first())
        }
        return yes
    }

    fun isOne(launchKey: String): Boolean = launchKey in launches

    /** A page offers it for a film that is not half watched, when there is something to show before it. */
    fun offered(type: String, started: Boolean, hall: Boolean, preshow: Boolean): Boolean =
        AuditoriumRules.isFilm(type) && !started && (hall || preshow)

    /** The same, as things are set now. */
    fun offered(type: String, started: Boolean): Boolean =
        offered(type, started, hall = AuditoriumSettingsRepository.state.value.hall, preshow = preshowHasAnythingToShow())

    /** Long enough to look through the sources. */
    private const val KEEP_MS = 15 * 60_000L
    private const val KEEP = 8

    private val _opens = MutableSharedFlow<PremiereNext>(extraBufferCapacity = 2)

    /** After the film: a title chosen from What next. App.kt opens its page. */
    val opens: SharedFlow<PremiereNext> = _opens.asSharedFlow()

    fun open(type: String, id: String) {
        _opens.tryEmit(PremiereNext(type, id))
    }
}

data class PremiereNext(val type: String, val id: String)

/**
 * fork:premiere - where the evening is, for the hall around the pre-show: the running order's words, and whether what is
 * on the screen is drawn (the camera then goes nearer, so that it can be read; a video's window must stay where it is).
 */
object PremiereOrder {
    var parts: List<String> by mutableStateOf(emptyList())
        private set
    /** -1 until the first word is reached: an intro clip before it is not one of the words. */
    var at: Int by mutableIntStateOf(-1)
        private set
    var drawn: Boolean by mutableStateOf(false)

    fun begin(words: List<String>) {
        parts = words
        at = -1
        drawn = false
    }

    fun reach(slot: PreshowSlot) {
        val i = PremiereRules.wordOf(slot)?.let(parts::indexOf) ?: return
        if (i > at) at = i
    }

    fun end() {
        parts = emptyList()
        drawn = false
    }
}

/** fork:premiere - the pure rules of the cards. */
object PremiereRules {
    // ---- the running order ----

    fun wordOf(slot: PreshowSlot): String? = when (slot) {
        PreshowSlot.Trailers -> "Trailers"
        PreshowSlot.Trivia -> "Trivia"
        PreshowSlot.RatingCard -> "Rating"
        PreshowSlot.FeaturePresentation -> FILM
        else -> null
    }

    /** The running order's words: what will be shown, in the order it is set, and the film last. */
    fun words(order: List<PreshowSlot>, clips: Set<PreshowSlot>, trailers: Boolean, trivia: Boolean): List<String> {
        val shown = order.filter { slot ->
            when (slot) {
                PreshowSlot.Trailers -> trailers
                PreshowSlot.Trivia -> trivia
                else -> slot in clips
            }
        }.mapNotNull(::wordOf).filter { it != FILM }.distinct()
        return if (shown.isEmpty()) emptyList() else shown + FILM
    }

    const val FILM = "Film"

    // ---- a fact and its number ----

    /** The one number a fact is about, to be counted up: `before` and `after` are what stands against it. */
    data class Figure(val value: Double, val decimals: Int, val grouped: Boolean, val before: String, val after: String) {
        fun at(q: Float): String {
            val from = if (isYear) value - 40 else 0.0
            val v = from + (value - from) * q.coerceIn(0f, 1f)
            return before + number(v) + after
        }

        val isYear: Boolean get() = decimals == 0 && !grouped && before.isEmpty() && after.isEmpty() && value in 1850.0..2100.0

        private fun number(v: Double): String {
            var scale = 1L
            repeat(decimals) { scale *= 10 }
            val all = kotlin.math.round(v * scale).toLong()
            val whole = (all / scale).toString()
            val told = if (grouped) whole.reversed().chunked(3).joinToString(",").reversed() else whole
            return if (decimals == 0) told else told + "." + (all % scale).toString().padStart(decimals, '0')
        }
    }

    private val FIGURE = Regex("""([$£€]?)(\d{1,3}(?:,\d{3})+|\d+)(?:\.(\d{1,2}))?(%| million| billion)?(?![\d,.]*\d)(?!st\b|nd\b|rd\b|th\b|s\b|-)""")

    /** The number of [text] worth drawing large: money, a share or a count first, a year last; null when there is none. */
    fun figure(text: String): Figure? {
        val found = FIGURE.findAll(text).mapNotNull { m ->
            val i = m.range.first
            if (i > 0 && (text[i - 1].isLetterOrDigit() || text[i - 1] == '-' || text[i - 1] == '.')) return@mapNotNull null
            val whole = m.groupValues[2]
            val part = m.groupValues[3]
            val value = (whole.replace(",", "") + if (part.isEmpty()) "" else ".$part").toDoubleOrNull() ?: return@mapNotNull null
            val tail = when (m.groupValues[4].trim()) { "%" -> "%"; "million" -> "m"; "billion" -> "bn"; else -> "" }
            Figure(value, part.length, ',' in whole, m.groupValues[1], tail)
        }.filter { it.at(1f).length <= 7 && it.value >= 2 }.toList()
        return found.firstOrNull { it.before.isNotEmpty() || it.after.isNotEmpty() }
            ?: found.filterNot { it.isYear }.maxByOrNull { it.value }
            ?: found.firstOrNull()
    }

    // ---- the rating card ----

    /** "Contains strong violence, language and threat" as its reasons: "Strong violence", "Language", "Threat". */
    fun reasons(advisory: String?): List<String> {
        val body = advisory?.trim()?.trimEnd('.') ?: return emptyList()
        val bare = listOf("contains ", "for ").firstOrNull { body.startsWith(it, ignoreCase = true) }?.let { body.drop(it.length) } ?: body
        return bare.split(Regex(""",\s*(?:and\s+)?|\s+and\s+|\s*;\s*""")).map { it.trim() }.filter { it.isNotEmpty() }
            .map { it.lowercase().replaceFirstChar { c -> c.uppercase() } }.distinct().take(6)
    }

    /** [words] in lines of about the same length, none longer than [most] letters if it can be helped. */
    fun lines(words: List<String>, most: Int): List<List<String>> {
        val out = mutableListOf<MutableList<String>>()
        var used = 0
        for (w in words) {
            if (out.isEmpty() || used + w.length + 3 > most) {
                out += mutableListOf(w)
                used = w.length
            } else {
                out.last() += w
                used += w.length + 3
            }
        }
        return out
    }

    // ---- sizes ----

    /** A title as the feature card sets it: on one line, or on the two whose lengths are nearest to each other. */
    fun titleLines(title: String): List<String> {
        val words = title.trim().split(Regex("""\s+"""))
        if (title.length <= 14 || words.size < 2) return listOf(words.joinToString(" "))
        return (1 until words.size)
            .map { words.take(it).joinToString(" ") to words.drop(it).joinToString(" ") }
            .minBy { (a, b) -> maxOf(a.length, b.length) }.toList()
    }

    /** The size of a fact by itself, by its length. */
    fun factSize(length: Int, withNumber: Boolean): Int = when {
        withNumber -> if (length <= 90) 72 else if (length <= 150) 62 else 54
        length <= 70 -> 112
        length <= 130 -> 92
        length <= 200 -> 78
        else -> 64
    }

    fun answerSize(longest: Int): Int = when {
        longest <= 26 -> 92
        longest <= 40 -> 74
        else -> 56
    }

    // ---- the intermission ----

    /** What is left as "9" and "41". */
    fun clock(remainingMs: Long): Pair<String, String> {
        val s = ((remainingMs.coerceAtLeast(0L) + 999L) / 1000L).toInt()
        return (s / 60).toString() to (s % 60).toString().padStart(2, '0')
    }

    // ---- the letters ----

    /**
     * Where the camera goes through a title: the middle of the largest page-shaped piece of ink, and how wide it is. [ink]
     * says whether a pixel is inside a letter.
     */
    data class Ink(val x: Float, val y: Float, val reach: Float)

    fun deepest(width: Int, height: Int, step: Int = 3, ink: (Int, Int) -> Boolean): Ink {
        /** A frame of half this width around (x, y), of the page's shape, has nothing but ink on it. */
        fun fits(x: Int, y: Int, half: Int): Boolean {
            val up = half * 9 / 16
            if (x - half < 0 || x + half >= width || y - up < 0 || y + up >= height) return false
            for (k in -4..4) {
                val dx = half * k / 4
                val dy = up * k / 4
                if (!ink(x + dx, y - up) || !ink(x + dx, y + up) || !ink(x - half, y + dy) || !ink(x + half, y + dy)) return false
            }
            return true
        }
        var best = Ink(width / 2f, height / 2f, 12f)
        var most = 0f
        for (y in 0 until height step step) for (x in 0 until width step step) {
            if (!ink(x, y)) continue
            var half = 1
            while (fits(x, y, half + 1)) half++
            // Of two alike, the one nearer to the middle of the title.
            val worth = half - kotlin.math.abs(x - width / 2f) / width * 2f
            if (worth > most) {
                most = worth
                best = Ink(x.toFloat(), y.toFloat(), maxOf(4f, half * 2f))
            }
        }
        return best
    }
}
