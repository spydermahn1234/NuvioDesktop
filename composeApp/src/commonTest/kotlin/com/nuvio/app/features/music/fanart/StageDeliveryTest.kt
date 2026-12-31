package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import com.nuvio.app.features.music.fanart.FanartShowRules.Cell
import com.nuvio.app.features.music.fanart.StageKinetics.Gesture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StageDeliveryTest {
    private val ends = List(6) { (it+1)*100f }

    @Test fun aValleyBetweenVocalPeaksMovesTheBoundaryInsideTheWord() {
        val plain = StageDelivery.plan("motion",700L,ends,null)!!
        val voice = StageDelivery.plan("motion",700L,ends) { if (it in 250L..283L) .04f else .9f }!!
        assertEquals(2,voice.beats.size)
        assertTrue(voice.measured && !plain.measured)
        assertTrue(voice.beats.first().end < plain.beats.first().end)
        assertEquals(0f,voice.sweep(0f))
        assertEquals(1f,voice.sweep(1f))
        for (i in 1..1000) assertTrue(voice.sweep(i/1000f) >= voice.sweep((i-1)/1000f))
    }

    @Test fun skipFastOrUnsupportedText() {
        assertNull(StageDelivery.plan("motion",110L,ends,null))
        assertNull(StageDelivery.plan("東京",800L,listOf(30f,60f),null))
        assertNull(StageDelivery.plan("motion",700L,ends.reversed(),null))
    }

    @Test fun chooseMotionWithinTheMeasuredFrame() {
        val clear = listOf(Cell(400f,500f,100f,360f,0))
        val face = Box(415f,430f,650f,510f)
        val full = StageGestureAssessment.choose(Gesture.Elastic,0,clear,emptyList(),null,1080f,true,1)
        assertEquals(1f,full.gain)
        val held = StageGestureAssessment.choose(Gesture.Elastic,0,clear,listOf(face),null,1080f,true,1)
        assertEquals(0f,held.gain)
        assertEquals(Gesture.Still,held.gesture)
        val edge = StageGestureAssessment.choose(Gesture.Elastic,0,listOf(clear[0].copy(base=94f)),emptyList(),null,1080f,true,1)
        assertTrue(edge.gain < 1f)
        val field = StageVision.Field("9".repeat(144),0f)
        val facts = PictureFacts(false,emptyList(),.6f,0f,1920,1080,null,field)
        val busy = StageVision.Projection(facts,PictureFrame.NONE,1080f)
        assertTrue(StageGestureAssessment.choose(Gesture.Echo,0,clear,emptyList(),busy,1080f,false,0).gain < 1f)
    }
}
