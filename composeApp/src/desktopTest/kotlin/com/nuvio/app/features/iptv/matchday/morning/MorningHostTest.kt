// FORK (Spyder): fork:morning-after, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday.morning

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartWord
import com.nuvio.app.features.iptv.matchday.MatchdayLoader
import com.nuvio.app.features.iptv.matchday.MatchdaySource
import com.nuvio.app.features.livescores.LiveMatch
import com.nuvio.app.features.navbar.NavBarEntry
import com.nuvio.app.features.profiles.ProfileRepository
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** fork:morning-after - the magazine on a source: what is asked for, when, and what is kept of it. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class MorningHostTest {
    private class Source(val report: Boolean = true) : MatchdaySource {
        val asked = CopyOnWriteArrayList<String>()
        override fun knows(match: LiveMatch) = true
        override suspend fun report(match: LiveMatch) = Issue.report.takeIf { report && match.id == it.matchId }.also { asked += "report ${match.id}" }
        override suspend fun calendar(teamId: String) = Issue.calendar.also { asked += "dates $teamId" }
    }

    private inner class Room(disk: PaperDisk, val source: Source, open: Boolean) {
        val store = MorningStore(disk).also { it.open(ProfileRepository.activeProfileId) }
        val desk = MorningDesk()
        var left = false
        private val owner = object : LifecycleOwner { override val lifecycle = LifecycleRegistry.createUnsafe(this) }.also { it.lifecycle.currentState = Lifecycle.State.RESUMED }
        private val loader = MatchdayLoader(CoroutineScope(Dispatchers.Default), source)
        init {
            if (open) store.issues { all, r -> MorningRules.take(all, Issue.final, Issue.zone, r) }
            desk.open(MorningFrom.Home, MorningRules.front(store.state.value.issues, System.currentTimeMillis().coerceAtLeast(Issue.morning), Issue.zone)?.key)
        }
        private val scene = ImageComposeScene(960, 540, Density(1f)) {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) { MorningHost(MorningFrom.Home, { left = true }, desk = desk, store = store, loader = loader, notes = null) }
        }
        private val began = System.nanoTime()
        fun run(ms: Long) { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { scene.render(System.nanoTime() - began).close(); Thread.sleep(5) } }
        fun until(what: String, done: () -> Boolean) { val end = System.currentTimeMillis() + 15_000; while (!done()) { check(System.currentTimeMillis() < end) { "$what: ${source.asked}" }; run(10) } }
        fun press(k: Key) { scene.sendKeyEvent(KeyEvent(k, KeyEventType.KeyDown)); scene.sendKeyEvent(KeyEvent(k, KeyEventType.KeyUp)); run(60) }
        fun close() = scene.close()
    }

    @Test
    fun `a locked issue asks for no report, an open one once, and it is there after a restart`() {
        val disk = PaperDisk()
        val a = Room(disk, Source(), open = true)
        a.until("the season") { a.store.state.value.issues.size == 4 }
        a.run(MORNING_ARM_MS + 200)
        assertEquals(listOf("dates 360"), a.source.asked.toList())
        assertEquals(1, a.store.state.value.issues.first { it.id == "demo-28" }.number)
        a.press(Key.Enter)
        a.until("the report") { a.store.state.value.issues.any { it.report != null } }
        a.press(Key.DirectionRight); a.press(Key.DirectionRight); a.run(200)
        assertEquals(listOf("dates 360", "report demo-28"), a.source.asked.toList())
        a.close()
        val b = Room(disk, Source(), open = false)
        b.run(300)
        val kept = b.store.state.value.issues.first { it.id == "demo-28" }
        assertEquals(Issue.report.stats, kept.report?.stats)
        assertEquals("next", kept.next?.id)
        assertFalse(b.source.asked.any { it.startsWith("report") })
        b.press(Key.Escape); assertTrue(b.left)
        b.close()
    }

    @Test
    fun `without an answer there is the short edition`() {
        val a = Room(PaperDisk(), Source(report = false), open = false)
        a.until("the season") { a.store.state.value.issues.size == 3 && a.desk.spot?.issue != null }
        assertEquals("demo-21", a.store.state.value.issues.first { it.key == a.desk.spot?.issue }.id)
        a.run(MORNING_ARM_MS + 200); a.press(Key.Enter)
        a.until("asked") { a.source.asked.any { it == "report demo-21" } }
        val i = a.store.state.value.issues.first { it.id == "demo-21" }
        assertTrue(a.store.state.value.reader.open(i.key) && MorningRules.limited(i))
        a.close()
    }

    @Test
    fun `the word is on the Home line only while it is switched on`() {
        assertFalse(FanartWord.Morning in FanartRules.words(NavBarEntry.entries))
        val on = FanartRules.words(NavBarEntry.entries, morning = true)
        assertEquals(listOf(FanartWord.Morning, FanartWord.Settings), on.takeLast(2))
        assertEquals(FanartRules.words(NavBarEntry.entries), on - FanartWord.Morning)
    }
}
