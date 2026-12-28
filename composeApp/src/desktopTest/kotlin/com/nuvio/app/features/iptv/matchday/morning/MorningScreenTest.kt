// FORK (Spyder): fork:morning-after, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday.morning

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nuvio.app.features.iptv.matchday.MatchdayNotesState
import com.nuvio.app.features.iptv.matchday.matchdayPicture
import com.nuvio.app.features.remote.RemotePad
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import org.jetbrains.skia.EncodedImageFormat

/** fork:morning-after - every page, walked with keys and drawn into build/test-screenshots (morning_*.png). [Stage.did] has everything that left the pages. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class MorningScreenTest {
    private class Turns : CoroutineDispatcher() {
        private val waiting = ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { waiting += block }
        fun drain() { while (true) (waiting.poll() ?: return).run() }
    }

    private inner class Stage(issues: List<MorningIssue>, open: MorningReader, wide: Int, high: Int, start: String?) {
        val store = MorningStore(PaperDisk()).also { s -> s.open(1); s.issues { _, _ -> issues }; s.read { open } }
        val desk = MorningDesk()
        val did = ArrayList<String>()
        var notes by mutableStateOf<MatchdayNotesState?>(null)
        var still by mutableStateOf(false)
        var gone = false
        var time = 1_000_000L
        private val turns = Turns()
        private val began = System.nanoTime()
        private val owner = object : LifecycleOwner { override val lifecycle = LifecycleRegistry.createUnsafe(this) }.also { it.lifecycle.currentState = Lifecycle.State.RESUMED }

        init { desk.open(MorningFrom.Home, start) }

        val scene = ImageComposeScene(wide, high, Density(1f), coroutineContext = turns) {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                val kept by store.state.collectAsState()
                MorningScreen(
                    desk, MorningHere(Issue.morning, Issue.zone, kept, Issue::clock, notes, { "print" }, more = true, still = still),
                    MorningDo(
                        reveal = { k, w -> did += if (w) "watched" else "reveal"; store.reveal(k, w, 1L) }, hide = { did += "hide"; store.hide(it, 2L) }, page = store::page, editorial = { did += "editorial" },
                        facts = { i, again -> did += "facts ${i.id}${if (again) " again" else ""}" }, drop = {}, leave = { gone = true },
                    ),
                    millis = { time },
                )
            }
        }

        val pad get() = assertNotNull(RemotePad.current.value)
        val chapter get() = desk.spot?.chapter
        /** Every word on the page, as a reader of the screen for the blind would get them. */
        fun words(): String {
            frame()
            fun all(n: SemanticsNode): List<String> = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + n.children.flatMap(::all)
            return scene.semanticsOwners.flatMap { all(it.unmergedRootSemanticsNode) }.joinToString(" | ")
        }
        fun frame() { turns.drain(); scene.render(System.nanoTime() - began).close() }
        fun run(ms: Long) { repeat(5) { frame() }; val end = System.nanoTime() + ms * 1_000_000; while (System.nanoTime() < end) { frame(); Thread.sleep(3) } }
        fun down(k: Key) = scene.sendKeyEvent(KeyEvent(k, KeyEventType.KeyDown))
        fun up(k: Key) = scene.sendKeyEvent(KeyEvent(k, KeyEventType.KeyUp))
        fun press(vararg keys: Any) = keys.forEach { k -> k as Key; time += 1_000L; down(k); up(k); repeat(4) { frame() } }
        fun shot(name: String) {
            run(900)
            val image = scene.render(System.nanoTime() - began)
            File(File("build/test-screenshots").apply { mkdirs() }, "morning_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            image.close()
        }
        fun close() = scene.close()
    }

    private fun stage(issues: List<MorningIssue> = Issue.issues, open: MorningReader = Issue.reader(4), wide: Int = 1920, high: Int = 1080, start: String? = issues.lastOrNull()?.key, test: Stage.() -> Unit) {
        val s = Stage(issues, open, wide, high, start)
        try { s.run(200); s.test() } finally { s.close() }
    }

    private val left = Key.DirectionLeft
    private val right = Key.DirectionRight
    private val up = Key.DirectionUp
    private val down = Key.DirectionDown
    private val ok = Key.Enter
    private val back = Key.Escape
    private val tells = Regex("""\d\s*[–-]\s*\d(?!\d)|Cole|Marsh|Vale|\bwins?\b|\bwon\b|\blost\b|\blead\b|points?\b|minutes to go""")
    private fun Stage.says(): String = (words() + " | " + pad.toString()).replace("2026–27", "")
    private fun Stage.silent() = says().let { assertFalse(tells.containsMatchIn(it), it) }

    @Test
    fun `locked, nothing on the page, to the phone or to a screen reader tells, and no key but the choice opens it`() = stage {
        shot("01_locked")
        silent()
        assertTrue("Manchester United v Northbridge Rovers" in words())
        press(up, down, right, right, right, right, left, up)
        silent(); assertEquals(emptyList(), did)
        // Straight to a chapter, to the contents and to More: the guard stands in front of all of them.
        for (spot in listOf(MorningSpot(MorningKind.Chapter, Issue.issue.key, MorningChapter.Turning), MorningSpot(MorningKind.Contents, Issue.issue.key), MorningSpot(MorningKind.More, Issue.issue.key))) {
            desk.push(spot); run(40); silent(); press(right, left, up, down); silent()
        }
        assertEquals(emptyList(), did)
    }

    @Test
    fun `an OK that was held or repeated reveals nothing`() = stage {
        down(ok); down(ok); time += 5_000L; down(ok); up(ok); run(40)
        silent(); assertEquals(emptyList(), did)
        time += 1_000L; press(ok)
        assertEquals(listOf("reveal", "facts demo-28"), did)
        assertTrue("Eight minutes to go." in words())
    }

    @Test
    fun `revealed, every page forth and back, and it says where it is`() = stage {
        press(ok); shot("02_cover")
        assertTrue("01 / 14" in words())
        press(up); assertEquals(MorningKind.Contents, desk.spot?.kind); shot("03_contents")
        press(down, down, right, ok); assertEquals(MorningChapter.Table, chapter)
        press(back); assertEquals(MorningKind.Contents, desk.spot?.kind); press(back)
        press(ok)
        val seen = ArrayList<MorningChapter?>()
        // It goes on where it was left.
        assertEquals(MorningChapter.Table, chapter)
        repeat(8) { press(left) }
        for (n in 4..15) { seen += chapter; shot("%02d_%s".format(n, chapter!!.id)); press(right) }
        assertEquals(MorningChapter.entries.toList(), seen.toList())
        assertEquals(MorningChapter.Season, chapter)
        assertTrue("14 / 14" in words())
        repeat(20) { press(left) }
        assertNull(chapter); assertFalse(gone)
        press(back); assertTrue(gone)
        assertEquals(listOf("reveal", "facts demo-28"), did)
    }

    @Test
    fun `an event opens in its place, and the keys come back from the list`() = stage(open = Issue.reader()) {
        press(ok, right); assertEquals(MorningChapter.Timeline, chapter)
        press(down, down, ok); assertTrue("Yellow card" in words()); shot("20_event")
        press(ok); assertFalse("Yellow card" in words())
        press(up, up); press(up); assertEquals(MorningKind.Contents, desk.spot?.kind)
    }

    @Test
    fun `hidden again it is hidden everywhere, Back included`() = stage(open = Issue.reader()) {
        press(ok, right, ok); assertEquals(MorningKind.More, desk.spot?.kind); shot("21_more")
        repeat(8) { press(down) }; press(ok)
        assertEquals("hide", did.last())
        silent()
        press(back); assertTrue(gone)
    }

    @Test
    fun `another profile sees the guard, and nothing of the page before it`() = stage(open = Issue.reader()) {
        press(ok, right, right); assertTrue("Cole" in words())
        store.close(); store.open(2); run(40)
        silent()
        press(back); silent()
    }

    @Test
    fun `the archive keeps quiet, opens each issue behind its own guard and comes back to its line`() = stage(open = Issue.reader(3, 4)) {
        press(right, right, ok); assertEquals(MorningKind.Archive, desk.spot?.kind); shot("22_archive"); silent()
        press(down, ok); assertEquals(Issue.issues[2].key, desk.spot?.issue); silent()
        press(back); assertEquals(Issue.issues[2].key, desk.focus[desk.spot!!.id])
        press(down, ok); assertTrue("United" in words()); shot("23_limited_cover")
        press(ok); assertTrue("Only the result is known" in words()); shot("16_limited")
        press(right); assertEquals(MorningChapter.Archive, chapter)
        assertEquals(listOf("facts demo-14"), did.distinct())
    }

    @Test
    fun `a correction while it is read takes the goal away, and the page that has gone gives its place`() = stage(open = Issue.reader()) {
        press(ok, right, right, right, right); assertEquals(MorningChapter.Numbers, chapter)
        store.issues { all, _ -> MorningRules.take(all, Issue.corrected, Issue.zone) }; run(60)
        assertFalse("Six on target" in words() || "2–1" in words())
        press(left); shot("24_corrected"); press(left, left, left); assertFalse("Cole" in words())
    }

    @Test
    fun `an editorial is one press, and the words here are there without it`() = stage(open = Issue.reader()) {
        press(ok); assertTrue("ahead for good" in words())
        press(ok); assertFalse("Editorial verdict" in words()); press(back)
        notes = MatchdayNotesState.Idle; run(40)
        press(ok); assertTrue("Editorial verdict" in words())
        repeat(8) { if (desk.focus[desk.spot!!.id] != "editorial") press(down) }
        shot("25_editorial_more"); press(ok)
        assertEquals("editorial", did.last()); assertEquals(MorningChapter.Verdict, chapter)
        notes = MatchdayNotesState.Failed; run(40)
        assertTrue("ahead for good" in words() && "will not try again by itself" in words())
        store.note(1, "print", "United had the last word."); run(40)
        assertTrue("United had the last word." in words() && "Written by ChatGPT" in words())
        press(ok); assertFalse("Editorial verdict" in words())
    }

    @Test
    fun `no issue, one that waits, long names, less motion and other screens`() {
        stage(emptyList(), MorningReader(), start = null) { assertTrue("There is no issue yet" in words()); shot("30_none"); press(ok); assertTrue(gone) }
        val waits = Issue.issue.copy(homeScore = null, awayScore = null, events = emptyList(), report = null)
        stage(listOf(waits), MorningReader(mapOf(waits.key to MorningAccess(true)))) { assertTrue("not confirmed" in words()); assertFalse("Reveal result" in words()); shot("31_waits") }
        val long = Issue.issue.copy(away = MorningTeam("9001", "Llanfairpwllgwyngyll and District Wanderers", "Llanfairpwll Wanderers"), events = Issue.issue.events.map { if (it.key == "g3") it.copy(player = "Maximiliano Fernández-Šeško") else it }, report = null)
        stage(listOf(long), MorningReader(mapOf(long.key to MorningAccess(true))), wide = 1280, high = 720) { still = true; shot("32_long_cover"); press(ok, right, right); shot("33_long_turning"); press(right); shot("33_long_player") }
        stage(open = Issue.reader(), wide = 3840, high = 2160) { shot("34_4k") }
        stage(open = Issue.reader(), wide = 1920, high = 1200) { press(up); shot("35_tall") }
    }

    @Test
    fun `its pictures are in the app`() = kotlinx.coroutines.runBlocking { MorningArt.entries.forEach { assertEquals(1920 to 1080, assertNotNull(matchdayPicture(it.file)).let { b -> b.width to b.height }) } }
}
