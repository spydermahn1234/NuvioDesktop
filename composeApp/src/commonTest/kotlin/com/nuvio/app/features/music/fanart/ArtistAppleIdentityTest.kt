package com.nuvio.app.features.music.fanart

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ArtistAppleIdentityTest {
    @Test
    fun theCacheNeverUsesNameAloneOrSharesTwoChannels() {
        val a = "UC" + "a".repeat(22)
        val b = "UC" + "b".repeat(22)
        assertNull(ArtistAppleIdentity.cacheKey("Inpatient", null))
        assertNull(ArtistAppleIdentity.cacheKey("Inpatient", "not-a-channel"))
        assertTrue(ArtistAppleIdentity.cacheKey("InPatient", a) != ArtistAppleIdentity.cacheKey("InPatient", b))
        assertEquals(ArtistAppleIdentity.cacheKey(" InPatient ", a), ArtistAppleIdentity.cacheKey("inpatient", a))
        assertTrue(ArtistAppleIdentity.cacheKey("Inpatient", a) != ArtistAppleIdentity.cacheKey("Other", a))
    }

    @Test
    fun verifiedAnswersCanBeReusedWithoutASecondNetworkSearch() = runBlocking {
        val proven = ArtistAppleIdentity.resolve(null, false, null) { "1884687173" }
        assertEquals(ArtistAppleIdentity.Choice("1884687173", true), proven)
        assertEquals(ArtistAppleIdentity.Choice("1884687173", false),
            ArtistAppleIdentity.resolve(null, false, proven.id) { error("unnecessary search") })
        assertEquals(ArtistAppleIdentity.Choice("1884687174", true),
            ArtistAppleIdentity.resolve("1884687174", true, proven.id) { error("unnecessary search") })
    }

    @Test
    fun anUnverifiedLinkIsNotPersistedAndCannotOverrideAProvenAnswer() = runBlocking {
        assertFalse(ArtistAppleIdentity.resolve("7", false, null) { error("unnecessary search") }.remember)
        assertEquals("9", ArtistAppleIdentity.resolve("7", false, "9") { error("unnecessary search") }.id)
        assertEquals("9", ArtistAppleIdentity.resolve("bad", true, "9") { error("unnecessary search") }.id)
        assertFailsWith<ArtistPhotoUnavailable> { ArtistAppleIdentity.resolve(null, false, "broken") { null } }
        Unit
    }

    @Test
    fun unresolvedIdentityAndUnparseablePageRemainRetryableButEmptySuccessfulAnswerIsCached() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val parts = WarmStore<List<String>>(4, scope)
            val key = "apple"
            // Match ArtistFanartRepository.part's exact mapping: throws are null, not a completed empty list.
            suspend fun part(load: suspend () -> List<String>): List<String>? = parts.of(key) {
                runCatching { load() }.getOrNull().let { it to (it != null) }
            }
            assertNull(part {
                ArtistAppleIdentity.resolve(null, false, null) { null }
                emptyList()
            })
            assertFalse(parts.has(key))
            assertNull(part {
                ArtistAppleIdentity.answered<List<String>>(null)
            })
            assertFalse(parts.has(key))
            assertEquals(emptyList(), part { ArtistAppleIdentity.answered(emptyList()) })
            assertTrue(parts.has(key))
            assertEquals(emptyList(), part { error("definitive empty answer should be reused") })
        } finally {
            scope.cancel()
        }
    }
}
