package com.nuvio.app.features.music.fanart

import kotlin.test.*

class ArtistVerifiedProfilesTest {
    @Test fun onlyExplicitArtistProfileLinksAreAccepted() {
        assertEquals("https://myartist.bandcamp.com/", ArtistProfileRules.bandcamp("https://myartist.bandcamp.com/music"))
        assertNull(ArtistProfileRules.bandcamp("https://renmakesmusic.bandcamp.com/album/asylum"))
        assertNull(ArtistProfileRules.bandcamp("https://myartist.bandcamp.com.evil.test/"))
        assertNull(ArtistProfileRules.bandcamp("https://www.bandcamp.com/"))
        assertEquals("123", ArtistProfileRules.deezer("https://www.deezer.com/gb/artist/123"))
        assertNull(ArtistProfileRules.deezer("https://deezer.com/album/123"))
        assertNull(ArtistProfileRules.deezer("https://deezer.com.evil.test/artist/123"))
    }
    @Test fun endedAndAmbiguousArtistRelationsAreNotUsed() {
        val raw = """{"id":"aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee","name":"Inpatient","relations":[
            {"ended":false,"url":{"resource":"https://renmakesmusic.bandcamp.com/album/asylum"}},
            {"ended":true,"url":{"resource":"https://old.bandcamp.com/"}},
            {"ended":false,"url":{"resource":"https://one.bandcamp.com/"}},
            {"ended":false,"url":{"resource":"https://two.bandcamp.com/"}},
            {"ended":false,"url":{"resource":"https://www.deezer.com/gb/artist/123"}}]}"""
        val parsed = ArtistPhotoRules.parseIdentity(raw)!!
        assertNull(parsed.bandcampUrl)
        assertEquals("123", parsed.deezerId)
    }
    @Test fun bandcampOnlyParsesOfficialBannerAndBioNotAlbumArtOrForeignHosts() {
        val raw = """<meta property="og:image" content="https://f4.bcbits.com/img/album.jpg">
            <div id="customHeader"><img src="https://f4.bcbits.com/img/banner.jpg"></div>
            <div class="artists-bio-pic"><a href="//f4.bcbits.com/img/person.jpg"><img src="https://evil.test/photo.jpg"></a></div>
            <img src="https://f4.bcbits.com/img/other-album.jpg">"""
        assertEquals(listOf("https://f4.bcbits.com/img/banner.jpg","https://f4.bcbits.com/img/person.jpg"), ArtistProfileRules.bandcampPictures(raw))
    }
    @Test fun deezerMustReturnRequestedArtistAndOnlyArtistImages() {
        val good = """{"id":123,"type":"artist","picture_xl":"https://e-cdns-images.dzcdn.net/images/artist/a1/1000x1000.jpg"}"""
        assertEquals(1, ArtistProfileRules.deezerPictures(good,"123")!!.size)
        assertNull(ArtistProfileRules.deezerPictures(good,"456"))
        assertNull(ArtistProfileRules.deezerPictures("""{"error":{"type":"DataException"}}""","123"))
        assertEquals(emptyList(), ArtistProfileRules.deezerPictures(good.replace("/artist/","/cover/"),"123"))
    }
}
