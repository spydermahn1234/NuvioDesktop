package com.nuvio.app.features.discover

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/*
 * fork:chatgpt-plan - Nuvio's AI on the user's own ChatGPT plan, with no API key: OpenAI's "Sign in with ChatGPT" for
 * personal, locally run apps (developers.openai.com/siwc/token-sharing-open-source). The sign-in itself is in
 * ChatGptAccount; this file has the rules, all of them pure, and the state that Settings shows.
 */

/** A model the signed-in account may use. */
data class ChatGptModel(val slug: String, val name: String)

/** What OpenAI asks for on this route, and how its answers are read. */
internal object ChatGptRules {
    /** Small and cheap: the plan's allowance is shared with ChatGPT itself, and Nuvio's requests are small jobs. */
    const val DEFAULT_MODEL = "gpt-6-luna"
    const val PLAN_SCOPE = "chatgpt.tokens.use.direct"
    const val SCOPES = "openid profile email offline_access resource.invoke $PLAN_SCOPE"
    const val RESOURCE = "https://api.openai.com/v1"
    const val USAGE_PAGE = "https://chatgpt.com/settings/usage"

    /** Only opens the first registration; it is never kept, the callback brings the real one. */
    const val FIRST_CLIENT = "dynamic_agent_client"

    /** The plan says "full" without saying until when, so Nuvio leaves it alone this long. */
    const val LIMIT_WAIT_SECONDS = 600

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** A refresh token that will never work again; anything else that goes wrong is worth trying later. */
    private val LOST = setOf(
        "invalid_grant", "invalid_refresh_token", "token_expired", "refresh_token_expired", "refresh_token_invalidated", "refresh_token_reused",
    )

    fun isLost(code: String?): Boolean = code in LOST

    /** `{"error":"invalid_grant"}` or `{"error":{"code":"..."}}`. */
    fun errorCode(body: String): String? {
        val error = (parse(body) ?: return null)["error"]
        return (error as? JsonPrimitive)?.contentOrNull ?: (error as? JsonObject)?.text("code")
    }

    private fun parse(text: String): JsonObject? = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()
    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    /** The account's models, in OpenAI's order, without the ones it hides. */
    fun models(body: String): List<ChatGptModel> = (parse(body)?.get("models") as? JsonArray).orEmpty().mapNotNull { element ->
        val model = element as? JsonObject ?: return@mapNotNull null
        val slug = model.text("slug")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        if (model.text("visibility") != "list") null else ChatGptModel(slug, model.text("display_name")?.takeIf { it.isNotBlank() } ?: slug)
    }

    /** [wanted] while the account has it, or another small one, or any: models come and go, and a missing one must not stop Nuvio. */
    fun pick(wanted: String, models: List<ChatGptModel>): String = when {
        models.isEmpty() || models.any { it.slug == wanted } -> wanted
        else -> (models.firstOrNull { "luna" in it.slug } ?: models.firstOrNull { "mini" in it.slug } ?: models.first()).slug
    }

    fun request(model: String, prompt: DiscoverAiPromptText, webSearch: Boolean, lowEffort: Boolean = true): String = buildJsonObject {
        put("model", model)
        // A message with the role "system" is refused here.
        put("instructions", if (webSearch) prompt.system + "\nPut no links and no source marks in the answer." else prompt.system)
        put("input", buildJsonArray { add(buildJsonObject { put("role", "user"); put("content", prompt.user) }) })
        if (lowEffort) put("reasoning", buildJsonObject { put("effort", "low") })
        if (webSearch) put("tools", buildJsonArray { add(buildJsonObject { put("type", "web_search") }) })
        // Both are asked for by OpenAI on this route; a token limit or a temperature is refused.
        put("store", false)
        put("stream", true)
    }.toString()

    data class Answer(val text: String, val tokens: Long?)

    /** The answer in a finished event stream. Only `response.completed` makes it one; everything else is thrown as what it is. */
    fun answer(stream: String): Answer {
        val text = StringBuilder()
        val refusal = StringBuilder()
        for (event in events(stream)) {
            when (event.text("type")) {
                "response.output_text.delta" -> text.append(event.text("delta").orEmpty())
                "response.refusal.delta" -> refusal.append(event.text("delta").orEmpty())
                "response.completed" -> {
                    if (text.isBlank() && refusal.isNotBlank()) throw DiscoverAiException(DiscoverAiError.Refused(refusal.toString()))
                    if (text.isBlank()) throw DiscoverAiException(DiscoverAiError.Empty)
                    val usage = (event["response"] as? JsonObject)?.get("usage") as? JsonObject
                    return Answer(text.toString(), usage?.text("total_tokens")?.toLongOrNull()?.takeIf { it > 0 })
                }
                "response.incomplete" -> throw DiscoverAiException(DiscoverAiError.Truncated)
                "response.failed" -> throw failure(200, (event["response"] as? JsonObject)?.get("error") as? JsonObject)
                "error" -> throw failure(200, event["error"] as? JsonObject ?: event)
            }
        }
        throw DiscoverAiException(DiscoverAiError.Transport("ChatGPT", "the answer stopped halfway"))
    }

    /** Events are apart by an empty line; one event's data may be on several lines. */
    private fun events(stream: String): Sequence<JsonObject> = sequence {
        val data = StringBuilder()
        for (line in stream.lineSequence() + "") {
            if (line.startsWith("data:")) {
                if (data.isNotEmpty()) data.append('\n')
                data.append(line.removePrefix("data:").removePrefix(" "))
            } else if (line.isBlank() && data.isNotEmpty()) {
                parse(data.toString())?.let { yield(it) }
                data.clear()
            }
        }
    }

    fun failure(status: Int, body: String): DiscoverAiException {
        val root = parse(body)
        return failure(status, root?.get("error") as? JsonObject, root?.text("detail") ?: body.take(200))
    }

    private fun failure(status: Int, error: JsonObject?, detail: String = ""): DiscoverAiException {
        val code = error?.text("code").orEmpty()
        val message = error?.text("message") ?: detail
        return DiscoverAiException(
            when {
                code == "subscription_sharing_usage_limit_exceeded" || status == 429 -> DiscoverAiError.PlanLimit
                code == "subscription_sharing_user_not_eligible" -> DiscoverAiError.PlanNotAllowed(message)
                status == 403 -> DiscoverAiError.PlanNotAllowed(message)
                // Said by the caller only after a new token was refused as well.
                status == 401 -> DiscoverAiError.SignInAgain
                else -> DiscoverAiError.Http(if (status == 200) 503 else status, message.ifBlank { code })
            },
        )
    }
}

/** Where a sign-in stands. */
sealed interface ChatGptSignIn {
    data object Idle : ChatGptSignIn
    data object Waiting : ChatGptSignIn
    data class Failed(val why: String) : ChatGptSignIn
}

/** What Settings shows and does. The sign-in goes on when its page is left: the browser is in front of Nuvio meanwhile. */
object ChatGptPlan {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    private val _signIn = MutableStateFlow<ChatGptSignIn>(ChatGptSignIn.Idle)
    val signIn: StateFlow<ChatGptSignIn> = _signIn

    private val _models = MutableStateFlow<List<ChatGptModel>>(emptyList())
    val models: StateFlow<List<ChatGptModel>> = _models

    /** fork:premiere-trivia - what the plan last said no with, for Settings; null when it is well, or after another sign-in. */
    private val _problem = MutableStateFlow<DiscoverAiError?>(null)
    val problem: StateFlow<DiscoverAiError?> = _problem

    internal fun note(error: DiscoverAiError?) {
        _problem.value = error?.takeIf { it == DiscoverAiError.PlanLimit || it == DiscoverAiError.SignInAgain || it is DiscoverAiError.PlanNotAllowed }
    }

    /** fork:premiere-trivia - goes up whenever another account may be the one that pays, so that a request made ready before is not sent. */
    @kotlin.concurrent.Volatile
    internal var changes = 0
        private set

    /** The same for one profile's own sign-in alone: an answer that comes after a sign-out is not kept. */
    private val signIns = MutableStateFlow<Map<Int, Int>>(emptyMap())

    internal fun signInsOf(profile: Int): Int = signIns.value[profile] ?: 0

    internal fun onAccountChanged(profile: Int) {
        signIns.value = signIns.value + (profile to signInsOf(profile) + 1)
        changes++
        note(null)
    }

    fun startSignIn() {
        if (job?.isActive == true) return
        _signIn.value = ChatGptSignIn.Waiting
        job = scope.launch {
            val result = ChatGptAccount.signIn()
            _signIn.value = result.fold({ ChatGptSignIn.Idle }, { ChatGptSignIn.Failed(it.message ?: "The sign-in did not work.") })
            if (result.isSuccess) loadModels(again = true)
        }
    }

    fun cancelSignIn() {
        job?.cancel()
        _signIn.value = ChatGptSignIn.Idle
    }

    fun signOut() {
        cancelSignIn()
        scope.launch {
            val told = ChatGptAccount.signOut()
            _models.value = emptyList()
            DiscoverAiSettingsRepository.onChatGptAccountChanged()
            if (!told) _signIn.value = ChatGptSignIn.Failed("Signed out here. OpenAI did not answer, so remove Nuvio in ChatGPT's settings too.")
        }
    }

    /** The list for Settings and for [ChatGptRules.pick]; asked for once in a session. */
    suspend fun loadModels(again: Boolean = false): List<ChatGptModel> {
        if (!again && _models.value.isNotEmpty()) return _models.value
        return ChatGptAccount.models().getOrDefault(emptyList()).also { if (it.isNotEmpty()) _models.value = it }
    }

    fun onProfileChanged() {
        changes++
        note(null)
        cancelSignIn()
        _models.value = emptyList()
    }
}

/** The signed-in ChatGPT account of the profile in use. Its tokens never leave this object but as the header of a request. */
internal expect object ChatGptAccount {
    /** Who is signed in (an email address), or null. Cheap: no token is read. */
    fun signedInAs(): String?

    /** Opens the browser and waits for it; the address of the account. */
    suspend fun signIn(): Result<String>

    /** False when OpenAI could not be told. */
    suspend fun signOut(): Boolean

    /** A token that is good now. [refused]: this one was not, so a new one is needed. Fails with a [DiscoverAiException]. */
    suspend fun accessToken(refused: String? = null): Result<String>

    suspend fun models(): Result<List<ChatGptModel>>
}
