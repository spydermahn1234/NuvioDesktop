// FORK (Spyder): fork:matchday, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import com.nuvio.app.features.iptv.IptvWallItem
import com.nuvio.app.features.livescores.LiveMatch
import com.nuvio.app.features.livescores.MatchPhase
import com.nuvio.app.features.remote.RemoteLiveTv
import com.nuvio.app.features.remote.RemoteLiveTvDo
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import org.jetbrains.skia.EncodedImageFormat

/**
 * fork:matchday - every page on the invented evening, walked with keys and drawn into build/test-screenshots (matchday_*.png).
 * [Stage.did] has everything that ever left the pages: a walk that is only looking leaves it empty.
 */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class MatchdayScreenTest {
    private class Turns : CoroutineDispatcher() {
        private val waiting = ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { waiting += block }
        fun drain() { while (true) (waiting.poll() ?: return).run() }
    }

    private inner class Stage(first: Int, wide: Int, high: Int, val extras: Boolean) {
        val desk = MatchdayDesk()
        val did = ArrayList<String>()
        var now by mutableStateOf(Demo.snaps[first].seenAt!!)
        var channels by mutableStateOf(Demo.channels)
        var reminded by mutableStateOf(emptySet<String>())
        var reminders by mutableStateOf(emptyList<Pair<String, String>>())
        var report by mutableStateOf<((LiveMatch) -> MatchdayReport?)?>({ Demo.report(it, now) })
        var next by mutableStateOf(true)
        var gone = false
        var morning by mutableStateOf<(() -> Unit)?>(null)
        private val turns = Turns()
        private val began = System.nanoTime()
        private val owner = object : LifecycleOwner { override val lifecycle = LifecycleRegistry.createUnsafe(this) }.also { it.lifecycle.currentState = Lifecycle.State.RESUMED }

        init { desk.enter(1, "p"); desk.show(IptvWallItem.Match(Demo.match(first)), Demo.snaps[first].seenAt) }

        private val scene = ImageComposeScene(wide, high, Density(1f), coroutineContext = turns) {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                val snap = desk.snap ?: return@CompositionLocalProvider
                MatchdayScreen(
                    desk,
                    MatchdayHere(
                        now, Demo.zone, snap, if (extras) report?.invoke(snap.match) else null, Demo.calendar.takeIf { extras }, Demo.tableBefore.takeIf { extras }, more = extras, channels = channels, reminded = reminded, reminders = reminders,
                        results = listOf("a" to "Eastford 0–0 Westmere", "b" to "Kingsport 1–2 Southbank"), canOpenNext = next, clock = Demo::clock,
                    ),
                    MatchdayDo(
                        watch = { did += "watch ${it.name}"; it in channels }, remind = { did += "remind ${it.name}"; reminded = reminded + it.key; true }, forget = { id -> did += "forget $id"; reminders = reminders.filterNot { it.first == id } },
                        retry = { did += "retry" }, more = {}, dates = {}, openNext = { did += "open ${it.id}" }, week = { did += "week" }, analyse = { did += "analyse" }, leave = { gone = true }, morning = morning,
                    ),
                )
            }
        }

        val word get() = desk.focus[desk.place]?.word
        val phone get() = assertNotNull(RemoteLiveTv.current.value)
        val labels get() = phone.items.map { it.title }
        fun to(i: Int) { now = Demo.snaps[i].seenAt!!; desk.see(Demo.snaps[i]); run(80) }
        fun frame() { turns.drain(); scene.render(System.nanoTime() - began).close() }
        fun run(ms: Long) { repeat(5) { frame() }; val end = System.nanoTime() + ms * 1_000_000; while (System.nanoTime() < end) { frame(); Thread.sleep(3) } }
        fun press(vararg keys: Any) = keys.forEach { k -> k as Key; scene.sendKeyEvent(KeyEvent(k, KeyEventType.KeyDown)); scene.sendKeyEvent(KeyEvent(k, KeyEventType.KeyUp)); repeat(4) { frame() } }
        /** To the word [id] with Right, as the viewer would, and OK. */
        fun open(id: String) {
            repeat(12) { if (word == id) return press(ok); press(right) }
            error("no word $id on ${desk.place}")
        }
        fun shot(name: String) {
            run(900)
            val image = scene.render(System.nanoTime() - began)
            File(File("build/test-screenshots").apply { mkdirs() }, "matchday_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            image.close()
        }
        fun close() = scene.close()
    }

    private fun stage(first: Int = 0, wide: Int = 1920, high: Int = 1080, extras: Boolean = true, test: Stage.() -> Unit) {
        val s = Stage(first, wide, high, extras)
        try { s.run(300); s.test() } finally { s.close() }
    }

    private val left = Key.DirectionLeft
    private val right = Key.DirectionRight
    private val up = Key.DirectionUp
    private val down = Key.DirectionDown
    private val ok = Key.Enter
    private val back = Key.Escape

    @Test
    fun `before the match, all pages, and looking does nothing`() = stage {
        assertEquals("team", word)
        shot("01_programme")
        open("story"); shot("02_story")
        open("preview"); shot("03_preview")
        press(back); assertEquals(MatchdayPlace.Story, desk.place); assertEquals("preview", word)
        press(back); assertEquals("story", word)
        open("team"); shot("04_team")
        open("other"); shot("04_others")
        press(back); open("tactics"); shot("05_tactics")
        open("where"); shot("06_watch")
        assertEquals(emptyList(), did)
        press(back, back, back); assertEquals(MatchdayPlace.Now, desk.place)
        assertFalse(gone)
        press(back); assertTrue(gone)
    }

    @Test
    fun `a reminder is set once and the channel is left alone`() = stage {
        open("where")
        assertEquals("remind", word)
        press(ok); run(60); press(ok); run(60)
        assertEquals(listOf("remind Arena One"), did)
        assertEquals("remind", word)
        // Coverage has begun: the same place says Watch now, and the keys went to its neighbour.
        now = Demo.at("19:31"); run(60)
        assertEquals("choose", word)
        press(left, ok)
        assertEquals("watch Arena One", did.last())
    }

    @Test
    fun `a maybe is only for who chooses it, and a name in the feed is no channel`() = stage {
        channels = Demo.channels.filter { it.maybe }; run(60)
        open("where"); shot("06_maybe")
        assertEquals("choose", word)
        press(ok); shot("06_channels")
        assertEquals(emptyList(), did)
        press(ok); assertEquals(listOf("remind Sport Extra"), did)
        channels = emptyList(); run(60)
        press(back)
        assertEquals(listOf("Programme"), labels)
    }

    @Test
    fun `five answers, no page takes the keys and nothing starts`() = stage {
        assertTrue(phone.sub.startsWith("Man Utd v Rovers"))
        open("story"); val at = word
        for (i in 1..4) { to(i); assertEquals(MatchdayPlace.Story, desk.place); assertEquals(at, word) }
        assertTrue(phone.sub.startsWith("Man Utd 2–1 Rovers, FT"))
        assertEquals(emptyList(), did)
    }

    @Test
    fun `the first page follows the match, and Watch never takes the keys by itself`() = stage {
        assertEquals("team", word)
        to(1); assertEquals("events", word); assertEquals("United lead", phone.heading); shot("07_live")
        open("events"); shot("07_events"); press(up, up, down, down, down); press(back)
        to(2); assertEquals("events", word); assertEquals("All square", phone.heading); shot("08_half")
        open("stats"); shot("08_stats"); press(back)
        to(3); assertEquals("programme", word)
        open("programme"); assertTrue(phone.sub.startsWith("Man Utd 1–1 Rovers, 52'")); shot("07_programme"); press(back)
        to(4); assertEquals("Cole wins it", phone.heading); assertTrue(word != "watch"); shot("09_report")
        open("ratings"); shot("10_ratings"); press(back)
        open("table"); shot("11_table"); open("results"); shot("11_results"); press(back, back)
        open("next"); shot("12_next"); open("fixture"); open("week")
        assertEquals(listOf("open next", "week"), did)
    }

    @Test
    fun `a goal that is taken away takes all that was said of it`() = stage(4) {
        desk.see(Demo.snaps[4])
        assertEquals("Cole wins it", phone.heading)
        open("table"); assertEquals("Up to fourth", phone.heading)
        val m = Demo.match(4)
        val stale = Demo.report(m, 0L)
        report = { stale }
        desk.see(MatchdaySnap(m.copy(homeScore = 1, incidents = m.incidents.filter { it.key != "g3" }), now + 1)); run(80)
        assertEquals("The bigger picture", phone.heading)
        press(back)
        assertEquals("All square", phone.heading)
        assertFalse(labels.any { it == "Player ratings" || it == "League table" })
        shot("09_corrected")
    }

    @Test
    fun `the magazine is a word of the report, only while there is an issue`() = stage(4) {
        assertFalse("The Morning After" in labels)
        morning = { did += "morning" }; run(60)
        assertTrue("The Morning After" in labels)
        open("morning"); assertEquals(listOf("morning"), did)
    }

    @Test
    fun `late answers are given their age, and the next one puts it right`() = stage(2) {
        assertEquals("All square", phone.heading)
        now = Demo.at("20:53"); run(80)
        assertEquals("United 1–1 Rovers", phone.heading)
        assertTrue(phone.sub.startsWith("Man Utd 1–1 Rovers, at 20:48"))
        shot("13_limited")
        assertEquals(emptyList(), did)
        open("retry"); assertEquals(listOf("retry"), did)
        desk.see(Demo.snaps[2].copy(seenAt = now)); run(80)
        assertEquals("All square", phone.heading)
        assertTrue(word != "watch")
    }

    @Test
    fun `with the feed alone there is nothing that it does not say`() = stage(extras = false) {
        assertEquals(listOf("Where to watch"), labels)
        shot("20_core_programme")
        to(1); to(2)
        assertEquals(listOf("Match events", "Programme"), labels)
        shot("21_core_half")
        to(4)
        assertEquals("Cole wins it", phone.heading)
        assertEquals(listOf("Match events", "Programme"), labels)
        shot("22_core_report")
    }

    @Test
    fun `no start, long names, and a small and a tall screen`() {
        val long = Demo.match(0).copy(startEpochMs = null, away = Demo.away.copy(name = "Llanfairpwllgwyngyll and District Wanderers", shortName = "Llanfairpwll Wanderers"))
        stage(wide = 1280, high = 720) {
            desk.show(IptvWallItem.Match(long), now); run(80)
            assertTrue("Time to be confirmed" in phone.sub)
            shot("30_long")
        }
        stage(2, 3840, 2160) { shot("31_4k") }
        stage(0, 1920, 1200) { open("team"); shot("32_tall") }
    }

    @Test
    fun `put off, nothing counts down and reminders are only the viewer's to change`() = stage {
        reminders = listOf("r1" to "19:30  Arena One")
        desk.see(MatchdaySnap(Demo.match(0).copy(phase = MatchPhase.Postponed, statusName = "STATUS_POSTPONED"), now + 1)); run(80)
        assertEquals("Postponed", phone.heading)
        assertFalse(labels.any { it == "Where to watch" })
        assertEquals(emptyList(), did)
        shot("14_postponed")
        open("reminders"); shot("14_reminders")
        assertEquals(emptyList(), did)
        press(up, ok); run(60)
        assertEquals(listOf("forget r1"), did)
    }

    @Test
    fun `the phone opens pages and starts nothing`() = stage(1) {
        assertFalse("Watch" in labels)
        RemoteLiveTv.act(RemoteLiveTvDo.Item("matchday", labels.indexOf("Match events"))); run(80)
        assertEquals(MatchdayPlace.Events, desk.place)
        assertEquals(emptyList(), did)
    }

    @Test
    fun `its pictures are in the app`() = kotlinx.coroutines.runBlocking { MatchdayArt.entries.forEach { assertEquals(1920 to 1080, assertNotNull(it.load()).let { b -> b.width to b.height }) } }

    @Test
    fun `another profile or playlist keeps nothing`() = stage(4) {
        desk.enter(1, "p"); assertTrue(desk.open)
        desk.enter(2, "p"); assertFalse(desk.open)
        desk.show(IptvWallItem.Match(Demo.match(0)), 0L)
        assertEquals(MatchPhase.Before, desk.snap!!.match.phase)
    }
}
