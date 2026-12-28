package com.nuvio.app.features.music.library

import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicArtistRef
import com.nuvio.app.features.music.MusicClip
import com.nuvio.app.features.music.MusicHistoryItem
import com.nuvio.app.features.music.MusicPlayerState
import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.music.parseHistory
import com.nuvio.app.features.player.skip.DateComponents
import com.nuvio.app.features.youtube.daysFromCivil
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MusicPlayLogTest {
    private fun play(at: Long, album: String?, source: String? = album, kind: String? = "Album", title: String = "t$at") =
        PlayEntry(atMs = at, videoId = "v$at", title = title, albumBrowseId = album, albumTitle = album, sourceId = source, sourceTitle = source, sourceKind = kind)

    @Test
    fun lastPlayedAndCountsAreByAlbum() {
        val log = listOf(play(30, "MPREb_a"), play(20, "MPREb_b"), play(10, "MPREb_a"))
        assertEquals(mapOf("MPREb_a" to 30L, "MPREb_b" to 20L), lastPlayedByAlbum(log))
        assertEquals(mapOf("MPREb_a" to 2, "MPREb_b" to 1), playsByAlbum(log))
    }

    @Test
    fun recentPlaysListEachAlbumOrQueueOnceNewestFirst() {
        val log = listOf(
            play(50, "MPREb_x", source = "list:RDTMAK5uy_discover", kind = "Radio"),
            play(40, "MPREb_a"),
            play(30, "MPREb_y", source = "list:RDTMAK5uy_discover", kind = "Radio"),
            play(20, "MPREb_a"),
            play(10, null, source = "radio:abcdefghijk", kind = "Radio"),
            play(5, null, source = "home:remixes", kind = "Mix"),
        )
        val recent = recentPlays(log)
        assertEquals(listOf("queue:list:RDTMAK5uy_discover", "album:MPREb_a", "queue:radio:abcdefghijk"), recent.map { it.key })
        val mix = recent.first() as RecentPlay.Queue
        assertEquals("RDTMAK5uy_discover", mix.playlistId)
        assertTrue((recent[2] as RecentPlay.Queue).playlistId == null, "a song radio has no list id")
    }

    private fun albumRun(album: String?): String =
        if (album == null) "" else "{\"text\":\"Album\",\"navigationEndpoint\":{\"browseEndpoint\":{\"browseId\":\"" + album + "\"}}}"

    private fun row(id: String, title: String, album: String? = null) =
        """{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"$id"},"flexColumns":[
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$title"}]}}},
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Prince","navigationEndpoint":{"browseEndpoint":{"browseId":"UCprince"}}}]}}},
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[${albumRun(album)}]}}}
        ]}}"""

    private fun shelf(title: String, vararg rows: String) =
        """{"musicShelfRenderer":{"title":{"runs":[{"text":"$title"}]},"contents":[${rows.joinToString(",")}]}}"""

    @Test
    fun historyPageReadsEachHeadingsSongs() {
        val body = """{"contents":{"singleColumnBrowseResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
            ${shelf("Today", row("aaaaaaaaaaa", "Kiss", "MPREb_pr"), row("bbbbbbbbbbb", "1999"))},
            ${shelf("Yesterday", row("ccccccccccc", "Purple Rain", "MPREb_pr"))}
        ]}}}}]}}}"""
        val page = parseHistory(body)!!
        assertEquals(listOf("Today" to "Kiss", "Today" to "1999", "Yesterday" to "Purple Rain"), page.items.map { it.section to it.track.title })
        assertEquals("MPREb_pr", page.items.first().track.albumBrowseId)
        assertEquals(null, parseHistory("""{"contents":{}}"""))
        // fork:your-year: a later page continuing a shelf (no title) is read too.
        val next = parseHistory("""{"continuationContents":{"musicShelfContinuation":{"contents":[${row("ddddddddddd", "Raspberry Beret")}]}}}""")!!
        assertEquals(listOf("" to "Raspberry Beret"), next.items.map { it.section to it.track.title })
    }

    private fun item(section: String, id: String) =
        MusicHistoryItem(section, MusicTrack(id, "t$id", listOf(MusicArtistRef("Prince")), 0, 1, true, albumBrowseId = "MPREb_pr"))

    @Test
    fun historyIsDatedByHeadingKeepsItsOrderAndImportsOnce() {
        val day = 24L * 60 * 60 * 1000
        val now = 100 * day
        val items = listOf(item("Today", "a"), item("Today", "b"), item("Yesterday", "c"))
        val first = historyEntries(items, now, emptyList())
        assertEquals(listOf("a", "b", "c"), first.map { it.videoId })
        assertEquals(now, first[0].atMs)
        assertTrue(first[0].atMs > first[1].atMs && first[1].atMs > first[2].atMs)
        assertEquals(now - day, first[2].atMs)
        assertTrue(historyEntries(items, now, first).isEmpty())
        // The same song a week earlier is another play.
        assertEquals(1, historyEntries(listOf(item("This week", "a")), now, first.filter { it.videoId == "a" }.map { it.copy(atMs = now - 8 * day) }).size)
    }

    // fork:your-year: track length and History flag in the log, month headings, the whole-year import.

    private val day = 24L * 60 * 60 * 1000
    private fun noon(y: Int, m: Int, d: Int, offset: Long = 0) = daysFromCivil(DateComponents(y, m, d)) * day + day / 2 - offset

    @Test
    fun durationAndHistoryFlagRoundTripAndOldLogsStillLoad() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
        val entry = PlayEntry(atMs = 5, videoId = "v", title = "t", durationMs = 215_000, fromHistory = true)
        assertEquals(entry, json.decodeFromString<List<PlayEntry>>(json.encodeToString(listOf(entry))).single())
        val old = json.decodeFromString<List<PlayEntry>>("""[{"atMs":7,"videoId":"w","title":"u","sourceKind":"Album"}]""").single()
        assertEquals(null, old.durationMs)
        assertEquals(false, old.fromHistory)
        assertTrue("durationMs" !in json.encodeToString(listOf(old)), "defaults are not written")
    }

    @Test
    fun monthHeadingsDateToTheMiddleOfTheMonth() {
        val dec2 = noon(2026, 12, 2)
        assertEquals(noon(2026, 10, 15), historyHeadingDateMs("October", dec2))
        assertEquals(noon(2025, 11, 15), historyHeadingDateMs("November 2025", dec2))
        assertEquals(noon(2026, 11, 15), historyHeadingDateMs("Last month", dec2))
        assertEquals(noon(2025, 12, 15), historyHeadingDateMs("December", noon(2026, 3, 10)))
        assertEquals(noon(2026, 10, 15, offset = 3_600_000), historyHeadingDateMs("October", dec2, offsetMs = 3_600_000))
        assertEquals(noon(2026, 10, 12), historyHeadingDateMs("Oct 12", dec2))
        assertEquals(dec2 - day, historyHeadingDateMs("Yesterday", dec2))
        // A heading it does not know never dates newer than the row above it.
        assertEquals(noon(2026, 9, 1), historyHeadingDateMs("Some time ago", dec2, previousMs = noon(2026, 9, 1)))
    }

    @Test
    fun wholeYearImportKeepsOrderDatesNeverGoUpAndAddsNothingTwice() {
        val now = noon(2026, 12, 2)
        val items = listOf(
            item("Today", "a"), item("Yesterday", "b"), item("November", "c"), item("November", "d"),
            item("Mystery heading", "e"), item("October", "f"), item("October", "f"), item("November 2025", "g"),
        ).map { it.copy(track = it.track.copy(durationSeconds = 200)) }
        val first = historyEntries(items, now, emptyList())
        assertEquals(listOf("a", "b", "c", "d", "e", "f", "g"), first.map { it.videoId })
        assertTrue(first.zipWithNext().all { (newer, older) -> newer.atMs > older.atMs }, "dates go down the page")
        assertEquals(noon(2026, 10, 15), first.single { it.videoId == "f" }.atMs)
        assertTrue(first.all { it.fromHistory && it.durationMs == 200_000L })
        assertTrue(historyEntries(items, now, first + listOf(play(now, null))).isEmpty(), "a second import adds nothing")
        // Played in Nuvio on 2 October: the October row is that song again, not another play. One in September is.
        val nuvio = PlayEntry(atMs = noon(2026, 10, 2), videoId = "f", title = "tf")
        assertTrue(historyEntries(listOf(item("October", "f")), now, listOf(nuvio)).isEmpty())
        assertEquals(1, historyEntries(listOf(item("October", "f")), now, listOf(nuvio.copy(atMs = noon(2026, 9, 28)))).size)
    }

    @Test
    fun aPlayInBothFilesCountsOnceAndTheNewestIsFirst() {
        fun play(at: Long, id: String) = PlayEntry(atMs = at, videoId = id, title = id)
        val whole = listOf(play(30, "c"), play(20, "b"), play(10, "a"))
        assertEquals(whole, playLogJoined(emptyList(), whole))
        assertEquals(listOf(50L, 40L, 30L, 20L, 10L), playLogJoined(listOf(play(50, "a"), play(40, "d"), play(30, "c")), whole).map { it.atMs })
        assertEquals(listOf("a"), playLogJoined(listOf(play(50, "a")), emptyList()).map { it.videoId })
    }

    // fork:your-year: when a load counts, and the year story's clips never do.

    @Test
    fun aLoadCountsOnceAfterThirtySecondsOrHalfAShortTrack() {
        assertEquals(PlayLogStep.Wait, playLogStep(true, false, loadId = 4, countedLoadId = 3, positionMs = 29_999, durationMs = 200_000))
        assertEquals(PlayLogStep.Count, playLogStep(true, false, 4, 3, 30_000, 200_000))
        assertEquals(PlayLogStep.Count, playLogStep(true, false, 4, 3, 20_000, 40_000))
        assertEquals(PlayLogStep.Wait, playLogStep(false, false, 4, 3, 90_000, 200_000))
        assertEquals(PlayLogStep.Wait, playLogStep(true, false, 4, 4, 90_000, 200_000))
    }

    @Test
    fun aClipLoadIsNeverCountedEvenOpenedPastTheThreshold() {
        assertEquals(PlayLogStep.Never, playLogStep(true, true, 4, 3, 75_000, 200_000))
        assertEquals(PlayLogStep.Never, playLogStep(false, true, 4, 3, 75_000, 200_000))
        assertEquals(PlayLogStep.Wait, playLogStep(true, true, 4, 4, 75_000, 200_000))
    }

    @Test
    fun onlyTheClipsOwnAlbumIsTheClipNotTheSameSongStartedAnotherWay() {
        val track = MusicTrack("v1", "Song", listOf(MusicArtistRef("A")), 200, 1, true)
        val clipAlbum = MusicAlbum("MPREb_a", "Album", emptyList(), null, "Album", null, listOf(track), null)
        val clip = MusicClip(clipAlbum, "v1")
        assertTrue(MusicPlayerState(album = clipAlbum, track = track).isClipOf(clip))
        assertFalse(MusicPlayerState(album = clipAlbum.copy(), track = track).isClipOf(clip), "Nick's own play of the song")
        assertFalse(MusicPlayerState(album = clipAlbum, track = track).isClipOf(null), "no clip marked (a failed or stopped clip)")
        assertFalse(MusicPlayerState().isClipOf(clip))
    }
}
