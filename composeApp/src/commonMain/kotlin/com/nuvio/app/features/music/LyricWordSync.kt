package com.nuvio.app.features.music

import co.touchlab.kermit.Logger
import com.nuvio.app.features.streams.epochMs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

/** What finds words in the sound of one load of the player; closed when the song is done. */
internal interface LyricWordFinder : AutoCloseable {
    /** [window]'s words, each where it was found or null; null as a whole when the sound could not be read. */
    suspend fun find(window: LyricWordWindow): List<HeardWord?>?
}

/**
 * The words found for one stream's lyrics. [lyrics] are at the lyrics' own time, as if [offsetMs] had not been applied.
 * [partOf]: the load of the player on which the song could only be read in part; the next load may try again.
 */
internal class LyricWordsFound(
    val basis: Lyrics.Synced,
    val offsetMs: Long,
    val lyrics: Lyrics.Synced?,
    val working: Boolean,
    val partOf: Long? = null,
) {
    /** Nothing more to find on [loadId]. */
    fun doneFor(loadId: Long): Boolean = !working && (partOf == null || partOf == loadId)
}

/**
 * fork:lyric-words - runs [LyricWordRules] for the song on the Stage: one song at a time, the lines still to come first, each
 * stretch shown as soon as it is known. A finished song is kept on disk, and so is one that gave nothing. The work goes on
 * when the Stage is closed, and ends when another song is asked for or the player moves on.
 */
internal object LyricWordSync {
    private val log = Logger.withTag("LyricWords")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var jobKey: String? = null
    private var jobLoad = -1L

    private val _found = MutableStateFlow<Map<String, LyricWordsFound>>(emptyMap())
    val found: StateFlow<Map<String, LyricWordsFound>> = _found.asStateFlow()

    /** Installed by the platform that can read the stream's sound; null when it cannot now (no speech model, another load). */
    @Volatile
    var finder: (suspend (loadId: Long, durationMs: Long) -> LyricWordFinder?)? = null

    private const val CACHE_SOURCE = "whisper"
    /** The person moving the lyrics by less than this moves the words with them; more, and the words are looked for again. */
    private const val OTHER_PLACE_MS = 1_000L

    private fun fits(entry: LyricWordsFound?, lyrics: Lyrics.Synced, offsetMs: Long): Boolean =
        entry != null && entry.basis == lyrics && abs(entry.offsetMs - offsetMs) < OTHER_PLACE_MS

    /** [lyrics] with the words found so far for the stream [key], or [lyrics] themselves. */
    fun wordsFor(entries: Map<String, LyricWordsFound>, key: String?, lyrics: Lyrics.Synced, offsetMs: Long): Lyrics.Synced =
        entries[key]?.takeIf { fits(it, lyrics, offsetMs) }?.lyrics ?: lyrics

    fun isWorking(entries: Map<String, LyricWordsFound>, key: String?): Boolean = entries[key]?.working == true

    /** Finds the words of [lyrics] on the stream [key], which plays them [offsetMs] later than they say. Returns at once. */
    @Synchronized
    fun ask(key: String, lyrics: Lyrics.Synced, offsetMs: Long, loadId: Long, durationMs: Long, positionMs: Long) {
        if (!LyricWordRules.wanted(lyrics)) return
        val now = _found.value[key]
        if (now != null && fits(now, lyrics, offsetMs)) {
            if (now.doneFor(loadId)) return
            if (now.working && jobKey == key && jobLoad == loadId && job?.isActive == true) return
        }
        job?.cancel()
        jobKey = key
        jobLoad = loadId
        job = scope.launch {
            try {
                run(key, lyrics, offsetMs, loadId, durationMs, positionMs)
            } catch (stopped: CancellationException) {
                forget(key, lyrics)
                throw stopped
            } catch (error: Throwable) {
                log.w { "$key: ${error.message}" }
                forget(key, lyrics)
            }
        }
    }

    /** The switch was turned off. */
    @Synchronized
    fun stop() {
        job?.cancel()
        job = null
        jobKey = null
    }

    private fun publish(key: String, entry: LyricWordsFound) {
        // Lyrics of a few songs only: a song played again reads its own from disk.
        update { all -> (if (key in all || all.size < 8) all else all.entries.drop(1).associate { it.toPair() }) + (key to entry) }
    }

    private fun update(change: (Map<String, LyricWordsFound>) -> Map<String, LyricWordsFound>) {
        while (true) {
            val was = _found.value
            if (_found.compareAndSet(was, change(was))) return
        }
    }

    /** Work that was cut short is asked for again the next time; what it had found stays on the screen until then. */
    private fun forget(key: String, basis: Lyrics.Synced) = update { all -> if (all[key]?.let { it.working && it.basis === basis } == true) all - key else all }

    private suspend fun run(key: String, lyrics: Lyrics.Synced, offsetMs: Long, loadId: Long, durationMs: Long, positionMs: Long) {
        // The offset is part of it: the same lyrics put somewhere else on the stream are another question.
        val id = "$key@${offsetMs / OTHER_PLACE_MS}"
        LyricCache.get(CACHE_SOURCE, id, epochMs())?.let { kept ->
            val words = kept.lyrics
            if (words == null || LyricWordRules.sameWords(words, lyrics)) {
                publish(key, LyricWordsFound(lyrics, offsetMs, words, working = false))
                if (words != null) com.nuvio.app.core.prove.Prove.saw("words.kept", key) // fork:prove-it
                return
            }
        }
        val finder = finder?.invoke(loadId, durationMs) ?: return
        finder.use {
            publish(key, LyricWordsFound(lyrics, offsetMs, null, working = true))
            var lines = lyrics.lines.shiftedBy(offsetMs)
            val windows = LyricWordRules.windows(lines, durationMs)
            var read = 0
            fun soFar() = lyrics.copy(lines = lines.shiftedBy(-offsetMs), source = LyricWordRules.source(lyrics.source))
            for (window in LyricWordRules.inOrder(windows, positionMs)) {
                currentCoroutineContext().ensureActive()
                val heard = finder.find(window) ?: continue
                read++
                lines = LyricWordRules.place(lines, window, heard)
                publish(key, LyricWordsFound(lyrics, offsetMs, soFar().takeIf { it.isWordTimed }, working = true))
            }
            currentCoroutineContext().ensureActive()
            val whole = read == windows.size
            val good = LyricWordRules.worthKeeping(lines)
            log.i { "$key: ${lines.count { it.words.isNotEmpty() }} of ${lines.count { isSungLyric(it.text) }} lines timed by word, $read of ${windows.size} stretches read" }
            val answer = soFar().takeIf { good }
            if (whole) LyricCache.put(CACHE_SOURCE, id, epochMs(), answer)
            // A song that could not be read whole is not kept: it is tried again when it is played again.
            publish(key, LyricWordsFound(lyrics, offsetMs, if (whole) answer else soFar().takeIf { it.isWordTimed }, working = false, partOf = loadId.takeIf { !whole }))
        }
    }
}
