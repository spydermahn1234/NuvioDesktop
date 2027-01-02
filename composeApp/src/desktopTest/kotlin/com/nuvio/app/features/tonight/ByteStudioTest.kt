package com.nuvio.app.features.tonight

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import java.time.Instant
import kotlin.test.*

class ByteStudioTest {
    private val now = Instant.parse("2027-01-02T10:00:00Z")
    private val song = StudioSong(ByteArtistIdentity("Ren", "UCabcdefghijklmnopqrstuv"),
        "abcdefghijk", "Hi Ren", "Album", "MPRE12345")
    private val waiting = ByteStudio().enqueue(song, "req", now)!!
    private val posted = waiting.copy(requests = waiting.requests.map { it.copy(posted = true) })
    private fun reply() = buildJsonObject {
        put("type", ByteStudio.ACTION); put("id", "answer"); put("target", "pc"); put("request", "req")
        put("expires", now.plusSeconds(3600).toString())
        put("song", Json.encodeToJsonElement(StudioSong.serializer(), song))
        putJsonObject("artist") { put("label", "Stage"); put("light", "FFEEDD"); put("atmosphere", "Dust") }
        putJsonObject("album") { put("label", "Theatre"); put("camera", .65f) }
        putJsonObject("track") { put("label", "Light"); put("pulse", .5f) }
    }

    @Test fun rejectsMismatchesAndMalformedProfiles() {
        assertNull(waiting.accept(reply(), now))
        assertNull(posted.accept(reply(), now.plusSeconds(172800)))
        assertNull(posted.enqueue(song, "again", now))
        assertNull(posted.accept(JsonObject(reply() + ("song" to Json.encodeToJsonElement(
            StudioSong.serializer(), song.copy(video = "bcdefghijkl")))), now))
        for (bad in listOf("""{"label":"Bad","pulse":9}""", """{"label":"Bad","atmosphere":"Code"}""",
            """{"label":"Bad","url":"remote"}""", """{"label":"Bad","light":"XYZ"}""")) {
            assertNull(posted.accept(JsonObject(reply() + ("track" to Json.parseToJsonElement(bad))), now))
        }
        assertNull(posted.resolve(song))
        assertTrue(posted.entries.isEmpty())
    }

    @Test fun sheetsAreBoundToOneRecordingAndValidatedBeforeCaching() {
        fun accept(raw: String) = posted.accept(JsonObject(reply() + ("cues" to Json.parseToJsonElement(raw))), now)
        val accepted = assertNotNull(accept("""[{"atMs":4000,"action":"Lift"},{"atMs":16000,"action":"Reveal"}]"""))
        val cached = Json.decodeFromString(ByteStudio.serializer(), Json.encodeToString(ByteStudio.serializer(), accepted))
        assertEquals(listOf(StudioCue(4000, "Lift"), StudioCue(16000, "Reveal")), cached.cuesFor(song))
        assertTrue(cached.cuesFor(song.copy(video = "bcdefghijkl")).isEmpty())
        assertTrue(cached.cuesFor(song.copy(artist = song.artist.copy(channel = "UCabcdefghijklmnopqrstuw"))).isEmpty())
        for (bad in listOf(
            """[{"atMs":-5,"action":"Lift"}]""",
            """[{"atMs":"10","action":"Lift"}]""",
            """[{"atMs":20,"action":"Other"}]""",
            """[{"atMs":20,"action":"Photo","url":"remote"}]""",
            """[{"atMs":30,"action":"Rise"},{"atMs":20,"action":"Fall"}]""",
            """[{"atMs":30,"action":"Reveal"},{"atMs":40,"action":"Reveal"}]""",
            (1..25).joinToString(",", "[", "]") { """{"atMs":$it,"action":"Lift"}""" }
        )) assertNull(accept(bad))
    }

    @Test fun cachedHierarchySurvivesRestart() {
        val accepted = assertNotNull(posted.accept(reply(), now))
        val cached = Json.decodeFromString(ByteStudio.serializer(), Json.encodeToString(ByteStudio.serializer(), accepted))
        assertNull(cached.accept(reply(), now))
        val profile = assertNotNull(cached.resolve(song))
        assertEquals(.65f, profile.camera)
        assertEquals(.5f, profile.pulse)
        assertEquals(0xFFFFEEDDL, profile.light)
        val other = song.copy(video = "bcdefghijkl")
        assertEquals("Theatre", cached.resolve(other)?.label)
        assertEquals("Stage", cached.resolve(other.copy(record = ""))?.label)
        assertNull(cached.resolve(song.copy(artist = song.artist.copy(channel = "UCabcdefghijklmnopqrstuw"))))
    }

    @Test fun queuePostsOnceAndIgnoresReplays() = runBlocking {
        val markers = mutableListOf<String>()
        val api = object : ByteInbox {
            override fun comments(since: Instant) = listOf(buildJsonObject {
                put("created_at", now.toString()); put("updated_at", now.toString())
                putJsonObject("user") { put("id", 12) }
                put("body", ByteWire.COMMAND + "\n" + reply())
            })
            override fun post(marker: String, data: JsonObject) {
                markers.add(marker)
                if (marker == ByteWire.RECEIPT) assertEquals("applied", data.str("status"))
            }
        }
        val disk = ByteDisk(1, "me", target = "pc", since = now.minusSeconds(60).toString(),
            options = setOf(ByteOption.enabled, ByteOption.studio), announced = true, studio = waiting)
        val queue = ByteQueue(disk, {}, { true }) { error("unexpected playback") }
        assertEquals(1, queue.sync(api, 12, false, now))
        assertEquals(0, queue.sync(api, 12, false, now))
        assertEquals(listOf(ByteStudio.REQUEST, ByteWire.RECEIPT), markers)
        assertEquals("Light", queue.disk.studio.resolve(song)?.label)
    }
}
