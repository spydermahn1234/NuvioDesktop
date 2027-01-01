package com.nuvio.app.features.music.fanart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

@OptIn(ExperimentalComposeUiApi::class)
class AlbumColourPressRenderTest {
    @Test fun measuredTitlesAndColourPanelRenderAtTvAndWideAspect() {
        val short = MusicCoverAlbum("one", "Parklife", "Blur", null, "1994", null)
        val long = MusicCoverAlbum("two", "The Very Long Record Title With Multiple Words And a Previously Unreleased Deluxe Anniversary Edition", "An Extraordinarily Long Artist Name", null, "2024", null)
        val yellow = Color(0xFFF2C944)
        for ((height, record) in listOf(1080 to short, 823 to long, 540 to long)) {
            val items = listOf(record) + (1..12).map { short.copy(id = "other-$it", title = "Record $it") }
            val layout = ColourPressLayout.of(height.toFloat(), items.size, 0)
            var titleSize = 0
            val scene = ImageComposeScene(width = 1920, height = height, density = Density(1f)) {
                CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) {
                    Box(Modifier.fillMaxSize().background(Color.Black)) {
                        ColourPressField(layout, yellow)
                        MusicCovers(colourPressSpots(items, layout), {}, {}, Modifier.fillMaxSize())
                        MusicFrame(layout.sleeve(0), borderWidth = 5)
                        ColourPressType(record, layout, yellow, FanartInk.Light)
                        MusicFoot("Original Test Track", "Original Artist", "Next Track", { .5f }, FanartInk.Light, false, {}, top = layout.footerY)
                        val measured = colourPressTitleSize(record.title, layout)
                        SideEffect { titleSize = measured }
                    }
                }
            }
            try {
                repeat(20) { scene.render(it * 50_000_000L).close(); Thread.sleep(10) }
                val image = scene.render(3_000_000_000L)
                val bitmap = Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
                val colour = bitmap.getColor(8, (layout.fieldTop + 5).toInt())
                assertTrue(colour shr 16 and 0xff > 220 && colour shr 8 and 0xff > 160 && colour and 0xff < 100, "solid palette missing")
                assertTrue(titleSize >= if (record == short) 80 else 15, "title shrank too far at $height: $titleSize")
                val footer = bitmap.getColor(100, (layout.footerY + 72).toInt())
                assertTrue(footer and 0xff > 120 && footer shr 16 and 0xff > 120, "music progress not visible at $height")
                File(File("build/test-screenshots").apply { mkdirs() }, "colour_press_$height.png")
                    .writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
                image.close(); bitmap.close()
            } finally { scene.close() }
        }
    }
}
