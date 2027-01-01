// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.music.LyricLine
import com.nuvio.app.features.music.MusicArtistRef
import com.nuvio.app.features.music.MusicSearchEverything
import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.music.library.LibraryArtist
import com.nuvio.app.features.music.library.LibraryRelease
import com.nuvio.app.features.music.library.MusicFrom
import com.nuvio.app.features.music.library.PlayEntry
import com.nuvio.app.features.music.library.RecentPlay
import com.nuvio.app.features.music.library.ReleaseKind
import com.nuvio.app.features.music.library.dedupeKey
import com.nuvio.app.features.music.library.enlargeYtThumbnail
import com.nuvio.app.features.music.library.isDemo
import com.nuvio.app.features.music.library.strictTitleKey
import com.nuvio.app.features.music.library.recentPlays
import com.nuvio.app.features.music.lineProgress
import com.nuvio.app.features.music.lineWords
import com.nuvio.app.features.music.nebula.AddonAlbumRef
import com.nuvio.app.features.music.nebula.NebulaFound
import com.nuvio.app.features.music.nebula.addonAlbumId
import com.nuvio.app.features.music.nebula.nebulaTrackVideoId
import com.nuvio.app.features.music.nebula.searchTokens
import com.nuvio.app.features.music.nebula.strictNebulaMatch
import kotlin.math.floor

/** An album as the wall, an artist's row and the results show it. */
internal data class MusicCoverAlbum(
    val id: String,
    val title: String,
    val artist: String,
    val artistId: String?,
    val year: String?,
    val cover: String?,
    /** "EP", "Live"…; null for an album. */
    val kind: String? = null,
)

/** An artist in the library. */
internal data class MusicCoverArtist(val id: String, val name: String, val albums: Int, val plays: Int, val cover: String?)

/** Where the user is in Music. */
internal sealed interface MusicPlace {
    val key: String

    data object Front : MusicPlace { override val key get() = "front" }
    /** New artists, one at a time: FanartDiscover.kt. */
    data object Discover : MusicPlace { override val key get() = "discover" }
    data object Again : MusicPlace { override val key get() = "again" }
    data object Albums : MusicPlace { override val key get() = "albums" }
    data object Artists : MusicPlace { override val key get() = "artists" }
    data object Playlists : MusicPlace { override val key get() = "playlists" }
    data object Find : MusicPlace { override val key get() = "find" }

    /** [title], [cover] and the rest are what is known before the page is read. */
    data class Album(val id: String, val known: MusicCoverAlbum? = null) : MusicPlace { override val key get() = "album:$id" }
    data class Artist(val id: String, val name: String? = null) : MusicPlace { override val key get() = "artist:$id" }

    /** The songs of a playlist or a mix. */
    data class Songs(val source: MusicSourceList) : MusicPlace { override val key get() = "songs:${source.id}" }

    /** What holding OK offers. */
    data class Menu(val target: MusicMenuTarget) : MusicPlace { override val key get() = "menu:${target.key}" }

    /** All there is to know about an album or an artist: FanartMusicDetails.kt. */
    data class Details(val id: String, val artist: Boolean, val name: String? = null) : MusicPlace { override val key get() = "details:$id" }

    /** A text to read from start to end. */
    data class Read(val title: String, val text: String, val source: String? = null) : MusicPlace {
        override val key get() = "read:$title"
        val pages: List<String> by lazy { FanartDetailRules.pages(text) }
    }
}

/** What a menu is about. */
internal sealed interface MusicMenuTarget {
    val key: String

    data class Album(val album: MusicCoverAlbum) : MusicMenuTarget { override val key get() = "album:${album.id}" }
    data class Artist(val id: String, val name: String) : MusicMenuTarget { override val key get() = "artist:$id" }
    data class Track(val track: MusicTrack, val name: String = track.title) : MusicMenuTarget { override val key get() = "track:${track.videoId}" }
    /** What a details page offers: its own lines. */
    class Lines(val title: String, val facts: List<String>, val artist: String?, val cover: String?, val items: List<MusicMenuItem>) : MusicMenuTarget { override val key get() = "lines:$title" }

    companion object {
        /** The fact of the choice that is made already: the menu opens on it. */
        const val NOW = "now"
    }

    data class Queue(val source: MusicSourceList) : MusicMenuTarget { override val key get() = "list:${source.id}" }
}

/** A playlist, mix or radio, wherever it is kept. */
internal data class MusicSourceList(
    val id: String,
    val title: String,
    val kind: Kind,
    val cover: String?,
    val songs: Int? = null,
    val note: String? = null,
) {
    /** [Local]: made or imported here. [Account]: a YouTube Music list or mix. [Song], [Artist]: a radio from one. [Live]: an artist's live videos (fork:live-videos). */
    enum class Kind { Local, Account, Song, Artist, Live }

    val radio: Boolean get() = kind == Kind.Song || kind == Kind.Artist || (kind == Kind.Account && com.nuvio.app.features.music.isRadioPlaylistId(id))
}

/** One row of a list over the art. */
internal data class MusicRow(val key: String, val title: String, val facts: List<String>, val artist: String?, val cover: String?, val does: Does) {
    sealed interface Does {
        data class Album(val album: MusicCoverAlbum) : Does
        data class Artist(val id: String, val name: String) : Does
        data class Play(val source: MusicSourceList) : Does
        data class Song(val track: MusicTrack) : Does
        /** Song [index] of the list that is open: the list plays from there. */
        data class InList(val track: MusicTrack, val index: Int) : Does
        /** A search word: a recent search, or an artist known by name only. */
        data class Search(val text: String) : Does
        data object NewPlaylist : Does
        data object ImportPlaylist : Does
    }
}

/** A cover's square on the 1920 page. */
internal data class MusicSquare(val x: Float, val y: Float, val size: Float)

/** The pure part of Music in the fan-art look; tested in FanartMusicRulesTest. */
internal object FanartMusicRules {
    /** The first page's words, in their order. */
    enum class Front(val label: String, val note: String) {
        Again("Listen again", "Go on from where you stopped"),
        /** fork:discover */
        Discover("Discover", "Artists you do not have yet, one at a time, with their best song playing"),
        Albums("Albums", "Browse your records in Colour Press"),
        Artists("Artists", "One name at a time, on the full screen"),
        Playlists("Playlists", "Your lists, your liked songs and your mixes"),
        Find("Find", "Or type a letter at any time"),
        /** fork:music-source - YouTube Music, the add-on or both; only with an add-on's link set. */
        Source("Source", ""),
        Year("Your year", ""),
    }

    fun front(addon: Boolean, year: Boolean): List<Front> = Front.entries.filter { (it != Front.Source || addon) && (it != Front.Year || year) }

    /** What Source does, under its three positions. */
    fun sourceNote(from: MusicFrom): String = when (from) {
        MusicFrom.Both -> "Starts at once from YouTube Music, then goes on lossless from your add-on."
        MusicFrom.YouTube -> "Everything plays from YouTube Music. The add-on is not asked."
        MusicFrom.Addon -> "Lossless first. What the add-on does not have plays from YouTube Music."
    }

    // ---- What there is to show. ----

    fun cover(release: LibraryRelease): String? = release.art.cover

    /** A record that no source calls a single is filed as an album; one to three songs in under 25 minutes is a single. */
    fun kindOf(release: LibraryRelease): ReleaseKind {
        val songs = release.trackCount ?: return release.kind
        val long = release.durationSeconds
        return if (release.kind == ReleaseKind.Album && (songs in 1..3 && long != null && long < 25 * 60 || songs == 1 && long == null)) ReleaseKind.Single else release.kind
    }

    fun album(artist: LibraryArtist, release: LibraryRelease): MusicCoverAlbum? = release.ytBrowseId?.let { id ->
        MusicCoverAlbum(
            id = id, title = release.title, artist = artist.name, artistId = artist.id, year = release.year, cover = cover(release),
            kind = kindOf(release).label.takeIf { kindOf(release) != ReleaseKind.Album },
        )
    }

    /** The wall: albums and EPs that can play, the ones played last first, then every artist's in turn, newest first. */
    fun wall(artists: List<LibraryArtist>, lastPlayed: Map<String, Long>): List<MusicCoverAlbum> {
        val all = artists.sortedBy { (it.sortName ?: it.name).lowercase() }.flatMap { artist ->
            releases(artist).filter { it.kind == null || it.kind == ReleaseKind.EP.label }
        }.distinctBy { it.id }
        val (heard, rest) = all.partition { it.id in lastPlayed }
        return heard.sortedByDescending { lastPlayed.getValue(it.id) } + rest
    }

    /** An artist's row: what can play, one of each record, albums then EPs, live, compilations and singles; newest first in each. */
    fun releases(artist: LibraryArtist): List<MusicCoverAlbum> = releases(artist) { it.dedupeKey() }

    /** fork:album-versions - the row on the artist's own page: also every edition with a name of its own (a deluxe one beside the album). */
    fun everyVersion(artist: LibraryArtist): List<MusicCoverAlbum> =
        releases(artist) { "${it.kind.name}|${strictTitleKey(it.title)}|${it.year.orEmpty()}" }

    private fun releases(artist: LibraryArtist, sameAs: (LibraryRelease) -> String): List<MusicCoverAlbum> {
        val order = listOf(ReleaseKind.Album, ReleaseKind.EP, ReleaseKind.Live, ReleaseKind.Compilation, ReleaseKind.Other, ReleaseKind.Single)
        return artist.releases.filter { it.isPlayable && !it.isDemo() }
            .distinctBy(sameAs)
            .sortedWith(compareBy<LibraryRelease> { order.indexOf(kindOf(it)) }.thenByDescending { it.releaseDate ?: it.year ?: "" })
            .mapNotNull { album(artist, it) }
    }

    fun artists(library: List<LibraryArtist>, entries: List<PlayEntry>): List<MusicCoverArtist> {
        val byId = entries.mapNotNull { it.artistId }.groupingBy { it }.eachCount()
        val byName = entries.filter { it.artistId == null }.mapNotNull { it.artist?.lowercase() }.groupingBy { it }.eachCount()
        val starred = library.filter { it.favourite }.mapTo(HashSet()) { it.id }
        return library.map { a ->
            val covers = releases(a)
            MusicCoverArtist(a.id, a.name, covers.count { it.kind == null }, (byId[a.id] ?: 0) + (byName[a.name.lowercase()] ?: 0), covers.firstOrNull()?.cover)
        }.sortedWith(compareByDescending<MusicCoverArtist> { it.id in starred }.thenBy { it.name.lowercase().removePrefix("the ") })
    }

    fun count(n: Int, one: String, many: String = one + "s"): String = "$n ${if (n == 1) one else many}"

    fun artistRow(artist: MusicCoverArtist): MusicRow = MusicRow(
        "artist:${artist.id}", artist.name,
        listOfNotNull(artist.albums.takeIf { it > 0 }?.let { count(it, "album") }, artist.plays.takeIf { it > 0 }?.let { count(it, "play") }),
        artist.name, artist.cover, MusicRow.Does.Artist(artist.id, artist.name),
    )

    fun albumRow(album: MusicCoverAlbum): MusicRow =
        MusicRow("album:${album.id}", album.title, listOf(album.kind?.lowercase() ?: "album", album.artist).filter { it.isNotBlank() }, album.artist, album.cover, MusicRow.Does.Album(album))

    fun listRow(list: MusicSourceList): MusicRow = MusicRow(
        "list:${list.id}", list.title,
        listOfNotNull(if (list.radio) "radio" else list.songs?.let { count(it, "song") } ?: "playlist", list.note?.takeIf { it.isNotBlank() }),
        list.title.removeSuffix(" radio").takeIf { list.kind == MusicSourceList.Kind.Artist }, list.cover, MusicRow.Does.Play(list),
    )

    fun songRow(track: MusicTrack): MusicRow = MusicRow(
        "song:${track.videoId}", track.title, listOf(if (track.isVideo) "video" else "song", track.artists.joinToString(", ") { it.name }).filter { it.isNotBlank() },
        track.artists.firstOrNull()?.name, track.coverUrl, MusicRow.Does.Song(track),
    )

    /** The songs of an open list; those that cannot play are left out. */
    fun listSongs(tracks: List<MusicTrack>): List<MusicRow> = tracks.withIndex().filter { it.value.isAvailable }.map { (i, t) ->
        songRow(t).let { it.copy(key = "$i:${it.key}", facts = it.facts.drop(1), does = MusicRow.Does.InList(t, i)) }
    }

    /** The list a recently played queue came from; null when it cannot be read again. */
    fun sourceOf(play: RecentPlay.Queue): MusicSourceList? {
        val list = play.playlistId
        return when {
            list != null -> MusicSourceList(list, play.title, MusicSourceList.Kind.Account, play.coverUrl)
            play.sourceId.startsWith("artist-radio:") -> MusicSourceList(play.sourceId.removePrefix("artist-radio:"), play.title, MusicSourceList.Kind.Artist, play.coverUrl)
            play.sourceId.startsWith("radio:") -> MusicSourceList(play.sourceId.removePrefix("radio:"), play.title, MusicSourceList.Kind.Song, play.coverUrl)
            else -> null
        }
    }

    /** Listen again: what was played last, each once, then the account's own "Listen again". */
    fun again(entries: List<PlayEntry>, suggested: List<MusicSourceList>, limit: Int = 40): List<MusicRow> {
        val played = recentPlays(entries, limit).mapNotNull { play ->
            when (play) {
                is RecentPlay.Album -> albumRow(MusicCoverAlbum(play.browseId, play.title, play.artist.orEmpty(), play.artistId, null, play.coverUrl))
                is RecentPlay.Queue -> sourceOf(play)?.let(::listRow)
            }
        }
        return (played + suggested.map(::listRow)).distinctBy { it.key }
    }

    /** Whose [row] it is, by id and name: Find adds them to the library with one key. */
    fun artistOf(row: MusicRow?): Pair<String, String>? = when (val does = row?.does) {
        is MusicRow.Does.Artist -> does.id to does.name
        is MusicRow.Does.Album -> does.album.artistId?.let { it to does.album.artist }
        is MusicRow.Does.Song -> does.track.artists.firstOrNull()?.let { a -> a.browseId?.let { it to a.name } }
        else -> null
    }?.takeIf { it.first.startsWith("UC") && it.second.isNotBlank() }

    /** The words over an artist's name. The first one adds them, and says so once they are in. */
    fun artistWords(saved: Boolean): List<String> = listOf(if (saved) "In your library" else "Add to the library", "More like them", "Radio", "Live videos")

    // ---- Find. ----

    private fun folded(text: String) = text.lowercase().filter { it.isLetterOrDigit() || it == ' ' }.trim()

    /** True when a word of [name], or the name itself, starts with [typed]. */
    fun starts(name: String, typed: String): Boolean {
        val want = folded(typed)
        if (want.isEmpty()) return false
        val have = folded(name)
        return have.startsWith(want) || have.split(' ').indices.any { i -> have.split(' ').drop(i).joinToString(" ").startsWith(want) }
    }

    /** What is in the library already, at once: names that start with it before names with it further in, artists before albums. */
    fun local(typed: String, artists: List<MusicCoverArtist>, albums: List<MusicCoverAlbum>): List<MusicRow> {
        if (folded(typed).isEmpty()) return emptyList()
        // A name that starts with it comes before one with it further in.
        fun first(name: String) = if (folded(name).startsWith(folded(typed))) 0 else 1
        val found = artists.filter { starts(it.name, typed) }.map { first(it.name) to artistRow(it).copy(facts = listOf("artist")) } +
            albums.filter { starts(it.title, typed) }.map { first(it.title) to albumRow(it) }
        return found.sortedBy { it.first }.map { it.second }.take(8)
    }

    /**
     * The library's own matches, then YouTube Music's answer ([online] null: not in yet). What was on the screen stays
     * where it is; the answer only adds rows under it, so nothing moves away from the one in focus.
     */
    fun results(local: List<MusicRow>, online: MusicSearchEverything?, videos: List<MusicTrack> = emptyList()): List<MusicRow> {
        if (online == null) return local
        val best = online.top
        val top = best?.let { t ->
            val artist = t.artists.firstOrNull()
            when {
                t.playlistId != null -> listRow(MusicSourceList(t.playlistId, t.title, MusicSourceList.Kind.Account, t.thumbnailUrl))
                t.albumBrowseId != null && t.videoId == null -> albumRow(MusicCoverAlbum(t.albumBrowseId, t.title, artist?.name.orEmpty(), artist?.browseId, null, t.thumbnailUrl))
                t.videoId != null -> songRow(MusicTrack(t.videoId, t.title, t.artists, 0, 1, isAvailable = true, coverUrl = t.thumbnailUrl, isVideo = t.kind.equals("Video", ignoreCase = true)))
                artist?.browseId != null -> MusicRow("artist:${artist.browseId}", t.title, listOf("artist"), t.title, t.thumbnailUrl, MusicRow.Does.Artist(artist.browseId, t.title))
                else -> null
            }
        }
        val rows = listOfNotNull(top) +
            online.songs.filter { it.isAvailable }.take(6).map(::songRow) +
            online.albums.take(5).map { a -> albumRow(MusicCoverAlbum(a.browseId, a.title, a.artists.joinToString(", ") { it.name }, a.artists.firstOrNull()?.browseId, a.year, a.thumbnailUrl, a.kind?.takeIf { it != "Album" })) } +
            online.artists.take(3).map { MusicRow("artist:${it.browseId}", it.name, listOf("artist"), it.name, it.thumbnailUrl, MusicRow.Does.Artist(it.browseId, it.name)) } +
            online.playlists.take(4).map { listRow(MusicSourceList(it.playlistId, it.title, MusicSourceList.Kind.Account, it.thumbnailUrl, note = it.subtitle)) } +
            (online.videos + videos).distinctBy { it.videoId }.take(5).map { songRow(it.copy(isVideo = true)) }
        return (local + rows).distinctBy { it.key }
    }

    /** The fact of a result the add-on has. */
    const val LOSSLESS = "lossless"

    private fun fits(typed: String, title: String, artist: String): Boolean {
        val have = searchTokens("$title $artist")
        return searchTokens(typed).all { want -> have.any { it.startsWith(want) } }
    }

    private fun sameSong(row: MusicTrack, title: String, artist: String): Boolean =
        folded(row.title) == folded(title) && row.artists.any { a -> searchTokens(a.name).any { it != "the" && it in searchTokens(artist) } }

    /**
     * fork:music-source - [rows] with the add-on's answer in them: an album both have is marked, one that only the add-on
     * has is a row of its own, and so is a song. The first [local] rows are the library's and stay on top. [first] (Source on
     * Add-on): what is lossless comes before the rest, only the artist found stands over it, else the add-on's own rows go under it, so nothing moves.
     */
    fun withAddon(rows: List<MusicRow>, local: Int, found: NebulaFound?, typed: String, first: Boolean): List<MusicRow> {
        if (found == null) return rows
        val albums = found.albums.filter { fits(typed, it.title, it.artist) }
        val had = HashSet<String>()
        val marked = rows.map { row ->
            val album = (row.does as? MusicRow.Does.Album)?.album ?: return@map row
            val same = strictNebulaMatch(albums, album.title, album.artist, album.year, 0) ?: return@map row
            had += same.id
            row.copy(facts = row.facts + LOSSLESS)
        }
        val more = albums.filter { it.id !in had }.distinctBy { folded(it.title) to folded(it.artist) }.take(5).map { a ->
            val id = addonAlbumId(AddonAlbumRef(a.id, "find", "find", found.addon))
            albumRow(MusicCoverAlbum(id, a.title, a.artist, null, a.year?.toString(), a.cover)).let { it.copy(facts = it.facts + LOSSLESS) }
        }
        val songs = found.tracks.filter { t -> fits(typed, t.title, t.artist) && rows.none { r -> (r.does as? MusicRow.Does.Song)?.let { sameSong(it.track, t.title, t.artist) } == true } }
            .distinctBy { folded(it.title) to folded(it.artist) }.take(5).map { t ->
                songRow(MusicTrack(nebulaTrackVideoId(found.addon, t.id), t.title, listOf(MusicArtistRef(t.artist)), t.durationSeconds, 1, isAvailable = true, coverUrl = t.cover))
                    .let { it.copy(facts = it.facts + LOSSLESS) }
            }
        val all = if (!first) marked + more + songs else {
            // The artist YouTube Music thinks is meant stays on top: the add-on has no artists, and hers is the row to add her from.
            val artist = marked.drop(local).firstOrNull()?.takeIf { it.does is MusicRow.Does.Artist }
            val (lossless, rest) = marked.drop(local).filter { it !== artist }.partition { LOSSLESS in it.facts }
            marked.take(local) + listOfNotNull(artist) + lossless + more + songs + rest
        }
        return all.distinctBy { it.key }
    }

    const val LETTERS = "abcdefghijklmnopqrstuvwxyz"
    /** The letters, then a space and delete. */
    const val KEYS = LETTERS.length + 2
    /** Where [typed] stands among the letters, or [at] when it has no place there: the letters go along with a keyboard. */
    fun letterOf(typed: Char, at: Int): Int = LETTERS.indexOf(typed).takeIf { it >= 0 } ?: at

    // ---- Where the covers are. ----

    const val WALL_COLUMNS = 5
    private const val WALL_STEP = 370f
    private const val WALL_ROW = 380f
    private const val WALL_TOP = 160f
    const val WALL_COVER = 320f

    /** The wall's first whole row while [index] is in focus: the row in focus is at the top, but for the last two. */
    fun wallTop(index: Int, count: Int): Int {
        val rows = (count + WALL_COLUMNS - 1) / WALL_COLUMNS
        return (index / WALL_COLUMNS).coerceIn(0, (rows - 2).coerceAtLeast(0))
    }

    /** The place of cover [i] with [top] the first row shown; rows off the page have places too, so they can glide in. */
    fun wallSquare(i: Int, top: Int): MusicSquare =
        MusicSquare(60f + (i % WALL_COLUMNS) * WALL_STEP, WALL_TOP + (i / WALL_COLUMNS - top) * WALL_ROW, WALL_COVER)

    /** Two whole rows, over the line that says what is playing; without it ([foot]) the next row looks in at the foot of the screen. */
    fun wallShows(i: Int, top: Int, foot: Boolean = true): Boolean = i / WALL_COLUMNS - top in 0..(if (foot) 1 else 2)

    /** An arrow on the wall; null where there is no cover to go to. */
    fun wallMove(index: Int, dx: Int, dy: Int, count: Int): Int? {
        if (count <= 0) return null
        if (dx != 0) return (index + dx).takeIf { it in 0 until count }
        val to = index + dy * WALL_COLUMNS
        val last = (count - 1) / WALL_COLUMNS
        return when {
            to in 0 until count -> to
            // A short last row: its last cover.
            dy > 0 && index / WALL_COLUMNS < last -> count - 1
            else -> null
        }
    }

    const val SHELF_COVER = 270f
    private const val SHELF_GAP = 30f
    private const val SHELF_Y = 640f
    private const val SHELF_FITS = 6

    /** An artist's row: in the middle while it fits; a longer one slides so the cover in focus stays on the page. */
    fun shelfSquare(i: Int, focus: Int, count: Int): MusicSquare {
        val step = SHELF_COVER + SHELF_GAP
        val shown = minOf(count, SHELF_FITS)
        val left = 960f - (shown * step - SHELF_GAP) / 2f
        val from = if (count <= SHELF_FITS) 0 else (focus - SHELF_FITS / 2).coerceIn(0, count - SHELF_FITS)
        return MusicSquare(left + (i - from) * step, SHELF_Y, SHELF_COVER)
    }

    /** The album page: the cover is as high as the screen. */
    val ALBUM_SQUARE = MusicSquare(0f, 0f, 1080f)
    val FIND_SQUARE = MusicSquare(1360f, 400f, 500f)

    /** A picture large enough for [size] units on the page. */
    fun sized(url: String?, size: Float): String? = enlargeYtThumbnail(url, if (size > 600f) 1200 else 480)

    // ---- The Stage. ----

    enum class View(val label: String) { Words("Words"), Cover("Cover"), Record("Record"), Visual("Visual"), Video("Video") }

    /** The Stage's views, in the order Up and Down go through them; the video only while there is one. */
    fun views(video: Boolean): List<View> = View.entries.filter { it != View.Video || video }

    /** The size of the line being sung: as large as lets it stay inside its box ([LINE_W] by [LINE_H]), which never changes. */
    fun lineSize(text: String): Int {
        val longest = text.split(' ').maxOfOrNull { it.length } ?: 0
        for (size in LINE_SIZES) {
            val rows = floor(LINE_H / (size * LINE_LEAD)).toInt().coerceAtLeast(1)
            val perRow = LINE_W / (size * GLYPH)
            // Broken between words, a row is never full: some of it is left over.
            val fits = if (rows == 1) text.length <= perRow else text.length <= perRow * rows * 0.86f
            if (fits && longest <= perRow) return size
        }
        return LINE_SIZES.last()
    }

    const val LINE_W = 1800f
    const val LINE_H = 340f
    const val LINE_LEAD = 1.06f
    private const val GLYPH = 0.53f
    private val LINE_SIZES = listOf(158, 132, 110, 92, 76, 62)

    /** Splits a long line in two of about the same length, so one short word is never alone under a full row. */
    fun balanced(text: String, size: Int): List<String> {
        val perRow = LINE_W / (size * GLYPH)
        if (text.length <= perRow) return listOf(text)
        val rows = kotlin.math.ceil(text.length / (perRow * 0.86f)).toInt().coerceAtLeast(2)
        val target = text.length / rows.toFloat()
        val out = ArrayList<String>()
        var row = ""
        for (word in text.split(' ').filter { it.isNotEmpty() }) {
            val next = if (row.isEmpty()) word else "$row $word"
            // The word goes on the row it leaves nearer to an even share.
            if (row.isNotEmpty() && out.size < rows - 1 && next.length - target > target - row.length) {
                out += row
                row = word
            } else {
                row = next
            }
        }
        if (row.isNotEmpty()) out += row
        return out
    }

    /** How sung each word of line [index] is, 0 to 1, one after another. */
    fun sung(lines: List<LyricLine>, index: Int, positionMs: Long): List<Pair<String, Float>> {
        val at = lineProgress(lines, index, positionMs)
        return lineWords(lines, index).map { word ->
            val span = (word.to - word.from).coerceAtLeast(0.0001f)
            word.text.trim() to ((at - word.from) / span).coerceIn(0f, 1f)
        }
    }

    /** "3:07": minutes and seconds, as the player writes them. */
    fun time(ms: Long): String {
        val total = ms.coerceAtLeast(0L) / 1000L
        return "${total / 60}:${(total % 60).toString().padStart(2, '0')}"
    }

    fun progress(positionMs: Long, durationMs: Long): Float = if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)

    /** The big titles: by length, [large] at most. */
    fun titleSize(title: String, large: Int): Int = FanartRules.titleSize(title, large)

    /** An artist's name goes on one line. */
    fun nameSize(name: String): Int = (1760f / (name.length.coerceAtLeast(1) * 0.6f)).toInt().coerceIn(84, 156)

    /** A letter typed on a real keyboard. A pad's button or a remote's key arrives with no character, and stays the app's shortcut. */
    fun typed(codePoint: Int): Char? = codePoint.takeIf { it in 0x21..0xFFFE && it != 0x7F }?.toChar()?.takeIf { it.isLetterOrDigit() || it in "'&-.!" }?.lowercaseChar()
}
