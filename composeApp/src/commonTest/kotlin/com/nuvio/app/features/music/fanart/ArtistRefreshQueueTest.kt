package com.nuvio.app.features.music.fanart

import kotlin.test.*

class ArtistRefreshQueueTest {
    private val now = 86_400_000L
    private fun target(name:String,profile:Int=1)=ArtistRefreshTarget(profile,name,null)
    private fun req(name:String,manual:Boolean,due:Long=now,profile:Int=1)=ArtistRefreshRequest(target(name,profile),emptyList(),emptyList(),manual,due)
    @Test fun backgroundOnlyAfterPersistentDueTimeAndManualCanRunImmediately() {
        val q=ArtistRefreshQueue()
        assertFalse(ArtistRefreshQueue.dueForBackground(now,null))
        assertFalse(ArtistRefreshQueue.dueForBackground(now,now-100))
        assertEquals(ArtistRefreshAdmission.CoolingDown,q.add(req("first",false),now,null,null))
        assertEquals(ArtistRefreshAdmission.CoolingDown,q.add(req("first",false),now,null,now))
        assertEquals(ArtistRefreshAdmission.Queued,q.add(req("first",true),now,null,now))
        assertTrue(q.take(now)!!.manual)
        q.done(target("first"))
        assertEquals(ArtistRefreshAdmission.CoolingDown,q.add(req("first",true),now+1000,now,now))
        assertFalse(ArtistRefreshQueue.dueForBackground(now,now+1000))
    }
    @Test fun queueIsBoundedAndSerialAndManualTakesPriority() {
        val q=ArtistRefreshQueue(2); val due=now-ArtistRefreshQueue.BACKGROUND_GAP
        assertEquals(ArtistRefreshAdmission.Queued,q.add(req("a",false),now,null,due))
        assertEquals(ArtistRefreshAdmission.Queued,q.add(req("b",false),now,null,due))
        assertEquals(ArtistRefreshAdmission.Busy,q.add(req("c",false),now,null,due))
        assertEquals(ArtistRefreshAdmission.Queued,q.add(req("manual",true),now,null,null))
        val first=q.take(now)!!; assertTrue(first.manual)
        assertNull(q.take(now)); assertEquals(ArtistRefreshAdmission.Already,q.add(req("manual",true),now,null,null))
        q.done(first.target); assertFalse(q.take(now)!!.manual)
        assertNull(q.take(now))
    }
    @Test fun manualUpgradesSameArtistAndBackgroundRequestsAreSpacedAcrossProfiles() {
        val q=ArtistRefreshQueue(); val due=now-ArtistRefreshQueue.BACKGROUND_GAP
        q.add(req("a",false,now+60_000),now,null,due)
        assertEquals(ArtistRefreshAdmission.Queued,q.add(req("a",true),now,null,due))
        assertTrue(q.take(now)!!.manual);q.done(target("a"))
        q.add(req("a",false,now,2),now,null,due)
        q.add(req("b",false),now,null,due)
        val first=q.take(now)!!;assertEquals(2,first.target.profile);q.done(first.target)
        assertNull(q.take(now+1))
        assertNotNull(q.take(now+ArtistRefreshQueue.BETWEEN_BACKGROUND))
        assertTrue(target("same",1).key!=target("same",2).key)
    }
}
