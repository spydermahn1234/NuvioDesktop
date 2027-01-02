package com.nuvio.app.features.tonight

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.time.Instant
import javax.imageio.ImageIO
import kotlin.test.*

class ByteArtistGalleryTest {
    private val now = Instant.parse("2027-01-02T10:00:00Z")
    private val artist = ByteArtistIdentity("Ren", "UCabcdefghijklmnopqrstuv")
    private val another = ByteArtistIdentity("Another", "UCabcdefghijklmnopqrstuw")
    private val target = "paired-target"
    private val photo = ByteCuratedPhoto("https://upload.wikimedia.org/wikipedia/commons/a/ab/Artist.jpg",
        "https://commons.wikimedia.org/wiki/File:Artist.jpg", "Photographer", "CC BY 4.0",
        "https://creativecommons.org/licenses/by/4.0/")
    private val base = ByteDisk(1, "me", target = target, since = now.minusSeconds(90).toString(),
        options = setOf(ByteOption.enabled, ByteOption.artistArtwork), announced = true)
    private val req = ByteArtistGallery.enqueue(emptyList(), artist, "request-id", now)!!.single()
    private val local = ByteLocalPhoto(artist, "file:///artist-cache/owned.jpg", photo)
    private fun response(a: ByteArtistIdentity = artist, request: String = req.id,
                         photos: List<ByteCuratedPhoto> = listOf(photo), expires: Instant = now.plusSeconds(3600)) = buildJsonObject {
        put("target", target); put("id", "response-id"); put("type", ByteArtistGallery.ACTION)
        put("expires", expires.toString()); put("request", request)
        put("artist", buildJsonObject { put("name", a.name); put("channel", a.channel) })
        put("photos", JsonArray(photos.map { p -> buildJsonObject {
            put("image", p.image); put("page", p.page); put("author", p.author)
            put("license", p.license); put("licenseUrl", p.licenseUrl)
        } }))
    }
    private fun comment(action: JsonObject = response(), owner: Long = 12, updated: Instant = now) = buildJsonObject {
        put("created_at", now.toString()); put("updated_at", updated.toString())
        put("user", buildJsonObject { put("id", owner) }); put("body", ByteWire.COMMAND + "\n" + action)
    }
    private class Inbox(vararg val rows: JsonObject) : ByteInbox {
        val posts = ArrayList<Pair<String,JsonObject>>()
        var failReceipt = false
        override fun comments(since: Instant) = rows.toList()
        override fun post(marker: String, data: JsonObject) {
            if (failReceipt && marker == ByteWire.RECEIPT) error("offline")
            posts += marker to data
        }
    }
    @Test fun exactArtistRequestIsBoundedAndSharesNoTrackData() {
        assertTrue(artist.valid())
        assertFalse(ByteArtistIdentity("Unrelated","Ren").valid())
        assertNull(ByteArtistGallery.enqueue(listOf(req),artist,"another",now))
        val wire = req.wire(target, now)
        assertEquals(setOf("target","id","at","expires","artist"), wire.keys)
        assertEquals(setOf("name","channel"), wire.getValue("artist").jsonObject.keys)
        assertNull(ByteArtistGallery.enqueue(listOf(req.copy(result="applied")),artist,"repeat",now.plusSeconds(60)))
        assertNotNull(ByteArtistGallery.enqueue(listOf(req.copy(result="applied")),artist,"repeat",now.plusSeconds(13*3600)))
        val full = (1..4).map { req.copy(id="id$it",artist=artist.copy(channel=artist.channel.dropLast(1)+"$it")) }
        assertNull(ByteArtistGallery.enqueue(full,another,"new",now))
    }
    @Test fun exactUnexpiredPostedRequestOnly() {
        val posted = req.copy(posted = true)
        assertNotNull(ByteArtistGallery.reply(response(), listOf(posted), now))
        assertNull(ByteArtistGallery.reply(response(another), listOf(posted), now))
        assertNull(ByteArtistGallery.reply(response(request="wrong"),listOf(posted),now))
        assertNull(ByteArtistGallery.reply(response(),listOf(req),now))
        assertNull(ByteArtistGallery.reply(response(),listOf(posted.copy(result="applied")),now))
        assertNull(ByteArtistGallery.reply(response(expires=now.plusSeconds(90000)),listOf(posted),now))
        assertNull(ByteArtistGallery.reply(response(),listOf(posted),now.plusSeconds(90000)))
        assertNull(ByteArtistGallery.reply(response(photos=listOf(photo,photo)),listOf(posted),now))
        assertNotNull(ByteArtistGallery.reply(response(photos=emptyList()),listOf(posted),now))
        assertNull(ByteWire.parse(comment(owner=44),12,target,now,now.minusSeconds(90)))
        assertNull(ByteWire.parse(comment(updated=now.plusSeconds(1)),12,target,now,now.minusSeconds(90)))
        assertNull(ByteWire.parse(comment(),12,"other",now,now.minusSeconds(90)))
    }
    @Test fun noLocalPathsUnknownHostsQueriesOrFalseLicence() {
        assertTrue(ByteArtistGallery.licensedPhoto(photo))
        for (bad in listOf("http://upload.wikimedia.org/p.jpg", "file:///private.jpg", "https://127.0.0.1/p.jpg",
            "https://upload.wikimedia.org.evil.test/p.jpg", "https://upload.wikimedia.org@evil.test/p.jpg",
            "https://upload.wikimedia.org:444/p.jpg", "https://upload.wikimedia.org/p.jpg?token=x",
            "https://upload.wikimedia.org/p.svg", "https://upload.wikimedia.org/%2e%2e/p.png",
            "https://upload.wikimedia.org/p.jpg#bad"))
            assertFalse(ByteArtistGallery.licensedPhoto(photo.copy(image=bad)),bad)
        assertFalse(ByteArtistGallery.licensedPhoto(photo.copy(licenseUrl="https://example.net/licenses/by/4.0/")))
        assertFalse(ByteArtistGallery.licensedPhoto(photo.copy(license="CC BY-SA 4.0")))
        assertFalse(ByteArtistGallery.licensedPhoto(photo.copy(page="https://www.nme.com/not-this-photo")))
        assertFalse(ByteArtistGallery.licensedPhoto(photo.copy(author="https://bad.example")))
        assertFalse(ByteArtistDownloads.publicAddress(InetAddress.getByName("127.0.0.1")))
        assertFalse(ByteArtistDownloads.publicAddress(InetAddress.getByName("10.0.0.1")))
        assertFalse(ByteArtistDownloads.publicAddress(InetAddress.getByName("100.64.0.1")))
        assertFalse(ByteArtistDownloads.publicAddress(InetAddress.getByName("::1")))
    }
    @Test fun rockSoundCdnIsBoundToPublisherAndRequiresRealLicenceMetadata() {
        val rock = photo.copy(image="https://spaces.rocksound.tv/uploads/2026/01/ren.jpg",
            page="https://rocksound.tv/news/ren", author="Photographer")
        assertTrue(ByteArtistGallery.licensedPhoto(rock))
        assertFalse(ByteArtistGallery.licensedPhoto(rock.copy(license="All rights reserved")))
        assertFalse(ByteArtistGallery.licensedPhoto(rock.copy(page="https://www.nme.com/ren")))
        assertFalse(ByteArtistGallery.licensedPhoto(rock.copy(image="https://spaces.rocksound.tv/private/ren.jpg")))
        assertFalse(ByteArtistGallery.licensedPhoto(rock.copy(image="https://spaces.rocksound.tv/uploads/ren.jpg?token=secret")))
        assertFalse(ByteArtistGallery.licensedPhoto(ByteArtistGallery.personalSource))
        assertNull(ByteArtistGallery.reply(response(photos=listOf(ByteArtistGallery.personalSource)),listOf(req.copy(posted=true)),now))
    }

    @Test fun personalFileImportIsLocalBoundedAndRetainsProvenance() = runBlocking {
        val directory = java.nio.file.Files.createTempDirectory("personal-art-test")
        val root = directory.resolve("cache")
        val source = directory.resolve("permitted.png")
        val small = directory.resolve("small.png")
        ImageIO.write(BufferedImage(1200,675,BufferedImage.TYPE_INT_RGB),"png",source.toFile())
        assertFails { ByteArtistDownloads.clean(java.nio.file.Files.readAllBytes(source)) }
        assertEquals(1200,ImageIO.read(ByteArtistDownloads.clean(java.nio.file.Files.readAllBytes(source),personal=true).inputStream()).width)
        ImageIO.write(BufferedImage(120,80,BufferedImage.TYPE_INT_RGB),"png",small.toFile())
        val pair = "00000000-0000-0000-0000-000000000001"
        suspend fun import(old: List<ByteLocalPhoto> = emptyList(), enabled: Boolean = true) =
            ByteArtistDownloads.importPersonal(root,pair,artist,listOf(small,source),old,{enabled},
                knownPictures={emptyList()},rejectedPictures={emptySet()},checkPhoto={true},
                admit={existing,candidates,rejected -> candidates.filterNot { it in existing || it in rejected }})
        try {
            val result=import()
            assertEquals("partial_artwork",result.result)
            val saved=result.photos.single()
            assertTrue(saved.personal)
            assertEquals(ByteArtistGallery.personalSource,saved.source)
            assertTrue(ByteArtistGallery.validStoredPhoto(saved))
            assertFalse(ByteArtistGallery.validStoredPhoto(saved.copy(personal=false)))
            assertTrue(ByteArtistDownloads.owned(root,pair,saved.localUri))
            assertFalse(saved.localUri.contains("permitted.png"))
            assertTrue(import(old=result.photos).photos.isEmpty())
            assertEquals("unavailable",import(enabled=false).result)
            assertTrue(java.nio.file.Files.exists(source))
            assertEquals(saved,Json.decodeFromString(ByteLocalPhoto.serializer(),Json.encodeToString(ByteLocalPhoto.serializer(),saved)))
        } finally {
            java.nio.file.Files.walk(directory).use { paths -> paths.sorted(java.util.Comparator.reverseOrder()).forEach { java.nio.file.Files.deleteIfExists(it) } }
        }
    }
    @Test fun localRasterOnlyAndMetadataReencoded() {
        val pixels = BufferedImage(1600,900,BufferedImage.TYPE_INT_RGB)
        val png = ByteArrayOutputStream().also { assertTrue(ImageIO.write(pixels,"png",it)) }.toByteArray()
        val clean = ByteArtistDownloads.clean(png)
        assertEquals(0xff.toByte(),clean[0])
        assertEquals(1600,ImageIO.read(clean.inputStream()).width)
        assertFails { ByteArtistDownloads.clean("<svg onload='alert(1)'/>".toByteArray()) }
        assertFails { ByteArtistDownloads.clean(ByteArray(12*1024*1024+1)) }
    }
    @Test fun originalTallRasterPassesSizeGateWithoutAnyDistortionOrTinyUpscale() {
        fun raster(w:Int,h:Int): ByteArray = ByteArrayOutputStream().also {
            assertTrue(ImageIO.write(BufferedImage(w,h,BufferedImage.TYPE_INT_RGB),"png",it))
        }.toByteArray()
        val tall = ImageIO.read(ByteArtistDownloads.clean(raster(1933,2903)).inputStream())
        assertEquals(2560,tall.height)
        assertEquals(1933.0/2903,tall.width.toDouble()/tall.height,.001)
        assertFails { ByteArtistDownloads.clean(raster(300,450)) }
        assertFails { ByteArtistDownloads.clean(raster(1000,1500)) }
    }
    @Test fun realQueuePostsOnlyOptedInAndAppliesExactReplyOnce() = runBlocking {
        var calls = 0
        var disk = base.copy(artistRequests=listOf(req))
        val inbox=Inbox(comment(),comment())
        fun queue() = ByteQueue(disk,{ disk=it },{true}, importArtwork = { r,p,old ->
            calls++; assertEquals(req.id,r.id); assertEquals(listOf(photo),p); assertTrue(old.isEmpty())
            ByteArtistImport(listOf(local),"applied")
        }) { error("not playback") }
        assertEquals(1,queue().sync(inbox,12,false,now))
        assertEquals(1,calls); assertEquals(listOf(local),disk.artistPhotos)
        assertEquals("applied",disk.artistRequests.single().result)
        assertEquals(listOf(ByteArtistGallery.REQUEST,ByteWire.RECEIPT),inbox.posts.map { it.first })
        assertEquals(0,queue().sync(inbox,12,false,now))
        assertEquals(1,calls)
        val saved = Json.encodeToString(ByteDisk.serializer(),disk)
        assertEquals(disk,Json.decodeFromString(ByteDisk.serializer(),saved))
        val legacy = Json.decodeFromString(ByteDisk.serializer(), """{"profile":1,"identity":"me","target":"pc"}""")
        assertTrue(legacy.artistRequests.isEmpty() && legacy.artistPhotos.isEmpty())
        val off = disk.copy(options=setOf(ByteOption.enabled),seen=emptyMap(),artistRequests=listOf(req))
        val api=Inbox(comment())
        assertEquals(1,ByteQueue(off,{}, {true}, importArtwork={_,_,_->error("no permission")}) { error("not playback") }.sync(api,12,false,now))
        assertEquals(listOf(ByteWire.RECEIPT),api.posts.map { it.first })
        assertEquals("disabled",api.posts.single().second.str("status"))
    }
    @Test fun receiptFailureCannotRepeatArtworkImport() = runBlocking {
        var disk = base.copy(artistRequests=listOf(req.copy(posted=true)))
        var calls=0
        val api = Inbox(comment())
        fun queue()=ByteQueue(disk,{disk=it},{true},importArtwork={_,_,_->
            calls++; ByteArtistImport(listOf(local),"applied")
        }){error("not playback")}
        api.failReceipt=true
        assertFails { queue().sync(api,12,false,now) }
        api.failReceipt=false
        assertEquals(0,queue().sync(api,12,false,now))
        assertEquals(1,calls); assertEquals(listOf(local),disk.artistPhotos)
    }
    @Test fun actualImportOnlyAdmitsOwnedLocalRasterAndPreservesExistingRejections() = runBlocking {
        val root = java.nio.file.Files.createTempDirectory("byte-artwork-test")
        val pair = "00000000-0000-0000-0000-000000000001"
        val live = req.copy(requested=Instant.now().toString(),expires=Instant.now().plusSeconds(100).toString())
        val pixels = BufferedImage(1600,900,BufferedImage.TYPE_INT_RGB)
        val bytes = ByteArrayOutputStream().also { ImageIO.write(pixels,"png",it) }.toByteArray()
        val calls=ArrayList<java.net.URI>()
        suspend fun fetchGallery(rejected:Set<String> = emptySet(), former:List<ByteLocalPhoto> = emptyList(), approved:Boolean = true) =
            ByteArtistDownloads.importPhotos(root,pair,live,listOf(photo),former,{approved},
                fetchBytes={u-> calls+=u; bytes},knownPictures={emptyList()},rejectedPictures={rejected},
                checkPhoto={uri-> assertTrue(ByteArtistDownloads.owned(root,pair,uri)); true},
                admit={existing,candidates,refused-> candidates.filterNot { it in existing || it in refused }})
        try {
            val got = fetchGallery()
            assertEquals("applied",got.result)
            val saved=got.photos.single()
            assertEquals(photo,saved.source)
            assertEquals(artist,saved.artist)
            assertTrue(ByteArtistDownloads.owned(root,pair,saved.localUri))
            assertFalse(ByteArtistDownloads.owned(root,"00000000-0000-0000-0000-000000000002",saved.localUri))
            assertFalse(ByteArtistDownloads.owned(root,pair,photo.image))
            assertEquals("no_new_artwork",fetchGallery(rejected=setOf(saved.localUri)).result)
            assertEquals("no_new_artwork",fetchGallery(former=got.photos).result)
            assertEquals("unavailable",fetchGallery(approved=false).result)
            assertEquals(2,calls.size)
            assertTrue(ByteArtistDownloads.owned(root,pair,saved.localUri))
        } finally {
            // Only this test-created temporary directory, no user cache or workspace files.
            java.nio.file.Files.walk(root).use { paths -> paths.sorted(java.util.Comparator.reverseOrder())
                .forEach { java.nio.file.Files.deleteIfExists(it) } }
        }
    }

    @Test fun pairedProfileAndArtistMustBothMatchForVisibleGallery() {
        val v = ByteView(profile=1,identity="me",target=target,options=base.options,artistPhotos=listOf(local))
        assertEquals(listOf(local),ByteArtistGallery.photosFor(v,1,"me",artist))
        assertTrue(ByteArtistGallery.photosFor(v,2,"me",artist).isEmpty())
        assertTrue(ByteArtistGallery.photosFor(v,1,"new-profile",artist).isEmpty())
        assertTrue(ByteArtistGallery.photosFor(v,1,"me",another).isEmpty())
        assertTrue(ByteArtistGallery.photosFor(v.copy(options=setOf(ByteOption.enabled)),1,"me",artist).isEmpty())
    }
}
