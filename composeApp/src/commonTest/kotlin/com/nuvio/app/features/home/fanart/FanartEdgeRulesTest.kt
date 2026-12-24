// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.home.fanart

import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.shelves.ShelfCard
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:fanart-look edges - how full a title is, and what the edges say. */
class FanartEdgeRulesTest {
    private fun started(fraction: Float, resume: Float? = null, next: Boolean = false) = ShelfCard.Progress(
        ContinueWatchingItem(
            parentMetaId = "tt1", parentMetaType = "movie", videoId = "tt1", title = "Northbound", subtitle = "", imageUrl = null,
            resumePositionMs = 0L, resumeProgressFraction = resume, durationMs = 0L, progressFraction = fraction, isNextUp = next,
        ),
    )

    @Test
    fun onlyAStartedTitleIsItsOwnProgress() {
        assertEquals(0.55f, FanartEdgeRules.share(started(0.55f)))
        // A service that knows only the percentage.
        assertEquals(0.4f, FanartEdgeRules.share(started(0f, resume = 0.4f)))
        assertNull(FanartEdgeRules.share(started(0f)))
        assertNull(FanartEdgeRules.share(started(0.5f, next = true)))
        assertNull(FanartEdgeRules.share(ShelfCard.Meta(MetaPreview(id = "tt2", type = "movie", name = "Low Light"))))
        assertNull(FanartEdgeRules.share(null))
    }

    @Test
    fun theSlashStaysInsideTheWord() {
        assertTrue(FanartEdgeRules.share(started(0.001f))!! > 0.02f)
        assertTrue(FanartEdgeRules.share(started(1f))!! < 0.98f)
    }

    @Test
    fun theLinesOfALongTitleFillOneAfterTheOther() {
        assertEquals(listOf(0.5f, 0f), FanartEdgeRules.lines(listOf(100f, 100f), 0.25f))
        assertEquals(listOf(1f, 0.5f), FanartEdgeRules.lines(listOf(100f, 100f), 0.75f))
        assertEquals(listOf(0.3f), FanartEdgeRules.lines(listOf(10f), 0.3f))
    }

    @Test
    fun theEdgesSayWhereTheArrowsGo() {
        val rows = listOf("Continue watching", "New films", "Trending")
        assertEquals(FanartEdgeNames("Trending", "New films"), FanartEdgeRules.beside(rows, 0))
        assertEquals(FanartEdgeNames("New films", "Continue watching"), FanartEdgeRules.beside(rows, 2))
        // Days are not a ring.
        assertEquals(FanartEdgeNames(null, "New films"), FanartEdgeRules.beside(rows, 0, wraps = false))
        assertEquals(FanartEdgeNames("New films", null), FanartEdgeRules.beside(rows, 2, wraps = false))
        assertEquals(FanartEdgeNames(null, null), FanartEdgeRules.beside(rows.take(1), 0))
        assertEquals(FanartEdgeNames(null, null), FanartEdgeRules.beside(emptyList(), 0))
    }
}
