package com.nuvio.app.features.tonight

import java.time.Instant
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import kotlin.test.*

class ByteStudioWakeTest {
    private val now = Instant.parse("2027-01-02T12:00:00Z")
    private val target = "ddd644af-51cd-4f81-a8c3-86f67c327c3e"
    private val request = "12345678-1234-1234-1234-123456789012"
    private val song = StudioSong(ByteArtistIdentity("Example", "UCabcdefghijklmnopqrstuv"), "abcdefghijk", "Example song")
    private val base = ByteDisk(1,"me", target, now.minusSeconds(60).toString(), setOf(ByteOption.enabled, ByteOption.studio),
        announced = true, studio = ByteStudio().enqueue(song, request, now)!!)

    private class Inbox(
        val calls: MutableList<String>, val fail: Boolean = false, val beforeWake: () -> Unit = {}
    ) : ByteInbox {
        override fun comments(since: Instant): List<JsonObject> { calls += "read"; return emptyList() }
        override fun post(marker: String, data: JsonObject) {
            calls += marker
            assertEquals(ByteStudio.REQUEST, marker)
        }
        override fun wakeStudio(target: String, requestId: String, active: () -> Boolean): Boolean {
            assertTrue(active())
            beforeWake()
            calls += "wake"
            if (fail) error("network unavailable")
            return true
        }
    }

    @Test fun wakeAfterCommittedOriginalRequestAndNoRepeat() = runBlocking {
        var saved = base
        val calls = mutableListOf<String>()
        val api = Inbox(calls, beforeWake = { assertTrue(saved.studio.requests.single().posted) })
        val q = ByteQueue(base, {saved=it}, {true}) { error("playback not expected") }
        q.sync(api, 12, false, now)
        assertEquals(listOf(ByteStudio.REQUEST,"wake","read"),calls)
        assertTrue(q.studioWakeAttempted)
        assertFalse(q.studioWakeFailed)
        calls.clear()
        val restarted = ByteQueue(saved, {saved=it}, {true}) { error("playback not expected") }
        restarted.sync(api,12,false,now.plusSeconds(10))
        assertEquals(listOf("read"),calls)
        assertFalse(restarted.studioWakeAttempted)
    }
    @Test fun wakeFailureDoesNotRepostOrPreventReplyRead() = runBlocking {
        var saved = base
        val calls = mutableListOf<String>()
        val api = Inbox(calls, fail = true)
        val q = ByteQueue(base,{saved=it},{true}) { error("playback not expected") }
        q.sync(api,12,false,now)
        assertTrue(saved.studio.requests.single().posted)
        assertTrue(q.studioWakeFailed)
        assertEquals(listOf(ByteStudio.REQUEST,"wake","read"),calls)
        calls.clear()
        ByteQueue(saved,{saved=it},{true}) { error("playback not expected") }.sync(api,12,false,now.plusSeconds(10))
        assertEquals(listOf("read"),calls)
    }
    @Test fun replyOnFirstReadClearsQueueAndProducesReceipt() = runBlocking {
        val calls = mutableListOf<String>()
        var saved = base
        val api = object : ByteInbox {
            override fun post(marker: String, data: JsonObject) {
                calls += marker
                if (marker == ByteWire.RECEIPT) assertEquals("applied",data.str("status"))
            }
            override fun wakeStudio(target: String, requestId: String, active: () -> Boolean): Boolean {
                assertTrue(saved.studio.requests.single().posted)
                calls += "wake"
                return true
            }
            override fun comments(since: Instant): List<JsonObject> {
                val payload = buildJsonObject {
                    put("target",target); put("id","studio-$request"); put("type",ByteStudio.ACTION)
                    put("expires",now.plusSeconds(60).toString()); put("request",request)
                    put("song",Json.encodeToJsonElement(StudioSong.serializer(),song))
                    put("artist",buildJsonObject {put("label","Daylight");put("light","FFD447");put("atmosphere","Dust")})
                    put("track",buildJsonObject {put("label","Golden light")})
                }
                return listOf(buildJsonObject {
                    put("created_at",now.toString());put("updated_at",now.toString())
                    put("user",buildJsonObject {put("id",12)})
                    put("body","nuvio-action-v1\n$payload")
                })
            }
        }
        val q=ByteQueue(base,{saved=it},{true}) { error("playback not expected") }
        assertEquals(1,q.sync(api,12,false,now))
        assertTrue(saved.studio.requests.isEmpty())
        assertEquals(listOf(ByteStudio.REQUEST,"wake",ByteWire.RECEIPT),calls)
    }
    @Test fun disabledAndExpiredRequestsNeverWake() = runBlocking {
        val calls=mutableListOf<String>()
        val api=Inbox(calls)
        ByteQueue(base.copy(options=setOf(ByteOption.enabled)),{}, {true}) { error("playback not expected") }.sync(api,12,false,now)
        assertEquals(listOf("read"),calls)
        calls.clear()
        val expired = base.copy(studio=base.studio.copy(requests=base.studio.requests.map { it.copy(expires=now.toString()) }))
        ByteQueue(expired,{}, {true}) {error("playback not expected")}.sync(api,12,false,now)
        assertEquals(listOf("read"),calls)
    }
    @Test fun exactEndpointAndMinimalSignal() {
        assertTrue(ByteStudioWake.paired("spydermahn1234/Spyder-s-Brain","15"))
        assertFalse(ByteStudioWake.paired("spydermahn1234/Spyder-s-Brain","16"))
        assertFalse(ByteStudioWake.paired("elsewhere/Spyder-s-Brain","15"))
        val body=ByteStudioWake.payload(target,request)!!
        assertEquals(setOf("target","request"),body.keys)
        assertEquals(target,body.str("target"))
        assertEquals(request,body.str("request"))
        assertNull(ByteStudioWake.payload("https://example.test",request))
        assertNull(ByteStudioWake.payload(target,"bad"))
        val endpoint=buildJsonObject {
            put("state","open");put("number",18);put("title",ByteStudioWake.TITLE)
            put("user",buildJsonObject {put("id",ByteStudioWake.OWNER)})
            put("pull_request",JsonObject(emptyMap()))
        }
        assertTrue(ByteStudioWake.endpoint(endpoint))
        assertFalse(ByteStudioWake.endpoint(JsonObject(endpoint+("state" to JsonPrimitive("closed")))))
        assertFalse(ByteStudioWake.endpoint(JsonObject(endpoint+("number" to JsonPrimitive(19)))))
        assertFalse(ByteStudioWake.endpoint(JsonObject(endpoint-"pull_request")))
        assertFalse(ByteStudioWake.endpoint(JsonObject(endpoint+("title" to JsonPrimitive("different endpoint")))))
    }
    @Test fun pollingBoundedAndOnlyWhilePending() {
        assertEquals(10_000L,ByteStudioPoll.delayMs(120_000,0,true,false))
        assertEquals(300_000L,ByteStudioPoll.delayMs(120_000,0,false,false))
        assertEquals(300_000L,ByteStudioPoll.delayMs(120_000,120_000,true,false))
        assertEquals(45_000L,ByteStudioPoll.delayMs(120_000,120_000,true,true))
    }
}
