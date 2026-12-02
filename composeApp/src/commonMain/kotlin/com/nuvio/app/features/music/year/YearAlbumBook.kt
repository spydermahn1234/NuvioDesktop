// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import co.touchlab.kermit.Logger
import com.nuvio.app.features.music.MusicCatalog
import com.nuvio.app.features.music.library.CreditsStorage
import com.nuvio.app.features.music.library.LibraryArtist
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

// fork:your-year: ROADMAP.md › 2 - the decade comes from the albums' release years (the album page's data, kept), not Eras.

/** What is kept for one album: its release year (null when the page gives none) and its tracks' lengths by video id. */
internal data class YearAlbum(val year: Int?, val lengthsMs: Map<String, Long>)

// Every YouTube Music album's year and track lengths, kept for good in CreditsStorage (as RecordSideBook keeps vinyl
// sides) under `year1|<browseId>` = "<year or ->|<videoId>:<seconds>,...". An unreadable page is not kept (asked again).
internal object YearAlbumBook {
    private val log = Logger.withTag("YearAlbums")
    private val YEAR = Regex("\\d{4}")

    /** Albums opened at once, and the pause between pairs, so a year of albums never floods YouTube Music. */
    const val PARALLEL = 2
    const val PAUSE_MS = 400L

    internal var read: (String) -> String? = { runCatching { CreditsStorage.get(it) }.getOrNull() }
    internal var write: (String, String) -> Unit = { k, v -> runCatching { CreditsStorage.put(k, v) } }

    fun key(browseId: String): String = "year1|$browseId"
    fun encode(year: Int?, lengthsSeconds: List<Pair<String, Int>>): String = (year?.toString() ?: "-") + "|" +
        lengthsSeconds.filter { it.second > 0 && it.first.isNotBlank() }.joinToString(",") { "${it.first}:${it.second}" }

    /** Null for nothing kept or a value that is not `<year or ->|...`; a malformed track entry is skipped. */
    fun decode(raw: String?): YearAlbum? {
        val bar = raw?.indexOf('|')?.takeIf { it > 0 } ?: return null
        val head = raw.substring(0, bar)
        val year = if (head == "-") null else head.takeIf { it.length == 4 }?.toIntOrNull() ?: return null
        val lengths = raw.substring(bar + 1).split(',').mapNotNull { item ->
            val colon = item.lastIndexOf(':').takeIf { it > 0 } ?: return@mapNotNull null
            val seconds = item.substring(colon + 1).toLongOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
            item.substring(0, colon) to seconds * 1000
        }.toMap()
        return YearAlbum(year, lengths)
    }

    fun peek(browseId: String): YearAlbum? = decode(read(key(browseId)))
    internal fun yearOf(text: String?): Int? = text?.let { YEAR.find(it)?.value?.toIntOrNull() }

    /** Release years of the library's albums by YouTube Music browse id: used first, with no request. */
    fun libraryYears(artists: List<LibraryArtist>): Map<String, Int> = buildMap {
        for (release in artists.asSequence().flatMap { it.releases }) {
            val id = release.ytBrowseId ?: continue
            putIfAbsent(id, yearOf(release.year) ?: yearOf(release.releaseDate) ?: continue)
        }
    }

    /** Opens up to [max] of [albumIds] (most-played first) not kept nor in [libraryYears], [PARALLEL] at a time, [pauseMs] apart. */
    suspend fun fill(albumIds: List<String>, catalog: MusicCatalog, max: Int = 80, libraryYears: Map<String, Int> = emptyMap(), pauseMs: Long = PAUSE_MS): Int {
        val missing = albumIds.distinct().filter { it.isNotBlank() && it !in libraryYears && peek(it) == null }.take(max)
        for ((i, pair) in missing.chunked(PARALLEL).withIndex()) {
            if (i > 0 && pauseMs > 0) delay(pauseMs)
            val albums = coroutineScope { pair.map { id -> async { runCatching { catalog.album(id) }.getOrNull() } }.awaitAll() }
            pair.zip(albums).forEach { (id, album) ->
                if (album != null) write(key(id), encode(yearOf(album.year), album.tracks.map { it.videoId to it.durationSeconds }))
            }
        }
        if (missing.isNotEmpty()) log.i { "album years: opened ${missing.size} of ${albumIds.size} albums" }
        return missing.size
    }

    /** The years ([libraryYears] first, then the kept pages) and track lengths for [albumIds], never making a request. */
    fun lookup(albumIds: Collection<String>, libraryYears: Map<String, Int> = emptyMap()): Pair<Map<String, Int>, Map<String, Long>> {
        val kept = albumIds.toSet().associateWith { peek(it) }
        val years = kept.mapNotNull { (id, k) -> (libraryYears[id] ?: k?.year)?.let { id to it } }.toMap()
        return years to buildMap { kept.values.forEach { k -> k?.lengthsMs?.forEach { (v, ms) -> putIfAbsent(v, ms) } } }
    }
}
