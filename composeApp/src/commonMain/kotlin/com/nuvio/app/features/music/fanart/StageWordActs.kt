// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import co.touchlab.kermit.Logger
import com.nuvio.app.features.discover.DiscoverAiClient
import com.nuvio.app.features.discover.DiscoverAiPromptText
import com.nuvio.app.features.discover.DiscoverAiSettingsRepository
import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.genius.GeniusLines
import com.nuvio.app.features.music.genius.GeniusNotes
import com.nuvio.app.features.music.library.CreditsStorage
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/*
 * fork:word-acts - words that do what they say (Nick, Dec 27 2026). The person's own AI reads the words of a song once and
 * says which few lines are about falling, burning, whispering and so on; the answer is kept. With no AI, or until it has
 * answered, only the plainest words count. FanartDirector decides how many of them there may be.
 */
/** What the words of a song say about its show: [acts], line (from 0) to movement, the lines of a [second] voice, and the [signs] for a word of a line. */
internal data class SongDirections(val acts: Map<Int, Act> = emptyMap(), val second: Set<Int> = emptySet(), val signs: Map<Int, Pair<String, Sign>> = emptyMap(), /** fork:song-idea */ val idea: SongIdea? = null)

internal object WordActRules {
    val ACTS = listOf(
        Act.Fall, Act.Rise, Act.Burn, Act.Whisper, Act.Turn, Act.Shake, Act.Heart, Act.Forever, Act.Rainbow, Act.Spiral,
        Act.Wave, Act.Blow, Act.Break, Act.Grow, Act.Echo, Act.Swing, Act.Jump, Act.Blink, Act.Run,
        Act.Wet, Act.Freeze, Act.Night, Act.Old, Act.Stop, Act.Mirror, Act.Count,
    )
    private const val MOST_LINES = 140

    const val SYSTEM =
        "You direct how the words of a song move on a screen. You are given its lines, numbered. Pick the few lines whose words plainly say " +
            "or picture one of the movements you may use, and leave all other lines out. You also pick words that call for a small picture. " +
            "You also say which lines belong to a second voice, if the song has one. Reply with one JSON object and nothing else."

    /** [means], line (from 0) to what it means (fork:pop-ups, from Genius): a line can say one thing and mean another. */
    fun prompt(title: String, artist: String, lines: List<String>, means: Map<Int, String> = emptyMap()): String = buildString {
        append("Song: ").append(title).append("\nArtist: ").append(artist).append("\n\nMovements:\n")
        append("fall: something drops, falls or sinks\nrise: something climbs, flies, floats or lifts\nburn: fire, heat, ash, something is destroyed\n")
        append("whisper: a whisper, silence, a secret, sleep\nturn: spinning, dancing round, a wheel, time going round\nshake: shaking, thunder, fear, a crash\n")
        append("heart: the line is a declaration of love; its letters form a heart\nforever: always, eternity, never ending; its letters form an infinity sign\nrainbow: a bridge, an arch, over the sky\nspiral: dizzy, drunk, going mad, down the drain\n")
        append("wave: the sea, floating on water, swaying\nblow: wind, being blown or carried away, letting go\nbreak: something breaks, shatters or is torn\ngrow: getting bigger or louder, shouting, pride\n")
        append("echo: an echo, calling out, loneliness, again and again\nswing: hanging, rocking, a swing, a pendulum\njump: jumping, bouncing, joy, a party\nblink: neon, city lights, electricity, a flicker\nrun: running, speed, a chase, escape\n")
        append("wet: rain, tears, sweat, being soaked\nfreeze: cold, ice, snow, winter, a cold person\nnight: darkness, the lights go out, being blind or lost\nold: a memory, the past, childhood, a photograph\nstop: only where the line says stop, halt, pause or wait\n")
        append("mirror: two people face to face, you and me, a mirror, a reflection\ncount: only where the line counts out loud: one, two, three\n\n")
        append("At most ").append((lines.size / 4).coerceIn(1, 18)).append(" lines, spread over the song, and not two next to one another. Use many different movements, and the same one twice only for a line that comes back. Fewer is better than a weak one.\n")
        append("\nSmall pictures: ").append(Sign.entries.joinToString(", ") { it.name.lowercase() }).append(".\n")
        append("Plain words such as love or moon already have theirs. Add up to ").append((lines.size / 5).coerceIn(1, 16)).append(" more, where a word of a line means or pictures one of these without naming it, and copy that word exactly as it stands in the line.\n")
        append("\nIdea: one picture for the whole song, which comes back larger in every chorus. ")
        SongIdea.entries.forEach { append(it.name.lowercase()).append(": ").append(it.about).append("; ") }
        append("or none. Choose one only where the song as a whole is about it or keeps coming back to it, in its words or as its picture for something else; most songs have none.\n")
        append("\nSecond voice: only for a duet, a featured guest, or a song in which two people speak to one another; that can also be one singer who argues with himself in two voices. ")
        append("Then give the number of every line of the second one. For any other song, and when you are not sure, give an empty list.\n")
        if (means.isNotEmpty()) {
            append("\nWhat people say some lines mean. Trust it over the bare words: it tells who speaks, and whether a line is a threat, a joke or meant as it stands.\n")
            means.entries.sortedBy { it.key }.take(24).forEach { (i, m) -> append(i + 1).append(": ").append(m.replace('\n', ' ').take(220)).append('\n') }
            append('\n')
        }
        append("Return {\"acts\": [{\"line\": 3, \"act\": \"burn\"}], \"signs\": [{\"line\": 7, \"word\": \"empire\", \"sign\": \"crown\"}], \"second\": [5, 6], \"idea\": \"none\"}\n\nLines:\n")
        lines.take(MOST_LINES).forEachIndexed { i, l -> append(i + 1).append(". ").append(l.replace('\n', ' ').take(160)).append('\n') }
    }

    private val PAIR = Regex("""\{[^{}]*\}""")
    private val LINE = Regex(""""line"\s*:\s*"?(\d+)""")
    private val ACT = Regex(""""act"\s*:\s*"([a-zA-Z]+)"""")

    /** Line (from 0) to movement; null when the reply has no such list at all. */
    fun parse(reply: String, count: Int): SongDirections? {
        if ("\"acts\"" !in reply) return null
        val second = SECOND.find(reply)?.groupValues?.get(1).orEmpty().split(',').mapNotNull { it.trim(' ', '"', '\n', '\r', '\t').toIntOrNull()?.minus(1) }.filter { it in 0 until count }.toSet()
        // Nearly every line is no second voice.
        return SongDirections(moves(reply, count), second.takeIf { it.size in 1..count * 3 / 4 }.orEmpty(), signs(reply, count), SongIdea.named(IDEA.find(reply)?.groupValues?.get(1)))
    }

    private val SECOND = Regex(""""second"\s*:\s*\[([^\]]*)]""")

    private val IDEA = Regex(""""idea"\s*:\s*"([a-zA-Z]+)"""")

    private val WORD = Regex(""""word"\s*:\s*"([^"/,:]{1,24})"""")
    private val SIGN = Regex(""""sign"\s*:\s*"([a-zA-Z _]+)"""")

    private fun signs(reply: String, count: Int): Map<Int, Pair<String, Sign>> = PAIR.findAll(reply).mapNotNull { m ->
        val line = LINE.find(m.value)?.groupValues?.get(1)?.toIntOrNull()?.minus(1)?.takeIf { it in 0 until count } ?: return@mapNotNull null
        val word = WORD.find(m.value)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        Sign.named(SIGN.find(m.value)?.groupValues?.get(1))?.let { line to (word to it) }
    }.toMap()

    private fun moves(reply: String, count: Int): Map<Int, Act> {
        return PAIR.findAll(reply.substringAfter("\"acts\"")).mapNotNull { m ->
            val line = LINE.find(m.value)?.groupValues?.get(1)?.toIntOrNull()?.minus(1)?.takeIf { it in 0 until count } ?: return@mapNotNull null
            named(ACT.find(m.value)?.groupValues?.get(1))?.let { line to it }
        }.toMap()
    }

    private fun named(name: String?): Act? = ACTS.firstOrNull { it.name.equals(name, ignoreCase = true) }

    /** Never empty: a song whose words do nothing has been asked about too. */
    fun encode(d: SongDirections): String = (if (d.acts.isEmpty()) "none" else d.acts.entries.sortedBy { it.key }.joinToString(",") { "${it.key}:${it.value.name}" }) + "/" + d.second.sorted().joinToString(",") +
        (if (d.signs.isEmpty() && d.idea == null) "" else "/" + d.signs.entries.sortedBy { it.key }.joinToString(",") { "${it.key}:${it.value.first}:${it.value.second.name}" }) + if (d.idea == null) "" else "/" + d.idea.name

    fun decode(kept: String): SongDirections = kept.split('/').let { p ->
        SongDirections(decodeActs(p[0]), p.getOrElse(1) { "" }.split(',').mapNotNull { it.toIntOrNull() }.toSet(), p.getOrElse(2) { "" }.split(',').mapNotNull { s ->
            val (line, word, sign) = s.split(':').takeIf { it.size == 3 } ?: return@mapNotNull null
            Sign.named(sign)?.let { (line.toIntOrNull() ?: return@mapNotNull null) to (word to it) }
        }.toMap(), SongIdea.named(p.getOrNull(3)))
    }

    private fun decodeActs(kept: String): Map<Int, Act> = kept.split(',').mapNotNull { p ->
        val line = p.substringBefore(':').toIntOrNull() ?: return@mapNotNull null
        named(p.substringAfter(':', ""))?.let { line to it }
    }.toMap()

    private val PLAIN = listOf(
        Act.Stop to setOf("stop", "halt", "pause"),
        Act.Wet to setOf("rain", "rains", "raining", "rainy", "tears", "crying", "soaked"),
        Act.Freeze to setOf("cold", "ice", "icy", "freeze", "freezing", "frozen", "snow", "winter"),
        Act.Night to setOf("dark", "darkness", "blind", "blackout"),
        Act.Old to setOf("remember", "yesterday", "memories", "memory", "childhood", "nostalgia"),
        Act.Fall to setOf("fall", "falls", "falling", "drowning", "sinking"),
        Act.Rise to setOf("rise", "rises", "rising", "fly", "flying", "climbing", "floating"),
        Act.Burn to setOf("burn", "burns", "burning", "fire", "flames", "ashes"),
        Act.Whisper to setOf("whisper", "whispers", "whispering", "silence", "hush"),
        Act.Turn to setOf("spin", "spins", "spinning", "turning", "twirl"),
        Act.Shake to setOf("shake", "shakes", "shaking", "thunder", "trembling", "earthquake"),
        Act.Break to setOf("break", "breaks", "breaking", "broke", "broken", "shatter", "shattered", "torn", "pieces"),
        Act.Forever to setOf("forever", "eternity", "eternal", "infinity", "infinite", "endless", "always"),
        Act.Spiral to setOf("dizzy", "spiral", "drain", "crazy", "insane", "whirlpool", "hypnotized"),
        Act.Rainbow to setOf("rainbow", "rainbows", "bridge", "horizon"),
        Act.Wave to setOf("wave", "waves", "ocean", "sea", "swim", "swimming", "river", "tide"),
        Act.Blow to setOf("wind", "winds", "blow", "blows", "blowing", "breeze", "hurricane", "dust"),
        Act.Run to setOf("run", "runs", "running", "chase", "chasing", "race", "racing", "faster", "speed"),
        Act.Jump to setOf("jump", "jumping", "bounce", "bouncing", "party", "hop"),
        Act.Swing to setOf("swing", "swinging", "sway", "swaying", "hang", "hanging", "pendulum"),
        Act.Blink to setOf("neon", "electric", "lights", "flicker", "flashing", "blinking"),
        Act.Echo to setOf("echo", "echoes", "echoing", "calling"),
        Act.Grow to setOf("grow", "grows", "growing", "bigger", "louder", "loud", "scream", "screaming", "shout"),
        Act.Heart to setOf("love", "loved", "heart"),
    )

    private val TWO = Regex("""\b(you and me|me and you|you and i|both of us|two of us|mirror|reflection)\b""")

    fun plain(lines: List<String>): Map<Int, Act> = lines.withIndex().mapNotNull { (i, l) ->
        val words = l.lowercase().split(Regex("[^a-z]+")).toSet()
        if (NumberRules.counts(l.split(' ').filter { it.isNotBlank() })) return@mapNotNull i to Act.Count
        if (TWO.containsMatchIn(l.lowercase())) return@mapNotNull i to Act.Mirror
        PLAIN.firstOrNull { (_, any) -> any.any { it in words } }?.let { i to it.first }
    }.toMap()

    /** The words are part of it: other words of the same song have other numbers. */
    fun key(title: String, artist: String, lines: List<String>, explained: Boolean = false): String {
        fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
        return "acts5|${norm(artist)}|${norm(title)}|${lines.joinToString("\n").hashCode()}" + if (explained) "|explained" else ""
    }
}

internal object StageWordActs {
    private val log = Logger.withTag("StageShow")
    private val lock = Mutex()
    /** Asked in this session without an answer: not again until Nuvio starts again. */
    private val failed = HashSet<String>()

    fun peek(title: String, artist: String, lines: List<String>): SongDirections =
        (CreditsStorage.get(WordActRules.key(title, artist, lines, explained = true)) ?: CreditsStorage.get(WordActRules.key(title, artist, lines)))?.let(WordActRules::decode) ?: SongDirections(WordActRules.plain(lines), idea = SongIdea.plain(lines))

    suspend fun load(title: String, artist: String, lines: List<String>): SongDirections = lock.withLock {
        val settings = DiscoverAiSettingsRepository.snapshot()
        // fork:pop-ups - where Genius explains the song, the AI reads that first. Without its key this is no question at all.
        val means = if (lines.size < 4 || !settings.isConfigured) emptyMap() else GeniusNotes.load(title, artist)?.let { GeniusLines.explained(it, lines) }.orEmpty().associate { it.first to it.second.text }
        val key = WordActRules.key(title, artist, lines, explained = means.isNotEmpty())
        if (lines.size < 4 || CreditsStorage.get(key) != null || key in failed || !settings.isConfigured) return@withLock peek(title, artist, lines)
        val acts = DiscoverAiClient.complete(settings, DiscoverAiPromptText(WordActRules.SYSTEM, WordActRules.prompt(title, artist, lines, means)))
            .onFailure { log.w { "Nobody said how the words of $title move: $it" } }.getOrNull()?.let { WordActRules.parse(it, lines.size) }
        if (acts == null) {
            failed += key
            return@withLock peek(title, artist, lines)
        }
        log.i { "$title: ${acts.acts.size} lines do what they say, ${acts.second.size} of a second voice, idea ${acts.idea?.name?.lowercase() ?: "none"}" + if (means.isEmpty()) "" else ", with ${means.size} explained lines" }
        CreditsStorage.put(key, WordActRules.encode(acts))
        acts
    }
}

/** What the words of a song say about its show: the plain words at once, the AI's answer when it comes. */
@Composable
internal fun rememberDirections(title: String, artist: String, sung: List<String>): State<SongDirections> =
    produceState(remember(title, artist, sung) { StageWordActs.peek(title, artist, sung) }, title, artist, sung) {
        value = StageWordActs.peek(title, artist, sung)
        value = StageWordActs.load(title, artist, sung)
    }
