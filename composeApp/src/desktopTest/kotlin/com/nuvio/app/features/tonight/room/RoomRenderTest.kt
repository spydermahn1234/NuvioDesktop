// FORK (Spyder): fork:read-the-room, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.tonight.room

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
import com.nuvio.app.features.remote.RemoteTonight
import com.nuvio.app.features.tonight.FanartTonightFrame
import com.nuvio.app.features.tonight.TonightClock
import com.nuvio.app.features.tonight.TonightKind
import com.nuvio.app.features.tonight.TonightOrigin
import com.nuvio.app.features.tonight.TonightSettings
import com.nuvio.app.features.tonight.TonightTaste
import com.nuvio.app.features.tonight.TonightTitle
import com.nuvio.app.features.tonight.minutesTonight
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import org.jetbrains.skia.EncodedImageFormat

/**
 * fork:read-the-room - all pages, drawn at 1920x1080 and walked with keys, into build/test-screenshots (room_*.png).
 * `-Dnuvio.test.art=<folder>` gives the titles pictures.
 */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class RoomRenderTest {
    private class Turns : CoroutineDispatcher() {
        private val waiting = ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { waiting += block }
        fun drain() { while (true) (waiting.poll() ?: return).run() }
    }

    private val art = System.getProperty("nuvio.test.art")?.let { File(it).listFiles()?.filter { f -> f.extension == "jpg" }?.sorted()?.map { f -> f.toURI().toString() } }.orEmpty()
    private fun film(name: String, minutes: Int, genre: String, year: Int, i: Int, rating: Double = 7.5) = TonightTitle(
        "movie", "tt$i", name, TonightKind.Film, backdrop = art.getOrNull(i % maxOf(art.size, 1)), year = year, genres = listOf(genre), runtimeMinutes = minutes, rating = rating, origins = setOf(TonightOrigin.Library),
    )
    /** Invented, but for their lengths. */
    private val titles = listOf(
        film("The Last Crossing", 88, "Comedy", 1980, 0), film("Quiet Orbit", 97, "Science Fiction", 2009, 1), film("Two Tables Down", 89, "Drama", 2013, 2), film("The Extraordinary Voyage of the Lighthouse Keeper’s Daughter", 98, "Adventure", 1987, 3),
        film("Paper Rivers", 32, "Documentary", 2019, 4), film("Hill of Salt", 130, "Drama", 2006, 5), film("Wild Hut", 101, "Comedy", 2016, 6),
    )

    private inner class Stage(val pool: List<TonightTitle>, high: Int, wide: Int, start: String, val name: String?) {
        val disk = FakeDisk()
        val store = RoomStore(disk).also { it.switch { s -> s.copy(on = true) } }
        val desk = RoomDesk(store)
        val did = ArrayList<String>()
        var minute by mutableStateOf(start)
        var reshuffle by mutableStateOf(true)
        private val turns = Turns()
        private val began = System.nanoTime()
        private val scene = ImageComposeScene(wide, high * wide / 1920, Density(1f), coroutineContext = turns) {
            val day = "2026-12-29"
            val at = minute.split(":").let { it[0].toInt() * 60 + it[1].toInt() }
            val clock = TonightClock(at, day, "2026-12-28", "TUESDAY", 2026)
            FanartTonightFrame(clock) {
                RoomScreen(
                    desk, store, null,
                    RoomHere(clock, Instant.parse("${day}T$minute:00Z").toEpochMilli(), ZoneId.of("Europe/London"), TonightSettings(bedMinuteOfDay = 23 * 60), pool, false, TonightTaste.Empty, reshuffle, 1, name),
                    RoomDo(
                        play = { t, p -> did += "${if (p) "premiere" else "play"} ${t.name}" }, launch = { did += "play ${it.name}" }, details = { did += "details ${it.name}" },
                        picker = { did += "picker" }, reshuffled = { reshuffle = false; did += "reshuffle" }, premiere = { it.kind == TonightKind.Film && !it.started },
                        programmes = { a, b -> listOf(PlanSlot("live", PlanKind.Live, "Late News", Instant.parse("${day}T22:00:00Z").toEpochMilli(), Instant.parse("${day}T22:25:00Z").toEpochMilli(), channel = "One")).filter { it.startMs >= a && it.endMs <= b } },
                    ),
                )
            }
        }
        val session get() = desk.session!!
        fun frame() { turns.drain(); scene.render(System.nanoTime() - began).close() }
        fun run(ms: Long) { val end = System.nanoTime() + ms * 1_000_000; while (System.nanoTime() < end) { frame(); Thread.sleep(4) } }
        /** The page takes the keys a moment after it is there, which is longer in a test run that has just begun. */
        fun ready() {
            val end = System.nanoTime() + 20_000_000_000L
            while (desk.session == null && System.nanoTime() < end) run(50)
            run(500)
        }
        fun down(key: Key) { scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown)) }
        fun up(key: Key) { scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp)) }
        fun press(vararg keys: Any) = keys.forEach { it as Key; down(it); up(it); repeat(3) { frame() } }
        fun shot(name: String, ms: Long = 900) {
            run(ms)
            val image = scene.render(System.nanoTime() - began)
            File(File("build/test-screenshots").apply { mkdirs() }, "room_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            image.close()
        }
        fun close() = scene.close()
    }

    private fun stage(pool: List<TonightTitle> = titles, high: Int = 1080, wide: Int = 1920, start: String = "19:15", name: String? = "Nick", test: Stage.() -> Unit) {
        val s = Stage(pool, high, wide, start, name)
        try { s.ready(); s.test() } finally { s.close() }
    }

    private val left = Key.DirectionLeft
    private val right = Key.DirectionRight
    private val up = Key.DirectionUp
    private val down = Key.DirectionDown
    private val ok = Key.Enter
    private val back = Key.Escape

    @Test
    fun threePicksInTwoPresses() = stage {
        shot("01_tonight")
        press(ok)
        run(300)
        assertEquals(RoomPlace.Picks, desk.place)
        val hand = assertNotNull(session.hand)
        assertEquals(3, hand.size)
        shot("02_picks")
        press(down)
        shot("02_picks_second")
        press(ok)
        assertEquals(listOf("play ${hand[1].title.name}"), did)
        // Back and in again: the same three, and nothing was written.
        press(back, ok)
        assertEquals(hand, session.hand)
        press(back, back)
        assertEquals("picker", did.last())
        assertNull(disk.map["ledger"])
    }

    @Test
    fun holdingOkOpensThePageAndPlaysNothing() = stage {
        press(ok)
        run(200)
        assertEquals(RoomPlace.Picks, desk.place)
        down(ok); Thread.sleep(550); down(ok); down(ok); frame(); up(ok)
        run(300)
        assertTrue(did.isEmpty(), did.toString())
        shot("02_details")
        press(back)
        assertEquals(RoomPlace.Picks, desk.place)
    }

    @Test
    fun justOneAndSomethingElse() = stage {
        press(right, right, ok)
        run(300)
        val first = assertNotNull(session.one)
        shot("09_one")
        press(right, right, ok)
        assertEquals(RoomPlace.Feedback, desk.place)
        shot("10_feedback")
        press(ok)
        run(200)
        assertEquals(RoomPlace.One, desk.place)
        val next = session.one
        assertTrue(next != null && next.minutesTonight()!! < first.minutesTonight()!!, "$first then $next")
        shot("09_one_after")
        desk.undo()
        assertEquals(first, session.one)
        assertTrue(did.isEmpty(), "nothing plays by itself")
    }

    @Test
    fun aMoodIsKeptForTheEveningAndBackForgetsIt() = stage {
        press(ok)
        run(200)
        desk.choices = session.choices
        desk.go(RoomPlace.Mood)
        run(200)
        press(right, down, right, right, down, right)
        shot("03_mood")
        assertNull(RemoteTonight.current.value?.prompt)
        press(back)
        assertEquals(RoomChoices(), session.choices)
        desk.choices = session.choices
        desk.go(RoomPlace.Mood)
        run(200)
        press(down, down, right, down, ok)
        run(200)
        assertEquals(RoomIntent.Easy, session.choices.intent)
        assertEquals(RoomPlace.Picks, desk.place)
        assertFalse("Easy" in disk.map.values.joinToString())
    }

    @Test
    fun anEveningIsPlannedAndMoved() = stage {
        press(right, ok)
        run(200)
        desk.form = desk.form!!.copy(film = titles[0].planTitle(), extra = titles[4].planTitle(), music = 45, rest = 10, wind = 50)
        shot("04_build")
        press(down, down, down)
        shot("04_build_film")
        desk.focus[RoomPlace.Build] = RoomFocus(foot = true)
        run(60)
        press(ok)
        run(200)
        assertEquals(RoomPlace.Preview, desk.place)
        shot("05_preview")
        assertNull(desk.plan)
        press(ok)
        run(200)
        assertEquals(listOf("mix", "break", "film", "extra", "windDown"), desk.plan!!.slots.map { it.id })
        minute = "19:35"
        shot("05_plan")
        minute = "20:35"
        run(200)
        shot("05_plan_late")
        desk.late = 25
        desk.go(RoomPlace.Adjust)
        shot("06_adjust")
        desk.compare = true
        shot("06_compare")
        desk.compare = false
        press(ok)
        run(200)
        assertEquals(2, desk.plan!!.rev)
        assertEquals("22:03", desk.plan!!.slots.first { it.id == "film" }.endMs.let { Instant.ofEpochMilli(it).toString().substring(11, 16) })
        shot("06_moved")
        assertTrue(did.isEmpty(), "a plan plays nothing: $did")
        assertEquals(RoomPlace.Plan, desk.place)
        press(back)
        shot("01_tonight_plan")
    }

    @Test
    fun twoPeople() = stage {
        desk.go(RoomPlace.Together)
        shot("07_together")
        press(ok)
        run(200)
        press(right, down, right, right)
        shot("07_person")
        assertNull(RemoteTonight.current.value?.prompt, "the phone is told nothing")
        desk.focus[RoomPlace.Person] = RoomFocus(foot = true)
        run(60)
        press(ok)
        run(200)
        assertEquals(1, desk.person)
        desk.focus[RoomPlace.Person] = RoomFocus(foot = true)
        run(60)
        press(ok)
        run(300)
        assertEquals(RoomPlace.Joint, desk.place)
        shot("08_joint")
        press(ok)
        shot("08_choose")
        assertTrue(did.isEmpty())
    }

    @Test
    fun whatItMayUse() = stage {
        desk.go(RoomPlace.Privacy)
        shot("12_privacy")
        press(down, right)
        run(100)
        assertEquals(RoomPlace.Review, desk.place)
        assertFalse(store.state.value.consent.history, "not before it was explained")
        shot("12_review")
        press(right, ok)
        run(100)
        assertTrue(store.state.value.consent.history)
        press(right)
        assertFalse(store.state.value.consent.history, "off is at once")
        store.consent { it.copy(history = true, learn = true, name = true) }
        store.evidence { RoomEvidence((20..24).map { d -> RoomNight("2026-12-$d", if (d == 22) 130 else 90, true) }) }
        desk.go(RoomPlace.Clear)
        shot("12_clear")
        press(ok)
        assertEquals(5, store.state.value.evidence.nights.size, "Cancel comes first")
        desk.go(RoomPlace.Preferences)
        shot("11_insight")
        press(ok)
        assertTrue(store.state.value.prefs.shortFilms)
        shot("11_preferences")
        desk.home()
        shot("01_named")
        assertFalse("Nick" in RemoteTonight.current.value.toString())
    }

    @Test
    fun withNothingThereIsAWayOut() {
        stage(pool = emptyList()) {
            press(ok)
            shot("02_empty")
            press(ok)
            assertEquals(RoomPlace.Tonight, desk.place)
        }
        stage(start = "23:20") {
            shot("01_over")
            press(ok)
            run(100)
            assertTrue(session.hand.orEmpty().isEmpty())
            shot("02_over")
        }
        stage(pool = titles.take(2)) {
            press(ok)
            run(100)
            assertEquals(2, session.hand!!.size)
            shot("02_two")
        }
    }

    @Test
    fun otherScreens() {
        stage(high = 1200) { press(ok); shot("tall_picks"); desk.home(); desk.go(RoomPlace.Privacy); shot("tall_privacy") }
        stage(wide = 3840) { press(ok); shot("4k_picks") }
        stage(pool = listOf(titles[3])) { press(ok); shot("long_title") }
    }

    @Test
    fun anyKeysInAnyOrderAreSurvived() = stage {
        val keys = listOf(left, right, right, up, down, down, ok, ok, back)
        val random = Random(7)
        repeat(300) {
            val key = keys.random(random)
            this.down(key)
            if (random.nextInt(6) == 0) this.down(key)
            frame()
            up(key)
            if (random.nextInt(25) == 0) minute = "%02d:%02d".format(19 + random.nextInt(5), random.nextInt(60))
            assertTrue(desk.stack.size < 12, "the pages pile up: ${desk.stack}")
        }
    }
}
