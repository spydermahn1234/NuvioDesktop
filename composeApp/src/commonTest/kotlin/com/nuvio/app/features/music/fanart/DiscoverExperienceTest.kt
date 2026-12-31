package com.nuvio.app.features.music.fanart
import com.nuvio.app.features.music.*
import com.nuvio.app.features.music.library.*
import kotlin.test.*
import kotlinx.serialization.json.Json

class DiscoverExperienceTest {
    private val aid = "11111111-1111-1111-1111-111111111111"
    private val bid = "22222222-2222-2222-2222-222222222222"
    private val cid = "33333333-3333-3333-3333-333333333333"
    private val artist = MusicArtistRef("Example","UCexample")
    private fun track(id:String,title:String,album:String?,available:Boolean=true)=MusicTrack(id,title,listOf(artist),200,1,available,albumBrowseId=album)
    private fun record(id:String,title:String,kind:String?="Album",who:MusicArtistRef=artist)=MusicAlbumSummary(id,title,listOf(who),"2020",kind,null)

    @Test fun originalRemainsDefaultAndAllModesDistinct() {
        assertEquals(DiscoverExperience.Meet, DiscoverExperience.from(""))
        assertEquals(4, DiscoverExperience.entries.size)
        assertEquals(DiscoverExperience.Crate, DiscoverExperience.from("Crate"))
    }
    @Test fun auditionsPreferThreeDistinctTracksAndAlbums() {
        val songs=listOf(track("1","Song A","a"),track("2","Song A (Live)","a"),track("3","Song B","a"),
            track("4","Song C","b"),track("5","Song D","c"),track("6","Broken","d",false))
        val album=MusicAlbum("x","Mix",listOf(artist),null,"Mix",null,songs,null)
        assertEquals(listOf(0,3,4),DiscoverExperienceRules.auditions(album).map { it.index })
        assertEquals(listOf("The signature","Another side","Wildcard"),DiscoverExperienceRules.auditions(album).map{it.label})
        assertTrue(DiscoverExperienceRules.auditions(null).isEmpty())
    }
    @Test fun shortAuditionDoesNotInventTracks() {
        val album=MusicAlbum("x","Mix",listOf(artist),null,"Mix",null,listOf(track("0","One",null,false),track("1","One",null)),null)
        assertEquals(listOf(1),DiscoverExperienceRules.auditions(album).map { it.index })
    }
    @Test fun crateFiltersNonAlbumAndWrongArtistAndMovesUnheardFirst() {
        val albums=listOf(record("MPREb_1","Heard"),record("MPREb_2","New"),record("MPREb_3","Single","Single"),
            record("MPREb_4","Other",who=MusicArtistRef("Wrong","UCwrong")),record("MPREb_5","New"),record("bad","Missing id"))
        val page=MusicArtist("UCexample","Example",null,albums)
        assertEquals(listOf("MPREb_2","MPREb_1"),DiscoverExperienceRules.crate(page,setOf("MPREb_1")).map { it.browseId })
    }
    @Test fun curatorConnectionIsNotAFakeSimilarityOrCycle() {
        val body="""{"id":"$aid","relations":[{"type":"member of band","artist":{"id":"$bid","name":"Band"}},{"type":"collaboration","artist":{"id":"$cid","name":"Project"}},{"type":"married","artist":{"id":"44444444-4444-4444-4444-444444444444","name":"Private"}},{"type":"collaboration","artist":{"id":"$aid","name":"Self"}}]}"""
        val links=parseDiscoverConnections(body,aid)!!
        assertEquals(listOf("Band","Project"),links.map{it.artist})
        assertEquals("Band membership",links.first().evidence)
        assertNull(parseDiscoverConnections(body,bid))
        assertEquals(listOf("Project"),DiscoverExperienceRules.links(links,setOf("band"),emptySet()).map{it.artist})
        assertEquals(emptyList(),DiscoverExperienceRules.links(links,setOf("band"),setOf("project")))
    }
    @Test fun creditEvidenceNamesActualRoleAndAlbum() {
        val credit=AlbumCredits(10,null,"Example","Album",listOf(
            Credit("Example",aid,CreditKind.Player,null,1),Credit("Producer",bid,CreditKind.Producer,null,0),
            Credit("Engineer",cid,CreditKind.Engineer,null,1)),true)
        assertEquals(listOf("Producer on Album"),discoverCreditConnections(credit,"Example").map{it.evidence})
        assertTrue(discoverCreditConnections(credit,"Other").isEmpty())
    }
    @Test fun malformedMusicBrainzResponsesAreUnknownNotFabricated() {
        assertNull(parseDiscoverConnections("bad",aid))
        assertNull(parseDiscoverConnections("""{"id":"$aid"}""",aid))
        assertEquals(emptyList(),parseDiscoverConnections("""{"id":"$aid","relations":[]}""",aid))
    }
    @Test fun ambiguousNamesDoNotBecomeVerifiedConnections() {
        val a = MbArtistHit(aid, "Example", null, 100, null, null, null)
        val b = MbArtistHit(bid, "Example", null, 98, null, null, null)
        assertNull(discoverArtistIdentity("Example", listOf(a, b)))
        assertEquals(aid, discoverArtistIdentity("Example", listOf(a)))
        assertNull(discoverArtistIdentity("Example", listOf(a.copy(score = 40))))
    }

    @Test fun savedRecordsRoundTripLocally() {
        val original = DiscoverSavedRecord("MPREb_1", "Record", "Artist", "UCartist", "2020", null)
        assertEquals(original, Json.decodeFromString<DiscoverSavedRecord>(Json.encodeToString(original)))
    }

    @Test fun slotNavigationWrapsSafely() {
        assertEquals(2,DiscoverExperienceRules.step(0,-1,3))
        assertEquals(0,DiscoverExperienceRules.step(2,1,3))
        assertEquals(0,DiscoverExperienceRules.step(0,1,0))
    }
}
