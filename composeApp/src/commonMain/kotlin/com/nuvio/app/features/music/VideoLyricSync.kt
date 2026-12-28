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

/** Hears a video: which words are sung in a stretch of it, and where known words are. Closed when the video is done. */
internal interface VideoEar : LyricWordFinder {
    /** What is sung from [fromMs] to [toMs] (30 s at most), at the video's time; null when the sound could not be read. */
    suspend fun listen(fromMs: Long, toMs: Long): List<SungWord>?
}

/**
 * What is known of the lyrics [basis] on one video. [lyrics]: laid on the video, or null when that was not possible (so far).
 * [working]: the video is still being listened to, so nothing else should read its sound for the words.
 */
internal class VideoLyrics(val basis: Lyrics.Synced, val lyrics: Lyrics.Synced?, val working: Boolean)

/**
 * fork:video-words - lays a song's lyrics on its music video by the words that are sung in it (see [VideoLyricRules]). YouTube's
 * captions are asked first: one small question, and an answer in a second or two. A video without any that is longer or shorter
 * than the record is listened to by whisper, when "Time the words on this PC" is on. What was found is kept on disk.
 */
internal object VideoLyricSync {
    private val log = Logger.withTag("VideoWords")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var asked: String? = null

    private val _found = MutableStateFlow<Map<String, VideoLyrics>>(emptyMap())
    val found: StateFlow<Map<String, VideoLyrics>> = _found.asStateFlow()

    /** Installed by the platform: a video's caption tracks as WebVTT; empty when it has none, null when YouTube did not say. */
    @Volatile
    var captions: (suspend (videoId: String) -> List<String>?)? = null

    /** Installed by the platform that can read the stream's sound; null when it cannot now (no speech model, another load). */
    @Volatile
    var ear: (suspend (loadId: Long, durationMs: Long) -> VideoEar?)? = null

    private const val PLACED = "video"
    private const val NO_CAPTIONS = "video-captions"
    private const val NOT_HEARD = "video-heard"
    private const val LISTEN_MS = 28_000L
    /** Heard this long before a first answer is given; it is made better as more is heard. */
    private const val FIRST_ANSWER_MS = 80_000L

    /** Lays [lyrics] on the video [videoId] that plays as [loadId]. Returns at once; the answer comes in [found] under [key]. */
    @Synchronized
    fun ask(key: String, videoId: String, lyrics: Lyrics.Synced, loadId: Long, playedMs: Long, listen: Boolean) {
        val id = "$key|$loadId|$listen|${lyrics.hashCode()}"
        if (asked == id) return
        asked = id
        job?.cancel()
        job = scope.launch {
            try {
                run(key, videoId, lyrics, loadId, playedMs, listen)
            } catch (stopped: CancellationException) {
                throw stopped
            } catch (error: Throwable) {
                log.w { "$videoId: ${error.message}" }
                if (_found.value[key]?.let { it.basis == lyrics && it.lyrics != null } != true) publish(key, VideoLyrics(lyrics, null, working = false))
            }
        }
    }

    private fun publish(key: String, entry: VideoLyrics) {
        while (true) {
            val was = _found.value
            val kept = if (key in was || was.size < 8) was else was.entries.drop(1).associate { it.toPair() }
            if (_found.compareAndSet(was, kept + (key to entry))) return
        }
    }

    private suspend fun run(key: String, videoId: String, lyrics: Lyrics.Synced, loadId: Long, playedMs: Long, listen: Boolean) {
        // The lyrics are part of the question: they can be corrected at the source.
        val id = "$videoId@${lyrics.lines.hashCode().toString(16)}" + if (listen) "+" else ""
        LyricCache.get(PLACED, id, epochMs())?.lyrics?.let { kept ->
            publish(key, VideoLyrics(lyrics, kept, working = false))
            return
        }
        fun laid(fit: VideoLyricFit, by: String, words: Boolean = true) = Lyrics.Synced(
            // Words that captions timed make room for whisper's own, which are nearer; the source's stay.
            lines = if (words || lyrics.isWordTimed) fit.lines else fit.lines.map { it.copy(words = emptyList()) },
            durationSeconds = playedMs / 1_000.0,
            source = listOfNotNull(lyrics.source, by).joinToString(", "),
        )
        fun say(fit: VideoLyricFit, by: String) = log.i {
            "$videoId: ${lyrics.source ?: "lyrics"} $by at ${fit.offsetsMs.joinToString { formatLyricOffset(it) }}; ${fit.matched} of ${fit.heard} words are lyrics, " +
                "${fit.lines.count { it.words.isNotEmpty() }} of ${fit.lines.count { isSungLyric(it.text) }} lines timed by word"
        }

        if (LyricCache.get(NO_CAPTIONS, id, epochMs()) == null) {
            val tracks = captions?.invoke(videoId)
            val fit = tracks.orEmpty()
                .mapNotNull { VideoLyricRules.fit(lyrics.lines, VideoLyricRules.captionWords(it), lyrics.durationMs, playedMs) }
                .maxByOrNull { it.worth }
            if (fit != null) {
                val by = "placed by the video's captions"
                say(fit, by)
                val first = laid(fit, by)
                publish(key, VideoLyrics(lyrics, first, working = listen))
                com.nuvio.app.core.prove.Prove.saw("video.captions", videoId) // fork:prove-it
                var last: Lyrics.Synced? = first
                if (listen) {
                    // Captions are a little early or late; the sound says how much.
                    last = null
                    ear?.invoke(loadId, playedMs)?.use { ear ->
                        val better = tune(ear, fit, playedMs) ?: return@use
                        say(better, "$by and the sound")
                        last = laid(better, by, words = false)
                    }
                    publish(key, VideoLyrics(lyrics, last ?: first, working = false))
                }
                // Not kept when the sound could not be read: the next time may be better.
                last?.let { LyricCache.put(PLACED, id, epochMs(), it) }
                return
            }
            log.i { "$videoId: ${if (tracks == null) "YouTube did not say whether it has captions" else if (tracks.isEmpty()) "no captions" else "the captions do not go with the lyrics"}" }
            if (tracks != null) LyricCache.put(NO_CAPTIONS, id, epochMs(), null)
        }
        val sameLength = lyrics.durationMs > 0L && abs(playedMs - lyrics.durationMs) <= LYRIC_SAME_CUT_MS
        val worthHearing = listen && !sameLength && LyricWordRules.wanted(lyrics.copy(lines = lyrics.lines.map { it.copy(words = emptyList()) })) &&
            LyricCache.get(NOT_HEARD, id, epochMs()) == null
        publish(key, VideoLyrics(lyrics, null, working = worthHearing))
        if (!worthHearing) return
        val opened = ear?.invoke(loadId, playedMs) ?: return publish(key, VideoLyrics(lyrics, null, working = false))
        opened.use { ear ->
            val by = "placed by listening"
            val sung = ArrayList<SungWord>()
            var early = false
            var whole = true
            var at = 0L
            while (at < playedMs - LyricWordRules.SHORTEST_MS) {
                currentCoroutineContext().ensureActive()
                val to = minOf(at + LISTEN_MS, playedMs)
                ear.listen(at, to)?.let { sung += it } ?: run { whole = false }
                at = to
                if (!early && at >= FIRST_ANSWER_MS && at < playedMs) {
                    // Only what is heard counts: the end of the video may be another matter.
                    VideoLyricRules.fit(lyrics.lines, sung, lyrics.durationMs, playedMs)?.let { fit ->
                        early = true
                        say(fit, "$by so far")
                        publish(key, VideoLyrics(lyrics, laid(fit, by), working = true))
                    }
                }
            }
            val fit = VideoLyricRules.fit(lyrics.lines, sung, lyrics.durationMs, playedMs)
            if (fit == null) {
                log.i { "$videoId: ${sung.size} words heard, too few of them are the lyrics'" }
                publish(key, VideoLyrics(lyrics, null, working = false))
                if (whole) LyricCache.put(NOT_HEARD, id, epochMs(), null)
                return
            }
            val better = tune(ear, fit, playedMs) ?: fit
            say(better, by)
            val answer = laid(better, by)
            publish(key, VideoLyrics(lyrics, answer, working = false))
            if (whole) LyricCache.put(PLACED, id, epochMs(), answer)
            com.nuvio.app.core.prove.Prove.saw("video.heard", videoId) // fork:prove-it
        }
    }

    /** Null when the sound could not be read. */
    private suspend fun tune(ear: VideoEar, fit: VideoLyricFit, playedMs: Long): VideoLyricFit? {
        val heard = VideoLyricRules.tuningWindows(fit, playedMs).sortedBy { it.fromMs }.mapNotNull { window ->
            currentCoroutineContext().ensureActive()
            ear.find(window)?.let { window to it }
        }
        return if (heard.isEmpty()) null else VideoLyricRules.tuned(fit, heard)
    }
}
