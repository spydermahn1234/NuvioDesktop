package com.nuvio.app.features.tonight

import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import kotlin.test.*

class ByteNuvioTest {
    private val now = Instant.parse("2026-12-25T15:00:00Z")
    private val since = now.minusSeconds(90)
    private val base = ByteDisk(1, "me", "pc", since.toString(), setOf(ByteOption.enabled), announced = true)
    private fun comment(type: String = "nuvio.dna.set", extra: String = """"items":[{"title":"Test","kind":"movie","text":"Slow","tension":[10,80]}]""",
                        owner: Long = 12, ttl: Long = 60, updated: Instant = now, id: String = "a") = buildJsonObject {
        put("created_at", now.toString())
        put("updated_at", updated.toString())
        put("user", buildJsonObject { put("id",owner) })
        put("body", "nuvio-action-v1\n" + """{"type":"$type","target":"pc","id":"$id","expires":"${now.plusSeconds(ttl)}",$extra}""")
    }
    private class Inbox(vararg val rows: JsonObject) : ByteInbox {
        var offline = false
        val posts = mutableListOf<JsonObject>()
        override fun comments(since: Instant) = rows.toList()
        override fun post(marker: String, data: JsonObject) {
            check(!offline)
            posts += data
        }
    }
    @Test fun rejectsSpoofsEditsExpiryAndOtherDevices() {
        for (bad in listOf(comment(owner=77),comment(updated=now.plusSeconds(1)),comment(ttl=0),
            comment(ttl=172801),comment("nuvio.playback.control",ttl=121),comment("nuvio.shell"))) {
            assertNull(ByteWire.parse(bad,12,"pc",now,since))
        }
        assertNull(ByteWire.parse(comment(),12,"other",now,since))
        assertNull(ByteWire.parse(comment(),12,"pc",now,now.plusSeconds(1)))
        assertNotNull(ByteWire.parse(comment(),12,"pc",now,since))
    }
    @Test fun oneReceiptAcrossRestarts() = runBlocking {
        val api = Inbox(comment(),comment())
        var disk = base
        fun queue() = ByteQueue(disk, { disk = Json.decodeFromString(ByteDisk.serializer(),Json.encodeToString(ByteDisk.serializer(),it)) },{true}) { error("play") }
        assertEquals(1,queue().sync(api,12,false,now))
        assertEquals(0,queue().sync(api,12,false,now))
        assertEquals(listOf(10,80),disk.pages.single().tension)
        assertEquals("applied",api.posts.single().str("status"))
    }
    @Test fun readAndControlAreOffByDefault() = runBlocking {
        val api = Inbox(comment("nuvio.playback.control",""""action":"pause""""),comment("nuvio.history.read",""""x":0""",id="b"))
        val q = ByteQueue(base, {}, {true}) { error("unexpected playback") }
        q.sync(api,12,false,now)
        assertEquals(listOf("disabled","disabled"),api.posts.map { it.str("status") })
        assertTrue(api.posts.all { it["context"] == null })
        assertTrue(ByteMedia.snapshot(setOf(ByteOption.nowplaying),"context").isEmpty())
    }
    @Test fun receiptFailureCannotRepeatSkip() = runBlocking {
        var disk = base.copy(options=base.options+ByteOption.playback)
        val api = Inbox(comment("nuvio.playback.control",""""action":"back10""""))
        var calls = 0
        fun queue() = ByteQueue(disk,{disk=it},{true}) { calls++; "dispatched" }
        api.offline = true
        assertFails { queue().sync(api,12,false,now) }
        api.offline = false
        queue().sync(api,12,false,now)
        assertEquals(1,calls)
        assertEquals("dispatched",api.posts.single().str("status"))
    }
    @Test fun allSectionsAndNoOverlaps() {
        val date = LocalDate.parse("2026-12-25")
        val items = ByteSection.entries.map { section ->
            buildJsonObject {
                put("kind","movie"); put("section",section.name); put("title","Test"); put("text","Clue")
                if (section == ByteSection.tonight) { put("date",date.toString()); put("at","20:15"); put("minutes",102) }
            }
        }
        fun parse(rows: List<JsonObject>) = ByteWire.pages(buildJsonObject {
            put("type","nuvio.pack.set"); put("items",JsonArray(rows))
        },date)
        val pages = parse(items)
        assertEquals(8,pages.size)
        assertFails { parse(items+items.first()) }
        assertEquals(7,ByteWire.merge(pages,emptyList(),date.plusDays(1)).size)
        assertFalse(byteSafe("https://invalid.example/watch"))
        assertFalse(byteSafe("github_pat_example"))
        assertFails { parse(listOf(JsonObject(items.last()+("ref" to JsonPrimitive("file:///test"))))) }
    }
    @Test fun picksRespectSkipsHistoryAndBedtime() {
        fun film(id:String, minutes:Int=90) = TonightTitle("movie",id,id,TonightKind.Film,runtimeMinutes=minutes)
        val titles = listOf(film("rest"),film("tooLong",200),film("seen"),film("preferred"),film("other"))
        val result = tonightPicks(titles,setOf("seen"),TonightTaste.Empty,0f,
            tonightSkipped(emptyMap(),"movie:rest",now.toEpochMilli()),100,0,1,now.toEpochMilli(),
            titles.take(4).associate { it.key to "Byte pick" })
        assertEquals(setOf("preferred","other"),result.map { it.title.id }.toSet())
        assertEquals("Byte pick",result.first { it.title.id=="preferred" }.why)
    }
    @Test fun dailyIsOptInAndAtMostOnceAfterSuccess() = runBlocking {
        val api = Inbox()
        val q = ByteQueue(base.copy(options=base.options+ByteOption.daily),{}, {true}) { error("play") }
        q.sync(api,12,false,now)
        q.sync(api,12,false,now.plusSeconds(15))
        assertEquals(1,api.posts.size)
        assertTrue(api.posts.single().getValue("context").jsonObject.isEmpty())
    }
}
