package com.nuvio.app.features.music.home

import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicArtist
import com.nuvio.app.features.music.MusicTopResult
import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.music.library.essentialRows
import com.nuvio.app.features.music.library.essentialsMix

/*
 * fork:music-home
 *
 * The quick-play first screen's search logic, pure so it is unit-tested: reading a typed sentence into chips
 * ("yelawolf remix" is an artist and a kind), merging a YouTube Music song with the same song's YouTube video,
 * ranking the letters most likely to come next, laying the letter strip out around the focused key, the greyed-out
 * completion, and holding back a top match until it has stayed the same for two typing pauses. The screen and the
 * network calls live elsewhere.
 */

// region Sentence chips

/** What a word in the search line can ask for beyond the name itself. */
enum class QueryKind(val label: String, val plural: String) {
    Remix("remix", "remixes"),
    Live("live", "live"),
    Acoustic("acoustic", "acoustic"),
    Albums("albums only", "albums"),
}

/** A chip drawn in the search line. [word] is the text it came from, so Delete can give it back. */
sealed interface QueryChip {
    val word: String

    data class Artist(val name: String, override val word: String = name) : QueryChip
    data class Kind(val kind: QueryKind, override val word: String) : QueryChip
    data class Year(val year: Int, override val word: String = year.toString()) : QueryChip
}

/**
 * A typed line read as chips. [terms] is what is left once the kind and year words are taken out (the name being
 * searched for). [artist] is set when [terms] is, as a whole, a library artist's name or starts with one.
 */
data class ParsedQuery(
    val raw: String,
    val terms: String,
    val artist: String?,
    val kind: QueryKind?,
    val year: Int?,
) {
    val chips: List<QueryChip>
        get() = buildList {
            artist?.let { add(QueryChip.Artist(it)) }
            kind?.let { k -> add(QueryChip.Kind(k, KIND_WORDS.entries.first { it.value == k }.key)) }
            year?.let { add(QueryChip.Year(it)) }
        }

    /** What to send to YouTube: the line as typed, minus "albums" (which only filters what is shown). */
    val searchText: String
        get() = if (kind == QueryKind.Albums) listOfNotNull(terms.ifBlank { null }, year?.toString()).joinToString(" ") else raw.trim()
}

/** Words that set a kind. Plural and common spellings included; only whole words count. */
private val KIND_WORDS: Map<String, QueryKind> = linkedMapOf(
    "remix" to QueryKind.Remix,
    "remixes" to QueryKind.Remix,
    "rmx" to QueryKind.Remix,
    "live" to QueryKind.Live,
    "acoustic" to QueryKind.Acoustic,
    "unplugged" to QueryKind.Acoustic,
    "albums" to QueryKind.Albums,
    "album" to QueryKind.Albums,
)

private val YEAR_WORD = Regex("""^(19[5-9]\d|20\d\d)$""")

/**
 * Reads [raw] into chips. The first kind word and the first plausible year are taken out of the terms; a kind word
 * that is the whole line ("Live") stays a name. [libraryArtists] are the names the person already owns: when the
 * remaining terms are one of them, or start with one followed by more words, that artist becomes a chip.
 */
fun parseQuery(raw: String, libraryArtists: List<String> = emptyList()): ParsedQuery {
    val words = raw.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    var kind: QueryKind? = null
    var year: Int? = null
    val kept = ArrayList<String>()
    for (word in words) {
        val bare = word.lowercase().trim(',', '.', '!', '?')
        val asKind = KIND_WORDS[bare]
        when {
            asKind != null && kind == null && words.size > 1 -> kind = asKind
            YEAR_WORD.matches(bare) && year == null && words.size > 1 -> year = bare.toInt()
            else -> kept += word
        }
    }
    val terms = kept.joinToString(" ")
    val artist = libraryArtistIn(terms, libraryArtists)
    return ParsedQuery(raw = raw, terms = terms, artist = artist, kind = kind, year = year)
}

/** The library artist [terms] names: the longest name that is the whole of it or its leading words. */
internal fun libraryArtistIn(terms: String, libraryArtists: List<String>): String? {
    val key = foldName(terms)
    if (key.isEmpty()) return null
    return libraryArtists
        .filter { name -> foldName(name).let { it.isNotEmpty() && (key == it || key.startsWith("$it ")) } }
        .maxByOrNull { foldName(it).length }
}

/** A name for comparing: lower case, accents and "the " dropped, punctuation and "&" folded to single spaces. */
internal fun foldName(name: String): String {
    val lower = name.lowercase()
        .map { FOLD_ACCENTS[it] ?: it }
        .joinToString("")
        .replace("&", " and ")
        .replace(Regex("[^a-z0-9 ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
    return lower.removePrefix("the ").trim()
}

private val FOLD_ACCENTS: Map<Char, Char> = mapOf(
    'á' to 'a', 'à' to 'a', 'â' to 'a', 'ä' to 'a', 'ã' to 'a', 'å' to 'a',
    'é' to 'e', 'è' to 'e', 'ê' to 'e', 'ë' to 'e',
    'í' to 'i', 'ì' to 'i', 'î' to 'i', 'ï' to 'i',
    'ó' to 'o', 'ò' to 'o', 'ô' to 'o', 'ö' to 'o', 'õ' to 'o', 'ø' to 'o',
    'ú' to 'u', 'ù' to 'u', 'û' to 'u', 'ü' to 'u',
    'ñ' to 'n', 'ç' to 'c', 'ý' to 'y', 'ÿ' to 'y',
)

// endregion

// region Merged rows

/** One song as the screen lists it: the YouTube Music track, its YouTube video, or both. */
data class MergedRow(val song: MusicTrack?, val video: MusicTrack?) {
    val hasVideo: Boolean get() = video != null

    /** Where the row came from, for the badge on split panels: both sources, YouTube Music alone, or YouTube alone. */
    val source: RowSource
        get() = when {
            song != null && video != null -> RowSource.Both
            song != null -> RowSource.YouTubeMusic
            else -> RowSource.YouTube
        }

    /** What plays: the YouTube Music track when there is one, else the video. */
    val playable: MusicTrack? get() = song ?: video
}

enum class RowSource(val label: String) { Both("BOTH"), YouTubeMusic("YT MUSIC"), YouTube("YOUTUBE") }

/** Words a video title adds that are not part of the song's name. */
private val VIDEO_NOISE = listOf(
    "official music video", "official video", "official audio", "official lyric video", "lyric video", "music video",
    "official visualizer", "visualizer", "lyrics", "audio", "hd", "4k", "explicit", "clean",
)

/**
 * A title reduced to the song's name: lower case, any bracketed part removed, a "feat." tail removed, video words and
 * an "Artist - " lead dropped, punctuation folded. "Yelawolf - Till It's Gone (Official Music Video)" and
 * "Till It's Gone" give the same key.
 */
internal fun songKey(title: String): String {
    var t = title.lowercase()
    t = t.replace(Regex("""[\(\[\{][^\)\]\}]*[\)\]\}]"""), " ")
    t = t.replace(Regex("""\s(feat\.?|ft\.?|featuring)\s.*$"""), " ")
    val dash = Regex("""\s[-–—|]\s""").find(t)
    if (dash != null) t = t.substring(dash.range.last + 1)
    t = foldName(t)
    for (noise in VIDEO_NOISE) t = t.replace(Regex("(^| )" + Regex.escape(noise) + "( |$)"), " ")
    return t.replace(Regex("\\s+"), " ").trim()
}

// endregion

// region Letter strip

// endregion

// region Settling the top match

// endregion

// region The panels' contents

// endregion

// region The action row

/** What the top match is, which decides its action row. */
enum class TopMatchKind { Artist, Album, Track, Playlist }

fun topMatchKind(top: MusicTopResult): TopMatchKind = when {
    top.albumBrowseId != null -> TopMatchKind.Album
    top.videoId != null -> TopMatchKind.Track
    // fork:music-radio - a playlist or station: it links no artist page (an artist card's buttons also start lists).
    top.playlistId != null && top.artists.none { it.browseId != null && it.name == top.title } -> TopMatchKind.Playlist
    else -> TopMatchKind.Artist
}

/** One button of the action row, which takes the letter strip's place once Down is pressed with a top match. */
enum class HomeAction(val label: String) {
    PlayEssentials("Play Essentials"),
    ShuffleEssentials("Shuffle"),
    PlayTopAlbums("Play Top 5"),
    OpenArtist("Open artist page"),
    PlayAlbum("Play album"),
    ShuffleAlbum("Shuffle"),
    QueueAlbum("Add to queue"),
    OpenAlbum("Open album"),
    PlayTrack("Play"),
    QueueTrack("Add to queue"),
    StartRadio("Start radio"),
    ArtistRadio("Radio"),
    PlayList("Play"),
    ShuffleList("Shuffle"),
    QueueList("Add to queue"),
    PlayAll("Play all"),
    ShuffleAll("Shuffle all"),
    More("More"),
}

/** The button's words: "Play all remixes", "Shuffle live"; the rest as named. */
fun HomeAction.labelFor(kind: QueryKind?): String = when {
    this == HomeAction.PlayAll && kind != null -> "Play all ${kind.plural}"
    this == HomeAction.ShuffleAll && kind != null -> "Shuffle ${kind.plural}"
    else -> label
}

/** How many of an artist's albums Play Top 5 opens and plays one after the other. */
const val HOME_TOP_ALBUMS = 5

/**
 * The Essentials queue for an artist found by search (not necessarily in the library): YouTube Music's most played list
 * from the artist's page, in its order, as the artist page's Play Essentials builds it. The songs' albums are not opened
 * first, so it starts at once; lengths and covers fill in as each song plays. Null when the page lists no songs.
 */
fun searchEssentials(artist: MusicArtist): MusicAlbum? =
    essentialsMix(artist.browseId, artist.name, artist.thumbnailUrl, essentialRows(artist.topSongs, emptyMap()))

/** The albums Play Top 5 plays: the artist page's albums first, then its singles and EPs, at most [HOME_TOP_ALBUMS]. */
fun topAlbumIds(artist: MusicArtist): List<String> {
    val (albums, rest) = artist.albums.partition { it.kind == null || it.kind.equals("Album", ignoreCase = true) }
    return (albums + rest).map { it.browseId }.distinct().take(HOME_TOP_ALBUMS)
}

// endregion
