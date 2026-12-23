// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.ui.graphics.ImageBitmap
import coil3.Image
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * fork:lyric-show - whoever is in a picture, cut out of it: [image] has the picture's own shape, clear where nobody is.
 * [small] is the shape again, [cols] x [rows], to ask what a word would hide behind.
 */
internal class StageCutout(val image: ImageBitmap, val small: FloatArray, val cols: Int, val rows: Int)

/** The model that finds what a picture is of is the one that frames Home's backdrops. Null: nobody clear enough. Slow; not on the UI thread. */
internal expect fun cutOut(image: Image): StageCutout?

/** The last few, for the session: an artist's pictures come round again. UI coroutines only. */
internal object StageCutouts {
    private const val KEPT = 4
    private const val W = 1600
    private const val H = 900
    private val kept = LinkedHashMap<String, StageCutout?>()

    suspend fun of(context: PlatformContext, url: String): StageCutout? {
        if (url in kept) return kept.remove(url).also { kept[url] = it }
        val found = try {
            withContext(Dispatchers.Default) {
                val result = SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(url).size(W, H).build())
                // A picture that did not come is asked for again the next time round.
                val image = (result as? SuccessResult)?.image ?: return@withContext null to false
                cutOut(image) to true
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            null to true
        }
        if (found.second) {
            kept[url] = found.first
            while (kept.size > KEPT) kept.remove(kept.keys.first())
        }
        return found.first
    }
}
