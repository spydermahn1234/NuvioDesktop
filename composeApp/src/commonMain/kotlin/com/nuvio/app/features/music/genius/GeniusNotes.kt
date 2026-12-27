// FORK UI (Spyder): Nick's pop-ups on the Stage, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.genius

import co.touchlab.kermit.Logger
import com.nuvio.app.features.addons.httpRequestRaw
import com.nuvio.app.features.music.library.CreditsStorage
import com.nuvio.app.features.music.library.MusicLibraryRepository
import com.nuvio.app.features.watchprogress.WatchProgressClock
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** fork:pop-ups - Genius's API, three or four questions for a song and then never again: the answer is kept. */
object GeniusNotes {
    private const val BASE = "https://api.genius.com"
    private const val PER_PAGE = 50
    private const val PAGES = 3
    private const val NONE = "none|"
    /** A song Genius does not have is asked for again after a month. */
    private const val AGAIN_MS = 30L * 24 * 3_600_000
    /** After no answer at all. */
    private const val WAIT_MS = 120_000L

    private val log = Logger.withTag("Genius")
    private val lock = Mutex()
    private val unanswered = HashMap<String, Long>()

    private val _refusedKey = MutableStateFlow<String?>(null)
    /** The key Genius said no to. */
    val refusedKey: StateFlow<String?> = _refusedKey

    private class NoAnswer(message: String) : Exception(message)

    /** Somebody pastes "Bearer ..." too. */
    private fun key(): String = MusicLibraryRepository.state.value.settings.geniusApiKey.trim().removePrefix("Bearer ").trim()

    private fun keep(title: String, artist: String) = "genius1|${GeniusParse.squash(artist)}|${GeniusParse.squash(title)}"

    /** What is known of the song already; no question is asked. */
    fun peek(title: String, artist: String): GeniusSong? =
        CreditsStorage.get(keep(title, artist))?.takeIf { !it.startsWith(NONE) }?.let(GeniusParse::decode)

    /** Null: no key, no such song, or no answer now. */
    suspend fun load(title: String, artist: String): GeniusSong? {
        val key = key()
        if (key.isEmpty() || title.isBlank() || artist.isBlank()) return null
        return lock.withLock {
            val name = keep(title, artist)
            val now = WatchProgressClock.nowEpochMs()
            CreditsStorage.get(name)?.let { kept ->
                if (!kept.startsWith(NONE)) GeniusParse.decode(kept)?.let { return@withLock it }
                else if (now - (kept.removePrefix(NONE).toLongOrNull() ?: 0L) < AGAIN_MS) return@withLock null
            }
            if (key == _refusedKey.value || now - (unanswered[name] ?: 0L) < WAIT_MS) return@withLock null
            try {
                val found = ask(title, artist, key)
                CreditsStorage.put(name, found?.let(GeniusParse::encode) ?: "$NONE$now")
                log.i { if (found == null) "$title: Genius does not have it" else "$title: ${found.notes.size} explained lines, ${found.links.size} other songs" }
                found
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                unanswered[name] = now
                log.w { "$title: Genius gave no answer: ${e.message}" }
                null
            }
        }
    }

    private suspend fun ask(title: String, artist: String, key: String): GeniusSong? {
        val id = GeniusParse.pick(get("$BASE/search?q=${"$title $artist".encodeURLParameter()}", key), title, artist) ?: return null
        val song = GeniusParse.song(get("$BASE/songs/$id?text_format=plain", key)) ?: throw NoAnswer("a song page that cannot be read")
        val notes = ArrayList<GeniusNote>()
        for (page in 1..PAGES) {
            val (some, all) = GeniusParse.notes(get("$BASE/referents?song_id=$id&text_format=plain&per_page=$PER_PAGE&page=$page", key))
            notes += some
            if (all < PER_PAGE) break
        }
        return song.copy(notes = notes)
    }

    private suspend fun get(url: String, key: String): String {
        val answer = httpRequestRaw(
            "GET", url, mapOf("Authorization" to "Bearer $key", "Accept" to "application/json", "User-Agent" to "Nuvio"), "", callTimeoutMs = 12_000, connectTimeoutMs = 6_000,
        )
        if (answer.status == 401 || answer.status == 403) _refusedKey.value = key
        if (answer.status !in 200..299) throw NoAnswer("status ${answer.status}")
        return answer.body
    }
}
