// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.ui.graphics.ImageBitmap
import coil3.Image
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext

/**
 * fork:lyric-show - whoever is in a picture of [width] x [height]. [image]: them alone, cut out of it, clear where nobody is;
 * null when nobody is clear enough. [small] is that shape again, [cols] x [rows]. [faces]: where their faces are, as shares of
 * the picture; they are looked for in a picture nobody can be cut out of as well.
 */
internal class StageCutout(val image: ImageBitmap?, small: FloatArray, val cols: Int, val rows: Int, val faces: List<FanartShowRules.Box>, val width: Int, val height: Int) {
    /** fork:third-act - the mouth of the first of the [faces], as shares of the picture; null when it is not known. */
    var mouth: androidx.compose.ui.geometry.Offset? = null
    var eyes: StageVision.Eyes? = null
    private val sums = CutoutRules.sums(small, cols, rows)

    /** How much of a part of the picture they hide. */
    fun cover(b: FanartShowRules.Box): Float = CutoutRules.cover(sums, cols, rows, b.left, b.top, b.right, b.bottom)
}

/**
 * Null: neither somebody nor a face. Slow the first time; what was found for [key] is kept on the disk. Not on the UI thread.
 */
internal expect fun cutOut(image: Image, key: String): StageCutout?

/** fork:stage-director - the light of [image], its middle cut to [aspect], in [cols] x [rows] parts, 0..1. */
internal expect fun stageAttention(image: Image): FloatArray?

internal expect fun lightOf(image: Image, cols: Int, rows: Int, aspect: Float): FloatArray?

/** fork:shot-list - nobody will draw [cut]. */
internal expect fun letGo(cut: StageCutout)

/** Whether the model is here and there is memory for it; if it is not here, it starts to come. Until then only faces are found. */
internal expect fun cutoutModelReady(): Boolean

/**
 * The last few, for the session: an artist's pictures come round again. Finding somebody takes some seconds, so it is
 * also done before a picture is shown ([StageWarm], and the Stage for its next one). One that is being looked for goes on
 * when whoever asked has gone, and is waited for, not started twice.
 */
internal object StageCutouts {
    private const val W = 1600
    private const val H = 900
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val kept = WarmStore<StageCutout?>(8, scope)

    suspend fun of(context: PlatformContext, url: String): StageCutout? = kept.of(url) {
        val result = SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(url).size(W, H).build())
        // A picture that did not come is asked for again the next time round.
        val image = (result as? SuccessResult)?.image ?: return@of null to false
        val ready = cutoutModelReady()
        try {
            cutOut(image, url) to ready
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            null to false
        }
    }

    /**
     * fork:shot-list - what is in the picture at [url], and whether that is sure. Whoever is in it is not kept in memory: their shape
     * is on the disk after this, so that [of] is quick. Null: the picture did not come.
     */
    suspend fun look(context: PlatformContext, url: String): Pair<PictureFacts, Boolean>? = withContext(Dispatchers.Default) {
        try {
            val image = (SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(url).size(W, H).build()) as? SuccessResult)?.image ?: return@withContext null
            val ready = cutoutModelReady()
            val cut = cutOut(image, url)
            try {
                val light = lightOf(image, 32, 18, 16f / 9f)?.average()?.toFloat() ?: return@withContext null
                val field = runCatching {
                    val luma = lightOf(image, StageVision.COLS, StageVision.ROWS, image.width.toFloat() / image.height)
                    luma?.let { StageVision.analyse(stageAttention(image), it) }
                }.getOrNull()
                PictureFacts(cut?.image != null, cut?.faces.orEmpty(), light,
                    if (cut?.image == null) 0f else cut.cover(FanartShowRules.Box(0f, 0f, 1f, 1f)),
                    image.width, image.height, cut?.eyes, field) to ready
            } finally {
                cut?.let(::letGo)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            null
        }
    }

    /** The light of the picture at [url] as a page of [aspect] shows it, [cols] x [rows], 0..1; null when it does not come. */
    suspend fun light(context: PlatformContext, url: String, cols: Int, rows: Int, aspect: Float): FloatArray? =
        (SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(url).size(W, H).build()) as? SuccessResult)?.image?.let { lightOf(it, cols, rows, aspect) }

    /** Whether it is known who is in the picture at [url]. */
    suspend fun ready(url: String): Boolean = kept.has(url)
}
