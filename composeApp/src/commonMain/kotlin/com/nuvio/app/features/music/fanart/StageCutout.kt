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
 * fork:lyric-show - whoever is in a picture of [width] x [height]. [image]: them alone, cut out of it, clear where nobody is;
 * null when nobody is clear enough. [small] is that shape again, [cols] x [rows]. [faces]: where their faces are, as shares of
 * the picture; they are looked for in a picture nobody can be cut out of as well.
 */
internal class StageCutout(val image: ImageBitmap?, small: FloatArray, val cols: Int, val rows: Int, val faces: List<FanartShowRules.Box>, val width: Int, val height: Int) {
    private val sums = CutoutRules.sums(small, cols, rows)

    /** How much of a part of the picture they hide. */
    fun cover(b: FanartShowRules.Box): Float = CutoutRules.cover(sums, cols, rows, b.left, b.top, b.right, b.bottom)
}

/** The model that finds what a picture is of is the one that frames Home's backdrops. Null: neither somebody nor a face. Slow; not on the UI thread. */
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
