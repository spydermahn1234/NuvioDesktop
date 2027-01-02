package com.nuvio.app.features.music.fanart

import kotlin.test.*

class ArtistVerifiedIdentityStoreTest {
    private val channel="UC" + "a".repeat(22)
    private val other="UC" + "b".repeat(22)
    private val id="aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee"
    private val wrong="11111111-2222-3333-4444-555555555555"
    @Test fun onlyExactChannelPositiveIdentityPersistsAndExpires() {
        val now=100_000L
        val identity=ArtistIdentity(listOf("Exact Test Artist"),"1884687173","Q123",setOf(channel),id,"https://someartist.bandcamp.com/","123")
        assertFalse(ArtistVerifiedIdentityStore.remember("Exact Test Artist",other,identity,now))
        assertFalse(ArtistVerifiedIdentityStore.remember("Exact Test Artist",null,identity,now))
        assertFalse(ArtistVerifiedIdentityStore.remember("Exact Test Artist",channel,identity,now,rejected=true))
        assertTrue(ArtistVerifiedIdentityStore.remember("Exact Test Artist",channel,identity,now,id))
        val cached=ArtistVerifiedIdentityStore.read("Exact Test Artist",channel,now+1,id)!!
        assertEquals(id,cached.mbid);assertEquals("1884687173",cached.appleId)
        assertEquals("https://someartist.bandcamp.com/",cached.bandcampUrl)
        assertNull(ArtistVerifiedIdentityStore.read("Exact Test Artist",other,now+1))
        assertNull(ArtistVerifiedIdentityStore.read("Exact Test Artist",channel,now+1,wrong))
        assertNull(ArtistVerifiedIdentityStore.read("Exact Test Artist",channel,now+1,rejected=true))
        assertNull(ArtistVerifiedIdentityStore.read("Exact Test Artist",channel,now+ArtistVerifiedIdentityStore.TTL))
        assertNull(ArtistVerifiedIdentityStore.read("Different Artist",channel,now+1))
    }
    @Test fun noLibraryNameOnlyAssociationOrMalformedProviderLinksPersist() {
        val now=200_000L
        val name="Cache Proof Fixture"
        val noProof=ArtistIdentity(listOf(name),"12","Q123",emptySet(),id)
        assertFalse(ArtistVerifiedIdentityStore.remember(name,channel,noProof,now,id))
        val unsafe=ArtistIdentity(listOf(name),"not-id","bad",setOf(channel),id,"https://foo.bandcamp.com/album/something","0")
        assertTrue(ArtistVerifiedIdentityStore.remember(name,channel,unsafe,now))
        val stored=ArtistVerifiedIdentityStore.read(name,channel,now)!!
        assertNull(stored.appleId);assertNull(stored.wikidataId);assertNull(stored.bandcampUrl);assertNull(stored.deezerId)
    }
    @Test fun refreshStatusDoesNotConflateProviderBusyOrPartialWithNoNew() {
        assertTrue(ArtistRefreshResult(0,false,true).status().contains("Provider busy"))
        assertEquals("Some artwork sources unavailable",ArtistRefreshResult(0,false,false).status())
        assertEquals("No new accepted pictures",ArtistRefreshResult(0,true,false).status())
        assertTrue(ArtistRefreshResult(2,false,true).status().startsWith("Added 2 new"))
    }
}
