package com.nuvio.app.features.music

import kotlinx.coroutines.async
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MusicRateLimitTest {
    @AfterTest
    fun liftTheRateLimitPause() {
        MusicRateLimit.resetForTests()
    }

    private val farFuture = Long.MAX_VALUE / 2

    @Test
    fun googlesSorryPageAndA429PauseRequests() {
        assertTrue(MusicRateLimit.noteRefusal(403, "<html><title>Sorry...</title>"))
        assertTrue(MusicRateLimit.isBlocked())
        assertTrue(MusicRateLimit.secondsLeft() in 1..45)
        assertTrue(MusicRateLimit.noteRefusal(429, ""))
    }

    @Test
    fun anOrdinaryRefusalIsNotTheRateLimit() {
        assertFalse(MusicRateLimit.noteRefusal(403, "{\"error\":\"forbidden\"}"))
        assertFalse(MusicRateLimit.noteRefusal(500, "Sorry, something broke"))
    }

    @Test
    fun theCooldownEnds() {
        MusicRateLimit.noteRefusal(429, "")
        assertFalse(MusicRateLimit.isBlocked(now = farFuture))
        assertEquals(0, MusicRateLimit.secondsLeft(now = farFuture))
    }

    @Test
    fun aPausedYouTubeOnlyAnswersALookupSomeoneWaitsOn() {
        assertTrue(mayAskYouTube(paused = false, urgent = false))
        assertFalse(mayAskYouTube(paused = true, urgent = false))
        assertTrue(mayAskYouTube(paused = true, urgent = true))
    }

    @Test
    fun aPausedLookupTriesOnlyTheFirstPlayerClient() {
        assertEquals(6, playerClientsToTry(paused = false, total = 6))
        assertEquals(1, playerClientsToTry(paused = true, total = 6))
        assertEquals(0, playerClientsToTry(paused = true, total = 0))
    }

    @Test
    fun aRefusedSearchDoesNotStopPages() {
        MusicRateLimit.noteRefusal(403, "Sorry...", YouTubeAsk.of("search"))
        assertTrue(MusicRateLimit.isBlocked(YouTubeAsk.Search))
        assertFalse(MusicRateLimit.isBlocked(YouTubeAsk.of("browse")))
        assertFalse(MusicRateLimit.isBlocked())
    }

    @Test
    fun refusedAgainThePauseIsLongerAndAnAnswerStartsAfresh() {
        val t = 1_000_000L
        fun left(now: Long) = MusicRateLimit.secondsLeft(YouTubeAsk.Search, now)
        MusicRateLimit.noteRefusal(403, "Sorry", YouTubeAsk.Search, t)
        assertEquals(45, left(t))
        // One that was already under way changes nothing.
        MusicRateLimit.noteRefusal(403, "Sorry", YouTubeAsk.Search, t + 5_000)
        assertEquals(40, left(t + 5_000))
        MusicRateLimit.noteRefusal(403, "Sorry", YouTubeAsk.Search, t + 50_000)
        assertEquals(90, left(t + 50_000))
        MusicRateLimit.noteAnswer(YouTubeAsk.Search, t + 200_000)
        MusicRateLimit.noteRefusal(429, "", YouTubeAsk.Search, t + 201_000)
        assertEquals(45, left(t + 201_000))
        var now = t + 201_000
        repeat(12) { now += 16 * 60_000L; MusicRateLimit.noteRefusal(429, "", YouTubeAsk.Search, now) }
        assertEquals(15 * 60, left(now))
    }

    @Test
    fun aBurstOfSearchesStopsWithTheFirstRefusals() = kotlinx.coroutines.runBlocking {
        val sent = java.util.concurrent.atomic.AtomicInteger()
        (1..12).map {
            async(kotlinx.coroutines.Dispatchers.Default) {
                MusicRequestGate.run(YouTubeAsk.Search) {
                    sent.incrementAndGet()
                    kotlinx.coroutines.delay(100)
                    MusicRateLimit.noteRefusal(403, "Sorry", YouTubeAsk.Search)
                    null as String?
                }
            }
        }.forEach { it.await() }
        assertTrue(sent.get() <= 2, "${sent.get()} went out")
    }
}
