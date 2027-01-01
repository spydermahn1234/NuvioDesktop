package com.nuvio.app.features.music

import java.nio.file.Files
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpyderMusicReadoutTest {
    @Test
    fun trackChangesHeartbeatAndPause() {
        val folder = Files.createTempDirectory("spyder-music")
        try {
            val p = folder.resolve("nuvio_spyder_music.json")
            val writer = SpyderMusicReadout(p)
            val first = SpyderMusicReadout.Tune("A track é", "An artist", 12000L, 180000L)
            val now = 1_798_798_400_000L
            fun get(key: String) = Json.parseToJsonElement(Files.readString(p)).jsonObject.getValue(key).jsonPrimitive.content
            writer.update(first, now)
            assertEquals("1", get("version"))
            assertEquals("A track é", get("title"))
            assertEquals("An artist", get("artist"))
            assertEquals("12000", get("positionMs"))
            assertEquals("180000", get("durationMs"))
            assertEquals(now.toString(), get("atMs"))
            writer.update(first.copy(positionMs = 13000), now + 1000)
            assertEquals(now.toString(), get("atMs")) // not writing every second
            writer.update(first.copy(positionMs = 22000), now + 10000)
            assertEquals((now + 10000).toString(), get("atMs"))
            writer.update(first.copy(positionMs = 100000), now + 11000)
            assertEquals("100000", get("positionMs")) // seek updates immediately
            writer.update(first.copy(title = "Another"), now + 12000)
            assertEquals("Another", get("title"))
            writer.update(null, now + 13000)
            assertFalse(Files.exists(p))
            writer.update(first, now + 14000)
            assertTrue(Files.exists(p))
            SpyderMusicReadout(p).update(null, now + 15000) // clear an old readout on start
            assertFalse(Files.exists(p))
        } finally {
            folder.toFile().deleteRecursively()
        }
    }
}
