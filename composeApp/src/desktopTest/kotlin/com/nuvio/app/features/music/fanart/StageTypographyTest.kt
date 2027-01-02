package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartShowRules.Word
import com.nuvio.app.features.music.fanart.StageStory.Mark
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StageTypographyTest {
    private val words = listOf(Word("under", 0, 400), Word("the", 400, 950),
        Word("sky", 950, 1750, held = true), Word("tonight", 1750, 2800))

    @Test fun heldWordGetsOneAccentAndQuickLinesStayEven() {
        val plan = StageTypography.plan(words, Mark.Sustain, 900, false, 1080f)
        assertEquals(2, plan.focus)
        assertEquals(listOf(700, 700, 900, 700), words.indices.map { plan.weight(it) })
        val fast = StageTypography.plan(words, Mark.Strong, 900, true, 1080f)
        assertNull(fast.focus)
        assertTrue(words.indices.all { fast.weight(it) == 800 })
        val quiet = StageTypography.plan(words, Mark.Quiet, 500, false, 1080f)
        assertTrue(quiet.tracking > fast.tracking && quiet.weight(2) < plan.weight(2))
    }

    @Test fun keepTheArticleWithItsNounUnlessTheSingerPauses() {
        val widths = listOf(2f, 1f, 1f, 2f)
        fun split(line: List<Word>) = FanartShowRules.split(widths, 2,
            StageTypography.plan(line, Mark.Plain, 700, false, 1080f))
        assertEquals(listOf(0..1, 2..3), FanartShowRules.split(widths, 2))
        assertTrue(split(words).first().last != 1)
        assertEquals(1, split(words.mapIndexed { i, w -> if (i == 1) w.copy(toMs = 650) else w }).first().last)
        assertEquals(1, split(words.mapIndexed { i, w -> if (i == 1) w.copy(text = "then,") else w }).first().last)
    }

    @Test fun shortScreensKeepTheWholePhraseAboveTheLowerMargin() {
        val plan = StageTypography.plan(words, Mark.Plain, 700, false, 800f)
        val cells = FanartShowRules.poster(listOf(2f, 1f, 1f, 2f), typography = plan)
        assertEquals(words.size, cells.size)
        assertTrue(cells.all { it.base <= 665f && it.x >= 59f && it.x + it.width <= 1861f })
        assertTrue(cells.zipWithNext().all { (a,b) -> a.row < b.row || a.x < b.x })
    }
}
