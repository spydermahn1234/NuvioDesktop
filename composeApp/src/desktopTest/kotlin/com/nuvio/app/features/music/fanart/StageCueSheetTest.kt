package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.FanartShowRules.Word
import com.nuvio.app.features.tonight.StudioCue
import kotlin.test.*

class StageCueSheetTest {
    private val scenes = listOf(
        Scene(Kind.Title, 0, 3600, emptyList()),
        Scene(Kind.Line, 3600, 6000, listOf(Word("first", 4000, 5800))),
        Scene(Kind.Rest, 6000, 9600, emptyList()),
        Scene(Kind.Line, 9600, 12000, listOf(Word("second", 10000, 11500)))
    )

    @Test fun sceneAndLineIndicesStayDistinct() {
        val cues = listOf(StudioCue(3000, "Hush"), StudioCue(6000, "Fall"),
            StudioCue(10000, "Rise"), StudioCue(15500, "Reveal"), StudioCue(21000, "Photo"))
        val sheet = StageCueSheet.plan(cues, scenes, 20000, emptyList())
        assertEquals(mapOf(1 to "Hush"), sheet.styles)
        assertEquals(mapOf(1 to FanartDirector.Act.Rise), sheet.acts)
        assertEquals(15500L, sheet.reveal)
        assertTrue(sheet.photos.isEmpty())
        assertEquals(StageCueSheet(), StageCueSheet.plan(cues, scenes, 20000,
            listOf(4000L..5000L, 10500L..11500L, 16000L..16500L)))
    }

    @Test fun retimedGalleryRespectsSpacingAndBackwardsSeeks() {
        val base = ShotList(listOf(Shot(0, "a", "opening"), Shot(12000, "b", "verse"), Shot(24000, "c", "verse")))
        val sheet = StageCueSheet.plan(listOf(StudioCue(9000, "Photo"), StudioCue(10000, "Photo"),
            StudioCue(18000, "Photo")), scenes, 32000, emptyList())
        assertEquals(listOf(9000L, 18000L), sheet.photos)
        val gallery = listOf("a", "b", "c")
        val edited = sheet.edit(base, gallery, null)
        assertEquals("c", edited.at(18000)?.url)
        assertEquals("a", edited.at(8999)?.url)
        assertEquals("b", edited.at(9000)?.url)
        assertEquals("a", base.at(9000)?.url)
        assertEquals("a", sheet.edit(base, gallery, 9000L).at(9000)?.url)
        assertSame(base, sheet.edit(base, listOf("a"), null))
    }
}
