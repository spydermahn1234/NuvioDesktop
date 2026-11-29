package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd, not in UmbraProjects. See CLAUDE.md.

import co.touchlab.kermit.Logger
import com.nuvio.app.features.player.desktop.DESKTOP_PLAYBACK_FALLBACK_USER_AGENT
import com.nuvio.app.features.player.desktop.NativePlayerBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

private val earLog = Logger.withTag("AuditoriumEar")

/**
 * fork:auditorium reactions - the hall's ears. While a hall pre-show with reactions on plays
 * ([AuditoriumListening.wanted]), each trailer's audio is decoded ahead of where it plays by a throwaway headless mpv
 * on its own connection ([NativePlayerBridge.decodeAudioUrl], as LoudnessAhead measures music), 8 kHz mono, into a
 * level per 20 ms. The trailer surface's poll loop calls [tick] with where playback is, and the levels it has passed
 * go to [AuditoriumListening.hear].
 *
 * Read-only on purpose: the playing trailer's mpv is never touched (no audio filter added, no property set), so its
 * audio output is never reconfigured (Nick's HDMI amp drops out when it is). The cost is a second download of the
 * trailer's audio, a few MB. A stream it cannot read (an HLS manifest, a refused URL, macOS's bridge) just means no
 * reactions for that trailer.
 */
internal object AuditoriumEar {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private class Envelope(val key: String) {
        val levels = FloatArray(MAX_FRAMES)
        @Volatile var decoded = 0
    }

    // Only touched from tick (the surface's poll loop, one at a time).
    private var envelope: Envelope? = null
    private var job: Job? = null
    private var fed = 0

    /**
     * From HomeHeroTrailerSurface's poll loop, pre-show items only: [positionMs] of [sourceUrl] is playing now
     * ([moving]: playing and revealed). Cheap: a few frames' levels a call.
     */
    fun tick(
        sourceUrl: String,
        sourceAudioUrl: String?,
        headers: Map<String, String>,
        positionMs: Long,
        durationMs: Long,
        moving: Boolean,
    ) {
        if (!AuditoriumListening.wanted.value) {
            if (job != null || envelope != null) stop()
            return
        }
        var env = envelope
        if (env == null || env.key != sourceUrl) {
            stop()
            env = Envelope(sourceUrl)
            envelope = env
            fed = (positionMs / CrowdReactionDetector.HOP_MS).toInt().coerceAtLeast(0)
            AuditoriumListening.begin()
            val url = (sourceAudioUrl?.takeIf { it.isNotBlank() } ?: sourceUrl).takeIf { it.isNotBlank() }
            if (url != null && "/manifest/" !in url && ".m3u8" !in url) {
                job = scope.launch { decodeAll(env, url, headerLines(headers)) }
            }
        }
        if (!moving) return
        // Not the last moments: the pre-show fades each item out, and the decode's end is silence.
        if (durationMs > 0L && positionMs > durationMs - END_GUARD_MS) return
        val target = (positionMs / CrowdReactionDetector.HOP_MS).toInt().coerceIn(0, MAX_FRAMES)
        if (target < fed) {
            // Went back (a re-open after a 403): start the history again from here.
            fed = target
            AuditoriumListening.skip()
            return
        }
        val have = env.decoded
        if (target > have) {
            // The decode is behind playback: what has played unheard is gone; carry on from here once it catches up.
            if (fed < target) {
                fed = target
                AuditoriumListening.skip()
            }
            return
        }
        // A long gap since the last tick (a hitch) is skipped rather than replayed in a burst.
        if (target - fed > MAX_CATCH_UP_FRAMES) {
            fed = target
            AuditoriumListening.skip()
            return
        }
        while (fed < target) {
            AuditoriumListening.hear(env.levels[fed])
            fed++
        }
    }

    private fun stop() {
        job?.cancel()
        job = null
        envelope = null
        fed = 0
    }

    private suspend fun decodeAll(env: Envelope, url: String, headerLines: Array<String>) {
        val directory = File(System.getProperty("java.io.tmpdir"), "nuvio-autosync").apply { mkdirs() }
        var at = 0.0
        var failures = 0
        var carry = FloatArray(0)
        try {
            while (currentCoroutineContext().isActive && AuditoriumListening.wanted.value && env.decoded < MAX_FRAMES) {
                val file = File.createTempFile("ear-", ".f32", directory)
                val result: Int
                val samples: FloatArray
                try {
                    result = NativePlayerBridge.decodeAudioUrl(url, headerLines, at, WINDOW_SECONDS, SAMPLE_RATE, 1, file.absolutePath)
                    samples = if (file.length() >= 4) {
                        val buffer = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                        FloatArray(buffer.remaining()).also(buffer::get)
                    } else {
                        FloatArray(0)
                    }
                } finally {
                    file.delete()
                }
                // 0: read to the window's end or the file's; -1: the native time limit, and what was written is real.
                if ((result != 0 && result != -1) || samples.isEmpty()) {
                    if (result == 0) break
                    if (++failures > RETRIES) {
                        earLog.w { "could not read the trailer's audio at ${at.toInt()}s ($result); no reactions after it" }
                        break
                    }
                    delay(RETRY_DELAY_MS * failures)
                    continue
                }
                failures = 0
                val all = if (carry.isEmpty()) samples else carry + samples
                var i = 0
                var frames = env.decoded
                while (i + FRAME_SAMPLES <= all.size && frames < MAX_FRAMES) {
                    env.levels[frames] = CrowdReactionDetector.rmsDb(all, i, i + FRAME_SAMPLES)
                    frames++
                    i += FRAME_SAMPLES
                }
                carry = all.copyOfRange(i, all.size)
                env.decoded = frames
                val got = samples.size.toDouble() / SAMPLE_RATE
                at += got
                if (result == 0 && got < WINDOW_SECONDS - 0.5) break
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // UnsatisfiedLinkError on a bridge without the decode (macOS, an older build).
            earLog.w { "listening failed: ${e.message}" }
        }
    }

    private fun headerLines(headers: Map<String, String>): Array<String> {
        val withAgent = if (headers.keys.any { it.trim().equals("User-Agent", ignoreCase = true) }) headers
        else headers + ("User-Agent" to DESKTOP_PLAYBACK_FALLBACK_USER_AGENT)
        return withAgent.mapNotNull { (name, value) ->
            "${name.trim()}: ${value.trim()}".takeIf { name.isNotBlank() && value.isNotBlank() }
        }.toTypedArray()
    }

    private const val SAMPLE_RATE = 8_000
    private const val FRAME_SAMPLES = SAMPLE_RATE * CrowdReactionDetector.HOP_MS / 1000
    private const val WINDOW_SECONDS = 15.0
    /** Ten minutes of 20 ms frames: longer than any pre-show item. */
    private const val MAX_FRAMES = 30_000
    private const val END_GUARD_MS = 1_500L
    private const val MAX_CATCH_UP_FRAMES = 25
    private const val RETRIES = 2
    private const val RETRY_DELAY_MS = 1_500L
}
