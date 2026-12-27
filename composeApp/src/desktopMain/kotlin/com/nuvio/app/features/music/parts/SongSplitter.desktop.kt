// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.parts

import co.touchlab.kermit.Logger
import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.features.music.visualiser.Resampler
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val log = Logger.withTag("SongParts")

internal actual fun songPartsReady(): Boolean = PartsModel.ready()

/** fork:the-band - how loud the parts of a song are, kept as the track maps are: a song is taken apart once. */
internal object PartsBook {
    private const val MOST = 500
    private val directory: File by lazy { DesktopStorage.rootDir.resolve("music-parts").toFile().apply { mkdirs() } }
    internal fun name(key: String): String = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }

    fun get(key: String): SongParts? = runCatching {
        val file = File(directory, name(key)).takeIf { it.isFile } ?: return null
        file.setLastModified(System.currentTimeMillis())
        decodeSongParts(InflaterInputStream(file.inputStream().buffered()).use { it.readBytes() })
    }.getOrNull()

    fun put(key: String, parts: SongParts) {
        runCatching {
            val file = File(directory, name(key))
            val part = File(file.path + ".part")
            DeflaterOutputStream(part.outputStream().buffered(), Deflater(Deflater.BEST_SPEED)).use { it.write(encodeSongParts(parts)) }
            if (!part.renameTo(file)) { file.delete(); part.renameTo(file) }
            val all = directory.listFiles().orEmpty()
            if (all.size > MOST) all.sortedBy { it.lastModified() }.take(all.size - MOST + 20).forEach { it.delete() }
        }.onFailure { log.w { "The parts of a song were not kept: ${it.message}" } }
    }
}

/**
 * fork:the-band - the parts of the last few songs as sound, to be played alone: some 170 MB a song, so only [MOST] of them.
 * All but the voice is one file too.
 */
internal object PartsAudio {
    private const val MOST = 3
    private val directory: File by lazy { DesktopStorage.rootDir.resolve("cache").resolve("song-parts").toFile().apply { mkdirs() } }
    private fun of(key: String) = File(directory, PartsBook.name(key))

    fun file(key: String, what: Heard): File? = File(of(key), "${what.name}.wav").takeIf { it.isFile && File(of(key), DONE).isFile }
    fun has(key: String): Boolean = File(of(key), DONE).isFile
    private const val DONE = "whole"

    /** Writes them as they come; without [finish] nothing of it is left. */
    class Writer(key: String) {
        private val folder = of(key).also { it.deleteRecursively(); it.mkdirs() }
        private val files = listOf(Heard.NoVoice, Heard.Voice, Heard.Drums, Heard.Bass).associateWith { RandomAccessFile(File(folder, "${it.name}.wav"), "rw").apply { write(ByteArray(44)) } }
        private var samples = 0L

        fun add(parts: Array<FloatArray>, count: Int) {
            for ((what, file) in files) {
                val out = ByteArray(count * 4)
                for (i in 0 until count) for (side in 0..1) {
                    val v = when (what) {
                        Heard.Voice -> parts[Part.Voice.ordinal * 2 + side][i]
                        Heard.Drums -> parts[Part.Drums.ordinal * 2 + side][i]
                        Heard.Bass -> parts[Part.Bass.ordinal * 2 + side][i]
                        else -> parts[Part.Drums.ordinal * 2 + side][i] + parts[Part.Bass.ordinal * 2 + side][i] + parts[Part.Others.ordinal * 2 + side][i]
                    }
                    val s = (v * 32_767f).toInt().coerceIn(-32_768, 32_767)
                    out[i * 4 + side * 2] = s.toByte()
                    out[i * 4 + side * 2 + 1] = (s shr 8).toByte()
                }
                file.write(out)
            }
            samples += count
        }

        fun finish() {
            for (f in files.values) {
                val bytes = (samples * 4).toInt()
                val head = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                head.put("RIFF".toByteArray()).putInt(36 + bytes).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(2)
                    .putInt(PartsSpectrum.RATE).putInt(PartsSpectrum.RATE * 4).putShort(4).putShort(16).put("data".toByteArray()).putInt(bytes)
                f.seek(0)
                f.write(head.array())
                f.close()
            }
            File(folder, DONE).createNewFile()
            // One that is playing cannot be deleted on Windows; it goes the next time.
            directory.listFiles().orEmpty().sortedByDescending { it.lastModified() }.drop(MOST).forEach { it.deleteRecursively() }
        }

        fun drop() {
            files.values.forEach { runCatching { it.close() } }
            folder.deleteRecursively()
        }
    }
}

/**
 * fork:the-band - takes one song apart while its sound is read for the track map: [add] what has been read, [end] when that is all,
 * and [run] beside it. What is known is given to [onParts] every few seconds of the song, so the show follows from the first of them.
 */
internal class SongSplitter(private val key: String, private val onParts: suspend (SongParts) -> Unit) {
    /** One piece of sound, or null: that was all. */
    private val sound = Channel<FloatArray?>(Channel.UNLIMITED)

    fun add(stereo: FloatArray) { sound.trySend(stereo) }
    fun end() { sound.trySend(null) }
    /** The sound could not be read to its end: what there is counts for this play, and is not kept. */
    fun cancel() { sound.close() }

    suspend fun run(sourceRate: Int): Boolean = LOCK.withLock {
        withContext(Dispatchers.Default) {
            val model = PartsModel.load() ?: return@withContext false
            val writer = runCatching { PartsAudio.Writer(key) }.getOrNull()
            var kept = false
            val since = System.currentTimeMillis()
            try {
                val size = PartsSpectrum.SIZE
                val sides = Array(2) { Resampler(sourceRate, PartsSpectrum.RATE) }
                var left = FloatArray(size * 2)
                var right = FloatArray(size * 2)
                var have = 0
                var total = 0L
                var given = 0L
                val join = PartsJoin()
                val meter = PartsMeter()
                fun push(l: FloatArray, r: FloatArray) {
                    val n = minOf(l.size, r.size)
                    if (have + n > left.size) { left = left.copyOf(maxOf(left.size * 2, have + n)); right = right.copyOf(left.size) }
                    l.copyInto(left, have, 0, n)
                    r.copyInto(right, have, 0, n)
                    have += n
                    total += n
                }
                var checked = false
                suspend fun piece(last: Boolean) {
                    currentCoroutineContext().ensureActive()
                    val apart = model.split(left.copyOf(size), right.copyOf(size))
                    // All parts together are the song again. When they are not, the graphics card counts wrongly.
                    if (!checked) {
                        var off = 0.0
                        var all = 0.0
                        for (i in 0 until size step 7) { off += kotlin.math.abs(apart[0][i] + apart[2][i] + apart[4][i] + apart[6][i] - left[i]); all += kotlin.math.abs(left[i]) }
                        if (all / (size / 7) > 0.01) {
                            checked = true
                            log.i { "The parts together are ${"%.3f".format(java.util.Locale.ROOT, off / all)} off the song" }
                            check(off / all < 0.35) { "The parts are not the song: ${off / all}" }
                            GraphicsCard.worked()
                        }
                    }
                    val out = join.add(apart, last)
                    val n = minOf(out[0].size.toLong(), total - given).toInt()
                    if (n > 0) { meter.add(out, n); writer?.add(out, n); given += n }
                    val step = minOf(PartsSpectrum.STEP, have)
                    left.copyInto(left, 0, step, have)
                    right.copyInto(right, 0, step, have)
                    left.fill(0f, have - step, have)
                    right.fill(0f, have - step, have)
                    have -= step
                    if (!last) onParts(meter.parts(complete = false))
                }
                for (stereo in sound) {
                    if (stereo == null) { kept = true; break }
                    push(sides[0].push(FloatArray(stereo.size / 2) { stereo[it * 2] }), sides[1].push(FloatArray(stereo.size / 2) { stereo[it * 2 + 1] }))
                    while (have >= size) piece(last = false)
                }
                if (!kept || total == 0L) return@withContext false
                push(sides[0].finish(), sides[1].finish())
                while (have > size) piece(last = false)
                piece(last = true)
                val parts = meter.parts(complete = true)
                withContext(Dispatchers.IO) { PartsBook.put(key, parts); writer?.finish() }
                log.i { "$key: ${total / PartsSpectrum.RATE} s taken apart in ${(System.currentTimeMillis() - since) / 1_000} s" }
                onParts(parts)
                true
            } catch (error: Throwable) {
                kept = false
                if (error is kotlinx.coroutines.CancellationException) throw error
                log.w(error) { "$key could not be taken apart" }
                GraphicsCard.failed()
                false
            } finally {
                model.close()
                if (!kept) writer?.drop()
            }
        }
    }

    private companion object {
        /** One song at a time on the card. */
        val LOCK = Mutex()
    }
}
