// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image

internal actual suspend fun savePicture(image: ImageBitmap, name: String): String? = withContext(Dispatchers.IO) {
    runCatching {
        val home = System.getProperty("nuvio.test.pictures") ?: File(System.getProperty("user.home").orEmpty(), "Pictures").path
        val file = File(File(home, "Nuvio").apply { mkdirs() }, name)
        val bytes = Image.makeFromBitmap(image.asSkiaBitmap()).use { it.encodeToData(EncodedImageFormat.PNG)!!.bytes }
        file.writeBytes(bytes)
        file.path
    }.getOrNull()
}
