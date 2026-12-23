package com.nuvio.app.features.youtube.fanart

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import com.nuvio.app.features.home.fanart.FanartSettingsRepository
import com.nuvio.app.features.youtube.YouTubeChannelTab
import com.nuvio.app.features.youtube.YouTubeVideo
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat

/** fork:fanart-look - YouTube's wall, driven with keys at 1920x1080, into build/test-screenshots (fanart_tube_*.png). */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class FanartTubeRenderTest {
    private val asked = ArrayList<String>()
    private val actions = object : TubeActions {
        override fun shown(place: TubePlace) { asked += "shown ${place.key}" }
        override fun more(place: TubePlace) = Unit
        override fun play(video: YouTubeVideo, place: TubePlace, fromStart: Boolean) { asked += "play ${video.videoId} ${place.key}" }
        override fun search(words: String) = Unit
        override fun like(video: YouTubeVideo, on: Boolean) = Unit
        override fun askLiked(video: YouTubeVideo) = Unit
        override fun saveForLater(video: YouTubeVideo, on: Boolean) = Unit
        override fun saveToPlaylist(video: YouTubeVideo) = Unit
        override fun queue(video: YouTubeVideo, on: Boolean) = Unit
        override fun markWatched(video: YouTubeVideo) = Unit
        override fun comments(video: YouTubeVideo) = Unit
        override fun notThisChannel(video: YouTubeVideo) = Unit
        override fun subscribe(on: Boolean) = Unit
        override fun channelTab(tab: YouTubeChannelTab) = Unit
        override fun hideWatched(on: Boolean) = Unit
        override fun hideStreams(on: Boolean) = Unit
        override fun autoplay(on: Boolean) = Unit
        override fun refresh(place: TubePlace) = Unit
        override fun openSettings() = Unit
        override fun openProblemOnline() = Unit
    }

    @Test
    fun theFrameIsRoundTheVideoInFocusAndTheBarSaysHowFarItWasWatched() {
        val light = FanartSettingsRepository.state.value.light
        FanartSettingsRepository.setLight(false)
        val videos = (0 until 8).map { YouTubeVideo("id$it", "Video $it", "Channel", "1K views • 2 days ago", "12:00", null, if (it == 3) 50 else 0) }
        val state = FanartTubeState(TubePlace.New)
        val scene = ImageComposeScene(1920, 1080, Density(1f)) { FanartTube(state, TubeModel(new = TubeFeed(videos, loaded = true)), actions) }
        try {
            var clock = 0L
            fun run(frames: Int) = repeat(frames) {
                clock += 40_000_000L
                scene.render(clock).close()
                Thread.sleep(10)
            }
            fun press(key: Key) {
                scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
                scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
                run(30)
            }
            run(30)
            press(Key.DirectionRight)
            val image = scene.render(clock)
            val shot = Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
            image.encodeToData(EncodedImageFormat.PNG)?.let { data ->
                runCatching { File(File("build/test-screenshots").apply { mkdirs() }, "fanart_tube_wall.png").writeBytes(data.bytes) }
                data.close()
            }
            image.close()
            fun pink(x: IntRange, y: IntRange): Int {
                var n = 0
                for (py in y step 2) for (px in x step 2) shot.getColor(px, py).let { if ((it shr 16 and 0xFF) > 230 && (it shr 8 and 0xFF) < 120 && (it and 0xFF) < 150) n++ }
                return n
            }
            assertTrue(pink(671..678, 190..504) > 400, "no frame at the left of the second video")
            assertEquals(0, pink(690..1230, 200..490), "the frame covers the picture")
            assertEquals(0, pink(40..640, 170..520), "a frame round the first video")
            assertTrue(pink(60..338, 899..909) > 600, "no bar on the video that is half watched")
            assertEquals(0, pink(344..620, 880..912), "the bar is longer than half")
            shot.close()
            press(Key.Enter)
            assertEquals(listOf("shown new", "play id1 new"), asked)
        } finally {
            scene.close()
            FanartSettingsRepository.setLight(light)
        }
    }
}
