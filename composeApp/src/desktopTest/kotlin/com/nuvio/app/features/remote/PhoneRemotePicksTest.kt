package com.nuvio.app.features.remote

import com.nuvio.app.features.tonight.TonightKind
import com.nuvio.app.features.tonight.TonightPick
import com.nuvio.app.features.tonight.TonightTitle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// fork:tonight - "Tonight, on Brain". Spyder's Brain reads the same line (NuvioLines.parsePicks).
class PhoneRemotePicksTest {
    @Test
    fun theThreeMessagesParse() {
        assertEquals(RemoteMessage.Picks, PhoneRemoteProtocol.parse("PICKS"))
        assertEquals(RemoteMessage.PicksSkip("movie", "tmdb:949"), PhoneRemoteProtocol.parse("PICKS_SKIP movie tmdb%3A949"))
        assertEquals(RemoteMessage.PlayTitle("series", "tt0903747"), PhoneRemoteProtocol.parse("PLAY_TITLE series tt0903747"))
    }

    @Test
    fun malformedLinesAreDropped() {
        assertNull(PhoneRemoteProtocol.parse("PICKS_SKIP movie"))
        assertNull(PhoneRemoteProtocol.parse("PLAY_TITLE"))
        assertNull(PhoneRemoteProtocol.parse("PLAY_TITLE movie %20"))
    }

    @Test
    fun picksTravelAsOneLine() {
        val film = TonightTitle(
            type = "movie", id = "tmdb:949", name = "Heat, again", kind = TonightKind.Film,
            year = 1995, runtimeMinutes = 170, poster = "https://img/h.jpg",
        )
        val show = TonightTitle(type = "series", id = "tt1", name = "Dark", kind = TonightKind.Show, runtimeMinutes = 50)
        assertEquals(
            "PICKS 1410 movie,tmdb%3A949,Heat%2C%20again,1995,170,On%20your%20list,https%3A%2F%2Fimg%2Fh.jpg;" +
                "series,tt1,Dark,-,50,Worth%20a%20try,-",
            PhoneRemoteLibraryLines.picksLine(1410, listOf(TonightPick(film, "On your list"), TonightPick(show, "Worth a try"))),
        )
        assertEquals("PICKS 1410 -", PhoneRemoteLibraryLines.picksLine(1410, emptyList()))
    }
}
