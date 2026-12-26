package com.nuvio.app.features.iptv

import co.touchlab.kermit.Logger
import com.nuvio.app.features.addons.AddonManifestParser
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.ManagedAddon
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

@Serializable
internal class XtreamVodItem(
    @Serializable(with = LooseString::class) val name: String? = null,
    @SerialName("stream_id") @Serializable(with = LooseString::class) val streamId: String? = null,
    @SerialName("series_id") @Serializable(with = LooseString::class) val seriesId: String? = null,
    @SerialName("category_id") @Serializable(with = LooseString::class) val categoryId: String? = null,
    @SerialName("stream_icon") @Serializable(with = LooseString::class) val streamIcon: String? = null,
    @Serializable(with = LooseString::class) val cover: String? = null,
    @Serializable(with = LooseString::class) val rating: String? = null,
    @Serializable(with = LooseString::class) val plot: String? = null,
    @Serializable(with = LooseString::class) val genre: String? = null,
    @Serializable(with = LooseString::class) val releaseDate: String? = null,
    @SerialName("release_date") @Serializable(with = LooseString::class) val releaseDateSnake: String? = null,
    @Serializable(with = LooseString::class) val year: String? = null,
    @Serializable(with = LooseString::class) val added: String? = null,
    @SerialName("last_modified") @Serializable(with = LooseString::class) val lastModified: String? = null,
    @SerialName("container_extension") @Serializable(with = LooseString::class) val containerExtension: String? = null,
    @SerialName("is_adult") @Serializable(with = LooseString::class) val isAdult: String? = null,
) {
    fun toTitle(type: String): IptvVodRules.Title? {
        val id = (if (type == IptvVodRules.MOVIE) streamId else seriesId)?.takeIf { it.isNotBlank() } ?: return null
        fun String?.filled() = this?.trim()?.takeIf { it.isNotEmpty() }
        return IptvVodRules.Title(
            id = id,
            name = name.filled() ?: return null,
            categoryId = categoryId.orEmpty(),
            poster = streamIcon.filled() ?: cover.filled(),
            rating = rating.filled()?.takeIf { it != "0" },
            plot = plot.filled(),
            genre = genre.filled(),
            released = releaseDate.filled() ?: releaseDateSnake.filled() ?: year.filled(),
            added = (added.filled() ?: lastModified.filled())?.toLongOrNull() ?: 0,
            extension = containerExtension.filled(),
            adult = isAdult == "1",
        )
    }
}

/**
 * fork:iptv-vod - fetches an Xtream playlist's movies and series and answers the built-in add-on's requests. The
 * lists are kept in memory for [KEEP_MS]; they are large and change a few times a day at most.
 */
internal object IptvVodSource {
    private const val KEEP_MS = 6 * 3_600_000L
    private val log = Logger.withTag("IptvVod")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private class Kept<T>(val at: Long, val value: T)

    private val libraries = ConcurrentHashMap<String, Kept<IptvVodRules.Library>>()
    private val details = ConcurrentHashMap<String, Kept<JsonObject>>()
    private val locks = ConcurrentHashMap<String, Mutex>()
    private var started = false

    /** Registers one add-on per Xtream playlist, and keeps that list in step with Settings > Live TV. */
    fun start() {
        if (started) return
        started = true
        IptvRepository.ensureLoaded()
        scope.launch {
            IptvRepository.settings
                .map { s -> if (s.vod) s.playlists.filter { it.type == IptvPlaylistType.Xtream } else emptyList() }
                .distinctUntilChanged()
                .collectLatest(::register)
        }
    }

    fun onProfileChanged() {
        libraries.clear()
        details.clear()
        if (started) IptvRepository.ensureLoaded()
    }

    private suspend fun register(playlists: List<IptvPlaylist>) {
        libraries.clear()
        details.clear()
        // The groups for Discover's filter come after; the rows must not wait for them.
        val groups = HashMap<String, Pair<List<String>, List<String>>>()
        fun publish() = AddonRepository.setBuiltInAddons(
            playlists.map { playlist ->
                val (movies, series) = groups[playlist.id] ?: (emptyList<String>() to emptyList())
                val url = IptvVodRules.manifestUrl(playlist.id)
                val payload = IptvVodRules.manifest(playlist.id, playlist.name, movies, series)
                ManagedAddon(manifestUrl = url, manifest = AddonManifestParser.parse(url, payload))
            },
        )
        publish()
        var waiting = playlists
        for (pause in listOf(0L, 15_000L, 60_000L, 300_000L)) {
            if (waiting.isEmpty()) return
            delay(pause)
            waiting = waiting.filter { playlist ->
                try {
                    groups[playlist.id] = groupNames(playlist, IptvVodRules.MOVIE) to groupNames(playlist, IptvVodRules.SERIES)
                    publish()
                    false
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Throwable) {
                    log.w { "Could not read movie and series groups: ${error::class.simpleName}" }
                    true
                }
            }
        }
    }

    private suspend fun groupNames(playlist: IptvPlaylist, type: String): List<String> =
        categories(playlist, type).map { it.name }.filterNot(IptvVodRules::adultName)

    private suspend fun categories(playlist: IptvPlaylist, type: String): List<IptvCategory> {
        val action = if (type == IptvVodRules.MOVIE) "get_vod_categories" else "get_series_categories"
        return onceMore { IptvHttp.get(XtreamUrls.api(playlist, action), IPTV_DEFAULT_HEADERS) { XtreamClient.decodeList(it, XtreamCategory.serializer()) } }
            .mapNotNull { c ->
                val id = c.categoryId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                IptvCategory(id, c.categoryName?.trim().orEmpty().ifEmpty { id })
            }
    }

    /** Asked again once when the connection failed: at the start of the app the first one often times out. A status is an answer. */
    private suspend fun <T> onceMore(ask: suspend () -> T): T = try {
        ask()
    } catch (error: IptvSourceException) {
        if (error.kind != IptvSourceException.Kind.Network) throw error
        delay(2_000L)
        ask()
    }

    private suspend fun library(playlist: IptvPlaylist, type: String): IptvVodRules.Library {
        val key = "${playlist.id}:$type"
        return locks.getOrPut(key) { Mutex() }.withLock {
            val now = System.currentTimeMillis()
            libraries[key]?.takeIf { now - it.at < KEEP_MS }?.value ?: coroutineScope {
                val groups = async { categories(playlist, type) }
                val action = if (type == IptvVodRules.MOVIE) "get_vod_streams" else "get_series"
                val items = onceMore {
                    IptvHttp.get(XtreamUrls.api(playlist, action), IPTV_DEFAULT_HEADERS) {
                        XtreamClient.decodeList(it, XtreamVodItem.serializer())
                    }
                }
                IptvVodRules.cleaned(groups.await(), items.mapNotNull { it.toTitle(type) })
            }.also { libraries[key] = Kept(now, it) }
        }
    }

    private suspend fun detail(playlist: IptvPlaylist, id: IptvVodRules.ItemId): JsonObject {
        val key = "${playlist.id}:${id.type}:${id.itemId}"
        val now = System.currentTimeMillis()
        details[key]?.takeIf { now - it.at < KEEP_MS }?.let { return it.value }
        val url = if (id.type == IptvVodRules.MOVIE) {
            XtreamUrls.api(playlist, "get_vod_info", "vod_id" to id.itemId)
        } else {
            XtreamUrls.api(playlist, "get_series_info", "series_id" to id.itemId)
        }
        val value = IptvHttp.get(url, IPTV_DEFAULT_HEADERS) { XtreamClient.decodeJson(it) }
        if (details.size > 200) details.clear()
        details[key] = Kept(now, value)
        return value
    }

    /** The body of a built-in add-on request, as an add-on server would send it. */
    suspend fun respond(url: String): String = withContext(Dispatchers.IO) {
        val request = IptvVodRules.request(url) ?: error("Unknown IPTV request")
        val playlist = IptvRepository.playlist(request.playlistId) ?: error("That IPTV playlist is no longer there")
        when (request) {
            is IptvVodRules.Request.Manifest -> IptvVodRules.manifest(
                playlist.id,
                playlist.name,
                groupNames(playlist, IptvVodRules.MOVIE),
                groupNames(playlist, IptvVodRules.SERIES),
            )
            is IptvVodRules.Request.Catalog -> IptvVodRules.catalog(
                playlist.id,
                request.type,
                IptvVodRules.page(library(playlist, request.type), request.genre, request.search, request.skip),
            )
            is IptvVodRules.Request.Meta -> {
                val listed = libraries["${playlist.id}:${request.id.type}"]?.value?.titles?.firstOrNull { it.id == request.id.itemId }
                IptvVodRules.meta(request.id, listed, detail(playlist, request.id))
            }
            is IptvVodRules.Request.Streams -> IptvVodRules.streams(playUrl(playlist, request.id), playlist.name)
        }
    }

    private suspend fun playUrl(playlist: IptvPlaylist, id: IptvVodRules.ItemId): String? {
        val detail = detail(playlist, id)
        return if (id.type == IptvVodRules.MOVIE) {
            val extension = ((detail["movie_data"] as? JsonObject)?.get("container_extension") as? JsonPrimitive)
                ?.contentOrNull?.takeIf { it.isNotBlank() } ?: "mp4"
            XtreamUrls.vodUrl(playlist, IptvVodRules.MOVIE, id.itemId, extension)
        } else {
            val episode = IptvVodRules.episodes(detail).firstOrNull { it.season == id.season && it.number == id.episode } ?: return null
            XtreamUrls.vodUrl(playlist, IptvVodRules.SERIES, episode.streamId, episode.extension ?: "mp4")
        }
    }
}
