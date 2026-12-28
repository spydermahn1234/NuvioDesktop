package com.nuvio.app.features.music

import co.touchlab.kermit.Logger
import com.nuvio.app.features.voice.WhisperAligner
import com.nuvio.app.features.voice.WhisperTranscriber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * fork:lyric-words - reads the song that plays (the same headless decode the lyric sync uses) and has whisper find the words
 * in it. The song is read in long pieces: every read is a new connection to the music server, which refuses too many.
 */
internal class DesktopLyricWordFinder private constructor(
    private val aligner: WhisperAligner,
    private val model: java.io.File,
    private val durationMs: Long,
    private val stillPlaying: () -> Boolean,
    private val decode: (startMs: Long, lengthMs: Long) -> FloatArray?,
) : VideoEar {
    private val pieces = HashMap<Long, FloatArray?>()
    private var writer: WhisperTranscriber? = null

    /** fork:video-words - what whisper itself hears; its times are rough, [find] puts them right. */
    override suspend fun listen(fromMs: Long, toMs: Long): List<SungWord>? {
        val sound = sound(fromMs, toMs) ?: return null
        return withContext(Dispatchers.IO) {
            val writer = writer ?: WhisperTranscriber.open(model).onFailure { log.w { "cannot listen: ${it.message}" } }.getOrNull()?.also { writer = it }
            writer?.words(sound)?.flatMap { word -> VideoLyricRules.tokens(word.text).map { SungWord(fromMs + word.startMs, it, exact = false) } }
        }
    }

    override suspend fun find(window: LyricWordWindow): List<HeardWord?>? {
        val sound = sound(window.fromMs, window.toMs) ?: return null
        if (sound.size < LyricWordRules.SHORTEST_MS * PER_MS) return null
        return withContext(Dispatchers.IO) { aligner.align(sound, window.words) }
            ?.map { word -> word?.let { HeardWord(it.atMs, it.fit) } }
    }

    private suspend fun sound(fromMs: Long, toMs: Long): FloatArray? {
        val out = FloatArray(((toMs - fromMs) * PER_MS).toInt())
        var filled = 0
        for (index in fromMs / PIECE_MS..(toMs - 1) / PIECE_MS) {
            if (index !in pieces) {
                // Two pieces at most are ever needed together.
                if (pieces.size >= 2) pieces.keys.minByOrNull { -kotlin.math.abs(it - index) }?.let(pieces::remove)
                pieces[index] = read(index * PIECE_MS)
            }
            val piece = pieces[index] ?: return null
            val at = (maxOf(fromMs, index * PIECE_MS) - index * PIECE_MS).toInt() * PER_MS
            val count = minOf(piece.size - at, out.size - filled)
            if (count <= 0) break
            piece.copyInto(out, filled, at, at + count)
            filled += count
            // A piece that ended early leaves a hole: what comes after it would be in the wrong place.
            if (at + count < PIECE_MS * PER_MS && filled < out.size) break
        }
        return if (filled == out.size) out else out.copyOf(filled)
    }

    private suspend fun read(startMs: Long): FloatArray? {
        val wanted = if (durationMs > 0L) minOf(PIECE_MS, durationMs - startMs) else PIECE_MS
        if (wanted <= 0L) return null
        var got = FloatArray(0)
        var failures = 0
        while (got.size < (wanted - END_SLACK_MS) * PER_MS) {
            if (!stillPlaying()) return null
            val at = got.size / PER_MS
            // A read can stop early (a slow connection): the next one goes on from there.
            val more = withContext(Dispatchers.IO) { decode(startMs + at, wanted - at) }
            if (more == null || more.size < 500 * PER_MS) {
                if (++failures > RETRIES) break
                delay(RETRY_MS * failures)
                continue
            }
            got = got.copyOf(at * PER_MS) + more
        }
        if (got.isEmpty()) log.i { "could not read the song at ${startMs / 1_000}s" }
        return got.takeIf { it.isNotEmpty() }
    }

    override fun close() {
        aligner.close()
        writer?.close()
        writer = null
    }

    companion object {
        private val log = Logger.withTag("LyricWords")
        /** Samples per millisecond at 16 kHz. */
        private const val PER_MS = 16
        private const val PIECE_MS = 80_000L
        private const val END_SLACK_MS = 1_500L
        private const val RETRIES = 3
        private const val RETRY_MS = 2_000L
        /** Playback gets this long to settle before another connection opens. */
        private const val START_DELAY_MS = 1_500L

        suspend fun open(durationMs: Long, stillPlaying: () -> Boolean, decode: (Long, Long) -> FloatArray?): DesktopLyricWordFinder? {
            val model = WhisperAligner.modelFile() ?: run {
                log.i { "words not timed here: the Standard speech model is not downloaded (Settings > Voice control)" }
                return null
            }
            delay(START_DELAY_MS)
            if (!stillPlaying()) return null
            log.i { "timing the words with ${model.name}" }
            val aligner = withContext(Dispatchers.IO) { WhisperAligner.open(model) }
                .onFailure { log.w { "words not timed here: ${it.message}" } }
                .getOrNull() ?: return null
            return DesktopLyricWordFinder(aligner, model, durationMs, stillPlaying, decode)
        }
    }
}
