// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.core.storage.DesktopStorage
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream

/**
 * fork:lyric-show - the shapes that were found, one small file for each picture, so that a picture is looked at once and not
 * once for every start of the app. "Nobody" is kept too. After a change of the model or its rules, raise [VERSION].
 */
internal object CutoutDisk {
    private const val MAGIC = 0x4E425348
    private const val VERSION = 1
    private const val MOST = 1500

    private val directory: File by lazy { (System.getProperty("nuvio.cutout.cache")?.let(::File) ?: DesktopStorage.rootDir.resolve("cache").resolve("stage-cutouts").toFile()).also { it.mkdirs() } }

    private fun file(key: String) = File(directory, MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }.take(40))

    /** Null: not known. Empty: nobody. */
    fun read(key: String, w: Int, h: Int): FloatArray? = runCatching {
        val file = file(key).takeIf { it.isFile } ?: return null
        DataInputStream(InflaterInputStream(file.inputStream().buffered())).use { input ->
            if (input.readInt() != MAGIC || input.readInt() != VERSION || input.readInt() != w || input.readInt() != h) return null
            if (!input.readBoolean()) return FloatArray(0)
            val bytes = ByteArray(w * h).also(input::readFully)
            FloatArray(w * h) { (bytes[it].toInt() and 0xFF) / 255f }
        }
    }.getOrNull()

    fun write(key: String, w: Int, h: Int, shape: FloatArray?) {
        runCatching {
            val file = file(key)
            val part = File(directory, file.name + ".part")
            DataOutputStream(DeflaterOutputStream(part.outputStream().buffered())).use { out ->
                out.writeInt(MAGIC)
                out.writeInt(VERSION)
                out.writeInt(w)
                out.writeInt(h)
                out.writeBoolean(shape != null)
                if (shape != null) out.write(ByteArray(shape.size) { (shape[it] * 255f + 0.5f).toInt().toByte() })
            }
            Files.move(part.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            val all = directory.listFiles().orEmpty()
            if (all.size > MOST) all.sortedBy { it.lastModified() }.take(all.size - MOST + 100).forEach { it.delete() }
        }
    }
}
