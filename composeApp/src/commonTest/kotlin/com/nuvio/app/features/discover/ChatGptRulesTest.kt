package com.nuvio.app.features.discover

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:chatgpt-plan */
class ChatGptRulesTest {
    private fun errorOf(block: () -> Unit) = assertFailsWith<DiscoverAiException> { block() }.error

    @Test
    fun theAnswerIsPutTogetherAndOnlyCountsWhenItIsCompleted() {
        val said = "event: response.output_text.delta\r\ndata: {\"type\":\"response.output_text.delta\",\"delta\":\"Hel\"}\r\n\r\n" +
            "data: {\"type\":\"response.output_text.delta\",\"delta\":\"lo\\n\"}\n\ndata: {\"type\":\"response.new_thing\"}\n\n"
        val done = "data: {\"type\":\"response.completed\",\"response\":{\"usage\":{\"total_tokens\":42}}}"
        assertEquals(ChatGptRules.Answer("Hello\n", 42), ChatGptRules.answer(said + done))
        assertTrue(errorOf { ChatGptRules.answer(said) } is DiscoverAiError.Transport)
        assertEquals(DiscoverAiError.Truncated, errorOf { ChatGptRules.answer(said + "data: {\"type\":\"response.incomplete\"}\n\n") })
        assertEquals(DiscoverAiError.Empty, errorOf { ChatGptRules.answer(done) })
    }

    @Test
    fun aFullPlanIsKnownBeforeAndDuringAnAnswer() {
        val full = "{\"code\":\"subscription_sharing_usage_limit_exceeded\",\"message\":\"x\"}"
        assertEquals(DiscoverAiError.PlanLimit, ChatGptRules.failure(429, "{\"error\":$full}").error)
        assertEquals(DiscoverAiError.PlanLimit, errorOf { ChatGptRules.answer("data: {\"type\":\"response.failed\",\"response\":{\"error\":$full}}\n\n") })
        assertEquals(DiscoverAiError.PlanNotAllowed("no"), ChatGptRules.failure(403, "{\"error\":{\"code\":\"subscription_sharing_user_not_eligible\",\"message\":\"no\"}}").error)
        assertEquals(DiscoverAiError.PlanNotAllowed("region"), ChatGptRules.failure(403, "{\"detail\":\"region\"}").error)
        assertEquals(DiscoverAiError.Http(503, "later"), ChatGptRules.failure(503, "{\"detail\":\"later\"}").error)
    }

    @Test
    fun aMissingModelIsReplacedByASmallOne() {
        val models = ChatGptRules.models(
            "{\"models\":[{\"slug\":\"big\",\"display_name\":\"Big\",\"visibility\":\"list\"},{\"slug\":\"x\",\"visibility\":\"hide\"},{\"slug\":\"gpt-7-luna\",\"visibility\":\"list\"}]}",
        )
        assertEquals(listOf(ChatGptModel("big", "Big"), ChatGptModel("gpt-7-luna", "gpt-7-luna")), models)
        assertEquals("big", ChatGptRules.pick("big", models))
        assertEquals("gpt-7-luna", ChatGptRules.pick("gpt-6-luna", models))
        assertEquals("gpt-6-luna", ChatGptRules.pick("gpt-6-luna", emptyList()))
    }

    @Test
    fun theRequestHasWhatThisRouteAsksForAndNothingItRefuses() {
        val body = ChatGptRules.request("m", DiscoverAiPromptText("be short", "hi"), webSearch = false)
        assertTrue("\"store\":false" in body && "\"stream\":true" in body && "\"instructions\":\"be short\"" in body)
        for (refused in listOf("system", "max_output_tokens", "temperature", "tools")) assertFalse("\"$refused\"" in body, refused)
        assertTrue("web_search" in ChatGptRules.request("m", DiscoverAiPromptText("a", "b"), webSearch = true))
    }

    @Test
    fun onlyADeadRefreshTokenEndsTheSignIn() {
        assertTrue(ChatGptRules.isLost(ChatGptRules.errorCode("{\"error\":\"invalid_grant\"}")))
        assertTrue(ChatGptRules.isLost(ChatGptRules.errorCode("{\"error\":{\"code\":\"refresh_token_reused\"}}")))
        assertFalse(ChatGptRules.isLost(ChatGptRules.errorCode("{\"error\":\"server_error\"}")))
        assertNull(ChatGptRules.errorCode("<html>"))
    }

    @Test
    fun theSignInStandsInForAKeyOnlyWithChatGpt() {
        val on = DiscoverAiSettings(provider = DiscoverAiProvider.ChatGpt, consentGiven = true, apiKey = "k", model = "openai/gpt-oss-120b")
        assertFalse(on.isConfigured)
        assertTrue(on.copy(chatGptAccount = "a@b.c").isConfigured)
        assertFalse(on.copy(chatGptAccount = "a@b.c", consentGiven = false).isConfigured)
        assertEquals(ChatGptRules.DEFAULT_MODEL, on.effectiveModel)
        assertFalse(DiscoverAiSettings(provider = DiscoverAiProvider.Groq, chatGptAccount = "a@b.c", consentGiven = true).isConfigured)
    }
}
