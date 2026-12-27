// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import co.touchlab.kermit.Logger
import com.nuvio.app.features.discover.DiscoverAiClient
import com.nuvio.app.features.discover.DiscoverAiPromptText
import com.nuvio.app.features.discover.DiscoverAiSettingsRepository
import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.library.CreditsStorage
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/*
 * fork:word-acts - words that do what they say (Nick, Dec 27 2026). The person's own AI reads the words of a song once and
 * says which few lines are about falling, burning, whispering and so on; the answer is kept. With no AI, or until it has
 * answered, only the plainest words count. FanartDirector decides how many of them there may be.
 */
internal object WordActRules {
    val ACTS = listOf(Act.Fall, Act.Rise, Act.Burn, Act.Whisper, Act.Turn, Act.Shake)
    private const val MOST_LINES = 140

    const val SYSTEM =
        "You direct how the words of a song move on a screen. You are given its lines, numbered. Pick the few lines whose words plainly say " +
            "or picture one of the movements you may use, and leave all other lines out. Reply with one JSON object and nothing else."

    fun prompt(title: String, artist: String, lines: List<String>): String = buildString {
        append("Song: ").append(title).append("\nArtist: ").append(artist).append("\n\nMovements:\n")
        append("fall: something drops, falls, rains or sinks\nrise: something climbs, flies, floats or lifts\nburn: fire, heat, ash, something is destroyed\n")
        append("whisper: a whisper, silence, a secret, sleep\nturn: spinning, dancing round, a wheel, time going round\nshake: shaking, thunder, fear, a crash\n\n")
        append("At most ").append((lines.size / 6).coerceIn(1, 12)).append(" lines, spread over the song, and not two next to one another. Fewer is better than a weak one.\n")
        append("Return {\"acts\": [{\"line\": 3, \"act\": \"burn\"}]}\n\nLines:\n")
        lines.take(MOST_LINES).forEachIndexed { i, l -> append(i + 1).append(". ").append(l.replace('\n', ' ').take(160)).append('\n') }
    }

    private val PAIR = Regex("""\{[^{}]*\}""")
    private val LINE = Regex(""""line"\s*:\s*"?(\d+)""")
    private val ACT = Regex(""""act"\s*:\s*"([a-zA-Z]+)"""")

    /** Line (from 0) to movement; null when the reply has no such list at all. */
    fun parse(reply: String, count: Int): Map<Int, Act>? {
        if ("\"acts\"" !in reply) return null
        return PAIR.findAll(reply.substringAfter("\"acts\"")).mapNotNull { m ->
            val line = LINE.find(m.value)?.groupValues?.get(1)?.toIntOrNull()?.minus(1)?.takeIf { it in 0 until count } ?: return@mapNotNull null
            named(ACT.find(m.value)?.groupValues?.get(1))?.let { line to it }
        }.toMap()
    }

    private fun named(name: String?): Act? = ACTS.firstOrNull { it.name.equals(name, ignoreCase = true) }

    /** Never empty: a song whose words do nothing has been asked about too. */
    fun encode(acts: Map<Int, Act>): String = if (acts.isEmpty()) "none" else acts.entries.sortedBy { it.key }.joinToString(",") { "${it.key}:${it.value.name}" }

    fun decode(kept: String): Map<Int, Act> = kept.split(',').mapNotNull { p ->
        val line = p.substringBefore(':').toIntOrNull() ?: return@mapNotNull null
        named(p.substringAfter(':', ""))?.let { line to it }
    }.toMap()

    private val PLAIN = listOf(
        Act.Fall to setOf("fall", "falls", "falling", "rain", "rains", "raining", "drowning", "sinking"),
        Act.Rise to setOf("rise", "rises", "rising", "fly", "flying", "climbing", "floating"),
        Act.Burn to setOf("burn", "burns", "burning", "fire", "flames", "ashes"),
        Act.Whisper to setOf("whisper", "whispers", "whispering", "silence", "hush"),
        Act.Turn to setOf("spin", "spins", "spinning", "turning", "twirl"),
        Act.Shake to setOf("shake", "shakes", "shaking", "thunder", "trembling", "earthquake"),
    )

    fun plain(lines: List<String>): Map<Int, Act> = lines.withIndex().mapNotNull { (i, l) ->
        val words = l.lowercase().split(Regex("[^a-z]+")).toSet()
        PLAIN.firstOrNull { (_, any) -> any.any { it in words } }?.let { i to it.first }
    }.toMap()

    /** The words are part of it: other words of the same song have other numbers. */
    fun key(title: String, artist: String, lines: List<String>): String {
        fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
        return "acts1|${norm(artist)}|${norm(title)}|${lines.joinToString("\n").hashCode()}"
    }
}

internal object StageWordActs {
    private val log = Logger.withTag("StageShow")
    private val lock = Mutex()
    /** Asked in this session without an answer: not again until Nuvio starts again. */
    private val failed = HashSet<String>()

    fun peek(title: String, artist: String, lines: List<String>): Map<Int, Act> =
        CreditsStorage.get(WordActRules.key(title, artist, lines))?.let(WordActRules::decode) ?: WordActRules.plain(lines)

    suspend fun load(title: String, artist: String, lines: List<String>): Map<Int, Act> = lock.withLock {
        val key = WordActRules.key(title, artist, lines)
        val settings = DiscoverAiSettingsRepository.snapshot()
        if (lines.size < 4 || CreditsStorage.get(key) != null || key in failed || !settings.isConfigured) return@withLock peek(title, artist, lines)
        val acts = DiscoverAiClient.complete(settings, DiscoverAiPromptText(WordActRules.SYSTEM, WordActRules.prompt(title, artist, lines)))
            .onFailure { log.w { "Nobody said how the words of $title move: $it" } }.getOrNull()?.let { WordActRules.parse(it, lines.size) }
        if (acts == null) {
            failed += key
            return@withLock WordActRules.plain(lines)
        }
        log.i { "$title: ${acts.size} lines do what they say" }
        CreditsStorage.put(key, WordActRules.encode(acts))
        acts
    }
}
