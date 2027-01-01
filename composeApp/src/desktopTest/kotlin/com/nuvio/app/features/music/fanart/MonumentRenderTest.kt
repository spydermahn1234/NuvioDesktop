package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.FanartShowRules.Word
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import org.jetbrains.skia.EncodedImageFormat
import androidx.compose.ui.graphics.asComposeImageBitmap
import java.io.File
import kotlin.test.*

class MonumentRenderTest {
    @Test fun realGlyphsAndPortraitOcclusionAtTwoViewportSizes() {
        val measurer=TextMeasurer(createFontFamilyResolver(),Density(1f),LayoutDirection.Ltr,24)
        val font = sequenceOf(File("src/commonMain/composeResources/font/inter_black.ttf"),
            File("composeApp/src/commonMain/composeResources/font/inter_black.ttf")).firstOrNull { it.isFile }
        val faceFont = font?.let { FontFamily(Font(it,FontWeight.Black)) } ?: FontFamily.Default
        val style=TextStyle(fontFamily=faceFont,fontSize=SET.sp,fontWeight=FontWeight.Black,letterSpacing=(-7).sp)
        val words=listOf("hold","the","morning","close").mapIndexed { i,w -> Word(w,100L+i*800L,900L+i*800L) }
        val s=Scene(Kind.Line,0,3500,words)
        val laid=words.map { measurer.measure(it.text,style,softWrap=false,maxLines=1) }
        val large=measurer.measure("MORNING",style,softWrap=false,maxLines=1)
        fun glyph(l: androidx.compose.ui.text.TextLayoutResult) =
            MonumentRules.Glyph(l.size.width/SET,l.firstBaseline/SET,(l.size.height-l.firstBaseline)/SET)
        val folder=File("build/test-screenshots").apply { mkdirs() }
        for ((w,h) in listOf(960 to 540,640 to 300)) for (centre in listOf(480f,960f,1440f)) {
            val tall=h*PAGE/w
            val face=Box(centre-155f,160f,centre+155f,420f)
            // A deterministic separate artist layer; it mimics a live opaque head and shoulders.
            // Its bounds are known, making overlap and pixel assertions reproducible.
            val subject=Box(centre-330f,115f,centre+330f,tall)
            val plan=assertNotNull(MonumentRules.plan(2,laid.map(::glyph),glyph(large),listOf(face),tall) { b -> b.shared(subject)/b.area }, "$w x $h / $centre")
            val m=MonumentVisual(plan,large)
            val foreground=words.mapIndexed { i,word -> ShowWord(word,plan.foreground[i],laid[i]) }
            fun snap(now:Long, person:Boolean): Bitmap {
                val bitmap=Bitmap().apply { allocN32Pixels(w,h);erase(0xFF172A3A.toInt()) }
                CanvasDrawScope().draw(Density(1f),LayoutDirection.Ltr,Canvas(bitmap.asComposeImageBitmap()),Size(w.toFloat(),h.toFloat())) {
                    scale(w/PAGE,Offset.Zero) {
                        monumentScenery(m,now,s,1f,.7f)
                        if(person) {
                            drawOval(Color(0xFF745049),Offset(centre-205f,115f),Size(410f,410f))
                            drawOval(Color(0xFF263C54),Offset(centre-330f,450f),Size(660f,tall))
                        }
                        monumentForeground(foreground,now,1f)
                    }
                }
                return bitmap
            }
            val plain=snap(1200,false);val shot=snap(1200,true);val later=snap(2450,true)
            var occluded=0; var changed=0
            for(y in 1 until h-1)for(x in 1 until w-1) {
                val a=plain.getColor(x,y);val b=shot.getColor(x,y)
                if (a!=b && ((a ushr 16) and 255)>130 && ((b ushr 16) and 255)<130) occluded++
                if (b!=later.getColor(x,y)) changed++
            }
            assertTrue(occluded>100, "no architectural word hidden by the real foreground layer: $occluded")
            assertTrue(changed>100,"timing did not change pixels")
            // Foreground words are measured inside the screen and actually painted.
            for ((i,c) in plan.foreground.withIndex()) {
                val g=glyph(laid[i]);val scale=w/PAGE
                val x0=(c.x*scale).toInt();val x1=((c.x+c.width)*scale).toInt()
                val y0=((c.base-c.size*g.ascent)*scale).toInt();val y1=((c.base+c.size*g.descent)*scale).toInt()
                assertTrue(x0>0 && y0>0 && x1<w && y1<h)
                var bright=0
                for(y in y0 until y1)for(x in x0 until x1) if(((shot.getColor(x,y) ushr 16) and 255)>135) bright++
                assertTrue(bright>30,"missing foreground word $i")
            }
            Image.makeFromBitmap(shot).encodeToData(EncodedImageFormat.PNG)!!.let { File(folder,"monument_${w}_${centre.toInt()}.png").writeBytes(it.bytes) }
        }
    }
}
