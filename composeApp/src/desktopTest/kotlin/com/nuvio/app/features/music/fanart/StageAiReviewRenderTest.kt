package com.nuvio.app.features.music.fanart

import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.unit.Density
import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.Bitmap
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The preview's consent action stays visible on the actual Stage virtual viewport. No network or player calls. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class StageAiReviewRenderTest {
    @Test fun reviewConsentFooterRemainsVisibleAcrossViewportSizes() {
        javax.swing.SwingUtilities.invokeAndWait {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            try {
                val facts = PictureFacts(true, listOf(Box(.44f,.18f,.55f,.40f)), .5f, .4f, 2200, 1080)
                val shot = assertNotNull(StageAiReviewRules.capture("synthetic", "synthetic", 1500, 1080f,
                    StageQuality.Occupancy(StageQuality.faces(facts), listOf(Box(60f, 320f, 500f, 550f))),
                    facts, PictureFrame.NONE, StageCinema.Beat.Verse, null, false, true))
                assertTrue(shot.choices.isNotEmpty())
                val session = StageAiReviewSession(scope).also { it.capture = { shot }; it.freeze() }
                for ((w,h) in listOf(1920 to 1080, 1280 to 720, 1536 to 864, 1920 to 600)) {
                    val scene = ImageComposeScene(w, h, Density(w / 1920f)) {
                        StageAiReviewPanel(session, rememberScrollState(), onBack = {})
                    }
                    try {
                        repeat(3) { n -> scene.render((n + 1) * 33_000_000L).close() }
                        val image = scene.render(132_000_000L)
                        val pixels = Bitmap().apply { allocN32Pixels(w, h); image.readPixels(this) }
                        try {
                            // The solid purple send control must be in the bottom fifth of the view.
                            // It is the only large area in exactly this colour; ordinary body text cannot pass this.
                            val purple = (h * 4 / 5 until h step 3).sumOf { y ->
                                (0 until w / 2 step 3).count { x -> pixels.getColor(x,y) == 0xFFCAA7FF.toInt() }
                            }
                            assertTrue(purple > (w * h / 8000), "send action clipped at ${w}x${h}: $purple")
                        } finally { pixels.close(); image.close() }
                    } finally { scene.close() }
                }
            } finally { scope.cancel() }
        }
    }
}
