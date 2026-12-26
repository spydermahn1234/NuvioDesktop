package com.nuvio.app.features.music

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The rows are music.youtube.com's answer for "missy elliott" of Dec 26 2026, cut down. */
class MusicSuggestedTest {
    private fun text(vararg runs: String) = """{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[${runs.joinToString(",")}]}}}"""
    private fun run(text: String, id: String? = null, type: String = "ARTIST") = """{"text":"$text"${id?.let { ""","navigationEndpoint":{"browseEndpoint":{"browseId":"$it","browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":{"pageType":"MUSIC_PAGE_TYPE_$type"}}}}""" } ?: ""}}"""
    private fun song(title: String, by: String, artistId: String, album: String, albumId: String, video: String) =
        """{"musicResponsiveListItemRenderer":{"flexColumns":[${text(run(title))},${text(run("Song"), run(" • "), run(by, artistId), run(" • "), run("270M plays"))},${text(run(album, albumId, "ALBUM"))}],
        "playlistItemData":{"videoId":"$video"},"navigationEndpoint":{"watchEndpoint":{"videoId":"$video","watchEndpointMusicSupportedConfigs":{"watchEndpointMusicConfig":{"musicVideoType":"MUSIC_VIDEO_TYPE_ATV"}}}}}}"""

    private val body = """{"contents":[{"searchSuggestionsSectionRenderer":{"contents":[
        {"searchSuggestionRenderer":{"suggestion":{"runs":[{"text":"missy elliott"}]},"navigationEndpoint":{"searchEndpoint":{"query":"missy elliott"}}}}]}},
        {"searchSuggestionsSectionRenderer":{"contents":[
        {"musicResponsiveListItemRenderer":{"flexColumns":[${text(run("Missy \\\"Misdemeanor\\\" Elliott"))},${text(run("6.07M monthly audience"))}],
          "navigationEndpoint":{"browseEndpoint":{"browseId":"UCmissy","browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":{"pageType":"MUSIC_PAGE_TYPE_ARTIST"}}}}}},
        ${song("Work It", "Missy Elliott", "UCmissy", "Under Construction", "MPREb_uc", "aeFP8T6GGb0")},
        ${song("Get Ur Freak On", "Missy Elliott", "UCmissy", "Miss E... So Addictive", "MPREb_me", "QshTZrpRQ_g")},
        ${song("4 My People", "Missy Elliott", "UCmissy", "Miss E... So Addictive", "MPREb_me", "EDKNIevSyAg")}]}}]}"""

    private val rows = parseSearchEverything(body)

    @Test
    fun anArtistIsFoundByTheNameOnTheSongsWhenThePageHasAnother() {
        assertEquals("Missy \"Misdemeanor\" Elliott", rows.artists.single().name)
        assertEquals(listOf(MusicArtistSummary("UCmissy", "Missy Elliott", null)), rows.artistsCalled("missy elliott").map { it.copy(name = "Missy Elliott") })
        assertTrue(rows.artistsCalled("Missy").isEmpty())
    }

    @Test
    fun theSongsAndTheirAlbumsStandInForASearch() {
        val all = rows.asSearch()
        assertEquals(listOf("Work It", "Get Ur Freak On", "4 My People"), all.songs.map { it.title })
        assertEquals(listOf("MPREb_uc", "MPREb_me"), all.albums.map { it.browseId })
        assertEquals("Under Construction", all.albums.first().title)
        assertEquals("UCmissy", all.top?.artists?.single()?.browseId)
        assertEquals(listOf("missy elliott"), parseSearchSuggestions(body))
    }
}
