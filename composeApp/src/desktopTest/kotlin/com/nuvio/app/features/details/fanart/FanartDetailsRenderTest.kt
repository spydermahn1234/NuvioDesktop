package com.nuvio.app.features.details.fanart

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
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.shelves.ShelfCard
import com.nuvio.app.features.home.shelves.ShelfHomeMemory
import com.nuvio.app.features.home.fanart.FanartAction
import com.nuvio.app.features.home.fanart.FanartPageText
import com.nuvio.app.features.music.fanart.MusicMenuItem
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.fanart.FanartSources
import com.nuvio.app.features.streams.fanart.SourceLine
import com.nuvio.app.features.streams.fanart.SourceQuality
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import org.jetbrains.skia.EncodedImageFormat

/** fork:fanart-look - the full page and the source list driven with keys at 1920x1080, into build/test-screenshots (fanart_details_*.png). */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class FanartDetailsRenderTest {
    /** Everything the page starts runs here, between two frames, as on the app's own window. */
    private class OnThisThread : CoroutineDispatcher() {
        private val waiting = ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { waiting.add(block) }
        fun run() { while (true) (waiting.poll() ?: return).run() }
    }

    private val asked = ArrayList<String>()
    private val thread = OnThisThread()
    private var clock = 0L

    private fun ImageComposeScene.frames(count: Int) = repeat(count) {
        thread.run()
        clock += 40_000_000L
        render(clock).close()
        Thread.sleep(8)
    }

    private fun ImageComposeScene.press(key: Key) {
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
        frames(1)
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
        frames(2)
    }

    private fun ImageComposeScene.shot(name: String) {
        frames(20)
        still(name)
    }

    private fun ImageComposeScene.still(name: String): org.jetbrains.skia.Bitmap {
        val image = render(clock)
        File("build/test-screenshots").apply { mkdirs() }.resolve("fanart_details_$name.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        val map = org.jetbrains.skia.Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
        image.close()
        return map
    }

    @Test
    fun rightWalksThePlacesAndOkPlaysTheEpisodeInFocus() {
        fun season(n: Int) = DetailSeason(n, "Season $n", DetailLine("s$n", "Season $n"), List(6) { DetailLine("$n:$it", "Episode number ${it + 1}", number = "${it + 1}") }, List(6) { it + 1 })
        val model = DetailModel(
            page = FanartPageText("The Crossing", listOf("2022"), 4f, "A ferry that only sails at night.", "21:41"), actions = listOf(FanartAction.Play to "Play", FanartAction.Details to "Episodes", FanartAction.More to "More"),
            seasons = listOf(season(1), season(2)), startSeason = 1, startEpisode = 2, cast = List(5) { DetailPerson("Person $it", "Role") }, facts = listOf(DetailLine("f", "Someone", "wrote it")),
        )
        val actions = object : DetailActions {
            override fun act(action: FanartAction) { asked += "act $action" }
            override fun playEpisode(season: Int, episode: Int) { asked += "play $season $episode" }
            override fun episodeMenu(season: Int, episode: Int) = listOf(MusicMenuItem("Play") { asked += "menu" })
            override fun seasonMenu(season: Int) = listOf(MusicMenuItem("Watched") { asked += "season $season" })
            override fun titleMenu() = listOf(
                MusicMenuItem("Play S2 E3", "Storm Warning") { asked += "title play" }, MusicMenuItem("Any episode", "one of 12, by chance") { asked += "random" },
                MusicMenuItem("The story so far", "up to S2 E3") { asked += "recap" }, MusicMenuItem("All watched", "12 episodes", sure = "sure? press OK again") { asked += "all" },
                MusicMenuItem("Add to library") { asked += "library" }, MusicMenuItem("Add to a playlist") { asked += "playlist" },
            )
            override fun moreComments() { asked += "more" }
            override fun openFact(fact: Int) { asked += "fact $fact" }
            override fun openTitle(place: DetailPlace, index: Int) = Unit
            override fun playTrailer(index: Int) = Unit
            override fun personOf(fact: Int): DetailPerson? = null
            override fun lookUp(person: DetailPerson) { asked += "person ${person.name}" }
            override fun openWork(index: Int) = Unit
            override fun retry() = Unit
        }
        val state = FanartDetailsState(DetailPlace.Page)
        val scene = ImageComposeScene(1920, 1080, Density(1f), coroutineContext = thread) { FanartDetails(state, model, actions, covered = false, onExit = { asked += "exit" }) }
        try {
            scene.frames(20)
            // fork:phone-remote pad - the phone is told the same, and its swipe moves the page without a key.
            val pad = com.nuvio.app.features.remote.RemotePad
            val said = pad.current.value?.key
            assertEquals("title", pad.current.value?.place)
            assertTrue(pad.act(com.nuvio.app.features.remote.RemotePadDo.Right))
            scene.frames(5)
            assertTrue(pad.current.value?.key != said, "the swipe did not move the action")
            pad.act(com.nuvio.app.features.remote.RemotePadDo.Left)
            scene.frames(5)
            assertEquals(said, pad.current.value?.key)
            scene.press(Key.DirectionRight)
            scene.press(Key.Enter)
            assertEquals(DetailPlace.Episodes, state.place)
            scene.press(Key.DirectionDown)
            scene.press(Key.Enter)
            assertEquals("play 1 3", asked.last())
            scene.shot("episodes")
            // To a flat page of faces: the slash takes the words, and the page comes in behind it.
            scene.press(Key.DirectionRight)
            Thread.sleep(80)
            scene.frames(8)
            val half = scene.still("cut")
            // The episode's very large number was at the right, where the slash has been already.
            for (x in 1500..1780 step 4) for (y in 330..640 step 4) assertTrue((half.getColor(x, y) and 0xFF) < 200, "a part of the number is left at $x, $y")
            assertEquals(DetailPlace.Cast, state.place)
            scene.shot("cast")
            scene.press(Key.Enter)
            assertEquals("person Person 0", asked.last())
            scene.press(Key.Escape)
            assertEquals(DetailPlace.Cast, state.place)
            scene.press(Key.Escape)
            assertEquals(DetailPlace.Page, state.place)
            // The title's own menu: what cannot be taken back asks once more, and moving away forgets the question.
            scene.press(Key.Menu)
            assertEquals(DetailPlace.Menu, state.place)
            scene.shot("title_menu")
            repeat(3) { scene.press(Key.DirectionDown) }
            scene.press(Key.Enter)
            scene.shot("title_menu_sure")
            scene.press(Key.DirectionDown)
            scene.press(Key.DirectionUp)
            scene.press(Key.Enter)
            assertEquals(DetailPlace.Menu, state.place)
            scene.press(Key.Enter)
            assertEquals("all", asked.last())
            assertEquals(DetailPlace.Page, state.place)
            // A line of the facts with no person behind it.
            scene.press(Key.DirectionDown)
            scene.press(Key.DirectionRight)
            scene.press(Key.DirectionRight)
            assertEquals(DetailPlace.Facts, state.place)
            scene.press(Key.Enter)
            assertEquals("fact 0", asked.last())
            scene.press(Key.Escape)
            scene.press(Key.Escape)
            assertEquals("exit", asked.last())
        } finally {
            scene.close()
        }
    }

    /** Search, a folder and the Library open a title with a hand-off, as Home does, but have shown no Play: OK must lead to the sources. */
    @Test
    fun aFilmOpenedFromSearchStartsOnPlayAndNotOnItsCast() {
        val item = MetaPreview(id = "tt1", type = "movie", name = "The Crossing")
        fun handed(seen: Boolean): FanartDetailsState {
            ShelfHomeMemory.detailsCard = ShelfCard.Meta(item)
            ShelfHomeMemory.detailsPageSeen = seen
            return FanartDetailsState(FanartDetailsRules.opensOn(ShelfHomeMemory.takeDetailsHandoff("tt1")!!.pageSeen))
        }
        val model = DetailModel(
            page = FanartPageText("The Crossing", listOf("2022"), 4f, "A ferry that only sails at night.", "21:41"), actions = listOf(FanartAction.Play to "Play", FanartAction.Details to "Details"),
            cast = List(5) { DetailPerson("Person $it", "Role") }, facts = listOf(DetailLine("f", "Someone", "wrote it")),
        )
        val actions = object : DetailActions {
            override fun act(action: FanartAction) { asked += "act $action" }
            override fun playEpisode(season: Int, episode: Int) = Unit
            override fun episodeMenu(season: Int, episode: Int) = emptyList<MusicMenuItem>()
            override fun seasonMenu(season: Int) = emptyList<MusicMenuItem>()
            override fun titleMenu() = emptyList<MusicMenuItem>()
            override fun openFact(fact: Int) = Unit
            override fun moreComments() = Unit
            override fun openTitle(place: DetailPlace, index: Int) = Unit
            override fun playTrailer(index: Int) = Unit
            override fun personOf(fact: Int): DetailPerson? = null
            override fun lookUp(person: DetailPerson) { asked += "person ${person.name}" }
            override fun openWork(index: Int) = Unit
            override fun retry() = Unit
        }
        fun open(state: FanartDetailsState, use: (ImageComposeScene) -> Unit) {
            val scene = ImageComposeScene(1920, 1080, Density(1f), coroutineContext = thread) { FanartDetails(state, model, actions, covered = false, onExit = { asked += "exit" }) }
            try {
                scene.frames(20)
                use(scene)
            } finally {
                scene.close()
            }
        }
        val search = handed(seen = false)
        open(search) { scene ->
            assertEquals(DetailPlace.Page, search.place)
            scene.shot("from_search")
            scene.press(Key.Enter)
            assertEquals("act Play", asked.last())
            // The cast is one step on, and Back comes to Play again before it leaves.
            scene.press(Key.DirectionDown)
            assertEquals(DetailPlace.Cast, search.place)
            scene.press(Key.Escape)
            assertEquals(DetailPlace.Page, search.place)
            scene.press(Key.Escape)
            assertEquals("exit", asked.last())
        }
        val home = handed(seen = true)
        open(home) { assertEquals(DetailPlace.Cast, home.place) }
    }

    @Test
    fun theRatingIsChosenWithLeftAndRightAndACommentIsReadInFull() {
        var rating by mutableStateOf<Int?>(null)
        val long = List(9) { "The night crossing is the best hour of television this year. Nobody raises a voice, and the sea does the rest." }.joinToString("\n\n")
        val model = DetailModel(
            page = FanartPageText("The Crossing", listOf("2022"), 4f, "A ferry that only sails at night.", "21:41"), actions = listOf(FanartAction.Play to "Play", FanartAction.More to "More"),
            facts = listOf(DetailLine("f", "Someone", "wrote it")),
            comments = listOf(
                DetailComment(DetailLine("a", "Maren Holt", "9 of 10", story = long, facts = listOf("Review", "14 March 2023", "212 likes")), long, spoiler = false),
                DetailComment(DetailLine("b", "tobias_k", "7 of 10", story = "This one gives the story away", facts = listOf("2 April 2023")), "The purser did it.", spoiler = true),
            ),
        )
        val actions = object : DetailActions {
            override fun act(action: FanartAction) = Unit
            override fun playEpisode(season: Int, episode: Int) = Unit
            override fun episodeMenu(season: Int, episode: Int) = emptyList<MusicMenuItem>()
            override fun seasonMenu(season: Int) = emptyList<MusicMenuItem>()
            override fun titleMenu() = listOf(
                MusicMenuItem("Play") {},
                MusicMenuItem("Your rating", FanartDetailsRules.ratingFact(null, rating, false, "Trakt"), stays = true, big = rating, step = { rating = FanartDetailsRules.ratingStep(rating, it) }) { asked += "rated $rating" },
                MusicMenuItem("Watched") {},
            )
            override fun openFact(fact: Int) = Unit
            override fun moreComments() { asked += "more" }
            override fun openTitle(place: DetailPlace, index: Int) = Unit
            override fun playTrailer(index: Int) = Unit
            override fun personOf(fact: Int): DetailPerson? = null
            override fun lookUp(person: DetailPerson) = Unit
            override fun openWork(index: Int) = Unit
            override fun retry() = Unit
        }
        val state = FanartDetailsState(DetailPlace.Page)
        val scene = ImageComposeScene(1920, 1080, Density(1f), coroutineContext = thread) { FanartDetails(state, model, actions, covered = false, onExit = {}) }
        try {
            scene.frames(20)
            scene.press(Key.DirectionRight)
            scene.press(Key.Enter)
            scene.press(Key.DirectionDown)
            scene.press(Key.DirectionRight)
            scene.press(Key.DirectionRight)
            scene.shot("rating")
            scene.press(Key.Enter)
            assertEquals("rated 8", asked.last())
            // Saving keeps the menu; Left on any other line leaves it.
            assertEquals(DetailPlace.Menu, state.place)
            scene.press(Key.DirectionDown)
            scene.press(Key.DirectionLeft)
            assertEquals(DetailPlace.Page, state.place)
            scene.press(Key.DirectionDown)
            scene.press(Key.DirectionRight)
            assertEquals(DetailPlace.Comments, state.place)
            scene.shot("comments")
            assertEquals("more", asked.last())
            scene.press(Key.Enter)
            scene.press(Key.DirectionDown)
            scene.shot("comment")
            scene.press(Key.DirectionRight)
            assertEquals(null, state.spoilerRead)
            scene.shot("comment_spoiler")
            scene.press(Key.Enter)
            assertEquals("b", state.spoilerRead)
            scene.press(Key.Escape)
            // The list is where the reading ended.
            assertEquals(DetailPlace.Comments, state.place)
            assertEquals(1, state.at["Comments"])
        } finally {
            scene.close()
        }
    }

    @Test
    fun aLateSourceDoesNotTakeTheFocusFromTheOneChosen() {
        fun line(key: String, title: String, quality: SourceQuality) = SourceLine(StreamItem(addonName = "A", addonId = "a"), key, title, "4.1 GB", "5.1", "English", quality, true, 4L shl 30, listOf("ntb"), "", "WEB")
        var lines by mutableStateOf(listOf(line("a", "1080p", SourceQuality.Hd), line("b", "720p", SourceQuality.Lower)))
        val scene = ImageComposeScene(1920, 1080, Density(1f), coroutineContext = thread) {
            FanartSources(lines, null, "S2 E4", emptyList(), "None", {}, false, { asked += "source ${it.key}" }, { emptyList() }, { emptyList() }, { asked += "back" }, ranked = true)
        }
        try {
            scene.frames(20)
            scene.press(Key.DirectionDown)
            lines = listOf(line("c", "4K", SourceQuality.Uhd)) + lines
            scene.frames(3)
            scene.press(Key.Enter)
            assertEquals("source b", asked.last())
            scene.shot("sources")
            // To the 4K ones, and OK plays the first of them.
            scene.press(Key.DirectionRight)
            scene.press(Key.Enter)
            assertEquals("source c", asked.last())
            scene.press(Key.DirectionLeft)
            scene.press(Key.DirectionLeft)
            assertEquals("back", asked.last())
        } finally {
            scene.close()
        }
    }

    @Test
    fun byteInsightsAreInsideDetailsAndDoNotRevealOnNavigationOrPhonePreview() {
        val secret = "A spoiler-sensitive production detail."
        var model by mutableStateOf(DetailModel(
            page = FanartPageText("The Crossing", listOf("2022"), 4f, "A quiet story.", "21:41"),
            actions = listOf(FanartAction.Play to "Play", FanartAction.Details to "Details"),
            insights = listOf(
                FilmInsight(com.nuvio.app.features.tonight.ByteSection.dna, "A quiet build.", listOf(10, 35, 65)),
                FilmInsight(com.nuvio.app.features.tonight.ByteSection.trivia, secret),
                FilmInsight(com.nuvio.app.features.tonight.ByteSection.characters, "Character guide."),
            ),
        ))
        val actions = object : DetailActions {
            override fun act(action: FanartAction) { asked += "act $action" }
            override fun playEpisode(season: Int, episode: Int) = Unit
            override fun episodeMenu(season: Int, episode: Int) = emptyList<MusicMenuItem>()
            override fun seasonMenu(season: Int) = emptyList<MusicMenuItem>()
            override fun titleMenu() = emptyList<MusicMenuItem>()
            override fun openFact(fact: Int) = Unit
            override fun moreComments() = Unit
            override fun openTitle(place: DetailPlace, index: Int) = Unit
            override fun playTrailer(index: Int) = Unit
            override fun personOf(fact: Int): DetailPerson? = null
            override fun lookUp(person: DetailPerson) = Unit
            override fun openWork(index: Int) = Unit
            override fun retry() = Unit
        }
        val state = FanartDetailsState(DetailPlace.Page)
        val scene = ImageComposeScene(1920, 1080, Density(1f), coroutineContext = thread) {
            FanartDetails(state, model, actions, covered = false, onExit = { asked += "exit" })
        }
        try {
            scene.frames(20)
            scene.press(Key.DirectionDown)
            assertEquals(DetailPlace.Insights, state.place)
            val pad = com.nuvio.app.features.remote.RemotePad
            assertEquals("Read", pad.current.value?.key)
            scene.shot("byte_dna")
            scene.press(Key.DirectionDown)
            assertEquals("Reveal", pad.current.value?.key)
            assertTrue(secret !in pad.current.value?.facts.orEmpty())
            scene.shot("byte_hidden")
            scene.press(Key.Enter)
            assertEquals("Hide", pad.current.value?.key)
            assertTrue(secret !in pad.current.value?.facts.orEmpty())
            scene.shot("byte_trivia")
            scene.press(Key.Escape)
            assertEquals(DetailPlace.Insights, state.place)
            assertEquals("Reveal", pad.current.value?.key)
            scene.press(Key.Enter)
            scene.press(Key.DirectionDown)
            assertEquals("Reveal", pad.current.value?.key)
            scene.press(Key.DirectionUp)
            assertEquals("Reveal", pad.current.value?.key)
            scene.press(Key.Enter)
            // On unpairing/profile switch the cached place disappears, even while a guide is open.
            model = model.copy(insights = emptyList())
            scene.frames(10)
            assertEquals(DetailPlace.Page, state.place)
            assertTrue(asked.isEmpty())
        } finally { scene.close() }
    }
}
