// FORK (Spyder): fork:curator, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.curator

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.nuvio.app.features.home.fanart.FanartPicture
import java.io.File
import java.awt.Color
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import kotlin.io.path.createTempDirectory
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import org.jetbrains.skia.EncodedImageFormat

/**
 * fork:curator - the nine pages, driven with keys, into build/test-screenshots (curator_*.png). The works are the bundled ones with made-up
 * ids; -Dnuvio.test.art=<folder> gives them pictures (c-*.png). Everything a page can start is written down in `done`.
 */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class CuratorRenderTest {
    private class Turns : CoroutineDispatcher() {
        val queue = ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { queue.add(block) }
        fun drain() { while (true) (queue.poll() ?: return).run() }
    }

    private val art: List<String> = System.getProperty("nuvio.test.art")?.let { dir -> File(dir).listFiles { f -> f.name.startsWith("c-") }?.map { it.toPath().toUri().toASCIIString() }?.sorted() }.orEmpty()
    private val minutes = mapOf("The Conversation" to 113, "Memento" to 113, "The Machinist" to 101, "Shutter Island" to 138, "Enemy" to 91, "Mulholland Drive" to 147, "The Third Man" to 104)
    private val film = CuratorBundled.FILM
    private val mixed = CuratorBundled.MIXED
    private val third = film.copy(
        id = "i3-test", number = 3, createdAtMs = film.createdAtMs - 1_000, source = CuratorSource.Commissioned,
        text = film.text.copy(title = "Beautifully uncomfortable", coverKey = "p5"),
    )

    private inner class Stage(val disk: FakeDisk = FakeDisk(), found: Boolean = true, val high: Int = 1080, wide: Int = 1920, issues: List<CuratorIssue> = emptyList(), val pictures: List<String> = art) {
        val done = ArrayList<String>()
        val nav = CuratorNav()
        val archive = CuratorArchive(disk)
        var work by mutableStateOf<CuratorWork>(CuratorWork.Idle)
        var blocked by mutableStateOf<CuratorWhy?>(null)
        var requests = 0
        var known = found
        private var model by mutableStateOf(CuratorModel(archive.state.value))
        private val host = object : CuratorHost {
            override fun change(edit: (CuratorShelf) -> CuratorShelf) = archive.change(edit = edit).also { sync() }
            override fun create(draft: CuratorDraft, again: Boolean): String { requests++; work = CuratorWork.Preparing("t$requests", sent = false); sync(); return "t$requests" }
            override fun accept(ticket: String) { done += "accept" }
            override fun cancel(ticket: String) { done += "cancel"; work = CuratorWork.Cancelled(ticket, sent = false); sync() }
            override suspend fun picture(ref: CuratorRef) = ref.art?.let { FanartPicture(it) }
            override suspend fun minutes(ref: CuratorRef) = minutes[ref.title]
            override suspend fun match(ref: CuratorRef) = if (!known) null else real(ref)
            override suspend fun choices(ref: CuratorRef) = listOf(real(ref), real(ref).copy(mediaId = "other", year = 2015))
            override fun started(ref: CuratorRef) = ref.title == "The Machinist"
            override fun premiere(ref: CuratorRef) = ref.title != "The Machinist"
            override fun allowed(ref: CuratorRef) = true
            override fun play(ref: CuratorRef, asPremiere: Boolean) { done += "${if (asPremiere) "premiere" else if (ref.kind == CuratorKind.Album) "album" else "play"} ${ref.title}" }
            override fun details(ref: CuratorRef, shown: String?) { done += "details ${ref.title}" }
            override fun settings() { done += "settings" }
            override fun usage() { done += "usage" }
        }
        private val turns = Turns()
        private val start = System.nanoTime()
        private val scene: ImageComposeScene

        init {
            archive.open(1)
            for (one in issues) archive.commit(1, one.createdAtMs, { _, n -> one.copy(number = n) }, { shelf, _ -> shelf })
            nav.go(CuratorPlace.Cover(film.id))
            sync()
            scene = ImageComposeScene(wide, high * wide / 1920, Density(1.5f), coroutineContext = turns) { CuratorScreen(nav, model, host, onExit = { done += "exit" }) }
        }

        private fun real(ref: CuratorRef) = ref.copy(
            mediaId = "test-${ref.title}", type = if (ref.kind == CuratorKind.Album) "album" else "movie", provider = "meta",
            art = pictures.getOrNull((ref.title.hashCode() and Int.MAX_VALUE) % maxOf(pictures.size, 1)),
        )
        fun sync() { model = CuratorModel(archive.state.value, work, blocked) }
        fun now(next: CuratorWork) { work = next; sync() }
        val shelf get() = archive.state.value.shelf
        fun frame() {
            turns.drain()
            scene.render(System.nanoTime() - start).close()
        }
        fun run(ms: Long) {
            val end = System.nanoTime() + ms * 1_000_000
            while (System.nanoTime() < end) { frame(); Thread.sleep(4) }
        }
        fun down(key: Key, char: Char? = null) { scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown, codePoint = char?.code ?: 0)) }
        fun up(key: Key) { scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp)) }
        /** [keys] are Keys (a value class cannot be a vararg itself). No frame between down and up: a slow one would make it a held key. */
        fun press(vararg keys: Any) = keys.forEach { it as Key; down(it); up(it); repeat(3) { frame() } }
        fun type(text: String) = text.forEach { down(Key.A, it); frame(); up(Key.A); frame() }
        fun click(x: Int, y: Int) {
            val at = Offset(x.toFloat(), y.toFloat())
            scene.sendPointerEvent(PointerEventType.Move, at); frame()
            scene.sendPointerEvent(PointerEventType.Press, at); frame()
            scene.sendPointerEvent(PointerEventType.Release, at); frame()
        }
        fun shot(name: String, ms: Long = 1_800) {
            run(ms)
            val image = scene.render(System.nanoTime() - start)
            File(File("build/test-screenshots").apply { mkdirs() }, "curator_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            image.close()
        }
        fun close() = scene.close()
    }

    private fun stage(disk: FakeDisk = FakeDisk(), found: Boolean = true, high: Int = 1080, wide: Int = 1920, issues: List<CuratorIssue> = emptyList(), pictures: List<String> = art, test: Stage.() -> Unit) {
        val stage = Stage(disk, found, high, wide, issues, pictures)
        try {
            // The page takes the keys a moment after it is there.
            stage.run(600)
            stage.test()
        } finally {
            stage.close()
        }
    }

    private val left = Key.DirectionLeft
    private val right = Key.DirectionRight
    private val up = Key.DirectionUp
    private val down = Key.DirectionDown
    private val ok = Key.Enter
    private val back = Key.Escape

    @Test
    fun fromTheCoverToAConnectionAndBack() = stage {
        shot("01_cover")
        press(ok)
        assertEquals(CuratorPlace.Intro(film.id), nav.place)
        shot("05_introduction")
        press(ok)
        assertEquals(CuratorPlace.Contents(film.id), nav.place)
        press(down)
        shot("02_contents")
        assertTrue(shelf.read.isEmpty(), "focus is not reading")
        press(ok)
        assertEquals(CuratorPlace.Pick(film.id, "p2"), nav.place)
        shot("03_pick")
        assertEquals(setOf("p2"), shelf.read[film.id])
        press(right, right, right, right, right, right)
        press(ok)
        assertEquals(CuratorPlace.Links(film.id, "p2"), nav.place)
        shot("07_connections")
        press(ok)
        assertEquals(CuratorPlace.Pick(film.id, "p1"), nav.place)
        press(back, back)
        // Back on the pick, with Connections still in focus.
        assertEquals(CuratorPlace.Pick(film.id, "p2"), nav.place)
        press(ok)
        assertEquals(CuratorPlace.Links(film.id, "p2"), nav.place)
        press(back, back)
        assertEquals(CuratorPlace.Contents(film.id), nav.place)
        assertEquals(1, nav.row(nav.place!!))
        press(down, down, down, down, down, down)
        assertEquals(5, nav.row(nav.place!!))
        shot("02b_last")
        press(ok)
        assertEquals(CuratorPlace.Pick(film.id, "p6"), nav.place)
        press(back, back, back)
        assertEquals(CuratorPlace.Cover(film.id), nav.place)
        assertTrue(done.isEmpty(), "something was started: $done")
        press(back)
        assertEquals(listOf("exit"), done)
    }

    @Test
    fun eachWordStartsItsOwnThingOnce() = stage {
        press(ok, ok, down)
        // Play is only there once the works were found, which the first page of a cold start is slow at.
        run(600)
        press(right, ok)
        assertEquals(listOf("play Memento"), done)
        press(left, ok)
        press(ok)
        assertEquals("play Memento", done.last())
        press(right, ok)
        assertEquals("premiere Memento", done.last())
        assertEquals(3, done.size)
        // OK held is the title's own page, and letting go does nothing more.
        this.down(ok)
        run(650)
        this.down(ok)
        frame()
        up(ok)
        run(60)
        assertEquals(listOf("details Memento"), done.drop(3))
        assertEquals(CuratorPlace.Pick(film.id, "p2"), nav.place)
    }

    @Test
    fun theMixedIssue() = stage {
        nav.go(CuratorPlace.Contents(mixed.id))
        run(200)
        press(down)
        shot("06_mixed")
        press(right, ok)
        assertEquals(listOf("album Mezzanine"), done)
        press(down, ok)
        assertEquals("play The Third Man", done.last())
    }

    @Test
    fun aTitleThatIsNotFoundIsAskedFor() = stage(found = false) {
        press(ok, ok, down)
        shot("02c_offline")
        press(right, ok)
        assertIs<CuratorPlace.Find>(nav.place)
        shot("03b_find")
        assertTrue(done.isEmpty())
        press(ok)
        assertEquals(CuratorPlace.Contents(film.id), nav.place)
        assertEquals("test-Memento", shelf.matches["${film.id}|p2"]?.mediaId)
        assertTrue(done.isEmpty(), "choosing the title played it")
    }

    @Test
    fun theNewsstand() = stage(issues = listOf(third)) {
        press(right, ok)
        assertEquals(CuratorPlace.Newsstand, nav.place)
        shot("04_newsstand")
        press(right, right, right)
        assertEquals(2, nav.row(CuratorPlace.Newsstand))
        shot("04b_last")
        press(left, down, right, ok)
        assertTrue(mixed.id in shelf.savedIssues)
        press(up, ok)
        assertEquals(CuratorPlace.Cover(mixed.id), nav.place)
        press(back)
        assertEquals(CuratorPlace.Newsstand, nav.place)
        assertEquals(1, nav.row(CuratorPlace.Newsstand))
        press(down, right, right, ok)
        assertEquals(CuratorPlace.Form, nav.place)
    }

    @Test
    fun readingGoesOnAfterARestart() {
        val disk = FakeDisk()
        stage(disk) {
            press(ok, ok, right, right, ok)
            assertTrue(film.id in shelf.savedIssues)
            press(left, left, ok)
            run(80)
            press(down)
            run(80)
            // Save this pick: Play, Premiere, Save.
            press(right, right, ok)
            assertEquals(setOf("p1", "p2"), shelf.read[film.id])
            assertEquals(setOf("${film.id}|p2"), shelf.savedPicks.keys)
        }
        stage(disk) {
            press(right, right, ok)
            assertEquals(CuratorPlace.Saved, nav.place)
            shot("08_saved")
            press(right, ok)
            assertTrue(shelf.savedIssues.isEmpty())
            shot("08b_removed")
            press(left, left, ok)
            assertEquals(setOf(film.id), shelf.savedIssues.keys)
            press(left, left, ok)
            assertEquals(CuratorPlace.Pick(film.id, "p3"), nav.place)
            press(back)
            press(right, right, ok)
            assertTrue(nav.savedPicks)
            shot("08c_picks")
            press(left, left, ok)
            assertEquals(CuratorPlace.Pick(film.id, "p2"), nav.place)
        }
    }

    @Test
    fun theForm() = stage {
        nav.go(CuratorPlace.Form)
        run(200)
        press(ok)
        assertEquals(CuratorPlace.Subject, nav.place)
        type("Bristol's trip-hop scene")
        assertEquals("Bristol's trip-hop scene", nav.typed)
        shot("09b_subject")
        // With a pad: down to what was typed, and OK.
        press(down, ok)
        assertEquals(CuratorPlace.Form, nav.place)
        assertEquals("Bristol's trip-hop scene", shelf.draft.subject)
        press(down, right, right, right, right, right)
        assertEquals(listOf(CuratorKind.Film, CuratorKind.Album), shelf.draft.kinds)
        press(down, left)
        assertEquals(4, shelf.draft.length)
        press(down)
        shot("09_commission")
        assertEquals(0, requests)
        press(ok)
        press(ok)
        assertEquals(1, requests, "a second press asked again")
        assertEquals(CuratorPlace.Newsstand, nav.place, "the word that took its place leads away and starts nothing")
        // It is finished while another page is open: nothing jumps.
        now(CuratorWork.Done("t1", mixed.id))
        run(100)
        assertEquals(CuratorPlace.Newsstand, nav.place)
    }

    @Test
    fun theFormWithTheStopsOfAJourney() = stage {
        val chosen = film.catalogue.take(5).map { it.copy(mediaId = "test-${it.title}", type = "movie") }
        archive.change { it.copy(draft = CuratorDraft("Heists"), handed = CuratorDraft("From The Conversation", listOf(CuratorKind.Film), 5, chosen)) }
        nav.clear()
        nav.go(CuratorPlace.Form)
        nav.setRow(CuratorPlace.Form, 3)
        sync()
        shot("10_from_the_underground")
        assertEquals(0, requests)
        // Its sorts and its number are those of the picks.
        press(up, right, up, right)
        assertEquals(5, shelf.form.length)
        assertEquals(listOf(CuratorKind.Film), shelf.form.kinds)
        press(down, down, down, ok)
        assertEquals(1, requests)
        now(CuratorWork.Idle)
        run(200)
        // The first choice of the menu leaves the picks out, and the wish of before is back.
        press(up, up, ok, ok)
        run(300)
        assertEquals("Heists", shelf.form.subject)
        press(back)
        assertEquals("exit", done.last())
    }

    @Test
    fun theFormSaysWhatHappens() = stage {
        archive.change { it.copy(draft = CuratorDraft("Heists that go wrong")) }
        nav.go(CuratorPlace.Form)
        sync()
        run(100)
        press(down, down, down, ok)
        shot("09c_preparing")
        now(CuratorWork.Preparing("t1", sent = true)); run(60)
        now(CuratorWork.Failed("t1", CuratorWhy.TooFew))
        shot("09d_few")
        now(CuratorWork.Failed("t1", CuratorWhy.SignIn)); run(60)
        press(ok)
        assertEquals("settings", done.last())
        now(CuratorWork.Short("t1", 4))
        shot("09e_short")
        press(ok)
        assertEquals("accept", done.last())
        now(CuratorWork.Done("t1", mixed.id))
        run(600)
        assertEquals(CuratorPlace.Cover(mixed.id), nav.place, "the form was still open")
        assertEquals("Heists that go wrong", shelf.draft.subject)
    }

    @Test
    fun theMenuAndTheMouse() = stage {
        press(ok, ok)
        run(900)
        press(Key.Menu)
        shot("10_menu")
        press(down, down, ok)
        assertEquals(setOf("${film.id}|p1"), shelf.savedPicks.keys)
        // One click on another title focuses it, a second one opens it.
        run(300)
        click(400, 470)
        run(700)
        assertEquals(1, nav.row(CuratorPlace.Contents(film.id)))
        click(400, 350)
        run(60)
        assertEquals(CuratorPlace.Pick(film.id, "p2"), nav.place)
        assertFalse(shelf.weekly)
    }

    @Test
    fun aKeyOnlyWakesTheGallery() {
        // CI does not set nuvio.test.art. The gallery only idles when it has a picture.
        val dir = createTempDirectory("curator-gallery").toFile()
        try {
            val image = BufferedImage(960, 540, BufferedImage.TYPE_INT_RGB)
            image.createGraphics().apply {
                color = Color(60, 90, 130)
                fillRect(0, 0, image.width, image.height)
                dispose()
            }
            val file = File(dir, "gallery.png")
            assertTrue(ImageIO.write(image, "png", file))
            stage(pictures = listOf(file.toPath().toUri().toASCIIString())) {
                press(ok, ok, right)
                run(16_500)
                // First press only wakes the gallery, including repeated down events.
                down(ok)
                run(100)
                down(ok)
                run(900)
                down(ok)
                up(ok)
                run(100)
                assertTrue(done.isEmpty(), "Held OK over the gallery started $done")
                press(ok)
                assertEquals(listOf("play The Conversation"), done)
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun longNamesAndOtherScreens() {
        val long = film.copy(
            id = "i9-long", source = CuratorSource.Commissioned, createdAtMs = film.createdAtMs + 9,
            catalogue = film.catalogue.map { if (it.key == "p1") it.copy(title = "Dr. Strangelove or: How I Learned to Stop Worrying and Love the Bomb") else it },
            text = film.text.copy(title = "Misunderstandings, coincidences, wrong turnings", heading = "Who would believe any of this, and for how long?", coverKey = "p1"),
        )
        for ((name, high, wide) in listOf(Triple("16x10", 1200, 1920), Triple("1080p", 1080, 1920))) stage(high = high, wide = wide, issues = listOf(long)) {
            nav.clear()
            nav.go(CuratorPlace.Cover(long.id))
            shot("11_${name}_cover", 1_200)
            press(ok)
            shot("11_${name}_introduction", 1_000)
            press(ok)
            shot("11_${name}_contents", 1_000)
            press(ok)
            shot("11_${name}_pick", 1_000)
            press(right, right, right, right, ok)
            shot("11_${name}_connections", 1_000)
        }
    }

    @Test
    fun aLargeScreenShowsTheSamePage() = stage(wide = 3840) { shot("12_4k_cover") }

    @Test
    fun anyKeysInAnyOrderAreSurvived() {
        val keys = listOf(left, right, up, down, down, ok, ok, back, Key.Menu)
        val random = Random(11)
        stage(issues = listOf(third)) {
            repeat(200) {
                val key = keys.random(random)
                this.down(key)
                if (random.nextInt(6) == 0) this.down(key)
                frame()
                up(key)
                if (random.nextInt(20) == 0) now(listOf(CuratorWork.Idle, CuratorWork.Short("t1", 3), CuratorWork.Done("t$requests", third.id), CuratorWork.Failed("t$requests", CuratorWhy.Limit)).random(random))
                if (random.nextInt(20) == 0) known = !known
                if (random.nextInt(30) == 0) run(300)
            }
            assertTrue(nav.stack.size < 14, "the pages pile up: ${nav.stack.size}")
        }
    }
}
