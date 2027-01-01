package com.nuvio.app.features.music

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.features.music.library.isClipOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * A small, local readout for Spyder Desktop. Media keys continue to use the native media-session
 * owner; the passive music surface must not claim it. Nothing is uploaded. The readout stores only
 * the current tune (not playback URLs, artwork or credentials), and expires if this app crashes.
 */
internal actual fun watchSpyderMusicReadout(player: MusicPlayer) {
    if (!System.getProperty("os.name").orEmpty().startsWith("Windows", ignoreCase = true)) return
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        val path = DesktopStorage.rootDir.resolve("nuvio_spyder_music.json")
        val writer = SpyderMusicReadout(path)
        var lastPosition = -1L
        var lastLoad = -1L
        var movedAt = 0L
        while (true) {
            val now = System.currentTimeMillis()
            val state = player.state.value
            val track = state.track
            // isPlaying is the user's intent. Require recent progress as well, so a stalled
            // media source is not reported as music actually playing.
            if (state.loadId != lastLoad || !state.isPlaying) movedAt = 0L
            else if (state.positionMs != lastPosition) movedAt = now
            lastLoad = state.loadId
            lastPosition = state.positionMs
            val artist = track?.artists?.firstOrNull()?.name ?: state.album?.artists?.firstOrNull()?.name
            val tune = if (state.isPlaying && state.source != null && now - movedAt in 0..5_000L &&
                !state.isClipOf(MusicPlayback.clip.value) &&
                !track?.title.isNullOrBlank() && !artist.isNullOrBlank()) {
                SpyderMusicReadout.Tune(track!!.title.take(256), artist!!.take(256), state.positionMs, state.durationMs)
            } else null
            writer.update(tune, now)
            delay(1_000)
        }
    }
}

internal class SpyderMusicReadout(private val path: Path) {
    data class Tune(val title: String, val artist: String, val positionMs: Long, val durationMs: Long)
    private var last: Tune? = null
    private var at = 0L
    private var initialized = false

    /** Write immediately on a track change, a seek, or a pause; tiny heartbeat every ten seconds. */
    fun update(tune: Tune?, now: Long) {
        if (tune == null) {
            if (initialized && last == null) return
            runCatching { Files.deleteIfExists(path) }.onSuccess { initialized = true; last = null }
            return
        }
        val before = last
        val drift = before?.let { kotlin.math.abs(tune.positionMs - (it.positionMs + (now - at))) } ?: 0L
        if (before != null && tune.title == before.title && tune.artist == before.artist &&
            tune.durationMs == before.durationMs && now - at in 0 until 10_000L && drift < 4_000L) return
        val body = buildJsonObject {
            put("version", 1)
            put("atMs", now)
            put("title", tune.title)
            put("artist", tune.artist)
            put("positionMs", tune.positionMs.coerceAtLeast(0))
            put("durationMs", tune.durationMs.coerceAtLeast(0))
        }.toString()
        runCatching {
            val tmp = path.resolveSibling(path.fileName.toString() + ".tmp")
            try {
                Files.writeString(tmp, body)
                try { Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING) }
                catch (_: java.nio.file.AtomicMoveNotSupportedException) { Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING) }
            } finally { Files.deleteIfExists(tmp) }
        }.onSuccess { initialized = true; last = tune; at = now }
    }
}
