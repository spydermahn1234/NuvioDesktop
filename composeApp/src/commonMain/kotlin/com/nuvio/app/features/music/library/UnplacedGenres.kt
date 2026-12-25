package com.nuvio.app.features.music.library

/**
 * Artists no source has genres for, and the genre picker's logic ([GenrePickerPanel]), as pure data (no Compose, so it is
 * unit-tested). Written for the Constellation view, which is retired; the artist room's genre picker and the library's
 * tag look-ups still use it.
 *
 *  - Backoff: a completed look-up that finds no genres or tags is remembered ([LibraryArtist.tagMisses],
 *    [LibraryArtist.tagsCheckedAtEpochMs]) and the tray stops offering a retry for 3, then 7, then 14 days. A look-up
 *    that never reached MusicBrainz (an outage) is not a miss.
 *  - Choice: the person can give an artist genres by hand ([parseGenreInput], stored in [LibraryArtist.manualGenres]).
 *    [genreChoices] lists the genres already on the map to pick from.
 *  - Suggestion: [suggestGenres] guesses from what the library already knows (the artist's releases, the ladder it was
 *    found through, artists it shares a release title with). It only suggests; nothing is applied without a tap.
 */

private const val DAY_MS = 24L * 60 * 60 * 1000

/** Days to wait after the first, second and every later empty look-up. */
internal val TAG_RETRY_DAYS: List<Long> = listOf(3L, 7L, 14L)

/** How long a retry is withheld after [misses] empty look-ups: 0 for none, then 3, 7 and 14 days (14 from then on). */
internal fun tagRetryDelayMs(misses: Int): Long =
    if (misses <= 0) 0L else TAG_RETRY_DAYS[(misses - 1).coerceAtMost(TAG_RETRY_DAYS.lastIndex)] * DAY_MS

/** True when the look-up itself found genres, tags, style or mood (the person's own choice does not count here). */
internal fun LibraryArtist.hasLookedUpGenres(): Boolean = tagProfile(genres, tags, mood, style).isNotEmpty()

/** Milliseconds until a retry is offered again; 0 when it can be tried now. Never more than one full delay, so a clock set back cannot lock it. */
internal fun LibraryArtist.retryTagsInMs(nowEpochMs: Long): Long {
    if (tagMisses <= 0 || hasLookedUpGenres()) return 0L
    val delay = tagRetryDelayMs(tagMisses)
    return (tagsCheckedAtEpochMs + delay - nowEpochMs).coerceIn(0L, delay)
}

internal fun LibraryArtist.canRetryTags(nowEpochMs: Long): Boolean = retryTagsInMs(nowEpochMs) == 0L

/** A look-up that reached MusicBrainz (or proved a namesake) says something real about the artist; one that did not may only be an outage. */
internal fun LibraryArtist.lookupWasReliable(): Boolean = channelMismatch || "MusicBrainz" in sources

/**
 * The artist after a look-up has finished: a miss is recorded when it found nothing and was [reliable] (the fresh look-up's
 * own [lookupWasReliable], not the stored artist's merged sources), and not again while an earlier miss is still being
 * waited out; finding something clears the record. Anything else leaves it as it was.
 */
internal fun LibraryArtist.withTagCheck(nowEpochMs: Long, reliable: Boolean): LibraryArtist = when {
    hasLookedUpGenres() ->
        if (tagMisses == 0 && tagsCheckedAtEpochMs == 0L) this else copy(tagMisses = 0, tagsCheckedAtEpochMs = 0L)
    !reliable -> this
    tagMisses > 0 && !canRetryTags(nowEpochMs) -> this
    else -> copy(tagMisses = tagMisses + 1, tagsCheckedAtEpochMs = nowEpochMs)
}

private const val MAX_MANUAL_GENRES = 3

/** Genres typed or picked by the person: comma or semicolon separated, cleaned to the library's spelling, at most three. */
internal fun parseGenreInput(text: String): List<String> =
    text.split(',', ';').mapNotNull { canonicalGenre(it.trim().takeIf(String::isNotEmpty) ?: return@mapNotNull null) }
        .distinctBy(::genreKey)
        .take(MAX_MANUAL_GENRES)

/** [current] with [genre] added (the person's pick leads); a genre already there moves to the front. */
internal fun withManualGenre(current: List<String>, genre: String): List<String> {
    val name = canonicalGenre(genre) ?: return current
    return (listOf(name) + current).distinctBy(::genreKey).take(MAX_MANUAL_GENRES)
}

/** [current] with the genres typed in [text] added in front (see [parseGenreInput]); unchanged when the text names none. */
internal fun withManualGenres(current: List<String>, text: String): List<String> =
    parseGenreInput(text).asReversed().fold(current) { acc, genre -> withManualGenre(acc, genre) }
