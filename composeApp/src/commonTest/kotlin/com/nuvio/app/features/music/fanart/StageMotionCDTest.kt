package com.nuvio.app.features.music.fanart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertNull

class StageMotionCDTest {
    @Test fun armsOnlyAdjacentPhotographs() {
        val list = ShotList(listOf(Shot(0L,"a",""),Shot(6000L,"b",""),Shot(11000L,"c","")))
        assertNull(StagePhotoEdit.upcoming(list,1000L))
        val ab = StagePhotoEdit.Pairing("a","b",6000L)
        assertEquals(ab, StagePhotoEdit.upcoming(list,4000L))
        assertEquals(ab, StagePhotoEdit.upcoming(list,6800L))
        assertNull(StagePhotoEdit.upcoming(list,7000L))
        assertEquals("c",StagePhotoEdit.upcoming(list,10000L)?.after)
    }

    @Test fun matchesCompatibleEyesAndAvoidsGroups() {
        val a = PictureFacts(true,listOf(FanartShowRules.Box(.2f,.1f,.7f,.8f)),.2f,.25f,1920,1080,
            StageVision.Eyes(.43f,.4f,0f,.1f))
        val b = a.copy(eyes=StageVision.Eyes(.46f,.44f,0f,.15f),light=.8f)
        fun kind(f: PictureFacts) = StagePhotoEdit.plan(a,f,PictureFrame.NONE,PictureFrame.NONE,1080f,null,0).cut
        assertEquals(StagePhotoEdit.Cut.Eyes,kind(b))
        assertEquals(StagePhotoEdit.Cut.Light,kind(b.copy(faces=b.faces+b.faces)))
        assertEquals(StagePhotoEdit.Cut.Light,kind(b.copy(eyes=null)))
    }

    @Test fun gesturesSettleAndStayWithinBounds() {
        for (g in StageKinetics.Gesture.values()) {
            assertEquals(StageKinetics.rest,StageKinetics.pose(g,0f,1f,1))
            assertEquals(StageKinetics.rest,StageKinetics.pose(g,1f,1f,1))
            for (i in 1..99) {
                val p = StageKinetics.pose(g,i/100f,1f,1)
                assertTrue(p.sx in .9f..1.1f && p.sy in .85f..1.15f)
                assertTrue(p.x in -0.1f..0.1f && p.y in -0.1f..0.1f)
            }
        }
        assertTrue(StageKinetics.neighbour(StageKinetics.Gesture.Magnet,1,.5f).x < 0f)
        assertTrue(StageKinetics.neighbour(StageKinetics.Gesture.Magnet,-1,.5f).x > 0f)
        assertEquals(StageKinetics.rest,StageKinetics.neighbour(StageKinetics.Gesture.Domino,-1,.5f))
    }
}
