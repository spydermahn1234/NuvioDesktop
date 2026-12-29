// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.unit.Density
import com.nuvio.app.core.ui.FirstDraws
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.music.LyricLine
import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongSection
import com.nuvio.app.features.music.visualiser.SongShape
import com.nuvio.app.features.music.visualiser.TrackMap
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Image as SkiaImage

/** fork:fourth-act - drawn by the show itself on an invented singer whose depth is exact (stage-light/, made for the mockup), on sheets (fanart_fourth_*.png). */
@OptIn(ExperimentalComposeUiApi::class)
class FanartActsFourRenderTest {
    private class Photo(val place: StagePlace, val cut: StageCutout)

    private fun photo(n: Int, face: FanartShowRules.Box): Photo {
        fun bytes(name: String) = javaClass.getResourceAsStream("/stage-light/$name")!!.readBytes()
        val image = SkiaImage.makeFromEncoded(bytes("photo$n.jpg"))
        val depth = ImageIO.read(bytes("depth$n.png").inputStream())
        val w = depth.width
        val h = depth.height
        val near = FloatArray(w * h) { depth.raster.getSample(it % w, it / w, 0) / 255f }
        // Whoever is there is what is nearer than the wall and the boxes beside them.
        val rgba = Bitmap().apply { allocPixels(ImageInfo(image.width, image.height, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL)); image.readPixels(this) }.let { it.readPixels(ImageInfo(image.width, image.height, ColorType.RGBA_8888, ColorAlphaType.UNPREMUL), image.width * 4, 0, 0)!! }
        for (y in 0 until image.height) for (x in 0 until image.width) {
            val d = near[y * h / image.height * w + x * w / image.width]
            val i = (y * image.width + x) * 4
            val a = ((d - 0.24f) / 0.06f).coerceIn(0f, 1f)
            for (k in 0..2) rgba[i + k] = ((rgba[i + k].toInt() and 0xFF) * a).toInt().toByte()
            rgba[i + 3] = (a * 255).toInt().toByte()
        }
        val people = Bitmap().apply { installPixels(ImageInfo(image.width, image.height, ColorType.RGBA_8888, ColorAlphaType.PREMUL), rgba, image.width * 4); setImmutable() }
        val small = FloatArray(96 * 54) { i -> if (near[(i / 96) * h / 54 * w + (i % 96) * w / 96] > 0.27f) 1f else 0f }
        return Photo(DesktopStagePlace("photo$n", image, nearness(near, w, h), w, h), StageCutout(people.asComposeImageBitmap(), small, 96, 54, listOf(face), image.width, image.height))
    }

    private val singer by lazy { photo(0, FanartShowRules.Box(0.43f, 0.28f, 0.57f, 0.56f)) }

    private class Look(val lines: List<LyricLine>, val at: Long, val shape: SongShape = VERSE, val taste: StageTaste = StageTaste(), val frame: PictureFrame = PictureFrame.NONE, val photo: Photo? = null, val bright: Float = 0.32f, val map: TrackMap? = null, val arts: List<String> = emptyList())

    private fun sheet(name: String, looks: List<Look>, columns: Int = 3) {
        val out = BufferedImage(640 * columns, 360 * ((looks.size + columns - 1) / columns), BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics().apply { setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC) }
        looks.forEachIndexed { i, s ->
            val photo = s.photo ?: singer
            val position = mutableStateOf(s.at)
            val held = ShowCutout().also { it.cut = photo.cut; it.url = photo.place.url; it.frame = s.frame }
            val place = ShownPlace().also { it.place = photo.place; it.frame = s.frame }
            val scene = ImageComposeScene(640, 360, Density(1f)) {
                CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) {
                    LaunchedEffect(Unit) { held.alpha.snapTo(1f); place.there.snapTo(1f); place.moves.snapTo(1f) }
                    Box(Modifier.fillMaxSize().background(Color.Black)) {
                        FanartShow("", "", s.lines, 170_000, position, s.map, null, s.shape, SongMemory.NEW, null, null, held, photo.place.url, place, { s.bright }, { 0f }, reduced = false, frame = s.frame, taste = s.taste, arts = s.arts, looks = s.arts.withIndex().associate { (n, u) -> u to PictureFacts(true, listOf(FanartShowRules.Box(0.42f, 0.25f, 0.58f, 0.58f)), 0.2f * n, 0.3f, 1280, 720) })
                    }
                }
            }
            try {
                repeat(if (s.arts.isEmpty()) 4 else 24) { scene.render(it * 50_000_000L).close(); Thread.sleep(if (s.arts.isEmpty()) 8 else 60) }
                g.drawImage(ImageIO.read(scene.render(1_000_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes.inputStream()), i % columns * 640, i / columns * 360, 640, 360, null)
            } finally {
                scene.close()
            }
        }
        ImageIO.write(out, "png", File(File("build/test-screenshots").apply { mkdirs() }, "fanart_fourth_$name.png"))
    }

    private val verse = List(38) { LyricLine(4_000L + it * 4_000L, "Every boat is coming home") }

    @Test
    fun theLightGoesRound() {
        val off = StageTaste(mapOf(StageTaste.LIGHT to -3))
        sheet("light", listOf(Look(verse, 6_000, taste = off), Look(verse, 6_000), Look(verse, 10_000), Look(verse, 14_500), Look(verse, 18_000), Look(verse, 14_500, frame = PictureFrame(1.3f, 60f, -40f)),
            Look(verse, 6_000, bright = 1f), Look(verse, 10_500, photo = photo(3, FanartShowRules.Box(0.55f, 0.2f, 0.68f, 0.5f)), bright = 1f), Look(verse, 14_500, photo = photo(4, FanartShowRules.Box(0.39f, 0.35f, 0.52f, 0.62f)), bright = 1f)))
    }

    @Test
    fun wordsStandInThePicture() {
        val scenes = FanartShowRules.scenes("", verse, 170_000)
        val acts = FanartDirector.plan(scenes, VERSE, extras = StageExtras(person = true)) { _, _ -> 0 }.acts
        val at = scenes[acts.indexOf(FanartDirector.Act.Inside).also { assertTrue(it >= 0) }].words.first().fromMs
        sheet("inside", listOf(Look(verse, at + 300), Look(verse, at + 1_800), Look(verse, at + 3_300),
            Look(verse, at + 2_600, photo = photo(3, FanartShowRules.Box(0.55f, 0.2f, 0.68f, 0.5f))), Look(verse, at + 2_600, photo = photo(4, FanartShowRules.Box(0.39f, 0.35f, 0.52f, 0.62f))), Look(verse, at + 2_600, frame = PictureFrame(1.3f, 60f, -40f))))
        assertTrue("words at their depth" in FirstDraws.lately(Long.MAX_VALUE / 2))
    }

    @Test
    fun theIdeaOfTheSongGrows() {
        val parts = listOf(SongSection(0, 20_000, SectionKind.Verse), SongSection(20_000, 40_000, SectionKind.Chorus), SongSection(40_000, 60_000, SectionKind.Verse), SongSection(60_000, 80_000, SectionKind.Chorus), SongSection(80_000, 100_000, SectionKind.Verse), SongSection(100_000, 130_000, SectionKind.Chorus))
        for (idea in SongIdea.entries) {
            val word = idea.words.first()
            val lines = List(32) { LyricLine(4_000L + it * 4_000L, "Every $word is coming home") }
            sheet(idea.name.lowercase(), listOf(Look(lines, 33_000, SongShape(parts)), Look(lines, 73_000, SongShape(parts)), Look(lines, 117_000, SongShape(parts))))
            assertTrue(idea.name in FirstDraws.lately(Long.MAX_VALUE / 2), "$idea was not drawn")
        }
    }

    /** A kick on every half second. */
    private val drums by lazy {
        val frames = 170_000 / 25
        TrackMap(frames, ByteArray(frames * 16), ByteArray(frames) { 90 }, ByteArray(frames), ByteArray(frames), ByteArray(frames) { if (it % 20 == 0) 1 else 0 }, null, complete = true)
    }

    @Test
    fun ringsWhereNobodySings() {
        val lines = listOf(LyricLine(1_000, "One more boat"), LyricLine(60_000, "One more boat"))
        sheet("solo", listOf(Look(lines, 30_100, map = drums), Look(lines, 30_300, map = drums), Look(lines, 57_800, map = drums)))
    }

    @Test
    fun theGreatMoment() {
        val shape = SongShape(listOf(SongSection(0, 30_000, SectionKind.Verse), SongSection(30_000, 50_000, SectionKind.Chorus), SongSection(50_000, 130_000, SectionKind.Verse), SongSection(130_000, 160_000, SectionKind.Chorus)), drops = listOf(130_000L))
        val arts = listOf(0, 2, 3, 4).map { java.io.File(javaClass.getResource("/stage-light/photo$it.jpg")!!.toURI()).toURI().toString() }
        val looks = listOf(118_000L, 128_000L, 130_250L, 130_700L, 131_150L, 133_500L).map { Look(verse, it, shape, map = drums, arts = arts) }
        sheet("moment", looks)
    }

    private companion object { val VERSE = SongShape(listOf(SongSection(0, 170_000, SectionKind.Verse))) }
}
