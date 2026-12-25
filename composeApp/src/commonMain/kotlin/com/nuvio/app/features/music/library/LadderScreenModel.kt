package com.nuvio.app.features.music.library

import kotlinx.serialization.Serializable

/**
 * Ladder phase 5: what the search card offers and what the ladder screen shows, as pure data (no Compose, so it is
 * unit-tested). The screen itself is MusicLadderScreen.kt.
 *
 * [ladderOffers] turns the Music tab's query into buttons; [loadLadder] turns a button into a [LadderState] through
 * the same sources the earlier phases use, passed in so the whole path runs without a network.
 */

@Serializable
internal sealed interface LadderRequest {
    /** A ladder into a genre the person typed ("shoegaze"). */
    @Serializable
    data class Genre(val genre: String) : LadderRequest

    /** A ladder into ([LadderMode.Into]) or out from ([LadderMode.OutFrom]) an artist. */
    @Serializable
    data class Artist(
        val name: String,
        val mode: LadderMode,
        /** Out-from only: the genre to lead into; null lets the artist's own genres decide. */
        val destination: String? = null,
    ) : LadderRequest

    /**
     * Phase 10: a ladder into the sound of ([LadderMode.Into]) or out from ([LadderMode.OutFrom]) one record. [year] is
     * the search result's year, when it had one.
     */
    @Serializable
    data class Album(
        val title: String,
        val artist: String,
        val year: String? = null,
        val mode: LadderMode = LadderMode.Into,
        val destination: String? = null,
    ) : LadderRequest
}

/** The first album result, as the search card needs it: what it is called, who made it, and its year. */
internal data class LadderAlbumRef(val title: String, val artist: String, val year: String? = null)

internal data class LadderOffer(val label: String, val request: LadderRequest)

private fun String.capitalised(): String = replaceFirstChar { it.uppercase() }

/**
 * The buttons for the first result row. A query that is a known genre gives one ("Ladder into Shoegaze"). Otherwise,
 * when the first artist result is known, two: "Similar" (climb into X) and "Opposite" (climb out from X). The pills sit
 * beside the search box over the first result, so they name the direction only. Nothing for a short or blank query.
 * Phase 10: on the Albums tab, [firstAlbum] (the first result) gives the same two for that record.
 */
internal fun ladderOffers(query: String, firstArtistName: String?, firstAlbum: LadderAlbumRef? = null): List<LadderOffer> {
    val text = query.trim()
    if (text.length < 2) return emptyList()
    if (isKnownGenre(text)) {
        val genre = canonicalGenre(text) ?: return emptyList()
        return listOf(LadderOffer("Ladder into ${genre.capitalised()}", LadderRequest.Genre(genre)))
    }
    val record = firstAlbum?.takeIf { it.title.isNotBlank() && it.artist.isNotBlank() }
    if (record != null) {
        val title = record.title.trim()
        val by = record.artist.trim()
        return listOf(
            LadderOffer("Similar", LadderRequest.Album(title, by, record.year, LadderMode.Into)),
            LadderOffer("Opposite", LadderRequest.Album(title, by, record.year, LadderMode.OutFrom)),
        )
    }
    val artist = firstArtistName?.trim().orEmpty()
    if (artist.isEmpty()) return emptyList()
    return listOf(
        LadderOffer("Similar", LadderRequest.Artist(artist, LadderMode.Into)),
        LadderOffer("Opposite", LadderRequest.Artist(artist, LadderMode.OutFrom)),
    )
}
