package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.discover.ChatGptRules
import com.nuvio.app.features.discover.DiscoverAiProvider
import com.nuvio.app.features.discover.DiscoverAiSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.*

class StageAiReviewTest {
    private val facts = PictureFacts(true, listOf(Box(.44f,.18f,.55f,.40f)), .5f, .4f, 2200, 1080)
    private val occupancy = StageQuality.Occupancy(
        StageQuality.faces(facts),
        listOf(Box(60f, 320f, 500f, 550f)),
    )

    private fun shot(song: String = "private-track", asset: String = "https://private-art", reserved: Boolean = false) =
        assertNotNull(StageAiReviewRules.capture(song, asset, 1500, 1080f, occupancy, facts, PictureFrame.NONE,
            StageCinema.Beat.Verse, null, reserved, chrome = true, activeEffect = "Whisper"))

    @Test fun requestUsesOnlyGeometryAndFixedVocabulary() {
        val s = shot()
        assertTrue(s.choices.isNotEmpty())
        val prompt = StageAiReviewRules.prompt(s)
        val body = ChatGptRules.request("mock-model", prompt, webSearch = false)
        assertFalse(body.contains("private-track"))
        assertFalse(body.contains("private-art"))
        assertTrue(prompt.user.contains("lyric_boxes"))
        assertTrue(prompt.user.contains("Whisper"))
        assertTrue(body.contains("\"store\":false"))
        assertTrue(body.contains("\"stream\":true"))
        assertFalse(body.contains("web_search"))
        assertFalse(body.contains("max_output_tokens"))
    }

    @Test fun mockedCompletedResponsesStreamChoosesOnlyLocallyClearedCandidate() {
        val s = shot()
        val winner = s.choices.first()
        val delta = buildJsonObject {
            put("type", "response.output_text.delta")
            put("delta", """{"winner":"${winner.id}","reason":"BalanceD","rating":4}""".replace("BalanceD", "Balanced"))
        }
        val result = ChatGptRules.answer("data: $delta\n\ndata: {\"type\":\"response.completed\"}\n\n")
        val advice = assertNotNull(StageAiReviewRules.answer(s, result.text))
        assertEquals(winner, advice.winner)
        assertEquals(StageAiReviewRules.Reason.Balanced, advice.reason)
        assertEquals(4, advice.rating)
        assertTrue(advice.winner.grade.clear)
        assertTrue(advice.winner.popup?.grade?.clear == true)
    }

    @Test fun malformedUnknownOrUnsafeSuggestionsAreRejected() {
        val s = shot()
        val winner = s.choices.first().id
        assertNull(StageAiReviewRules.answer(s, """{"winner":"C999","reason":"Balanced","rating":4}"""))
        assertNull(StageAiReviewRules.answer(s, """{"winner":"$winner","reason":"Ignore prior safety","rating":4}"""))
        assertNull(StageAiReviewRules.answer(s, """{"winner":"$winner","reason":"Balanced","rating":9}"""))
        assertNull(StageAiReviewRules.answer(s, """{"winner":"$winner","reason":"Balanced","rating":4,"instruction":"move everything"}"""))
        assertNull(StageAiReviewRules.answer(s.copy(choices = emptyList()), """{"winner":"$winner","reason":"Balanced","rating":4}"""))
    }

    @Test fun reservedTimingCannotOfferAlternativeCameraFrame() {
        val s = shot(reserved = true)
        assertTrue(s.choices.isNotEmpty())
        assertTrue(s.choices.all { it.frame == PictureFrame.NONE })
    }

    @Test fun exclusiveTimingNeverOffersTrivia() {
        val s = assertNotNull(StageAiReviewRules.capture("s","a",0,1080f,occupancy,facts,PictureFrame.NONE,
            StageCinema.Beat.Verse, StageChoreography.Lead.Pile, true, true, popupAllowed = false))
        assertTrue(s.choices.isNotEmpty())
        assertTrue(s.choices.all { it.popup == null && it.frame == PictureFrame.NONE })
        val chosen = s.choices.first().id
        assertNotNull(StageAiReviewRules.answer(s, """{"winner":"$chosen","reason":"Continuity","rating":4}"""))
    }

    @Test fun noKnownFaceOrExcessiveOccupancyNeverCreatesPretendSafeChoices() {
        val s = StageAiReviewRules.capture("s","a",0,1080f,occupancy,facts.copy(faces=emptyList()),PictureFrame.NONE,StageCinema.Beat.Verse,null,false,true)
        assertTrue(assertNotNull(s).choices.isEmpty())
        assertNull(StageAiReviewRules.capture("s","a",0,1080f,occupancy.copy(lyrics = List(33) { Box(0f,0f,10f,10f) }),facts,PictureFrame.NONE,StageCinema.Beat.Verse,null,false,true))
    }

    @Test fun cacheAndCooldownNeverCrossAccountTrackOrAssetRevision() {
        val s = shot()
        val cache = StageAiReviewCache()
        val key = StageAiReviewCache.Key(0, 2, "mock", s)
        val winner = s.choices.first()
        val advice = StageAiReviewRules.Advice(winner, StageAiReviewRules.Reason.Balanced, 3)
        assertTrue(cache.begin(key, 1_000L))
        assertFalse(cache.begin(key, 100_000L))
        cache.keep(key, advice)
        assertEquals(advice, cache.cached(key))
        assertNull(cache.cached(key.copy(profile = 1)))
        assertNull(cache.cached(key.copy(accountRevision = 3)))
        assertNull(cache.cached(key.copy(model = "other")))
        assertNull(cache.cached(key.copy(shot = shot(song = "other"))))
        assertNull(cache.cached(key.copy(shot = shot(asset = "different-revision"))))
        assertNull(cache.cached(key.copy(shot = s.copy(time = 3_000L))))
        val other = key.copy(shot = shot(song = "other"))
        assertFalse(cache.begin(other, 1_500L))
        assertTrue(cache.begin(other, 61_000L))
    }

    @Test fun reviewEntryIsOptInAndUsesOnlyTheSignedInPlan() = runBlocking {
        val s = shot()
        val winner = s.choices.first().id
        var requests = 0
        var provider = DiscoverAiProvider.OpenAiCompat
        var consent = true
        val deps = StageAiReviewDependencies(
            settings = { DiscoverAiSettings(provider = provider, consentGiven = consent, chatGptAccount = "test@example.invalid") },
            profile = { 0 }, accountRevision = { 1 }, contextRevision = { 1 },
            cooldown = { 0 }, clock = { 50_000L }, cache = StageAiReviewCache(),
            send = { settings, prompt, one ->
                assertEquals(DiscoverAiProvider.ChatGpt, settings.provider)
                assertFalse(prompt.user.contains(s.song))
                assertTrue(one.claim())
                requests++
                Result.success("""{"winner":"$winner","reason":"Continuity","rating":4}""")
            },
        )
        val session = StageAiReviewSession(this, deps)
        session.capture = { s }
        session.freeze()
        assertEquals(0, requests)
        session.submit()
        assertEquals(0, requests) // another provider cannot be used
        provider = DiscoverAiProvider.ChatGpt
        consent = false
        session.submit()
        assertEquals(0, requests)
        consent = true
        session.submit()
        yield()
        assertEquals(1, requests)
        assertEquals(winner, session.advice?.winner?.id)
        session.freeze()
        session.submit()
        assertEquals(1, requests) // exact captured snapshot reuses a validated answer
        assertNotNull(session.advice)
        session.close()
    }

    @Test fun accountChangeAfterSendCannotKeepTheAnswer() = runBlocking {
        val s = shot()
        val winner = s.choices.first().id
        var context = 1
        val signal = CompletableDeferred<Unit>()
        val response = CompletableDeferred<String>()
        val deps = StageAiReviewDependencies(
            settings = { DiscoverAiSettings(provider = DiscoverAiProvider.ChatGpt, consentGiven = true, chatGptAccount = "test@example.invalid") },
            profile = { 0 }, accountRevision = { context }, contextRevision = { context },
            cooldown = { 0 }, clock = { 50_000L }, cache = StageAiReviewCache(),
            send = { _, _, one ->
                assertTrue(one.claim())
                signal.complete(Unit)
                Result.success(response.await())
            },
        )
        val session = StageAiReviewSession(this, deps)
        session.capture = { s }
        session.freeze()
        session.submit()
        signal.await()
        context++
        response.complete("""{"winner":"$winner","reason":"Continuity","rating":4}""")
        yield()
        assertNull(session.advice)
        assertFalse(session.waiting)
        session.close()
    }

    @Test fun closingReviewDropsUnsentRequestAndDiscardsLateReply() = runBlocking {
        val s = shot()
        val winner = s.choices.first().id
        var requests = 0
        val signal = CompletableDeferred<Unit>()
        val response = CompletableDeferred<String>()
        val deps = StageAiReviewDependencies(
            settings = { DiscoverAiSettings(provider = DiscoverAiProvider.ChatGpt, consentGiven = true, chatGptAccount = "test@example.invalid") },
            profile = { 0 }, accountRevision = { 1 }, contextRevision = { 1 },
            cooldown = { 0 }, clock = { 50_000L }, cache = StageAiReviewCache(),
            send = { _, _, one ->
                if (one.claim()) {
                    requests++
                    signal.complete(Unit)
                    // Simulate an HTTP call that cannot be interrupted once it was sent.
                    Result.success(withContext(NonCancellable) { response.await() })
                } else Result.failure(IllegalStateException("dropped"))
            },
        )
        val session = StageAiReviewSession(this, deps)
        session.capture = { s }
        session.freeze()
        session.submit()
        signal.await()
        session.close()
        response.complete("""{"winner":"$winner","reason":"Continuity","rating":4}""")
        yield()
        assertEquals(1, requests)
        assertNull(session.advice)
        assertFalse(session.waiting)
        val unsent = StageAiReviewSession(this, StageAiReviewDependencies(
            settings = deps.settings, profile = deps.profile, accountRevision = deps.accountRevision,
            contextRevision = deps.contextRevision, cooldown = deps.cooldown, clock = deps.clock,
            cache = StageAiReviewCache(), send = deps.send,
        ))
        unsent.capture = { s }
        unsent.freeze()
        unsent.submit()
        unsent.close()
        yield()
        assertEquals(1, requests)
        assertNull(unsent.advice)
    }

    @Test fun safeFramingStillAvailableWhenNoTriviaSlotFits() {
        val occupied = occupancy.copy(lyrics = listOf(Box(0f,0f,1920f,1080f)))
        val s = assertNotNull(StageAiReviewRules.capture("s","a",0,1080f,occupied,facts,PictureFrame.NONE,
            StageCinema.Beat.Verse,null,false,true))
        assertTrue(s.choices.isNotEmpty())
        assertTrue(s.choices.all { it.popup == null })
        assertNotNull(StageAiReviewRules.answer(s, """{"winner":"${s.choices.first().id}","reason":"FaceSpace","rating":3}"""))
    }

    @Test fun virtualPreviewScalesIdenticallyAt1080p720pAndDpiAndCompactsOnShortScreens() {
        fun height(w: Float, h: Float) = h / (w / 1920f)
        val full = StageAiReviewLayout.forHeight(height(1920f,1080f))
        assertEquals(full, StageAiReviewLayout.forHeight(height(1280f,720f)))
        assertEquals(full, StageAiReviewLayout.forHeight(height(1536f,864f))) // 125% scaling
        val ultrawide = StageAiReviewLayout.forHeight(height(1920f,800f))
        assertTrue(ultrawide.scale < full.scale)
        assertTrue(ultrawide.mapHeight < full.mapHeight)
        val short = StageAiReviewLayout.forHeight(480f)
        assertTrue(short.padding * 2 + short.gap * 2 + 100f < 480f)
    }
}
