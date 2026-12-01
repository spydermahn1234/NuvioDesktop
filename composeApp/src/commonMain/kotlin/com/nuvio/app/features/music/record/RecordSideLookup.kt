// FORK (Spyder): Nick's Side A, side B, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.record

import co.touchlab.kermit.Logger
import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.library.CreditsStorage
import com.nuvio.app.features.music.library.MusicBrainzClient
import com.nuvio.app.features.music.library.songKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.time.Clock

// fork:side-a-side-b - a vinyl release's sides from MusicBrainz, read the same way as parseMbTrackCredits in library/TrackCredits.kt.

private val SIDES_JSON = Json { ignoreUnknownKeys = true }

private fun JsonElement?.obj() = this as? JsonObject
private fun JsonElement?.arr() = this as? JsonArray
private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.trim()?.takeIf { it.isNotEmpty() }

/** The id of the first release in a MusicBrainz release search with a medium whose format names vinyl; null when none. */
internal fun parseMbVinylSearchId(body: String): String? =
    runCatching { SIDES_JSON.parseToJsonElement(body) }.getOrNull().obj()?.get("releases").arr().orEmpty()
        .mapNotNull { it.obj() }
        .firstOrNull { release ->
            release["media"].arr().orEmpty().any { it.obj()?.text("format")?.contains("Vinyl", ignoreCase = true) == true }
        }?.text("id")

/**
 * Every track of a MusicBrainz release (`inc=recordings`), in order across media: the letter its number starts with
 * ("B3" -> 'B'; null for "3"), the medium's position (1 for the first LP), its title and length.
 */
internal fun parseMbVinylTracks(body: String): List<MbVinylTrack> {
    val release = runCatching { SIDES_JSON.parseToJsonElement(body) }.getOrNull().obj() ?: return emptyList()
    val out = ArrayList<MbVinylTrack>()
    release["media"].arr().orEmpty().mapNotNull { it.obj() }.forEachIndexed { i, medium ->
        val position = (medium["position"] as? JsonPrimitive)?.intOrNull ?: (i + 1)
        for (track in medium["tracks"].arr().orEmpty().mapNotNull { it.obj() }) {
            val letter = track.text("number")?.takeWhile { it.isLetter() }?.firstOrNull()?.uppercaseChar()
            val title = track.text("title") ?: track["recording"].obj()?.text("title") ?: ""
            val length = (track["length"] as? JsonPrimitive)?.longOrNull
                ?: (track["recording"].obj()?.get("length") as? JsonPrimitive)?.longOrNull
            out += MbVinylTrack(letter, position, title, length)
        }
    }
    return out
}

@Serializable
internal data class KeptVinylTrack(val s: String? = null, val m: Int = 1, val t: String = "", val l: Long? = null)

/** What is kept for an album: when it was asked ([at]), whether a vinyl release was [found], and its tracks. */
@Serializable
internal data class KeptSides(val at: Long = 0L, val found: Boolean = false, val tracks: List<KeptVinylTrack> = emptyList())

/** How long a "MusicBrainz has no vinyl release" answer is kept before asking again. */
internal const val SIDES_NONE_TTL_MS = 30L * 24 * 3_600_000

/**
 * fork:side-a-side-b - every album's vinyl sides from MusicBrainz, kept in [CreditsStorage] under "sides1|artist|album":
 * a vinyl track list for good, a "none" for 30 days, a failure not at all (so it is asked again). [sides] always answers,
 * with [RecordSideRules.split] when there is no vinyl release, it can't be matched, or MusicBrainz is slow or unreachable.
 */
internal object RecordSideBook {
    private val log = Logger.withTag("RecordSides")
    private val lock = Mutex()

    /** The clock, in epoch ms; a test can swap it. */
    internal var now: () -> Long = { Clock.System.now().toEpochMilliseconds() }

    internal fun key(artist: String, album: String): String = "sides1|${songKey(artist)}|${songKey(album)}"

    private fun decode(raw: String?): KeptSides? = raw?.let { runCatching { SIDES_JSON.decodeFromString(KeptSides.serializer(), it) }.getOrNull() }

    private fun fresh(k: KeptSides?): KeptSides? = k?.takeIf { it.found || now() - it.at < SIDES_NONE_TTL_MS }

    private fun KeptSides.vinyl(): List<MbVinylTrack>? =
        if (!found) null else tracks.map { MbVinylTrack(it.s?.firstOrNull(), it.m, it.t, it.l) }

    /**
     * What is kept for the album, never making a request: null when nothing (or a stale "none") is kept, an empty list for a
     * kept "no vinyl release", else the vinyl tracks.
     */
    fun peek(artist: String, album: String): List<MbVinylTrack>? =
        fresh(decode(runCatching { CreditsStorage.get(key(artist, album)) }.getOrNull()))?.let { it.vinyl() ?: emptyList() }

    /** The album's sides: from its vinyl release when one is kept or found within [timeoutMs], else [RecordSideRules.split]. */
    suspend fun sides(album: MusicAlbum, timeoutMs: Long = 4_000): RecordSides {
        val artist = album.artists.firstOrNull()?.name.orEmpty()
        if (artist.isBlank() || album.title.isBlank()) return RecordSideRules.split(album.tracks)
        val vinyl = withTimeoutOrNull(timeoutMs) { lookup(artist, album.title) }
        return RecordSideRules.sidesFor(vinyl?.takeIf { it.isNotEmpty() }, album.tracks)
    }

    private suspend fun lookup(artist: String, album: String): List<MbVinylTrack>? = lock.withLock {
        peek(artist, album)?.let { return@withLock it }
        val answer: String? = try {
            MusicBrainzClient.vinylRelease(artist, album)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            log.w { "sides for $artist - $album: ${error.message}" }
            null
        }
        val body = answer ?: run {
            log.w { "sides for $artist - $album: MusicBrainz could not be reached" }
            return@withLock null
        }
        val tracks = if (body.isEmpty()) emptyList() else parseMbVinylTracks(body)
        val kept = KeptSides(at = now(), found = tracks.isNotEmpty(), tracks = tracks.map { KeptVinylTrack(it.sideLetter?.toString(), it.medium, it.title, it.lengthMs) })
        runCatching { CreditsStorage.put(key(artist, album), SIDES_JSON.encodeToString(KeptSides.serializer(), kept)) }
        log.i { "sides for $artist - $album: ${if (kept.found) "${tracks.size} vinyl tracks" else "no vinyl release"}" }
        tracks
    }
}
