package com.nuvio.app.features.youtube.fanart

import com.nuvio.app.features.youtube.YouTubeChannel
import com.nuvio.app.features.youtube.YouTubePlaylist
import com.nuvio.app.features.youtube.YouTubeVideo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:fanart-look - the pure part of YouTube in the fan-art look. */
class FanartTubeRulesTest {
    private fun video(id: String, title: String = id, length: String? = "10:00", details: String? = "1.2M views • 8 hours ago", percent: Int? = null, channel: String = "UC1") =
        YouTubeVideo(id, title, "Channel $channel", details, length, "https://i.ytimg.com/vi/$id/hqdefault.jpg", percent, channel)

    private fun feed(vararg videos: YouTubeVideo) = TubeFeed(videos.toList(), loaded = true)

    @Test
    fun theQueueIsOnlyAWordWhileThereIsOne() {
        assertEquals(listOf("New", "For you", "Later", "Channels", "Playlists", "History", "Find"), FanartTubeRules.words(0).map { it.title })
        assertEquals("Queue", FanartTubeRules.words(2)[3].title)
    }

    @Test
    fun factsAreWrittenOut() {
        assertEquals(listOf("Channel UC1", "31 mins", "8 hours ago"), FanartTubeRules.facts(video("a", length = "31:10")))
        assertEquals("7 h 2 mins", FanartTubeRules.length(video("a", length = "7:02:00")))
        assertEquals("1 h", FanartTubeRules.length(video("a", length = "59:50")))
        assertEquals("45 s", FanartTubeRules.length(video("a", length = "0:45")))
        assertEquals("live", FanartTubeRules.length(video("a", length = "LIVE")))
        assertNull(FanartTubeRules.length(video("a", length = null)))
        assertEquals("streamed 3 days ago", FanartTubeRules.age("9K views • Streamed 3 days ago"))
        assertEquals(listOf("10 mins", "9K views"), FanartTubeRules.facts(video("a", details = "9K views"), channel = false))
    }

    @Test
    fun whatIsLeftOfAVideo() {
        assertEquals("5 h 29 mins left", FanartTubeRules.left(video("a", length = "7:02:00", percent = 22)))
        assertEquals("watched", FanartTubeRules.left(video("a", percent = 95)))
        assertEquals("10 mins", FanartTubeRules.left(video("a", percent = 0)))
        assertTrue(FanartTubeRules.started(video("a", percent = 40)))
        assertFalse(FanartTubeRules.started(video("a", percent = 100)))
    }

    @Test
    fun theLargePicturesComeFirstAndASmallOneIsBlurred() {
        val pictures = FanartTubeRules.pictures(video("abc"))
        assertEquals(listOf("maxresdefault", "hq720", "hqdefault"), pictures.map { it.url.substringAfterLast('/').substringBefore('.') })
        assertEquals(listOf(false, false, true), pictures.map { it.blurred })
        val list = FanartTubeRules.playlist(YouTubePlaylist("PL", "Boats", "https://i.ytimg.com/vi/xyz/hqdefault.jpg?x=1", "12 videos"))
        assertTrue(list.pictures.first().url.endsWith("/vi/xyz/maxresdefault.jpg"))
    }

    @Test
    fun aChannelSaysHowManyAreNew() {
        val new = listOf(video("a"), video("b", percent = 50), video("c", channel = "UC2"), video("d"))
        val row = FanartTubeRules.channel(YouTubeChannel("UC1", "Kettle", null, "412K subscribers"), new)
        assertEquals(listOf("2 new"), row.facts)
        assertTrue("/vi/a/" in row.pictures.first().url)
        assertEquals(listOf("5 videos, 1K subscribers"), FanartTubeRules.channel(YouTubeChannel("UC9", "Quiet", null, "5 videos • 1K subscribers"), new).facts)
    }

    @Test
    fun findKeepsWhatWasThereAndAddsTheAnswerUnderIt() {
        val model = TubeModel(channels = listOf(YouTubeChannel("UC1", "Rainy City", null, null)), new = feed(video("a", "Rain at night"), video("b", "Snow")), searches = listOf("boats"))
        val before = FanartTubeRules.find("rain", model)
        assertEquals(listOf("c:UC1", "v:a"), before.map { it.key })
        val after = FanartTubeRules.find("rain", model.copy(answered = "rain", results = feed(video("z", "Anything"), video("a", "Rain at night"))))
        assertEquals(listOf("c:UC1", "v:a", "v:z"), after.map { it.key })
        // The answer to other words is not shown.
        assertEquals(before, FanartTubeRules.find("rain", model.copy(answered = "rai", results = feed(video("z")))))
        assertEquals(listOf("s:boats"), FanartTubeRules.find(" ", model).map { it.key })
        assertEquals("Looking", FanartTubeRules.findNote("snowy", model))
        assertEquals("Nothing found. Delete a letter.", FanartTubeRules.findNote("snowy", model.copy(answered = "snowy", results = feed())))
    }

    @Test
    fun anEmptyPageSaysWhyAndWhatOkDoes() {
        val out = TubeModel(signedIn = false)
        assertEquals(TubeNote.Act.Settings, FanartTubeRules.note(TubePlace.New, out, TubeFeed(), 0)?.act)
        // Nothing is asked for without an account, so a channel left open says so too.
        assertEquals(TubeNote.Act.Settings, FanartTubeRules.note(TubePlace.Channel("UC1", "x"), out, TubeFeed(loading = true), 0)?.act)
        assertEquals(TubeNote.Act.Settings, FanartTubeRules.note(TubePlace.Later, TubeModel(needsChoice = true), TubeFeed(), 0)?.act)
        val failed = FanartTubeRules.note(TubePlace.New, TubeModel(), TubeFeed(error = "No answer."), 0)
        assertEquals(TubeNote("No answer. Press OK to try again.", TubeNote.Act.Retry), failed)
        assertNull(FanartTubeRules.note(TubePlace.New, TubeModel(), TubeFeed(error = "No answer."), 3))
        assertTrue("hidden" in FanartTubeRules.note(TubePlace.New, TubeModel(hideWatched = true), feed(), 0)!!.text)
    }

    @Test
    fun theWallIsThreeWideAndTheThirdRowLooksIn() {
        assertEquals(TubeRect(680f, 190f, 560f, 315f), FanartTubeRules.wallRect(1, 0))
        assertTrue(FanartTubeRules.wallRect(6, 0).y in 950f..1060f)
        assertEquals(0, FanartTubeRules.wallTop(2, 14))
        assertEquals(2, FanartTubeRules.wallTop(6, 14))
        // The last two rows stay together.
        assertEquals(3, FanartTubeRules.wallTop(13, 14))
        assertEquals(0, FanartTubeRules.wallTop(0, 0))
        // Never more than five rows of pictures.
        assertEquals(15, FanartTubeRules.wallWindow(20, 300).count())
    }

    @Test
    fun arrowsOnTheWall() {
        assertEquals(3, FanartTubeRules.wallMove(2, 1, 0, 8))
        assertEquals(5, FanartTubeRules.wallMove(2, 0, 1, 8))
        assertEquals(7, FanartTubeRules.wallMove(5, 0, 1, 8))
        assertNull(FanartTubeRules.wallMove(7, 0, 1, 8))
        assertNull(FanartTubeRules.wallMove(1, 0, -1, 8))
        assertNull(FanartTubeRules.wallMove(0, 1, 0, 0))
    }

    @Test
    fun aChannelsRowKeepsTheOneInFocusOnThePage() {
        // Two are in the middle.
        assertEquals(500f, FanartTubeRules.rowRect(0, 0, 2).x)
        for (i in 0 until 30) FanartTubeRules.rowRect(i, i, 30).let { assertTrue(it.x >= 60f && it.x + it.w <= 1860f, "$i at ${it.x}") }
        assertEquals(1860f, FanartTubeRules.rowRect(29, 29, 30).let { it.x + it.w })
    }

    @Test
    fun namesOfDaysStayAroundTheOpenOne() {
        assertEquals(0..2, FanartTubeRules.tabWindow(0, 3))
        assertEquals(6..10, FanartTubeRules.tabWindow(7, 30))
        assertEquals(25..29, FanartTubeRules.tabWindow(29, 30))
    }

    @Test
    fun backLeavesAMenuThenThePage() {
        val state = FanartTubeState(TubePlace.Front)
        state.go(TubePlace.New)
        state.at["new"] = 4
        state.go(TubePlace.Menu(video("a")))
        assertEquals(TubePlace.New, state.under)
        // A menu that leads somewhere is left behind.
        state.go(TubePlace.Channel("UC1", "x"))
        assertEquals(listOf("front", "new", "channel:UC1"), state.stack.map { it.key })
        state.at["channel:UC1:Videos"] = 3
        state.openOptions()
        assertTrue(state.back())
        assertEquals("channel:UC1", state.place.key)
        assertTrue(state.back())
        assertNull(state.at["channel:UC1:Videos"])
        assertEquals(4, state.at["new"])
        assertTrue(state.back())
        assertFalse(state.back())
    }

    @Test
    fun aWholeAlbumPutUpAtOnceIsOneThingAmongTheNewest() {
        val album = (1..5).map { video("song$it", channel = "UC9") }
        val items = FanartTubeRules.newest(listOf(video("a")) + album + video("b") + video("c"), emptyList())
        assertEquals(listOf("a", "Channel UC9", "b", "c"), items.map { it.title })
        assertEquals(listOf("5 new videos", "8 hours ago"), items[1].facts)
        assertEquals("UC9", (items[1].does as TubeItem.Does.Channel).channel.channelId)
        // Three in a row stay as they are.
        assertEquals(3, FanartTubeRules.newest(album.take(3), emptyList()).size)
    }
}
