// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.discover.DiscoverAiSettingsRepository
import com.nuvio.app.features.home.fanart.FanartFacts
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartPalette
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.music.BookletUi
import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicCatalog
import com.nuvio.app.features.music.MusicLoad
import com.nuvio.app.features.music.MusicPlayer
import com.nuvio.app.features.music.MusicRateLimit
import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.music.albumArtistToPreview
import com.nuvio.app.features.music.booklet.BookletSource
import com.nuvio.app.features.music.booklet.CutPicks
import com.nuvio.app.features.music.booklet.LineagePicks
import com.nuvio.app.features.music.booklet.PinKeys
import com.nuvio.app.features.music.booklet.Pins
import com.nuvio.app.features.music.booklet.SonicGuesses
import com.nuvio.app.features.music.booklet.SongNotes
import com.nuvio.app.features.music.booklet.SongStories
import com.nuvio.app.features.music.booklet.TrackNotes
import com.nuvio.app.features.music.bookletRequestFor
import com.nuvio.app.features.music.library.AlbumCredits
import com.nuvio.app.features.music.library.AlbumEditionTracks
import com.nuvio.app.features.music.library.ArtistTopSongs
import com.nuvio.app.features.music.library.CUT_DEFAULT_MINUTES
import com.nuvio.app.features.music.library.CUT_TIMES
import com.nuvio.app.features.music.library.CreditKind
import com.nuvio.app.features.music.library.CutMood
import com.nuvio.app.features.music.library.DeezerTopSong
import com.nuvio.app.features.music.library.LibraryArtist
import com.nuvio.app.features.music.library.LibraryRelease
import com.nuvio.app.features.music.library.LineageRecord
import com.nuvio.app.features.music.library.MusicLibraryRepository
import com.nuvio.app.features.music.library.MusicLibraryState
import com.nuvio.app.features.music.library.OpenLineage
import com.nuvio.app.features.music.library.PeopleCreditsBook
import com.nuvio.app.features.music.library.SongHistory
import com.nuvio.app.features.music.library.SongVersion
import com.nuvio.app.features.music.library.SonicCorner
import com.nuvio.app.features.music.library.SonicPoint
import com.nuvio.app.features.music.library.SonicWalk
import com.nuvio.app.features.music.library.SoundPrintEvents
import com.nuvio.app.features.music.library.albumHistory
import com.nuvio.app.features.music.library.bestOfPick
import com.nuvio.app.features.music.library.cornerSongs
import com.nuvio.app.features.music.library.creditCounts
import com.nuvio.app.features.music.library.creditPeople
import com.nuvio.app.features.music.library.creditsKey
import com.nuvio.app.features.music.library.cutToFit
import com.nuvio.app.features.music.library.elsewhere
import com.nuvio.app.features.music.library.findInLibrary
import com.nuvio.app.features.music.library.lensCard
import com.nuvio.app.features.music.library.lensStoryBox
import com.nuvio.app.features.music.library.LensCardKind
import com.nuvio.app.features.music.library.lineageYear
import com.nuvio.app.features.music.library.listenedText
import com.nuvio.app.features.music.library.loadSoundPrint
import com.nuvio.app.features.music.library.monthYear
import com.nuvio.app.features.music.library.playTopAlbums
import com.nuvio.app.features.music.library.singleKeys
import com.nuvio.app.features.music.library.songKey
import com.nuvio.app.features.music.library.songRank
import com.nuvio.app.features.music.library.songVersions
import com.nuvio.app.features.music.library.sonicPlaces
import com.nuvio.app.features.music.library.trackPopularity
import com.nuvio.app.features.music.library.walkSongs
import com.nuvio.app.features.music.library.whenText
import com.nuvio.app.features.music.libraryEdition
import com.nuvio.app.features.music.nebula.NebulaMusicSource
import com.nuvio.app.features.music.nebula.parseAddonAlbumId
import com.nuvio.app.features.music.playlist.PlaylistPicker
import com.nuvio.app.features.music.playlist.toPlaylistTrack
import com.nuvio.app.features.music.rememberBookletUi
import com.nuvio.app.features.music.rememberMusicLoad
import com.nuvio.app.features.music.visualiser.SoundPrint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * fork:fanart-look - all the details of an album (Nick, Dec 23 2026). Record: its notes, to read or to write, and its other
 * editions. Songs: the story of each and its other versions. You: what was played. Cut to fit: the album in the time there
 * is. Sound: where its songs sit between calm and energetic, warm and bright. Lineage: the records before and after it.
 * People: who made it, and what else of theirs is in the library. The rules are those of the page of before
 * (features/music/library), only the page is new.
 */

/** What every word of the page needs. */
private class AlbumDetail(
    val album: MusicAlbum,
    val source: AlbumSource,
    val ui: DetailUi,
    val library: MusicLibraryState,
    val artist: LibraryArtist?,
    val release: LibraryRelease?,
    val artistName: String?,
    val best: List<DeezerTopSong>,
    val catalog: MusicCatalog,
    val player: MusicPlayer,
    val cover: MusicCoverAlbum,
    val onPlayed: () -> Unit,
    val onWrite: (MusicWriting) -> Unit,
) {
    val view get() = source.view
    val state get() = ui.state
    val palette get() = ui.palette

    fun title(i: Int): String = view.tracks.getOrNull(i)?.title.orEmpty()

    /** Plays these songs of the album, in this order. */
    fun playSet(songs: List<Int>, from: Int = 0, shuffled: Boolean = false) {
        val can = songs.filter { view.tracks.getOrNull(it)?.isAvailable == true }
        if (can.isEmpty()) return
        val mode = player.state.value.mode
        onPlayed()
        player.play(view.copy(tracks = can.map { view.tracks[it] }), trackIndex = can.indexOf(songs.getOrNull(from)).coerceAtLeast(0), mode = mode, shuffled = shuffled)
    }

    fun one(i: Int): MusicAlbum = view.tracks[i].let { t -> view.copy(browseId = "${view.browseId}:${t.videoId}", tracks = listOf(t.copy(trackNumber = 1))) }

    fun menu(title: String, facts: List<String>, items: List<MusicMenuItem>) = state.lines(MusicMenuTarget.Lines(title, facts, artistName, album.thumbnailUrl, items))

    fun trackMenu(i: Int) = view.tracks.getOrNull(i)?.let { track ->
        state.go(
            MusicPlace.Menu(
                MusicMenuTarget.Track(track.copy(coverUrl = track.coverUrl ?: album.thumbnailUrl, albumTitle = album.title, albumBrowseId = album.browseId, artists = track.artists.ifEmpty { album.artists })),
            ),
        )
    }

    /** A song's row: OK plays it from here, OK held is its menu. */
    fun song(i: Int, end: String? = null, off: Boolean = false, run: () -> Unit = { source.play(i) }): DetailRow {
        val track = view.tracks[i]
        return DetailRow(MusicLine("song:$i", track.title, end = end, marked = i == source.row, off = off || !track.isAvailable), hold = { trackMenu(i) }) { if (track.isAvailable) run() }
    }
}

@Composable
internal fun FanartAlbumDetails(
    ui: DetailUi,
    library: MusicLibraryState,
    catalog: MusicCatalog,
    player: MusicPlayer,
    onPlayed: () -> Unit,
    onWrite: (MusicWriting) -> Unit,
    onCover: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var attempt by remember { mutableIntStateOf(0) }
    val id = ui.place.id
    val load = rememberMusicLoad(id, attempt) {
        val addon = parseAddonAlbumId(id)
        if (addon != null) NebulaMusicSource.openAddonAlbum(addon) else catalog.album(id)?.let { libraryEdition(catalog, it) }
    }
    val album = (load as? MusicLoad.Loaded)?.value
    LaunchedEffect(album?.thumbnailUrl) { onCover(album?.thumbnailUrl) }
    Box(modifier) {
        DetailHead(ui, FanartDetailRules.ALBUM, ui.place.name ?: album?.title.orEmpty(), listOfNotNull(album?.artists?.joinToString(", ") { it.name }, album?.year)) { ui.state.setDetailLens(ui.place, it) }
        if (album == null) {
            val failed = load == MusicLoad.Failed
            SideEffect {
                if (ui.lit) {
                    ui.page.words = FanartDetailRules.ALBUM.size
                    ui.page.rows = emptyList()
                    ui.page.retry = if (failed) ({ attempt++ }) else null
                }
            }
            FanartText(
                when {
                    !failed -> "Reading the album"
                    MusicRateLimit.isBlocked() -> "YouTube Music wants a pause. Press OK in about ${MusicRateLimit.secondsLeft().coerceAtLeast(15)} seconds."
                    else -> "Couldn’t read this album. Press OK to try again."
                },
                40, FontWeight.ExtraLight, ui.palette.text, Modifier.offset(60.dp, 314.dp).width(1200.dp), maxLines = 3, lineHeight = 1.35f,
            )
            return@Box
        }
        SideEffect { if (ui.lit) ui.page.words = FanartDetailRules.ALBUM.size }
        val artistId = albumArtistToPreview(album)
        LaunchedEffect(artistId) { artistId?.let { MusicLibraryRepository.openPreview(it) } }
        val info = remember(album.browseId, library.artists, library.preview) {
            library.artistOfAlbum(album.browseId)?.let { a -> a.releaseOfAlbum(album.browseId)?.let { a to it } }
        }
        val artist = info?.first ?: artistId?.let(library::artistOrPreview)
        LaunchedEffect(artist?.deezerId) { artist?.deezerId?.let { ArtistTopSongs.ensure(it) } }
        val best = artist?.deezerId?.let { ArtistTopSongs.state.collectAsState().value[it] }.orEmpty()
        val source = rememberAlbumSource(album, player, onPlayed)
        val detail = AlbumDetail(
            album, source, ui, library, artist, info?.second, artist?.name ?: album.artists.firstOrNull()?.name, best, catalog, player,
            MusicCoverAlbum(album.browseId, album.title, album.artists.firstOrNull()?.name.orEmpty(), artistId, album.year, album.thumbnailUrl), onPlayed, onWrite,
        )
        key(ui.lens) {
            when (ui.lens) {
                FanartDetailRules.RECORD -> detail.Record()
                FanartDetailRules.SONGS -> detail.Songs()
                FanartDetailRules.YOU -> detail.You()
                FanartDetailRules.CUT -> detail.Cut()
                FanartDetailRules.SOUND -> detail.Sound()
                FanartDetailRules.LINEAGE -> detail.Heritage()
                else -> detail.People()
            }
        }
    }
}

private suspend fun albumOrNull(catalog: MusicCatalog, id: String): MusicAlbum? = try {
    catalog.album(id)
} catch (error: CancellationException) {
    throw error
} catch (error: Throwable) {
    null
}

/** The album's other editions on YouTube Music: the catalog keeps them, so coming back asks for nothing. */
@Composable
private fun AlbumDetail.rememberEditions(): List<MusicAlbum> {
    var editions by remember(album.browseId) { mutableStateOf<List<MusicAlbum>>(emptyList()) }
    LaunchedEffect(album.browseId) {
        editions = album.otherVersionIds.take(MAX_EDITIONS).mapNotNull { albumOrNull(catalog, it) }.filter { it.browseId != album.browseId }
    }
    return editions
}

private const val MAX_EDITIONS = 5
private const val STORY_REST_MS = 700L

// ---- Record. ----

@Composable
private fun AlbumDetail.Record() {
    val ui = rememberBookletUi(album, artist)
    val booklet = (ui as? BookletUi.Ready)?.booklet
    val intro = booklet?.intro?.takeIf { it.isNotBlank() } ?: release?.description?.takeIf { it.isNotBlank() } ?: album.wikipediaBlurb
    val request = remember(album.browseId, artist) { bookletRequestFor(album, artist) }
    val pin = request?.let { PinKeys.intro(it.artist, it.album) }
    val pins by Pins.version.collectAsState()
    val pinned = remember(pin, pins) { pin?.let(Pins::read) != null }
    val editions = rememberEditions()
    val by = when {
        pinned -> "your words"
        booklet?.source == BookletSource.Ai -> "written by the AI, may be wrong"
        booklet != null || album.wikipediaBlurb != null -> "from Wikipedia"
        else -> null
    }
    val long = listOfNotNull(
        intro,
        album.wikipediaBlurb?.takeIf { it != intro && booklet?.intro != null },
        release?.description?.takeIf { it != intro },
        booklet?.facts?.takeIf { it.isNotEmpty() }?.joinToString("\n\n") { "${it.question} ${it.answer}" },
    ).joinToString("\n\n")
    val rows = buildList {
        if (long.isNotBlank()) add(DetailRow(MusicLine("read", "Read the notes")) { state.go(MusicPlace.Read(album.title, long, by)) })
        if (pin != null) add(DetailRow(MusicLine("write", "Write your own")) { onWrite(MusicWriting("Notes for ${album.title}", intro.orEmpty()) { Pins.save(pin, it) }) })
        if (pin != null && pinned) add(DetailRow(MusicLine("undo", "Go back to the first notes")) { Pins.clear(pin) })
        artist?.let { a -> add(DetailRow(MusicLine("artist", a.name, end = "artist")) { state.go(MusicPlace.Artist(a.id, a.name)) }) }
        artist?.let { a -> add(DetailRow(MusicLine("about", "All about ${a.name}")) { state.go(MusicPlace.Details(a.id, artist = true, name = a.name)) }) }
        editions.forEach { e ->
            add(DetailRow(MusicLine("e:${e.browseId}", e.title, listOf(if (e.explicit) "explicit" else FanartMusicRules.count(e.tracks.size, "song")), end = e.year)) { state.go(MusicPlace.Album(e.browseId)) })
        }
    }
    val facts = listOfNotNull(
        (release?.releaseDate ?: release?.year ?: album.year)?.let { "Released" to it },
        "Length" to FanartDetailRules.length(view.tracks.sumOf { it.durationSeconds }),
        release?.label?.let { "Label" to it.substringBefore(" / ") },
        release?.genres?.takeIf { it.isNotEmpty() }?.let { "Genre" to it.take(3).joinToString(", ") },
        release?.style?.let { "Style" to it },
        release?.mood?.let { "Mood" to it },
        booklet?.guests?.takeIf { it.isNotEmpty() }?.let { g -> "Guests" to g.joinToString(", ") { it.name } },
    )
    DetailBody(this.ui, rows) {
        DetailText(intro ?: if (ui == BookletUi.Loading) "Reading the notes" else "No notes for this album.", palette, lines = 6)
        DetailFacts(facts.take(6), palette, Modifier.offset(y = 316.dp))
    }
}

// ---- Songs. ----

@Composable
private fun AlbumDetail.Songs() {
    val index = ui.index(view.tracks.size)
    val track = view.tracks.getOrNull(index)
    val title = track?.title
    val releases = artist?.releases.orEmpty()
    val singles = remember(releases) { singleKeys(releases) }
    val editions = rememberEditions()
    val editionTracks = remember(editions) { editions.map { e -> AlbumEditionTracks(e.browseId, e.title, e.explicit, e.tracks.map { it.title }, e.tracks.map { it.durationSeconds }) } }
    val versions = remember(index, view.tracks, best, releases, editionTracks) {
        if (view.tracks.isEmpty()) emptyList()
        else songVersions(index, view.tracks.map { it.title }, view.tracks.map { it.durationSeconds }, album.title, best, releases, editions = editionTracks, thisExplicit = album.explicit)
    }
    val pins by Pins.version.collectAsState()
    // What is kept shows at once; a new story is asked for once the list has rested on the song.
    var story by remember(artistName, title, pins) { mutableStateOf(if (artistName != null && title != null) SongStories.peek(artistName, title) else null) }
    var looking by remember(artistName, title) { mutableStateOf(false) }
    LaunchedEffect(artistName, title) {
        if (artistName == null || title == null) return@LaunchedEffect
        val kept = story
        if (kept != null && (kept.ai || !DiscoverAiSettingsRepository.snapshot().isConfigured)) return@LaunchedEffect
        looking = kept == null
        delay(STORY_REST_MS)
        runCatching { SongStories.load(artistName, title, wantAi = true, backup = true) }.getOrNull()?.let { story = it }
        looking = false
    }
    val booklet = (rememberBookletUi(album, artist) as? BookletUi.Ready)?.booklet
    val request = remember(album.browseId, artist) { bookletRequestFor(album, artist) }
    var notes by remember(request, pins) { mutableStateOf(request?.let { TrackNotes.peek(it) } ?: SongNotes()) }
    LaunchedEffect(request) {
        if (request == null || notes.ai.isNotEmpty() || notes.credits.isNotEmpty()) return@LaunchedEffect
        delay(STORY_REST_MS)
        notes = runCatching { TrackNotes.load(request, booklet?.intro) }.getOrDefault(notes)
    }
    val number = track?.trackNumber?.takeIf { it > 0 } ?: (index + 1)
    val noteKey = request?.let { PinKeys.trackNote(it.artist, it.album, number) }
    val myNote = remember(noteKey, pins) { noteKey?.let(Pins::read)?.text }
    val note = myNote ?: booklet?.trackNotes?.get(number) ?: notes.lineFor(number)
    val told = lensStoryBox(story)
    val card = lensCard(story, told, note, boxHasStory = told != null)
    val shown = told?.text ?: note
    val whole = listOfNotNull(story?.made, story?.meaning, story?.after, note).distinct().joinToString("\n\n") +
        story?.quotes.orEmpty().joinToString("") { "\n\n“${it.text}” ${it.who}".trimEnd() }
    val by = when {
        story?.pinned?.isNotEmpty() == true -> "your words"
        story?.ai == true -> "written by the AI from Wikipedia"
        story != null -> "from Wikipedia"
        else -> null
    }

    fun openVersion(v: SongVersion) {
        val here = v.trackIndex
        val edition = v.editionId?.let { id -> editions.firstOrNull { it.browseId == id } }
        val at = v.editionTrack
        when {
            here != null -> source.play(here)
            edition != null && at != null -> {
                val mode = player.state.value.mode
                onPlayed()
                player.play(edition, trackIndex = at, mode = mode)
            }
            else -> v.release?.ytBrowseId?.let { state.go(MusicPlace.Album(it)) } ?: state.search("${artistName.orEmpty()} ${v.title}")
        }
    }
    fun versionsMenu() = menu(
        title.orEmpty(), listOf("other versions"),
        versions.map { v ->
            MusicMenuItem(v.title, listOfNotNull(v.kind.label.lowercase(), if (v.onThisAlbum) "on this album" else v.recordTitle).joinToString(", ")) { openVersion(v) }
        } + listOfNotNull(
            versions.mapNotNull { it.trackIndex }.takeIf { it.isNotEmpty() }?.let { more ->
                MusicMenuItem("Queue them all", "the ones on this album") {
                    val songs = (listOf(index) + more).distinct().sorted().map { view.tracks[it] }.filter { it.isAvailable }
                    if (songs.isNotEmpty() && player.enqueue(view.copy(tracks = songs))) NuvioToastController.show("Queued ${FanartMusicRules.count(songs.size, "song")}")
                }
            },
        ),
    )
    fun songMenu() {
        if (track == null) return
        val part = told?.part ?: com.nuvio.app.features.music.booklet.SONG_PART_MADE
        val storyKey = artistName?.let { PinKeys.songPart(it, track.title, part) }
        menu(
            track.title, listOfNotNull(artistName),
            listOfNotNull(
                MusicMenuItem("Play", "from here") { source.play(index) },
                if (versions.isEmpty()) null else MusicMenuItem("Other versions", versions.size.toString()) { versionsMenu() },
                if (whole.isBlank()) null else MusicMenuItem("Read its story", by) { state.go(MusicPlace.Read(track.title, whole, by)) },
                storyKey?.let { k -> MusicMenuItem("Write its story", "in your words") { onWrite(MusicWriting("The story of ${track.title}", told?.text.orEmpty()) { Pins.save(k, it) }) } },
                noteKey?.let { k -> MusicMenuItem("Write a note", "one line about it") { onWrite(MusicWriting("Your note on ${track.title}", note.orEmpty()) { Pins.save(k, it) }) } },
                if ((storyKey != null && Pins.read(storyKey) != null) || myNote != null) MusicMenuItem("Go back to the first words", "yours are removed", sure = "Press OK again to remove yours") {
                    storyKey?.let(Pins::clear)
                    if (myNote != null) noteKey?.let(Pins::clear)
                } else null,
                MusicMenuItem("Queue, radio, playlist", "all that a song can do") { trackMenu(index) },
            ),
        )
    }
    val rows = view.tracks.indices.map { i ->
        val t = view.tracks[i]
        DetailRow(MusicLine("song:$i", t.title, end = t.durationSeconds.takeIf { it > 0 }?.let { FanartMusicRules.time(it * 1000L) }, marked = i == source.row, off = !t.isAvailable), hold = ::songMenu) { if (t.isAvailable) source.play(i) }
    }
    DetailBody(ui, rows) {
        if (track == null) return@DetailBody
        FanartFacts(
            listOfNotNull(
                songRank(track.title, best)?.let { "No. $it most played" },
                "a single".takeIf { songKey(track.title) in singles },
                versions.size.takeIf { it > 0 }?.let { FanartMusicRules.count(it, "other version") },
                "Song ${index + 1} of ${view.tracks.size}",
            ).take(3),
            34, FontWeight.SemiBold, palette.text, Modifier.width(780.dp),
        )
        DetailText(shown ?: if (looking) "Looking for its story" else "Nothing is written about this song yet. Hold OK to write it.", palette, Modifier.offset(y = 64.dp), lines = 7)
        if (card != null && card.text != shown) {
            FanartText(
                when (card.kind) { LensCardKind.After -> "After it came out"; LensCardKind.Meaning -> "What it is about"; LensCardKind.Note -> "On this album" },
                34, FontWeight.Black, palette.text, Modifier.offset(y = 404.dp).width(780.dp),
            )
            DetailText(card.text, palette, Modifier.offset(y = 450.dp), lines = 2)
        }
    }
}

// ---- You. ----

@Composable
private fun AlbumDetail.You() {
    val tick by SongHistory.changes.collectAsState()
    val stats = remember(view, tick) { SongHistory.forAlbum(view) }
    val history = remember(stats, view.tracks) { albumHistory(stats, view.tracks.map { it.durationSeconds }, view.tracks.map { it.isAvailable }) }
    val popular = remember(best, view.tracks) { trackPopularity(view.tracks.map { it.title }, best) }
    val left = remember(history, popular) { history.never.sortedWith(compareByDescending<Int> { popular.getOrNull(it) ?: -1f }.thenBy { it }) }
    val now = remember(tick) { kotlin.time.Clock.System.now().toEpochMilliseconds() }
    val rows = buildList {
        if (history.top.isNotEmpty()) add(DetailRow(MusicLine("mine", "Play the ones you like most")) { playSet(history.top) })
        if (left.isNotEmpty()) add(DetailRow(MusicLine("left", if (history.isEmpty) "Play it all" else "Play what you haven’t heard")) { playSet(history.never) })
        history.top.forEach { i -> add(song(i, end = FanartMusicRules.count(stats[i]?.plays ?: 0, "play"))) }
        left.forEach { i -> add(song(i, end = "not yet")) }
    }
    val leader = history.top.firstOrNull()
    val said = when {
        leader == null -> "Nuvio counts a song once you have heard 30 seconds of it. Nothing on this album yet."
        history.top.size == 1 -> "So far you have only played ${title(leader)}."
        else -> "${title(leader)} is ${(stats[leader]?.plays ?: 0) * 100 / history.totalPlays.coerceAtLeast(1)}% of your plays. You have heard ${history.top.size} of ${view.tracks.size} songs."
    } + when {
        left.isEmpty() -> history.oftenSkipped.firstOrNull()?.let { " You often skip ${title(it)}." }.orEmpty()
        leader == null -> ""
        popular.getOrNull(left.first()) != null -> " ${title(left.first())} is the best known one you haven’t."
        else -> " ${title(left.first())} is the next one you haven’t."
    }
    DetailBody(ui, rows) {
        DetailText(said, palette, lines = 5)
        DetailFacts(
            listOf(
                "Played" to if (history.totalPlays == 0) "never" else FanartMusicRules.count(history.totalPlays, "song"),
                "Time" to listenedText(history.listenedSeconds),
                "First" to (history.firstAtMs?.let(::monthYear) ?: "not yet"),
                "Last" to (history.lastAtMs?.let { whenText(it, now) } ?: "not yet"),
                "Not heard" to if (history.never.isEmpty()) "none" else "${FanartDetailRules.songs(history.never.size)}, ${FanartDetailRules.length(history.neverSeconds)}",
                "Often skipped" to FanartDetailRules.songs(history.oftenSkipped.size),
            ),
            palette, Modifier.offset(y = 290.dp),
        )
    }
}

// ---- Cut to fit. ----

/** What was chosen on an album's details, for as long as the app runs. */
private object DetailChoices {
    val minutes = androidx.compose.runtime.mutableStateMapOf<String, Int>()
    val mood = androidx.compose.runtime.mutableStateMapOf<String, CutMood>()
    val corner = androidx.compose.runtime.mutableStateMapOf<String, SonicCorner>()
    val walk = androidx.compose.runtime.mutableStateMapOf<String, SonicWalk>()
    val kind = androidx.compose.runtime.mutableStateMapOf<String, CreditKind>()
    /** The whole album: no limit. */
    const val ALL = 0
}

@Composable
private fun AlbumDetail.Cut() {
    val id = album.browseId
    val minutes = (DetailChoices.minutes[id] ?: CUT_DEFAULT_MINUTES).takeIf { it != DetailChoices.ALL }
    val mood = DetailChoices.mood[id] ?: CutMood.BestOf
    val ready = CutPicks.available()
    val titles = remember(view.tracks) { view.tracks.map { it.title } }
    val lengths = remember(view.tracks) { view.tracks.map { it.durationSeconds } }
    val popular = remember(best, view.tracks) { trackPopularity(titles, best) }
    val bestOf = remember(titles, popular) { bestOfPick(titles, popular) }
    var picked by remember(id, mood) { mutableStateOf(CutPicks.peek(id, mood, titles.size)) }
    var asking by remember(id, mood) { mutableStateOf(false) }
    LaunchedEffect(id, mood) {
        if (!mood.ai || picked != null || !ready) return@LaunchedEffect
        asking = true
        picked = runCatching { CutPicks.load(id, artistName.orEmpty(), album.title, titles, lengths, mood) }.getOrNull()
        asking = false
    }
    val pick = (if (mood.ai) picked else bestOf) ?: bestOf
    val cut = remember(pick, view.tracks, minutes) { cutToFit(pick.order.filter { view.tracks.getOrNull(it)?.isAvailable == true }, lengths, minutes) }
    val order = remember(cut) { cut.order }
    val rows = buildList {
        add(
            DetailRow(MusicLine("time", "How long", end = minutes?.let { FanartRules.minutes(it) } ?: "no limit")) {
                menu("How long", listOf(album.title), CUT_TIMES.map { m -> MusicMenuItem(m?.let { "$it minutes" } ?: "No limit", if (m == minutes) MusicMenuTarget.NOW else null) { DetailChoices.minutes[id] = m ?: DetailChoices.ALL } })
            },
        )
        add(
            DetailRow(MusicLine("mood", "What for", end = mood.label)) {
                menu(
                    "What for", listOf(album.title),
                    CutMood.entries.filter { !it.ai || ready }.map { m -> MusicMenuItem(m.label, if (m == mood) MusicMenuTarget.NOW else m.brief.substringBefore(':')) { DetailChoices.mood[id] = m } },
                )
            },
        )
        add(DetailRow(MusicLine("play", "Play the cut", off = cut.indices.isEmpty())) { playSet(cut.indices) })
        add(DetailRow(MusicLine("save", "Save it as a playlist", off = cut.indices.isEmpty())) { if (cut.indices.isNotEmpty()) PlaylistPicker.request(cut.indices.mapNotNull { album.tracks.getOrNull(it)?.toPlaylistTrack(album) }) })
        view.tracks.indices.forEach { i ->
            val n = order[i]
            add(song(i, end = n?.toString(), off = n == null) { if (n != null) playSet(cut.indices, from = cut.indices.indexOf(i)) else source.play(i) })
        }
    }
    DetailBody(ui, rows) {
        FanartText(FanartDetailRules.length(cut.seconds), 150, FontWeight.Black, palette.text, Modifier.offset(y = (-24).dp).width(780.dp), lineHeight = 1f)
        FanartText("${cut.indices.size} of ${FanartMusicRules.count(view.tracks.size, "song")}, in the album’s order", 34, FontWeight.Light, palette.text, Modifier.offset(y = 146.dp).width(780.dp))
        DetailText(
            when {
                mood.ai && asking -> "Asking the AI which songs suit this"
                mood.ai && picked == null -> "The AI had no answer for this, so these are the best known songs."
                !ready -> (pick.why ?: "The songs most people play.") + " With an AI key in Settings it can also choose for a mood."
                else -> pick.why ?: "The songs most people play."
            },
            palette, Modifier.offset(y = 214.dp), lines = 5,
        )
        DetailFacts(listOfNotNull(pick.energy?.let { "Energy" to it }, pick.leavesOut?.takeIf { it.isNotBlank() }?.let { "Leaves out" to it }), palette, Modifier.offset(y = 470.dp))
    }
}

// ---- Sound. ----

private fun SonicCorner.words(): String = "${if (energetic) "energetic" else "calm"}, ${if (bright) "bright" else "warm"}"

@Composable
private fun AlbumDetail.Sound() {
    val id = album.browseId
    val tick by SoundPrintEvents.changes.collectAsState()
    val keys = remember(album, view) {
        album.tracks.indices.map { i ->
            val yt = album.tracks[i].videoId
            listOfNotNull("yt:$yt", view.tracks.getOrNull(i)?.videoId?.takeIf { it != yt }?.let { "addon:$it" })
        }
    }
    var prints by remember(id) { mutableStateOf<List<SoundPrint?>>(emptyList()) }
    LaunchedEffect(keys, tick) { prints = withContext(Dispatchers.Default) { keys.map { k -> k.firstNotNullOfOrNull { loadSoundPrint(it) } } } }
    var guesses by remember(id) { mutableStateOf(SonicGuesses.peek(id, view.tracks.size)) }
    var asking by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id) {
        if (guesses != null || !SonicGuesses.available() || artistName == null) return@LaunchedEffect
        asking = true
        guesses = runCatching { SonicGuesses.load(id, artistName, album.title, view.tracks.map { it.title }) }.getOrNull()
        asking = false
    }
    val places = remember(prints, guesses, view.tracks) { sonicPlaces(view.tracks.indices.map { prints.getOrNull(it) }, guesses.orEmpty()) }
    val corner = DetailChoices.corner[id] ?: SonicCorner.entries.maxBy { cornerSongs(places, it).size }
    val walk = DetailChoices.walk[id] ?: SonicWalk.Rise
    val inCorner = remember(places, corner) { cornerSongs(places, corner) }
    val path = remember(places, walk) { walkSongs(places, walk) }
    val placed = places.count { it != null }
    val rows = if (placed == 0) emptyList() else buildList {
        add(
            DetailRow(MusicLine("corner", "Mood", end = corner.words())) {
                menu("Mood", listOf(album.title), SonicCorner.entries.map { c -> MusicMenuItem(c.words().replaceFirstChar { it.uppercase() }, if (c == corner) MusicMenuTarget.NOW else FanartDetailRules.songs(cornerSongs(places, c).size)) { DetailChoices.corner[id] = c } })
            },
        )
        add(DetailRow(MusicLine("cornerPlay", "Shuffle that mood", end = FanartDetailRules.songs(inCorner.size), off = inCorner.isEmpty())) { playSet(inCorner, shuffled = true) })
        add(
            DetailRow(MusicLine("walk", "Way through", end = walk.words())) {
                menu("Way through", listOf(album.title), SonicWalk.entries.map { w -> MusicMenuItem(w.label, if (w == walk) MusicMenuTarget.NOW else w.words()) { DetailChoices.walk[id] = w } })
            },
        )
        add(DetailRow(MusicLine("walkPlay", "Play it that way", end = FanartDetailRules.songs(path.size), off = path.isEmpty())) { playSet(path) })
        view.tracks.indices.forEach { i -> add(song(i, end = places.getOrNull(i)?.let { if (it.measured) null else "guess" } ?: if (places.getOrNull(i) == null) "not yet" else null)) }
    }
    DetailBody(
        ui, rows,
        empty = when {
            asking -> "Asking the AI how this album’s songs sound"
            SonicGuesses.available() -> "Play a song of this album: Nuvio listens to it and puts it on the map."
            else -> "Play a song of this album: Nuvio listens to it and puts it on the map. With an AI key in Settings it guesses the rest."
        },
    ) { at -> SoundMap(places, path, inFocus = at - FIRST_SONG, playing = source.row, names = view.tracks, palette = palette) }
}

/** The rows of Sound before the songs. */
private const val FIRST_SONG = 4

private fun SonicWalk.words(): String = when (this) {
    SonicWalk.Rise -> "calm to energetic"
    SonicWalk.Fall -> "energetic to calm"
    SonicWalk.Loop -> "once around"
    SonicWalk.Drift -> "one step at a time"
}

/** Up is energetic, right is bright. A full dot was heard, a ring is a guess; the pink line is the way through. */
@Composable
private fun SoundMap(places: List<SonicPoint?>, path: List<Int>, inFocus: Int, playing: Int, names: List<MusicTrack>, palette: FanartPalette) {
    val w = 780f
    val h = 580f
    // The dots keep clear of the four words at the sides.
    fun x(p: SonicPoint) = 40f + p.bright * (w - 80f)
    fun y(p: SonicPoint) = 64f + (1f - p.energy) * (h - 128f)
    val ink = palette.text
    val sides = remember(places, path) { FanartDetailRules.mapNames(places.map { p -> p?.let { x(it) / w to y(it) / h } }, path, w, h, NAME, 40f) }
    Canvas(Modifier.fillMaxSize()) {
        val u = size.width / w
        drawLine(ink.copy(alpha = 0.25f), Offset(0f, h / 2 * u), Offset(w * u, h / 2 * u), 2f * u)
        drawLine(ink.copy(alpha = 0.25f), Offset(w / 2 * u, 48f * u), Offset(w / 2 * u, (h - 48f) * u), 2f * u)
        val at = path.mapNotNull { places.getOrNull(it) }
        if (at.size > 1) {
            val line = Path()
            at.forEachIndexed { i, p -> if (i == 0) line.moveTo(x(p) * u, y(p) * u) else line.lineTo(x(p) * u, y(p) * u) }
            drawPath(line, FanartInk.Accent, style = Stroke(5f * u, join = StrokeJoin.Miter, pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f * u, 12f * u))))
        }
    }
    FanartText("Energetic", 28, FontWeight.SemiBold, ink, Modifier.width(780.dp), align = TextAlign.Center)
    FanartText("Calm", 28, FontWeight.SemiBold, ink, Modifier.offset(y = 544.dp).width(780.dp), align = TextAlign.Center)
    FanartText("Warm", 28, FontWeight.SemiBold, ink, Modifier.offset(y = 544.dp).width(200.dp))
    FanartText("Bright", 28, FontWeight.SemiBold, ink, Modifier.offset(580.dp, 544.dp).width(200.dp), align = TextAlign.End)
    places.forEachIndexed { i, p ->
        if (p == null) return@forEachIndexed
        val focus = i == inFocus
        val right = sides.getOrNull(i) ?: if (focus) x(p) < w * 0.6f else return@forEachIndexed
        // One name is heavy: the others stand back while the list is on a song.
        val strength by animateFloatAsState(if (focus) 1f else if (inFocus in places.indices) 0.65f else 0.9f, tween(FanartMotion.FADE_MS), label = "mapName")
        Box(
            Modifier.offset((if (right) x(p) + 20f else x(p) - 20f - NAME).dp, (y(p) - 20f).dp).size(NAME.dp, 40.dp),
            contentAlignment = if (right) Alignment.CenterStart else Alignment.CenterEnd,
        ) { 
            // The line passes behind the names, not through them.
            Box(Modifier.background(palette.page)) {
                FanartText(names.getOrNull(i)?.title.orEmpty(), 26, if (focus) FontWeight.Black else FontWeight.Light, ink, Modifier.padding(horizontal = 4.dp).alpha(strength))
            }
        }
    }
    // The dots over the names, so none is half behind a neighbour's.
    Canvas(Modifier.fillMaxSize()) {
        val u = size.width / w
        places.forEachIndexed { i, p ->
            if (p == null) return@forEachIndexed
            val r = (if (i == inFocus) 17f else 11f) * u
            val c = Offset(x(p) * u, y(p) * u)
            val colour = if (i == playing) FanartInk.Accent else ink
            if (p.measured) drawCircle(colour, r, c) else {
                drawCircle(palette.page, r, c)
                drawCircle(colour, r, c, style = Stroke(4f * u))
            }
        }
    }
}

private const val NAME = 210f

// ---- Lineage. ----

@Composable
private fun AlbumDetail.Heritage() {
    val id = album.browseId
    val year = lineageYear(album.year)
    val ready = LineagePicks.available()
    val artistId = (album.artists.firstOrNull { artistName != null && it.name == artistName } ?: album.artists.firstOrNull())?.browseId
    var found by remember(id) {
        mutableStateOf(if (year != null && artistName != null) LineagePicks.peek(id, artistName, year) ?: OpenLineage.peek(id, artistName, year) else null)
    }
    var asked by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id) {
        if (year == null || artistName == null) return@LaunchedEffect
        val kept = found
        if (kept != null && (kept.byAi || !ready)) return@LaunchedEffect
        // The open data is asked beside the AI, so a slow AI does not hold the page; its answer takes over when it comes.
        coroutineScope {
            val open = if (kept != null) null else launch {
                val data = runCatching { OpenLineage.load(id, artistName, artistId, year) }.getOrNull()
                if (data != null && found?.byAi != true) found = data
            }
            if (ready) runCatching { LineagePicks.load(id, artistName, album.title, year) }.getOrNull()?.let {
                open?.cancel()
                found = it
            }
        }
        asked = true
    }
    val scope = rememberCoroutineScope()
    val before = remember(found, library.artists) { found?.before.orEmpty().map { it to findInLibrary(it, library.artists)?.release } }
    val after = remember(found, library.artists) { found?.after.orEmpty().map { it to findInLibrary(it, library.artists)?.release } }
    fun playAll(side: List<Pair<LineageRecord, LibraryRelease?>>) {
        val have = side.mapNotNull { it.second }
        if (have.isEmpty()) return
        onPlayed()
        scope.launch { playTopAlbums(catalog, have, shuffled = false) }
    }
    val shown = ArrayList<Pair<LineageRecord, LibraryRelease?>?>()
    val rows = buildList {
        fun record(side: String, i: Int, of: Pair<LineageRecord, LibraryRelease?>) {
            val (record, have) = of
            shown += of
            add(
                DetailRow(MusicLine("$side$i", record.title, listOf(record.artist), end = record.year.toString(), off = have == null)) {
                    have?.ytBrowseId?.let { state.go(MusicPlace.Album(it)) } ?: state.search("${record.artist} ${record.title}")
                },
            )
        }
        before.sortedBy { it.first.year }.forEachIndexed { i, r -> record("b", i, r) }
        if (before.isNotEmpty() || after.isNotEmpty()) {
            shown += null
            add(DetailRow(MusicLine("here", album.title, end = album.year, marked = true)) { state.go(MusicPlace.Album(id)) })
        }
        after.sortedBy { it.first.year }.forEachIndexed { i, r -> record("a", i, r) }
        if (before.any { it.second != null }) { shown += null; add(DetailRow(MusicLine("roots", "Play what came before")) { playAll(before) }) }
        if (after.any { it.second != null }) { shown += null; add(DetailRow(MusicLine("branches", "Play what came after")) { playAll(after) }) }
    }
    DetailBody(
        ui, rows,
        empty = when {
            year == null -> "This album has no year to start from."
            !asked && found == null -> "Looking for the records around it"
            else -> "Nothing found around this album. Nuvio looks again tomorrow."
        },
    ) { at ->
        val on = shown.getOrNull(at)
        if (on != null && year != null) {
            val (record, have) = on
            FanartText(record.year.toString(), 150, FontWeight.Black, palette.text, Modifier.offset(y = (-24).dp).width(780.dp), lineHeight = 1f)
            FanartFacts(listOf(FanartDetailRules.gap(year, record.year), if (have != null) "in your library" else "press OK to look for it"), 34, FontWeight.SemiBold, palette.text, Modifier.offset(y = 146.dp).width(780.dp))
            DetailText(record.why, palette, Modifier.offset(y = 214.dp), lines = 2)
        }
        val thread = if (on == null) listOfNotNull(found?.beforeThread, found?.afterThread).joinToString(" ") else if (year != null && on.first.year < year) found?.beforeThread else found?.afterThread
        if (!thread.isNullOrBlank()) DetailText(thread, palette, Modifier.offset(y = if (on == null) 0.dp else 330.dp), lines = 4)
        found?.let { f -> FanartText(if (f.byAi) "Written by the AI, may be wrong" else f.sources.orEmpty(), 28, FontWeight.Light, palette.text, Modifier.offset(y = 536.dp).width(780.dp)) }
    }
}

// ---- People. ----

@Composable
private fun AlbumDetail.People() {
    val id = album.browseId
    val tick by PeopleCreditsBook.changes.collectAsState()
    var credits by remember(id, tick) { mutableStateOf<AlbumCredits?>(artistName?.let { PeopleCreditsBook.peek(it, album.title) }) }
    var asked by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id) {
        if (credits != null || artistName == null) return@LaunchedEffect
        credits = PeopleCreditsBook.load(artistName, album.title, id)
        asked = true
    }
    var kept by remember { mutableStateOf<Map<String, AlbumCredits>>(emptyMap()) }
    LaunchedEffect(tick) { kept = withContext(Dispatchers.Default) { PeopleCreditsBook.allKept() } }
    val people = remember(credits) { creditPeople(credits?.credits.orEmpty()) }
    val counts = remember(people) { creditCounts(people) }
    val kind = DetailChoices.kind[id]?.takeIf { (counts[it] ?: 0) > 0 }
    val shown = remember(people, kind) { people.filter { kind == null || kind in it.kinds } }
    val here = artistName?.let { creditsKey(it, album.title) }.orEmpty()
    fun songsOf(p: com.nuvio.app.features.music.library.CreditPerson): List<Int> = if (p.wholeAlbum) view.tracks.indices.toList() else p.tracks.map { it - 1 }.filter { it in view.tracks.indices }.sorted()
    fun artistOf(p: com.nuvio.app.features.music.library.CreditPerson): LibraryArtist? =
        library.artists.firstOrNull { a -> if (p.mbid != null) a.musicBrainzId == p.mbid else songKey(a.name) == songKey(p.name) }
    fun open(p: com.nuvio.app.features.music.library.CreditPerson) {
        val theirs = elsewhere(p, kept, here)
        menu(
            p.name, listOf(p.what),
            listOfNotNull(
                songsOf(p).takeIf { it.isNotEmpty() }?.let { s -> MusicMenuItem("Play their songs here", FanartDetailRules.songs(s.size)) { playSet(s) } },
                artistOf(p)?.let { a -> MusicMenuItem("Artist", a.name) { state.go(MusicPlace.Artist(a.id, a.name)) } },
                MusicMenuItem("Look for them", "in Find") { state.search(p.name) },
            ) + theirs.map { r ->
                MusicMenuItem(r.album, listOf(r.artist, r.what).filter { it.isNotBlank() }.joinToString(", ")) { r.albumId?.let { state.go(MusicPlace.Album(it)) } ?: state.search("${r.artist} ${r.album}") }
            },
        )
    }
    val rows = if (people.isEmpty()) emptyList() else buildList {
        add(
            DetailRow(MusicLine("kind", "Show", end = kind?.plural?.lowercase() ?: "everyone")) {
                menu(
                    "Show", listOf(album.title),
                    listOf(MusicMenuItem("Everyone", people.size.toString()) { DetailChoices.kind.remove(id) }) +
                        CreditKind.entries.filter { (counts[it] ?: 0) > 0 }.map { k -> MusicMenuItem(k.plural, if (k == kind) MusicMenuTarget.NOW else counts[k].toString()) { DetailChoices.kind[id] = k } },
                )
            },
        )
        shown.forEach { p -> add(DetailRow(MusicLine(p.key, p.name, listOf(p.what)), hold = { open(p) }) { open(p) }) }
    }
    DetailBody(
        ui, rows,
        empty = when {
            artistName == null -> "This album has no artist to ask about."
            !asked && credits == null -> "Asking MusicBrainz who made it"
            credits == null -> "Couldn’t reach MusicBrainz. Nuvio asks again next time."
            else -> "MusicBrainz doesn’t say who made this album yet."
        },
    ) { at ->
        val p = shown.getOrNull(at - 1)
        if (p == null) {
            if (people.isNotEmpty()) {
                DetailText("${FanartMusicRules.count(people.size, "person", "people")} on this record, from MusicBrainz. ${people.first().name} is on it the most.", palette, lines = 3)
                DetailFacts(CreditKind.entries.map { it.plural to (counts[it] ?: 0).let { n -> if (n == 0) "none" else n.toString() } }, palette, Modifier.offset(y = 190.dp))
            }
            return@DetailBody
        }
        val theirs = remember(p, kept) { elsewhere(p, kept, here) }
        val songs = songsOf(p)
        FanartText(p.name, 60, FontWeight.Black, palette.text, Modifier.offset(y = (-10).dp).width(780.dp))
        DetailText(p.what, palette, Modifier.offset(y = 76.dp), lines = 2)
        DetailText(if (p.wholeAlbum) "On the whole album." else "On " + songs.joinToString(", ") { title(it) } + ".", palette, Modifier.offset(y = 186.dp), lines = 3)
        FanartText(if (theirs.isEmpty()) "Nothing else of yours yet" else "Also in your library", 34, FontWeight.Black, palette.text, Modifier.offset(y = 346.dp).width(780.dp))
        Column(Modifier.offset(y = 400.dp).width(780.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            theirs.take(4).forEach { r -> FanartFacts(listOf(r.album, r.artist), 32, FontWeight.Light, palette.text) }
        }
    }
}
