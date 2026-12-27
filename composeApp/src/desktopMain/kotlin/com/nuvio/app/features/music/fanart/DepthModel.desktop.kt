// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import co.touchlab.kermit.Logger
import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.features.home.components.OnnxRuntimeNatives
import com.nuvio.app.features.home.components.areaResample
import com.nuvio.app.features.voice.VoiceModelDownloader
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * fork:stage-place - Depth Anything V2 small (Lihe Yang et al., Apache 2.0), which says how near every part of one picture is.
 * 27 MB, downloaded once when the show first wants it and checked against [SHA256]. A look takes a second or two, and is let go after it.
 */
internal object DepthModel {
    private const val URL = "https://huggingface.co/onnx-community/depth-anything-v2-small/resolve/4472b7362082ad9968fee890ca0f1e5aca36b93d/onnx/model_quantized.onnx"
    private const val SIZE = 27_258_801L
    private const val SHA256 = "fcf51f1b230362b28690bb9d1809bf0431f29cad20534e3f589bd7285547f20d"
    private const val AGAIN_MS = 10 * 60_000L
    /** Both sides have to be whole patches of 14. */
    private const val HIGH = 392
    private val MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
    private val SPREAD = floatArrayOf(0.229f, 0.224f, 0.225f)

    private val log = Logger.withTag("StagePlace")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var coming: Job? = null
    private var triedAt = 0L

    private val file: File by lazy { System.getProperty("nuvio.depth.model")?.let(::File) ?: DesktopStorage.rootDir.resolve("models").resolve("depth-anything-v2-small.onnx").toFile() }

    /** Whether it is here. If not, it is fetched, in the background. */
    fun ready(): Boolean {
        if (file.length() == SIZE) return true
        synchronized(scope) {
            val now = System.currentTimeMillis()
            if (coming?.isActive == true || now - triedAt < AGAIN_MS) return false
            triedAt = now
            coming = scope.launch {
                runCatching { VoiceModelDownloader().download(URL, file, SIZE, SHA256, { _, _ -> }) }
                    .onSuccess { log.i { "The model for depth is here" } }
                    .onFailure { log.w(it) { "The model for depth did not come; asked for again later" } }
            }
        }
        return false
    }

    class Depth(val near: FloatArray, val width: Int, val height: Int)

    /** The size of the answer for a picture of this shape. */
    fun sizeFor(width: Int, height: Int): Pair<Int, Int> = ((HIGH * width.toFloat() / height / 14f).roundToInt() * 14).coerceIn(196, 980) to HIGH

    /** How near each part is, in the model's own measure: more is nearer. */
    @Synchronized
    fun look(rgba: ByteArray, width: Int, height: Int): Depth? = try {
        OnnxRuntimeNatives.install()
        val since = System.currentTimeMillis()
        val environment = OrtEnvironment.getEnvironment()
        val (w, h) = sizeFor(width, height)
        val rgb = areaResample(rgba, width, height, w, h)
        val plane = w * h
        val input = FloatArray(3 * plane) { i -> (rgb[(i % plane) * 3 + i / plane] / 255f - MEAN[i / plane]) / SPREAD[i / plane] }
        OrtSession.SessionOptions().use { options ->
            options.setIntraOpNumThreads((Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 8))
            options.setCPUArenaAllocator(false)
            environment.createSession(file.path, options).use { model ->
                OnnxTensor.createTensor(environment, FloatBuffer.wrap(input), longArrayOf(1, 3, h.toLong(), w.toLong())).use { tensor ->
                    model.run(mapOf(model.inputNames.first() to tensor)).use { result ->
                        val out = (result.get(0) as OnnxTensor).floatBuffer
                        Depth(FloatArray(plane) { out.get(it) }, w, h).also { log.i { "The depth of a picture in ${System.currentTimeMillis() - since} ms" } }
                    }
                }
            }
        }
    } catch (error: Throwable) {
        log.w(error) { "The depth of a picture could not be found" }
        null
    }
}
