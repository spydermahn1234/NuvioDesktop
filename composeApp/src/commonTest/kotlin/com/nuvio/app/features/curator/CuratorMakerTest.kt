// FORK (Spyder): fork:curator, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.curator

import com.nuvio.app.features.curator.CuratorFixtures.answer
import com.nuvio.app.features.curator.CuratorFixtures.works
import com.nuvio.app.features.discover.DiscoverAiError
import com.nuvio.app.features.discover.DiscoverAiException
import com.nuvio.app.features.discover.DiscoverAiProvider
import com.nuvio.app.features.discover.DiscoverAiSettings
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class CuratorMakerTest {
    private val four = CuratorDraft("heists", listOf(CuratorKind.Film), 4)
    private val keys = listOf("c1", "c2", "c3", "c4")

    /** A plan that counts what really goes out. */
    private inner class Bench(val scope: TestScope, val disk: FakeDisk = FakeDisk()) {
        var settings = DiscoverAiSettings(provider = DiscoverAiProvider.ChatGpt, chatGptAccount = "somebody", consentGiven = true)
        var profile = 1
        var signIns = 0
        var day: LocalDate = LocalDate.of(2027, 1, 6)
        var pool = works(8)
        var searches = 0
        var requests = 0
        var rest = 0
        var offline = false
        var reply: Result<String> = Result.success(answer(keys))
        var finding: CompletableDeferred<Unit>? = null
        var answering: CompletableDeferred<Unit>? = null
        var clock = 1_800_000_000_000L
        val archive = CuratorArchive(disk).also { it.open(1) }
        val maker = CuratorMaker(
            scope = scope, archive = archive, asker = { CuratorAsker(settings, profile, "en", signIns = signIns) },
            find = { _, _, _ -> searches++; finding?.await(); pool },
            ask = { _, _, single ->
                if (!single.claim()) Result.failure(DiscoverAiException(DiscoverAiError.NotConfigured)) else {
                    requests++
                    // A second claim is never given.
                    check(!single.claim())
                    answering?.await()
                    reply
                }
            },
            restSeconds = { rest }, offline = { offline }, signIns = { signIns }, note = {}, nowMs = { clock++ }, today = { day },
        )
        val issues get() = archive.state.value.issues.filter { it.source != CuratorSource.Bundled }
        fun failed(why: CuratorWhy) = assertEquals(why, assertIs<CuratorWork.Failed>(maker.work.value).why)
    }

    private fun bench(test: Bench.() -> Unit) = runTest { Bench(this).test() }
    private fun Bench.settle() = scope.advanceUntilIdle()

    @Test
    fun oneConfirmationIsOneRequestAndAnIssue() = bench {
        maker.create(four)
        settle()
        val done = assertIs<CuratorWork.Done>(maker.work.value)
        assertEquals(1, requests)
        assertEquals(3, issues.single().number)
        assertEquals(done.issue, archive.state.value.issues.first().id, "the newest is the front page")
        assertTrue(issues.single().text.picks.all { issues.single().ref(it.key)!!.matched })
        // It is there after a restart too, and the same wish opens it.
        val again = CuratorArchive(disk).also { it.open(1) }
        assertEquals(done.issue, again.state.value.issues.first().id)
        repeat(10) { maker.create(four.copy(subject = " Heists ")) }
        settle()
        assertEquals(done.issue, assertIs<CuratorWork.Known>(maker.work.value).issue)
        assertEquals(1, requests)
        // Only a new confirmation makes another.
        maker.create(four, again = true)
        settle()
        assertEquals(2, requests)
        assertEquals(2, issues.size)
    }

    @Test
    fun aSecondPressIsTheSameRequest() = bench {
        answering = CompletableDeferred()
        val first = maker.create(four)
        assertEquals(first, maker.create(four))
        settle()
        assertEquals(first, maker.create(four.copy(subject = "something else")))
        assertTrue(assertIs<CuratorWork.Preparing>(maker.work.value).sent)
        answering!!.complete(Unit)
        settle()
        assertEquals(1, requests)
        assertEquals(1, issues.size)
    }

    @Test
    fun tooFewWorksCostNothing() = bench {
        pool = works(3)
        maker.create(four)
        settle()
        failed(CuratorWhy.TooFew)
        assertEquals(0, requests)
        assertTrue(archive.state.value.shelf.attempts.isEmpty())
    }

    @Test
    fun cancelledBeforeItIsSentNothingGoesOut() = bench {
        finding = CompletableDeferred()
        val ticket = maker.create(four)
        settle()
        maker.cancel(ticket)
        finding!!.complete(Unit)
        settle()
        assertEquals(false, assertIs<CuratorWork.Cancelled>(maker.work.value).sent)
        assertEquals(0, requests)
        finding = null
        maker.create(four)
        settle()
        assertIs<CuratorWork.Done>(maker.work.value)
    }

    @Test
    fun cancelledAfterwardsItComesOnTheNewsstand() = bench {
        answering = CompletableDeferred()
        val ticket = maker.create(four)
        settle()
        maker.cancel(ticket)
        assertEquals(true, assertIs<CuratorWork.Cancelled>(maker.work.value).sent)
        // Another one has to wait: the first is still being written.
        maker.create(four.copy(subject = "heist crews"))
        failed(CuratorWhy.Busy)
        answering!!.complete(Unit)
        settle()
        failed(CuratorWhy.Busy)
        assertEquals(1, issues.size)
        assertEquals(1, requests)
    }

    @Test
    fun noFailureIsAskedAgain() = bench {
        val errors = listOf(
            DiscoverAiError.PlanLimit to CuratorWhy.Limit, DiscoverAiError.SignInAgain to CuratorWhy.SignIn, DiscoverAiError.PlanNotAllowed("no") to CuratorWhy.NotAllowed,
            DiscoverAiError.Timeout to CuratorWhy.Timeout, DiscoverAiError.Transport("Unknown", "host") to CuratorWhy.Offline, DiscoverAiError.Http(500, "") to CuratorWhy.Answer,
        )
        archive.change { it.copy(draft = four) }
        errors.forEachIndexed { i, (error, why) ->
            reply = Result.failure(DiscoverAiException(error))
            maker.create(four)
            settle()
            failed(why)
            assertEquals(i + 1, requests)
        }
        reply = Result.success("{\"version\":1")
        maker.create(four)
        settle()
        failed(CuratorWhy.Answer)
        assertEquals(errors.size + 1, requests)
        assertTrue(issues.isEmpty())
        assertEquals(four, archive.state.value.shelf.draft)
        assertEquals(CuratorBundled.FILM.id, archive.state.value.issues.first().id)
    }

    @Test
    fun nothingIsAskedOfAnotherServiceOrWithoutASignIn() = bench {
        settings = settings.copy(provider = DiscoverAiProvider.Groq, apiKey = "key")
        maker.create(four)
        settle()
        failed(CuratorWhy.AnotherService)
        settings = DiscoverAiSettings(provider = DiscoverAiProvider.ChatGpt, consentGiven = true)
        maker.create(four)
        settle()
        failed(CuratorWhy.SignIn)
        settings = settings.copy(chatGptAccount = "somebody")
        rest = 600
        maker.create(four)
        settle()
        failed(CuratorWhy.Limit)
        rest = 0
        offline = true
        maker.create(four)
        settle()
        failed(CuratorWhy.Offline)
        assertEquals(0, requests)
        assertEquals(0, searches)
    }

    @Test
    fun aChangeOfServiceWhileItWaitsStopsIt() = bench {
        finding = CompletableDeferred()
        maker.create(four)
        settle()
        settings = settings.copy(provider = DiscoverAiProvider.Anthropic, apiKey = "key")
        finding!!.complete(Unit)
        settle()
        assertEquals(0, requests)
        assertIs<CuratorWork.Failed>(maker.work.value)
    }

    @Test
    fun aShorterIssueNeedsAYes() = bench {
        reply = Result.success(answer(listOf("c1", "c2", "c3", "nobody")))
        val ticket = maker.create(four)
        settle()
        assertEquals(3, assertIs<CuratorWork.Short>(maker.work.value).picks)
        assertTrue(issues.isEmpty())
        maker.accept(ticket)
        assertIs<CuratorWork.Done>(maker.work.value)
        assertEquals(3, issues.single().text.picks.size)
        assertEquals(1, requests)
        maker.accept(ticket)
        assertEquals(1, issues.size)
        maker.create(four, again = true)
        settle()
        maker.cancel(maker.work.value.ticket)
        assertEquals(CuratorWork.Idle, maker.work.value)
        assertEquals(1, issues.size)
    }

    @Test
    fun aDiskThatIsFullSendsNothingAndLosesNothing() = bench {
        maker.create(four)
        settle()
        disk.broken = true
        maker.create(four.copy(subject = "heist crews"))
        settle()
        failed(CuratorWhy.Disk)
        assertEquals(1, requests)
        assertEquals(1, issues.size)
        disk.broken = false
        // Full only when the answer comes: the last issues stay as they were.
        answering = CompletableDeferred()
        maker.create(four.copy(subject = "heist crews"))
        settle()
        disk.broken = true
        answering!!.complete(Unit)
        settle()
        failed(CuratorWhy.Disk)
        assertEquals(1, issues.size)
    }

    @Test
    fun theWeekHasOneAttempt() = bench {
        maker.visit()
        settle()
        assertEquals(0, requests, "it was never chosen")
        archive.change { it.copy(weekly = true) }
        reply = Result.success(answer(listOf("c1", "c2", "c3", "c4", "c5", "c6")))
        answering = CompletableDeferred()
        // Whatever the week is about, these fit.
        pool = works(8).map { it.copy(found = true) }
        repeat(5) { maker.visit() }
        settle()
        repeat(5) { maker.visit() }
        answering!!.complete(Unit)
        settle()
        assertEquals(1, requests)
        assertEquals(CuratorSource.Weekly, issues.single().source)
        assertEquals(CuratorWork.Idle, maker.work.value, "no page shows a weekly one being made")
        maker.visit()
        settle()
        assertEquals(1, requests)
        // Sunday is the same week, a clock set back is no new one, and weeks that were missed are not made up for.
        for (then in listOf(day.plusDays(4), day.minusWeeks(2))) {
            day = then
            maker.visit()
            settle()
        }
        assertEquals(1, requests)
        day = LocalDate.of(2027, 2, 15)
        repeat(3) { maker.visit(); settle() }
        assertEquals(2, requests)
    }

    @Test
    fun aWeeklyThatFailedOrWasCutOffIsNotTriedAgain() = bench {
        archive.change { it.copy(weekly = true) }
        pool = works(8).map { it.copy(found = true) }
        answering = CompletableDeferred()
        maker.visit()
        settle()
        assertEquals(1, requests)
        // Nuvio is started again while nobody knows what became of the request.
        val after = Bench(scope, disk)
        after.pool = pool
        after.maker.visit()
        after.settle()
        assertEquals(0, after.requests)
        assertTrue(after.issues.isEmpty())
        answering!!.complete(Unit)
        settle()
    }

    @Test
    fun anIssueBelongsToWhoAskedForIt() = bench {
        answering = CompletableDeferred()
        maker.create(four)
        settle()
        profile = 2
        maker.leaveProfile()
        archive.close()
        archive.open(2)
        answering!!.complete(Unit)
        settle()
        assertTrue(issues.isEmpty())
        assertEquals(CuratorWork.Idle, maker.work.value)
        archive.open(1)
        assertEquals(1, issues.size)
    }

    @Test
    fun afterASignOutNothingIsKept() = bench {
        answering = CompletableDeferred()
        maker.create(four)
        settle()
        signIns++
        answering!!.complete(Unit)
        settle()
        failed(CuratorWhy.SignIn)
        assertTrue(issues.isEmpty())
    }

    @Test
    fun whatIsKeptSaysNothingItShouldNot() = bench {
        maker.create(four)
        settle()
        val all = disk.files.values.joinToString()
        assertTrue("somebody" !in all, "the account is on the disk")
        assertTrue("Treat the subject" !in all, "the prompt is on the disk")
    }

    @Test
    fun oneBrokenIssueDoesNotTakeTheOthers() = bench {
        maker.create(four)
        settle()
        maker.create(four.copy(subject = "heist crews"))
        settle()
        val key = "1/${CuratorArchive.ISSUES}"
        disk.files[key] = disk.files.getValue(key).replaceFirst("\"picks\"", "\"pixels\"")
        archive.close()
        archive.open(1)
        assertEquals(1, issues.size)
        assertTrue("pixels" in disk.files.getValue(key + CuratorArchive.ASIDE))
        disk.files[key] = "[{"
        disk.files["1/${CuratorArchive.SHELF}"] = "nonsense"
        archive.close()
        archive.open(1)
        assertEquals(CuratorBundled.ALL.map { it.id }, archive.state.value.issues.map { it.id })
        assertNull(archive.state.value.shelf.savedIssues[CuratorBundled.FILM.id])
    }
}
