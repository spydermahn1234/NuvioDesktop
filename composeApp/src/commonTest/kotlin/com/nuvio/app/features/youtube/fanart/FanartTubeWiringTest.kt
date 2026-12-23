// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.youtube.fanart

import com.nuvio.app.features.youtube.YouTubeChannelTab
import com.nuvio.app.features.youtube.YouTubeFeedKind
import com.nuvio.app.features.youtube.YouTubeFeedState
import com.nuvio.app.features.youtube.YouTubeOpenChannel
import com.nuvio.app.features.youtube.YouTubePlaylist
import com.nuvio.app.features.youtube.YouTubeVideo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FanartTubeWiringTest {
    private fun video(id: String, percent: Int? = null, live: Boolean = false) =
        YouTubeVideo(id, "Video $id", "Channel", null, "10:00", null, watchedPercent = percent, wasLive = live)

    private fun ids(videos: List<YouTubeVideo>) = videos.map { it.videoId }

    @Test
    fun historyStandsUnderItsDays() {
        val videos = listOf("a", "b", "c", "d").map { video(it) }
        val days = TubeWiringRules.days(videos, mapOf("a" to "Today", "b" to "Today", "c" to "Yesterday"))
        assertEquals(listOf("Today", "Yesterday"), days.map { it.first })
        assertEquals(listOf("a", "b"), ids(days[0].second))
        // No heading of its own: it belongs with the one before it.
        assertEquals(listOf("c", "d"), ids(days[1].second))
        assertEquals(listOf(TubeWiringRules.NO_DAY), TubeWiringRules.days(videos, emptyMap()).map { it.first })
        assertTrue(TubeWiringRules.days(emptyList(), emptyMap()).isEmpty())
    }

    @Test
    fun hideSwitchesLeaveHistoryAndLiveTabAlone() {
        val videos = listOf(video("new"), video("seen", 100), video("part", 40), video("stream", live = true))
        fun kept(kind: YouTubeFeedKind, tab: YouTubeChannelTab? = null, watched: Boolean = true, streams: Boolean = true) =
            ids(TubeWiringRules.kept(videos, kind, tab, watched, streams))
        assertEquals(listOf("new", "part"), kept(YouTubeFeedKind.Home))
        assertEquals(listOf("new", "part", "stream"), kept(YouTubeFeedKind.Home, streams = false))
        assertEquals(4, kept(YouTubeFeedKind.History).size)
        assertEquals(listOf("new", "part", "stream"), kept(YouTubeFeedKind.Channel, YouTubeChannelTab.Live))
        assertEquals(listOf("new", "part"), kept(YouTubeFeedKind.Channel, YouTubeChannelTab.Videos))
    }

    @Test
    fun pageThatIsAllHiddenAsksForTheNext() {
        val state = YouTubeFeedState(videos = listOf(video("seen", 100)), continuation = "next", loaded = true)
        assertTrue(TubeWiringRules.wantsMore(state, emptyList()))
        assertTrue(TubeWiringRules.feed(state, emptyList()).loading)
        assertFalse(TubeWiringRules.feed(state, emptyList()).loaded)
        // The last page, an error, or something left to show: no more is asked for.
        assertFalse(TubeWiringRules.wantsMore(state.copy(continuation = null), emptyList()))
        assertFalse(TubeWiringRules.wantsMore(state.copy(error = "No"), emptyList()))
        assertFalse(TubeWiringRules.wantsMore(state, state.videos))
        assertTrue(TubeWiringRules.feed(state.copy(continuation = null), emptyList()).loaded)
    }

    @Test
    fun miniPlayersCopyComesBackOnlyFromAnotherPage() {
        val channel = YouTubeOpenChannel("UC1", "One", null)
        val list = YouTubePlaylist("PL1", "Mine", null, null)
        val later = YouTubePlaylist("WL", "Watch later", null, null)
        // Left where the tab was: every place finds its own way back.
        for (place in listOf(TubePlace.Front, TubePlace.New, TubePlace.ForYou, TubePlace.Channels, TubePlace.Playlists, TubePlace.History, TubePlace.Queue, TubePlace.Find, TubePlace.Channel("UC1", "One", "pic"), TubePlace.Playlist(list))) {
            assertNull(TubeWiringRules.carried(TubeWiringRules.oldName(place), place, channel, list), place.key)
        }
        assertNull(TubeWiringRules.carried(TubeWiringRules.oldName(TubePlace.Later), TubePlace.Later, channel, later))
        assertEquals(TubePlace.Channel("UC1", "One"), TubeWiringRules.carried(YouTubeFeedKind.Channel.name, TubePlace.Front, channel, list))
        assertEquals(TubePlace.Later, TubeWiringRules.carried(YouTubeFeedKind.Playlist.name, TubePlace.Front, channel, later))
        assertNull(TubeWiringRules.carried(YouTubeFeedKind.Channel.name, TubePlace.Front, null, null))
    }
}
