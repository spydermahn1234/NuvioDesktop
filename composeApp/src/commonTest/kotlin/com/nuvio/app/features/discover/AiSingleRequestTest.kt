package com.nuvio.app.features.discover

import com.nuvio.app.features.addons.RawHttpResponse
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** fork:film-guide - one submission means one, down to the request itself. */
class AiSingleRequestTest {
    private fun reply(status: Int, body: String = "") = RawHttpResponse(status = status, statusText = "", url = "", body = body, headers = emptyMap())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private class Wire(private val answer: RawHttpResponse) {
        var posts = 0
        var renewals = 0
        var noEffort = 0
        suspend fun ask(single: AiSingleRequest) = single.ask("t", true, renew = { renewals++ }, noEffort = { noEffort++ }) { _, _ -> posts++; answer }
    }

    @Test
    fun `a stale token is renewed but the question is not asked again`() = runBlocking {
        val wire = Wire(reply(401))
        val error = assertFailsWith<DiscoverAiException> { wire.ask(AiSingleRequest()) }
        assertEquals(1 to 1, wire.posts to wire.renewals)
        assertEquals(401, (error.error as DiscoverAiError.Http).status)
    }

    @Test
    fun `a model that takes no effort is remembered and not asked again`() = runBlocking {
        val wire = Wire(reply(400, "unsupported: reasoning"))
        assertEquals(400, wire.ask(AiSingleRequest()).status)
        assertEquals(1 to 1, wire.posts to wire.noEffort)
    }

    @Test
    fun `a full plan is one request`() = runBlocking {
        val wire = Wire(reply(429))
        wire.ask(AiSingleRequest())
        assertEquals(1, wire.posts)
    }

    @Test
    fun `a request can be claimed once and never after it was dropped or is unwanted`() = runBlocking {
        val single = AiSingleRequest()
        assertTrue(single.claim())
        assertFalse(single.claim())
        assertTrue(single.sent)

        val dropped = AiSingleRequest().also { it.drop() }
        val wire = Wire(reply(200))
        assertFailsWith<DiscoverAiException> { wire.ask(dropped) }

        // Signed out, or another account, model or profile, between the start and the sending.
        assertFailsWith<DiscoverAiException> { wire.ask(AiSingleRequest { false }) }
        assertEquals(0, wire.posts)
    }

    @Test
    fun `callers at the same time share one job`() = runBlocking {
        val submissions = AiOneSubmission<String>(scope)
        val gate = CompletableDeferred<Unit>()
        var runs = 0
        val jobs = (1..20).map { async(Dispatchers.Default) { submissions.begin("film", "k", { true }) { runs++; gate.await(); "pack" } } }.awaitAll()
        assertTrue(jobs.all { it === jobs.first() })
        gate.complete(Unit)
        assertEquals("pack", jobs.first()!!.await())
        assertEquals(1, runs)
    }

    @Test
    fun `after a failure the same launch gets no second one and the next launch does`() = runBlocking {
        val submissions = AiOneSubmission<String>(scope)
        var runs = 0
        assertNull(submissions.begin("film", "k", { true }) { runs++; null }!!.await())
        assertNull(submissions.begin("film", "k", { true }) { runs++; "x" })
        // Not with another model or language either: the launch has had its one.
        assertNull(submissions.begin("film", "other key", { true }) { runs++; "x" })
        assertEquals(1, runs)
        submissions.leave("film", again = true)
        assertEquals("x", submissions.begin("film", "k", { true }) { runs++; "x" }!!.await())
        assertEquals(2, runs)
    }

    @Test
    fun `leaving stops what is not sent and lets go on what is`() = runBlocking {
        val submissions = AiOneSubmission<String>(scope)
        val waiting = CompletableDeferred<Unit>()
        val unsent = submissions.begin("a", "a", { true }) { single -> waiting.await(); if (single.claim()) "sent" else null }!!
        val claimed = CompletableDeferred<Unit>()
        val sent = submissions.begin("b", "b", { true }) { single -> check(single.claim()); claimed.complete(Unit); waiting.await(); "paid" }!!
        claimed.await()
        submissions.leave("a")
        submissions.leave("b")
        waiting.complete(Unit)
        assertNull(unsent.await())
        assertEquals("paid", sent.await())
    }

    @Test
    fun `work that throws is an attempt that failed`() = runBlocking {
        val submissions = AiOneSubmission<String>(scope)
        val job = assertNotNull(submissions.begin("a", "a", { true }) { error("offline") })
        assertNull(job.await())
        assertSame(null, submissions.begin("a", "a", { true }) { "again" })
    }
}
