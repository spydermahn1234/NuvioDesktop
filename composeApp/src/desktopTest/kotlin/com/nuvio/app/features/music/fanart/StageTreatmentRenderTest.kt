// FORK UI (Spyder): real Compose drawing regression, with synthetic colour panels.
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import org.jetbrains.skia.Bitmap

class StageTreatmentRenderTest {
    @kotlin.test.Test
    fun letterSlotsAndPhotographicContactSheetRender() {
        val cue=StageTreatments.Cue(StageTreatments.KindOf.Letters, 0,1,0L,4000L,2000L)
        val resolver=createFontFamilyResolver()
        val measurer=TextMeasurer(resolver,Density(1f),LayoutDirection.Ltr,96)
        val glyphs="HOME P".filter { it!=' ' }.toSet().associateWith { measurer.measure(it.toString(),TextStyle(fontSize=200.sp,fontWeight=FontWeight.Black),softWrap=false,maxLines=1) }
        val painters=listOf(0xFFFF0000.toInt(),0xFF00FF00.toInt(),0xFF0000FF.toInt()).map {
            val b=Bitmap().apply { allocN32Pixels(100,100);erase(it);setImmutable() }
            BitmapPainter(b.asComposeImageBitmap())
        }
        fun snap(at:Long, progress:Float?=null):Bitmap {
            val bitmap=Bitmap().apply {allocN32Pixels(960,540);erase(0xFF000000.toInt())}
            val c=Canvas(bitmap.asComposeImageBitmap())
            CanvasDrawScope().draw(Density(1f),LayoutDirection.Ltr,c,Size(960f,540f)) {
                scale(size.width/1920f,Offset.Zero) {
                    if(progress==null) letterMatch(cue,"HOME","HOPE",glyphs,at,1080f)
                    else contactSheet(painters,progress,1080f)
                }
            }
            return bitmap
        }
        val first=snap(1500L);val second=snap(2500L)
        var sameWhite=0;var diff=0
        for(y in 340..475)for(x in 0 until 960) {
            val a=first.getColor(x,y);val b=second.getColor(x,y)
            if(a==b && (a and 0x00ffffff)>0x00e0e0e0) sameWhite++
            if(a!=b) diff++
        }
        check(sameWhite>100 && diff>100) {"letter match not visible: same=$sameWhite changed=$diff"}
        val sheet=snap(0L,.4f)
        fun rgb(v:Int)=v and 0xffffff
        check(rgb(sheet.getColor(100,270))==0xff0000 && rgb(sheet.getColor(480,270))==0x00ff00 && rgb(sheet.getColor(850,270))==0x0000ff) {"contact sheet panels absent"}
        // The expanding centre must never reveal a matte or dim the outer shots.
        for (image in listOf(sheet, snap(0L,.61f))) {
            for (y in listOf(0,270,539)) {
                check(rgb(image.getColor(0,y))==0xff0000)
                check(rgb(image.getColor(959,y))==0x0000ff)
                for (x in 0 until 960) check(rgb(image.getColor(x,y)) != 0) { "gap at $x,$y" }
            }
        }
        val expanded=snap(0L,.82f)
        check(rgb(expanded.getColor(100,270))==0x00ff00 && rgb(expanded.getColor(850,270))==0x00ff00) {"hero did not expand"}

    }
}
