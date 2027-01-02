package com.nuvio.app.features.music.fanart

import kotlin.test.*

class ArtistGalleryRulesTest {
    private val first = 0x1234567812345678L
    private val second = 0x70cf3aefaa6ac513L
    @Test fun uniqueSuccessfulHashesRatherThanCandidateCountDetermineFallback() {
        assertTrue(ArtistGalleryRules.needsFallback(List(15) { first }))
        assertEquals(1, ArtistGalleryRules.uniqueAccepted(listOf(first, first xor 1L, first xor 15L)))
        assertEquals(2, ArtistGalleryRules.uniqueAccepted(listOf(first, second, first, first xor 1L)))
        val unique = (0..7).map { bit -> 0x0f0f0f0f0f0f0f0fL xor (0xffL shl (bit*8)) }
        assertEquals(8, ArtistGalleryRules.uniqueAccepted(unique))
        assertFalse(ArtistGalleryRules.needsFallback(unique))
    }
    @Test fun rejectingOneProviderHidesResizedCopyAndRestoresOriginalFamilyOnly() {
        val originals = setOf("old-provider", "unrelated")
        val hashes = mapOf("old-provider" to first, "new-provider" to (first xor 1L), "different" to second, "unrelated" to 0x5510551055105510L)
        val result = ArtistGalleryRules.review(listOf("new-provider","different"), originals, hashes)
        assertEquals(setOf("new-provider"), result.hidden)
        assertEquals(setOf("old-provider"), result.restore)
        assertEquals(setOf("unrelated"), originals - result.restore)
    }
    @Test fun missingOrUniformFingerprintsUseExactUrlsOnly() {
        val result = ArtistGalleryRules.review(listOf("refused", "not-refused", "flat"), setOf("refused"), mapOf("refused" to 0L,"flat" to 0L))
        assertEquals(setOf("refused"), result.hidden)
        assertFalse(ArtistGalleryRules.equivalent(0L,0L))
        assertNull(ArtistGalleryRules.fingerprint(FloatArray(64)))
    }
}
