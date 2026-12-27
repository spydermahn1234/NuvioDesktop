// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.parts

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtEpDevice
import ai.onnxruntime.OrtHardwareDevice.OrtHardwareDeviceType
import ai.onnxruntime.OrtSession
import co.touchlab.kermit.Logger
import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.features.home.components.OnnxRuntimeNatives
import com.nuvio.app.features.voice.VoiceModelDownloader
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * fork:the-band - models on the graphics card. ONNX Runtime as Nuvio ships it only knows the processor; this is Microsoft's own
 * add-on for it (onnxruntime-ep-webgpu, MIT), which works through Direct3D 12 on any card. 18 MB, downloaded once as the
 * package it is published in and checked. Its preview copy of Direct3D is left out: Windows has its own.
 */
internal object GraphicsCard {
    private const val VERSION = "0.6.0"
    private const val URL = "https://files.pythonhosted.org/packages/0e/12/25312b2220bdf969a6cdc937e0faad9d6456cadbd602e88bced36f1011af/onnxruntime_ep_webgpu-0.6.0-py3-none-win_amd64.whl"
    private const val SIZE = 18_122_790L
    private const val SHA256 = "00853e242f74f4b9072e1620bce9222547c2f988265eb674b5749680c8d62fb9"
    private const val AGAIN_MS = 10 * 60_000L
    private val LIBRARIES = listOf("dxcompiler.dll", "onnxruntime_providers_webgpu.dll")

    private val log = Logger.withTag("GraphicsCard")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var coming: Job? = null
    private var triedAt = 0L
    private var device: OrtEpDevice? = null

    /** It does not work here: nothing asks again until Nuvio starts again. */
    @Volatile private var broken = !System.getProperty("os.name").orEmpty().startsWith("Windows")

    private val directory: File by lazy { DesktopStorage.rootDir.resolve("native").resolve("webgpu-$VERSION").toFile() }

    fun failed() { broken = true }

    /** Whether it is here; if not, it starts to come. */
    fun ready(): Boolean {
        if (broken) return false
        if (LIBRARIES.all { File(directory, it).length() > 0L }) return true
        synchronized(scope) {
            val now = System.currentTimeMillis()
            if (coming?.isActive == true || now - triedAt < AGAIN_MS) return false
            triedAt = now
            coming = scope.launch {
                runCatching {
                    val packed = File(directory, "package.zip")
                    VoiceModelDownloader().download(URL, packed, SIZE, SHA256, { _, _ -> })
                    ZipFile(packed).use { zip ->
                        for (name in LIBRARIES) {
                            val part = File(directory, "$name.part")
                            zip.getInputStream(checkNotNull(zip.getEntry("onnxruntime_ep_webgpu/$name"))).use { from -> part.outputStream().use { from.copyTo(it) } }
                            Files.move(part.toPath(), File(directory, name).toPath(), StandardCopyOption.REPLACE_EXISTING)
                        }
                    }
                    packed.delete()
                }.onSuccess { log.i { "Models can run on the graphics card" } }.onFailure { log.w(it) { "The add-on for the graphics card did not come; asked for again later" } }
            }
        }
        return false
    }

    @Synchronized
    private fun card(environment: OrtEnvironment): OrtEpDevice = device ?: run {
        // Found by its name once it is loaded; beside the library alone Windows does not look for it.
        runCatching { System.load(File(directory, "dxcompiler.dll").absolutePath) }.onFailure { log.i { "Shaders are compiled the older way: ${it.message}" } }
        environment.registerExecutionProviderLibrary("nuvio_webgpu", File(directory, "onnxruntime_providers_webgpu.dll").absolutePath)
        val all = environment.epDevices.filter { "webgpu" in it.epName.lowercase() }
        val found = all.firstOrNull { it.device.type == OrtHardwareDeviceType.GPU && it.device.vendorId in FAST } ?: all.firstOrNull { it.device.type == OrtHardwareDeviceType.GPU } ?: all.firstOrNull()
        log.i { "Graphics card: ${found?.device?.vendor} ${found?.device?.metadata}, of ${all.size}" }
        checkNotNull(found) { "No graphics card for models" }.also { device = it }
    }

    /** NVIDIA and AMD: beside one of them, the graphics in the processor are left alone. */
    private val FAST = setOf(0x10DE, 0x1002)

    /** [model] on the card. Throws when it does not run there. */
    fun session(environment: OrtEnvironment, model: File): OrtSession = session(environment) { environment.createSession(model.path, it) }
    fun session(environment: OrtEnvironment, model: ByteArray): OrtSession = session(environment) { environment.createSession(model, it) }

    private fun session(environment: OrtEnvironment, create: (OrtSession.SessionOptions) -> OrtSession): OrtSession {
        OnnxRuntimeNatives.install()
        val card = card(environment)
        return OrtSession.SessionOptions().use { options ->
            options.setIntraOpNumThreads(2)
            options.addExecutionProvider(listOf(card), mapOf("powerPreference" to "high-performance"))
            create(options)
        }
    }
}
