// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:fanart-look - Live TV's groups, names, guide slots, typed numbers and which picture a programme gets. */
class FanartTvRulesTest {
    private val minute = 60_000L
    /** 19:42 on some day, in units where the half hours are whole. */
    private val now = 1_000_000L * 30 * minute + 12 * minute
    private val base = now - 12 * minute

    private fun entry(title: String, from: Int, to: Int, kind: String? = null, episode: String? = null, year: Int? = null) =
        IptvEpgEntry(title, base + from * minute, base + to * minute, kind = kind, episode = episode, year = year)

    private fun channel(num: Int, name: String, category: String = "e") =
        IptvMergedChannel(listOf(IptvChannel(uid = num, key = "k$num", num = num, name = name, categoryId = category)))

    @Test
    fun namesLoseTheirTags() {
        assertEquals("Sky Atlantic", FanartTvRules.cleanName("UK: Sky Atlantic ᴴᴰ [H265]"))
        assertEquals("BBC One", FanartTvRules.cleanName("UK | BBC One FHD"))
        assertEquals("ESPN (2)", FanartTvRules.cleanName("US: ESPN (2) HD"))
        assertEquals("AMC", FanartTvRules.cleanName("AMC [Option 2]"))
        assertEquals("Sky Sports Main Event 4K", FanartTvRules.cleanName("Sky Sports Main Event UHD"))
        assertEquals("Film4 +1", FanartTvRules.cleanName("Film4 +1"))
        assertEquals("HD", FanartTvRules.cleanName("HD"))
        assertEquals("Channel 7", FanartTvRules.cleanName("", 7))
        assertEquals("UK SKY Sports", FanartTvRules.cleanGroup("UK | SKY SPORTS ᴴᴰ"))
    }

    @Test
    fun groupsComeBestFirstAndNoneIsEmpty() {
        val all = listOf(channel(1, "Drama"), channel(2, "Sport One", "s"), channel(3, "##### UK #####"), channel(4, "Film", "f"))
        val groups = FanartTvRules.groups(
            all, lineup = listOf(all[3], all[0]), favourites = listOf("p:k2", "other:k1", "p:gone"), recents = emptyList(), playlistId = "p",
            categories = listOf(IptvCategory("e", "UK | GENERAL"), IptvCategory("s", "UK | SPORTS"), IptvCategory("f", "UK | MOVIES")),
        ) { it.primary.num != 4 }
        assertEquals(listOf("Favourites", "Your 40", "Sport", "Entertainment", "All channels", "UK General", "UK Sports"), groups.map { it.name })
        assertEquals(listOf(2), groups[0].channels.map { it.primary.num })
        // The heading row and the channel left out are not in All.
        assertEquals(listOf(1, 2), groups.first { it.id == FanartTvRules.ALL }.channels.map { it.primary.num })
        assertEquals("1 channel: Sport One", FanartTvRules.groupNote(groups[0]))
    }

    @Test
    fun aTypedNumberFindsItsChannel() {
        val all = listOf(channel(101, "A"), channel(102, "B"), channel(2, "C"), channel(501, "D"))
        val lineup = FanartTvGroup(FanartTvRules.LINEUP, "Your 40", listOf(all[3], all[1]))
        // In Your 40 the number is the place in it.
        assertEquals("k102" to true, FanartTvRules.typed("2", lineup, all)?.let { it.first.primary.key to it.second })
        assertEquals("k101" to false, FanartTvRules.typed("101", lineup, all)?.let { it.first.primary.key to it.second })
        val whole = FanartTvGroup(FanartTvRules.ALL, "All channels", all)
        assertEquals("k501", FanartTvRules.typed("5", whole, all)?.first?.primary?.key)
        assertNull(FanartTvRules.typed("9", whole, all))
    }

    @Test
    fun searchPutsNamesBeforeProgrammes() {
        val all = listOf(channel(1, "Drama"), channel(2, "UK: Film Four"), channel(3, "The Film Channel"), channel(4, "News"))
        val found = FanartTvRules.search("film", all) { if (it.primary.num == 1) "A Film About Boats" else null }
        assertEquals(listOf(2, 3, 1), found.map { it.primary.num })
    }

    @Test
    fun slotsHaveNoHoles() {
        val slots = FanartTvRules.slots(listOf(entry("Over", -60, 0), entry("On", -20, 30), entry("Later", 60, 90)), now)
        assertEquals(listOf("On", null, "Later", null), slots.map { it.entry?.title })
        slots.zipWithNext().forEach { (a, b) -> assertEquals(a.endMs, b.startMs) }
        assertEquals(0, FanartTvRules.slotAt(slots, now))
        assertEquals(2, FanartTvRules.slotAt(slots, base + 70 * minute))
        val none = FanartTvRules.slots(emptyList(), now)
        assertEquals(1, none.size)
        assertTrue(none[0].holds(now))
    }

    @Test
    fun theWindowMovesOnlyWhenItMust() {
        val slots = FanartTvRules.slots(listOf(entry("On", -20, 30), entry("Next", 30, 100), entry("Long", 100, 200), entry("Night", 200, 260)), now)
        assertEquals(base, FanartTvRules.windowStart(slots[0], now))
        assertEquals(base, FanartTvRules.windowStart(slots[1], now))
        assertEquals(base + 90 * minute, FanartTvRules.windowStart(slots[2], now))
        // Going down to a channel in the middle of something long keeps the time looked at.
        assertEquals(base + 150 * minute, FanartTvRules.windowStart(slots[2], now, base + 160 * minute))
        val none = FanartTvRules.slots(emptyList(), now)
        assertEquals(base, FanartTvRules.windowStart(none[0], now))
        assertEquals(base + 120 * minute, FanartTvRules.windowStart(none[0], now, base + 120 * minute))
    }

    @Test
    fun theRowsAlwaysMeet() {
        for (p in listOf(0f, 0.3f, 4f, 6.7f, 9f)) for (i in 0 until 9) {
            assertEquals(FanartTvRules.rowTop(i + 1, p), FanartTvRules.rowTop(i, p) + FanartTvRules.rowHeight(i, p), 0.01f, "row $i at $p")
        }
        // The last row in focus is on the screen whole.
        val bottom = FanartTvRules.rowTop(9, 9f) + FanartTvRules.TALL - FanartTvRules.scroll(9f, 10)
        assertTrue(bottom + FanartTvRules.ROWS_TOP <= 1080f, "$bottom")
        assertEquals(0f, FanartTvRules.scroll(3f, 3))
    }

    @Test
    fun filmsAndSeriesAreLookedUpAndTheRestAreNot() {
        fun looks(e: IptvEpgEntry, name: String = "One", category: String = "UK | GENERAL") = FanartTvRules.looks(e, IptvChannelNow(channel(1, name), emptyList(), category))
        assertEquals(listOf(FanartTvRules.Look("Heat", film = true, year = 1995)), looks(entry("Heat (1995)", 0, 170, IptvProgrammeKind.FILM)))
        assertEquals(listOf("Slow Trains: Norway" to false, "Slow Trains" to false), looks(entry("Slow Trains: Norway", 0, 60, episode = "S1 E2")).map { it.title to it.film })
        // Feature length and nothing said: a series first, then a film.
        assertEquals(listOf(false, true), looks(entry("Dust Road", 0, 100)).map { it.film })
        assertTrue(looks(entry("Evening News", 0, 30, IptvProgrammeKind.NEWS)).isEmpty())
        assertTrue(looks(entry("Wensum v Yare", 0, 120, IptvProgrammeKind.SPORT)).isEmpty())
        assertTrue(looks(entry("Match Night", 0, 60), "Sky Sports Main Event", "UK | SPORTS").isEmpty())
    }

    @Test
    fun onlyTheSameTitleGivesAPicture() {
        val look = FanartTvRules.Look("The Good, the Bad & the Ugly", film = true, year = 1966)
        fun found(name: String, year: Int?, popularity: Double = 1.0, picture: String? = "/$name$year.jpg") = FanartTvRules.Found(listOf(name), picture, year, popularity)
        val right = found("The Good, the Bad and the Ugly", 1966)
        assertEquals(right, FanartTvRules.match(look, listOf(found("The Good Dinosaur", 2015, 90.0), right)))
        assertNull(FanartTvRules.match(look, listOf(found("The Good Dinosaur", 2015, 90.0))))
        assertNull(FanartTvRules.match(look, listOf(found("The Good, the Bad and the Ugly", 2001))))
        assertNull(FanartTvRules.match(look, listOf(found("The Good, the Bad and the Ugly", 1966, picture = null))))
        // Two series of one name: the best known.
        val series = FanartTvRules.Look("Shameless", film = false, year = null)
        assertEquals(2011, FanartTvRules.match(series, listOf(found("Shameless", 2004, 20.0), found("Shameless", 2011, 90.0)))?.year)
    }

    @Test
    fun aLogoGetsAPageItCanBeSeenOn() {
        val clear = 0
        val red = 0xFFE01010.toInt()
        val navy = 0xFF0A3CA0.toInt()
        val white = 0xFFFFFFFF.toInt()
        val black = 0xFF101010.toInt()
        fun logo(ink: Int, ground: Int) = IntArray(64) { i -> if (i / 8 in 2..5 && i % 8 in 2..5) ink else ground }
        // In a box of its own colour: the page takes it, so no box is seen.
        assertEquals(FanartTvRules.LogoStage(navy, white = false), FanartTvRules.logoStage(logo(white, navy), 8))
        // Red on nothing: a deep red page. White on nothing: black.
        val stage = FanartTvRules.logoStage(logo(red, clear), 8)
        assertTrue((stage.page shr 16 and 0xFF) in 30..70 && (stage.page shr 8 and 0xFF) < 12, Integer.toHexString(stage.page))
        assertFalse(stage.white)
        assertEquals(FanartTvRules.LogoStage(0xFF000000.toInt(), white = false), FanartTvRules.logoStage(logo(white, clear), 8))
        // Black on nothing would not be seen: it is drawn in white.
        assertTrue(FanartTvRules.logoStage(logo(black, clear), 8).white)
    }

    @Test
    fun startsInReadsAsWords() {
        assertEquals("1 minute", FanartTvRules.startsIn(now + 20_000L, now))
        assertEquals("48 minutes", FanartTvRules.startsIn(now + 48 * minute, now))
        assertEquals("2 h 5 mins", FanartTvRules.startsIn(now + 125 * minute, now))
    }

    @Test
    fun anEpisodeNumberIsSaidOnce() {
        assertEquals("S13 E255: Britain's breakfast show", FanartTvRules.about("S13 E255 Episode 255 Britain's breakfast show"))
        assertEquals("S1 E2: The Harbour. A boat is lost", FanartTvRules.about("S1 E2 The Harbour. A boat is lost"))
        assertEquals("S1 E2", FanartTvRules.about("S1 E2"))
        assertEquals("Episode 4 of a series", FanartTvRules.about("Episode 4 of a series"))
        assertEquals("", FanartTvRules.about(null))
    }

    @Test
    fun aSeriesIsNotTrustedBesideAFarBetterKnownFilmOfTheSameName() {
        fun of(popularity: Double) = FanartTvRules.Found(listOf("The Snowman"), "/a.jpg", null, popularity)
        assertTrue(FanartTvRules.trusted(of(2.0), null))
        assertTrue(FanartTvRules.trusted(of(5.0), of(9.0)))
        assertFalse(FanartTvRules.trusted(of(0.6), of(14.0)))
    }
}
