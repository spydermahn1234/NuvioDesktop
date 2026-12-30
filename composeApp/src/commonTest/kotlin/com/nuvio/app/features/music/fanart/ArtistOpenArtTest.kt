package com.nuvio.app.features.music.fanart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class ArtistOpenArtTest {
    private val id = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee"
    private val another = "11111111-2222-3333-4444-555555555555"
    private val names = listOf("Ren", "Ren Gill")
    private fun page(n: Int, title: String = "Ren Gill promotional portrait", license: String = "https://creativecommons.org/licenses/by/4.0/", w: Int = 3840, h: Int = 2160, artist: String = "Photographer") =
        """{"title":"File:$title $n.jpg","imageinfo":[{"url":"https://upload.wikimedia.org/wikipedia/commons/a/a$n/img$n.jpg","thumburl":"https://upload.wikimedia.org/wikipedia/commons/thumb/a/a$n/img$n.jpg/720px-img$n.jpg","descriptionurl":"https://commons.wikimedia.org/wiki/File:Ren_Gill_$n.jpg","width":$w,"height":$h,"mime":"image/jpeg","size":500000,"sha1":"hash$n","extmetadata":{"Artist":{"value":"$artist"},"ImageDescription":{"value":"$title"},"LicenseShortName":{"value":"CC BY 4.0"},"LicenseUrl":{"value":"$license"}}}]}"""
    private fun commons(vararg pages: String) = """{"batchcomplete":true,"query":{"pages":[${pages.joinToString(",")}]}}"""
    private fun wiki(mbid: String = id, category: String = "Ren Gill") =
        """{"entities":{"Q123":{"claims":{"P434":[{"mainsnak":{"datavalue":{"value":"$mbid"}}}],"P373":[{"mainsnak":{"datavalue":{"value":"$category"}}}],"P18":[{"mainsnak":{"datavalue":{"value":"Ren Gill portrait.jpg"}}}]}}}}"""
    private fun indexed(title: String, n: Int = 1, license: String = "by", licenseUrl: String = "https://creativecommons.org/licenses/by/4.0/", author: String = "Photographer", url: String = "https://live.staticflickr.com/1/photo$n.jpg", source: String = "flickr", landing: String = "https://www.flickr.com/photos/author/$n") =
        """{"title":"$title","url":"$url","foreign_landing_url":"$landing","source":"$source","license":"$license","license_url":"$licenseUrl","creator":"$author","width":3000,"height":2000,"category":"photograph","mature":false,"tags":[{"name":"music"}]}"""
    private fun ov(vararg entries: String) = """{"results":[${entries.joinToString(",") }]}"""

    @Test fun exactIdentityAndLinkChecks() {
        assertTrue(ArtistOpenArtRules.verified(id,id,"UC123",emptySet(),false))
        assertTrue(ArtistOpenArtRules.verified(id,null,"UC123",setOf("UC123"),false))
        assertFalse(ArtistOpenArtRules.verified(id,another,"UC123",setOf("UC999"),false))
        assertFalse(ArtistOpenArtRules.verified(id,id,"UC123",setOf("UC123"),true))
        assertFalse(ArtistOpenArtRules.verified(id,id,null,emptySet(),false))
        assertEquals("Q123",ArtistOpenArtRules.wikidata("https://www.wikidata.org/wiki/Q123"))
        assertNull(ArtistOpenArtRules.wikidata("https://evil.example/wiki/Q123"))
        assertEquals("UC123",ArtistOpenArtRules.youtube("https://www.youtube.com/channel/UC123"))
        assertTrue(assertNotNull(ArtistOpenArtRules.wiki(wiki(another),"Q123",id)).mismatch)
        assertEquals("Category:Ren Gill",ArtistOpenArtRules.wiki(wiki(),"Q123",id)?.category)
    }

    @Test fun rejectsWrongSubjectLowResWatermarksAndNoDerivativeLicenses() {
        val photos=ArtistOpenArtRules.commons(commons(
            page(1), page(2,"Ren Gill watermarked photo"),page(3,"Ren Gill portrait",w=800,h=450),
            page(4,"Ren Gill portrait",license="https://creativecommons.org/licenses/by-nd/4.0/"),
            page(5,"Portishead Marina"),page(6,"Ren Gill portrait",artist=""),
            page(7,"Ren Gill performing live"),page(8,"Ren Gill portrait",w=1080,h=1920)),names,false)!!
        assertEquals(2,photos.size)
        assertTrue(ArtistOpenArtRules.ranked(photos).first().editorial)
        assertEquals("Photographer",photos.first().author)
    }

    @Test fun openverseDoesNotConfuseTheTownOrTributeBandWithTheArtist() {
        val hits=ArtistOpenArtRules.openverse(ov(
            indexed("Portishead Marina, Portishead UK"),indexed("Ren tribute band live",2),
            indexed("Ren Gill live on stage",3),indexed("Ren Gill portrait",4,license="by-nd",licenseUrl="https://creativecommons.org/licenses/by-nd/4.0/"),
            indexed("Ren Gill portrait",5,url="https://127.0.0.1/photo.jpg"), indexed("Ren Gill portrait",6,author=""),
            indexed("Ren Gill studio portrait",7),indexed("Ren Gill concert",8,license="by",licenseUrl="https://creativecommons.org/licenses/by-sa/4.0/")),names)!!
        assertEquals(2,hits.size)
        assertTrue(hits.all { it.page.startsWith("https://www.flickr.com/photos/") })
        assertTrue(hits.all { "indexed" in it.license })
        assertEquals(listOf("Ren Gill"),ArtistOpenArtRules.queryNames(names))
    }

    @Test fun qualityRequiresAProminentFaceAndUsableContrastAndDetail() {
        val luma=FloatArray(64*36) { i -> if ((i/64+i%64)%2==0) 0.18f else 0.78f }
        assertNotNull(ArtistOpenArtRules.visual(true,luma))
        assertNull(ArtistOpenArtRules.visual(false,luma))
        assertNull(ArtistOpenArtRules.visual(true,FloatArray(64*36) { 0.5f }))
        assertNull(ArtistOpenArtRules.visual(true,FloatArray(64*36) { 0.05f }))
        assertNull(ArtistOpenArtRules.visual(true,FloatArray(3)))
    }

    @Test fun commonsFirstAndOpenverseOnlyWhenTheAcceptedPoolIsSparse() = runBlocking {
        val calls=mutableListOf<String>()
        val result=ArtistOpenArtRules.discover(id,"Q123",names,{ endpoint, args ->
            calls += endpoint
            when(endpoint) {
                ArtistOpenArtRules.WIKIDATA -> wiki()
                ArtistOpenArtRules.COMMONS -> if (args["list"]=="categorymembers") """{"query":{"categorymembers":[]}}""" else commons(*List(10){page(it+1)}.toTypedArray())
                else -> error("Openverse not needed")
            }
        },{ p -> OpenArtVisual(1f, p.title.substringAfterLast(' ').substringBefore('.').toLong() * -7046029254386353131L) })
        assertTrue(result.complete)
        assertEquals(10,result.photos.size)
        assertFalse(calls.contains(ArtistOpenArtRules.OPENVERSE))
        assertEquals(ArtistOpenArtRules.WIKIDATA,calls.first())
    }

    @Test fun sparseOrPoorCommonsFallsBackAndDuplicatePhotosAreRejected() = runBlocking {
        val calls=mutableListOf<String>()
        val result=ArtistOpenArtRules.discover(id,"Q123",names,{ endpoint,args ->
            calls += endpoint
            when(endpoint) {
                ArtistOpenArtRules.WIKIDATA -> wiki()
                ArtistOpenArtRules.COMMONS -> if (args["list"]=="categorymembers") """{"query":{"categorymembers":[]}}""" else commons(page(1),page(2))
                ArtistOpenArtRules.OPENVERSE -> ov(indexed("Ren Gill studio portrait",3),indexed("Ren Gill portrait",4))
                else -> error("unexpected endpoint")
            }
        },{ p ->
            if (p.source=="Wikimedia Commons" && "2.jpg" in p.title) null
            else OpenArtVisual(1f, if (p.page.endsWith("/4")) 0x33333333L else if (p.source=="Wikimedia Commons") 0L else 0x33333333L)
        })
        assertTrue(calls.contains(ArtistOpenArtRules.OPENVERSE))
        assertEquals(2,result.photos.size)
        assertTrue(result.photos.any { it.source=="Openverse / Flickr" })
    }

    @Test fun openverseCommonsLicenceIsCheckedAtTheOriginalFile() = runBlocking {
        var checked = false
        val result = ArtistOpenArtRules.discover(id, null, names, { endpoint, args ->
            when (endpoint) {
                ArtistOpenArtRules.OPENVERSE -> ov(indexed("Ren Gill studio portrait", url="https://upload.wikimedia.org/wikipedia/commons/a/a1/img1.jpg",
                    source="wikimedia",landing="https://commons.wikimedia.org/wiki/File:Ren_Gill_1.jpg"))
                ArtistOpenArtRules.COMMONS -> {
                    checked = true
                    assertEquals("File:Ren Gill 1.jpg", args["titles"])
                    commons(page(1, license="https://creativecommons.org/licenses/by-nd/4.0/"))
                }
                else -> error("unexpected provider")
            }
        }, { error("do not inspect an image with a restricted licence") })
        assertTrue(checked)
        assertTrue(result.photos.isEmpty())
    }

    @Test fun mismatchedWikidataStopsWithoutSearchingOrDecoding() = runBlocking {
        val result=ArtistOpenArtRules.discover(id,"Q123",names,{ endpoint,_ ->
            assertEquals(ArtistOpenArtRules.WIKIDATA,endpoint); wiki(another)
        },{ error("must not decode") })
        assertTrue(result.photos.isEmpty())
    }

    @Test fun cachedCreditsRoundTripAndInvalidDownloadsAreRefused() {
        val photo=ArtistOpenArtRules.commons(commons(page(1)),names,true)!!.single()
        assertEquals(photo,ArtistOpenArtRules.credit(photo.json().toString()))
        val cache=OpenArtCache(100L,listOf(photo))
        assertEquals(cache,ArtistOpenArtRules.cache(ArtistOpenArtRules.encodeCache(cache)))
        assertNull(ArtistOpenArtRules.credit(photo.copy(url="https://not-a-source.example/x.jpg").json().toString()))
        assertEquals("File:Ren Gill.jpg",ArtistOpenArtRules.commonsTitle("https://commons.wikimedia.org/wiki/File%3ARen_Gill.jpg"))
    }
}
