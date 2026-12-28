// FORK (Spyder): fork:curator, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.curator

import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.discover.DiscoverNotInterestedStorage
import com.nuvio.app.features.discover.DiscoverRecommendationsRepository
import com.nuvio.app.features.discover.TmdbBrowse
import com.nuvio.app.features.discover.TmdbBrowseKeyword
import com.nuvio.app.features.discover.TmdbBrowseMedia
import com.nuvio.app.features.discover.TmdbBrowseQuery
import com.nuvio.app.features.discover.TmdbBrowseSort
import com.nuvio.app.features.discover.normalizeTitleForMatch
import com.nuvio.app.features.discover.tmdbBrowseRegion
import com.nuvio.app.features.home.HomeRepository
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.shelves.ShelfFrameRules
import com.nuvio.app.features.home.shelves.ShelfTime
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.library.toMetaPreview
import com.nuvio.app.features.music.MusicAlbumSummary
import com.nuvio.app.features.music.MusicCatalog
import com.nuvio.app.features.music.defaultMusicCatalog
import com.nuvio.app.features.music.library.MusicLibraryRepository
import com.nuvio.app.features.music.library.ReleaseKind
import com.nuvio.app.features.search.SearchRepository
import com.nuvio.app.features.tmdb.TmdbSearchResult
import com.nuvio.app.features.tmdb.TmdbService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Finds real works in what the profile already has: its library, the rows that are loaded, TMDB when the user set it up, and
 * YouTube Music while Music is on. A few searches for one subject, never a walk through a library, and no model.
 *
 * Nuvio has no age limit of a profile. What a profile may see is what its own add-ons and library hold, TMDB is asked without adult
 * titles, and what was marked "Not interested" is left out here and again before anything is opened.
 */
internal object CuratorCatalog {
    private const val DOCUMENTARY = 99
    private const val WAIT_MS = 8_000L

    val musicOn: Boolean get() = MusicLibraryRepository.state.value.settings.tabEnabled
    private val music: MusicCatalog by lazy { defaultMusicCatalog() }

    private suspend fun <T> quietly(otherwise: T, ask: suspend () -> T): T = try {
        ask()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        otherwise
    }

    fun allowed(ref: CuratorRef): Boolean = "${ref.type.orEmpty().lowercase()}:${ref.mediaId}" !in runCatching { DiscoverNotInterestedStorage.load() }.getOrDefault(emptySet())

    // ---- One shape for everything. ----

    fun ref(item: MetaPreview, kind: CuratorKind? = null): CuratorRef? {
        val type = when (item.type.lowercase()) { "movie", "film" -> "movie"; "series", "tv", "show" -> "series"; else -> return null }
        return CuratorRef(
            key = "", title = item.name, year = ShelfFrameRules.year(item.releaseInfo)?.toIntOrNull(),
            kind = kind ?: if (item.genres.any { it.startsWith("Documentar", ignoreCase = true) }) CuratorKind.Documentary else if (type == "movie") CuratorKind.Film else CuratorKind.Series,
            minutes = ShelfTime.runtimeMinutes(item.runtime), provider = "meta", mediaId = item.id, type = type, art = item.banner, poster = item.poster,
        )
    }

    private fun candidate(item: MetaPreview, kind: CuratorKind? = null, found: Boolean = false, own: Boolean = false): CuratorCandidate? =
        ref(item, kind)?.let { CuratorCandidate(it, item.description, item.genres, found, own) }

    private fun ref(album: MusicAlbumSummary): CuratorRef = CuratorRef(
        key = "", title = album.title, year = album.year?.take(4)?.toIntOrNull(), kind = CuratorKind.Album, artist = album.artists.joinToString(", ") { it.name }.ifBlank { null },
        provider = "ytmusic", mediaId = album.browseId, type = "album", poster = album.thumbnailUrl,
    )

    private fun ref(hit: TmdbSearchResult): CuratorRef = CuratorRef(
        key = "", title = hit.displayTitle, year = hit.year, kind = if (hit.mediaType == "tv") CuratorKind.Series else CuratorKind.Film, provider = "meta", mediaId = "tmdb:${hit.id}",
        type = if (hit.mediaType == "tv") "series" else "movie", art = TmdbService.tmdbImageUrl(hit.backdropPath, size = "w1280"), poster = TmdbService.tmdbImageUrl(hit.posterPath),
    )

    /** [ref] as the app's own cards and pages know it. */
    fun preview(ref: CuratorRef): MetaPreview? = ref.mediaId?.takeIf { ref.kind != CuratorKind.Album }?.let {
        MetaPreview(id = it, type = ref.type ?: "movie", name = ref.title, poster = ref.poster, banner = ref.art, releaseInfo = ref.year?.toString())
    }

    // ---- What is loaded already. ----

    private fun loaded(personal: Boolean): List<CuratorCandidate> = buildList {
        HomeRepository.uiState.value.sections.forEach { row -> row.items.forEach { candidate(it)?.let(::add) } }
        if (personal) {
            LibraryRepository.uiState.value.items.forEach { item -> candidate(item.toMetaPreview(), own = true)?.let(::add) }
            DiscoverRecommendationsRepository.uiState.value.rows.forEach { row -> row.items.forEach { candidate(it)?.let(::add) } }
        }
    }

    private fun albumsHere(): List<CuratorCandidate> = if (!musicOn) emptyList() else MusicLibraryRepository.state.value.artists.flatMap { artist ->
        artist.releases.filter { it.ytBrowseId != null && it.kind == ReleaseKind.Album && it.secondaryTypes.isEmpty() }.map { release ->
            CuratorCandidate(
                CuratorRef(
                    key = "", title = release.title, year = release.year?.take(4)?.toIntOrNull(), kind = CuratorKind.Album, artist = artist.name,
                    provider = "ytmusic", mediaId = release.ytBrowseId, type = "album", poster = release.art.cover,
                ),
                genres = release.genres + artist.genres + artist.tags + listOfNotNull(artist.style, artist.area, artist.country), own = true,
            )
        }
    }

    // ---- For a new issue. ----

    /** Works for [subject], from what is loaded and a handful of searches. */
    suspend fun find(subject: String, kinds: List<CuratorKind>, personal: Boolean): List<CuratorCandidate> = coroutineScope {
        val refused = runCatching { DiscoverNotInterestedStorage.load() }.getOrDefault(emptySet())
        val screen = async { if (kinds.any { it != CuratorKind.Album }) screenWorks(subject, kinds) else emptyList() }
        val albums = async { if (CuratorKind.Album in kinds && musicOn) quietly(emptyList()) { music.searchAlbums(subject).take(MOST).map { CuratorCandidate(ref(it), found = true) } } else emptyList() }
        // A documentary is a film too when only films are asked for.
        val here = loaded(personal).mapNotNull { of ->
            if (of.ref.kind != CuratorKind.Documentary || CuratorKind.Documentary in kinds) of
            else of.copy(ref = of.ref.copy(kind = if (of.ref.type == "movie") CuratorKind.Film else CuratorKind.Series))
        }
        (screen.await() + albums.await() + here + (if (personal) albumsHere() else emptyList()))
            .filter { "${it.ref.type.orEmpty()}:${it.ref.mediaId}" !in refused }
    }

    private suspend fun screenWorks(subject: String, kinds: List<CuratorKind>): List<CuratorCandidate> = coroutineScope {
        val words = CuratorRules.words(subject)
        val asked = (listOf(words.joinToString(" ")) + words).filter { it.isNotBlank() }.distinct().take(4)
        val tags = asked.map { word ->
            async {
                val plain = normalizeTitleForMatch(word)
                val one = plain.removeSuffix("s")
                quietly(emptyList<TmdbBrowseKeyword>()) { TmdbBrowse.searchKeywords(one).filter { tag -> normalizeTitleForMatch(tag.name).let { it == plain || it == one || it.startsWith("$one ") } }.take(3) }
            }
        }.awaitAll().flatten().distinctBy { it.id }
        val out = ArrayList<kotlinx.coroutines.Deferred<List<CuratorCandidate>>>()
        fun browse(media: TmdbBrowseMedia, kind: CuratorKind, genres: List<Int>, without: List<Int>) {
            if (tags.isNotEmpty()) out += async {
                quietly(emptyList()) {
                    TmdbBrowse.browse(TmdbBrowseQuery(media = media, sort = TmdbBrowseSort.MostVoted, keywords = tags, genres = genres, withoutGenres = without), 1, tmdbBrowseRegion(), pages = 1)
                        .items.mapNotNull { candidate(it, kind, found = true) }
                }
            }
        }
        val apart = if (CuratorKind.Documentary in kinds) listOf(DOCUMENTARY) else emptyList()
        if (CuratorKind.Film in kinds) browse(TmdbBrowseMedia.Movie, CuratorKind.Film, emptyList(), apart)
        if (CuratorKind.Series in kinds) browse(TmdbBrowseMedia.Tv, CuratorKind.Series, emptyList(), apart)
        if (CuratorKind.Documentary in kinds) {
            browse(TmdbBrowseMedia.Movie, CuratorKind.Documentary, listOf(DOCUMENTARY), emptyList())
            browse(TmdbBrowseMedia.Tv, CuratorKind.Documentary, listOf(DOCUMENTARY), emptyList())
        }
        out.awaitAll().flatten()
    }

    // ---- Which work a name is. ----

    /** What could be [ref], from what is here and one search. */
    private suspend fun lookUp(ref: CuratorRef, wide: Boolean): List<CuratorRef> {
        if (ref.kind == CuratorKind.Album) {
            if (!musicOn) return emptyList()
            return albumsHere().map { it.ref }.filter { normalizeTitleForMatch(it.title) == normalizeTitleForMatch(ref.title) } +
                quietly(emptyList()) { music.searchAlbums("${ref.title} ${ref.artist.orEmpty()}".trim()).map(::ref) }
        }
        val here = loaded(personal = true).map { it.ref }.filter { normalizeTitleForMatch(it.title) == normalizeTitleForMatch(ref.title) }
        val media = when (ref.kind) { CuratorKind.Film -> "movie"; CuratorKind.Series -> "tv"; else -> null }
        val online = quietly(emptyList()) { TmdbService.searchTitles(ref.title, media, ref.year.takeUnless { wide }).map(::ref) }
        if (online.isNotEmpty() || !wide) return here + online
        // With no TMDB the add-ons' own search is asked, which only happens when the reader wants a title found.
        SearchRepository.search(ref.title, AddonRepository.uiState.value.addons)
        val found = withTimeoutOrNull(WAIT_MS) { SearchRepository.uiState.first { it.query == ref.title && !it.isLoading } } ?: SearchRepository.uiState.value
        return here + found.sections.flatMap { row -> row.items.mapNotNull { ref(it) } }
    }

    /** One title is often here under an add-on's id and under TMDB's: the one that is here is taken. */
    suspend fun match(ref: CuratorRef): CuratorRef? {
        val found = lookUp(ref, wide = false).filter(::allowed)
        val (online, here) = found.partition { it.mediaId.orEmpty().startsWith("tmdb:") }
        val match = CuratorRules.match(ref, here) ?: CuratorRules.match(ref, online).takeIf { here.none { it.year == ref.year } }
        // An add-on may have no wide picture; TMDB's is of the same title and year.
        return match?.let { of -> if (of.art != null) of else of.copy(art = CuratorRules.match(ref, online)?.art) }
    }

    suspend fun choices(ref: CuratorRef): List<CuratorRef> = CuratorRules.choices(ref, lookUp(ref, wide = true).filter(::allowed))

    private const val MOST = 20
}
