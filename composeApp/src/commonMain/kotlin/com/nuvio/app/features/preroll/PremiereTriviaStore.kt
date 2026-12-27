// FORK (Spyder): Nick's premiere, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll

import co.touchlab.kermit.Logger
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Every field has a default, so that an older file is read and not thrown away as broken. */
@Serializable
internal data class PremiereTriviaFile(
    val version: Int = VERSION,
    val packs: Map<String, PremierePackEntry> = emptyMap(),
    /** When each item was last on the screen, by the show's key ([PremiereTriviaStore.showKey]) and the item's id. */
    val shown: Map<String, Map<String, Long>> = emptyMap(),
    /** The last answers to the quiz, right or wrong, by profile. */
    val outcomes: Map<Int, List<Boolean>> = emptyMap(),
) {
    companion object {
        const val VERSION = 1
    }
}

@Serializable
internal data class PremierePackEntry(val pack: TriviaPack = TriviaPack(), val builtAtMs: Long = 0L)

/**
 * fork:premiere-trivia - the packs of Premieres, what was shown of them and how the quiz went: on this PC only, and each
 * profile for itself. Apart from [TriviaCache], whose packs of other services stay as they are.
 */
internal class PremiereTriviaStore(private val load: () -> String?, private val save: (String?) -> Unit) {
    private val log = Logger.withTag("Trivia")
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val lock = Any()
    private var held: PremiereTriviaFile? = null

    private fun now(): PremiereTriviaFile = held ?: (
        runCatching { load()?.let { json.decodeFromString<PremiereTriviaFile>(it) }?.takeIf { it.version == PremiereTriviaFile.VERSION } }
            .onFailure { log.w { "the Premiere trivia on this PC cannot be read (${it::class.simpleName}); starting empty" } }
            .getOrNull() ?: PremiereTriviaFile()
        ).also { held = it }

    private fun change(block: (PremiereTriviaFile) -> PremiereTriviaFile) = synchronized(lock) {
        val next = block(now())
        if (next == held) return@synchronized
        held = next
        runCatching { save(json.encodeToString(PremiereTriviaFile.serializer(), next)) }
            .onFailure { log.w { "the Premiere trivia could not be kept (${it::class.simpleName})" } }
    }

    fun pack(key: String): TriviaPack? = synchronized(lock) { now().packs[key]?.pack?.takeUnless { it.isEmpty } }

    /** The newest pack whose key starts with [start]: for when the film's details cannot be had to make the whole key. */
    fun newest(start: String): TriviaPack? = synchronized(lock) {
        now().packs.filterKeys { it.startsWith(start) }.values.filterNot { it.pack.isEmpty }.maxByOrNull { it.builtAtMs }?.pack
    }

    fun put(key: String, pack: TriviaPack, atMs: Long) = change { file ->
        file.copy(packs = (file.packs + (key to PremierePackEntry(pack, atMs))).newest(MOST) { it.builtAtMs })
    }

    fun remove(key: String) = change { it.copy(packs = it.packs - key) }

    fun shown(showKey: String): Map<String, Long> = synchronized(lock) { now().shown[showKey].orEmpty() }

    fun markShown(showKey: String, item: String, atMs: Long) = change { file ->
        file.copy(shown = (file.shown + (showKey to file.shown[showKey].orEmpty() + (item to atMs))).newest(MOST * 2) { of -> of.values.maxOrNull() ?: 0L })
    }

    fun outcomes(profile: Int): List<Boolean> = synchronized(lock) { now().outcomes[profile].orEmpty() }

    fun answered(profile: Int, right: Boolean) = change { file ->
        file.copy(outcomes = file.outcomes + (profile to (file.outcomes[profile].orEmpty() + right).takeLast(PremiereTriviaRules.OUTCOMES_KEPT)))
    }

    private fun <T> Map<String, T>.newest(most: Int, atMs: (T) -> Long): Map<String, T> =
        if (size <= most) this else entries.sortedByDescending { atMs(it.value) }.take(most).associate { it.key to it.value }

    companion object {
        private const val MOST = 150

        /** All of a film's packs of one profile and language start with this. */
        fun filmKey(profile: Int, filmId: String, language: String): String = "premiere|v$PREMIERE_TRIVIA_VERSION|$profile|$filmId|$language|"

        /**
         * The film as it was asked for. By its name and year alone: the cast, the awards and the synopsis come in several versions
         * (an add-on's, TMDB's), and each would have cost a request of its own. All packs are for before the film.
         */
        fun packKey(profile: Int, filmId: String, language: String, source: TriviaSource): String {
            val film = PremiereTriviaRules.plain(source.title) + "|" + source.year.orEmpty()
            return filmKey(profile, filmId, language) + film.hashCode().toUInt().toString(16) + "|before"
        }

        fun showKey(profile: Int, filmId: String, language: String, pack: TriviaPack): String =
            filmKey(profile, filmId, language) + PremiereTriviaRules.revision(pack)
    }
}

/** Keeps [PremiereTriviaFile] across starts. */
internal expect object PremiereTriviaStorage {
    fun load(): String?
    fun save(json: String?)
}
