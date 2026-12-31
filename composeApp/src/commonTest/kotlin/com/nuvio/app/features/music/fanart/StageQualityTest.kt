package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StageQualityTest {
    private fun facts(w:Int,h:Int,vararg f:Box)=PictureFacts(true,f.toList(),.5f,.35f,w,h)

    @Test fun groupHeadsThatCoverWouldCropAreReframed() {
        val picture=facts(1200,1600, Box(.09f,.08f,.22f,.18f), Box(.38f,.16f,.49f,.26f), Box(.72f,.09f,.85f,.19f))
        assertFalse(StageQuality.framingGrade(picture,PictureFrame.NONE).clear)
        val fixed=StageQuality.frame(picture,PictureFrame(1.3f,0f,0f))
        assertTrue(StageQuality.framingGrade(picture,fixed).clear, "all three faces must fit: $fixed")
        assertTrue(fixed.scale<1.3f)
        assertEquals(3,StageQuality.faces(picture,fixed).size)
    }

    @Test fun aSafePreferredPortraitIsUnchanged() {
        val picture=facts(1920,1080,Box(.40f,.24f,.50f,.45f))
        val preferred=PictureFrame(1.1f,20f,0f)
        assertTrue(StageQuality.framingGrade(picture,preferred).clear)
        assertEquals(preferred,StageQuality.frame(picture,preferred))
    }

    @Test fun unknownFacesAreNotDeclaredSafe() {
        val picture=facts(1920,1080)
        assertFalse(StageQuality.framingGrade(picture,PictureFrame.NONE).clear)
        assertEquals(PictureFrame.NONE,StageQuality.frame(picture))
    }

    @Test fun sourceEdgeAndTallShotGetJudgedHonestly() {
        val picture=facts(1200,1600,Box(.1f,0f,.2f,.08f),Box(.7f,.12f,.8f,.22f))
        assertTrue(StageQuality.artPenalty(picture)>0f)
        assertFalse(picture.whole)
        for (h in listOf(720f,1080f,1440f)) {
            val f=StageQuality.frame(picture,PictureFrame.NONE,h)
            assertTrue(StageQuality.framingGrade(picture,f,h).clear)
        }
    }

    @Test fun triviaMovesAwayFromTheBusyCorner() {
        val occupied=StageQuality.Occupancy(
            faces=listOf(Box(1300f,40f,1880f,430f)),
            lyrics=listOf(Box(40f,30f,840f,250f)))
        val placed=StageQuality.placement(occupied,1)
        assertTrue(placed.grade.clear)
        assertTrue(placed.y>=250f || placed.x<1100f)
        assertEquals(placed,StageQuality.revise(placed,occupied,1,1080f,false))
    }

    @Test fun clearPreferredCornerKeepsFullWidth() {
        val placed=StageQuality.placement(StageQuality.Occupancy(),1)
        assertEquals(800,placed.width)
        assertTrue(placed.x>1000f && placed.y<50f)
        assertTrue(placed.grade.clear)
    }

    @Test fun laterFaceCanMoveAnExistingTriviaBubble() {
        val old=StageQuality.placement(StageQuality.Occupancy(),1)
        val blocked=StageQuality.Occupancy(faces=listOf(Box(old.x,old.y,old.x+old.width,old.y+240f)))
        val new=StageQuality.revise(old,blocked,1,1080f,false)
        assertTrue(new.grade.clear)
        assertTrue(old.x!=new.x || old.y!=new.y)
    }

    @Test fun triviaIsNeverRemovedWhenAllSpaceIsOccupied() {
        val occupied=StageQuality.Occupancy(faces=listOf(Box(0f,0f,1920f,1080f)),lyrics=listOf(Box(0f,0f,1920f,1080f)))
        val p=StageQuality.placement(occupied,2)
        assertFalse(p.grade.clear)
        assertTrue(p.x>=0f && p.y>=0f && p.x+p.width<=1920f)
        assertTrue(p.width>=480)
    }

    @Test fun upcomingWordsAndControlsAreProtected() {
        val cells=listOf(FanartShowRules.Cell(70f,250f,150f,650f,0),FanartShowRules.Cell(1180f,830f,160f,620f,1))
        val words=StageQuality.words(cells,false,1080f)
        assertEquals(2,words.size)
        assertTrue(words[0].top<250f && words[0].bottom>250f)
        val p=StageQuality.placement(StageQuality.Occupancy(lyrics=words),0,1080f,true)
        assertTrue(p.grade.clear)
        assertTrue(p.y>=120f)
    }
}
