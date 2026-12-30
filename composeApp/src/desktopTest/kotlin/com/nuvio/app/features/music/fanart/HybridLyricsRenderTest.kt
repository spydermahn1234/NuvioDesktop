package com.nuvio.app.features.music.fanart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import org.jetbrains.skia.Bitmap
import kotlin.test.*

class HybridLyricsRenderTest {
    private val measurer = TextMeasurer(createFontFamilyResolver(),Density(1f),LayoutDirection.Ltr,96)
    private val heavy = TextStyle(fontSize=200.sp,fontWeight=FontWeight.Black)
    private val b = listOf("Quick","ticks","split","grids","I","sprint","through","static")
    private val rap = FanartShowRules.Scene(FanartShowRules.Kind.Line,0L,1600L,b.mapIndexed { i,w ->
        FanartShowRules.Word(w,i*200L,(i+1)*200L)
    })
    private fun snap(p: HybridPage, at: Long, onPink: Boolean=false, reduced: Boolean=false):Bitmap {
        val bmp=Bitmap().apply {allocN32Pixels(960,540);erase(0xff404040.toInt())}
        val c=Canvas(bmp.asComposeImageBitmap())
        CanvasDrawScope().draw(Density(1f),LayoutDirection.Ltr,c,Size(960f,540f)) {
            scale(.5f,Offset.Zero) { drawHybrid(p,at,onPink,reduced) }
        }
        return bmp
    }
    private fun bright(bitmap: Bitmap, slot: HybridLyrics.Slot): Int {
        var n=0
        for(y in (slot.y/2).toInt()..((slot.y+slot.height)/2).toInt()) for(x in (slot.x/2).toInt()..((slot.x+slot.width)/2).toInt()) {
            val c=bitmap.getColor(x,y)
            if (((c shr 16) and 255)>145) n++
        }
        return n
    }
    @Test fun everyWordVisibleBeforeItIsSungAndTimingDoesNotMoveSlots() {
        val p=assertNotNull(hybridPage(rap,StageCinema.Beat.Chorus,1080f,listOf(FanartShowRules.Box(1100f,180f,1800f,700f)),measurer,heavy))
        assertEquals(HybridLyrics.Style.Rap,p.type.style)
        val first=snap(p,0);val later=snap(p,1450)
        assertTrue(p.type.slots.all { bright(first,it)>10 })
        assertTrue(p.type.slots.all { bright(later,it)>10 })
        var different=0
        for(y in 0 until 540)for(x in 0 until 960)if(first.getColor(x,y)!=later.getColor(x,y)) different++
        assertTrue(different>100)
        val seek=snap(p,0)
        for(y in 0 until 540 step 3)for(x in 0 until 960 step 3)assertEquals(first.getColor(x,y),seek.getColor(x,y))
        val after=snap(p,1600)
        for(y in 0 until 540 step 3)for(x in 0 until 960 step 3)assertEquals(0xff404040.toInt(),after.getColor(x,y))
    }
    @Test fun buildAndChorusRenderWithReducedMotionAndRealGlyphMetrics() {
        val line=FanartShowRules.Scene(FanartShowRules.Kind.Line,0L,5000L,listOf(
            FanartShowRules.Word("Let",0,1000),FanartShowRules.Word("the",1000,1800),FanartShowRules.Word("page",1800,3000),FanartShowRules.Word("breathe",3000,5000)))
        val p=assertNotNull(hybridPage(line,StageCinema.Beat.Build,1080f,emptyList(),measurer,heavy))
        assertEquals(HybridLyrics.Style.Build,p.type.style)
        assertTrue(p.type.slots.all { bright(snap(p,1500),it)>10 })
        val chorus=assertNotNull(hybridPage(line,StageCinema.Beat.Chorus,1080f,emptyList(),measurer,heavy))
        assertEquals(HybridLyrics.Style.Monumental,chorus.type.style)
        val shot=snap(chorus,3000,onPink=true,reduced=true)
        val slot=chorus.type.slots.first()
        assertNotEquals(0xff404040.toInt(),shot.getColor((slot.x/2).toInt(),(slot.y/2).toInt()))
    }
}
