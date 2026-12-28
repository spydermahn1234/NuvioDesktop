// FORK (Spyder): fork:curator, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.curator

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class CuratorNavTest {
    private val cover = CuratorPlace.Cover("a")
    private val contents = CuratorPlace.Contents("a")

    @Test
    fun backFindsEachPageAsItWas() {
        val nav = CuratorNav()
        nav.go(cover)
        nav.go(CuratorPlace.Intro("a"))
        nav.go(contents)
        val words = CuratorPages.contents(CuratorPages.Works(matched = true, playable = true, premiere = false))
        nav.setRow(contents, 4)
        nav.setWord(contents, words, 2)
        nav.go(CuratorPlace.Pick("a", "p5"))
        nav.go(CuratorPlace.Links("a", "p5"))
        nav.go(CuratorPlace.Pick("a", "p3"))
        // The first pick is open already: it is gone back to, and the pages do not pile up.
        nav.go(CuratorPlace.Pick("a", "p5"))
        assertEquals(listOf(cover, CuratorPlace.Intro("a"), contents, CuratorPlace.Pick("a", "p5")), nav.stack.toList())
        nav.back()
        assertEquals(contents, nav.place)
        assertEquals(4, nav.row(contents))
        assertEquals(CuratorDo.SaveIssue, words[nav.word(contents, words)])
        nav.back()
        nav.back()
        assertFalse(nav.back())
    }

    @Test
    fun theNewsstandIsThereOnce() {
        val nav = CuratorNav()
        nav.go(cover)
        repeat(5) {
            nav.go(CuratorPlace.Newsstand)
            nav.setRow(CuratorPlace.Newsstand, 1)
            nav.go(CuratorPlace.Cover(if (it % 2 == 0) "a" else "b"))
        }
        assertEquals(3, nav.stack.size)
        nav.back()
        assertEquals(CuratorPlace.Newsstand, nav.place)
        assertEquals(1, nav.row(CuratorPlace.Newsstand))
    }

    @Test
    fun aWordThatGoesLeavesAnotherInFocus() {
        val nav = CuratorNav()
        val pick = CuratorPlace.Pick("a", "p1")
        nav.go(pick)
        val all = CuratorPages.pick(CuratorPages.Works(true, true, true), last = false, linked = true)
        nav.setWord(pick, all, all.lastIndex)
        val fewer = CuratorPages.pick(CuratorPages.Works(true, true, false), last = true, linked = false)
        assertEquals(CuratorDo.All, fewer[nav.word(pick, fewer)])
        // Up and Down keep the word.
        nav.setWord(pick, all, all.indexOf(CuratorDo.SavePick))
        nav.swap(CuratorPlace.Pick("a", "p2"))
        assertEquals(CuratorDo.SavePick, all[nav.word(nav.place!!, all)])
    }

    @Test
    fun whatIsNotFoundIsNeverPlayed() {
        val unknown = CuratorPages.Works(matched = false, playable = true, premiere = true)
        assertEquals(listOf(CuratorDo.Read, CuratorDo.Find, CuratorDo.SaveIssue), CuratorPages.contents(unknown))
        assertEquals(listOf(CuratorDo.Find, CuratorDo.SavePick, CuratorDo.All), CuratorPages.pick(unknown, last = true, linked = false))
        // Music is off: an album can only be read.
        assertEquals(listOf(CuratorDo.Read, CuratorDo.SaveIssue), CuratorPages.contents(CuratorPages.Works(true, playable = false, premiere = false)))
    }
}
