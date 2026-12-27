package com.nuvio.app.features.music

import co.touchlab.kermit.Logger
import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.InnerTubeLogLevel
import com.metrolist.innertubex.InnerTubeLogger
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.ExtractedStream
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.extraction.generateClientPlaybackNonce
import com.metrolist.innertubex.models.YouTubeLocale
import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.features.trailer.TrailerPlaybackResolver
import com.nuvio.app.features.trailer.TrailerPlaybackSource
import com.nuvio.app.features.youtubemusic.YouTubeMusicAuth
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * fork:innertubex — stream lookup through InnerTubeX, the library BitChord resolves with: a catalog
 * of YouTube clients picked by what each can currently play, plus cipher / `n`-parameter decoding
 * that the in-app extractor does not have, with the signed-in Google account's cookies, so an
 * age-gated track opens the way it does in BitChord. Asked first for a track's audio while PO tokens
 * can be minted ([preferred], as BitChord resolves InnerTubeX first), otherwise only after the
 * extractor has failed the track. Written against the shape of BitChord's `InnerTubeXResolver` (GPL-3.0).
 *
 * PoTokens come from [BrowserPoTokens]: BotGuard run in a headless Edge / Chrome, as BitChord does in a
 * WebView, so the web clients that need one are in the catalog. With no browser installed, or with
 * `-Dnuvio.potoken=off`, none are and the catalog is as it was; the log says which client opened the track.
 *
 * Compiled in only with `-Pnuvio.innertubex=true`; found by name by [MusicStreamFallbacks].
 */
internal object InnerTubeXFallback : MusicStreamFallback {
    override val name = "InnerTubeX"

    /** fork:potoken-first — asked before the in-app extractor while a BotGuard browser can mint tokens. */
    override val preferred: Boolean get() = BrowserPoTokens.ready

    private val log = Logger.withTag("InnerTubeX")

    private val resolverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val dir: File by lazy { DesktopStorage.rootDir.resolve("innertubex").toFile().apply { mkdirs() } }

    /** The remote player config's cache: small files next to each other, written whole. */
    private fun read(key: String): String? = File(dir, key).takeIf { it.isFile }?.readText()

    private fun write(key: String, value: String) {
        val tmp = File(dir, "$key.tmp")
        tmp.writeText(value)
        tmp.renameTo(File(dir, key))
    }

    private val http = HttpClient(OkHttp) {
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true })
        }
        install(HttpTimeout) {
            requestTimeoutMillis = 30_000
            connectTimeoutMillis = 15_000
            socketTimeoutMillis = 20_000
        }
        expectSuccess = false
    }

    private val logger = InnerTubeLogger { event ->
        val details = if (event.details.isEmpty()) "" else
            event.details.entries.joinToString(prefix = " [", postfix = "]") { "${it.key}=${it.value}" }
        val line = "${event.tag}: ${event.message}$details"
        if (event.level == InnerTubeLogLevel.INFO || event.level == InnerTubeLogLevel.DEBUG) log.i { line } else log.w { line }
    }

    /**
     * No remote player-config table. It only ever named cipher functions in YouTube's own player script
     * (the library checks each entry against a strict pattern, so it cannot carry code), and the cipher is
     * solved from that script directly anyway. Off, nothing about the cipher comes from anywhere but
     * youtube.com. (v0.11 also only accepts MetrolistGroup's own table; the ZemerTeam one once set here
     * was already being refused.)
     */
    private val repository = object : PlayerConfigRepository {
        override val enabled: Boolean get() = false
        override val sourceUrl: String = ""
        override val defaultSourceUrl: String = ""
        override var cachedJson: String
            get() = read("config.json").orEmpty()
            set(value) { write("config.json", value) }
        override var cachedAtMs: Long
            get() = read("cached_at_ms")?.trim()?.toLongOrNull() ?: 0L
            set(value) { write("cached_at_ms", value.toString()) }
        override var cachedSourceUrl: String
            get() = read("source_url").orEmpty()
            set(value) { write("source_url", value) }
        override var cachedEtag: String
            get() = read("etag").orEmpty()
            set(value) { write("etag", value) }
    }

    private val innerTube = InnerTube(http, logger = logger)
    private val remoteStore = RemotePlayerConfigStore(http, repository, logger)
    private val cipherService = YouTubeCipherService(http, remoteStore, logger)
    private val extractor = InnerTubeExtractor(
        configParser = YtConfigParserImpl(http, innerTube, remoteStore, logger),
        cipherService = cipherService,
        innerTube = innerTube,
        tokenProvider = BrowserPoTokens.provider,
        logger = logger,
    )

    private class AccountSession(val key: String, val visitorData: String?, val loggedIn: Boolean, val atMs: Long)

    @Volatile
    private var account: AccountSession? = null

    /**
     * The visitor data YouTube issues to the signed-in account. The in-app extractor's visitor data
     * belongs to an anonymous session, and pairing it with the account's cookies is a mismatch
     * YouTube can answer with a refusal, so for a signed-in request it is read from the account's own
     * page. The same fetch tells the log whether the saved cookies are still a live session.
     */
    private suspend fun accountSession(cookie: String): AccountSession {
        val key = youTubeAccountKey(cookie)
        account?.takeIf { it.key == key && System.currentTimeMillis() - it.atMs < SESSION_TTL_MS }?.let { return it }
        val names = cookie.split(';').map { it.substringBefore('=').trim() }.filter { it.isNotEmpty() }
        val session = try {
            val response = http.get("https://www.youtube.com/") {
                header("cookie", cookie)
                header("user-agent", BROWSER_UA)
                header("accept-language", "en-US,en;q=0.9")
            }
            // fork:youtube-cookie-upkeep — keep the cookies Google refreshes, as the YouTube tab does.
            YouTubeMusicAuth.absorbSetCookies(response.headers.getAll("Set-Cookie").orEmpty())
            val html = response.bodyAsText()
            val loggedIn = Regex(""""LOGGED_IN":\s*(true|false)""").find(html)?.groupValues?.get(1) == "true"
            val visitor = Regex(""""VISITOR_DATA":\s*"([^"]+)"""").find(html)?.groupValues?.get(1)
            log.i { "account check: loggedIn=$loggedIn visitorData=${visitor != null} cookies=${names.sorted()}" }
            AccountSession(key, visitor, loggedIn, System.currentTimeMillis())
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            log.i { "account check failed: ${error.message}" }
            AccountSession(key, null, false, System.currentTimeMillis())
        }
        account = session
        return session
    }

    private const val SESSION_TTL_MS = 30 * 60 * 1000L
    // fork:youtube-web — the same browser as every other signed request (one session, one device).
    private const val BROWSER_UA = com.nuvio.app.features.youtube.YouTubeWebClient.USER_AGENT

    /**
     * Points the library at the signed-in account (its cookies and the visitor data its own page issues)
     * or, signed out, at the in-app extractor's anonymous session. Before every lookup: a sign-in can
     * change between them.
     */
    private suspend fun prepareSession() {
        // Start the browser now if it is not up: it takes a few seconds the first time, and the library
        // gives a token request 18 s before it does without one.
        resolverScope.launch { runCatching { BrowserPoTokens.prewarm() } }
        val cookie = YouTubeMusicAuth.authHeaders("https://www.youtube.com")["cookie"]
        innerTube.cookie = cookie
        val signedIn = cookie?.let { accountSession(it) }
        innerTube.visitorData = signedIn?.visitorData?.takeIf { signedIn.loggedIn }
            ?: TrailerPlaybackResolver.visitorData().orEmpty()
        innerTube.locale = YouTubeLocale(gl = region, hl = "en")
    }

    /** The country the PC is set to, as BitChord sends; the language stays English, which the parsers read. */
    private val region: String by lazy { java.util.Locale.getDefault().country.takeIf { it.length == 2 } ?: "US" }

    /**
     * Up to [ATTEMPTS] clients, as for a song: a link can look right and be refused after its first megabyte, so each is tried
     * before the player has it, and a client whose link was refused is left out for this video for a while.
     */
    override suspend fun resolveVideo(videoId: String, maxShortSide: Int?, ageGated: Boolean): TrailerPlaybackSource? {
        prepareSession()
        val skip = refusedFor(videoId).toMutableSet()
        return videoRound(videoId, maxShortSide, ageGated, skip)
            ?: if (skip.isEmpty()) null else { startAfresh(videoId); videoRound(videoId, maxShortSide, ageGated, HashSet()) }
    }

    /**
     * googlevideo refuses a link now and serves the next one for the same video a moment later (Dec 27 2026), so when every client
     * was refused they are asked once more, as a new visitor.
     */
    private suspend fun startAfresh(videoId: String) {
        log.i { "$videoId: every link was refused; asking all clients once more" }
        refused.remove(videoId)
        account = null
        kotlinx.coroutines.delay(AFRESH_MS)
        prepareSession()
    }

    private suspend fun videoRound(videoId: String, maxShortSide: Int?, ageGated: Boolean, skip: MutableSet<String>): TrailerPlaybackSource? {
        repeat(ATTEMPTS) {
            val stream = videoStream(videoId, maxShortSide, ageGated, skip) ?: return null
            val agent = stream.headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
            val verdict = listOfNotNull(stream.videoUrl, stream.audioUrl).filter(::isProbeable).distinct()
                .map { url -> if (agent != null) StreamProbe.probe(url, userAgent = agent) else StreamProbe.probe(url) }
                .firstOrNull { it != ProbeVerdict.Ok } ?: ProbeVerdict.Ok
            if (verdict == ProbeVerdict.Ok) {
                refusals.served(stream.profileId)
                return acceptVideo(videoId, stream)
            }
            log.w { "$videoId: the video link from ${stream.profileId} is no good ($verdict); trying another client" }
            skip += stream.profileId
            if (verdict == ProbeVerdict.Refused) refuse(videoId, stream.profileId)
        }
        log.i { "$videoId: no client gave a video that plays" }
        return null
    }

    private suspend fun videoStream(videoId: String, maxShortSide: Int?, ageGated: Boolean, skip: Set<String>): ExtractedStream? {
        val stream = try {
            extractor.extract(
                videoId = videoId,
                // Age-gated, or bot-checked (then the PO-token web clients are the way past), video wanted. No SABR,
                // which the player cannot open, and no client whose URLs only answer bounded ranges: mpv asks for
                // open-ended ones. HLS is fine.
                hints = ContentHints(isAgeRestricted = ageGated, wantVideo = true, maxVideoHeight = maxShortSide)
                    .withStreamCapabilities(allowHls = true, allowSabr = false, allowBoundedRange = false),
                excludedClients = skip,
                audioQuality = AudioQuality.AUTO,
                clientPlaybackNonce = generateClientPlaybackNonce(),
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            log.i { "no video stream for $videoId: ${error.message}" }
            return null
        } ?: return null
        if (stream.sabrBootstrap != null || stream.videoUrl?.startsWith("http") != true) {
            log.i { "$videoId: no video stream the player can open (SABR or audio only)" }
            return null
        }
        return stream
    }

    private fun acceptVideo(videoId: String, stream: ExtractedStream): TrailerPlaybackSource {
        val videoUrl = checkNotNull(stream.videoUrl)
        // An HLS manifest carries its own audio; an adaptive pair plays the audio beside the video.
        val manifest = videoUrl.contains(".m3u8") || videoUrl.contains("/manifest/hls")
        val audioUrl = stream.audioUrl.takeIf { !manifest && it.startsWith("http") && it != videoUrl }
        log.i {
            "$videoId: video through ${stream.clientName} (${stream.profileId}), " +
                "${stream.videoWidth ?: 0}x${stream.videoHeight ?: 0}${if (manifest) ", HLS" else ""}"
        }
        com.nuvio.app.features.preroll.StreamLoudnessBook.record(listOfNotNull(videoUrl, audioUrl), stream.loudnessDb)
        return TrailerPlaybackSource(
            videoUrl = videoUrl,
            audioUrl = audioUrl,
            headers = stream.headers,
            heightPx = listOfNotNull(stream.videoWidth, stream.videoHeight).filter { it > 0 }.minOrNull() ?: 0,
            square = StillPicture.isSquare(stream.videoWidth ?: 0, stream.videoHeight ?: 0),
        )
    }

    // ---- Audio, in BitChord's order (its StreamResolver and InnerTubeXResolver, v1.12). ----

    /** One look-up for a video at a time: whoever asks for the same waits for it. */
    private val underWay = ConcurrentHashMap<String, Deferred<TrailerPlaybackSource?>>()

    override suspend fun resolve(videoId: String): TrailerPlaybackSource? {
        val mine = resolverScope.async(start = CoroutineStart.LAZY) { find(videoId) }
        val running = underWay.putIfAbsent(videoId, mine)
        if (running != null) {
            mine.cancel()
            return running.await()
        }
        mine.invokeOnCompletion { underWay.remove(videoId, mine) }
        return mine.await()
    }

    /** What a client gave, and whether googlevideo serves it past the first megabyte. */
    private class Tried(val stream: ExtractedStream, val verdict: ProbeVerdict, val alsoRefused: Set<String> = emptySet())

    /**
     * Up to [ATTEMPTS] clients, each link tried before the player has it: a link can look right and be refused after a megabyte. A
     * refused client is left out for this song for a while. visionOS is asked by name second, or beside the first when that takes long.
     */
    private suspend fun find(videoId: String): TrailerPlaybackSource? {
        prepareSession()
        val skip = refusedFor(videoId).toMutableSet()
        return round(videoId, skip) ?: if (skip.isEmpty()) null else { startAfresh(videoId); round(videoId, HashSet()) }
    }

    private suspend fun round(videoId: String, skip: MutableSet<String>): TrailerPlaybackSource? {
        fun visionOsDue() = skip.none(::isVisionOs)
        var visionOsAsked = false
        for (attempt in 0 until ATTEMPTS) {
            // visionOS alone having nothing (it cannot pass a bot check) says nothing about the clients that were not asked yet.
            val byName = attempt > 0 && !visionOsAsked && visionOsDue()
            val tried = when {
                attempt == 0 -> firstAsk(videoId, skip) { visionOsAsked = true }
                byName -> {
                    visionOsAsked = true
                    ask(videoId, skip, VISIONOS)
                }
                else -> ask(videoId, skip)
            } ?: if (byName || (!visionOsAsked && visionOsDue())) continue else break
            skip += tried.alsoRefused
            if (tried.verdict == ProbeVerdict.Ok) {
                refusals.served(tried.stream.profileId)
                return accept(videoId, tried.stream)
            }
            log.w { "$videoId: the link from ${tried.stream.profileId} is no good (${tried.verdict}); trying another client" }
            skip += tried.stream.profileId
            if (tried.verdict == ProbeVerdict.Refused) refuse(videoId, tried.stream.profileId)
        }
        log.i { "$videoId: no client gave a stream that plays" }
        return null
    }

    /** The first ask, and visionOS beside it when nothing plays after [HEDGE_MS]; the first good link wins. */
    private suspend fun firstAsk(videoId: String, skip: Set<String>, onHedge: () -> Unit): Tried? = coroutineScope {
        val first = async { signedInFirst(videoId, skip) ?: ask(videoId, skip) }
        if (withTimeoutOrNull(HEDGE_MS) { first.join() } != null || skip.any(::isVisionOs)) return@coroutineScope first.await()
        onHedge()
        log.i { "$videoId: nothing after ${HEDGE_MS}ms; asking visionOS beside it" }
        val pending = mutableListOf(first, async { ask(videoId, skip, VISIONOS) })
        val failed = ArrayList<Tried>()
        while (pending.isNotEmpty()) {
            val (done, tried) = select<Pair<Deferred<Tried?>, Tried?>> { pending.forEach { d -> d.onAwait { d to it } } }
            pending.remove(done)
            if (tried?.verdict == ProbeVerdict.Ok) {
                pending.forEach { it.cancel() }
                return@coroutineScope tried
            }
            tried?.let(failed::add)
        }
        val lead = failed.firstOrNull() ?: return@coroutineScope null
        Tried(lead.stream, lead.verdict, failed.drop(1).mapTo(HashSet()) { it.stream.profileId })
    }

    /**
     * Signed in, a song is asked of the account's own client first; left alone, the library starts with the anonymous ones. Not when it
     * refused this song, and not for a while after it failed [SIGNED_IN_FAILURES] times in a row (a free account's links can be refused).
     */
    private suspend fun signedInFirst(videoId: String, skip: Set<String>): Tried? {
        if (innerTube.cookie.isNullOrBlank() || !BrowserPoTokens.ready || skip.any(::isSignedInClient)) return null
        if (System.currentTimeMillis() < signedInAgainAtMs) return null
        val tried = ask(videoId, skip, SIGNED_IN)
        if (tried?.verdict == ProbeVerdict.Ok) {
            signedInFailures = 0
            return tried
        }
        if (tried?.verdict == ProbeVerdict.Refused) refuse(videoId, tried.stream.profileId)
        if (++signedInFailures >= SIGNED_IN_FAILURES) {
            signedInFailures = 0
            signedInAgainAtMs = System.currentTimeMillis() + SIGNED_IN_PAUSE_MS
            log.i { "the account's client failed $SIGNED_IN_FAILURES times in a row; anonymous clients first for a while" }
        }
        return null
    }

    @Volatile private var signedInFailures = 0
    @Volatile private var signedInAgainAtMs = 0L

    /** One ask, of [client] alone when it is named, and a look at whether the link serves. */
    private suspend fun ask(videoId: String, skip: Set<String>, client: String? = null): Tried? {
        val stream = try {
            extractor.extract(
                videoId = videoId,
                hints = ContentHints(isUploaded = null, playbackClientOverrideId = client)
                    .withStreamCapabilities(allowHls = false, allowSabr = false, allowBoundedRange = true),
                excludedClients = skip,
                audioQuality = AudioQuality.AUTO,
                clientPlaybackNonce = generateClientPlaybackNonce(),
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            log.i { "no stream for $videoId${client?.let { " from $it" }.orEmpty()}: ${error.message}" }
            return null
        } ?: return null
        if (stream.sabrBootstrap != null) {
            log.i { "$videoId only offers SABR, which the player cannot open" }
            return null
        }
        val agent = stream.headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
        val verdict = if (agent != null) StreamProbe.probe(stream.audioUrl, userAgent = agent) else StreamProbe.probe(stream.audioUrl)
        return Tried(stream, verdict)
    }

    private fun accept(videoId: String, stream: ExtractedStream): TrailerPlaybackSource {
        log.i {
            "$videoId: ${stream.clientName} (${stream.profileId}), ${(stream.bitrate ?: 0) / 1000} kbps, " +
                "loudness ${stream.loudnessDb?.let { "$it dB" } ?: "not given"}"
        }
        // fork:loudness - YouTube's loudness figure for the stream, so the player plans its gain from it (it was dropped
        // here, and every track opened this way started from a guess and was corrected part way in).
        com.nuvio.app.features.preroll.StreamLoudnessBook.record(listOf(stream.audioUrl), stream.loudnessDb)
        return TrailerPlaybackSource(videoUrl = stream.audioUrl, headers = stream.headers)
    }

    /** Clients whose link was refused, by song, and until when they are left out for it. */
    private val refused = ConcurrentHashMap<String, ConcurrentHashMap<String, Long>>()

    /** The same for every song: see [ClientRefusals]. */
    private val refusals = ClientRefusals()

    private fun refuse(videoId: String, profileId: String) {
        refusals.refused(profileId, System.currentTimeMillis())
        if (refused.size > REMEMBERED) refused.clear()
        refused.getOrPut(videoId) { ConcurrentHashMap() }[profileId] = System.currentTimeMillis() + REFUSED_MS
    }

    private fun refusedFor(videoId: String): Set<String> {
        val now = System.currentTimeMillis()
        return refused[videoId]?.also { of -> of.entries.removeAll { it.value <= now } }?.keys?.toSet().orEmpty() + refusals.leftOut(now)
    }

    private fun isVisionOs(profileId: String) = profileId.startsWith(VISIONOS)
    private fun isSignedInClient(profileId: String) = profileId == SIGNED_IN || profileId.startsWith("${SIGNED_IN}__")

    private val warmed = java.util.concurrent.atomic.AtomicBoolean(false)

    override fun warm() {
        if (!warmed.compareAndSet(false, true)) return
        resolverScope.launch {
            val started = System.currentTimeMillis()
            try {
                prepareSession()
                extractor.prewarm()
                log.i { "warmed in ${System.currentTimeMillis() - started}ms" }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                log.i { "warming failed: ${error.message}" }
            }
        }
    }

    private const val ATTEMPTS = 4
    private const val HEDGE_MS = 1_500L
    private const val VISIONOS = "VISIONOS_0_1"
    private const val SIGNED_IN = "WEB_REMIX"
    private const val SIGNED_IN_FAILURES = 3
    private const val SIGNED_IN_PAUSE_MS = 30 * 60_000L
    private const val REFUSED_MS = 60_000L
    private const val AFRESH_MS = 400L
    private const val REMEMBERED = 64
}
