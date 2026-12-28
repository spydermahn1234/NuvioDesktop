// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.parts

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OnnxTensorLike
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import co.touchlab.kermit.Logger
import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.features.home.components.OnnxRuntimeNatives
import com.nuvio.app.features.voice.VoiceModelDownloader
import java.io.File
import java.nio.FloatBuffer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * fork:the-band - Hybrid Transformer Demucs (Alexandre Defossez, Meta; MIT), which takes a song apart into its drums, bass,
 * voice and all others. In the 21 pieces of monteslu/htdemucs-web-onnx (MIT): in one piece it holds the graphics card for a
 * third of a second at a time, and the picture stops as long; so the longest is some 20 ms, and between two the show draws.
 * 126 MB, downloaded once, one file after another: the server turns away whoever asks for all of them at once.
 */
internal object PartsModel {
    private const val FROM = "https://huggingface.co/monteslu/htdemucs-web-onnx/resolve/a4a57cc0cf707e5b9a3e6ad3c2c4b21fcbe608c1/htdemucs_"
    private const val AGAIN_MS = 10 * 60_000L
    /** Left to the picture after each piece. */
    private const val BREATH_MS = 3L

    private class Piece(val name: String, val size: Long, val sha: String, val takes: List<String>, val gives: List<String>)

    /** Name, size, SHA-256, what goes in and what comes out; in the order they run. */
    private val PIECES: List<Piece> by lazy {
        """
p00 28110 dc981b294afd05180890334d7a1994bd01af049c828634f5e9589c996baf9342 mag;mix /Div_1_output_0;/Unsqueeze_1_output_0;/Unsqueeze_2_output_0;/Unsqueeze_3_output_0;/Unsqueeze_output_0;/encoder.0/dconv/Add_output_0
p01 16551977 a3dbe16bfa14cc438bc9906e7949658794d4df8a23260815d4ebc7bbaa0e2cba /encoder.0/dconv/Add_output_0 /Add_2_output_0
p02 293808 2dd65ec05b6d1b3eba32394b7c39c3081d7086542373a5011e01a414b4f8504e /Add_2_output_0 /encoder.1/Mul_2_output_0
p03 6207085 e306ad650ef8f41c34f5c68b0f25fbc2d9944ebecc810dddfd00e96f9370bf82 /encoder.1/Mul_2_output_0 /crosstransformer/Reshape_5_output_0;/encoder.2/Mul_2_output_0;/encoder.3/Mul_2_output_0
p04 21052 b67b06ddbacdce6d25f3c2390018b1c3cac81124e85e99abeaab223b7a5ea4bd /Div_1_output_0 /tencoder.0/dconv/Add_output_0
p05 36401 72800f59b4897a8d4768ae89a60712c24c3b35528348b6d3298a53cceed1df2a /tencoder.0/dconv/Add_output_0 /tencoder.0/Mul_2_output_0
p06 293435 3a13a16ba15a5a6b1afb99597ab4dc72333d002d634964017244b46fec14be7d /tencoder.0/Mul_2_output_0 /tencoder.1/Mul_2_output_0
p07 6205601 745602c473ea3887e483fd2ced4ed191356294c9591d0cf595c9cf048c81ebf1 /tencoder.1/Mul_2_output_0 /crosstransformer/Transpose_6_output_0;/tencoder.2/Mul_2_output_0;/tencoder.3/Mul_2_output_0
p08 16789948 9885a20cd42090b0033c2dc9be4f236b15e930896d0040caf684f0600402e0a0 /crosstransformer/Reshape_5_output_0;/crosstransformer/Transpose_6_output_0 /crosstransformer/layers.0/norm_out/Transpose_1_output_0;/crosstransformer/layers_t.0/norm_out/Transpose_1_output_0;Transpose_token_200_out0;Transpose_token_206_out0
p09 12663168 c477f4ce84e2a936effab2a2c6260dba42a4062e02fddeb5f18afe1d2c757615 /crosstransformer/layers.0/norm_out/Transpose_1_output_0;/crosstransformer/layers_t.0/norm_out/Transpose_1_output_0;Transpose_token_200_out0;Transpose_token_206_out0 /crosstransformer/layers.1/norm_out/Transpose_1_output_0;/crosstransformer/layers_t.1/norm_out/Transpose_1_output_0;Transpose_token_203_out0;Transpose_token_209_out0
p10 12656234 56cc39a9bb812a5cd4daefe0a0d903dc7b752866d88694b4e7063dcf764a6060 /crosstransformer/layers.1/norm_out/Transpose_1_output_0;/crosstransformer/layers_t.1/norm_out/Transpose_1_output_0;Transpose_token_203_out0;Transpose_token_209_out0 /crosstransformer/layers.2/norm_out/Transpose_1_output_0;/crosstransformer/layers_t.2/norm_out/Transpose_1_output_0;Transpose_token_212_out0;Transpose_token_218_out0
p11 12663251 6bbb50b8afe31ea1dce6c9c2a5025d5dd35a05331841eeeade983ac443b21e09 /crosstransformer/layers.2/norm_out/Transpose_1_output_0;/crosstransformer/layers_t.2/norm_out/Transpose_1_output_0;Transpose_token_212_out0;Transpose_token_218_out0 /crosstransformer/layers.3/norm_out/Transpose_1_output_0;/crosstransformer/layers_t.3/norm_out/Transpose_1_output_0;Transpose_token_215_out0;Transpose_token_221_out0
p12 12655956 857583f4618a255f675cb146aef3276cf3aca682a0df34c05c2913ef6197ed50 /crosstransformer/layers.3/norm_out/Transpose_1_output_0;/crosstransformer/layers_t.3/norm_out/Transpose_1_output_0;Transpose_token_215_out0;Transpose_token_221_out0 /Reshape_2_output_0;/crosstransformer/layers_t.4/norm_out/Add_output_0
p13 22007636 a72774f04ee131596066c9768f430f8671e85635a44b56972310e368a3a5f71b /Reshape_2_output_0;/crosstransformer/layers_t.4/norm_out/Add_output_0;/encoder.3/Mul_2_output_0;/tencoder.3/Mul_2_output_0 /decoder.0/Mul_2_output_0;/tdecoder.0/Mul_2_output_0
p14 5149584 90542229d4662c01e428282838d1b39b840dfce7f2081a4ac5157e7b6fd3b6e3 /decoder.0/Mul_2_output_0;/encoder.2/Mul_2_output_0;/tdecoder.0/Mul_2_output_0;/tencoder.2/Mul_2_output_0 /decoder.1/Mul_2_output_0;/tdecoder.1/Mul_2_output_0
p15 884773 e46d3a24d84627ed85b13328a07e2717a9ddfdfb7fe8e318739d08db022b97c3 /Add_2_output_0;/decoder.1/Mul_2_output_0;/encoder.1/Mul_2_output_0 /decoder.3/Add_output_0
p16 441716 1f4acdec85a277613cc7929d4f51601ce0a58bee5f77034f437192b7a8db0d66 /tdecoder.1/Mul_2_output_0;/tencoder.0/Mul_2_output_0;/tencoder.1/Mul_2_output_0 /tdecoder.3/Add_output_0
p17 184145 396a306a69ab388eb4b6773106c10862bb3249808109144c2d8e9b49c1d28988 /decoder.3/Add_output_0 /decoder.3/dconv/Add_output_0
p18 43437 488d9cb2672cb1211a719a9170c76eef1cf1d278d832f8a756ce4cfa85836346 /Unsqueeze_1_output_0;/Unsqueeze_output_0;/decoder.3/dconv/Add_output_0 x
p19 73203 331d197571f917b752416592b3cc776ede027a87258adf461d65bfd5753db327 /tdecoder.3/Add_output_0 /tdecoder.3/dconv/Add_output_0
p20 30725 b7acdfcda80ca8d1f23768af12ec8b93d5b46d5f3918629859380ee5d864777e /Unsqueeze_2_output_0;/Unsqueeze_3_output_0;/tdecoder.3/dconv/Add_output_0 xt
""".trim().lines().map { l -> l.split(' ').let { Piece(it[0], it[1].toLong(), it[2], it[3].split(';'), it[4].split(';')) } }
    }

    private val log = Logger.withTag("SongParts")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var coming: Job? = null
    private var triedAt = 0L
    private var here = false

    private val directory: File by lazy { System.getProperty("nuvio.parts.model")?.let(::File) ?: DesktopStorage.rootDir.resolve("models").resolve("song-parts").toFile() }
    private fun file(p: Piece) = File(directory, "htdemucs_${p.name}.onnx")

    /** Whether it can run here: the model, and a graphics card for it. What is missing is fetched, in the background. */
    fun ready(): Boolean {
        val card = GraphicsCard.ready()
        if (here) return card
        synchronized(scope) {
            if (PIECES.all { file(it).length() == it.size }) { here = true; return card }
            val now = System.currentTimeMillis()
            if (!card || coming?.isActive == true || now - triedAt < AGAIN_MS) return false
            triedAt = now
            coming = scope.launch {
                for (p in PIECES) {
                    if (file(p).length() == p.size) continue
                    var tries = 0
                    while (true) {
                        val got = runCatching { VoiceModelDownloader().download("$FROM${p.name}.onnx", file(p), p.size, p.sha, { _, _ -> }) }
                        if (got.isSuccess) break
                        if (++tries > 6) { log.w { "The model that takes songs apart did not come (${p.name}: ${got.exceptionOrNull()?.message}); asked for again later" }; return@launch }
                        delay(15_000L * tries)
                    }
                    delay(800)
                }
                log.i { "The model that takes songs apart is here" }
            }
        }
        return false
    }

    /** It loaded, on the graphics card. Close it when the song has been split. */
    class Loaded internal constructor(private val environment: OrtEnvironment, private val sessions: List<OrtSession>) : AutoCloseable {
        private val spectrum = PartsSpectrum()
        private val lastUse = HashMap<String, Int>().apply { PIECES.forEachIndexed { i, p -> p.takes.forEach { put(it, i) } } }

        /** [left] and [right], one piece of a song; eight channels, in the order of [Part]. */
        fun split(left: FloatArray, right: FloatArray): Array<FloatArray> {
            val size = PartsSpectrum.SIZE
            val spec = FloatArray(4 * PartsSpectrum.BINS * PartsSpectrum.FRAMES).also { spectrum.forward(left, right, it) }
            val held = HashMap<String, OnnxTensorLike>()
            try {
                ModelGate.card.run {
                held["mix"] = OnnxTensor.createTensor(environment, FloatBuffer.wrap(left + right), longArrayOf(1, 2, size.toLong()))
                held["mag"] = OnnxTensor.createTensor(environment, FloatBuffer.wrap(spec), longArrayOf(1, 4, PartsSpectrum.BINS.toLong(), PartsSpectrum.FRAMES.toLong()))
                }
                PIECES.forEachIndexed { i, p ->
                    // What it answers stays where it is until the last piece that needs it has run.
                    ModelGate.card.run("parts $i") {
                        val answer = sessions[i].run(p.takes.associateWith { held.getValue(it) }, p.gives.toSet())
                        for (name in p.gives) held[name] = answer.get(name).get() as OnnxTensor
                        for (name in p.takes) if (lastUse[name] == i) held.remove(name)?.close()
                    }
                    if (i > 0) Thread.sleep(BREATH_MS)
                }
                fun read(name: String): FloatArray = ModelGate.card.run { (held.getValue(name) as OnnxTensor).floatBuffer.let { b -> FloatArray(b.remaining()).also(b::get) } }
                val freq = read("x")
                val time = read("xt")
                val out = Array(8) { FloatArray(size) }
                for ((from, part) in ORDER.withIndex()) {
                    val l = out[part.ordinal * 2]
                    val r = out[part.ordinal * 2 + 1]
                    time.copyInto(l, 0, from * 2 * size, (from * 2 + 1) * size)
                    time.copyInto(r, 0, (from * 2 + 1) * size, (from * 2 + 2) * size)
                    spectrum.back(freq, from * 4 * PartsSpectrum.BINS * PartsSpectrum.FRAMES, l, r)
                }
                return out
            } finally {
                ModelGate.card.free { held.values.forEach { runCatching { it.close() } } }
            }
        }

        override fun close() = ModelGate.card.free { sessions.forEach { runCatching { it.close() } } }
    }

    /** The model's own order. */
    private val ORDER = listOf(Part.Drums, Part.Bass, Part.Others, Part.Voice)

    /** Null, and the reason in the log, when it does not run on this computer. */
    fun load(): Loaded? {
        val open = ArrayList<OrtSession>()
        return try {
            OnnxRuntimeNatives.install()
            val since = System.currentTimeMillis()
            val environment = OrtEnvironment.getEnvironment()
            PIECES.forEachIndexed { i, p ->
                // The first only evens the sound out, and is too fine for half numbers: it stays on the processor.
                open += if (i == 0) OrtSession.SessionOptions().use { o -> o.setIntraOpNumThreads(2); environment.createSession(file(p).path, o) } else GraphicsCard.session(environment, file(p))
            }
            log.i { "The model that takes songs apart was loaded in ${System.currentTimeMillis() - since} ms" }
            Loaded(environment, open)
        } catch (error: Throwable) {
            ModelGate.card.free { open.forEach { runCatching { it.close() } } }
            if (error is kotlinx.coroutines.CancellationException) throw error
            log.w(error) { "Songs cannot be taken apart on this computer" }
            GraphicsCard.failed()
            null
        }
    }
}
