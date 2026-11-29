package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium, not in UmbraProjects. See CLAUDE.md.

import co.touchlab.kermit.Logger
import com.nuvio.app.features.player.desktop.NativePlayerController
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.max

/**
 * fork:auditorium screen-light - the pre-show trailer's picture, for the hall's light. No native change: mpv's own
 * `screenshot-to-file <file> video` through the bridge's existing mpvCommand, with mpv's `async` prefix so the call
 * returns at once and mpv encodes the frame on its own thread (the bridge holds its mpv lock only for the call itself).
 * The file asked for on one call is read on the next (~250 ms later), decoded subsampled (~1/30th each way) with
 * ImageIO, boxed down to the 6x3 grid and deleted. Cost, four times a second: one frame read back and JPEG-encoded by
 * mpv (~10-30 ms of mpv's worker at 1080p) and one small decode here on a background thread (~5-15 ms). Nothing on the
 * UI thread. If mpv refuses the command (an older bridge), it stops asking for that trailer.
 */
internal actual object ScreenFrameGrabber {
    private val log = Logger.withTag("AuditoriumScreenLight")

    /** Set by the pre-show's trailer surface (HomeHeroTrailerSurface.desktop.kt) while it is composed. */
    @Volatile
    var trailer: NativePlayerController? = null

    private val lock = Any()
    private var pending: File? = null
    private var pendingFor: NativePlayerController? = null
    private var failuresFor: NativePlayerController? = null
    private var failures = 0
    private var seq = 0

    /** A trailer that refuses this many asks in a row (about ten seconds) is not asked again. */
    private const val MAX_FAILURES = 40

    /** The decoded picture is subsampled to about this many pixels across. */
    private const val DECODE_WIDTH = 64

    private val dir: File by lazy {
        File(System.getProperty("java.io.tmpdir"), "nuvio-screen-light").apply { mkdirs() }
    }

    actual fun hasTrailer(): Boolean = trailer != null

    actual fun grab(): FloatArray? = synchronized(lock) {
        val controller = trailer
        if (controller == null) {
            dropPending()
            return@synchronized null
        }
        var cells: FloatArray? = null
        val asked = pending
        if (asked != null && pendingFor === controller) {
            if (asked.isFile && asked.length() > 0L) cells = read(asked)
            asked.delete()
            pending = null
            pendingFor = null
        } else {
            dropPending()
        }
        if (failuresFor !== controller) {
            failuresFor = controller
            failures = 0
        }
        if (failures < MAX_FAILURES) {
            val next = File(dir, "frame-${seq++ and 3}.jpg")
            next.delete()
            val result = controller.runMpvCommand(arrayOf("async", "screenshot-to-file", next.absolutePath, "video"))
            if (result >= 0) {
                pending = next
                pendingFor = controller
                failures = 0
            } else if (result < -1) {
                // -1 is "no player yet" (the surface still attaching); below that mpv refused the command.
                failures++
                if (failures == MAX_FAILURES) log.w { "mpv refused screenshot-to-file ($result); the hall stops sampling this trailer" }
            }
        }
        cells
    }

    actual fun reset() {
        synchronized(lock) { dropPending() }
    }

    private fun dropPending() {
        pending?.delete()
        pending = null
        pendingFor = null
    }

    /** The JPEG at [file] as grid cells; null when it cannot be read (still being written, say). */
    private fun read(file: File): FloatArray? = runCatching {
        val input = ImageIO.createImageInputStream(file) ?: return@runCatching null
        input.use { stream ->
            val readers = ImageIO.getImageReaders(stream)
            if (!readers.hasNext()) return@runCatching null
            val reader = readers.next()
            try {
                reader.input = stream
                val width = reader.getWidth(0)
                val height = reader.getHeight(0)
                if (width <= 0 || height <= 0) return@runCatching null
                val step = max(1, width / DECODE_WIDTH)
                val param = reader.defaultReadParam
                param.setSourceSubsampling(step, step, 0, 0)
                val image = reader.read(0, param)
                val w = image.width
                val h = image.height
                val argb = image.getRGB(0, 0, w, h, null, 0, w)
                ScreenLightRules.cells(argb, w, h)
            } finally {
                reader.dispose()
            }
        }
    }.getOrNull()
}
