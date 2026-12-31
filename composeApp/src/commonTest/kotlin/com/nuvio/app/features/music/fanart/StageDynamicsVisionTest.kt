package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StageDynamicsVisionTest {
    @Test fun landingAndDropAreBounded() {
        assertEquals(0f, StageDynamics.fall(0f))
        assertEquals(1f, StageDynamics.fall(1f))
        assertTrue(StageDynamics.fall(1.2f) < 1f)
        assertEquals(1f, StageDynamics.fall(1.52f))
        for (i in 0..2000) {
            assertTrue(StageDynamics.fall(i/1000f) in 0f..1f)
            assertTrue(StageDynamics.ease(i/1000f) + .00001f >= StageDynamics.ease((i-1)/1000f))
        }
        assertEquals(0f, StageDynamics.pressure(-420L))
        assertEquals(1f, StageDynamics.pressure(0L))
        assertEquals(0f, StageDynamics.pressure(115L))
        assertEquals(0f, StageDynamics.transfer(241f,0f,33f))
        assertTrue(StageDynamics.transfer(20f,0f,33f) > 0f)
    }

    @Test fun burstIsSeekable() {
        val a = StageDynamics.flight(12,420f,.23f)
        assertEquals(1f, StageDynamics.flight(12,420f,0f).zoom)
        assertEquals(a, StageDynamics.flight(12,420f,.23f))
        assertTrue(a.y < 0f && a.zoom > 1f && abs(a.smearX) <= 22f && abs(a.smearY) <= 22f)
    }

    @Test fun measuredEyesAndQuietSideSurviveCache() {
        val face = Box(.25f,.1f,.75f,.9f)
        val eyes = StageVision.eyes(face,floatArrayOf(.38f,.4f,.62f,.4f,.5f,.56f))!!
        assertNull(StageVision.eyes(face,FloatArray(6)))
        assertNull(StageVision.eyes(face,FloatArray(6) { Float.NaN }))
        val field = StageVision.analyse(FloatArray(1024) { if (it%32 < 16) 1f else 0f },
            FloatArray(144) { if (it%16 < 8) .9f else .1f })!!
        val facts = PictureFacts(true,listOf(face),.4f,.3f,1920,1080,eyes,field)
        val read = PictureFacts.decode(facts.encode())!!
        assertEquals(facts.encode(), read.encode())
        assertTrue(read.field!!.lightSide < 0f)
        val p = StageVision.Projection(read,PictureFrame.NONE,1080f)
        val focus = p.eyes!!
        assertTrue(abs(focus.x-960f) < .1f && abs(focus.y-432f) < .1f)
        assertTrue(p.attention(Box(100f,100f,500f,500f)) > p.attention(Box(1300f,100f,1700f,500f)))
        val old = PictureFacts.decode("1;400;300;1920;1080;")!!
        assertNull(old.eyes)
        assertNull(old.field)
    }
}
