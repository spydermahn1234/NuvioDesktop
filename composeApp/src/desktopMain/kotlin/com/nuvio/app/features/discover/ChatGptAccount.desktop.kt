package com.nuvio.app.features.discover

import co.touchlab.kermit.Logger
import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.ProfileScopedKey
import com.nuvio.app.core.ui.DesktopUriHandler
import com.nuvio.app.features.addons.RawHttpResponse
import com.nuvio.app.features.addons.httpRequestRaw
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.RSAPublicKeySpec
import java.util.Base64
import java.util.UUID
import java.util.concurrent.TimeUnit

// fork:chatgpt-plan - the sign-in on this PC: the browser, OpenAI's answer on 127.0.0.1, and the tokens, which Windows encrypts.

internal actual object ChatGptAccount {
    private val session = ChatGptSession(DesktopChatGptStore, changed = { DiscoverAiSettingsRepository.onChatGptAccountChanged() })
    actual fun signedInAs(): String? = session.signedInAs()
    actual suspend fun signIn(): Result<String> = session.signIn()
    actual suspend fun signOut(): Boolean = session.signOut()
    actual suspend fun accessToken(refused: String?): Result<String> = session.accessToken(refused)
    actual suspend fun models(): Result<List<ChatGptModel>> = session.models()
}

/** What is kept. [open] and [seal] are slow on Windows, so they are only for the tokens. */
internal interface ChatGptStore {
    /** One place for each profile; everything of one job goes to the place it began with. */
    fun place(): String
    fun get(key: String): String?
    fun put(key: String, value: String?)
    fun seal(text: String): String
    fun open(sealed: String): String
}

private object DesktopChatGptStore : ChatGptStore {
    private val store = DesktopStorage.store("nuvio_chatgpt_plan")
    override fun place(): String = ProfileScopedKey.of("")
    override fun get(key: String): String? = store.getString(key)?.takeIf { it.isNotEmpty() }
    override fun put(key: String, value: String?) = store.putString(key, value.orEmpty())

    private val windows = System.getProperty("os.name").orEmpty().startsWith("Windows")

    override fun seal(text: String): String = if (windows) dpapi("Protect", text.toByteArray()).let { Base64.getEncoder().encodeToString(it) } else text
    override fun open(sealed: String): String = if (windows) String(dpapi("Unprotect", Base64.getDecoder().decode(sealed))) else sealed

    /** Only this Windows user can open it again. The text goes in and out by the pipe, never on the command line. */
    private fun dpapi(what: String, bytes: ByteArray): ByteArray {
        val shell = java.nio.file.Path.of(System.getenv("SystemRoot") ?: "C:\\Windows", "System32", "WindowsPowerShell", "v1.0", "powershell.exe").toString()
        val command = "\$ErrorActionPreference='Stop'; Add-Type -AssemblyName System.Security; " +
            // Some hosts have read the pipe already; then it is in $input.
            "\$t=[Console]::In.ReadToEnd(); if (-not \$t) { \$t=@(\$input) -join '' }; " +
            "\$b=[Convert]::FromBase64String(\$t.Trim()); " +
            "[Console]::Out.Write([Convert]::ToBase64String([Security.Cryptography.ProtectedData]::$what(\$b,\$null,'CurrentUser')))"
        val process = ProcessBuilder(shell, "-NoProfile", "-NonInteractive", "-Command", command)
            .redirectError(ProcessBuilder.Redirect.DISCARD).start()
        // The clock is there because the read below would wait for ever on a shell that hangs.
        val clock = Thread { if (!process.waitFor(20, TimeUnit.SECONDS)) process.destroyForcibly() }.apply { isDaemon = true; start() }
        process.outputStream.use { it.write(Base64.getEncoder().encode(bytes)) }
        val out = process.inputStream.bufferedReader().use { it.readText() }.trim()
        clock.join()
        check(process.exitValue() == 0 && out.isNotEmpty()) { "Windows could not $what the ChatGPT sign-in" }
        return Base64.getDecoder().decode(out)
    }
}

@Serializable
private data class ChatGptTokens(val client: String, val access: String, val refresh: String, val id: String, val expiresAtMs: Long)

internal class ChatGptSession(
    private val store: ChatGptStore,
    private val auth: String = "https://auth.openai.com",
    private val api: String = ChatGptRules.RESOURCE,
    private val browse: (String) -> Unit = DesktopUriHandler::openUri,
    private val now: () -> Long = System::currentTimeMillis,
    /** Somebody is signed in, or no longer. */
    private val changed: () -> Unit = {},
) {
    private val log = Logger.withTag("ChatGptPlan")
    private val json = Json { ignoreUnknownKeys = true }

    /** A refresh token works once: two refreshes at the same time would lose the sign-in. */
    private val lock = Mutex()
    private val opened = HashMap<String, ChatGptTokens>()

    fun signedInAs(): String? = store.get("email" + store.place())

    private class Problem(message: String) : Exception(message)

    suspend fun signIn(): Result<String> = withContext(Dispatchers.IO) {
        try {
            Result.success(signInNow())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Problem) {
            log.w { "sign-in: ${e.message}" }
            Result.failure(e)
        } catch (e: Exception) {
            log.w { "sign-in failed: ${e::class.simpleName}" }
            Result.failure(Problem("Could not reach OpenAI. Try again."))
        }
    }

    private suspend fun signInNow(): String {
        val place = store.place()
        val host = store.get("host") ?: "urn:uuid:${UUID.randomUUID()}".also { store.put("host", it) }
        val known = store.get("client$place")
        val verifier = random()
        val state = random()
        val nonce = random()
        val answer = CompletableDeferred<Map<String, String>>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        try {
            server.createContext("/auth/callback") { exchange -> answered(exchange, state, answer) }
            server.start()
            val back = "http://127.0.0.1:${server.address.port}/auth/callback"
            browse(
                "$auth/api/accounts/authorize?" + form(
                    "client_id" to (known ?: ChatGptRules.FIRST_CLIENT),
                    "agent_name_hint" to if (known == null) "Nuvio" else null,
                    "ext_agent_host_id" to host,
                    "response_type" to "code",
                    "redirect_uri" to back,
                    "scope" to ChatGptRules.SCOPES,
                    "resource" to ChatGptRules.RESOURCE,
                    "state" to state,
                    "nonce" to nonce,
                    "code_challenge_method" to "S256",
                    "code_challenge" to url64(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray())),
                ),
            )
            val said = withTimeoutOrNull(WAIT_MS) { answer.await() } ?: throw Problem("The browser did not finish in time. Try again.")
            said["error"]?.let { throw Problem(if (it == "access_denied") "ChatGPT was not allowed to help Nuvio." else "OpenAI said: $it") }
            val code = said["code"] ?: throw Problem("OpenAI's answer had no code in it. Try again.")
            val given = said["client_id"]
            val client = when {
                known != null && given != null && given != known -> { store.put("client$place", null); throw Problem("OpenAI answered for another app. Try again.") }
                known != null -> known
                given.isNullOrBlank() || given == ChatGptRules.FIRST_CLIENT -> throw Problem("OpenAI did not finish the registration. Try again.")
                else -> given
            }
            // From here it is not stopped halfway: the code works once.
            return withContext(NonCancellable) {
                val response = post(
                    "$auth/api/accounts/oauth/token",
                    "grant_type" to "authorization_code", "client_id" to client, "code" to code,
                    "code_verifier" to verifier, "redirect_uri" to back, "resource" to ChatGptRules.RESOURCE,
                )
                if (response.status !in 200..299) throw Problem("OpenAI refused the sign-in (${ChatGptRules.errorCode(response.body) ?: response.status}). Try again.")
                val body = objectOf(response.body) ?: throw Problem("OpenAI's answer could not be read.")
                // Left out means: all that was asked for.
                if (body.text("scope")?.split(' ')?.contains(ChatGptRules.PLAN_SCOPE) == false) throw Problem("The use of your ChatGPT plan was not allowed. Sign in again and allow it.")
                val tokens = tokensOf(body, client, null) ?: throw Problem("OpenAI's answer had no sign-in in it.")
                val who = checked(tokens.id, client, nonce)
                val before = store.get("sub$place")
                if (known != null && before != null && before != who.first) {
                    // Another account needs a registration of its own.
                    store.put("client$place", null)
                    store.put("sub$place", null)
                    throw Problem("That is another ChatGPT account. Sign in once more to use it.")
                }
                lock.withLock { keep(place, tokens) }
                store.put("client$place", client)
                store.put("sub$place", who.first)
                store.put("email$place", who.second)
                changed()
                log.i { "signed in" }
                who.second
            }
        } finally {
            server.stop(1)
        }
    }

    /** Anything on this PC can call the address: only the answer that knows our state counts. */
    private fun answered(exchange: HttpExchange, state: String, answer: CompletableDeferred<Map<String, String>>) {
        val said = exchange.requestURI.rawQuery.orEmpty().split('&').filter { '=' in it }
            .associate { URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        val ours = exchange.requestURI.path == "/auth/callback" && said["state"] == state
        val words = when {
            !ours -> "This page is not for a sign-in that Nuvio is waiting for."
            said["error"] != null -> "ChatGPT is not connected. You can close this page."
            else -> "Go back to Nuvio. You can close this page."
        }
        val page = ("<!doctype html><meta charset=utf-8><title>Nuvio</title><body style=\"margin:0;background:#000;color:#fff;" +
            "font:300 42px Inter,Segoe UI,sans-serif;padding:80px\">$words").toByteArray()
        exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
        exchange.sendResponseHeaders(if (ours) 200 else 400, page.size.toLong())
        exchange.responseBody.use { it.write(page) }
        if (ours) answer.complete(said)
    }

    suspend fun signOut(): Boolean = withContext(Dispatchers.IO + NonCancellable) {
        val place = store.place()
        lock.withLock {
            val tokens = kept(place)
            // The registration stays: the next sign-in of this account uses it again.
            forget(place)
            tokens == null || runCatching {
                post("$auth/api/accounts/oauth/revoke", "token" to tokens.refresh, "token_type_hint" to "refresh_token", "client_id" to tokens.client).status in 200..299
            }.getOrDefault(false)
        }
    }

    suspend fun accessToken(refused: String? = null): Result<String> = withContext(Dispatchers.IO) {
        val place = store.place()
        // Not to be stopped between OpenAI's answer and the disk: the old token is dead by then.
        withContext(NonCancellable) {
            lock.withLock {
                val tokens = kept(place) ?: return@withLock Result.failure(DiscoverAiException(DiscoverAiError.SignInAgain))
                if (tokens.access != refused && now() < tokens.expiresAtMs - 60_000L) return@withLock Result.success(tokens.access)
                runCatching { refresh(place, tokens) }.recoverCatching { error ->
                    if (error is DiscoverAiException) throw error
                    throw DiscoverAiException(DiscoverAiError.Transport("ChatGPT", error.message.orEmpty()))
                }
            }
        }
    }

    private suspend fun refresh(place: String, tokens: ChatGptTokens): String {
        val response = post(
            "$auth/api/accounts/oauth/token",
            "grant_type" to "refresh_token", "client_id" to tokens.client, "refresh_token" to tokens.refresh, "resource" to ChatGptRules.RESOURCE,
        )
        if (response.status !in 200..299) {
            val code = ChatGptRules.errorCode(response.body)
            log.w { "refresh refused: ${response.status} $code" }
            if (!ChatGptRules.isLost(code)) throw DiscoverAiException(DiscoverAiError.Http(response.status, code.orEmpty()))
            forget(place)
            changed()
            throw DiscoverAiException(DiscoverAiError.SignInAgain)
        }
        val fresh = objectOf(response.body)?.let { tokensOf(it, tokens.client, tokens) } ?: throw DiscoverAiException(DiscoverAiError.Unreadable)
        keep(place, fresh)
        return fresh.access
    }

    suspend fun models(): Result<List<ChatGptModel>> = runCatching {
        val token = accessToken().getOrThrow()
        val response = httpRequestRaw("GET", "$api/models", mapOf("Authorization" to "Bearer $token"), "", callTimeoutMs = 20_000, allowLargeResponse = true)
        if (response.status !in 200..299) throw ChatGptRules.failure(response.status, response.body)
        ChatGptRules.models(response.body)
    }.onFailure { if (it is CancellationException) throw it }

    private fun kept(place: String): ChatGptTokens? = opened[place] ?: store.get("tokens$place")?.let { sealed ->
        runCatching { json.decodeFromString<ChatGptTokens>(store.open(sealed)) }
            .onFailure { log.w { "the kept sign-in could not be opened: ${it::class.simpleName}" } }.getOrNull()
    }?.also { opened[place] = it }

    /** Kept in memory first: when the disk does not work, the sign-in still lasts until Nuvio closes. It is never written unsealed. */
    private fun keep(place: String, tokens: ChatGptTokens) {
        opened[place] = tokens
        runCatching { store.put("tokens$place", store.seal(json.encodeToString(ChatGptTokens.serializer(), tokens))) }
            .onFailure { log.w { "the sign-in could not be kept: ${it.message}" } }
    }

    private fun forget(place: String) {
        opened.remove(place)
        store.put("tokens$place", null)
        store.put("email$place", null)
    }

    private fun tokensOf(body: JsonObject, client: String, before: ChatGptTokens?): ChatGptTokens? {
        val access = body.text("access_token") ?: return null
        val refresh = body.text("refresh_token") ?: before?.refresh ?: return null
        val id = body.text("id_token") ?: before?.id ?: return null
        return ChatGptTokens(client, access, refresh, id, now() + (body.text("expires_in")?.toLongOrNull() ?: 3_600L) * 1_000L)
    }

    /** Who the ID token is of (its sub and email), once its signature, sender, reader, age and nonce are right. */
    private suspend fun checked(token: String, client: String, nonce: String): Pair<String, String> {
        val wrong = Problem("OpenAI's answer could not be trusted. Try again.")
        val parts = token.split('.')
        if (parts.size != 3) throw wrong
        val head = objectOf(String(unurl64(parts[0]))) ?: throw wrong
        val claims = objectOf(String(unurl64(parts[1]))) ?: throw wrong
        val keys = objectOf(httpRequestRaw("GET", "$auth/.well-known/jwks.json", emptyMap(), "", callTimeoutMs = 20_000).body)?.get("keys") as? JsonArray
        val key = keys.orEmpty().filterIsInstance<JsonObject>().firstOrNull { it.text("kid") == head.text("kid") && it.text("kty") == "RSA" }
        if (head.text("alg") != "RS256" || key == null) throw wrong
        val signed = Signature.getInstance("SHA256withRSA").run {
            initVerify(KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(BigInteger(1, unurl64(key.text("n")!!)), BigInteger(1, unurl64(key.text("e")!!)))))
            update("${parts[0]}.${parts[1]}".toByteArray())
            verify(unurl64(parts[2]))
        }
        val readers = (claims["aud"] as? JsonArray)?.map { (it as? JsonPrimitive)?.contentOrNull } ?: listOf(claims.text("aud"))
        val inTime = (claims.text("exp")?.toLongOrNull() ?: 0L) * 1_000L > now() - CLOCK_MS
        if (!signed || claims.text("iss")?.trimEnd('/') != auth || client !in readers || claims.text("nonce") != nonce || !inTime) throw wrong
        val sub = claims.text("sub") ?: throw wrong
        return sub to (claims.text("email") ?: "your ChatGPT account")
    }

    private suspend fun post(url: String, vararg fields: Pair<String, String?>): RawHttpResponse =
        httpRequestRaw("POST", url, mapOf("Content-Type" to "application/x-www-form-urlencoded", "Accept" to "application/json"), form(*fields), callTimeoutMs = 30_000)

    private fun form(vararg fields: Pair<String, String?>): String =
        fields.mapNotNull { (key, value) -> value?.let { "$key=" + URLEncoder.encode(it, "UTF-8").replace("+", "%20") } }.joinToString("&")

    private fun objectOf(text: String): JsonObject? = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()
    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }
    private fun random(): String = url64(ByteArray(32).also { SecureRandom().nextBytes(it) })
    private fun url64(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    private fun unurl64(text: String): ByteArray = Base64.getUrlDecoder().decode(text)

    private companion object {
        const val WAIT_MS = 10 * 60_000L

        /** A PC's clock may be off by this much. */
        const val CLOCK_MS = 5 * 60_000L
    }
}
