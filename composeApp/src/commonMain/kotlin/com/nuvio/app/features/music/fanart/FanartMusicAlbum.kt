// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.home.fanart.FanartFacts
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
import com.nuvio.app.features.music.MusicTrackTap
import com.nuvio.app.features.music.albumArtistToPreview
import com.nuvio.app.features.music.booklet.cutAtSentence
import com.nuvio.app.features.music.holds
import com.nuvio.app.features.music.library.ArtistTopSongs
import com.nuvio.app.features.music.library.LibraryAlbumInfo
import com.nuvio.app.features.music.library.LibraryArtist
import com.nuvio.app.features.music.library.LibraryRelease
import com.nuvio.app.features.music.library.MusicLibraryRepository
import com.nuvio.app.features.music.library.MusicLibraryState
import com.nuvio.app.features.music.library.trackPopularity
import com.nuvio.app.features.music.libraryEdition
import com.nuvio.app.features.music.musicTrackTap
import com.nuvio.app.features.music.nebula.MusicSource
import com.nuvio.app.features.music.nebula.NebulaAlbumController
import com.nuvio.app.features.music.nebula.NebulaMusicSource
import com.nuvio.app.features.music.nebula.NebulaOffer
import com.nuvio.app.features.music.nebula.parseAddonAlbumId
import com.nuvio.app.features.music.nebula.rememberNebulaAlbumController
import com.nuvio.app.features.music.playingIndexIn
import com.nuvio.app.features.music.rememberBookletUi
import com.nuvio.app.features.music.rememberMusicLoad

/*
 * fork:fanart-look - the right side of an album's page: its name, then Songs, Notes or More. The cover beside it, as high
 * as the screen, belongs to [MusicCovers], so it can fly in from the wall. What plays and from where (the music addon's
 * lossless copy, a jump inside a queue that already plays) is as on the page of before.
 */
@Composable
internal fun FanartAlbumPane(
    place: MusicPlace.Album,
    state: FanartMusicState,
    page: MusicAlbumPage,
    library: MusicLibraryState,
    plays: Map<String, Int>,
    catalog: MusicCatalog,
    player: MusicPlayer,
    palette: FanartPalette,
    onPlayed: () -> Unit,
    onRadio: (artistId: String, name: String) -> Unit,
    onCover: (String?) -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var attempt by remember { mutableIntStateOf(0) }
    val load = rememberMusicLoad(place.id, attempt) {
        val addon = parseAddonAlbumId(place.id)
        if (addon != null) NebulaMusicSource.openAddonAlbum(addon) else catalog.album(place.id)?.let { libraryEdition(catalog, it) }
    }
    val album = (load as? MusicLoad.Loaded)?.value
    val here = state.under == place
    LaunchedEffect(album?.thumbnailUrl) { onCover(album?.thumbnailUrl) }

    val title = place.known?.title ?: album?.title.orEmpty()
    val artistRef = album?.artists?.firstOrNull()
    val artistName = place.known?.artist?.takeIf { it.isNotBlank() } ?: album?.artists?.joinToString(", ") { it.name }.orEmpty()
    val year = place.known?.year ?: album?.year
    Box(modifier) {
        MusicWords(
            listOf("Songs", "Notes", "More"), state.lens, palette.text, shadow = false,
            onWord = { state.lens = it; state.set(0, place) }, modifier = Modifier.offset(1140.dp, 54.dp),
        )
        Box(Modifier.offset(1140.dp, 146.dp).size(740.dp, 246.dp), contentAlignment = Alignment.BottomStart) {
            val size = FanartRules.titleSize(title, 144).coerceAtMost(if (title.length > 8) 118 else 144)
            // Three lines hold a long title whole, where two cut its last word.
            val three = title.length > 24
            FanartText(title, if (three) size.coerceAtMost(82) else size, FontWeight.Black, palette.text, Modifier.width(740.dp), maxLines = if (three || size < 70) 3 else 2, lineHeight = 0.98f)
        }
        if (album != null || place.known != null) Row(Modifier.offset(1140.dp, 408.dp).width(740.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            FanartText(artistName, 36, FontWeight.SemiBold, palette.text, Modifier.weight(1f, fill = false))
            FanartFacts(listOfNotNull(year, album?.tracks?.size?.let { FanartMusicRules.count(it, "song") }), 36, FontWeight.Light, palette.text, lead = true)
        }
        if (album != null) {
            AlbumLenses(album, place, state, page, here, library, plays, player, palette, onPlayed, onRadio)
        } else {
            val blocked = MusicRateLimit.isBlocked()
            SideEffect {
                if (here) {
                    page.lines = emptyList()
                    page.run = {}
                    page.hold = {}
                    page.start = null
                    page.retry = if (load == MusicLoad.Failed) ({ attempt++ }) else null
                }
            }
            FanartText(
                when {
                    load != MusicLoad.Failed -> "Reading the songs"
                    blocked -> "YouTube Music wants a pause. Press OK in about ${MusicRateLimit.secondsLeft().coerceAtLeast(15)} seconds."
                    else -> "Couldn’t read this album. Press OK to try again."
                },
                40, FontWeight.ExtraLight, palette.text, Modifier.offset(1140.dp, 520.dp).width(700.dp), maxLines = 3, lineHeight = 1.35f,
            )
        }
    }
}

/** Where an album plays from, and what OK on one of its songs does. */
internal class AlbumSource(
    val nebula: NebulaAlbumController?,
    val wantAddon: Boolean,
    /** The album as it plays: the addon's songs when they are chosen. */
    val view: MusicAlbum,
    /** The song of it that plays, or -1. */
    val row: Int,
    val start: (track: Int, shuffled: Boolean) -> Unit,
    /** Plays from a song: a jump when the album plays already. */
    val play: (track: Int) -> Unit,
)

/** The music addon's lossless copy, where the person has one set, and a jump inside a queue that already plays: as on the page of before. */
@Composable
internal fun rememberAlbumSource(album: MusicAlbum, player: MusicPlayer, onPlayed: () -> Unit): AlbumSource {
    val playing by player.state.collectAsState()
    val nebula = rememberNebulaAlbumController(album, player, 0)
    val wantAddon = nebula?.active == true
    val view = if (wantAddon) nebula?.preparedAlbum ?: album else album
    val loaded = playing.holds(album)
    val fresh = !loaded || (playing.track?.let(NebulaMusicSource::owns) == true) != wantAddon
    val start: (Int, Boolean) -> Unit = { track, shuffled ->
        val mode = playing.mode
        onPlayed()
        if (wantAddon) nebula?.play(track, mode, shuffled) else player.play(album, trackIndex = track, mode = mode, shuffled = shuffled)
    }
    return AlbumSource(
        nebula, wantAddon, view, row = if (loaded) playing.playingIndexIn(album) else -1, start = start,
        play = { track ->
            if (loaded && !fresh) when (val tap = musicTrackTap(playing, view, track, playing.mode)) {
                is MusicTrackTap.JumpInQueue -> {
                    onPlayed()
                    player.jumpTo(tap.trackIndex)
                }
                is MusicTrackTap.StartAlbum -> start(tap.trackIndex, false)
            } else start(track, false)
        },
    )
}

@Composable
private fun AlbumLenses(
    album: MusicAlbum,
    place: MusicPlace.Album,
    state: FanartMusicState,
    page: MusicAlbumPage,
    here: Boolean,
    library: MusicLibraryState,
    plays: Map<String, Int>,
    player: MusicPlayer,
    palette: FanartPalette,
    onPlayed: () -> Unit,
    onRadio: (String, String) -> Unit,
) {
    // An album found by search gets the same notes and the artist's other albums: its artist is looked up, not saved.
    val artistId = albumArtistToPreview(album)
    LaunchedEffect(artistId) { artistId?.let { MusicLibraryRepository.openPreview(it) } }
    val info: Pair<LibraryArtist, LibraryRelease>? = remember(album.browseId, library.artists, library.preview) {
        library.artistOfAlbum(album.browseId)?.let { a -> a.releaseOfAlbum(album.browseId)?.let { a to it } }
    }
    val artist = info?.first ?: artistId?.let(library::artistOrPreview)
    LaunchedEffect(artist?.deezerId) { artist?.deezerId?.let { ArtistTopSongs.ensure(it) } }
    val best = artist?.deezerId?.let { ArtistTopSongs.state.collectAsState().value[it] }.orEmpty()

    val source = rememberAlbumSource(album, player, onPlayed)
    val nebula = source.nebula
    val wantAddon = source.wantAddon
    val view = source.view
    val row = source.row

    val cover = MusicCoverAlbum(album.browseId, album.title, album.artists.firstOrNull()?.name.orEmpty(), artistId, album.year, album.thumbnailUrl)
    val songs = remember(view, row) {
        view.tracks.mapIndexed { i, t -> MusicLine("${i}:${t.videoId}", t.title, end = t.durationSeconds.takeIf { it > 0 }?.let { FanartMusicRules.time(it * 1000L) }, marked = i == row, off = !t.isAvailable) }
    }
    class More(val line: MusicLine, val run: () -> Unit)
    val more = buildList {
        add(More(MusicLine("shuffle", "Shuffle this album")) { source.start(view.tracks.indices.filter { view.tracks[it].isAvailable }.randomOrNull() ?: 0, true) })
        add(More(MusicLine("menu", "Play as a record, queue, playlist")) { state.go(MusicPlace.Menu(MusicMenuTarget.Album(place.known ?: cover))) })
        if (nebula?.offer is NebulaOffer.Available) add(
            More(MusicLine("addon", if (wantAddon) "Play from YouTube Music" else "Play the lossless copy", end = if (wantAddon) null else "addon")) { nebula?.choose(if (wantAddon) MusicSource.YouTube else MusicSource.Addon) },
        )
        if (artist != null) add(More(MusicLine("artist", artist.name, end = "artist")) { state.go(MusicPlace.Artist(artist.id, artist.name)) })
        if (artist != null) add(More(MusicLine("radio", "Songs like this", end = "radio")) { onRadio(artist.id, artist.name) })
        info?.let { (a, r) -> LibraryAlbumInfo(a, r).more }?.take(12)?.mapNotNull { r -> artist?.let { FanartMusicRules.album(it, r) } }?.forEach { a ->
            add(More(MusicLine("a:${a.id}", a.title, end = a.year)) { state.go(MusicPlace.Album(a.id, a)) })
        }
        add(More(MusicLine("details", "All the details")) { state.go(MusicPlace.Details(place.id, artist = false, name = place.known?.title ?: album.title)) })
    }
    val lines = if (state.lens == 2) more.map { it.line } else songs
    val index = FanartRules.clamp(state.index(place), lines.size)
    val run: (Int) -> Unit = { i -> if (state.lens == 2) more.getOrNull(i)?.run?.invoke() else if (view.tracks.getOrNull(i)?.isAvailable == true) source.play(i) }
    val hold: (Int) -> Unit = { i ->
        val track = if (state.lens == 0) view.tracks.getOrNull(i) else null
        state.go(
            MusicPlace.Menu(
                if (track == null) MusicMenuTarget.Album(place.known ?: cover)
                // A song's own cover and artists are the album's.
                else MusicMenuTarget.Track(track.copy(coverUrl = track.coverUrl ?: album.thumbnailUrl, albumTitle = album.title, albumBrowseId = album.browseId, artists = track.artists.ifEmpty { album.artists })),
            ),
        )
    }
    SideEffect {
        if (here) {
            page.lines = lines
            page.run = run
            page.hold = hold
            page.retry = null
            page.start = { shuffled -> source.start(if (shuffled) view.tracks.indices.filter { view.tracks[it].isAvailable }.randomOrNull() ?: 0 else 0, shuffled) }
        }
    }

    val listed by animateFloatAsState(if (state.lens == 1) 0f else 1f, tween(FanartMotion.FADE_MS), label = "albumList")
    if (listed > 0f) MusicLines(
        lines, index, resetKey = state.lens, ink = palette.text, width = 840, rowHeight = 70, rows = 8, thin = 40, heavy = 54,
        onLine = { i -> if (i == index) run(i) else state.set(i, place) },
        onLineSecondary = { i -> state.set(i, place); hold(i) },
        modifier = Modifier.offset(1080.dp, 490.dp).alpha(listed),
    )
    if (listed < 1f) {
        // Read only when they are asked for.
        val ui = rememberBookletUi(album, artist)
        val booklet = (ui as? BookletUi.Ready)?.booklet
        val story = booklet?.intro?.takeIf { it.isNotBlank() } ?: info?.second?.description?.takeIf { it.isNotBlank() } ?: album.wikipediaBlurb
        val popular = remember(best, view.tracks) { trackPopularity(view.tracks.map { it.title }, best) }
        val first = popular.withIndex().filter { it.value != null }.maxByOrNull { it.value ?: 0f }?.index?.let { view.tracks.getOrNull(it)?.title }
        val heard = plays[album.browseId] ?: 0
        Column(Modifier.offset(1140.dp, 506.dp).width(720.dp).alpha(1f - listed), verticalArrangement = Arrangement.spacedBy(26.dp)) {
            FanartText(
                story?.let { cutAtSentence(it.replace('\n', ' '), 330) } ?: if (ui == BookletUi.Loading) "Reading the notes" else "No notes for this album.",
                36, FontWeight.Light, palette.text, maxLines = 8, lineHeight = 1.36f,
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (first != null) Fact("Start with", first, "", palette)
                if (heard > 0) Fact("You played", FanartMusicRules.count(heard, "song"), "from it", palette)
            }
        }
    }
}

@Composable
private fun Fact(lead: String, word: String, tail: String, palette: FanartPalette) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FanartText(lead, 36, FontWeight.Light, palette.text)
        FanartText(word, 36, FontWeight.Black, palette.text, Modifier.weight(1f, fill = false))
        if (tail.isNotEmpty()) FanartText(tail, 36, FontWeight.Light, palette.text)
    }
}
