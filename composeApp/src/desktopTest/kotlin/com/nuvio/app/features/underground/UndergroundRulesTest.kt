// FORK (Spyder): The Underground, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.underground

import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal fun fixture(name: String): JsonObject =
    Json.parseToJsonElement(checkNotNull(UndergroundRulesTest::class.java.getResource("/underground/$name.json")).readText()).jsonObject

internal fun film(id: String, popularity: Double?, name: String = id, tags: Set<String> = emptySet(), year: String? = "2010", rating: Double? = null, votes: Int? = popularity?.toInt(), language: String? = "en", had: Boolean = false, countries: Set<String> = emptySet()) =
    UgCandidate(UgRef(UgKind.Film, id, name, year, genres = tags.toList()), popularity, rating, votes, language, countries, tags, had = had)

/** fork:underground - the ranking, the journeys and what is kept of them, with the handoff's own examples. */
class UndergroundRulesTest {
    private val rows = fixture("ranking").getValue("rows").jsonArray.map { it.jsonObject }.map { film(it.getValue("id").jsonPrimitive.content, it.getValue("popularity").jsonPrimitive.doubleOrNull) }
    private val pool = UgRanker.pool("test", "films by votes on TMDB", rows, 0)
    private fun first(pool: UgPool, s: UgSettings, without: Set<String> = emptySet()) = UgRanker.rank(pool, s, without = without).picks.firstOrNull()?.of?.ref?.id
    private fun key(id: String) = "Film|$id"

    @Test
    fun theHandoffsCases() {
        assertEquals(21, pool.cohort?.size)
        assertEquals(65.0, pool.cohort?.depths?.get(key("f13")))
        for (case in fixture("ranking").getValue("cases").jsonArray.map { it.jsonObject }) {
            val target = case.getValue("target").jsonPrimitive.int
            val without = case.getValue("exclude").jsonArray.map { key(it.jsonPrimitive.content) }.toSet()
            assertEquals(case.getValue("expectedFirst").jsonPrimitive.content, first(pool, UgSettings(depth = target), without), "at $target without $without")
        }
        val r = UgRanker.rank(pool, UgSettings())
        assertEquals(listOf("unknown1", "unknown2"), r.unranked.map { it.of.ref.id }, "what is not known is apart, and never the deepest")
        assertTrue(r.picks.size >= 6 && r.widened && r.band == 20)
    }

    @Test
    fun theOrderOfTheInputChangesNothing() {
        val want = UgRanker.rank(pool, UgSettings()).all.map { it.of.ref.id }
        repeat(20) { n -> assertEquals(want, UgRanker.rank(UgRanker.pool("test", "films", rows.shuffled(Random(n)), 0), UgSettings()).all.map { it.of.ref.id }) }
    }

    @Test
    fun equalCountsShareTheMiddle() {
        val all = (0 until 25).map { film("t%02d".format(it), if (it in 10..14) 500.0 else 1000.0 - it) }
        val depths = assertNotNull(UgRanker.depths(all))
        val same = (10..14).map { depths[key("t$it")] }
        assertEquals(1, same.distinct().size)
        // They are the last five of 25 here: places 20 to 24, and the middle of those is 22.
        assertEquals(100.0 * 22 / 24, same.first())
    }

    @Test
    fun tooLittleToMeasureWith() {
        assertNull(UgRanker.depths(rows.take(19)), "19 are too few")
        assertNotNull(UgRanker.depths(rows.take(20)))
        assertNull(UgRanker.depths((0 until 40).map { film("s$it", (it % 4 + 1).toDouble()) }), "four different counts are too few")
        val small = UgRanker.pool("small", "films", rows.take(19), 0)
        assertEquals(UgMode.Related, UgRanker.rank(small, UgSettings()).mode)
        // With something opened lately to compare with, it is told by that, and never as a depth of the world.
        val tagged = UgRanker.pool("small", "films", listOf(film("a", null, tags = setOf("Drama")), film("b", null, tags = setOf("Horror")), film("c", null)), 0)
        val r = UgRanker.rank(tagged, UgSettings(depth = 100), lately = listOf(setOf("Drama")))
        assertEquals(UgMode.Personal, r.mode)
        assertEquals(listOf("b", "a"), r.picks.map { it.of.ref.id })
        assertEquals(listOf("c"), r.unranked.map { it.of.ref.id })
        assertEquals(listOf("New to you", "100% wanted"), UgWords.over(UgType.Films, 100, r, null))
    }

    @Test
    fun withoutAnythingToTellTheSourcesOrderStays() {
        val r = UgRanker.rank(UgRanker.pool("x", "films", listOf("z", "m", "a").map { film(it, null) }, 0), UgSettings())
        assertEquals(listOf("z", "m", "a"), r.picks.map { it.of.ref.id })
        assertEquals(listOf("Related picks", "depth data unavailable"), UgWords.over(UgType.Films, 65, r, null))
    }

    @Test
    fun countsThatAreNone() {
        for (bad in listOf(null, 0.0, -4.0, Double.NaN, Double.POSITIVE_INFINITY)) assertNull(UgRanker.known(bad), "$bad")
        assertEquals(0.0, UgRanker.known(0.0, zeroCounts = true))
    }

    @Test
    fun theSameFromTwoListsIsOne() {
        val a = film("x", 10.0).copy(near = mapOf("s" to 0.5))
        val b = film("x", null, tags = setOf("Drama")).copy(near = mapOf("s" to 0.9))
        val one = UgRanker.once(listOf(a, b)).single()
        assertEquals(10.0, one.popularity)
        assertEquals(0.9, one.near["s"])
        assertEquals(setOf("Drama"), one.tags)
        assertEquals(2, UgRanker.once(listOf(a, a.copy(ref = a.ref.copy(kind = UgKind.Series)))).size, "a film and a series with one number are two")
    }

    @Test
    fun limitsAreKeptToTheLetter() {
        fun ok(c: UgCandidate, s: UgSettings, out: Set<String> = emptySet()) = UgRanker.passes(c, s, out, emptySet())
        val open = UgSettings()
        assertTrue(ok(film("a", 1.0), open))
        assertFalse(ok(film("a", 1.0), open.copy(minRating = 7)), "no score is not a score of 7")
        assertTrue(ok(film("a", 1.0, rating = 7.0), open.copy(minRating = 7)))
        assertFalse(ok(film("a", 1.0, votes = null), open.copy(minVotes = 10)))
        assertFalse(ok(film("a", 1.0, year = null), open.copy(decade = 2010)))
        assertFalse(ok(film("a", 1.0, language = null), open.copy(language = "fr")))
        assertFalse(ok(film("a", 1.0), open.copy(country = "GB")))
        assertTrue(ok(film("a", 1.0, countries = setOf("GB")), open.copy(country = "GB")))
        assertFalse(ok(film("a", 1.0, had = true), open))
        assertTrue(ok(film("a", 1.0, had = true), open.copy(excludeWatched = false)))
        assertFalse(ok(film("a", 1.0), open, setOf(key("a"))))
        // A limit takes away and moves nobody.
        val some = UgRanker.rank(pool, UgSettings(minVotes = 500, depth = 100))
        assertEquals("f11", some.picks.first().of.ref.id)
        assertEquals(55.0, some.picks.first().depth)
        assertTrue(UgRanker.rank(pool, UgSettings(minRating = 9)).all.isEmpty(), "nothing is loosened by itself")
    }

    @Test
    fun deeperIsDeeper() {
        val r = UgRanker.rank(pool, UgSettings(depth = 75), below = 65.0, without = setOf(key("f13")))
        assertEquals("f15", r.picks.first().of.ref.id)
        assertTrue(r.picks.all { it.depth!! > 65.0 })
        assertTrue(UgRanker.rank(pool, UgSettings(depth = 100), below = 100.0).picks.isEmpty(), "under the deepest there is nothing")
    }

    @Test
    fun aLowLikenessWantsOtherThings() {
        val seed = UgRef(UgKind.Film, "seed", "Seed", genres = listOf("Drama"))
        val two = listOf(film("near", null, tags = setOf("Drama")), film("other", null, tags = setOf("Horror")))
        fun first(similarity: Int) = UgRanker.rank(UgRanker.pool("k", "films", two, 0, seed), UgSettings(similarity = similarity)).picks.first().of.ref.id
        assertEquals("near", first(100))
        assertEquals("other", first(0))
    }

    @Test
    fun aThousandAreRankedWhileNobodyNotices() {
        val random = Random(4)
        val genres = listOf("Drama", "Comedy", "Horror", "Crime", "Mystery", "War", "Music", "Family")
        val big = UgRanker.pool("big", "films", (0 until 1000).map { film("b$it", random.nextInt(1, 90_000).toDouble(), tags = genres.shuffled(random).take(3).toSet(), rating = 6.0) }, 0)
        val lately = (0 until 10).map { genres.shuffled(random).take(3).toSet() }
        fun once(n: Int): Long { val at = System.nanoTime(); UgRanker.rank(big, UgSettings(depth = n % 101), lately); return System.nanoTime() - at }
        repeat(200) { once(it) }
        val ms = (0 until 200).map { once(it) / 1e6 }.sorted()
        println("underground ranking of 1000: median %.2f ms, p95 %.2f ms".format(ms[100], ms[190]))
        assertTrue(ms[190] < 100, "p95 ${ms[190]} ms")
    }

    // ---- Journeys. ----

    private fun trip(): UgJourney {
        val json = fixture("journey")
        val nodes = json.getValue("nodes").jsonArray.map { it.jsonObject }
        fun of(o: JsonObject, at: Int) = UgNode(o.getValue("id").jsonPrimitive.content, ref = UgRef(UgKind.Artist, "deezer:$at", o.getValue("name").jsonPrimitive.content), target = o.getValue("target").jsonPrimitive.int, atMs = at.toLong())
        var j = UgJourneys.start("j", json.getValue("title").jsonPrimitive.content, UgType.Music, of(nodes[0], 0))
        for ((i, o) in nodes.withIndex().drop(1)) j = assertNotNull(UgJourneys.follow(j, o.getValue("parent").jsonPrimitive.content, of(o, i)))
        return j.copy(active = json.getValue("active").jsonPrimitive.content)
    }

    @Test
    fun theHandoffsJourney() {
        val j = trip()
        fun ids(name: String) = fixture("journey").getValue(name).jsonArray.map { it.jsonPrimitive.content }
        assertTrue(UgJourneys.sound(j))
        assertEquals(ids("expectedPath"), j.path().map { it.id })
        assertEquals(ids("expectedAlternate"), j.path("d").map { it.id })
        assertEquals(listOf("d"), j.beside("c").map { it.id })
    }

    @Test
    fun noCirclesAndNoDoubles() {
        val j = trip()
        val again = j.node("c")!!.ref
        val same = assertNotNull(UgJourneys.follow(j.copy(active = "d"), "b", UgNode("new", ref = again, target = 75)))
        assertEquals("c", same.active, "somewhere that was gone to is gone to again")
        assertEquals(j.nodes.size, same.nodes.size)
        assertNull(UgJourneys.follow(j, "c", UgNode("new", ref = j.node("a")!!.ref, target = 85)), "round in a circle")
        fun bad(why: String, change: (List<UgNode>) -> List<UgNode>) = assertFalse(UgJourneys.sound(j.copy(nodes = change(j.nodes))), why)
        bad("an orphan") { all -> all.map { if (it.id == "b") it.copy(children = listOf("c")) else it } }
        bad("no parent") { all -> all.map { if (it.id == "c") it.copy(parent = "zz") else it } }
        bad("a circle") { all -> all.map { if (it.id == "a") it.copy(parent = "c") else if (it.id == "c") it.copy(children = listOf("a")) else it } }
        bad("two roots") { it + UgNode("e", ref = UgRef(UgKind.Artist, "9", "E"), target = 5) }
        bad("a wrong depth") { all -> all.map { if (it.id == "c") it.copy(depth = Double.NaN) else it } }
        assertFalse(UgJourneys.sound(j.copy(active = "zz")))
    }

    @Test
    fun oldOnesGoWholeAndSavedOnesStay() {
        val many = (0 until 60).map { n -> trip().copy(id = "j$n", atMs = n.toLong(), saved = n < 3) }
        val kept = UgJourneys.kept(many, open = "j5")
        assertTrue(kept.count { !it.saved } * 4 <= UgJourneys.KEPT)
        assertTrue(kept.map { it.id }.containsAll(listOf("j0", "j1", "j2", "j5", "j59")))
        assertTrue(kept.all { it.nodes.size == 4 && UgJourneys.sound(it) })
    }

    // ---- What is kept. ----

    @Test
    fun recordsComeBackAndABrokenOneIsLeftOut() {
        val disk = ConcurrentHashMap<String, String>()
        fun open(profile: Int = 1) = UndergroundStore(profile, { disk["$profile/$it"] }, { k, v -> disk["$profile/$k"] = v })
        open().apply {
            desk = UgDesk(UgSettings(depth = 80), UgType.Music, journey = "j")
            journeys = listOf(trip().copy(saved = true), trip().copy(id = "k"))
            picks = listOf(UgSaved(rows[0].ref, 5))
        }
        open().let { again ->
            assertEquals(80, again.desk.settings.depth)
            assertEquals(listOf("a", "b", "c"), again.journeys.first().path().map { it.id })
            assertEquals(listOf("d"), again.journeys.first().beside("c").map { it.id }, "the other way is still there after a start")
        }
        assertEquals(UgDesk(), open(2).desk, "another profile sees nothing of it")
        assertTrue(open(2).journeys.isEmpty())
        disk["1/journeys"] = disk.getValue("1/journeys").replaceFirst("\"target\":65", "\"target\":\"x\"")
        assertEquals(listOf("k"), open().journeys.map { it.id }, "one that cannot be read takes no other with it")
        disk["1/picks"] = "{\"version\":1,\"value\":[{\"ref\"" // The power went while it was written.
        assertTrue(open().picks.isEmpty())
        assertEquals(80, open().desk.settings.depth)
        disk["1/desk"] = "{\"version\":99,\"value\":{}}"
        assertEquals(UgSettings(), open().desk.settings)
    }

    // ---- Words. ----

    @Test
    fun namesOfTheDepths() {
        assertEquals(listOf("Mainstream", "Familiar", "Overlooked", "Cult favourites", "Hidden gems", "Underground", "Rare finds", "Deepest available"), listOf(14, 15, 44, 45, 65, 94, 99, 100).map(UgWords::bucket))
        assertEquals(0, UgWords.bucketIndex(0))
        assertEquals(7, UgWords.bucketIndex(100))
        assertEquals(65, UgSettings().depth)
        assertEquals(100, UgControls.stepped(UgControl.Depth, UgSettings(depth = 98), 1).depth)
        assertEquals(0, UgControls.stepped(UgControl.Depth, UgSettings(depth = 3), -1).depth)
    }

    @Test
    fun aReasonIsNeverMoreThanWhatIsKnown() {
        val lost = UgRef(UgKind.Series, "1", "Lost", genres = listOf("Mystery", "Drama"))
        assertEquals("It shares mystery with Lost.", UgWords.reason(film("a", 1.0, tags = setOf("Mystery", "Horror")), lost, null, null))
        assertEquals("TMDB recommends it beside Lost.", UgWords.reason(film("a", 1.0).copy(near = mapOf(lost.key to 0.4)), lost, null, null))
        val plain = UgWords.reason(film("f13", 400.0), null, 65.0, pool.cohort)
        assertEquals("65 in 100 of these 21 films have more votes on TMDB.", plain)
        assertFalse(listOf(plain).any { "you liked" in it.lowercase() })
        assertEquals("Its score rests on 12 votes", UgWords.caveat(film("a", 12.0, rating = 9.0), 90, UgControls::language))
        assertEquals("In Korean", UgWords.caveat(film("a", 900.0, rating = 7.0, language = "ko"), 90, UgControls::language))
        assertNull(UgWords.caveat(film("a", 900.0, rating = 7.0), 90, UgControls::language))
    }

    // ---- A film without its name, and an issue. ----

    @Test
    fun aSurpriseNeedsEverythingKnownAndStartsOnce() {
        val ref = rows[0].ref.copy(name = "Glass Street")
        val good = UgBlindFacts(89, "15", "Contains strong threat", started = false, playable = true)
        assertTrue(UgBlindRules.fits(ref, good))
        for (bad in listOf(good.copy(minutes = null), good.copy(certificate = null), good.copy(warnings = null), good.copy(started = true), good.copy(playable = false))) assertFalse(UgBlindRules.fits(ref, bad))
        assertFalse(UgBlindRules.fits(ref.copy(kind = UgKind.Series), good))
        assertTrue(UgBlindRules.names(ref, "Glass street contains threat"))
        val a = UgAttempt(ref, good)
        assertFalse(a.claim(ref), "not before its name was shown")
        a.reveal()
        assertFalse(a.claim(rows[1].ref), "never another film")
        assertTrue(a.claim(ref))
        assertFalse(a.claim(ref), "once")
        val b = UgAttempt(ref, good).apply { reveal(); revoke() }
        assertFalse(b.claim(ref))
        assertFalse(b.started)
    }

    @Test
    fun whatTheReaderTakes() {
        class Reader(override val minimum: Int, override val asksItself: Boolean = true, val artists: Boolean = true) : UgReader {
            override val maximum = 8
            override fun takes(kind: UgKind) = artists || kind != UgKind.Artist
            override fun open(draft: UgDraft) = true
        }
        val three = UgDraft("d", "Trip-hop after dark", trip().path().map { UgStop(it.ref) })
        assertEquals("The Curator is needed to publish this issue", UgIssueRules.problem(three, null))
        assertNull(UgIssueRules.problem(three, Reader(3)))
        assertEquals("The Curator needs 4 picks. Add 1 more", UgIssueRules.problem(three, Reader(4)))
        assertEquals("Choose a record for Portishead", UgIssueRules.problem(three, Reader(3, artists = false)))
        assertEquals(listOf("Bowery Electric", "Portishead", "Seefeel"), UgIssueRules.move(three.stops, 0, 1).map { it.ref.name })
        assertEquals(three.stops, UgIssueRules.move(three.stops, 0, -1))
    }
}
