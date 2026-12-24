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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.lang.management.ManagementFactory
import java.nio.FloatBuffer
import kotlin.math.exp

/**
 * fork:lyric-show - BiRefNet lite at 512 x 512 (Peng Zheng et al., MIT), which finds who a picture is of: a dark head on a
 * dark wall, a guitar, loose hair. It is 192 MB, so it is not in the app: it is downloaded once, when the words show first
 * wants it, and checked against [SHA256]. It takes some seconds and about 2.5 GB while it looks, so it is let go right after,
 * and is not started when the PC is short of memory.
 */
internal object CutoutModel {
    private const val URL = "https://huggingface.co/studioludens/birefnet-lite-512/resolve/962e67969ec6acec9c19fab76acee4f5e22e990c/onnx/model.onnx"
    private const val SIZE = 191_877_254L
    private const val SHA256 = "1cb0fb360dadd15af77c639085d77a9df67db0c64315560c3de005f676345ac2"
    const val SIDE = 512
    private const val LEAST_FREE = 3_500_000_000L
    private const val IDLE_MS = 8_000L
    private const val AGAIN_MS = 10 * 60_000L
    private val MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
    private val SPREAD = floatArrayOf(0.229f, 0.224f, 0.225f)

    private val log = Logger.withTag("StageCutout")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var coming: Job? = null
    private var triedAt = 0L
    private var session: OrtSession? = null
    private var closing: Job? = null

    /** Tests and developers put the file elsewhere. */
    private val file: File by lazy { System.getProperty("nuvio.cutout.model")?.let(::File) ?: DesktopStorage.rootDir.resolve("models").resolve("birefnet-lite-512.onnx").toFile() }

    /** Whether it is here. If not, it is fetched, in the background. */
    fun ready(): Boolean {
        if (file.length() == SIZE) return true
        synchronized(scope) {
            val now = System.currentTimeMillis()
            if (coming?.isActive == true || now - triedAt < AGAIN_MS) return false
            triedAt = now
            coming = scope.launch {
                runCatching { VoiceModelDownloader().download(URL, file, SIZE, SHA256, { _, _ -> }) }
                    .onSuccess { log.i { "The model for cut-outs is here" } }
                    .onFailure { log.w(it) { "The model for cut-outs did not come; asked for again later" } }
            }
        }
        return false
    }

    fun enoughMemory(): Boolean = runCatching { (ManagementFactory.getOperatingSystemMXBean() as com.sun.management.OperatingSystemMXBean).freeMemorySize }.getOrDefault(Long.MAX_VALUE) >= LEAST_FREE

    /** How much of each point of [rgba] is somebody in front, [SIDE] x [SIDE], 0..1. */
    @Synchronized
    fun look(rgba: ByteArray, width: Int, height: Int): FloatArray? {
        closing?.cancel()
        try {
            OnnxRuntimeNatives.install()
            val environment = OrtEnvironment.getEnvironment()
            val model = session ?: OrtSession.SessionOptions().use { options ->
                // Half the processor: music is playing.
                options.setIntraOpNumThreads((Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 8))
                options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                options.setCPUArenaAllocator(false)
                options.setMemoryPatternOptimization(false)
                environment.createSession(file.path, options)
            }.also { session = it }
            val rgb = areaResample(rgba, width, height, SIDE, SIDE)
            val plane = SIDE * SIDE
            val input = FloatArray(3 * plane) { i -> (rgb[(i % plane) * 3 + i / plane] / 255f - MEAN[i / plane]) / SPREAD[i / plane] }
            return OnnxTensor.createTensor(environment, FloatBuffer.wrap(input), longArrayOf(1, 3, SIDE.toLong(), SIDE.toLong())).use { tensor ->
                model.run(mapOf(model.inputNames.first() to tensor)).use { result ->
                    val out = (result.get(result.size() - 1) as OnnxTensor).floatBuffer
                    FloatArray(plane) { 1f / (1f + exp(-out.get(it))) }
                }
            }
        } catch (error: Throwable) {
            log.w(error) { "Nobody could be looked for" }
            return null
        } finally {
            closing = scope.launch {
                delay(IDLE_MS)
                close()
            }
        }
    }

    @Synchronized
    private fun close() {
        session?.let { runCatching { it.close() } }
        session = null
    }
}
