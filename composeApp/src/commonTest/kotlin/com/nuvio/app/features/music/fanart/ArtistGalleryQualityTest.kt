package com.nuvio.app.features.music.fanart

import kotlin.test.*

class ArtistGalleryQualityTest {
    @Test fun wideAndHighResolutionSquareStayFullQuality() {
        assertEquals(ArtistArtworkTier.Full, artistArtworkTier(1920, 1080))
        assertEquals(ArtistArtworkTier.Full, artistArtworkTier(1280, 720))
        assertEquals(ArtistArtworkTier.Full, artistArtworkTier(1600, 1600))
    }

    @Test fun realOneThousandPixelPortraitsAreFallbackOnly() {
        assertEquals(ArtistArtworkTier.SparsePortrait, artistArtworkTier(1000, 1000))
        assertEquals(ArtistArtworkTier.SparsePortrait, artistArtworkTier(1000, 1500))
        assertEquals(ArtistArtworkTier.SparsePortrait, artistArtworkTier(1599, 1599))
        assertNull(artistArtworkTier(999, 999))
        assertNull(artistArtworkTier(300, 300))
        assertNull(artistArtworkTier(1000, 500))
        assertNull(artistArtworkTier(1000, 2000))
        assertNull(artistArtworkTier(0, 1000))
    }

    @Test fun sharpPortraitStillNeedsTheExistingFaceAndDetailQuality() {
        val random = kotlin.random.Random(73)
        val sharp = FloatArray(64 * 36) { random.nextFloat() }
        val blurred = FloatArray(64 * 36) { (it % 64) / 63f }
        assertNotNull(ArtistOpenArtRules.visual(true, sharp))
        assertNull(ArtistOpenArtRules.visual(false, sharp))
        assertNull(ArtistOpenArtRules.visual(true, blurred))
        assertNull(ArtistOpenArtRules.visual(true, FloatArray(64 * 36) { 0.02f }))
    }
}
