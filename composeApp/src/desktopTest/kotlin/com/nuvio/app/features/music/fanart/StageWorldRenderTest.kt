package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.*
import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.FanartShowRules.Word
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*

class StageWorldRenderTest {
    private fun photo(id:String,color:Int,faces:List<Box>):WorldAsset {
        val bmp=Bitmap().apply { allocN32Pixels(800,450);erase(color);setImmutable() }
        return WorldAsset(id,BitmapPainter(bmp.asComposeImageBitmap()),PictureFacts(true,faces,.3f,.4f,800,450))
    }
    @Test fun realWorldsShowOnlyBoundedImagesAndNativeWholeBarAtThreeSizes() {
        val resolver=createFontFamilyResolver()
        val measurer=TextMeasurer(resolver,Density(1f),LayoutDirection.Ltr,32)
        val font=sequenceOf(File("src/commonMain/composeResources/font/inter_black.ttf"),File("composeApp/src/commonMain/composeResources/font/inter_black.ttf")).firstOrNull(File::isFile)
        val style=TextStyle(fontFamily=font?.let { FontFamily(Font(it,FontWeight.Black)) } ?: FontFamily.Default,
            fontSize=SET.sp,fontWeight=FontWeight.Black,letterSpacing=(-7).sp)
        val words=listOf("I","RISE","THROUGH","STATIC").mapIndexed { i,w->Word(w,100L+i*820L,920L+i*820L) }
        val scene=Scene(Kind.Line,0L,3500L,words)
        val text=words.map { measurer.measure(it.text,style,softWrap=false,maxLines=1) }
        val giant=measurer.measure("RISE",style,softWrap=false,maxLines=1)
        fun metric(l:androidx.compose.ui.text.TextLayoutResult)=MonumentRules.Glyph(l.size.width/SET,l.firstBaseline/SET,(l.size.height-l.firstBaseline)/SET)
        val metrics=text.map(::metric)
        val folder=File("build/test-screenshots").apply { mkdirs() }
        fun red(c:Int)=c ushr 16 and 255
        fun green(c:Int)=c ushr 8 and 255
        fun blue(c:Int)=c and 255
        for((w,h) in listOf(960 to 540,640 to 300,800 to 360)) for(centre in listOf(.43f,.57f)) {
            val tall=h*PAGE/w
            val face=Box(centre-.055f,.17f,centre+.055f,.33f)
            val hero=photo("hero",0xFF20323C.toInt(),listOf(face))
            val left=photo("left",0xFFE03722.toInt(),listOf(Box(.45f,.18f,.55f,.32f)))
            val right=photo("right",0xFF18C95C.toInt(),listOf(Box(.45f,.18f,.55f,.32f)))
            val secondary=photo("scene",0xFFC6BFE0.toInt(),listOf(Box(.48f,.055f,.53f,.16f)))
            val primary=assertNotNull(StageWorlds.heroFit(hero.photo,tall,PictureFrame.NONE))
            val f=primary.heads.single()
            val cx=(f.left+f.right)/2
            val body=Box(cx-310f,f.bottom-25f,cx+310f,tall)
            val coverage:(Box)->Float={ b->b.shared(body)/b.area }
            val mask=Bitmap().apply {
                allocN32Pixels(w,h);erase(0)
                val k=w/PAGE
                erase(0xFFFFFFFF.toInt(),org.jetbrains.skia.IRect.makeXYWH((body.left*k).toInt(),(body.top*k).toInt(),
                    ((body.right-body.left)*k).toInt(),((body.bottom-body.top)*k).toInt()))
                setImmutable()
            }.asComposeImageBitmap()
            for(act in StageWorlds.acts) {
                val imgs=if(act==Act.DoubleExposure) listOf(hero,secondary) else listOf(hero,left,right)
                val plan=assertNotNull(worldVisual(act,scene,WorldReady(0,"hero",imgs),metrics,PictureFrame.NONE,tall,giant,
                    if(act==Act.DoubleExposure) coverage else null), "$act $w/$h center=$centre")
                val foreground=words.mapIndexed { i,x->ShowWord(x,plan.foreground[i],text[i]) }
                fun snap(now:Long,lyrics:Boolean=true):Bitmap {
                    val out=Bitmap().apply { allocN32Pixels(w,h);erase(0xFF000000.toInt()) }
                    CanvasDrawScope().draw(Density(1f),LayoutDirection.Ltr,Canvas(out.asComposeImageBitmap()),Size(w.toFloat(),h.toFloat())) {
                        scale(w/PAGE,Offset.Zero) {
                            assertTrue(drawWorld(plan,scene,now,.6f,1f,primaryPortrait=null,cutout={
                                drawImage(mask,dstSize=IntSize(PAGE.toInt(),tall.toInt()),blendMode=BlendMode.DstIn)
                            }))
                            if(lyrics) monumentForeground(foreground,now,1f)
                        }
                    }
                    return out
                }
                val image=snap(1300);val next=snap(2250);val blank=snap(1300,false)
                var change=0;var wordsChanged=0
                for(y in 0 until h)for(x in 0 until w) {
                    if(image.getColor(x,y)!=next.getColor(x,y)) change++
                    if(image.getColor(x,y)!=blank.getColor(x,y)) wordsChanged++
                }
                assertTrue(change>100 && wordsChanged>100, "$act did not animate and draw lyrics")
                val k=w/PAGE
                for((i,c) in plan.foreground.withIndex()) {
                    val g=metrics[i];val x0=(c.x*k).toInt();val x1=((c.x+c.width)*k).toInt()
                    val y0=((c.base-c.size*g.ascent)*k).toInt();val y1=((c.base+c.size*g.descent)*k).toInt()
                    assertTrue(x0>=0 && y0>=0 && x1<w && y1<h)
                    var px=0
                    for(y in y0 until y1)for(x in x0 until x1)if(image.getColor(x,y)!=blank.getColor(x,y))px++
                    assertTrue(px>18,"$act missing lyric word $i")
                }
                when(act) {
                    Act.Gallery -> {
                        val final=snap(3500,false)
                        assertEquals(0x20323c,final.getColor(w/2,h/2) and 0xffffff)
                        var sides=0
                        for(y in h/5 until h/2)for(x in 0 until w)
                            if(red(blank.getColor(x,y))>115 && green(blank.getColor(x,y))<90 || green(blank.getColor(x,y))>100 && red(blank.getColor(x,y))<70) sides++
                        assertTrue(sides>800,"no separate moving photo planes")
                    }
                    Act.TypeArchitecture -> {
                        val c=plan.aperture!!
                        var colorInside=0;var escaped=0
                        for(y in 0 until h)for(x in 0 until w) {
                            val px=blank.getColor(x,y)
                            val alt=red(px)>110 && green(px)<95 || green(px)>100 && red(px)<75
                            if(alt) {
                                if(x/k in c.x-14f..c.x+c.width+14f && y/k in c.base-c.size*1.06f..c.base+c.size*.34f) colorInside++
                                else escaped++
                            }
                        }
                        assertTrue(colorInside>500,"aperture did not reveal the photo: $colorInside")
                        assertEquals(0,escaped,"photo escaped typography mask")
                    }
                    Act.DoubleExposure -> {
                        val band=plan.band!!
                        assertTrue(plan.alternateFit!!.heads.all { b -> coverage(b)>.92f && b.top>band.top+36f })
                        val facePixel=blank.getColor((cx*k).toInt(),(((f.top+f.bottom)/2)*k).toInt())
                        assertEquals(0x20323c,facePixel and 0xffffff,"primary face changed")
                        assertEquals(0x20323c,blank.getColor(5,h-10) and 0xffffff,"exposure escaped artist")
                        assertTrue(red(blank.getColor((cx*k).toInt(),(h*.85).toInt()))>70,"exposure missing inside silhouette")
                    }
                    else -> error("Unexpected act")
                }
                Image.makeFromBitmap(image).encodeToData(EncodedImageFormat.PNG)!!.let {
                    File(folder,"world_${act.name}_${w}_${(centre*100).toInt()}.png").writeBytes(it.bytes)
                }
            }
        }
    }
}
