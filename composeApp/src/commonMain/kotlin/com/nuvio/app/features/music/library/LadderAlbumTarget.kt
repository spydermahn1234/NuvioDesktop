package com.nuvio.app.features.music.library

/**
 * Ladder phase 10: an album as the target of a ladder ("Ladder from this record"). Into and out-from, like an artist.
 *
 * A record is not only its artist. The same band made a shoegaze record and a pop one; a ladder from either should
 * not be the band's. So the target vector blends two things:
 *
 *  - the artist's MusicBrainz tag votes (phase 4a), scaled so the top tag is [ALBUM_ARTIST_PEAK]; and
 *  - the record's own genre and style from TheAudioDB ([AlbumDetails]), which outweigh the artist's: its genre
 *    starts at [ALBUM_GENRE_PEAK], its style at [ALBUM_STYLE_PEAK], each falling off down the list.
 *
 * The blend gives an [ArtistTarget] (so the target genre, the out-from destinations and everything downstream are the
 * phase 4 code), and a [LadderFlavour]: the blended sound plus the record's mood and style, and its year. The flavour
 * does not change who is of the genre; it lifts candidates that share the record's sound or began in its era when the
 * rungs are chosen ([buildLadder]).
 *
 * The year comes from the search result (YouTube Music) when it has one, else from TheAudioDB. A record no source
 * describes still gets a ladder: its artist's genres and its year. The artist never stands on the record's ladder.
 */

/** What a source says about one record. Every field is optional. */
internal data class AlbumDetails(
    val genre: String? = null,
    val style: String? = null,
    val mood: String? = null,
    val year: String? = null,
)

/** The record's year as a number: [searchYear] when it is a plausible year, else [details]'s. Null otherwise. */
internal fun albumYear(searchYear: String?, details: AlbumDetails?): Int? =
    sequenceOf(searchYear, details?.year)
        .mapNotNull { it?.trim()?.take(4)?.toIntOrNull() }
        .firstOrNull { it in 1900..2100 }
