package com.nuvio.app.features.preroll

import com.nuvio.app.features.discover.AiCooldowns
import com.nuvio.app.features.discover.AiSingleRequest
import com.nuvio.app.features.discover.ChatGptRules
import com.nuvio.app.features.discover.DiscoverAiError
import com.nuvio.app.features.discover.DiscoverAiException
import com.nuvio.app.features.discover.DiscoverAiProvider
import com.nuvio.app.features.discover.DiscoverAiSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:premiere-trivia - who asks the plan, how often, and what is kept. No account and no network: the plan is [plan], the clock is the test's. */
@OptIn(ExperimentalCoroutinesApi::class)
class PremiereTriviaMakerTest {
    private val film = TriviaSource("Jurassic Park", "1993", null, listOf("Steven Spielberg"), listOf("Sam Neill"), listOf("Adventure"), emptyList(), null, null, emptyList(), null, null, null)
    private val other = film.copy(title = "The Fugitive")
    private fun item(i: Int) = """{"kind":"reveal","question":"Question $i?","answer":"Answer $i."}"""
    private fun fact(i: Int) = """{"kind":"fact","heading":"Heading $i","body":"Fact $i is here."}"""
    private val good = """{"version":2,"items":[${(1..4).joinToString(",") { fact(it) + "," + item(it) }}]}"""
    private val signedIn = DiscoverAiSettings(
        provider = DiscoverAiProvider.ChatGpt, chatGptAccount = "nick@example.com", consentGiven = true, triviaEnabled = true, apiKey = "a-key-for-another-service",
    )

    private inner class House(val test: TestScope, var disk: String? = null) {
        var asker = PremiereAsker(signedIn, profile = 1, language = "en")
        val cooldowns = AiCooldowns { test.currentTime }
        var noted: DiscoverAiError? = null
        var sent = 0
        val asked = mutableListOf<DiscoverAiSettings>()

        /** What the client does around a request: a rest after "too many", then the last look before it goes. */
        var plan: suspend () -> Result<String> = { Result.success(good) }
        var beforeSending: suspend () -> Unit = {}
        val maker = maker()

        fun maker() = PremiereTriviaMaker(
            scope = test.backgroundScope,
            store = PremiereTriviaStore({ disk }, { disk = it }),
            asker = { asker },
            restSeconds = { cooldowns.leftSeconds("plan") },
            ask = { settings, _, single ->
                asked += settings
                beforeSending()
                (if (single.claim()) { sent++; plan() } else Result.failure(DiscoverAiException(DiscoverAiError.NotConfigured))).onFailure {
                    if ((it as? DiscoverAiException)?.error == DiscoverAiError.PlanLimit) cooldowns.start("plan", ChatGptRules.LIMIT_WAIT_SECONDS)
                }
            },
            signIns = { if (it == asker.profile) asker.signIns else 0 },
            note = { noted = it },
            nowMs = { test.currentTime },
        )
    }

    private fun fails(error: DiscoverAiError): suspend () -> Result<String> = { Result.failure(DiscoverAiException(error)) }
    private fun Result<*>.error() = (exceptionOrNull() as? DiscoverAiException)?.error

    @Test
    fun twoAtOnceAreOneRequestAndAReplayIsNone() = runTest {
        val house = House(this)
        house.plan = { delay(5_000); Result.success(good) }
        val both = listOf("a", "b", "a").map { launch -> async { house.maker.packFor(launch, "tt1", film) } }
        both.forEach { assertTrue(it.await().isSuccess) }
        assertEquals(1, house.sent)
        assertEquals(PremiereCounts(sent = 1, joined = 2), house.maker.counts)
        repeat(5) { assertTrue(house.maker.packFor("replay$it", "tt1", film).isSuccess) }
        assertEquals(PremiereCounts(sent = 1, fromCache = 5, joined = 2), house.maker.counts)
        // After a new start of Nuvio, and with nobody signed in or online, it is still there.
        house.asker = house.asker.copy(settings = signedIn.copy(chatGptAccount = null))
        assertTrue(house.maker().packFor("later", "tt1", film).isSuccess)
        assertNotNull(house.maker().peek("tt1"))
        assertEquals(1, house.sent)
        assertFalse("nick@example.com" in house.disk!! || "a-key" in house.disk!!)
    }

    @Test
    fun severalEveningsComeFromOnePackAndNeverAskForMore() = runTest {
        val house = House(this)
        val evenings = (1..6).map { evening ->
            val pack = house.maker.packFor("e$evening", "tt1", film).getOrThrow()
            val showing = assertNotNull(house.maker.choose("tt1", pack))
            val ids = showing.pack.slides.map(PremiereTriviaRules::id) + showing.pack.questions.map(PremiereTriviaRules::id)
            delay(1_000)
            ids.forEach { house.maker.shown(showing, it) }
            ids.toSet()
        }
        assertEquals(4, evenings[0].size)
        assertTrue(evenings[0].intersect(evenings[1]).isEmpty())
        assertEquals(evenings[0], evenings[2])
        assertEquals(1, house.sent)
    }

    @Test
    fun nothingIsAskedWhenItIsOffOrAnotherServiceIsChosen() = runTest {
        val house = House(this)
        for (settings in listOf(
            signedIn.copy(triviaEnabled = false), signedIn.copy(chatGptAccount = null), signedIn.copy(consentGiven = false),
            signedIn.copy(provider = DiscoverAiProvider.Groq), signedIn.copy(provider = DiscoverAiProvider.OpenAiCompat),
        )) {
            house.asker = house.asker.copy(settings = settings)
            assertTrue(house.maker.packFor("x", "tt1", film).isFailure)
        }
        assertEquals(0, house.asked.size)
    }

    @Test
    fun anotherChoiceBeforeItIsSentStopsItAndNoKeyIsEverUsed() = runTest {
        val changes = listOf<(PremiereAsker) -> PremiereAsker>(
            { it.copy(settings = it.settings.copy(provider = DiscoverAiProvider.OpenAiCompat)) },
            { it.copy(settings = it.settings.copy(triviaEnabled = false)) },
            { it.copy(settings = it.settings.copy(chatGptAccount = "somebody@example.com")) },
            { it.copy(profile = 2, changes = 1) },
            { it.copy(changes = 2) }, // Away and back again: the token may be the other one's.
        )
        for (change in changes) {
            val house = House(this)
            house.beforeSending = { house.asker = change(house.asker) }
            assertEquals(DiscoverAiError.NotConfigured, house.maker.packFor("x", "tt1", film).error())
            assertEquals(0, house.sent)
            assertTrue(house.asked.all { it.provider == DiscoverAiProvider.ChatGpt })
            assertNull(house.disk)
        }
    }

    @Test
    fun aLateAnswerIsKeptForTheProfileThatAskedAndNotAfterASignOut() = runTest {
        val house = House(this)
        house.plan = { house.asker = house.asker.copy(profile = 2, changes = 1); Result.success(good) }
        assertTrue(house.maker.packFor("x", "tt1", film).isSuccess)
        assertNull(house.maker.peek("tt1"))
        house.asker = house.asker.copy(profile = 1)
        assertNotNull(house.maker.peek("tt1"))
        assertNull(house.maker.peek("tt2"))
        assertNull(house.maker.peek("tt1", other))

        val left = House(this)
        left.plan = { left.asker = left.asker.copy(signIns = 1, changes = 1); Result.success(good) }
        assertTrue(left.maker.packFor("x", "tt1", film).isFailure)
        assertNull(left.disk)
    }

    @Test
    fun whoeverLeavesBeforeItIsSentCostsNothing() = runTest {
        val house = House(this)
        val turn = CompletableDeferred<Unit>()
        house.beforeSending = { turn.await() }
        val gone = async { house.maker.packFor("x", "tt1", film) }
        runCurrent()
        gone.cancel()
        runCurrent()
        turn.complete(Unit)
        runCurrent()
        assertEquals(0, house.sent)
        // The same film, started again: a request of its own.
        house.beforeSending = {}
        assertTrue(house.maker.packFor("y", "tt1", film).isSuccess)
        assertEquals(1, house.sent)
    }

    @Test
    fun whatWasSentIsKeptAlthoughNobodyWaits() = runTest {
        val house = House(this)
        house.plan = { delay(3_000); Result.success(good) }
        val gone = async { house.maker.packFor("x", "tt1", film) }
        runCurrent()
        gone.cancel()
        delay(4_000)
        assertNotNull(house.maker.peek("tt1", film))
        assertTrue(house.maker.packFor("y", "tt1", film).isSuccess)
        assertEquals(1, house.sent)
    }

    @Test
    fun aFailureIsNeverTriedAgainInTheSameStart() = runTest {
        for (plan in listOf<suspend () -> Result<String>>(
            { Result.success("{\"version\":2,\"items\":[{\"kind\":") }, fails(DiscoverAiError.Timeout), fails(DiscoverAiError.Truncated),
            fails(DiscoverAiError.Refused("no")), fails(DiscoverAiError.Http(503, "busy")), fails(DiscoverAiError.Transport("UnknownHost", "")),
            fails(DiscoverAiError.SignInAgain), fails(DiscoverAiError.PlanNotAllowed("")),
        )) {
            val house = House(this)
            house.plan = plan
            repeat(4) { assertTrue(house.maker.packFor("x", "tt1", film).isFailure) }
            assertEquals(1, house.sent)
            assertNull(house.disk)
        }
    }

    @Test
    fun aFullPlanIsLeftAloneUntilTheRestIsOver() = runTest {
        val house = House(this)
        house.plan = fails(DiscoverAiError.PlanLimit)
        house.maker.packFor("a", "tt1", film)
        assertEquals(DiscoverAiError.PlanLimit, house.noted)
        house.plan = { Result.success(good) }
        delay(ChatGptRules.LIMIT_WAIT_SECONDS * 1000L - 1_000)
        assertEquals(DiscoverAiError.PlanLimit, house.maker.packFor("b", "tt1", film).error())
        assertEquals(1, house.sent)
        delay(1_000)
        assertTrue(house.maker.packFor("b", "tt1", film).isSuccess)
        assertEquals(2, house.sent)
        assertNull(house.noted)
    }

    @Test
    fun notRightAsksNothingNow() = runTest {
        val house = House(this)
        house.maker.packFor("a", "tt1", film)
        house.maker.discard("tt1", film)
        assertNull(house.maker.peek("tt1", film))
        assertTrue(house.maker.packFor("a", "tt1", film).isFailure)
        assertEquals(1, house.sent)
        assertTrue(house.maker.packFor("b", "tt1", film).isSuccess)
        assertEquals(2, house.sent)
    }

    @Test
    fun aBrokenOrNewerFileStartsEmpty() = runTest {
        for (disk in listOf("{", "[]", """{"version":9,"packs":{}}""")) assertTrue(House(this, disk).maker.packFor("a", "tt1", film).isSuccess)
    }

    // ---- Its turn in the pre-show. ----

    private val ai = TriviaPack(listOf(TriviaSlide("AI")))
    private val wiki = TriviaPack(listOf(TriviaSlide("Wikipedia")))
    private val made = TriviaPack(listOf(TriviaSlide("Details")))

    @Test
    fun whatIsThereIsTakenAtOnce() = runTest {
        val never = async<TriviaPack?> { awaitCancellation() }
        assertEquals(ai, premiereTriviaNow(listOf(CompletableDeferred(ai), CompletableDeferred(wiki))) { made })
        assertEquals(wiki, premiereTriviaNow(listOf(never, CompletableDeferred(null), CompletableDeferred(wiki))) { made })
        assertEquals(0L, currentTime)
        never.cancel()
    }

    @Test
    fun allSourcesTogetherAreWaitedForOneSecondAndNotEach() = runTest {
        val slow = async<TriviaPack?> { delay(60_000); ai }
        val slower = async<TriviaPack?> { delay(90_000); wiki }
        assertEquals(made, premiereTriviaNow(listOf(slow, slower)) { made })
        assertEquals(1_000L, currentTime)
        assertNull(premiereTriviaNow(listOf(slow, slower)) { null })
        assertEquals(2_000L, currentTime)
        slow.cancel(); slower.cancel()
        // All failed: there is nothing to wait for.
        assertEquals(made, premiereTriviaNow(listOf(slow, slower, CompletableDeferred(TriviaPack()))) { made })
        assertEquals(2_000L, currentTime)
    }

    @Test
    fun theFirstThatComesWithinTheSecondIsTaken() = runTest {
        val late = async<TriviaPack?> { delay(700); ai }
        val soon = async<TriviaPack?> { delay(300); wiki }
        val none = async<TriviaPack?> { delay(100); null }
        assertEquals(wiki, premiereTriviaNow(listOf(late, soon, none)) { made })
        assertEquals(300L, currentTime)
        late.cancel()
    }

    @Test
    fun aRequestOnThePlanNeverReachesAnotherService() = runTest {
        var looked = false
        val answer = com.nuvio.app.features.discover.DiscoverAiClient.complete(
            signedIn.copy(provider = DiscoverAiProvider.OpenAiCompat), com.nuvio.app.features.discover.DiscoverAiPromptText("s", "u"), single = AiSingleRequest { looked = true; true },
        )
        assertEquals(DiscoverAiError.NotConfigured, answer.error())
        assertFalse(looked)
    }
}
