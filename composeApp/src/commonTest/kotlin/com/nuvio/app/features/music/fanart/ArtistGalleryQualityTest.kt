package com.nuvio.app.features.music.fanart

import kotlin.test.*

class ArtistGalleryQualityTest {
    @Test fun wideAndHighResolutionSquareStayFullQuality() {
        assertEquals(ArtistArtworkTier.Full, artistArtworkTier(1920, 1080))
        assertEquals(ArtistArtworkTier.Full, artistArtworkTier(1280, 720))
        assertEquals(ArtistArtworkTier.Full, artistArtworkTier(1600, 1600))
        assertEquals(ArtistArtworkTier.FullPortrait, artistArtworkTier(1933, 2903))
        assertEquals(ArtistArtworkTier.FullPortrait, artistArtworkTier(1364, 2048))
        assertTrue(ArtistOpenArtRules.highRes(1933,2903))
        assertFalse(ArtistOpenArtRules.highRes(1080,1920))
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

    @Test fun tallFaceAboveCentreIsAdmittedOnlyIfARealCoverCropFits() {
        val ratio = 1933f/2903f
        val face = ArtistPortraitFace(.34f,.12f,.66f,.28f)
        val crop = assertNotNull(artistPortraitCrop(ratio,listOf(face)))
        assertTrue(crop.top >= 0f && crop.top + crop.height <= 1f)
        assertTrue(crop.top < (1f-crop.height)/2f)
        assertTrue(face.top >= crop.top && face.bottom <= crop.top+crop.height)
        assertEquals(16f/9f,ratio/crop.height,0.001f)
        assertNull(artistPortraitCrop(ratio,listOf(face, ArtistPortraitFace(.35f,.68f,.60f,.84f))))
        assertNull(artistPortraitCrop(ratio,listOf(ArtistPortraitFace(.35f,.01f,.65f,.18f))))
        assertNull(artistPortraitCrop(ratio,listOf(ArtistPortraitFace(.48f,.20f,.51f,.21f))))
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
