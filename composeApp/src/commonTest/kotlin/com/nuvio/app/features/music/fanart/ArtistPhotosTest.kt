// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:promo-pictures - press pictures of an artist, and nobody else's. */
class ArtistPhotosTest {
    private val ren = listOf("Ren", "Ren Gill")

    private fun art(name: String, w: Int, h: Int) = """{"dictionary":{"url":"https://is1-ssl.mzstatic.com/image/thumb/$name/{w}x{h}{c}.{f}","width":$w,"height":$h}}"""
    private fun page(header: String, vararg videos: String) = """<html><script type="application/json" id="serialized-server-data">{"data":[{"data":{"sections":[
        {"itemKind":"artistDetailHeader","items":[{"contentDescriptor":{"kind":"artist","url":"https://music.apple.com/us/artist/ren/1"},$header}]},
        {"itemKind":"x","items":[${videos.joinToString("") { """{"contentDescriptor":{"kind":"musicVideo"},"artwork":$it},""" }}{"contentDescriptor":{"kind":"album"},"artwork":${art("album", 3000, 3000)}}]}]}}]}</script></html>"""

    @Test
    fun theLabelsPictureComesFirstAndASquareOneIsCutToTheScreen() {
        val wide = ArtistPhotoRules.parseApplePage(page(""""wideArtwork":${art("wide", 4320, 2160)},"circleArtwork":${art("square", 3840, 3840)}""", art("v1", 1920, 1080), art("small", 640, 360), art("old", 1529, 1072)))!!
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/wide/3840x1920bb-90.jpg", wide.hero)
        assertEquals(listOf("https://is1-ssl.mzstatic.com/image/thumb/v1/1920x1080bb-90.jpg"), wide.stills)
        assertEquals("https://music.apple.com/us/artist/ren/1", wide.address)
        val square = ArtistPhotoRules.parseApplePage(page(""""wideArtwork":null,"circleArtwork":${art("square", 1910, 1910)}"""))!!
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/square/1910x1074sr-90.jpg", square.hero)
        val frame = """"wideArtwork":null,"wideVideoArtwork":{"dictionary":{"motionArtistFullscreen16x9":{"previewFrame":{"url":"https://x/f/{w}x{h}{c}.{f}","width":3840,"height":2160}}}},"circleArtwork":${art("square", 1910, 1910)}"""
        assertEquals("https://x/f/3840x2160bb-90.jpg", ArtistPhotoRules.parseApplePage(page(frame))!!.hero)
        assertNull(ArtistPhotoRules.parseApplePage(page(""""circleArtwork":${art("square", 600, 600)}"""))!!.hero)
        assertNull(ArtistPhotoRules.parseApplePage("<html>no data</html>"))
        assertNull(ArtistPhotoRules.parseApplePage(null))
    }

    @Test
    fun musicBrainzSaysWhichPageIsTheirs() {
        val who = ArtistPhotoRules.parseIdentity("""{"name":"2Pac","aliases":[{"name":"Tupac Shakur"},{"name":"2パック"}],"relations":[
            {"type":"purchase","ended":true,"url":{"resource":"https://itunes.apple.com/us/artist/id1"}},
            {"type":"streaming","ended":false,"url":{"resource":"https://music.apple.com/us/artist/105998"}},{"type":"x","url":{"resource":"https://tidal.com/artist/5192"}}]}""")!!
        assertEquals("105998", who.appleId)
        assertEquals(listOf("2Pac", "Tupac Shakur", "2パック"), who.names)
        assertEquals("1410768470", ArtistPhotoRules.parseIdentity("""{"name":"Ren","relations":[{"ended":false,"url":{"resource":"https://music.apple.com/gb/artist/ren/1410768470"}}]}""")!!.appleId)
        assertNull(ArtistPhotoRules.parseIdentity("""{"name":"Ren"}""")!!.appleId)
        assertNull(ArtistPhotoRules.parseIdentity("busy"))
    }

    @Test
    fun identityLinksAreExactAndEndedLinksAreIgnored() {
        val who = ArtistPhotoRules.parseIdentity("""{"name":"Ren Gill","id":"aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee","relations":[
          {"type":"wikidata","url":{"resource":"https://www.wikidata.org/wiki/Q123"}},
          {"type":"wikidata","ended":true,"url":{"resource":"https://www.wikidata.org/wiki/Q666"}},
          {"type":"youtube","url":{"resource":"https://www.youtube.com/channel/UCartist"}},
          {"type":"youtube","url":{"resource":"https://evil.test/channel/UCwrong"}}]}""")!!
        assertEquals("Q123", who.wikidataId)
        assertEquals(setOf("UCartist"), who.youtubeIds)
        assertEquals("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee", who.mbid)
    }

    @Test
    fun wholeNamesAreAskedForBeforeSingleWords() {
        assertEquals(listOf("2Pac", "Tupac Shakur", "Makaveli", "Tupac"), ArtistPhotoRules.names("2Pac", listOf("Makaveli", "2パック", "Tupac", " Tupac Shakur", "2pac", "")))
    }

    @Test
    fun ofSixteenCalledRenItIsTheOneWithTheSongs() {
        fun row(id: Int, artist: String, song: String) = """{"artistId":$id,"artistName":"$artist","trackName":"$song"}"""
        val body = """{"results":[${row(7, "Ren", "Sailor Song (Speed)")},${row(7, "Ren", "Night Dancer")},${row(9, "Ren", "Hi Ren")},${row(9, "REN", "Money Game (Live)")},${row(5, "Ren Harvieu", "Money Game")},${row(5, "Ren Harvieu", "Hi Ren")}]}"""
        assertEquals("9", ArtistPhotoRules.appleArtistOf(body, ren, listOf("Hi Ren", "Money Game", "Diazepam")))
        assertNull(ArtistPhotoRules.appleArtistOf(body, ren, listOf("Hi Ren", "Diazepam")))
        assertNull(ArtistPhotoRules.appleArtistOf("", ren, listOf("Hi Ren", "Money Game")))
    }

    @Test
    fun picturesOfThemInFilmsAreWideAndWithoutWords() {
        fun row(path: String, type: String, lang: String?, w: Int, ratio: String) = """{"file_path":"$path","image_type":"$type","iso_639_1":${lang?.let { "\"$it\"" }},"width":$w,"aspect_ratio":$ratio}"""
        assertEquals(listOf("https://image.tmdb.org/t/p/original/a.jpg"), MusicScreenRules.parseTagged("""{"results":[${row("/a.jpg", "backdrop", null, 3840, "1.778")},${row("/b.jpg", "backdrop", "en", 3840, "1.778")},${row("/c.jpg", "poster", null, 2000, "0.667")}]}"""))
        assertEquals(3, MusicScreenRules.pages("""{"meta":{"last_page":3}}"""))
    }

    @Test
    fun whatIsNotAllIsAskedForAgain() {
        StageArts.keep("Half Known", listOf("a"), whole = false)
        assertEquals(listOf("a"), StageArts.known("half known"))
        assertFalse(StageArts.whole("Half Known"))
        StageArts.keep("Half Known", listOf("a", "b"))
        assertTrue(StageArts.whole("half known ") && !StageArts.whole(null))
    }
}
