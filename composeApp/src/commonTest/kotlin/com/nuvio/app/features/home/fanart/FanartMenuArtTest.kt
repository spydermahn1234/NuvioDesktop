package com.nuvio.app.features.home.fanart

import com.nuvio.app.features.home.LiveTvHomeCard
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.shelves.ShelfCard
import com.nuvio.app.features.iptv.IptvEpgEntry
import com.nuvio.app.features.iptv.IptvProgrammeKind
import com.nuvio.app.features.music.library.ArtistArtwork
import com.nuvio.app.features.music.library.LibraryArtist
import com.nuvio.app.features.settings.SettingsPage
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.youtube.YouTubeHistoryEntry
import com.nuvio.app.features.youtube.YouTubeVideo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FanartMenuArtTest {
    private val film = ShelfCard.Meta(MetaPreview(id = "f", type = "movie", name = "Film"))
    private val series = ShelfCard.Meta(MetaPreview(id = "s", type = "series", name = "Series"))
    private val started = ShelfCard.Progress(
        ContinueWatchingItem(
            parentMetaId = "p", parentMetaType = "movie", videoId = "p", title = "p", subtitle = "",
            imageUrl = null, seasonNumber = null, episodeNumber = null, resumePositionMs = 0L, durationMs = 0L, progressFraction = 0f,
        ),
    )
    private val pool = mapOf(FanartKind.Films to listOf(started, film), FanartKind.Series to listOf(series))

    @Test
    fun noFilmOrSeriesStandsBehindMusicYouTubeOrLiveTv() {
        for (word in listOf(FanartWord.Music, FanartWord.YouTube, FanartWord.LiveTv)) assertTrue(FanartMenuRules.cards(word, pool).isEmpty(), word.name)
    }

    @Test
    fun filmsShowFilmsAndSeriesShowSeries() {
        assertEquals(listOf(started, film), FanartMenuRules.cards(FanartWord.Films, pool))
        assertEquals(listOf<ShelfCard>(series), FanartMenuRules.cards(FanartWord.Series, pool))
        // No series yet: nothing, never a film.
        assertTrue(FanartMenuRules.cards(FanartWord.Series, pool - FanartKind.Series).isEmpty())
        assertEquals(listOf<ShelfCard>(film, series), FanartMenuRules.cards(FanartWord.Tonight, pool))
        assertEquals(listOf<ShelfCard>(started, film, series), FanartMenuRules.cards(FanartWord.Settings, pool))
    }

    @Test
    fun artistsPlayedLastComeFirst() {
        assertEquals(listOf("Eminem", "Portishead", "Queen"), FanartMenuRules.artists(listOf("Eminem", null, "eminem", "Portishead", " "), listOf("Queen", "Portishead")))
        val artist = LibraryArtist(id = "1", name = "Queen", art = ArtistArtwork(thumb = "t", wideThumb = "w", backgrounds = listOf("a", "b")))
        assertEquals("a", FanartMenuRules.wide(artist, emptySet()))
        assertEquals("w", FanartMenuRules.wide(artist, setOf("a", "b")))
        assertEquals(null, FanartMenuRules.wide(null, emptySet()))
    }

    @Test
    fun videosComeFromTheChannelsYouFollowElseFromWhatYouWatched() {
        val new = YouTubeVideo("n", "New", null, null, null, null)
        val old = listOf(YouTubeHistoryEntry("a", "A", watchedOn = "2026-12-01"), YouTubeHistoryEntry("b", "B", watchedOn = "2026-12-24"))
        fun ids(choices: List<FanartChoice>) = choices.map { it.first().url.substringAfter("/vi/").substringBefore('/') }
        assertEquals(listOf("n"), ids(FanartMenuRules.videos(listOf(new, new), emptyList(), old)))
        assertEquals(listOf("b", "a"), ids(FanartMenuRules.videos(emptyList(), emptyList(), old)))
    }

    @Test
    fun newsAndSportAreNotLookedUp() {
        fun card(kind: String?) = LiveTvHomeCard("r", "ITV1", null, "Vera", 10L, null, now = IptvEpgEntry(startMs = 0L, endMs = 3_600_000L, title = "Vera", kind = kind))
        assertEquals(listOf("Vera"), FanartMenuRules.looks(card(null)).map { it.title })
        assertTrue(FanartMenuRules.looks(card(IptvProgrammeKind.NEWS)).isEmpty())
        assertTrue(FanartMenuRules.looks(card(IptvProgrammeKind.SPORT)).isEmpty())
    }

    @Test
    fun aPageOfSettingsShowsWhatItIsAbout() {
        assertEquals(FanartWord.Music, FanartMenuRules.wordOf(SettingsPage.Music))
        assertEquals(FanartWord.LiveTv, FanartMenuRules.wordOf(SettingsPage.Iptv))
        assertEquals(null, FanartMenuRules.wordOf(SettingsPage.Playback))
    }
}
