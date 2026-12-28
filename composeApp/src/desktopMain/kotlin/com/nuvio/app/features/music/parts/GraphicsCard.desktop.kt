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
 * add-on for it (onnxruntime-ep-webgpu, MIT), which works through Direct3D 12 on any card. 14 MB, downloaded once as the
 * package it is published in and checked.
 *
 * **Stay on 0.5.0.** From 0.6.0 on the add-on looks for a preview copy of Direct3D when Windows is in Developer Mode, and calls
 * `abort()` when it is not to its liking: that ended Nuvio four times on Dec 27 2026, with no line in the log. A newer version
 * has to be tried on a computer in Developer Mode first (`AgilitySDK` in its library is that part).
 */
internal object GraphicsCard {
    private const val VERSION = "0.5.0"
    private const val URL = "https://files.pythonhosted.org/packages/7e/36/9935a5b7851099da3da81d9e04f3021bcc61a5a1039e6c098cf08e5c6607/onnxruntime_ep_webgpu-0.5.0-py3-none-win_amd64.whl"
    private const val SIZE = 13_608_886L
    private const val SHA256 = "713b94e7b4ce5979a356e19b926ecba2c0d4ba24f857ef4bbb11c75c37cc5b61"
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

    private val trial by lazy { CardTrial(File(directory, "trying")) }

    fun failed() { broken = true; trial.over() }

    /** It gave a right answer: from here on it is trusted. */
    fun worked() = trial.over()

    /** Whether it is here; if not, it starts to come. */
    fun ready(): Boolean {
        if (broken) return false
        if (trial.endedNuvio) {
            broken = true
            log.w { "The graphics card ended Nuvio the last time, so models do not use it. To try again, delete ${trial.mark}" }
            return false
        }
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
                    directory.parentFile.listFiles { it -> it.isDirectory && it.name.startsWith("webgpu-") && it != directory }?.forEach { it.deleteRecursively() }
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

    private fun session(environment: OrtEnvironment, create: (OrtSession.SessionOptions) -> OrtSession): OrtSession = ModelGate.card.run("loading a model") {
        OnnxRuntimeNatives.install()
        trial.begin()
        val card = card(environment)
        OrtSession.SessionOptions().use { options ->
            options.setIntraOpNumThreads(2)
            options.addExecutionProvider(listOf(card), mapOf("powerPreference" to "high-performance"))
            create(options)
        }
    }
}

/**
 * What goes wrong in a graphics card's own code can end the whole program, and nothing can catch that. So [mark] is on the disk
 * from the first use until the first right answer: found there at the next start, the card is not used again. Closing Nuvio in
 * between takes it away.
 */
internal class CardTrial(val mark: File) {
    /** Asked once, before this run makes a mark of its own. */
    val endedNuvio: Boolean = mark.exists()
    private var begun = false
    private var over = false

    @Synchronized
    fun begin() {
        if (begun || over) return
        begun = true
        runCatching { mark.parentFile?.mkdirs(); mark.writeText("The graphics card is being tried.") }
        runCatching { Runtime.getRuntime().addShutdownHook(Thread { over() }) }
    }

    @Synchronized
    fun over() {
        over = true
        if (begun) mark.delete()
    }
}
