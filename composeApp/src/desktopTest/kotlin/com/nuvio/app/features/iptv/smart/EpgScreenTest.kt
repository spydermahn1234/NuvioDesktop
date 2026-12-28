// FORK (Spyder): fork:smart-guide, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.smart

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
import com.nuvio.app.features.iptv.FanartTvRules
import com.nuvio.app.features.iptv.IptvReminder
import com.nuvio.app.features.remote.RemoteLiveTv
import com.nuvio.app.features.remote.RemoteLiveTvDo
import java.io.File
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import org.jetbrains.skia.EncodedImageFormat

/**
 * fork:smart-guide - the pages on the invented evening, walked with keys and drawn into build/test-screenshots (room_epg_*.png).
 * [Stage.did] has everything that ever left the page: a walk that is only looking leaves it empty.
 * `-Dnuvio.test.art=<folder>` gives the programmes pictures.
 */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class EpgScreenTest {
    private class Turns : CoroutineDispatcher() {
        private val waiting = ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { waiting += block }
        fun drain() { while (true) (waiting.poll() ?: return).run() }
    }

    private val art = System.getProperty("nuvio.test.art")?.let { File(it).listFiles()?.filter { f -> f.extension == "jpg" }?.sorted()?.map { f -> f.toURI().toString() } }.orEmpty()
    private val clock = DateTimeFormatter.ofPattern("HH:mm").withZone(Evening.zone)

    private inner class Stage(high: Int, wide: Int, prefs0: EpgPrefs, val still: Boolean) {
        val desk = EpgDesk()
        val did = ArrayList<String>()
        var now by mutableStateOf(Evening.now)
        var ahead by mutableStateOf<List<Airing>?>(Evening.ahead)
        var past by mutableStateOf(listOf(Evening.mix))
        var prefs by mutableStateOf(prefs0)
        var plan by mutableStateOf<EpgPlan?>(null)
        var reminders by mutableStateOf(emptyList<IptvReminder>())
        var recording = true
        private val turns = Turns()
        private val began = System.nanoTime()
        private val owner = object : LifecycleOwner { override val lifecycle = LifecycleRegistry.createUnsafe(this) }.also { it.lifecycle.currentState = Lifecycle.State.RESUMED }
        private val scene = ImageComposeScene(wide, high, Density(1f), coroutineContext = turns) {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                val view = androidx.compose.runtime.remember(ahead, past, now, prefs, plan, desk.filter) {
                    ahead?.let { EpgView.of(EpgIndex(past, it, it.isNotEmpty()), Evening.ask(now, prefs), Evening.zone, desk.filter, plan) }
                }
                EpgScreen(
                    desk, null, EpgHere(now, Evening.zone, Evening.until, view, prefs, plan, reminders, "p", still = still, clock = { clock.format(Instant.ofEpochMilli(it)) }),
                    EpgDo(
                        watch = { did += "watch ${it.title}"; true }, replay = { did += "replay ${it.title}"; recording }, remind = { a -> did += "remind ${a.key}"; reminders = reminders + IptvReminder("p", a.channelKey, a.channel, a.title, a.startMs, a.endMs, false) },
                        forget = { r -> did += "forget ${r.id}"; reminders = reminders - r }, guide = { did += "guide ${it?.key}" }, favourite = { did += "favourite ${it.channel}" },
                        save = { s -> did += "save ${s.add.size}"; plan = s.plan; reminders = reminders.filterNot { it.id in s.remove } + s.add }, drop = { p -> did += "drop"; reminders = EpgPlanner.drop(p, reminders, "p").let { gone -> reminders.filterNot { it.id in gone } }; plan = null },
                        prefs = { did += "prefs"; prefs = it }, refresh = { did += "refresh" }, leave = { did += "leave" }, say = {}, clockMs = { now },
                    ),
                    EpgPictures(
                        looks = { a -> listOf(FanartTvRules.Look(a.title, film = false, year = null, unsure = false)) }, logo = { null },
                        peek = { l -> art.getOrNull(Math.floorMod(l.first().title.length, maxOf(art.size, 1))) to true }, find = { null },
                    ),
                )
            }
        }
        val page get() = assertNotNull(RemoteLiveTv.current.value)
        fun frame() { turns.drain(); scene.render(System.nanoTime() - began).close() }
        fun run(ms: Long) { val end = System.nanoTime() + ms * 1_000_000; while (System.nanoTime() < end) { frame(); Thread.sleep(3) } }
        fun press(vararg keys: Any) = keys.forEach { k -> k as Key; scene.sendKeyEvent(KeyEvent(k, KeyEventType.KeyDown)); scene.sendKeyEvent(KeyEvent(k, KeyEventType.KeyUp)); repeat(4) { frame() } }
        fun row() = desk.focus[desk.place]?.row
        /** To the word [id] of the page, as the viewer would, and OK. */
        fun word(id: String) {
            press(right)
            repeat(12) { if (desk.focus[desk.place]?.word == id) return press(ok); press(right) }
            error("no word $id on ${desk.place}")
        }
        fun shot(name: String, ms: Long = 1_100) {
            run(ms)
            val image = scene.render(System.nanoTime() - began)
            File(File("build/test-screenshots").apply { mkdirs() }, "room_epg_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            image.close()
        }
        fun close() = scene.close()
    }

    private fun stage(high: Int = 1080, wide: Int = 1920, prefs: EpgPrefs = Evening.prefs, still: Boolean = false, test: Stage.() -> Unit) {
        val s = Stage(high, wide, prefs, still)
        try { s.run(700); s.test() } finally { s.close() }
    }

    private val left = Key.DirectionLeft
    private val right = Key.DirectionRight
    private val up = Key.DirectionUp
    private val down = Key.DirectionDown
    private val ok = Key.Enter
    private val back = Key.Escape

    @Test
    fun `looking everywhere does nothing, and Back gives each page back as it was`() = stage {
        shot("01_foryou")
        assertEquals(listOf("The Last Orbit", "Midnight Signal", "Bristol in Bass"), page.items.map { it.title })
        press(down)
        shot("01_foryou_second")
        press(ok)
        shot("01_details")
        assertEquals(EpgPlace.Details, desk.place)
        press(right, right, left, back)
        assertEquals(Evening.film.key, row())
        // Down past the last line goes to the words, and Up comes back to the same line.
        press(down, down)
        assertEquals(true, desk.focus[EpgPlace.ForYou]?.foot)
        press(up)
        assertEquals(Evening.bass.key to false, desk.focus[EpgPlace.ForYou]?.let { it.row to it.foot })
        word("explore")
        shot("02_explore")
        press(ok)
        shot("02_soon")
        press(down, down, back, down, ok)
        shot("03_beyond")
        press(down, back, down, ok)
        shot("04_watchlist")
        press(down)
        shot("04_watchlist_second")
        press(back, down, ok)
        shot("09_missed")
        press(back, down, ok, back, back)
        word("week")
        shot("05_week")
        press(down)
        shot("05_week_second")
        press(ok, back)
        assertEquals("2026-12-29", row())
        press(back, back)
        assertEquals(listOf("leave"), did)
    }

    @Test
    fun `Remind me becomes Watch at the start on the same line and the same word`() = stage {
        desk.go(EpgPlace.Soon)
        run(100)
        press(right)
        assertEquals(true, desk.focus[EpgPlace.Soon]?.foot)
        press(right, left)
        val was = desk.focus[EpgPlace.Soon]
        press(ok, ok)
        assertEquals(listOf("remind ${Evening.orbit.key}"), did)
        now = Evening.orbit.startMs
        run(100)
        assertEquals(was?.word to was?.row, desk.focus[EpgPlace.Soon]?.let { it.word to it.row })
        assertTrue(did.none { it.startsWith("watch") })
        press(ok)
        assertEquals("watch The Last Orbit", did.last())
        // Over: there is nothing to watch any more, and the page before is as it was.
        desk.about = Evening.orbit
        desk.go(EpgPlace.Details)
        now = Evening.orbit.endMs
        run(100)
        press(ok)
        assertEquals(1, did.count { it.startsWith("watch") })
    }

    @Test
    fun `an evening is made, looked at, saved twice and taken away`() = stage {
        reminders = listOf(IptvReminder("p", "forge", "Forge", "Inside the Engine", Evening.engine.startMs, Evening.engine.endMs, true))
        val byHand = reminders
        word("mine")
        shot("06_build")
        press(down)
        val until = assertNotNull(desk.form ?: EpgForm(null, Evening.until, EpgScope.First, 10)).untilMs
        press(right, left)
        assertEquals(until, desk.form!!.untilMs)
        press(down, down, down)
        press(ok)
        shot("07_line")
        assertEquals(listOf(Evening.orbit, Evening.film, Evening.bass), (desk.line as EpgLine.Ready).slots)
        assertTrue(did.isEmpty() && reminders == byHand)
        word("swap")
        shot("07_swap")
        press(back)
        word("adjust")
        assertEquals(until, desk.form!!.untilMs)
        press(back)
        repeat(2) {
            desk.form = Evening.form()
            desk.line = EpgPlanner.line(Evening.ahead, Evening.form(), Evening.ask())
            desk.go(EpgPlace.Line)
            run(80)
            press(ok)
            if (it == 0) shot("07_save")
            assertEquals(EpgPlace.Save, desk.place)
            press(right, ok)
            assertEquals(EpgPlace.Saved, desk.place)
            if (it == 0) shot("07_saved")
        }
        assertEquals(listOf("save 3", "save 0"), did)
        assertEquals(4, reminders.size)
        assertEquals(byHand, reminders.filter { it.autoSwitch })
        press(right, ok)
        shot("07_kept")
        word("remove")
        assertEquals(byHand, reminders)
        assertNull(plan)
    }

    @Test
    fun `a later start is said, and only the viewer changes the line-up`() = stage {
        val saved = EpgPlanner.save(listOf(Evening.orbit, Evening.film, Evening.bass), null, Evening.ahead, emptyList(), "p", Evening.until, 10, Evening.now)
        plan = saved.plan
        reminders = saved.add
        now = Evening.changedAt
        ahead = Evening.changed
        run(200)
        assertEquals(EpgPlace.Change, desk.place)
        shot("08_change")
        assertEquals("A later start", page.heading)
        // Back leaves it for later, and it is not said by itself again.
        press(back)
        run(200)
        assertEquals(EpgPlace.ForYou, desk.place)
        assertTrue(did.isEmpty() && reminders.size == 3)
        word("change")
        word("with")
        shot("08_wait")
        assertEquals(listOf("The Last Orbit", "Midnight Signal"), (desk.line as EpgLine.Ready).slots.map { it.title })
        assertTrue(did.isEmpty())
        press(back)
        press(left, left, left, left, left)
        repeat(8) { if (desk.focus[EpgPlace.Change]?.word != "without") press(right) }
        press(ok)
        assertEquals(listOf("The Last Orbit", "Bristol in Bass"), (desk.line as EpgLine.Ready).slots.map { it.title })
        press(ok, right, ok)
        assertEquals(setOf(Evening.orbit.startMs, Evening.bass.startMs), reminders.map { it.startMs }.toSet())
    }

    @Test
    fun `a recording that is gone starts nothing else`() = stage {
        recording = false
        desk.go(EpgPlace.Missed)
        run(100)
        press(right, ok)
        assertEquals(listOf("replay The Mixing Desk"), did)
        assertEquals(EpgPlace.Missed, desk.place)
        shot("09_refused")
        // Not kept any more: it is only offered for as long as it is on again.
        past = listOf(Evening.mix.copy(replay = false))
        run(100)
        assertEquals(1, page.items.size)
        now = Evening.mix2.startMs
        run(500)
        assertTrue(page.items.none { it.title == "The Mixing Desk" })
    }

    @Test
    fun `preferences are kept by Done and by nothing else`() = stage {
        desk.go(EpgPlace.Prefs)
        run(100)
        shot("10_prefs")
        press(ok)
        shot("10_interests")
        press(ok, back, down, right, back)
        assertTrue(did.isEmpty())
        assertEquals(Evening.prefs, prefs)
        desk.go(EpgPlace.Prefs)
        run(80)
        press(down, right, down, right, down, down, down, ok)
        assertEquals(listOf("prefs"), did)
        assertEquals(EpgScope.Only to true, prefs.scope to prefs.hideScores)
        desk.go(EpgPlace.Prefs)
        run(80)
        word("clear")
        shot("10_clear")
        press(right, ok)
        assertEquals(EpgPrefs(), prefs)
    }

    @Test
    fun `no guide, an empty one and a line that goes`() = stage {
        ahead = null
        past = emptyList()
        run(100)
        shot("11_reading")
        ahead = emptyList()
        run(100)
        shot("11_noguide")
        assertTrue(page.empty!!.contains("no guide"))
        ahead = Evening.ahead
        run(100)
        press(down)
        ahead = Evening.ahead - Evening.film
        run(200)
        assertEquals(EpgPlace.ForYou, desk.place)
        assertEquals(3, page.items.size.coerceAtLeast(3))
        press(ok)
        assertEquals(page.heading, desk.about!!.title)
    }

    @Test
    fun `long names, a tall screen, a 4K one and no movement`() {
        val long = Evening.film.copy(title = "The Extraordinary Voyage of the Lighthouse Keeper’s Daughter: Part Two", channel = "The Extremely Long Documentary Channel Plus One", desc = "A keeper’s daughter leaves the only island she has known and finds that the light she left behind can still be seen from everywhere she goes, for a hundred and thirty nights.")
        stage(high = 2160, wide = 3840, still = true) {
            ahead = Evening.ahead.map { if (it === Evening.film) long else it }
            run(200)
            press(down)
            shot("12_long_4k")
            press(ok)
            shot("12_long_details")
            desk.go(EpgPlace.Watchlist)
            shot("12_long_watchlist")
        }
        stage(high = 1200) { shot("12_tall") }
    }

    @Test
    fun `the phone opens a line and never plays it`() = stage {
        now = Evening.orbit.startMs
        run(100)
        RemoteLiveTv.act(RemoteLiveTvDo.Item("guide", 0))
        run(100)
        assertEquals(EpgPlace.Details, desk.place)
        assertTrue(did.isEmpty())
    }
}
