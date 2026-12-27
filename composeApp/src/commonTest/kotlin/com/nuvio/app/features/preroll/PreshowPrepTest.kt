package com.nuvio.app.features.preroll

import com.nuvio.app.features.trailer.TrailerPlaybackSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class PreshowPrepTest {
    private val order = listOf(PreshowSlot.CinemaIntro, PreshowSlot.Bumper, PreshowSlot.Trivia, PreshowSlot.RatingCard, PreshowSlot.FeaturePresentation)

    private fun prep(slots: Set<PreshowSlot>, find: suspend (PreshowSlot) -> TrailerPlaybackSource?) =
        PreshowPrep("movie", "tt1", "The Last Ferry", order, slots, trailerCount = 0, findClip = { slot, _ -> find(slot) }, findDetails = { null })

    @Test
    fun theClipsAreLookedUpBeforeAnyoneAsksOneAtATimeInTheirOrder() = runBlocking {
        val asked = mutableListOf<PreshowSlot>()
        var open = 0
        var most = 0
        val slots = setOf(PreshowSlot.FeaturePresentation, PreshowSlot.Bumper, PreshowSlot.CinemaIntro)
        val prep = prep(slots) { slot ->
            open++; most = maxOf(most, open); asked += slot
            delay(30)
            open--
            TrailerPlaybackSource(videoUrl = slot.key)
        }
        prep.begin()
        prep.begin()
        withTimeout(5_000) {
            // The last one is there although nobody waited for those before it.
            assertEquals("feature_presentation", prep.clip(PreshowSlot.FeaturePresentation)?.videoUrl)
            assertEquals("cinema_intro", prep.clip(PreshowSlot.CinemaIntro)?.videoUrl)
        }
        assertEquals(listOf(PreshowSlot.CinemaIntro, PreshowSlot.Bumper, PreshowSlot.FeaturePresentation), asked)
        assertEquals(1, most)
        prep.cancel()
    }

    @Test
    fun aClipThatFailsOrIsOffNeverHoldsThePreshow() = runBlocking {
        val prep = prep(setOf(PreshowSlot.CinemaIntro, PreshowSlot.Bumper)) { slot -> if (slot == PreshowSlot.CinemaIntro) error("refused") else TrailerPlaybackSource(videoUrl = "b") }
        withTimeout(5_000) {
            assertNull(prep.clip(PreshowSlot.CinemaIntro))
            assertNotNull(prep.clip(PreshowSlot.Bumper))
            assertNull(prep.clip(PreshowSlot.FeaturePresentation))
            assertNull(prep.details.await())
            assertEquals(emptyList(), prep.trailers.await())
        }
        prep.cancel()
    }

    @Test
    fun aPremieresTriviaIsAskedForOnceHoweverOftenItIsWaitedFor() = runBlocking {
        var asked = 0
        val prep = PreshowPrep(
            "movie", "tt1", "The Last Ferry", order, emptySet(), trailerCount = 0, findClip = { _, _ -> null }, findDetails = { null },
            findPremiere = { asked++; delay(20); Result.success(TriviaPack(listOf(TriviaSlide("A fact.")))) },
        )
        assertEquals(0, asked) // Made with the page of the player, which may turn out to be no Premiere.
        prep.begin()
        prep.begin()
        withTimeout(5_000) {
            assertEquals("A fact.", prep.premiereSources.first().await()?.slides?.single()?.text)
            assertNotNull(prep.pack.await())
        }
        assertEquals(1, asked)
        prep.cancel()
    }
}
