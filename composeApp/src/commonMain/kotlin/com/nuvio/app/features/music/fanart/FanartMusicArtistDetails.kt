// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.discover.DiscoverAiSettingsRepository
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartPalette
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicCatalog
import com.nuvio.app.features.music.MusicPlayer
import com.nuvio.app.features.music.MusicTopSong
import com.nuvio.app.features.music.booklet.SongStories
import com.nuvio.app.features.music.booklet.StartHere
import com.nuvio.app.features.music.library.ArtistTopSongs
import com.nuvio.app.features.music.library.DeezerTopSong
import com.nuvio.app.features.music.library.LibraryArtist
import com.nuvio.app.features.music.library.LibraryRelease
import com.nuvio.app.features.music.library.MusicLibraryRepository
import com.nuvio.app.features.music.library.MusicLibraryState
import com.nuvio.app.features.music.library.RELEASE_SECTIONS
import com.nuvio.app.features.music.library.ReleaseFilter
import com.nuvio.app.features.music.library.ReleaseGroup
import com.nuvio.app.features.music.library.SimilarArtist
import com.nuvio.app.features.music.library.SimilarTaste
import com.nuvio.app.features.music.library.StageWikipedia
import com.nuvio.app.features.music.library.StoryRuler
import com.nuvio.app.features.music.library.artistFactRows
import com.nuvio.app.features.music.library.artistStageFacts
import com.nuvio.app.features.music.library.artistStoryPoints
import com.nuvio.app.features.music.library.artistStoryRuler
import com.nuvio.app.features.music.library.artistStorySummary
import com.nuvio.app.features.music.library.buildDiscography
import com.nuvio.app.features.music.library.buildEraTimeline
import com.nuvio.app.features.music.library.dedupeKey
import com.nuvio.app.features.music.library.deezerFills
import com.nuvio.app.features.music.library.essentialAlbumIds
import com.nuvio.app.features.music.library.essentialRows
import com.nuvio.app.features.music.library.essentialsMix
import com.nuvio.app.features.music.library.filledTopSongs
import com.nuvio.app.features.music.library.groupLinks
import com.nuvio.app.features.music.library.isDemo
import com.nuvio.app.features.music.library.latestRelease
import com.nuvio.app.features.music.library.lensStoryBox
import com.nuvio.app.features.music.library.needsDeezerFill
import com.nuvio.app.features.music.library.parseGenreInput
import com.nuvio.app.features.music.library.passes
import com.nuvio.app.features.music.library.playTopAlbums
import com.nuvio.app.features.music.library.playsOnClick
import com.nuvio.app.features.music.library.releasePosition
import com.nuvio.app.features.music.library.rungArtist
import com.nuvio.app.features.music.library.selectTopAlbums
import com.nuvio.app.features.music.library.similarInLibrary
import com.nuvio.app.features.music.library.starterPath
import com.nuvio.app.features.music.nebula.AddonAlbumRef
import com.nuvio.app.features.music.nebula.AddonReleases
import com.nuvio.app.features.music.nebula.NebulaMusicSource
import com.nuvio.app.features.music.nebula.addonAlbumId
import com.nuvio.app.features.music.nebula.rememberAddonReleases
import com.nuvio.app.features.music.randomPlayableIndex
import com.nuvio.app.features.music.record.RecordPlay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * fork:fanart-look - all the details of an artist (Nick, Dec 23 2026). About: the story, the facts, where to start, links
 * and the library. Songs: the best known ones and the story of each. Records: every release, by kind, also those that do
 * not play here. Career: the turning points on a line of years. Similar: who else to hear. The rules are those of the page
 * of before (features/music/library), only the page is new.
 */

private class ArtistDetail(
    val artist: LibraryArtist,
    val ui: DetailUi,
    val library: MusicLibraryState,
    val catalog: MusicCatalog,
    val player: MusicPlayer,
    val addon: AddonReleases,
    val scope: CoroutineScope,
    val onPlayed: () -> Unit,
    val onRadio: (String, String) -> Unit,
    val onWrite: (MusicWriting) -> Unit,
) {
    val state get() = ui.state
    val palette get() = ui.palette
    val saved get() = library.contains(artist.id)

    fun menu(title: String, facts: List<String>, items: List<MusicMenuItem>, cover: String? = null) =
        state.lines(MusicMenuTarget.Lines(title, facts, artist.name, cover ?: artist.art.thumb, items))

    /** The music addon's copy of a release that YouTube Music doesn't have; any listing of the same record will do. */
    private fun addonRef(release: LibraryRelease): AddonAlbumRef? = if (release.ytBrowseId != null) null else artist.releases.firstNotNullOfOrNull { r ->
        if (r.ytBrowseId != null || r.dedupeKey() != release.dedupeKey()) null
        else addon.albumIdOf(r.key)?.let { AddonAlbumRef(it, artist.id, r.key, addon.addonKeyOf(r.key)) }
    }

    /** What opens a release: its YouTube Music id, else the addon's; null when it plays nowhere. */
    fun idOf(release: LibraryRelease): String? = release.ytBrowseId ?: addonRef(release)?.let(::addonAlbumId)

    private suspend fun read(release: LibraryRelease): MusicAlbum? = try {
        release.ytBrowseId?.let { catalog.album(it) } ?: addonRef(release)?.let { NebulaMusicSource.openAddonAlbum(it) }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Throwable) {
        null
    }

    /** Reads a release and hands it on; says so when it cannot be read. */
    fun with(release: LibraryRelease, plays: Boolean = false, then: (MusicAlbum) -> Unit) {
        if (plays) onPlayed()
        scope.launch { read(release)?.let(then) ?: NuvioToastController.show("Couldn’t open ${release.title}") }
    }

    fun play(release: LibraryRelease, shuffled: Boolean = false) =
        with(release, plays = true) { player.play(it, trackIndex = if (shuffled) randomPlayableIndex(it) else 0, shuffled = shuffled) }

    fun open(release: LibraryRelease) {
        val id = idOf(release)
        when {
            id == null -> releaseMenu(release)
            release.playsOnClick() -> play(release)
            else -> state.go(MusicPlace.Album(id, MusicCoverAlbum(id, release.title, artist.name, artist.id, release.year, release.art.cover)))
        }
    }

    fun releaseMenu(release: LibraryRelease) {
        val id = idOf(release)
        val versions = artist.releases.filter { it.dedupeKey() == release.dedupeKey() }
        menu(
            release.title, listOfNotNull(release.year, release.kind.label.lowercase()),
            listOfNotNull(
                if (id != null) MusicMenuItem("Play", release.title) { play(release) } else null,
                if (id != null) MusicMenuItem("Shuffle", "in any order") { play(release, shuffled = true) } else null,
                if (id != null) MusicMenuItem("Play as a record", "side A, then side B") { with(release, plays = true) { RecordPlay.start(it) } } else null,
                if (id != null) MusicMenuItem("Play next", "after this song") { with(release) { if (player.playNext(it)) NuvioToastController.show("Playing next: ${release.title}") } } else null,
                if (id != null) MusicMenuItem("Add to the queue", "after everything in it") { with(release) { if (player.enqueue(it)) NuvioToastController.show("Queued ${release.title}") } } else null,
                if (id != null) MusicMenuItem("Open", "songs and notes") { state.go(MusicPlace.Album(id)) } else null,
                if (id == null) MusicMenuItem("Look for it", "it isn’t on YouTube Music under this name") { state.search("${artist.name} ${release.title}") } else null,
                release.description?.takeIf { it.isNotBlank() }?.let { text -> MusicMenuItem("Read about it") { state.go(MusicPlace.Read(release.title, text)) } },
                if (versions.size > 1) MusicMenuItem("Other listings", versions.size.toString()) {
                    menu(
                        release.title, listOf("other listings"),
                        versions.map { v -> MusicMenuItem(v.title, listOfNotNull(v.year, v.trackCount?.let { FanartMusicRules.count(it, "song") }, if (v.ytBrowseId != null) "YouTube Music" else if (v.key in addon.keys) "your addon" else "doesn’t play here").joinToString(", ")) { open(v) } },
                        release.art.cover,
                    )
                } else null,
            ),
            release.art.cover,
        )
    }
}

/** What was chosen on an artist's records, for as long as the app runs. */
private object ArtistChoices {
    val filter = mutableStateMapOf<String, ReleaseFilter>()
    var playable by mutableStateOf(true)
}

@Composable
internal fun FanartArtistDetails(
    ui: DetailUi,
    library: MusicLibraryState,
    catalog: MusicCatalog,
    player: MusicPlayer,
    onPlayed: () -> Unit,
    onRadio: (artistId: String, name: String) -> Unit,
    onWrite: (MusicWriting) -> Unit,
    modifier: Modifier = Modifier,
) {
    val id = ui.place.id
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(id, attempt) { MusicLibraryRepository.openPreview(id, catalog) }
    val artist = library.artistOrPreview(id)
    Box(modifier) {
        DetailHead(ui, FanartDetailRules.ARTIST, artist?.name ?: ui.place.name.orEmpty(), listOfNotNull(artist?.genres?.firstOrNull()?.lowercase(), artist?.area ?: artist?.country)) { ui.state.setDetailLens(ui.place, it) }
        val failed = artist == null && id in library.previewFailed
        SideEffect {
            if (ui.lit) {
                ui.page.words = FanartDetailRules.ARTIST.size
                if (artist == null) {
                    ui.page.rows = emptyList()
                    ui.page.retry = if (failed) ({ attempt++ }) else null
                }
            }
        }
        if (artist == null) {
            FanartText(
                if (failed) "Couldn’t read this artist. Press OK to try again." else "Reading the artist", 40, FontWeight.ExtraLight, ui.palette.text,
                Modifier.offset(60.dp, 314.dp).width(1200.dp), maxLines = 3, lineHeight = 1.35f,
            )
            return@Box
        }
        LaunchedEffect(artist.id) { MusicLibraryRepository.ensureTopAlbums(artist.id) }
        val scope = rememberCoroutineScope()
        val detail = ArtistDetail(artist, ui, library, catalog, player, rememberAddonReleases(artist), scope, onPlayed, onRadio, onWrite)
        key(ui.lens) {
            when (ui.lens) {
                0 -> detail.About()
                1 -> detail.Songs()
                2 -> detail.Records()
                3 -> detail.Career()
                else -> detail.Similar()
            }
        }
    }
}

// ---- About. ----

@Composable
private fun ArtistDetail.About() {
    val wikipedia by produceState(StageWikipedia.peek(artist.name), artist.name) { value = StageWikipedia.load(artist.name) }
    val own = artist.biography?.takeIf { it.isNotBlank() }
    val story = own ?: wikipedia
    val from = if (own != null) artist.biographySource?.let { "from $it" } else "from Wikipedia"
    LaunchedEffect(artist.deezerId) { artist.deezerId?.let { ArtistTopSongs.ensure(it) } }
    // Where to start: one short line of the AI per artist, kept.
    val top = remember(artist) { selectTopAlbums(artist).let { t -> t.releases.take(t.rankedCount) } }
    var start by remember(artist.name) { mutableStateOf(StartHere.peek(artist.name)) }
    LaunchedEffect(artist.name, top.size) {
        if (start == null && top.size >= 2) start = StartHere.forArtist(artist.name, top.map { r -> r.title + r.year?.let { " ($it)" }.orEmpty() }, ArtistTopSongs.state.value[artist.deezerId ?: 0L].orEmpty().take(5).map { it.title })
    }
    val path = remember(start, top) { start?.let { text -> starterPath(text, top.map { it.title }).map { top[it] } }.orEmpty() }
    val uri = LocalUriHandler.current
    val working = library.working[artist.id] != null
    val best = remember(artist) { selectTopAlbums(artist).releases }
    val latest = remember(artist) { latestRelease(artist.releases)?.takeIf { it.isPlayable } }
    val rows = buildList {
        if (artist.channelMismatch) artist.suggestedChannelId?.let { other ->
            add(DetailRow(MusicLine("other", "Open the ${artist.name} you may mean")) { state.go(MusicPlace.Details(other, artist = true, name = artist.name)) })
        }
        if (story != null) add(DetailRow(MusicLine("read", "Read the story")) { state.go(MusicPlace.Read(artist.name, story, from)) })
        if (own != null && wikipedia != null) add(DetailRow(MusicLine("wiki", "Read Wikipedia’s")) { state.go(MusicPlace.Read(artist.name, wikipedia.orEmpty(), "from Wikipedia")) })
        if (path.size >= 2) add(DetailRow(MusicLine("start", "Start here", listOf(path.joinToString(", ") { it.title }))) { onPlayed(); scope.launch { playTopAlbums(catalog, path, shuffled = false) } })
        if (best.isNotEmpty()) add(DetailRow(MusicLine("top", "Play the top albums", end = best.size.toString())) { onPlayed(); scope.launch { playTopAlbums(catalog, best, shuffled = false) } })
        if (latest != null) add(DetailRow(MusicLine("latest", "Play the newest", listOf(latest.title), end = latest.year)) { play(latest) })
        artist.releases.filter { idOf(it) != null && !it.isDemo() }.takeIf { it.isNotEmpty() }?.let { all ->
            add(DetailRow(MusicLine("any", "Play any album")) { play(all.random(), shuffled = true) })
        }
        add(DetailRow(MusicLine("radio", "Radio", listOf("songs like theirs"))) { onRadio(artist.id, artist.name) })
        val links = groupLinks(artist.links)
        if (links.isNotEmpty()) add(
            DetailRow(MusicLine("links", "Links", end = links.values.sumOf { it.size }.toString())) {
                menu("Links", listOf(artist.name), links.flatMap { (group, all) -> all.map { l -> MusicMenuItem(l.label, group.label.lowercase(), stays = true) { runCatching { uri.openUri(l.url) } } } })
            },
        )
        if (saved) {
            add(
                DetailRow(MusicLine("genres", "Say what they play", end = artist.manualGenres.firstOrNull())) {
                    onWrite(MusicWriting("What ${artist.name} plays, up to three, with commas", artist.manualGenres.joinToString(", ")) { MusicLibraryRepository.setManualGenres(artist.id, parseGenreInput(it)) })
                },
            )
            add(DetailRow(MusicLine("refresh", if (working) "Reading it all again" else "Read it all again", off = working)) { if (!working) MusicLibraryRepository.refresh(artist.id, catalog) })
        } else add(DetailRow(MusicLine("add", "Add to the library")) { MusicLibraryRepository.add(artist.id, catalog); NuvioToastController.show("Adding ${artist.name}") })
        add(DetailRow(MusicLine("more", if (saved) "Favourite, remove, queue" else "Shuffle, queue")) { state.go(MusicPlace.Menu(MusicMenuTarget.Artist(artist.id, artist.name))) })
    }
    val discography = remember(artist.releases, addon.keys) { buildDiscography(artist.releases, false, ReleaseFilter.All, addon.keys) }
    val facts = remember(artist, discography) { (artistStageFacts(artist, discography.totalCount, discography.playableCount) + artistFactRows(artist)).distinctBy { it.first } }
    DetailBody(ui, rows.map { r -> DetailRow(r.line, { state.go(MusicPlace.Menu(MusicMenuTarget.Artist(artist.id, artist.name))) }, r.run) }) {
        DetailText(
            when {
                artist.channelMismatch -> "These albums don’t match the ${artist.name} that MusicBrainz knows, so their story and pictures are left out."
                story != null -> story
                else -> "No story of ${artist.name} yet."
            },
            palette, lines = 5,
        )
        DetailFacts(facts.take(7), palette, Modifier.offset(y = 268.dp))
    }
}

// ---- Songs. ----

@Composable
private fun ArtistDetail.Songs() {
    val listed by produceState<List<MusicTopSong>?>(null, artist.id) {
        value = try {
            catalog.artist(artist.id)?.topSongs.orEmpty()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            emptyList()
        }
    }
    // Fewer than ten on YouTube Music: Deezer's best known ones fill the rest.
    val more by produceState<List<DeezerTopSong>>(emptyList(), artist.deezerId, listed) {
        val id = artist.deezerId
        val have = listed
        if (id != null && have != null && needsDeezerFill(have)) {
            ArtistTopSongs.ensure(id)
            value = ArtistTopSongs.state.value[id].orEmpty()
        }
    }
    val fills = remember(listed, more, artist.releases) { deezerFills(listed.orEmpty(), more, artist.releases) }
    var albums by remember(artist.id) { mutableStateOf<Map<String, MusicAlbum>>(emptyMap()) }
    LaunchedEffect(listed, fills) {
        val songs = listed ?: return@LaunchedEffect
        for (id in (essentialAlbumIds(songs) + fills.map { it.browseId }).distinct()) if (id !in albums) {
            val album = try {
                catalog.album(id)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                null
            }
            if (album != null) albums = albums + (id to album)
        }
    }
    val best = remember(listed, fills, albums) { essentialRows(listed.orEmpty() + filledTopSongs(fills, albums), albums) }
    val mix = remember(best) { essentialsMix(artist.id, artist.name, artist.art.thumb, best) }
    val rows = best.map { song ->
        DetailRow(
            MusicLine("song:${song.videoId}", song.title, end = song.durationSeconds.takeIf { it > 0 }?.let { FanartMusicRules.time(it * 1000L) }),
            hold = { mix?.tracks?.firstOrNull { it.videoId == song.videoId }?.let { t -> state.go(MusicPlace.Menu(MusicMenuTarget.Track(t.copy(coverUrl = t.coverUrl ?: song.coverUrl, albumTitle = song.albumTitle, albumBrowseId = song.albumBrowseId)))) } },
        ) {
            mix?.let { m -> onPlayed(); player.play(m, trackIndex = m.tracks.indexOfFirst { it.videoId == song.videoId }.coerceAtLeast(0)) }
        }
    }
    DetailBody(ui, rows, empty = if (listed == null) "Reading the songs" else "YouTube Music lists no songs for ${artist.name}.") { at ->
        val song = best.getOrNull(at) ?: return@DetailBody
        var story by remember(song.title) { mutableStateOf(SongStories.peek(artist.name, song.title)) }
        LaunchedEffect(song.title) {
            val kept = story
            if (kept != null && (kept.ai || !DiscoverAiSettingsRepository.snapshot().isConfigured)) return@LaunchedEffect
            delay(700)
            runCatching { SongStories.load(artist.name, song.title, wantAi = true, backup = true) }.getOrNull()?.let { story = it }
        }
        DetailCover(song.coverUrl, palette)
        DetailFacts(listOfNotNull("No." to song.rank.toString(), song.albumTitle?.let { "On" to it }), palette, Modifier.offset(y = 344.dp))
        DetailText(lensStoryBox(story)?.text ?: "", palette, Modifier.offset(y = 444.dp), lines = 3)
    }
}

// ---- Records. ----

@Composable
private fun ArtistDetail.Records() {
    val keys = addon.keys
    val filter = ArtistChoices.filter[artist.id] ?: ReleaseFilter.All
    val playable = ArtistChoices.playable
    val discography = remember(artist.releases, playable, filter, keys) { buildDiscography(artist.releases, playable, filter, keys) }
    val groups: List<ReleaseGroup> = remember(artist.releases, playable, filter, keys) {
        if (filter == ReleaseFilter.Demos) discography.demos else {
            val line = buildEraTimeline(artist.releases)
            val all = (line.eras.flatMap { it.groups }.sortedWith(compareByDescending<ReleaseGroup> { releasePosition(it.primary) ?: 0.0 }.thenBy { it.primary.title }) + line.undated)
                .filter { it.passes(playable, filter, keys) }
            RELEASE_SECTIONS.flatMap { (_, kinds) -> all.filter { it.kind in kinds } }
        }
    }
    val rows = buildList {
        add(
            DetailRow(MusicLine("filter", "Show", end = filter.label.lowercase())) {
                menu("Show", listOf(artist.name), discography.filterCounts.map { (f, n) -> MusicMenuItem(f.label, if (f == filter) MusicMenuTarget.NOW else n.toString()) { ArtistChoices.filter[artist.id] = f } })
            },
        )
        add(DetailRow(MusicLine("playable", "Only what plays here", end = if (playable) "yes" else "no")) { ArtistChoices.playable = !playable })
        groups.forEach { g ->
            val r = g.primary
            add(DetailRow(MusicLine("r:${r.key}", r.title, listOfNotNull(r.kind.label.lowercase().takeIf { it != "album" }), end = r.year, off = idOf(r) == null), hold = { releaseMenu(r) }) { open(r) })
        }
    }
    DetailBody(ui, rows) { at ->
        val r = groups.getOrNull(at - 2)?.primary
        if (r == null) {
            DetailText(
                "${discography.playableCount} of ${FanartMusicRules.count(discography.totalCount, "record")} play here." + if (groups.isEmpty()) if (library.working[artist.id] != null) " Nuvio is still reading them." else " Nothing fits this choice: show all, or also what does not play." else "",
                palette, lines = 3,
            )
            DetailFacts(discography.filterCounts.filterKeys { it != ReleaseFilter.All }.map { (f, n) -> f.label to n.toString() }, palette, Modifier.offset(y = 160.dp))
            return@DetailBody
        }
        DetailCover(r.art.cover, palette)
        DetailFacts(
            listOfNotNull(
                (r.releaseDate ?: r.year)?.let { "Released" to it },
                listOfNotNull(r.trackCount?.let { FanartMusicRules.count(it, "song") }, r.durationSeconds?.let { FanartRules.minutes(it / 60) }).takeIf { it.isNotEmpty() }?.let { "Length" to it.joinToString(", ") },
                r.label?.let { "Label" to it.substringBefore(" / ") },
                (r.style ?: r.genres.firstOrNull())?.let { "Style" to it },
                if (idOf(r) == null) "Plays" to "not here: OK looks for it" else if (r.ytBrowseId == null) "Plays" to "from your addon, lossless" else null,
            ).take(3),
            palette, Modifier.offset(y = 344.dp),
        )
        DetailText(r.description.orEmpty(), palette, Modifier.offset(y = 484.dp), lines = 2)
    }
}

// ---- Career. ----

@Composable
private fun ArtistDetail.Career() {
    val keys = addon.keys
    val points = remember(artist, keys) { artistStoryPoints(artist, keys) }
    val ruler = remember(points) { artistStoryRuler(artist, points) }
    val summary = remember(artist) { artistStorySummary(artist) }
    val rows = if (points.size < 2) emptyList() else points.map { p ->
        DetailRow(MusicLine("p:${p.release.key}", p.release.title, listOf(p.kind.label.lowercase()), end = p.year.toString(), off = idOf(p.release) == null), hold = { releaseMenu(p.release) }) { open(p.release) }
    }
    DetailBody(ui, rows, empty = "Not enough records with a year to tell a career by.") { at ->
        val p = points.getOrNull(at) ?: return@DetailBody
        if (rows.isEmpty()) return@DetailBody
        DetailCover(p.release.art.cover, palette)
        FanartText(p.year.toString(), 120, FontWeight.Black, palette.text, Modifier.offset(350.dp, 0.dp).width(430.dp), lineHeight = 1f)
        FanartText(p.line, 34, FontWeight.Light, palette.text, Modifier.offset(354.dp, 140.dp).width(426.dp), maxLines = 4, lineHeight = 1.3f)
        if (ruler != null) CareerLine(ruler, p.year, palette, Modifier.offset(y = 390.dp))
        FanartText(summary.orEmpty().replace(" · ", ", "), 32, FontWeight.Light, palette.text, Modifier.offset(y = 530.dp).width(780.dp))
    }
}

/** The years to scale: a tick for each studio album, the pink one is the row in focus, and the longest break left open. */
@Composable
private fun CareerLine(ruler: StoryRuler, at: Int, palette: FanartPalette, modifier: Modifier) {
    val span = (ruler.to - ruler.from).coerceAtLeast(1).toFloat()
    val ink = palette.text
    Box(modifier.size(780.dp, 120.dp)) {
        Canvas(Modifier.size(780.dp, 60.dp)) {
            val u = size.width / 780f
            fun x(year: Int) = (6f + (year - ruler.from) / span * 768f) * u
            val y = 30f * u
            val from = ruler.gapFrom
            val to = ruler.gapTo
            if (from != null && to != null) {
                drawLine(ink, Offset(x(ruler.from), y), Offset(x(from), y), 4f * u)
                drawLine(ink, Offset(x(to), y), Offset(x(ruler.to), y), 4f * u)
            } else drawLine(ink, Offset(x(ruler.from), y), Offset(x(ruler.to), y), 4f * u)
            ruler.albumYears.forEach { drawLine(ink, Offset(x(it), y - 14f * u), Offset(x(it), y + 14f * u), 4f * u) }
            drawRect(FanartInk.Accent, Offset(x(at) - 6f * u, 0f), Size(12f * u, 60f * u))
        }
        FanartText(ruler.from.toString(), 28, FontWeight.Light, ink, Modifier.offset(y = 70.dp).width(150.dp))
        FanartText(ruler.to.toString(), 28, FontWeight.Light, ink, Modifier.offset(630.dp, 70.dp).width(150.dp), align = TextAlign.End)
        val from = ruler.gapFrom
        val to = ruler.gapTo
        if (from != null && to != null) FanartText("a break of ${to - from} years", 28, FontWeight.Light, ink, Modifier.offset(180.dp, 70.dp).width(420.dp), align = TextAlign.Center)
    }
}

// ---- Similar. ----

@Composable
private fun ArtistDetail.Similar() {
    val names by produceState<List<SimilarArtist>?>(null, artist.name) {
        value = try {
            SimilarTaste.forArtist(artist.name).orEmpty()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            emptyList()
        }
    }
    val yours = remember(artist.id, library.artists) { similarInLibrary(artist, library.artists, limit = 6) }
    val byName = remember(library.artists) { library.artists.associateBy { it.name.lowercase() } }
    val all = remember(yours, names, byName) {
        (names.orEmpty().map { it.name to byName[it.name.lowercase()] } + yours.map { it.name to it }).distinctBy { it.first.lowercase() }.filter { it.second?.id != artist.id }
    }
    val rows = all.map { (name, have) ->
        val go: () -> Unit = {
            if (have != null) state.go(MusicPlace.Artist(have.id, have.name)) else scope.launch {
                val before = state.place
                val found = try {
                    rungArtist(catalog, name)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    null
                }
                if (found == null) NuvioToastController.show("$name isn’t on YouTube Music") else if (state.place == before) state.go(MusicPlace.Artist(found.browseId, found.name))
            }
        }
        DetailRow(MusicLine("s:$name", name, end = if (have != null) "yours" else null), hold = { if (have != null) state.go(MusicPlace.Menu(MusicMenuTarget.Artist(have.id, have.name))) else go() }, run = go)
    }
    DetailBody(ui, rows, empty = if (names == null) "Looking for who else to hear" else "Nobody found.") { at ->
        val (name, have) = all.getOrNull(at) ?: return@DetailBody
        // A name from the charts has no picture yet; the words stay where they are.
        have?.art?.thumb?.let { DetailCover(it, palette) }
        FanartText(name, 60, FontWeight.Black, palette.text, Modifier.offset(y = 344.dp).width(780.dp))
        DetailText(
            if (have == null) "People who play ${artist.name} also play them. OK opens their page."
            else have.biography?.takeIf { it.isNotBlank() } ?: (have.genres.take(3).joinToString(", ") { it.lowercase() }.ifBlank { "In your library." }),
            palette, Modifier.offset(y = 430.dp), lines = 3,
        )
    }
}
