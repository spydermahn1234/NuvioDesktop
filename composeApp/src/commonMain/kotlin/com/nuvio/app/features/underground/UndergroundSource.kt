// FORK UI (Spyder): The Underground, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.underground

import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.discover.TmdbBrowse
import com.nuvio.app.features.discover.TmdbBrowseItem
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.shelves.ShelfTime
import com.nuvio.app.features.library.LibraryClock
import com.nuvio.app.features.music.MusicCatalog
import com.nuvio.app.features.music.defaultMusicCatalog
import com.nuvio.app.features.music.fanart.FanartDiscoverRules
import com.nuvio.app.features.music.fanart.musicArtOf
import com.nuvio.app.features.music.library.ArtistIds
import com.nuvio.app.features.music.library.DeezerArtistHit
import com.nuvio.app.features.music.library.DeezerClient
import com.nuvio.app.features.music.library.MusicLibraryRepository
import com.nuvio.app.features.music.library.MusicPlayLog
import com.nuvio.app.features.music.library.genreKey
import com.nuvio.app.features.preroll.BbfcAdvisory
import com.nuvio.app.features.preroll.MpaAdvisory
import com.nuvio.app.features.preroll.PreshowSettings
import com.nuvio.app.features.preroll.RatingRegion
import com.nuvio.app.features.preroll.normalizeCertification
import com.nuvio.app.features.tmdb.TmdbService
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** What is only known of one title once it is looked up. */
internal data class UgFacts(val minutes: Int? = null, val certificate: String? = null, val story: String? = null, val art: String? = null)

/** Where things come from. A null answer: it could not be reached. */
internal interface UgSource {
    suspend fun pool(type: UgType, seed: UgRef?, country: String?): UgPool?
    /** The artist that music starts from when none was chosen. */
    suspend fun musicSeed(): UgRef?
    suspend fun facts(ref: UgRef): UgFacts?
    /** The records of an artist, the first one the one to offer; null: no answer. */
    suspend fun albums(artist: UgRef): List<UgAlbum>?
    suspend fun search(type: UgType, text: String): List<UgRef>?
    /** The official words about what is in a film ("Contains strong violence"); null when they cannot be had. */
    suspend fun warnings(ref: UgRef): String?
}

/** fork:underground - TMDB for films and series, Deezer for who is near to an artist and YouTube Music for the records, all through the app's own look-ups. */
internal class UgLiveSource(
    /** The films and series of Discover's own rows, for when there is no TMDB key. */
    private val rows: () -> List<MetaPreview>,
    private val had: (UgRef) -> Boolean,
    private val catalog: MusicCatalog = defaultMusicCatalog(),
) : UgSource {
    override suspend fun pool(type: UgType, seed: UgRef?, country: String?): UgPool? =
        if (type == UgType.Music) music(seed) else if (TmdbBrowse.isAvailable) titles(type, seed, country) else local(type, seed)

    // ---- Films and series. ----

    private suspend fun titles(type: UgType, seed: UgRef?, country: String?): UgPool? {
        val media = if (type == UgType.Series) "tv" else "movie"
        val names = TmdbService.fetchGenreNames(media)
        val today = com.nuvio.app.features.watchprogress.CurrentDateProvider.todayIsoDate()
        val date = if (media == "tv") "first_air_date" else "primary_release_date"
        val base = buildMap {
            put("include_adult", "false")
            put("sort_by", "vote_count.desc")
            put("$date.lte", today)
            country?.let { put("with_origin_country", it) }
        }
        val genres = seed?.genres.orEmpty().mapNotNull { name -> names.entries.firstOrNull { it.value.equals(name, ignoreCase = true) }?.key }.filter { it != DOCUMENTARY }.take(2)
        val kinds = if (type == UgType.Documentaries) listOf(DOCUMENTARY) + genres.take(1) else genres
        val own = buildMap {
            if (kinds.isNotEmpty()) put("with_genres", kinds.joinToString(","))
            if (type == UgType.Films) put("without_genres", "$DOCUMENTARY")
        }
        val year = seed?.year?.take(4)?.toIntOrNull()
        val era = if (year == null) emptyMap() else mapOf("$date.gte" to "${year - ERA}-01-01", "$date.lte" to minOf("${year + ERA}-12-31", today))
        suspend fun look(params: Map<String, String>): List<TmdbBrowseItem>? = coroutineScope {
            PAGES.map { page -> async { TmdbBrowse.undergroundPage("discover/$media", params + ("page" to "$page")) } }.awaitAll()
        }.let { pages -> if (pages.all { it == null }) null else pages.flatMap { it.orEmpty() } }

        var found = look(base + own + era) ?: return null
        // Too few of the same years to measure with: all years.
        if (era.isNotEmpty() && found.distinctBy { it.id }.size < ENOUGH) found = look(base + own) ?: found
        val all = found.map { candidate(it, media, names, country, emptyMap()) }.toMutableList()
        val number = seed?.id?.removePrefix("tmdb:")?.toIntOrNull()
        if (seed != null && number != null && country == null) {
            for (page in 1..2) TmdbBrowse.undergroundPage("$media/$number/recommendations", mapOf("page" to "$page")).orEmpty().filter { !it.adult && it.id != number }.let { list ->
                all += list.mapIndexed { i, it -> candidate(it, media, names, null, mapOf(seed.key to 1.0 - ((page - 1) * 20 + i) / 60.0)) }
            }
            // The seed itself is measured with the others, so that "deeper" has something to be deeper than.
            TmdbBrowse.undergroundItem("$media/$number")?.let { all += candidate(it, media, names, null, emptyMap()).copy(ref = seed, tags = seed.genres.toSet()) }
        }
        val fits = all.filter { it.ref.name.isNotBlank() && if (type == UgType.Films) names[DOCUMENTARY] !in it.tags else type != UgType.Documentaries || names[DOCUMENTARY] in it.tags || it.ref.key == seed?.key }
        val kind = if (kinds.size > 0 && type != UgType.Documentaries && seed != null) "${type.many} like ${seed.name}" else type.many
        return UgRanker.pool(key(type, seed, country), "$kind by votes on TMDB", fits, LibraryClock.nowEpochMs(), seed)
    }

    private fun candidate(item: TmdbBrowseItem, media: String, names: Map<Int, String>, country: String?, near: Map<String, Double>): UgCandidate {
        val genres = item.genreIds.mapNotNull(names::get)
        val ref = UgRef(
            kind = if (media == "tv") UgKind.Series else UgKind.Film, id = "tmdb:${item.id}", name = (item.title ?: item.name).orEmpty(),
            year = (item.releaseDate ?: item.firstAirDate)?.take(4)?.takeIf { it.length == 4 },
            art = TmdbService.tmdbImageUrl(item.backdropPath, size = "w1280"), poster = TmdbService.tmdbImageUrl(item.posterPath), genres = genres,
        )
        return UgCandidate(
            ref = ref, popularity = item.voteCount.toDouble(), rating = item.voteAverage.takeIf { it > 0.0 && item.voteCount > 0 }, votes = item.voteCount.takeIf { it > 0 },
            language = item.originalLanguage, countries = item.originCountry.toSet() + setOfNotNull(country), tags = genres.toSet(), near = near, had = had(ref),
        )
    }

    /** Without TMDB: what Discover has anyway. Its rows do not say how well known a title is in one unit, so nothing is measured. */
    private fun local(type: UgType, seed: UgRef?): UgPool {
        val wanted = if (type == UgType.Series) "series" else "movie"
        val all = rows().filter { it.type == wanted && (type != UgType.Documentaries || it.genres.any { g -> g.equals("Documentary", ignoreCase = true) }) }.map { m ->
            val ref = refOf(m)
            UgCandidate(ref, rating = m.imdbRating?.toDoubleOrNull()?.takeIf { it > 0 }, tags = m.genres.toSet(), had = had(ref))
        }
        return UgRanker.pool(key(type, seed, null) + "|rows", type.many, all, LibraryClock.nowEpochMs(), seed)
    }

    // ---- Artists. ----

    override suspend fun musicSeed(): UgRef? = withContext(Dispatchers.Default) {
        val state = MusicLibraryRepository.state.value
        FanartDiscoverRules.seeds(MusicPlayLog.entries.value, state.artists, LibraryClock.nowEpochMs()).firstOrNull()?.name
    }?.let { name -> runCatching { DeezerClient.artistNamed(name) }.getOrNull()?.let(::artist) }

    private fun artist(hit: DeezerArtistHit) = UgRef(UgKind.Artist, "deezer:${hit.id}", hit.name, poster = hit.picture)

    /** Who Deezer lists near to the seed, and near to the first few of those. All have their number of fans in the one list. */
    private suspend fun music(seed: UgRef?): UgPool? {
        val from = seed ?: musicSeed() ?: return UgPool(key(UgType.Music, null, null), emptyList(), null)
        val number = from.id.removePrefix("deezer:").toLongOrNull()
        val self = if (number == null) DeezerClient.artistNamed(from.name) else null
        val id = number ?: self?.id ?: return null
        val first = DeezerClient.relatedTo(id) ?: return null
        val all = ArrayList<UgCandidate>()
        fun add(of: UgRef, list: List<DeezerArtistHit>) = list.forEachIndexed { i, hit ->
            val ref = artist(hit)
            all += UgCandidate(ref, popularity = hit.fans?.toDouble(), near = mapOf(of.key to 1.0 - i / (list.size + 1.0)), had = had(ref))
        }
        add(from, first)
        for (next in first.take(HOPS)) DeezerClient.relatedTo(next.id)?.let { add(artist(next), it) }
        (self ?: DeezerClient.artistNamed(from.name))?.let { all += UgCandidate(from, popularity = it.fans?.toDouble()) }
        return UgRanker.pool(key(UgType.Music, from, null), "artists near ${from.name} by fans on Deezer", all, LibraryClock.nowEpochMs(), from)
    }

    override suspend fun albums(artist: UgRef): List<UgAlbum>? {
        val who = ArtistIds.find(catalog, artist.name)
        if (who == ArtistIds.Answer.NoAnswer) return null
        val page = (who as? ArtistIds.Answer.Found)?.let { catalog.artist(it.id) ?: return null } ?: return emptyList()
        return page.albums.sortedBy { if (it.kind == null || it.kind.equals("Album", ignoreCase = true)) 0 else 1 }.map { UgAlbum(it.browseId, it.title, it.year, it.kind, it.thumbnailUrl) }
    }

    // ---- One thing. ----

    override suspend fun facts(ref: UgRef): UgFacts? = when (ref.kind) {
        UgKind.Artist, UgKind.Album -> musicArtOf(ref.by ?: ref.name, null, emptySet())?.let { UgFacts(art = it.wide.firstOrNull()) }
        else -> {
            val type = if (ref.kind == UgKind.Series) "series" else "movie"
            val meta = MetaDetailsRepository.peekAny(type, ref.id)?.takeIf { it.runtime != null } ?: try {
                MetaDetailsRepository.fetchHeroSummary(type, ref.id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                null
            }
            meta?.let { UgFacts(ShelfTime.runtimeMinutes(it.runtime), normalizeCertification(it.ageRating, PreshowSettings.ratingRegion.value), it.description, it.background) }
        }
    }

    override suspend fun warnings(ref: UgRef): String? = when (PreshowSettings.ratingRegion.value) {
        RatingRegion.Bbfc -> BbfcAdvisory.advisoryFor(ref.name, ref.year?.take(4))
        RatingRegion.Mpaa -> MetaDetailsRepository.peekAny("movie", ref.id)?.imdbId?.let { MpaAdvisory.reasonFor(it) }
    }

    override suspend fun search(type: UgType, text: String): List<UgRef>? {
        if (type == UgType.Music) return DeezerClient.artistsLike(text)?.map(::artist)?.distinctBy { genreKey(it.name) }
        if (!TmdbBrowse.isAvailable) return rows().filter { it.name.contains(text, ignoreCase = true) }.map(::refOf).take(SEARCH)
        val media = if (type == UgType.Series) "tv" else "movie"
        val names = TmdbService.fetchGenreNames(media)
        return TmdbBrowse.undergroundPage("search/$media", mapOf("query" to java.net.URLEncoder.encode(text.trim(), Charsets.UTF_8).replace("+", "%20"), "include_adult" to "false", "page" to "1"))
            ?.map { candidate(it, media, names, null, emptyMap()).ref }?.filter { it.name.isNotBlank() }?.take(SEARCH)
    }

    companion object {
        private const val DOCUMENTARY = 99
        /** Near each other at the well-known end and far apart further on: 20 titles each, out of the 10,000 with the most votes. */
        private val PAGES = listOf(1, 2, 3, 5, 8, 12, 18, 27, 40, 60, 90, 135, 200, 300, 450)
        private const val ERA = 15
        private const val ENOUGH = 60
        private const val HOPS = 4
        private const val SEARCH = 12

        fun key(type: UgType, seed: UgRef?, country: String?): String = "${type.name}|${seed?.key.orEmpty()}|${country.orEmpty()}"

        fun refOf(m: MetaPreview): UgRef = UgRef(if (m.type == "series") UgKind.Series else UgKind.Film, m.id, m.name, m.releaseInfo?.take(4), m.banner, m.poster, m.genres)
    }
}
