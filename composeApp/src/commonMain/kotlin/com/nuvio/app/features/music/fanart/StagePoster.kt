// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import coil3.PlatformContext
import com.nuvio.app.features.home.fanart.FanartInk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * fork:third-act - the picture that all the words of a song make at its end, as a file to keep: 3840 x 2400, with the song's name under it.
 */
internal object StagePoster {
    private const val SHARP = 2f
    private const val FOOT = 240

    /** A name Windows takes for a file. */
    fun fileName(title: String, artist: String): String =
        listOf(artist, title).filter { it.isNotBlank() }.joinToString(" - ").map { if (it in "<>:\"/\\|?*" || it.code < 32) ' ' else it }.joinToString("").replace(Regex(" +"), " ").trim(' ', '.').take(120).ifEmpty { "Nuvio" } + ".png"

    /** Null when the picture could not be read. */
    suspend fun make(context: PlatformContext, art: String, words: String, title: String, artist: String, resolver: FontFamily.Resolver, font: FontFamily, accent: Color): ImageBitmap? {
        val m = makeMosaic(context, art, words, 1080f, resolver, font, accent, SHARP, both = false) ?: return null
        return withContext(Dispatchers.Default) {
            val out = ImageBitmap(m.shaded.width, m.shaded.height + FOOT)
            val measurer = TextMeasurer(resolver, Density(1f), LayoutDirection.Ltr, 4)
            val name = measurer.measure(title, TextStyle(fontFamily = font, fontWeight = FontWeight.Black, fontSize = 104.sp), softWrap = false, maxLines = 1)
            val by = measurer.measure(artist, TextStyle(fontFamily = font, fontWeight = FontWeight.ExtraLight, fontSize = 104.sp), softWrap = false, maxLines = 1)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(out), Size(out.width.toFloat(), out.height.toFloat())) {
                drawRect(FanartInk.Dark)
                drawImage(m.shaded)
                val base = m.shaded.height + 156f
                drawText(name, FanartInk.Light, Offset(120f, base - name.firstBaseline))
                if (120f + name.size.width + 90f + by.size.width < out.width) drawText(by, accent, Offset(out.width - 120f - by.size.width, base - by.firstBaseline))
            }
            out
        }
    }
}

/** Writes [image] to the person's own pictures; where it is now, or null. */
internal expect suspend fun savePicture(image: ImageBitmap, name: String): String?
