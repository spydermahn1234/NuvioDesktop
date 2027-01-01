package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.discover.DiscoverAiProvider
import com.nuvio.app.features.discover.DiscoverAiSettings
import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlin.test.*

class StageCoachTest {
    private val verse = StageCinema.Beat.Verse
    private val chorus = StageCinema.Beat.Chorus
    private val top = StageQuality.Anchor.TopRight
    private val low = StageQuality.Anchor.BottomLeft
    private val owner = StageCoachOwner("account", "profile")
    private val other = StageCoachOwner("account", "other-profile")

    private class MemoryStore : StageCoachStore {
        val contents = mutableMapOf<StageCoachOwner, String>()
        override fun load(owner: StageCoachOwner) = contents[owner]
        var writable = true
        override fun save(owner: StageCoachOwner, value: String): Boolean {
            if (!writable) return false
            contents[owner] = value
            return true
        }
    }

    @Test fun lessonsRoundTripStayBoundedAndIdenticalApprovalsDoNotIncreaseWeight() {
        val original = StageCoachRules.History()
        val lesson = StageCoachRules.Lesson(verse, low, StageCoachRules.FrameHint.Left)
        val learned = original.teach(lesson)
        assertEquals(learned, learned.teach(lesson))
        assertEquals(learned, StageCoachRules.decode(StageCoachRules.encode(learned)))
        assertEquals(original, learned.undo())
        assertEquals(0, StageCoachRules.decode("bad data").count)
        assertEquals(0, StageCoachRules.decode("v1|Verse,Unknown,Hold").count)
        var bounded = learned
        repeat(100) { i ->
            bounded = bounded.teach(StageCoachRules.Lesson(verse, if (i % 2 == 0) top else low, null))
        }
        assertEquals(StageCoachRules.LIMIT, bounded.count)
        assertEquals(bounded, StageCoachRules.decode(StageCoachRules.encode(bounded)))
    }

    @Test fun persistentPerOwnerHistoryAndAlreadyStartedTrackNeverChange() {
        val store = MemoryStore()
        val repository = StageCoachRepository(store)
        val first = repository.forTrack(owner, 42, "track")
        val learned = assertNotNull(repository.change(owner, { true }) {
            it.teach(StageCoachRules.Lesson(verse, low, StageCoachRules.FrameHint.Wider))
        })
        assertEquals(0, first.count)
        assertEquals(first, repository.forTrack(owner, 42, "track")) // reopening Stage on same song
        assertEquals(learned, repository.forTrack(owner, 43, "track"))
        assertEquals(0, repository.forTrack(other, 43, "track").count)
        assertEquals(0, repository.load(owner.copy(account = "other-account")).count)
        assertEquals(learned, StageCoachRepository(store).load(owner)) // application restart
        assertNull(repository.change(owner, { false }) { StageCoachRules.History() })
        assertEquals(learned, repository.load(owner))
        assertEquals(0, assertNotNull(repository.change(owner, { true }) { it.undo() }).count)
        assertEquals(learned, repository.forTrack(owner, 43, "track")) // undo not applied mid-song
        assertEquals(0, repository.forTrack(owner, 44, "track").count)
        store.writable = false
        assertNull(repository.change(owner, { true }) { it.teach(StageCoachRules.Lesson(verse, top, null)) })
        assertEquals(0, repository.load(owner).count)
    }

    @Test fun localDeletedProfileDoesNotCarryLessonsIntoReusedIndex() {
        val store = MemoryStore()
        val repository = StageCoachRepository(store)
        val guest = StageCoachOwner("guest", "local-2")
        repository.change(guest, { true }) { it.teach(StageCoachRules.Lesson(verse, low, null)) }
        assertEquals(1, repository.forTrack(guest, 3, "t").count)
        repository.removeAnonymousProfile("guest", 2)
        assertEquals(0, repository.load(guest).count)
        assertEquals(0, repository.forTrack(guest, 3, "t").count)
    }

    @Test fun learnedTriviaAnchorIsActuallyUsedButOnlyAtEqualSafetyAndWidth() {
        val occupied = StageQuality.Occupancy(faces = listOf(Box(850f, 380f, 1070f, 620f)))
        val baseline = StageQuality.placement(occupied, 1)
        assertEquals(top, baseline.anchor)
        val coached = StageQuality.placement(occupied, 1, coachedAnchor = low)
        assertEquals(low, coached.anchor)
        assertTrue(coached.grade.clear)
        assertEquals(baseline.width, coached.width)
        // Never relocate a held, still-clear bubble to follow a new preference.
        assertEquals(baseline, StageQuality.revise(baseline, occupied, 1, 1080f, false, low))
        val blocked = StageQuality.Occupancy(faces = listOf(Box(0f, 500f, 900f, 1080f)))
        val actual = StageQuality.placement(blocked, 1, coachedAnchor = low)
        assertNotEquals(low, actual.anchor)
        assertTrue(actual.grade.clear)
        val unknown = StageQuality.Occupancy()
        assertEquals(StageQuality.placement(unknown, 1), StageQuality.placement(unknown, 1, coachedAnchor = low))
        val full = occupied.copy(lyrics = listOf(Box(0f, 0f, 1920f, 1080f)))
        assertEquals(StageQuality.placement(full, 1), StageQuality.placement(full, 1, coachedAnchor = low))
    }

    private fun shot(beat: StageCinema.Beat = verse, reserved: Boolean = false): StageAiReviewRules.Shot {
        val fact = PictureFacts(true, listOf(Box(.44f,.18f,.55f,.40f)), .5f, .4f, 2200, 1080)
        return assertNotNull(StageAiReviewRules.capture("local track", "local photo", 1500, 1080f,
            StageQuality.Occupancy(StageQuality.faces(fact), listOf(Box(60f, 320f, 500f, 550f))),
            fact, PictureFrame.NONE, beat, null, reserved, chrome = true))
    }

    @Test fun localReviewUsesOnlyAnActuallyOfferedChoiceInTheApprovedSection() {
        val s = shot()
        val selected = s.choices.first { it.popup != null }
        val answer = StageAiReviewRules.Advice(selected, StageAiReviewRules.Reason.Balanced, 4)
        val lesson = assertNotNull(StageCoachRules.lesson(s, answer))
        val learned = StageCoachRules.History().teach(lesson)
        assertEquals(selected.popup?.anchor, StageCoachRules.suggest(learned, s)?.popup?.anchor)
        assertNull(StageCoachRules.suggest(learned, s.copy(beat = chorus)))
        assertNull(StageCoachRules.lesson(s, answer.copy(winner = selected.copy(id = "invented"))))
        val locked = shot(reserved = true)
        val verified = StageAiReviewRules.Advice(locked.choices.first(), StageAiReviewRules.Reason.Continuity, 4)
        assertNull(StageCoachRules.lesson(locked, verified)?.frame)
    }

    @Test fun actualReviewSessionRequiresSecondApprovalThenUndoAndResetNoAi() = runBlocking {
        val s = shot()
        val selected = s.choices.first { it.popup != null }
        val repository = StageCoachRepository(MemoryStore())
        var requests = 0
        var context = 1
        var currentOwner = owner
        val deps = StageAiReviewDependencies(
            settings = { DiscoverAiSettings(provider = DiscoverAiProvider.ChatGpt, consentGiven = true, chatGptAccount = "mock@example.invalid") },
            profile = { 1 }, accountRevision = { 1 }, contextRevision = { context },
            cooldown = { 0 }, clock = { 100_000L }, cache = StageAiReviewCache(),
            coachOwner = { currentOwner }, coachStore = repository,
            send = { _, prompt, one ->
                assertTrue(one.claim())
                assertFalse(prompt.user.contains("local track"))
                requests++
                Result.success("""{"winner":"${selected.id}","reason":"Balanced","rating":4}""")
            },
        )
        val session = StageAiReviewSession(this, deps)
        session.loadCoaching()
        session.capture = { s }
        session.freeze()
        assertEquals(0, requests)
        session.primary() // send, not teach
        yield()
        assertEquals(1, requests)
        assertNotNull(session.advice)
        assertEquals(0, repository.load(owner).count)
        session.primary() // explicit teach, no additional network request
        withTimeout(3_000L) { while (session.coachBusy) delay(5) }
        assertEquals(1, requests)
        assertEquals(1, repository.load(owner).count)
        assertTrue(session.coachApplied)
        session.primary()
        assertEquals(1, repository.load(owner).count)
        session.undoCoaching()
        withTimeout(3_000L) { while (session.coachBusy) delay(5) }
        assertEquals(0, repository.load(owner).count)
        // Review was valid before account/owner change; it may no longer teach.
        context++
        currentOwner = other
        assertNull(session.lesson())
        session.learn()
        assertEquals(0, repository.load(other).count)
        assertEquals(1, requests)
        currentOwner = owner
        repository.change(owner, { true }) { it.teach(StageCoachRules.Lesson(verse, low, null)) }
        session.resetCoaching()
        withTimeout(3_000L) { while (session.coachBusy) delay(5) }
        assertEquals(0, repository.load(owner).count)
        assertEquals(1, requests)
        session.close()
    }

    @Test fun accountOrContextChangeCannotTeachAPreviouslyCachedReview() = runBlocking {
        val s = shot()
        val repository = StageCoachRepository(MemoryStore())
        var context = 1
        val deps = StageAiReviewDependencies(
            settings = { DiscoverAiSettings(provider = DiscoverAiProvider.ChatGpt, consentGiven = true, chatGptAccount = "mock@example.invalid") },
            profile = { 1 }, accountRevision = { context }, contextRevision = { context },
            cooldown = { 0 }, clock = { 100_000L }, cache = StageAiReviewCache(),
            coachOwner = { owner }, coachStore = repository,
            send = { _,_,one ->
                assertTrue(one.claim())
                Result.success("""{"winner":"${s.choices.first().id}","reason":"Balanced","rating":4}""")
            },
        )
        val session = StageAiReviewSession(this, deps)
        session.capture = { s }
        session.freeze()
        session.submit()
        yield()
        assertNotNull(session.advice)
        assertNotNull(session.lesson())
        context++
        session.primary()
        assertEquals(0, repository.load(owner).count)
        assertNull(session.lesson())
        session.close()
    }
}
