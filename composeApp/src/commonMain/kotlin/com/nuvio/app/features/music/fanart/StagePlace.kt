// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import coil3.Image
import coil3.PlatformContext
import coil3.compose.LocalPlatformContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongSection
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay

/*
 * fork:stage-place - the artist's picture as a place (Nick, Dec 27 2026: "Into the picture"). A small model says once how far
 * away every part of a picture is; then the camera goes into it during a verse, and what is near moves more than what is
 * far. Where the camera is comes from the place in the song alone, like everything in the show.
 */

/**
 * Where the camera is: [push] into the picture (0: the picture as it is), and off to the side in units of the page. It goes towards a point
 * [toX], [toY] beside the middle of the page (fork:director-camera): what is there stays where it is.
 */
internal data class StageCamera(val push: Float, val x: Float, val y: Float, val toX: Float = 0f, val toY: Float = 0f,
    /** fork:solo-page - how much the wall and whoever stands in front of it come nearer by themselves: the bass and the drums. */
    val far: Float = 0f, val near: Float = 0f) {
    fun part(share: Float) = copy(push = push * share, x = x * share + 0f, y = y * share + 0f)

    companion object {
        val STILL = StageCamera(0f, 0f, 0f)
        private const val FAR = 0.1f
        private const val LONG_MS = 26_000f
        private const val CHANGE_MS = 1_400f

        /** Into the picture through a verse, nearly still in a chorus, and back slowly where nobody sings. */
        private fun push(p: SongSection, atMs: Long): Float {
            val t = ((atMs - p.startMs) / LONG_MS).coerceAtLeast(0f)
            // To and fro in a part longer than one way: never a stop, never a jump.
            val way = if (t.toInt() % 2 == 0) t % 1f else 1f - t % 1f
            return when (p.kind) {
                SectionKind.Chorus -> 0.03f
                SectionKind.Verse -> 0.015f + FAR * FanartDirector.smooth(way)
                else -> 0.02f + FAR * 0.6f * FanartDirector.smooth(way)
            }
        }

        fun at(parts: List<SongSection>, atMs: Long): StageCamera {
            val i = parts.indexOfLast { atMs >= it.startMs }
            val here = parts.getOrNull(i) ?: SongSection(0L, Long.MAX_VALUE, SectionKind.Verse)
            val now = push(here, atMs)
            val before = parts.getOrNull(i - 1)?.let { push(it, here.startMs) } ?: 0f
            val s = atMs / 1_000f
            return StageCamera(before + (now - before) * FanartDirector.smooth((atMs - here.startMs) / CHANGE_MS), 26f * sin(s / 7f), 9f * sin(s / 11f))
        }
    }
}

/** One picture with its depth. */
internal interface StagePlace {
    val url: String

    /** The page of [tall] filled with the picture, which lies on it in [frame], seen from [camera]. */
    fun picture(camera: StageCamera, tall: Float, frame: PictureFrame, look: PlaceLook): Brush

    /** The same for whoever was cut out of it, so that they stay on themselves. */
    fun people(cut: StageCutout, camera: StageCamera, tall: Float, frame: PictureFrame, look: PlaceLook): Brush?

    /** fork:words-inside - for something that stands at [depth] in the picture: where it is seen, where its shadow falls, where its light does. */
    fun mask(camera: StageCamera, tall: Float, frame: PictureFrame, depth: Float, kind: PlaceMask): Brush

    /** The middle depth of a part of the picture (as shares of it), 0 the furthest and 1 the nearest. */
    fun depth(part: FanartShowRules.Box): Float

    /** How much of a part is nearer than [than], 0..1. */
    fun nearer(part: FanartShowRules.Box, than: Float): Float
}

internal enum class PlaceMask { Seen, Shadow, Glow }

/** fork:stage-light - how bright the picture is, how much of its colour is gone, the light on it and the rings that go through it in [accent]. */
internal data class PlaceLook(val bright: Float = 1f, val gray: Float = 0f, val light: StageLight? = null, val rings: List<Float> = emptyList(), val ringed: Float = 0f, val accent: Color = Color.White, val focusAmount: Float = 0f, val focusDepth: Float = 0f)

/** Slow the first time; the depth is kept on the disk. Null: the model is not here yet, or the picture could not be read. */
internal expect fun placeOf(image: Image, url: String): StagePlace?

internal object StagePlaces {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val kept = WarmStore<StagePlace?>(4, scope)

    suspend fun of(context: PlatformContext, url: String): StagePlace? = kept.of(url) {
        val image = (SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(url).size(1920, 1080).build()) as? SuccessResult)?.image
        val place = image?.let { runCatching { placeOf(it, url) }.getOrNull() }
        // Without an answer it is asked for again the next time round: the model may have come by then.
        place to (place != null)
    }
}

/** The place on the Stage: [there] how much of it is seen over the flat picture, [moves] how far the camera may go. */
internal class ShownPlace {
    var place by mutableStateOf<StagePlace?>(null)
    /** How the picture lies on the page. */
    var frame by mutableStateOf(PictureFrame.NONE)
    val there = Animatable(0f)
    val moves = Animatable(0f)
}

/** The picture under it has settled by then. */
private const val SETTLED_MS = 2_600L
private const val AGAIN_MS = 20_000L

@Composable
internal fun rememberStagePlace(url: String?, frame: PictureFrame = PictureFrame.NONE): ShownPlace {
    val state = remember { ShownPlace() }
    val context = LocalPlatformContext.current
    LaunchedEffect(url, frame) {
        if (url != null && state.place?.url == url) {
            state.frame = frame
            return@LaunchedEffect
        }
        val since = System.currentTimeMillis()
        if (state.place != null && state.place?.url != url) {
            // The next picture is under it already, and comes through.
            state.there.animateTo(0f, tween(FanartMotion.ART_FADE_MS))
            state.place = null
            state.moves.snapTo(0f)
        }
        if (url == null) return@LaunchedEffect
        delay(500)
        // The first time the model has to come first.
        var found = StagePlaces.of(context, url)
        while (found == null) {
            delay(AGAIN_MS)
            found = StagePlaces.of(context, url)
        }
        delay(SETTLED_MS - (System.currentTimeMillis() - since))
        // Seen from where the camera stands still it is the same picture, so nothing shows when it comes.
        state.frame = frame
        state.place = found
        state.there.snapTo(1f)
        state.moves.animateTo(1f, tween(4_000))
    }
    return state
}
