package com.nuvio.app.features.voice

import org.junit.Assume.assumeTrue
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:lyric-words. The first test needs the real engine, a model and jfk.wav, as [WhisperTranscriberTest] does; skipped otherwise. */
class WhisperAlignerTest {
    private val model = System.getProperty("nuvio.whisperTestModel").orEmpty().takeIf { it.isNotBlank() }?.let(::File)
    private val audio = System.getProperty("nuvio.whisperTestAudio").orEmpty().takeIf { it.isNotBlank() }?.let(::File)

    @Test
    fun findsKnownWordsInSpeech() {
        assumeTrue("no -Pnuvio.whisperTestModel", model?.isFile == true)
        assumeTrue("no whisper.cpp samples/jfk.wav", audio?.isFile == true)
        assumeTrue("nuvio_whisper.dll not built", WhisperLibrary.resolve() != null)
        val said = "And so my fellow Americans ask not what your country can do for you ask what you can do for your country".split(' ')
        val speech = VoiceAudio.readFile(audio!!)
        WhisperAligner.open(model!!).getOrThrow().use { aligner ->
            val found = aligner.align(speech, said)!!
            println(said.zip(found).joinToString { (word, at) -> "$word ${at?.atMs} (${at?.fit})" })
            assertTrue(found.all { it != null })
            assertEquals(found.map { it!!.atMs }.sorted(), found.map { it!!.atMs })
            assertTrue(found.last()!!.atMs in 9_000L..10_900L, "${found.last()!!.atMs}")
            assertNull(aligner.align(FloatArray(100), said))
            assertNull(aligner.align(speech, emptyList()))
        }
    }

    @Test
    fun readsTheAnswer() {
        val found = WhisperAligner.parse("0\t120\t-0.5\n2\t900\t-1.25\n9\t1\t0\nbroken\n1\t-1\t0\n", 3, lateMs = 100L)
        assertEquals(20L, found[0]?.atMs)
        assertNull(found[1])
        assertEquals(-1.25, found[2]?.fit)
    }

    @Test
    fun knowsTheModelsNuvioOffers() {
        assertEquals(listOf(WhisperAligner.Kind.Base, WhisperAligner.Kind.Small, null), VoiceModels.all.map { WhisperAligner.kindOf(it.fileName) })
        assertNull(WhisperAligner.kindOf("ggml-large-v3.bin"))
    }
}
