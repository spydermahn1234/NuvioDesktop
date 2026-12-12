package com.nuvio.app.features.iptv

import com.nuvio.app.features.addons.AddonManifestParser
import com.nuvio.app.features.addons.buildAddonResourceUrl
import com.nuvio.app.features.addons.httpGetText
import com.nuvio.app.features.addons.supportsResource
import com.nuvio.app.features.catalog.buildCatalogUrl
import com.nuvio.app.features.details.MetaDetailsParser
import com.nuvio.app.features.home.HomeCatalogParser
import com.nuvio.app.features.streams.StreamParser
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest

/** fork:iptv-vod - the built-in add-on end to end: a fake Xtream server, then the app's own add-on parsers. */
class IptvVodHttpTest {

    private lateinit var server: MockWebServer
    private lateinit var playlist: IptvPlaylist

    @BeforeTest
    fun start() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val body = when (request.requestUrl!!.queryParameter("action")) {
                    "get_vod_categories" -> """[{"category_id":"1","category_name":"Action"},{"category_id":"2","category_name":"XXX Adults"}]"""
                    "get_vod_streams" -> """[
                        {"name":"Old Film","stream_id":5,"category_id":"1","added":"100","container_extension":"mkv"},
                        {"name":"New Film","stream_id":"6","category_id":"1","added":"200","stream_icon":"http://i/p.jpg","rating":7.1},
                        {"name":"Not For Home","stream_id":7,"category_id":"2","added":"300"}]"""
                    "get_vod_info" -> """{"info":{"plot":"A film.","duration_secs":5400,"genre":"Action, Drama","releasedate":"2024-03-01"},
                        "movie_data":{"stream_id":5,"name":"Old Film","container_extension":"mkv"}}"""
                    "get_series_categories" -> """[{"category_id":9,"category_name":"Drama"}]"""
                    "get_series" -> """[{"name":"A Show","series_id":30,"category_id":"9","cover":"http://i/s.jpg","last_modified":"10"}]"""
                    "get_series_info" -> """{"info":{"name":"A Show","plot":"A show."},"episodes":{"2":[{"id":"901","episode_num":1,"title":"Back","container_extension":"mp4"}],
                        "1":[{"id":900,"episode_num":"1","title":"Pilot","container_extension":"mkv","info":{"release_date":"2020-01-05","duration_secs":"1800"}}]}}"""
                    else -> return MockResponse().setResponseCode(400)
                }
                return MockResponse().setBody(body)
            }
        }
        server.start()
        playlist = IptvRepository.addPlaylist(
            IptvPlaylist(id = "", type = IptvPlaylistType.Xtream, name = "Mine", server = server.url("/").toString(), username = "u", password = "p w"),
        )
    }

    @AfterTest
    fun stop() {
        IptvRepository.removePlaylist(playlist.id)
        IptvVodSource.onProfileChanged()
        server.shutdown()
    }

    private fun manifest() = runBlocking {
        val url = IptvVodRules.manifestUrl(playlist.id)
        AddonManifestParser.parse(url, httpGetText(url))
    }

    private fun catalog(type: String, genre: String? = null, search: String? = null) = runBlocking {
        val url = buildCatalogUrl(IptvVodRules.manifestUrl(playlist.id), type, IptvVodRules.catalogId(type), genre, search, null)
        HomeCatalogParser.parseCatalog(httpGetText(url))
    }

    private fun resource(resource: String, type: String, id: String) = runBlocking {
        httpGetText(buildAddonResourceUrl(IptvVodRules.manifestUrl(playlist.id), resource, type, id))
    }

    @Test
    fun theManifestOffersBothListsAndHidesAdultGroups() {
        val manifest = manifest()
        assertEquals(listOf("IPTV Movies", "IPTV TV Shows"), manifest.catalogs.map { it.name })
        assertEquals(listOf("Action"), manifest.catalogs[0].extra.first { it.name == "genre" }.options)
        assertTrue(manifest.supportsResource("stream", "movie", IptvVodRules.metaId("movie", playlist.id, "5")))
        assertTrue(!manifest.supportsResource("stream", "movie", "tt0111161"))
        assertTrue("p w" !in manifest.transportUrl && "p%20w" !in manifest.transportUrl)
    }

    @Test
    fun moviesAreListedNewestFirstAndSearched() {
        assertEquals(listOf("New Film", "Old Film"), catalog("movie").map { it.name })
        assertEquals(listOf("Old Film"), catalog("movie", search = "old").map { it.name })
        assertEquals(2, catalog("movie", genre = "Action").size)
        assertEquals(emptyList(), catalog("movie", genre = "XXX Adults"))
    }

    @Test
    fun aMovieHasADetailsPageAndPlaysItsOwnFile() {
        val id = catalog("movie").last().id
        val meta = MetaDetailsParser.parse(resource("meta", "movie", id))
        assertEquals("Old Film", meta.name)
        assertEquals("A film.", meta.description)
        assertEquals(listOf("Action", "Drama"), meta.genres)
        val stream = StreamParser.parse(resource("stream", "movie", id), "IPTV", "iptv").single()
        assertEquals(server.url("/movie/u/p%20w/5.mkv").toString(), stream.url)
    }

    @Test
    fun aShowListsItsSeasonsAndEachEpisodePlays() {
        val id = catalog("series").single().id
        val meta = MetaDetailsParser.parse(resource("meta", "series", id))
        assertEquals(listOf(1 to 1, 2 to 1), meta.videos.map { it.season to it.episode })
        val second = StreamParser.parse(resource("stream", "series", meta.videos[1].id), "IPTV", "iptv").single()
        assertEquals(server.url("/series/u/p%20w/901.mp4").toString(), second.url)
    }
}
