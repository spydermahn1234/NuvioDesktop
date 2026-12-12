package com.nuvio.app.features.iptv

import java.net.URLDecoder
import java.time.Instant
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * fork:iptv-vod - an Xtream playlist's movies and series, shaped as a Stremio add-on that lives inside the app, so
 * Home rows, search, Discover, the title page, episodes and Continue Watching work as they do for any add-on. Nothing
 * here touches the network: [IptvVodSource] fetches, these rules turn the answers into add-on JSON.
 *
 * The add-on's address holds only the playlist's id, never the login. Ids use `~`, not `:`, because the app reads the
 * parts after a `:` in a video id as season and episode.
 */
internal object IptvVodRules {
    const val MOVIE = "movie"
    const val SERIES = "series"
    const val PAGE = 100
    private const val BASE = "https://iptv.nuvio.invalid/"
    private const val PREFIX = "iptv~"

    fun manifestUrl(playlistId: String): String = "$BASE$playlistId/manifest.json"

    fun handles(url: String): Boolean = url.startsWith(BASE)

    fun catalogId(type: String): String = if (type == MOVIE) "iptv-movies" else "iptv-series"

    fun metaId(type: String, playlistId: String, itemId: String): String =
        "$PREFIX${if (type == MOVIE) "m" else "s"}~$playlistId~$itemId"

    /** A title's id, or an episode's (`<series id>:<season>:<episode>`). */
    data class ItemId(val type: String, val playlistId: String, val itemId: String, val season: Int?, val episode: Int?)

    fun parseId(id: String): ItemId? {
        if (!id.startsWith(PREFIX)) return null
        val parts = id.substringBefore(':').split('~')
        if (parts.size != 4) return null
        val type = when (parts[1]) {
            "m" -> MOVIE
            "s" -> SERIES
            else -> return null
        }
        val numbers = id.split(':').drop(1).map { it.toIntOrNull() }
        return ItemId(type, parts[2], parts[3], numbers.getOrNull(0), numbers.getOrNull(1))
    }

    sealed interface Request {
        val playlistId: String

        data class Manifest(override val playlistId: String) : Request
        data class Catalog(override val playlistId: String, val type: String, val genre: String?, val search: String?, val skip: Int) : Request
        data class Meta(override val playlistId: String, val id: ItemId) : Request
        data class Streams(override val playlistId: String, val id: ItemId) : Request
    }

    /** What an add-on address asks for; null for anything this add-on does not serve. */
    fun request(url: String): Request? {
        if (!handles(url)) return null
        val parts = url.removePrefix(BASE).substringBefore('?').split('/')
        val playlistId = parts.firstOrNull()?.takeIf { it.isNotEmpty() } ?: return null
        if (parts.size == 2 && parts[1] == "manifest.json") return Request.Manifest(playlistId)
        if (parts.size < 4) return null
        val type = parts[2]
        if (type != MOVIE && type != SERIES) return null
        val id = decode(parts[3].removeSuffix(".json"))
        return when (parts[1]) {
            "catalog" -> {
                if (id != catalogId(type)) return null
                val extra = parts.getOrNull(4)?.removeSuffix(".json")?.split('&').orEmpty()
                    .associate { it.substringBefore('=') to decode(it.substringAfter('=', "")) }
                Request.Catalog(playlistId, type, extra["genre"], extra["search"], extra["skip"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0)
            }
            "meta" -> parseId(id)?.takeIf { it.playlistId == playlistId && it.type == type }?.let { Request.Meta(playlistId, it) }
            "stream" -> parseId(id)?.takeIf { it.playlistId == playlistId && it.type == type }?.let { Request.Streams(playlistId, it) }
            else -> null
        }
    }

    private fun decode(value: String): String = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

    /** A movie or series as the provider's list gives it. */
    data class Title(
        val id: String,
        val name: String,
        val categoryId: String,
        val poster: String? = null,
        val rating: String? = null,
        val plot: String? = null,
        val genre: String? = null,
        val released: String? = null,
        /** Seconds since 1970 when the provider added or changed it; newest first on Home. */
        val added: Long = 0,
        val extension: String? = null,
        val adult: Boolean = false,
    )

    data class Library(val categories: List<IptvCategory>, val titles: List<Title>)

    /** Adult groups and titles stay out: these lists show on Home, on the TV. */
    fun cleaned(categories: List<IptvCategory>, titles: List<Title>): Library {
        val blocked = categories.filter { adultName(it.name) }.mapTo(HashSet()) { it.id }
        val kept = titles.filter { !it.adult && it.categoryId !in blocked && it.name.isNotBlank() }
            .sortedByDescending { it.added }
        val used = kept.mapTo(HashSet()) { it.categoryId }
        return Library(categories.filter { it.id !in blocked && it.id in used }, kept)
    }

    private val adultWords = listOf("adult", "xxx", "18+", "+18", "porn")

    fun adultName(name: String): Boolean = name.lowercase().let { text -> adultWords.any { it in text } }

    fun page(library: Library, genre: String?, search: String?, skip: Int): List<Title> {
        val categories = genre?.let { wanted -> library.categories.filter { it.name == wanted }.mapTo(HashSet()) { it.id } }
        val words = search?.let { IptvDecide.normalise(it).split(' ').filter(String::isNotEmpty) }.orEmpty()
        return library.titles.asSequence()
            .filter { categories == null || it.categoryId in categories }
            .filter { title -> words.isEmpty() || IptvDecide.normalise(title.name).let { name -> words.all { it in name } } }
            .drop(skip)
            .take(PAGE)
            .toList()
    }

    // region Add-on JSON

    fun manifest(playlistId: String, playlistName: String, movieGroups: List<String>, seriesGroups: List<String>): String =
        buildJsonObject {
            put("id", "nuvio.iptv.$playlistId")
            put("name", "IPTV: ${playlistName.ifBlank { "Playlist" }}")
            put("description", "Movies and TV shows from your IPTV provider")
            put("version", "1.0.0")
            putJsonArray("types") { add(MOVIE); add(SERIES) }
            putJsonArray("idPrefixes") { add(PREFIX) }
            putJsonArray("resources") { add("catalog"); add("meta"); add("stream") }
            putJsonArray("catalogs") {
                listOf(Triple(MOVIE, "IPTV Movies", movieGroups), Triple(SERIES, "IPTV TV Shows", seriesGroups)).forEach { (type, name, groups) ->
                    add(
                        buildJsonObject {
                            put("type", type)
                            put("id", catalogId(type))
                            put("name", name)
                            putJsonArray("extra") {
                                add(
                                    buildJsonObject {
                                        put("name", "genre")
                                        putJsonArray("options") { groups.distinct().forEach { add(it) } }
                                    },
                                )
                                add(buildJsonObject { put("name", "search") })
                                add(buildJsonObject { put("name", "skip") })
                            }
                        },
                    )
                }
            }
        }.toString()

    fun catalog(playlistId: String, type: String, titles: List<Title>): String =
        buildJsonObject {
            putJsonArray("metas") {
                titles.forEach { title ->
                    add(
                        buildJsonObject {
                            put("id", metaId(type, playlistId, title.id))
                            put("type", type)
                            put("name", title.name)
                            title.poster?.let { put("poster", it) }
                            title.plot?.let { put("description", it) }
                            title.rating?.let { put("imdbRating", it) }
                            year(title.released)?.let { put("releaseInfo", it) }
                        },
                    )
                }
            }
        }.toString()

    /** `get_vod_info`'s answer (for a series, `get_series_info`'s) as a title page. */
    fun meta(id: ItemId, listed: Title?, detail: JsonObject?): String {
        val info = detail?.get("info") as? JsonObject
        val movie = detail?.get("movie_data") as? JsonObject
        val name = listed?.name ?: info.text("name") ?: movie.text("name") ?: "IPTV title"
        val metaId = metaId(id.type, id.playlistId, id.itemId)
        return buildJsonObject {
            putJsonObject("meta") {
                put("id", metaId)
                put("type", id.type)
                put("name", name)
                (info.text("cover_big") ?: info.text("movie_image") ?: info.text("cover") ?: listed?.poster)?.let { put("poster", it) }
                (info?.get("backdrop_path").firstText())?.let { put("background", it) }
                (info.text("plot") ?: info.text("description") ?: listed?.plot)?.let { put("description", it) }
                year(info.text("releasedate") ?: info.text("release_date") ?: info.text("releaseDate") ?: listed?.released)?.let { put("releaseInfo", it) }
                (info.text("rating") ?: listed?.rating)?.takeIf { it != "0" }?.let { put("imdbRating", it) }
                minutes(info)?.let { put("runtime", "$it min") }
                putNames("genres", info.text("genre") ?: listed?.genre)
                putNames("cast", info.text("cast") ?: info.text("actors"))
                putNames("director", info.text("director"))
                if (id.type == SERIES) {
                    putJsonArray("videos") {
                        episodes(detail).forEach { episode ->
                            add(
                                buildJsonObject {
                                    put("id", "$metaId:${episode.season}:${episode.number}")
                                    put("title", episode.title)
                                    put("season", episode.season)
                                    put("episode", episode.number)
                                    episode.released?.let { put("released", it) }
                                    episode.still?.let { put("thumbnail", it) }
                                    episode.plot?.let { put("overview", it) }
                                    episode.minutes?.let { put("runtime", it) }
                                },
                            )
                        }
                    }
                }
            }
        }.toString()
    }

    data class Episode(
        val streamId: String,
        val season: Int,
        val number: Int,
        val title: String,
        val extension: String?,
        val released: String?,
        val still: String?,
        val plot: String?,
        val minutes: Int?,
    )

    /** Panels send `episodes` as `{"1": [...]}` or as `[[...]]`; both are read. */
    fun episodes(detail: JsonObject?): List<Episode> {
        val groups: List<Pair<Int?, JsonElement>> = when (val all = detail?.get("episodes")) {
            is JsonObject -> all.entries.map { it.key.toIntOrNull() to it.value }
            is JsonArray -> all.map { null to it }
            else -> emptyList()
        }
        return groups.flatMap { (key, list) ->
            (list as? JsonArray).orEmpty().mapIndexedNotNull { index, element ->
                val episode = element as? JsonObject ?: return@mapIndexedNotNull null
                val streamId = episode.text("id") ?: return@mapIndexedNotNull null
                val info = episode["info"] as? JsonObject
                val season = key ?: episode.text("season")?.toIntOrNull() ?: 1
                val number = episode.text("episode_num")?.toIntOrNull() ?: (index + 1)
                Episode(
                    streamId = streamId,
                    season = season,
                    number = number,
                    title = episode.text("title") ?: "Episode $number",
                    extension = episode.text("container_extension"),
                    released = date(info.text("releasedate") ?: info.text("release_date") ?: info.text("air_date")),
                    still = info.text("movie_image"),
                    plot = info.text("plot"),
                    minutes = minutes(info),
                )
            }
        }.sortedWith(compareBy<Episode> { it.season }.thenBy { it.number }).distinctBy { it.season to it.number }
    }

    fun streams(url: String?, playlistName: String): String =
        buildJsonObject {
            put(
                "streams",
                buildJsonArray {
                    if (url == null) return@buildJsonArray
                    add(
                        buildJsonObject {
                            put("name", "IPTV")
                            put("title", playlistName.ifBlank { "Your IPTV provider" })
                            put("url", url)
                            // Providers that check the player expect the same one Live TV sends.
                            putJsonObject("behaviorHints") {
                                putJsonObject("proxyHeaders") {
                                    putJsonObject("request") { put("User-Agent", IPTV_USER_AGENT) }
                                }
                            }
                        },
                    )
                },
            )
        }.toString()

    // endregion

    private fun JsonObject?.text(name: String): String? =
        (this?.get(name) as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() && it != "null" }

    private fun JsonElement?.firstText(): String? = when (this) {
        is JsonArray -> firstNotNullOfOrNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
        is JsonPrimitive -> contentOrNull?.takeIf(String::isNotBlank)
        else -> null
    }

    private fun year(date: String?): String? = date?.let { Regex("""(19|20)\d\d""").find(it)?.value }

    private fun date(value: String?): String? =
        value?.takeIf { Regex("""\d{4}-\d{2}-\d{2}""").matches(it) }
            ?.let { runCatching { Instant.parse("${it}T00:00:00Z").toString() }.getOrNull() }

    private fun minutes(info: JsonObject?): Int? {
        val seconds = info.text("duration_secs")?.toIntOrNull()
        return seconds?.let { it / 60 }?.takeIf { it > 0 }
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putNames(key: String, names: String?) {
        val list = names?.split(',', '/')?.map(String::trim)?.filter(String::isNotEmpty).orEmpty()
        if (list.isNotEmpty()) putJsonArray(key) { list.forEach { add(it) } }
    }
}
