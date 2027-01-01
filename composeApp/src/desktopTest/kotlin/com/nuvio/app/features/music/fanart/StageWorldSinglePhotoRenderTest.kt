package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.*
import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.FanartShowRules.Word
import org.jetbrains.skia.Bitmap
import java.io.File
import kotlin.test.*

class StageWorldSinglePhotoRenderTest {
    @Test fun authenticSinglePhotoRevealsTheGlyphWithoutInventingAnotherShot() {
        val measurer=TextMeasurer(createFontFamilyResolver(),Density(1f),LayoutDirection.Ltr,32)
        val font=sequenceOf(File("src/commonMain/composeResources/font/inter_black.ttf"),File("composeApp/src/commonMain/composeResources/font/inter_black.ttf")).firstOrNull(File::isFile)
        val style=TextStyle(fontFamily=font?.let { FontFamily(Font(it,FontWeight.Black)) } ?: FontFamily.Default,
            fontSize=SET.sp,fontWeight=FontWeight.Black,letterSpacing=(-7).sp)
        val words=listOf("I","RISE","THROUGH","STATIC").mapIndexed { i,w->Word(w,100L+i*820L,920L+i*820L) }
        val scene=Scene(Kind.Line,0L,3500L,words)
        fun metric(w:String):MonumentRules.Glyph {
            val l=measurer.measure(w,style,softWrap=false,maxLines=1)
            return MonumentRules.Glyph(l.size.width/SET,l.firstBaseline/SET,(l.size.height-l.firstBaseline)/SET)
        }
        val giant=measurer.measure("RISE",style,softWrap=false,maxLines=1)
        val source=Bitmap().apply { allocN32Pixels(800,450);erase(0xFF30A0D0.toInt());setImmutable() }
        val hero=WorldAsset("single",BitmapPainter(source.asComposeImageBitmap()),
            PictureFacts(true,listOf(Box(.45f,.18f,.55f,.32f)),.4f,.4f,800,450))
        val ready=WorldReady(0,"single",listOf(hero))
        for((w,h) in listOf(960 to 540,640 to 300,800 to 360)) {
            val tall=h*PAGE/w
            val plan=assertNotNull(worldVisual(Act.TypeArchitecture,scene,ready,words.map { metric(it.text) },
                PictureFrame.NONE,tall,giant,null), "single photo did not fit $w/$h")
            assertEquals(listOf("single"),plan.alternatives.map { it.url })
            assertNull(worldVisual(Act.Gallery,scene,ready,words.map { metric(it.text) },PictureFrame.NONE,tall,giant,null))
            assertNull(worldVisual(Act.DoubleExposure,scene,ready,words.map { metric(it.text) },PictureFrame.NONE,tall,giant,null))
            // Real distinct alternatives still keep the existing gallery and match-cut.
            fun extra(id:String,col:Int):WorldAsset {
                val bmp=Bitmap().apply { allocN32Pixels(800,450);erase(col);setImmutable() }
                return WorldAsset(id,BitmapPainter(bmp.asComposeImageBitmap()),hero.facts)
            }
            val richer=WorldReady(0,"single",listOf(hero,extra("left",0xFFE03722.toInt()),extra("right",0xFF18C95C.toInt())))
            assertEquals(2,assertNotNull(worldVisual(Act.Gallery,scene,richer,words.map { metric(it.text) },
                PictureFrame.NONE,tall,giant,null)).alternatives.size)
            assertEquals(2,assertNotNull(worldVisual(Act.TypeArchitecture,scene,richer,words.map { metric(it.text) },
                PictureFrame.NONE,tall,giant,null)).alternatives.size)
            fun snap(now:Long):Bitmap {
                val out=Bitmap().apply { allocN32Pixels(w,h);erase(0xFF000000.toInt()) }
                CanvasDrawScope().draw(Density(1f),LayoutDirection.Ltr,Canvas(out.asComposeImageBitmap()),Size(w.toFloat(),h.toFloat())) {
                    scale(w/PAGE,Offset.Zero) { assertTrue(drawWorld(plan,scene,now,0f,1f)) }
                }
                return out
            }
            val mid=snap(1400)
            val end=snap(scene.outMs)
            val c=plan.aperture!!
            val k=w/PAGE
            var inside=0
            var escaped=0
            for(y in 0 until h) for(x in 0 until w) {
                if((mid.getColor(x,y) and 255)>130) {
                    if(x/k in c.x-15f..c.x+c.width+15f && y/k in c.base-c.size*1.2f..c.base+c.size*.35f) inside++
                    else escaped++
                }
            }
            assertTrue(inside>200,"No photo visible in the glyph")
            assertEquals(0,escaped,"Photo escaped the glyph mask")
            assertEquals(0x30A0D0,end.getColor(w/2,h/2) and 0xffffff)
        }
    }
}
