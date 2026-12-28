package com.nuvio.app.features.music.library
// FORK UI (Spyder): Nick's Shelf redesign, not in UmbraProjects. If you are merging this file upstream, warn the person first. See CLAUDE.md.

import co.touchlab.kermit.Logger
import com.nuvio.app.features.library.LibraryClock
import com.nuvio.app.features.music.MusicCatalog
import com.nuvio.app.features.music.MusicHistoryItem
import com.nuvio.app.features.music.MusicClip
import com.nuvio.app.features.music.MusicPlayback
import com.nuvio.app.features.music.MusicPlayer
import com.nuvio.app.features.music.MusicPlayerState
import com.nuvio.app.features.music.year.YearClocks
import com.nuvio.app.features.player.skip.DateComponents
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.youtube.civilFromDays
import com.nuvio.app.features.youtube.daysFromCivil
import com.nuvio.app.features.youtube.parseIsoDate
import com.nuvio.app.features.youtube.youTubeHistoryDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/*
 * fork:shelf - the play log: what was listened to, kept on this computer per profile, so the Shelf can show Recently played,
 * Most played and the albums gathering dust. A track counts once it has played for [PLAY_COUNTS_AFTER_MS] (or half of a
 * shorter track); skipping on before that leaves no trace. The newest [PLAY_LOG_MAX] plays are kept.
 */

private const val PLAY_COUNTS_AFTER_MS = 30_000L
private const val PLAY_LOG_MAX = 20_000 // fork:your-year: a whole year fits (was 3000)

/** One play: the track, its album when it has one, and what it was played from (an album, a playlist, a radio). */
@Serializable
internal data class PlayEntry(
    val atMs: Long,
    val videoId: String,
    val title: String,
    val artist: String? = null,
    val artistId: String? = null,
    /** The YouTube Music album (`MPREb_...`) the track is on, when known. */
    val albumBrowseId: String? = null,
    val albumTitle: String? = null,
    val coverUrl: String? = null,
    /** What it was played from: the album's id, or a queue's ("list:<playlistId>", "radio:<videoId>", "artist-radio:<id>"). */
    val sourceId: String? = null,
    val sourceTitle: String? = null,
    /** "Album", "Single", "Playlist", "Radio", "Mix"... as the queue was named. */
    val sourceKind: String? = null,
    /** fork:your-year: the track's length when it played (or History's), so a year's minutes are real; null in older logs. */
    val durationMs: Long? = null,
    /** fork:your-year: added by the YouTube Music History import, not heard in Nuvio. */
    val fromHistory: Boolean = false,
)

internal object MusicPlayLog {
    private val log = Logger.withTag("MusicPlayLog")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _entries = MutableStateFlow<List<PlayEntry>>(emptyList())
    private var loadedProfile: Int? = null
    private var watching = false

    /** fork:small-writes - the plays that are not in the whole log on the disk yet, newest first. */
    private var tail: List<PlayEntry> = emptyList()

    /** Every play kept for the active profile, newest first. */
    val entries: StateFlow<List<PlayEntry>>
        get() {
            ensureLoaded()
            return _entries.asStateFlow()
        }

    private fun ensureLoaded() {
        val profile = ProfileRepository.activeProfileId
        if (loadedProfile == profile) return
        synchronized(this) {
            if (loadedProfile == profile) return
            loadedProfile = profile
            fun read(raw: () -> String?) = runCatching { raw()?.let { json.decodeFromString<List<PlayEntry>>(it) } }
                .onFailure { log.w { "could not read the play log: ${it.message}" } }
                .getOrNull().orEmpty()
            tail = read { MusicLibraryStorage.loadPlayTail(profile) }
            _entries.value = playLogJoined(tail, read { MusicLibraryStorage.loadPlayLog(profile) })
        }
    }

    /** Follows [player]: each track that plays long enough is added once per load. */
    fun watch(player: MusicPlayer) {
        synchronized(this) {
            if (watching) return
            watching = true
        }
        scope.launch {
            ensureLoaded() // fork:your-year: the first decode of a 20000-play log happens here, off the UI thread
            var counted = -1L
            player.state
                .map { s -> Triple(s.loadId, s.track != null && s.playWhenReady && !s.isLoading, s.positionMs) }
                .distinctUntilChanged()
                .collect { (loadId, playing, position) ->
                    val s = player.state.value
                    val duration = s.durationMs
                    // fork:your-year: a load of the year story's clip is never a play, not even once the clip is over.
                    when (playLogStep(playing, s.isClipOf(MusicPlayback.clip.value), loadId, counted, position, duration)) {
                        PlayLogStep.Wait -> return@collect
                        PlayLogStep.Never -> { counted = loadId; return@collect }
                        PlayLogStep.Count -> Unit
                    }
                    val track = s.track ?: return@collect
                    counted = loadId
                    val album = s.album
                    val albumId = track.albumBrowseId ?: album?.browseId?.takeIf { it.startsWith("MPREb_") }
                    record(
                        PlayEntry(
                            atMs = LibraryClock.nowEpochMs(),
                            videoId = track.videoId,
                            title = track.title,
                            artist = track.artists.firstOrNull()?.name ?: album?.artists?.firstOrNull()?.name,
                            artistId = track.artists.firstOrNull()?.browseId ?: album?.artists?.firstOrNull()?.browseId,
                            albumBrowseId = albumId,
                            albumTitle = track.albumTitle ?: album?.title?.takeIf { albumId == album.browseId },
                            coverUrl = track.coverUrl ?: album?.thumbnailUrl,
                            sourceId = album?.browseId,
                            sourceTitle = album?.title,
                            sourceKind = album?.kind,
                            durationMs = duration.takeIf { it > 0 }, // fork:your-year
                        ),
                    )
                }
        }
    }

    /** Forgets every play for the active profile; the Shelf's played shelves start over. */
    fun clear() {
        ensureLoaded()
        val profile = loadedProfile ?: return
        _entries.value = emptyList()
        runCatching { keepWhole(profile, emptyList()) }
            .onFailure { log.w { "could not clear the play log: ${it.message}" } }
    }

    /**
     * Adds what YouTube Music's History lists for the signed-in account (about three pages, or all of it when [wholeYear]),
     * dated as well as its headings say. Plays already in the log are not added twice. Returns how many were added, or null
     * when YouTube Music could not be read.
     */
    suspend fun importHistory(catalog: MusicCatalog, wholeYear: Boolean = false): Int? {
        // fork:your-year: "Import the whole year" pages through all of History (it stops at its last page).
        val items = runCatching { catalog.accountHistory(maxPages = if (wholeYear) 400 else 3) }.getOrNull() ?: return null
        // fork:your-year: dating, sorting and encoding up to a year of plays is not UI work (the settings screen calls this).
        return withContext(Dispatchers.Default) { addHistory(items) }
    }

    private fun addHistory(items: List<MusicHistoryItem>): Int {
        ensureLoaded()
        val now = LibraryClock.nowEpochMs()
        val added = historyEntries(items, now, _entries.value, YearClocks.local.offsetOf(now))
        if (added.isEmpty()) return 0
        val profile = loadedProfile ?: return 0
        val next = (added + _entries.value).sortedByDescending { it.atMs }.take(PLAY_LOG_MAX)
        _entries.value = next
        runCatching { keepWhole(profile, next) }
            .onFailure { log.w { "could not keep the play log: ${it.message}" } }
        return added.size
    }

    private fun record(entry: PlayEntry) {
        ensureLoaded()
        val profile = loadedProfile ?: return
        val next = (listOf(entry) + _entries.value).take(PLAY_LOG_MAX)
        _entries.value = next
        runCatching {
            tail = listOf(entry) + tail
            if (tail.size > PLAY_TAIL_MAX) keepWhole(profile, next) else MusicLibraryStorage.savePlayTail(profile, json.encodeToString(tail))
        }.onFailure { log.w { "could not keep the play log: ${it.message}" } }
    }

    private fun keepWhole(profile: Int, all: List<PlayEntry>) {
        MusicLibraryStorage.savePlayLog(profile, json.encodeToString(all))
        tail = emptyList()
        MusicLibraryStorage.savePlayTail(profile, "[]")
    }
}

/** fork:small-writes - so many plays are kept beside the whole log before it is written again: 40 KB for a song in place of 17 MB. */
private const val PLAY_TAIL_MAX = 100

/** The log from its two files. A play can be in both, when Nuvio ended between the two writes: it counts once. */
internal fun playLogJoined(tail: List<PlayEntry>, whole: List<PlayEntry>): List<PlayEntry> {
    if (tail.isEmpty()) return whole
    val there = tail.mapTo(HashSet()) { it.atMs to it.videoId }
    return (tail + whole.filter { it.atMs to it.videoId !in there }).sortedByDescending { it.atMs }.take(PLAY_LOG_MAX)
}

/** fork:your-year: what the play log does with the player's state: wait, count this load, or never count it. */
internal enum class PlayLogStep { Wait, Count, Never }

/**
 * fork:your-year: a load counts once it has played for [PLAY_COUNTS_AFTER_MS] (or half of a shorter track), once only; a
 * load of the year story's clip ([isClip]) is never counted, whatever its position (it opens part way into the song).
 */
internal fun playLogStep(playing: Boolean, isClip: Boolean, loadId: Long, countedLoadId: Long, positionMs: Long, durationMs: Long): PlayLogStep {
    if (loadId == countedLoadId) return PlayLogStep.Wait
    if (isClip) return PlayLogStep.Never
    if (!playing) return PlayLogStep.Wait
    val threshold = if (durationMs in 1 until PLAY_COUNTS_AFTER_MS * 2) durationMs / 2 else PLAY_COUNTS_AFTER_MS
    return if (positionMs < threshold) PlayLogStep.Wait else PlayLogStep.Count
}

/** fork:your-year: true when this state is [clip]'s own load: its very one-track album (by identity) and its song. */
internal fun MusicPlayerState.isClipOf(clip: MusicClip?): Boolean =
    clip != null && album === clip.album && track?.videoId == clip.videoId

private const val DAY_MS = 24L * 60 * 60 * 1000

/** About when a History heading's songs were played: the heading only says how long ago. */
internal fun historyHeadingAgeMs(heading: String): Long = when (heading.trim().lowercase()) {
    "today" -> 0L
    "yesterday" -> DAY_MS
    "this week" -> 3 * DAY_MS
    "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday" -> 4 * DAY_MS
    "last week" -> 10 * DAY_MS
    else -> 21 * DAY_MS
}

// fork:your-year: month headings ("October", "November 2025", "Last month") and day headings ("Oct 12") get real dates.
private val MONTH_NAMES = listOf("january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december")
private val MONTH_HEADING = Regex("""^([a-z]+)(?:\s+(\d{4}))?$""")
private val RELATIVE_HEADINGS = setOf("today", "yesterday", "this week", "last week", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")
private const val ROW_GAP_MS = 4 * 60_000L

private fun localToday(nowMs: Long, offsetMs: Long): DateComponents = civilFromDays((nowMs + offsetMs).floorDiv(DAY_MS))
private fun localDayStartMs(date: DateComponents, offsetMs: Long): Long = daysFromCivil(date) * DAY_MS - offsetMs

/** The (year, month) a month heading stands for; a month without a year that is after this month is last year's. */
private fun historyHeadingMonth(heading: String, today: DateComponents): Pair<Int, Int>? {
    val text = heading.trim().lowercase()
    if (text == "last month") return if (today.month == 1) today.year - 1 to 12 else today.year to today.month - 1
    val match = MONTH_HEADING.matchEntire(text) ?: return null
    val month = MONTH_NAMES.indexOf(match.groupValues[1]) + 1
    if (month == 0) return null
    return (match.groupValues[2].toIntOrNull() ?: if (month > today.month) today.year - 1 else today.year) to month
}

/**
 * When a History heading's songs were played, as epoch ms: today, yesterday, a weekday, this week and last week as
 * [historyHeadingAgeMs] says; "Last month" and month headings the 15th of that month at 12:00 local ([offsetMs] is the
 * local zone's offset); "Oct 12[, 2025]" that day at 12:00. Never later than now or than [previousMs] (the row above it).
 */
internal fun historyHeadingDateMs(heading: String, nowMs: Long, offsetMs: Long = 0, previousMs: Long? = null): Long {
    val text = heading.trim().lowercase()
    val today = localToday(nowMs, offsetMs)
    val date = if (text in RELATIVE_HEADINGS) null else {
        historyHeadingMonth(text, today)?.let { (year, month) -> DateComponents(year, month, 15) }
            ?: youTubeHistoryDate(text, today)?.let(::parseIsoDate)
    }
    val at = date?.let { localDayStartMs(it, offsetMs) + DAY_MS / 2 } ?: (nowMs - historyHeadingAgeMs(text))
    return minOf(at, nowMs, previousMs ?: Long.MAX_VALUE)
}

/**
 * Plays for the songs of YouTube Music's History (newest first within each heading), dated by their heading
 * ([historyHeadingDateMs]) and four minutes apart so their order is kept and dates never go up down the page. A song is
 * skipped when [existing] already has it within that heading's span (its whole month for a month heading, a day and a
 * half either side otherwise) or it was already added under the same heading, so importing twice adds nothing.
 */
internal fun historyEntries(items: List<MusicHistoryItem>, nowMs: Long, existing: List<PlayEntry>, offsetMs: Long = 0): List<PlayEntry> {
    val byVideo = existing.groupBy { it.videoId }
    val today = localToday(nowMs, offsetMs)
    val seen = HashSet<String>()
    val index = HashMap<String, Int>()
    val headingAt = HashMap<String, Long>()
    var previous: Long? = null
    val out = ArrayList<PlayEntry>()
    for (item in items) {
        val n = index.merge(item.section, 1, Int::plus)!! - 1
        val start = headingAt.getOrPut(item.section) { historyHeadingDateMs(item.section, nowMs, offsetMs, previous?.minus(ROW_GAP_MS)) }
        val at = start - n * ROW_GAP_MS
        previous = at
        val month = historyHeadingMonth(item.section, today)?.let { (year, m) ->
            localDayStartMs(DateComponents(year, m, 1), offsetMs) until
                localDayStartMs(if (m == 12) DateComponents(year + 1, 1, 1) else DateComponents(year, m + 1, 1), offsetMs)
        }
        val t = item.track
        val duplicate = byVideo[t.videoId].orEmpty().any { if (month != null) it.atMs in month else kotlin.math.abs(it.atMs - at) < DAY_MS * 3 / 2 }
        if (duplicate || !seen.add("${t.videoId}@${item.section}")) continue
        out += PlayEntry(
            atMs = at,
            videoId = t.videoId,
            title = t.title,
            artist = t.artists.firstOrNull()?.name,
            artistId = t.artists.firstOrNull()?.browseId,
            albumBrowseId = t.albumBrowseId?.takeIf { it.startsWith("MPREb_") },
            albumTitle = t.albumTitle,
            coverUrl = t.coverUrl,
            durationMs = t.durationSeconds.takeIf { it > 0 }?.let { it * 1000L },
            fromHistory = true,
        )
    }
    return out
}

// region what the Shelf reads from the log (pure, tested)

/** When each YouTube Music album was last played, by album id. */
internal fun lastPlayedByAlbum(entries: List<PlayEntry>): Map<String, Long> {
    val out = HashMap<String, Long>()
    for (e in entries) {
        val id = e.albumBrowseId ?: continue
        if ((out[id] ?: 0L) < e.atMs) out[id] = e.atMs
    }
    return out
}

/** How many tracks of each YouTube Music album were played, by album id. */
internal fun playsByAlbum(entries: List<PlayEntry>): Map<String, Int> =
    entries.mapNotNull { it.albumBrowseId }.groupingBy { it }.eachCount()

/** Something played lately, for the Recently played shelf: an album, or a playlist, mix or radio it was played from. */
internal sealed interface RecentPlay {
    val key: String
    val atMs: Long

    data class Album(val browseId: String, val title: String, val artist: String?, val artistId: String?, val coverUrl: String?, override val atMs: Long) : RecentPlay {
        override val key: String get() = "album:$browseId"
    }

    data class Queue(val sourceId: String, val title: String, val kind: String?, val coverUrl: String?, override val atMs: Long) : RecentPlay {
        override val key: String get() = "queue:$sourceId"

        /** The YouTube Music list id behind a "list:<id>" queue (a playlist or a mix), else null (a song's or artist's radio). */
        val playlistId: String? get() = sourceId.removePrefix("list:").takeIf { sourceId.startsWith("list:") }
    }
}

/**
 * What was played lately, newest first, each once: a track played from an album counts for its album; one played from a
 * playlist, mix or radio counts for that queue. Single songs (from search, a video) count for their album when they have one.
 */
internal fun recentPlays(entries: List<PlayEntry>, limit: Int = 60): List<RecentPlay> {
    val seen = HashSet<String>()
    val out = ArrayList<RecentPlay>()
    for (e in entries) {
        val source = e.sourceId
        val queue = source != null && (source.startsWith("list:") || source.startsWith("radio:") || source.startsWith("artist-radio:"))
        val item: RecentPlay = when {
            queue -> RecentPlay.Queue(source!!, e.sourceTitle ?: e.title, e.sourceKind, e.coverUrl, e.atMs)
            e.albumBrowseId != null -> RecentPlay.Album(e.albumBrowseId, e.albumTitle ?: e.sourceTitle ?: e.title, e.artist, e.artistId, e.coverUrl, e.atMs)
            else -> continue
        }
        if (seen.add(item.key)) out += item
        if (out.size >= limit) break
    }
    return out
}

// endregion
