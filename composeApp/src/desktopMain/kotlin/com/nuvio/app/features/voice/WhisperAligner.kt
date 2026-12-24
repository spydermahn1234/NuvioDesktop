package com.nuvio.app.features.voice

import java.io.File

/**
 * fork:lyric-words - a whisper model loaded to find known words in sound, not to hear what is said: its output is held to the
 * words given, and its attention to the sound says where each one is. A model of its own, apart from voice control's, because
 * whisper.cpp only keeps that attention when asked at load.
 */
internal class WhisperAligner private constructor(private var handle: Long, private val kind: Kind) : AutoCloseable {
    /**
     * A model that can do this. [lateMs]: how much after a word starts the model turns to it, measured on songs with hand-made
     * word times. base.en is the best of the three (half the words within 0.07 s) and small.en, three times as slow, a little
     * behind it. tiny.en is not here: it is late by another amount in every song, and no better than guessing.
     */
    enum class Kind(val id: String, val lateMs: Long) { Base("base.en", 140L), Small("small.en", 200L) }

    /** A word found: from the start of the samples, and how well it fitted (mean log-probability of its pieces). */
    class Found(val atMs: Long, val fit: Double)

    /** Where each of [words] is in [samples] (16 kHz mono, at most 30 s); null for one that was not placed, null as a whole for a failure. */
    @Synchronized
    fun align(samples: FloatArray, words: List<String>): List<Found?>? {
        check(handle != 0L) { "aligner is closed" }
        val raw = WhisperNative.nativeAlign(handle, samples, words.joinToString("\n") { it.replace('\n', ' ') }, WhisperTranscriber.decodeThreads())
        return raw?.let { parse(it, words.size, kind.lateMs) }
    }

    @Synchronized
    override fun close() {
        if (handle != 0L) {
            WhisperNative.nativeFree(handle)
            handle = 0L
        }
    }

    companion object {
        /** "<word>\t<ms>\t<fit>" per line. */
        internal fun parse(raw: String, count: Int, lateMs: Long): List<Found?> {
            val out = arrayOfNulls<Found>(count)
            for (line in raw.lineSequence()) {
                val parts = line.split('\t')
                val word = parts.getOrNull(0)?.toIntOrNull()?.takeIf { it in out.indices } ?: continue
                val at = parts.getOrNull(1)?.toLongOrNull()?.takeIf { it >= 0L } ?: continue
                out[word] = Found(at - lateMs, parts.getOrNull(2)?.toDoubleOrNull() ?: continue)
            }
            return out.toList()
        }

        internal fun kindOf(fileName: String): Kind? = Kind.entries.firstOrNull { fileName.startsWith("ggml-${it.id}") }

        /** The model to use of those downloaded, best first; null when there is none that can do it. */
        fun modelFile(): File? = Kind.entries.firstNotNullOfOrNull { kind ->
            VoiceModels.all.filter { kindOf(it.fileName) == kind }.map(VoiceControlRepository::modelFile).firstOrNull(File::isFile)
        }

        fun open(modelFile: File): Result<WhisperAligner> = WhisperLibrary.load().mapCatching {
            val kind = kindOf(modelFile.name) ?: error("${modelFile.name} cannot time words")
            val handle = try {
                WhisperNative.nativeInitAlign(modelFile.absolutePath, kind.id)
            } catch (_: UnsatisfiedLinkError) {
                error("${WhisperLibrary.LIBRARY_FILE_NAME} is too old to time words; build the app again")
            }
            if (handle == 0L) error("${modelFile.name} could not be loaded")
            WhisperAligner(handle, kind)
        }
    }
}
