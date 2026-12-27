package com.nuvio.app.features.preroll

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun reading(id: String, long: Boolean = false) = FilmReading(id, "What matters?", if (long) "c".repeat(120) else "One reading.", if (long) "e".repeat(120) else "Watch him.")
private fun detail(id: String, topic: CraftTopic = CraftTopic.Camera, cue: String? = null) = FilmCraft(id, topic, "Where to look", "What is seen.", "What it does.", cue)

/** fork:film-guide - the pages, key by key, through the controller that the player's keys reach. */
class GuideViewTest {
    private val guide = FilmGuide(readings = listOf(reading("one"), reading("two", long = true)), craft = listOf(detail("a", cue = "The table"), detail("b", CraftTopic.Editing), detail("c", CraftTopic.Sound), detail("d", CraftTopic.Design)))
    private val cards = listOf(PostShowCard(PostShowCardKind.EasterEgg, "Hidden."), PostShowCard(PostShowCardKind.Ending, "It ends."))
    private val question = TriviaQuestion("Q?", listOf("a", "b", "c", "d"), 1)

    @BeforeTest @AfterTest
    fun fresh() {
        PostShowController.replayHost = null
        PostShowController.whatNext = null
        PostShowController.reset()
    }

    private fun show(guide: FilmGuide? = this.guide) = PostShowController.show(PostShowPack(cards, listOf(question), guide = guide))
    private fun press(vararg keys: PostShowKey) = keys.forEach(PostShowController::press)
    private val view get() = PostShowController.view
    private val actions get() = GuideViewRules.actions(view.guide!!, PostShowController.guideContext()!!)
    private val focus get() = GuideViewRules.focus(view.guide!!, actions)
    private fun choose(action: GuideAction) {
        repeat(8) { press(PostShowKey.Left) }
        repeat(actions.indexOf(action)) { press(PostShowKey.Right) }
        assertEquals(action, focus)
        press(PostShowKey.Select)
    }

    private fun openEnding() {
        press(PostShowKey.Right, PostShowKey.Down, PostShowKey.Select)
        assertEquals(GuidePage.Ending, view.guide!!.page)
    }

    @Test
    fun `the cards go as they did, with and without a guide`() {
        for (g in listOf(guide, null)) {
            fresh(); show(g)
            press(PostShowKey.Select, PostShowKey.Right)
            assertEquals(PreShowStage.Question(0, null), view.stage)
            press(PostShowKey.Option2)
            assertEquals(1, (view.stage as PreShowStage.Question).picked)
            press(PostShowKey.Select)
            assertFalse(PostShowController.active.value)
        }
        // With nothing to open, Down holds a card, as before.
        fresh(); show(null)
        press(PostShowKey.Down)
        assertTrue(view.held)
    }

    @Test
    fun `left and right in a reading do not move the card under it, and back restores it`() {
        show(); openEnding()
        val card = view.stage
        press(PostShowKey.Right, PostShowKey.Right, PostShowKey.Left, PostShowKey.Option2, PostShowKey.Up, PostShowKey.Down)
        assertEquals(card, view.stage)
        press(PostShowKey.Back)
        assertNull(view.guide)
        assertEquals(card to 0, view.stage to view.door)
        assertTrue(view.waits)
        press(PostShowKey.Back)
        assertFalse(PostShowController.active.value)
    }

    @Test
    fun `another reading goes round, and a long one keeps its clue one press away`() {
        show(); openEnding()
        assertEquals(listOf(GuideAction.AnotherReading, GuideAction.Notebook, GuideAction.BackToCredits), actions)
        press(PostShowKey.Select)
        assertEquals("two", view.guide!!.itemId)
        assertEquals(GuideAction.AnotherReading, focus)
        choose(GuideAction.ShowClue)
        assertTrue(view.guide!!.open)
        assertEquals(GuideAction.BackToReading, focus)
        press(PostShowKey.Select)
        assertFalse(view.guide!!.open)
        choose(GuideAction.AnotherReading)
        assertEquals("one", view.guide!!.itemId)
    }

    @Test
    fun `zero, one and two readings all leave a word to stand on`() {
        for (n in 0..2) {
            fresh()
            show(guide.copy(readings = guide.readings.take(n), craft = emptyList()))
            press(PostShowKey.Right)
            assertEquals(if (n == 0) 0 else 1, PostShowController.doors.size)
            if (n == 0) continue
            press(PostShowKey.Down, PostShowKey.Select)
            assertEquals(n == 2, GuideAction.AnotherReading in actions)
            assertEquals(GuideAction.BackToCredits, actions.last())
        }
    }

    @Test
    fun `from a reading into the notebook and back into the reading`() {
        show(); openEnding()
        press(PostShowKey.Select)
        choose(GuideAction.Notebook)
        assertEquals(GuidePage.Notebook, view.guide!!.page)
        choose(GuideAction.Sound)
        assertEquals("c", view.guide!!.itemId)
        // It is the only sound there is.
        assertFalse(GuideAction.Sound in actions)
        choose(GuideAction.NextDetail)
        assertEquals(GuideAction.Done, focus)
        press(PostShowKey.Select)
        assertEquals("two" to GuideAction.Notebook, view.guide!!.itemId to focus)
        press(PostShowKey.Back, PostShowKey.Up, PostShowKey.Right)
        assertEquals(PreShowStage.Question(0, null), view.stage)
    }

    @Test
    fun `the cue is shown in place, and only where there is one`() {
        show()
        press(PostShowKey.Down, PostShowKey.Select)
        assertEquals(GuidePage.Notebook, view.guide!!.page)
        choose(GuideAction.LookFor)
        assertTrue(view.guide!!.open)
        choose(GuideAction.HideCue)
        choose(GuideAction.NextDetail)
        assertFalse(GuideAction.LookFor in actions)
    }

    @Test
    fun `a lone detail without a sound still has a way back`() {
        show(guide.copy(readings = emptyList(), craft = listOf(detail("a"))))
        press(PostShowKey.Down, PostShowKey.Select)
        assertEquals(listOf(GuideAction.Done), actions)
        press(PostShowKey.Select)
        assertNull(view.guide)
        assertTrue(PostShowController.active.value)
    }

    @Test
    fun `after the credits the last word is what next only when something follows`() {
        show(); openEnding()
        press(PostShowKey.Right, PostShowKey.Right)
        PostShowController.onEnded()
        assertTrue(PostShowController.active.value)
        assertEquals(GuideAction.Done, focus)
        PostShowController.whatNext = { true }
        assertEquals(GuideAction.WhatNext, actions.last())
        choose(GuideAction.WhatNext)
        assertFalse(PostShowController.showing)
    }

    @Test
    fun `the card's time stands still while somebody reads`() {
        show(); openEnding()
        val before = view
        PostShowController.autoAdvance()
        assertEquals(before, view)
    }

    @Test
    fun `closing forgets the page, and nothing opens it again`() {
        show(); openEnding()
        PostShowController.close()
        assertNull(view.guide)
        press(PostShowKey.Select)
        PostShowController.act(GuideAction.Notebook)
        PostShowController.open(GuideDoor.Ending("one"))
        assertNull(view.guide)
        assertFalse(PostShowController.showing)
    }

    private class Host(private val works: Boolean = true) : FilmReplayHost {
        var over: (() -> Unit)? = null
        var stops = 0
        override fun clipFor(itemId: String) = if (itemId == "one") ReplayClip(itemId, "e", 0, 1) else null
        override fun play(clip: ReplayClip, onOver: () -> Unit): Boolean { over = onOver; return works }
        override fun stop() { stops++ }
    }

    @Test
    fun `a replay is offered only by a host that can, and every way out of it leads to the same page once`() {
        show(); openEnding()
        assertFalse(GuideAction.RewatchEnding in actions)
        val host = Host()
        PostShowController.replayHost = host
        choose(GuideAction.RewatchEnding)
        val page = assertNotNull(view.guide)
        assertTrue(page.previewing)
        press(PostShowKey.Right, PostShowKey.Select)
        assertEquals(page, view.guide)
        press(PostShowKey.Back)
        assertEquals(page.copy(previewing = false) to 1, view.guide to host.stops)
        // Its own end comes in late: nothing happens again.
        press(PostShowKey.Left)
        val after = view
        host.over!!()
        assertEquals(after, view)

        PostShowController.replayHost = Host(works = false)
        choose(GuideAction.RewatchEnding)
        assertFalse(view.guide!!.previewing)

        val third = Host()
        PostShowController.replayHost = third
        choose(GuideAction.RewatchEnding)
        PostShowController.close()
        assertEquals(1, third.stops)
        third.over!!()
        assertNull(view.guide)
    }

    @Test
    fun `only a measured clip of the same cut may be played`() {
        val media = ReplayMedia("cut", 1_000, seekable = true)
        val good = ReplayClip("a", "cut", 10, 20)
        fun ok(clip: ReplayClip = good, m: ReplayMedia? = media) = ReplayRules.clipFor("a", listOf(clip), m) != null
        assertTrue(ok())
        assertFalse(ok(good.copy(edition = "director's cut")))
        assertFalse(ok(good.copy(startMs = -1)))
        assertFalse(ok(good.copy(startMs = 20, endMs = 10)))
        assertFalse(ok(good.copy(endMs = 1_001)))
        assertFalse(ok(good.copy(itemId = "b")))
        assertFalse(ok(m = media.copy(durationMs = 0)))
        assertFalse(ok(m = media.copy(seekable = false)))
        assertFalse(ok(m = media.copy(edition = null)))
        assertFalse(ok(m = null))
    }
}
