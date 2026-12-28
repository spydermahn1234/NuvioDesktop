// FORK (Spyder): fork:morning-after, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday.morning

import com.nuvio.app.features.iptv.IptvSettings
import com.nuvio.app.features.iptv.IptvSportFixtures
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** fork:morning-after - what is on the disk, whose it is, and what a restart, an old and a later version make of it. */
class MorningStoreTest {
    private val zone = Issue.zone
    private fun store(disk: PaperDisk, profile: Int = 1) = MorningStore(disk).also { it.open(profile) }
    private fun MorningStore.take(vararg s: com.nuvio.app.features.iptv.matchday.MatchdaySnap) = issues { all, reserved -> s.fold(all) { l, x -> MorningRules.take(l, x, zone, reserved) } }

    @Test
    fun `it is off until it is switched on`() = assertFalse(IptvSettings().morningAfter)

    @Test
    fun `finished twice and a restart is one issue, written once`() {
        val disk = PaperDisk()
        val a = store(disk)
        assertFalse(a.take(*Issue.snaps.dropLast(1).toTypedArray()))
        assertEquals(emptyList(), disk.writes)
        assertTrue(a.take(Issue.final))
        assertFalse(a.take(Issue.final)); assertFalse(a.take(Issue.final.copy(seenAt = Issue.final.seenAt!! + 20_000L)))
        assertEquals(1, disk.writes.size)
        val b = store(disk)
        b.take(Issue.final)
        assertEquals(1, b.state.value.issues.size)
        assertEquals(1, disk.writes.size)
        assertEquals(a.state.value.issues.map { it.copy(revision = 0) }, b.state.value.issues.map { it.copy(revision = 0) })
    }

    @Test
    fun `everything of an issue survives the disk, and so does a correction`() {
        val disk = PaperDisk()
        val a = store(disk)
        a.issues { _, _ -> Issue.issues }
        assertEquals(Issue.issues, store(disk).state.value.issues)
        a.take(Issue.corrected)
        val b = store(disk)
        assertEquals(1, b.state.value.issues.last().homeScore)
        assertFalse(b.take(Issue.final), "late, after a restart")
    }

    @Test
    fun `what one profile opened is not open for another, and a removed one leaves nothing`() {
        val disk = PaperDisk()
        val a = store(disk, 1)
        a.issues { _, _ -> Issue.issues }
        val key = Issue.issue.key
        a.reveal(key, watched = false, now = 5L); a.page(key, "numbers"); a.note(1, "p", "words")
        assertEquals("numbers", store(disk, 1).state.value.reader.access[key]?.page)
        a.close()
        assertFalse(a.state.value.reader.open(key))
        a.open(2)
        assertEquals(MorningReader(), a.state.value.reader)
        assertEquals(4, a.state.value.issues.size)
        // An answer for the profile that was left does not land here.
        a.note(1, "q", "late"); a.page(key, "verdict")
        assertEquals(MorningReader(), a.state.value.reader)
        a.open(1)
        assertTrue(a.state.value.reader.open(key))
        a.hide(key, 9L)
        assertFalse(store(disk, 1).state.value.reader.open(key))
        assertTrue(key in store(disk, 1).state.value.reader.access)
        a.forget(1)
        assertEquals(MorningReader(), store(disk, 1).state.value.reader)
    }

    @Test
    fun `a page is remembered only of an issue that is open`() {
        val a = store(PaperDisk())
        a.page(Issue.issue.key, "verdict"); a.hide(Issue.issue.key, 1L)
        assertEquals(MorningReader(), a.state.value.reader)
    }

    @Test
    fun `a record of a later version, a broken one and one with fewer fields`() {
        val json = Json { encodeDefaults = true }
        val old = json.encodeToJsonElement(MorningIssue.serializer(), Issue.issues[0]).jsonObject
        // As a first version would have written it: only what has no default.
        val bare = JsonObject(old.filterKeys { it in setOf("feed", "id", "season", "number", "start", "home", "away", "phase", "revision", "homeScore", "awayScore", "competition") })
        val later = JsonObject(old + ("schema" to JsonPrimitive(99)) + ("id" to JsonPrimitive("later")) + ("number" to JsonPrimitive(7)))
        val broken = JsonObject(mapOf("id" to JsonPrimitive("half")))
        val disk = PaperDisk(hashMapOf("-1 issues" to JsonArray(listOf(bare, later, broken)).toString()))
        val a = store(disk)
        assertEquals(listOf("demo-07"), a.state.value.issues.map { it.id })
        a.take(Issue.final)
        assertEquals(8, a.state.value.issues.last().number, "seven belongs to the one that cannot be read")
        assertTrue("\"later\"" in disk.pages["-1 issues"]!! && "\"half\"" in disk.pages["-1 issues"]!!)
        val gone = PaperDisk(hashMapOf("-1 issues" to "{oops", "1 reader" to "{oops"))
        assertEquals(emptyList(), store(gone).state.value.issues)
        assertEquals("{oops", gone.pages["-1 issues_unreadable"])
    }

    @Test
    fun `it looks at what others have, and at one of them at a time`() {
        val m = Issue.final.match
        fun loaded(failed: Boolean, at: Long) = mapOf("k" to IptvSportFixtures.Loaded(listOf(m, m.copy(id = "x", home = m.away)), at, past = false, failed = failed))
        val t = Issue.final.seenAt!!
        assertEquals(listOf(t), MorningLinks.known(emptyList(), emptyMap(), loaded(false, t), t).map { it.seenAt })
        assertEquals(emptyList(), MorningLinks.known(emptyList(), emptyMap(), loaded(true, t), t))
        assertEquals(1, MorningLinks.known(listOf(m), mapOf(m.id to t), loaded(false, t), t).size)
        assertEquals(emptyList(), MorningLinks.known(listOf(Issue.snaps[0].match), mapOf(m.id to t), emptyMap(), t))
    }
}
