package com.nuvio.app.features.lights.filmhooks
// FORK (Spyder): Nick's film hooks, not in UmbraProjects. See CLAUDE.md.

import co.touchlab.kermit.Logger
import com.nuvio.app.core.storage.DesktopStorage
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.Executors

/** The socket a broadcast goes through; tests pass a fake. */
internal interface FilmHookSocket {
    fun send(packet: DatagramPacket)
    fun close()
}

private class UdpFilmHookSocket : FilmHookSocket {
    private val socket = DatagramSocket().apply { broadcast = true }
    override fun send(packet: DatagramPacket) = socket.send(packet)
    override fun close() = socket.close()
}

/** Sends a line [FilmHookRules.REPEATS] times, [FilmHookRules.REPEAT_GAP_MS] apart, to the LAN broadcast address. */
internal class FilmHookBroadcast(
    private val open: () -> FilmHookSocket,
    private val pause: (Long) -> Unit,
) {
    fun send(line: String) {
        val bytes = line.encodeToByteArray()
        var opened: FilmHookSocket? = null
        try {
            val socket = open()
            opened = socket
            val address = InetAddress.getByName(FilmHookRules.BROADCAST)
            for (i in 0 until FilmHookRules.REPEATS) {
                if (i > 0) pause(FilmHookRules.REPEAT_GAP_MS)
                socket.send(DatagramPacket(bytes, bytes.size, address, FilmHookRules.PORT))
            }
        } catch (e: Exception) {
            Logger.withTag("FilmHooks").w(e) { "could not send: $line" }
        } finally {
            runCatching { opened?.close() }
        }
    }
}

internal actual object FilmHookSender {
    private val broadcast = FilmHookBroadcast(open = { UdpFilmHookSocket() }, pause = { Thread.sleep(it) })

    // One daemon thread: lines go out in order and the repeats' pauses never hold up the caller.
    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "film-hooks").apply { isDaemon = true }
    }

    actual fun send(line: String) {
        worker.execute { broadcast.send(line) }
    }
}

/** fork:film-hooks - loads and keeps the settings (store `nuvio_film_hooks`, key `settings`). Started in Main.kt. */
object FilmHooksDesktop {
    fun start() {
        // Off the UI thread: a store's first open can block for seconds on this PC (see DesktopStorage.preload).
        Thread({
            val store = DesktopStorage.store("nuvio_film_hooks")
            FilmHookSettingsRepository.load(store.getString("settings"))
            FilmHookSettingsRepository.persist = { store.putString("settings", it) }
        }, "film-hooks-settings").apply { isDaemon = true }.start()
    }
}
