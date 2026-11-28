package com.nuvio.app.features.lights.filmhooks
// FORK (Spyder): Nick's film hooks, not in UmbraProjects. See CLAUDE.md.

import com.nuvio.app.features.player.skip.SkipInterval
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FilmHookTimelineTest {
    private val twoHours = 7_200_000L

    // Credits marker at 90% of the runtime (6480 s).
    private val intervals = listOf(SkipInterval(6_480.0, 7_150.0, "outro", "introdb"))

    @Test
    fun aWholeFilmGivesEachEventOnce() {
        val timeline = FilmHookTimeline()
        val events = mutableListOf<FilmHookEvent>()
        events += timeline.onPhase("tt0133093", FilmHookPhase.Loading)
        events += timeline.onPhase("tt0133093", FilmHookPhase.Playing)
        events += timeline.onTick(1_000_000L, twoHours, intervals)
        events += timeline.onPhase("tt0133093", FilmHookPhase.Paused)
        events += timeline.onPhase("tt0133093", FilmHookPhase.Playing)
        events += timeline.onPhase("tt0133093", FilmHookPhase.Loading)
        for (positionMs in listOf(6_470_000L, 6_475_000L, 6_481_000L, 6_486_000L, 6_491_000L)) {
            events += timeline.onTick(positionMs, twoHours, intervals)
        }
        events += timeline.onPhase("tt0133093", FilmHookPhase.Ended)
        events += timeline.onPhase("tt0133093", FilmHookPhase.Gone)
        assertEquals(
            listOf(FilmHookEvent.START, FilmHookEvent.PAUSE, FilmHookEvent.RESUME, FilmHookEvent.CREDITS, FilmHookEvent.END),
            events,
        )
    }

    @Test
    fun aSeekIntoTheCreditsSendsNoCredits() {
        val timeline = FilmHookTimeline()
        assertEquals(listOf(FilmHookEvent.START), timeline.onPhase("tt0133093", FilmHookPhase.Playing))
        val events = mutableListOf<FilmHookEvent>()
        for (positionMs in listOf(1_000_000L, 6_500_000L, 6_505_000L, 6_510_000L)) {
            events += timeline.onTick(positionMs, twoHours, intervals)
        }
        assertEquals(emptyList(), events)
    }

    @Test
    fun theFirstTickAfterStartIsNotPlayingIntoTheCredits() {
        val timeline = FilmHookTimeline()
        timeline.onTick(6_470_000L, twoHours, intervals) // before START: a resume point, not playback
        timeline.onPhase("tt0133093", FilmHookPhase.Playing)
        assertEquals(emptyList(), timeline.onTick(6_481_000L, twoHours, intervals))
    }

    @Test
    fun bingeAdvanceStartsTheNextEpisodeWithoutEnd() {
        val timeline = FilmHookTimeline()
        assertEquals(listOf(FilmHookEvent.START), timeline.onPhase("show:1:1", FilmHookPhase.Playing))
        assertEquals(emptyList(), timeline.onPhase("show:1:2", FilmHookPhase.Loading))
        assertEquals(listOf(FilmHookEvent.START), timeline.onPhase("show:1:2", FilmHookPhase.Playing))
        assertEquals(listOf(FilmHookEvent.END), timeline.onPhase("show:1:2", FilmHookPhase.Gone))
    }

    @Test
    fun goneWithoutStartSendsNothing() {
        val timeline = FilmHookTimeline()
        assertEquals(emptyList(), timeline.onPhase("tt0133093", FilmHookPhase.Loading))
        assertEquals(emptyList(), timeline.onPhase("tt0133093", FilmHookPhase.Paused))
        assertEquals(emptyList(), timeline.onPhase("tt0133093", FilmHookPhase.Gone))
    }

    @Test
    fun endOnceThenPlayingAgainStartsAgain() {
        val timeline = FilmHookTimeline()
        timeline.onPhase("tt0133093", FilmHookPhase.Playing)
        assertEquals(listOf(FilmHookEvent.END), timeline.onPhase("tt0133093", FilmHookPhase.Ended))
        assertEquals(emptyList(), timeline.onPhase("tt0133093", FilmHookPhase.Gone))
        assertEquals(listOf(FilmHookEvent.START), timeline.onPhase("tt0133093", FilmHookPhase.Playing))
    }
}

class FilmHookAnnounceTest {
    private val sent = mutableListOf<String>()

    // FilmHooks and the repository are global objects: every test starts from the defaults and leaves nothing behind.
    @BeforeTest
    fun reset() {
        FilmHookSettingsRepository.persist = null
        FilmHookSettingsRepository.load("{}")
        FilmHooks.transmit = { sent += it }
        FilmHooks.clock = { 1_000L }
        FilmHooks.nextSeq = null
        FilmHooks.lastFilm = null
    }

    @AfterTest
    fun tidy() {
        FilmHookSettingsRepository.persist = null
        FilmHookSettingsRepository.load("{}")
        FilmHooks.transmit = FilmHookSender::send
        FilmHooks.clock = { kotlin.time.Clock.System.now().toEpochMilliseconds() }
        FilmHooks.nextSeq = null
        FilmHooks.lastFilm = null
    }

    @Test
    fun offSendsNothingAndKeepsTheSeq() {
        assertFalse(FilmHooks.announce(FilmHookEvent.START, FilmHookKind.Film, "tmdb:603", 0L, "The Matrix"))
        assertEquals(emptyList<String>(), sent)
        assertNull(FilmHooks.nextSeq)
    }

    @Test
    fun onSendsConsecutiveSeqsFromTheClock() {
        FilmHookSettingsRepository.setEnabled(true)
        assertTrue(FilmHooks.announce(FilmHookEvent.START, FilmHookKind.Film, "tmdb:603", 0L, "The Matrix"))
        assertFalse(FilmHooks.announce(FilmHookEvent.PAUSE, FilmHookKind.Live, "live", 5_000L, "News"))
        assertTrue(FilmHooks.announce(FilmHookEvent.PAUSE, FilmHookKind.Film, "tmdb:603", 61_900L, "The Matrix"))
        val messages = sent.map { FilmHookMessage.decode(it) }
        assertEquals(
            listOf(
                FilmHookMessage(FilmHookEvent.START, 1_000L, FilmHookKind.Film, "tmdb:603", 0L, "The Matrix"),
                FilmHookMessage(FilmHookEvent.PAUSE, 1_001L, FilmHookKind.Film, "tmdb:603", 61L, "The Matrix"),
            ),
            messages,
        )
        assertEquals(1_002L, FilmHooks.nextSeq)
        assertEquals(FilmHookFilm(FilmHookKind.Film, "tmdb:603", "The Matrix"), FilmHooks.lastFilm)
    }
}
