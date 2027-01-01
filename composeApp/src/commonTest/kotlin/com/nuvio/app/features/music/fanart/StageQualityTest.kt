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
            // A face touching the source edge has no extra headroom. Keep it visible
            // without inventing a strip above the photograph.
            assertFalse(StageQuality.framingGrade(picture,f,h).clear)
            assertTrue(kotlin.math.abs(StageQuality.faces(picture,f,h).first().top) < .01f)
        }
    }

    @Test fun faceSafetyNeverAllowsExposedEdges() {
        val edge = facts(1920,1080,Box(.4f,.02f,.6f,.32f))
        assertEquals(PictureFrame.NONE, StageQuality.frame(edge))
        for ((w,h) in listOf(1200 to 1600, 1920 to 1080, 3200 to 900, 640 to 640)) {
            val group = facts(w,h,Box(.01f,.01f,.2f,.22f),Box(.82f,.75f,.99f,.97f))
            for (tall in listOf(720f,1080f,1440f)) for (z in listOf(.75f,1f,1.3f)) {
                val request = PictureFrame(z,350f,-160f)
                for (f in listOf(StageQuality.frame(group,request,tall),StageQuality.frame(facts(w,h),request,tall))) {
                    val s = maxOf(1920f/w,tall/h)*f.scale
                    assertTrue(w*s + .01f >= 1920f + 2f*kotlin.math.abs(f.x))
                    assertTrue(h*s + .01f >= tall + 2f*kotlin.math.abs(f.y))
                }
            }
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

    @Test fun chromeReleaseReanchorsToThePerimeter() {
        for (height in listOf(720f,1080f,1440f)) for (corner in 0..3) {
            val empty = StageQuality.Occupancy()
            val initial = StageQuality.placement(empty, corner, height, true)
            val released = StageQuality.revise(initial, empty, corner, height, false)
            assertEquals(initial.anchor, released.anchor)
            assertTrue(if (released.anchor.vertical < 0f) released.y < initial.y else released.y > initial.y)
            assertEquals(32f, if (released.anchor.vertical < 0f) released.y else height-released.y-released.height)
        }
    }

    @Test fun blockedCornersUseOnlyAPerimeterSlot() {
        val corners = listOf(Box(0f,0f,900f,300f),Box(1020f,0f,1920f,300f),
            Box(0f,780f,900f,1080f),Box(1020f,780f,1920f,1080f))
        val p = StageQuality.placement(StageQuality.Occupancy(faces = corners), 2)
        assertTrue(p.grade.clear)
        assertTrue(p.anchor == StageQuality.Anchor.Left || p.anchor == StageQuality.Anchor.Right)
        assertTrue(p.x == 56f || p.x+p.width == 1920f-56f)
        assertTrue(p.y>32f && p.y+p.height<1048f)
    }

    @Test fun noInteriorFallbackWhenEveryEdgeIsOccupied() {
        val edges = listOf(Box(0f,0f,1920f,340f),Box(0f,740f,1920f,1080f),
            Box(0f,340f,850f,740f),Box(1070f,340f,1920f,740f))
        val p = StageQuality.placement(StageQuality.Occupancy(lyrics = edges), 0)
        assertFalse(p.grade.clear)
        assertTrue(p.x == 56f || p.x+p.width == 1920f-56f || p.y == 32f || p.y+p.height == 1048f)
    }
}
