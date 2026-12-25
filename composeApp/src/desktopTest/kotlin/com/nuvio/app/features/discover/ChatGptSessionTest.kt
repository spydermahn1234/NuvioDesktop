package com.nuvio.app.features.discover

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:chatgpt-plan - the whole sign-in against a stand-in for OpenAI on this PC, with a stand-in for the browser. */
class ChatGptSessionTest {
    private class Memory : ChatGptStore {
        val kept = HashMap<String, String>()
        override fun place() = "_1"
        override fun get(key: String) = kept[key]
        override fun put(key: String, value: String?) { if (value == null) kept.remove(key) else kept[key] = value }
        override fun seal(text: String) = "sealed" + text.reversed()
        override fun open(sealed: String) = sealed.removePrefix("sealed").reversed()
    }

    private val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val otherKeys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private var signWith = keys
    private var sub = "user-1"
    private var scope = ChatGptRules.SCOPES
    private var refreshAnswer: Pair<Int, String>? = null
    private var asked: Map<String, String> = emptyMap()
    private val posts = CopyOnWriteArrayList<Map<String, String>>()
    private var refreshes = 0
    private var clock = System.currentTimeMillis()
    private val store = Memory()

    private fun b64(bytes: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    private fun fields(text: String) = text.split('&').filter { '=' in it }.associate { URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8") }

    private fun idToken(): String {
        val body = b64("{\"alg\":\"RS256\",\"kid\":\"k1\"}".toByteArray()) + "." +
            b64("{\"iss\":\"$base\",\"aud\":\"oaiapp_1\",\"sub\":\"$sub\",\"email\":\"$sub@x.y\",\"nonce\":\"${asked["nonce"]}\",\"exp\":${clock / 1000 + 600}}".toByteArray())
        return body + "." + b64(Signature.getInstance("SHA256withRSA").run { initSign(signWith.private); update(body.toByteArray()); sign() })
    }

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        fun on(path: String, answer: (String) -> Pair<Int, String>) = createContext(path) { x ->
            val (status, text) = answer(x.requestBody.readBytes().decodeToString())
            x.sendResponseHeaders(status, text.toByteArray().size.toLong().takeIf { it > 0 } ?: -1)
            x.responseBody.use { it.write(text.toByteArray()) }
        }
        on("/.well-known/jwks.json") {
            val key = keys.public as RSAPublicKey
            200 to "{\"keys\":[{\"kty\":\"RSA\",\"kid\":\"k1\",\"n\":\"${b64(key.modulus.toByteArray())}\",\"e\":\"${b64(key.publicExponent.toByteArray())}\"}]}"
        }
        on("/api/accounts/oauth/token") { body ->
            val said = fields(body)
            posts += said
            if (said["grant_type"] == "refresh_token") {
                refreshAnswer ?: (200 to "{\"access_token\":\"a${++refreshes + 1}\",\"refresh_token\":\"r${refreshes + 1}\",\"expires_in\":3600}")
            } else {
                200 to "{\"access_token\":\"a1\",\"refresh_token\":\"r1\",\"id_token\":\"${idToken()}\",\"expires_in\":3600,\"scope\":\"$scope\"}"
            }
        }
        on("/api/accounts/oauth/revoke") { posts += fields(it); 200 to "" }
        executor = java.util.concurrent.Executors.newCachedThreadPool { r -> Thread(r).apply { isDaemon = true } }
        start()
    }
    private val base = "http://127.0.0.1:${server.address.port}"

    private fun get(url: String): Int = (URI(url).toURL().openConnection() as HttpURLConnection).run { responseCode.also { disconnect() } }

    /** What the person does in the browser: [answer] is the query that OpenAI sends back. */
    private fun session(answer: (Map<String, String>) -> String = { "code=c1&state=${it["state"]}" + if (it["client_id"] == ChatGptRules.FIRST_CLIENT) "&client_id=oaiapp_1" else "" }) =
        ChatGptSession(store, auth = base, now = { clock }, browse = { url ->
            asked = fields(url.substringAfter('?'))
            thread { get(asked["redirect_uri"] + "?" + answer(asked)) }
        })

    @AfterTest
    fun stop() = server.stop(0)

    @Test
    fun theFirstSignInRegistersAndTheNextUsesTheSameRegistration() = runBlocking {
        val session = session()
        assertEquals("user-1@x.y", session.signIn().getOrThrow())
        assertEquals("Nuvio", asked["agent_name_hint"])
        assertTrue(asked["redirect_uri"]!!.startsWith("http://127.0.0.1:"))
        assertEquals(b64(MessageDigest.getInstance("SHA-256").digest(posts[0]["code_verifier"]!!.toByteArray())), asked["code_challenge"])
        assertEquals("oaiapp_1", posts[0]["client_id"])
        assertEquals("a1", session.accessToken().getOrThrow())
        assertFalse(store.kept.values.any { "\"access\"" in it }, "tokens are only written sealed")

        val host = asked["ext_agent_host_id"]
        assertTrue(session.signOut())
        assertEquals("r1", posts.last()["token"])
        assertNull(session.signedInAs())
        assertEquals(DiscoverAiError.SignInAgain, (session.accessToken().exceptionOrNull() as DiscoverAiException).error)

        session.signIn().getOrThrow()
        assertEquals("oaiapp_1", asked["client_id"])
        assertNull(asked["agent_name_hint"])
        assertEquals(host, asked["ext_agent_host_id"])
    }

    @Test
    fun aTokenIsRefreshedOnceForEverybodyAndTheNewOneIsKept() = runBlocking {
        session().signIn().getOrThrow()
        clock += 3_590_000
        // A new start of Nuvio: only what was kept.
        val later = session()
        assertEquals(setOf("a2"), List(5) { async { later.accessToken().getOrThrow() } }.awaitAll().toSet())
        assertEquals(1, refreshes)
        assertEquals("a3", later.accessToken(refused = "a2").getOrThrow())
        assertEquals("r2", posts.last()["refresh_token"])
        assertEquals("a3", session().accessToken().getOrThrow())
    }

    @Test
    fun aFaultAtOpenAiKeepsTheSignInAndADeadTokenEndsIt() = runBlocking {
        val session = session()
        session.signIn().getOrThrow()
        clock += 4_000_000
        refreshAnswer = 503 to "{\"error\":\"server_error\"}"
        assertTrue(session.accessToken().isFailure)
        assertEquals("user-1@x.y", session.signedInAs())
        refreshAnswer = 400 to "{\"error\":\"invalid_grant\"}"
        assertEquals(DiscoverAiError.SignInAgain, (session.accessToken().exceptionOrNull() as DiscoverAiException).error)
        assertNull(session.signedInAs())
    }

    @Test
    fun whatCannotBeTrustedIsRefused() = runBlocking {
        signWith = otherKeys
        assertTrue(session().signIn().isFailure)
        signWith = keys
        scope = "openid profile email"
        assertTrue("plan" in session().signIn().exceptionOrNull()!!.message!!)
        assertTrue(session { "error=access_denied&state=${it["state"]}" }.signIn().isFailure)
        assertNull(session().signedInAs())
        assertNull(store.kept["tokens_1"])
        // A page that does not know our state is answered with 400, and the sign-in waits on for the real one.
        scope = ChatGptRules.SCOPES
        var stranger = 0
        val good = session { said ->
            stranger = get(said["redirect_uri"] + "?code=evil&client_id=evil&state=" + URLEncoder.encode("guess", "UTF-8"))
            "code=c1&client_id=oaiapp_1&state=${said["state"]}"
        }
        assertEquals("user-1@x.y", good.signIn().getOrThrow())
        assertEquals(400, stranger)
        assertEquals("c1", posts.last()["code"])
    }

    @Test
    fun anotherAccountNeedsARegistrationOfItsOwn() = runBlocking {
        val session = session()
        session.signIn().getOrThrow()
        session.signOut()
        sub = "user-2"
        assertTrue(session.signIn().isFailure)
        assertEquals("user-2@x.y", session.signIn().getOrThrow())
        assertEquals(ChatGptRules.FIRST_CLIENT, asked["client_id"])
    }
}
