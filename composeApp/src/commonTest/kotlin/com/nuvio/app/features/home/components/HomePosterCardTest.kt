package com.nuvio.app.features.home.components

import com.nuvio.app.core.ui.PosterRatingBadgeScale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HomePosterCardTest {

    @Test
    fun `landscape artwork ignores custom portrait provider when original is available`() {
        val artwork = posterCardArtwork(
            isLandscapeMode = true,
            posterUrl = "https://poster-provider.example/tt1",
            posterFallbackUrl = "https://image.tmdb.org/original-poster.jpg",
            backdropUrl = null,
        )

        assertEquals("https://image.tmdb.org/original-poster.jpg", artwork.imageUrl)
        assertNull(artwork.fallbackImageUrl)
    }

    @Test
    fun `landscape backdrop falls back to original rather than custom provider`() {
        val artwork = posterCardArtwork(
            isLandscapeMode = true,
            posterUrl = "https://poster-provider.example/tt1",
            posterFallbackUrl = "https://image.tmdb.org/original-poster.jpg",
            backdropUrl = "https://image.tmdb.org/backdrop.jpg",
        )

        assertEquals("https://image.tmdb.org/backdrop.jpg", artwork.imageUrl)
        assertEquals("https://image.tmdb.org/original-poster.jpg", artwork.fallbackImageUrl)
    }

    @Test
    fun `portrait artwork retains custom poster provider and original fallback`() {
        val artwork = posterCardArtwork(
            isLandscapeMode = false,
            posterUrl = "https://poster-provider.example/tt1",
            posterFallbackUrl = "https://image.tmdb.org/original-poster.jpg",
            backdropUrl = "https://image.tmdb.org/backdrop.jpg",
        )

        assertEquals("https://poster-provider.example/tt1", artwork.imageUrl)
        assertEquals("https://image.tmdb.org/original-poster.jpg", artwork.fallbackImageUrl)
    }

    @Test
    fun `an addon landscape poster outranks the backdrop and keeps it as the fallback`() {
        val artwork = posterCardArtwork(
            isLandscapeMode = true,
            posterUrl = "https://poster-provider.example/tt1",
            posterFallbackUrl = "https://image.tmdb.org/original-poster.jpg",
            backdropUrl = "https://image.tmdb.org/backdrop.jpg",
            landscapePosterUrl = "https://aiometadata.example/landscape/tt1.jpg",
        )

        assertEquals("https://aiometadata.example/landscape/tt1.jpg", artwork.imageUrl)
        assertEquals("https://image.tmdb.org/backdrop.jpg", artwork.fallbackImageUrl)
    }

    @Test
    fun `a landscape poster without a backdrop still avoids the custom portrait provider`() {
        val artwork = posterCardArtwork(
            isLandscapeMode = true,
            posterUrl = "https://poster-provider.example/tt1",
            posterFallbackUrl = "https://image.tmdb.org/original-poster.jpg",
            backdropUrl = null,
            landscapePosterUrl = "https://aiometadata.example/landscape/tt1.jpg",
        )

        assertEquals("https://aiometadata.example/landscape/tt1.jpg", artwork.imageUrl)
        assertEquals("https://image.tmdb.org/original-poster.jpg", artwork.fallbackImageUrl)
    }

    @Test
    fun `a title the addon has no landscape art for keeps today's backdrop card`() {
        val artwork = posterCardArtwork(
            isLandscapeMode = true,
            posterUrl = "https://poster-provider.example/tt1",
            posterFallbackUrl = null,
            backdropUrl = "https://image.tmdb.org/backdrop.jpg",
            landscapePosterUrl = "   ",
        )

        assertEquals("https://image.tmdb.org/backdrop.jpg", artwork.imageUrl)
    }

    @Test
    fun `a portrait card ignores landscape art entirely`() {
        val artwork = posterCardArtwork(
            isLandscapeMode = false,
            posterUrl = "https://poster-provider.example/tt1",
            posterFallbackUrl = "https://image.tmdb.org/original-poster.jpg",
            backdropUrl = "https://image.tmdb.org/backdrop.jpg",
            landscapePosterUrl = "https://aiometadata.example/landscape/tt1.jpg",
        )

        assertEquals("https://poster-provider.example/tt1", artwork.imageUrl)
    }

    @Test
    fun `composited landscape art suppresses the logo overlay`() {
        val overlay = landscapeCardTitleOverlay(
            isLandscapeMode = true,
            useTextTitle = false,
            hideLabels = false,
            title = "I Was a Stranger",
            logoUrl = "https://example.com/logo.png",
            artIncludesTitle = true,
        )

        assertNull(overlay.logoUrl)
        assertNull(overlay.text)
    }

    @Test
    fun `composited landscape art outranks the text title preference`() {
        // The title is already in the art; honouring the preference would print it twice.
        val overlay = landscapeCardTitleOverlay(
            isLandscapeMode = true,
            useTextTitle = true,
            hideLabels = false,
            title = "I Was a Stranger",
            logoUrl = null,
            artIncludesTitle = true,
        )

        assertNull(overlay.text)
        assertNull(overlay.logoUrl)
    }

    @Test
    fun `text title preference replaces landscape logo even when labels are hidden`() {
        val overlay = landscapeCardTitleOverlay(
            isLandscapeMode = true,
            useTextTitle = true,
            hideLabels = true,
            title = "I Was a Stranger",
            logoUrl = "https://example.com/logo.png",
        )

        assertEquals("I Was a Stranger", overlay.text)
        assertNull(overlay.logoUrl)
    }

    @Test
    fun `an unknown stored scale falls back to out of ten`() {
        assertEquals(PosterRatingBadgeScale.OutOfTen, PosterRatingBadgeScale.fromStoredName(null))
        assertEquals(PosterRatingBadgeScale.OutOfTen, PosterRatingBadgeScale.fromStoredName("Nonsense"))
        assertEquals(
            PosterRatingBadgeScale.OutOfHundred,
            PosterRatingBadgeScale.fromStoredName("OutOfHundred"),
        )
    }

    @Test
    fun `logo remains the default landscape overlay`() {
        val overlay = landscapeCardTitleOverlay(
            isLandscapeMode = true,
            useTextTitle = false,
            hideLabels = false,
            title = "I Was a Stranger",
            logoUrl = "https://example.com/logo.png",
        )

        assertEquals("https://example.com/logo.png", overlay.logoUrl)
        assertNull(overlay.text)
    }
}
