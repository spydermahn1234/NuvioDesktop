package com.nuvio.app.features.tonight

import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.home.fanart.FanartPicture
import kotlin.test.*

class ByteArtworkTest {
    private fun page(name: String, ref: String, type: String = "movie") =
        BytePage(ByteSection.discovery, name, type, ref, "A pick")
    private fun key(name: String, ref: String, type: String = "movie") =
        assertNotNull(ByteArtworkKey.from(page(name, ref, type)))
    private fun local(name: String, ref: String, type: String = "movie", backdrop: String? = "art") =
        TonightTitle(type, ref, name, if (type == "series") TonightKind.Show else TonightKind.Film, backdrop = backdrop)

    @Test fun newExternalTitleGetsVerifiedMetadataArtwork() {
        val wanted = key("Timecrimes", "tt0480669")
        assertNull(ByteArtworkRules.local(wanted, emptyList()))
        val meta = MetaDetails("tt0480669", "movie", "Timecrimes", background = "https://example.org/timecrimes")
        val verified = assertNotNull(ByteArtworkRules.metadata(wanted, meta))
        assertEquals("https://example.org/timecrimes", verified.url)
        assertEquals(verified, ByteArtworkRules.current(wanted, null, mapOf(wanted to verified)))
    }

    @Test fun oldOrWrongTitleCannotSupplyArtworkForPlanetEarth() {
        val wanted = key("Planet Earth", "tt0795176", "series")
        val previous = key("The Thin Blue Line", "tt0112194", "series")
        val oldPicture = FanartPicture("https://example.org/rowan")
        assertNull(ByteArtworkRules.current(wanted, null, mapOf(previous to oldPicture)))
        assertNull(ByteArtworkRules.local(wanted, listOf(local("The Thin Blue Line", "tt0112194", "series"))))
        // Even a provider/pool record carrying the requested id cannot stand in for a different title.
        assertNull(ByteArtworkRules.local(wanted, listOf(local("The Thin Blue Line", "tt0795176", "series"))))
        assertNull(ByteArtworkRules.metadata(wanted, MetaDetails("tt0795176", "series", "The Thin Blue Line", background = "rowan")))
        assertNull(ByteArtworkRules.metadata(wanted, MetaDetails("tt0112194", "series", "Planet Earth", background = "rowan")))
    }

    @Test fun matchingLibraryArtIsKeptButRefLessAndWrongTypeAreNeutral() {
        val wanted = key("The Martian", "tt3659388")
        val library = local("The Martian", "tt3659388", backdrop = "martian")
        assertEquals("martian", ByteArtworkRules.local(wanted, listOf(library))?.url)
        assertNull(ByteArtworkRules.local(wanted, listOf(library.copy(type = "series"))))
        assertNull(ByteArtworkRules.local(wanted, listOf(library, library.copy(backdrop = "ambiguous"))))
        assertNull(ByteArtworkKey.from(page("The Martian", "")))
        assertNull(ByteArtworkKey.from(page("The Martian", "tt3659388", "live")))
        assertNull(ByteArtworkRules.current(null, null, mapOf(wanted to FanartPicture("martian"))))
    }

    @Test fun canonicalAliasRequiresMatchingTitleTypeAndTrustedIdentity() {
        val wanted = key("Tickled", "tt5278506")
        val meta = MetaDetails("tmdb:373072", "movie", "Tickled", tmdbId = 373072, poster = "tickled")
        assertTrue(ByteArtworkRules.needsAlias(wanted, meta))
        assertNull(ByteArtworkRules.metadata(wanted, meta))
        assertNull(ByteArtworkRules.metadata(wanted, meta, "tmdb:111"))
        val shown = assertNotNull(ByteArtworkRules.metadata(wanted, meta, "tmdb:373072"))
        assertTrue(shown.blurred)
        assertEquals("tickled", shown.url)
        assertNull(ByteArtworkRules.metadata(wanted, meta.copy(name = "Another film"), "tmdb:373072"))
        assertNull(ByteArtworkRules.metadata(wanted, meta.copy(type = "series"), "tmdb:373072"))
        assertNull(ByteArtworkRules.metadata(wanted, meta.copy(imdbId = "tt0000001"), "tmdb:373072"))
        assertNull(ByteArtworkRules.metadata(wanted, meta.copy(imdbTmdbIdentityTrusted = false), "tmdb:373072"))
        assertNull(ByteArtworkRules.metadata(wanted, meta.copy(tmdbId = 111), "tmdb:373072"))
    }

    @Test fun delayedResponseForOldFocusCannotPopulateCurrentPicture() {
        val first = key("Timecrimes", "tt0480669")
        val second = key("Tickled", "tt5278506")
        val cache = mutableMapOf<ByteArtworkKey, FanartPicture?>()
        assertNull(ByteArtworkRules.current(second, null, cache))
        cache[first] = FanartPicture("timecrimes")
        assertNull(ByteArtworkRules.current(second, null, cache))
        cache[second] = null // cached miss
        assertNull(ByteArtworkRules.current(second, null, cache))
        cache[second] = FanartPicture("tickled")
        assertEquals("tickled", ByteArtworkRules.current(second, null, cache)?.url)
    }
}
