// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.LyricLine
import com.nuvio.app.features.music.decodeCachedLyric
import com.nuvio.app.features.music.encodeCachedLyric
import com.nuvio.app.features.music.Lyrics
import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.parseTtml
import com.nuvio.app.features.music.visualiser.songShape
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:two-voices, fork:it-remembers, fork:album-film. */
class StageActsTwoTest {
    private fun song(who: String) = who.mapIndexed { i, c -> LyricLine(4_000L + i * 3_000L, "line number $i", singer = when (c) { 'a' -> "v1"; 'b' -> "v2"; '+' -> "v1000"; else -> null }) }
    private fun scenes(lines: List<LyricLine>, length: Long = 200_000L) = FanartShowRules.scenes("Song", lines, length)
    private fun sung(s: List<FanartShowRules.Scene>) = s.indices.filter { s[it].kind == Kind.Line }

    @Test
    fun whoSings() {
        assertEquals(listOf(0, 1, 0, 2), DuelRules.voices(song("aba+"), emptySet()))
        assertNull(DuelRules.voices(song("aaaa"), emptySet()))
        assertNull(DuelRules.voices(song("aaa+"), emptySet()), "everybody together is no second voice")
        assertEquals(listOf(0, 1, 1), DuelRules.voices(song("..."), setOf(1, 2)))
    }

    @Test
    fun theyFightOnlyWhereTheyAnswerOneAnother() {
        val s = scenes(song("aaaaaaababaaaaaaaaabbbbbbbb"))
        val l = sung(s)
        val fought = DuelRules.lines(s, l, DuelRules.voices(song("aaaaaaababaaaaaaaaabbbbbbbb"), emptySet())!!)
        assertEquals((6..11).toSet(), fought.map { l.indexOf(it) }.toSet())
    }

    @Test
    fun theSlashGoesToWhoSingsAndThenAway() {
        val lines = song("abab")
        val s = scenes(lines)
        val l = sung(s)
        val show = FanartDirector.plan(s, songShape(null, lines, 200_000L), duel = l.toSet()) { _, _ -> 0 }
        assertTrue(l.all { show.acts[it] == Act.Duel })
        val moves = DuelRules.moves(s, show.acts) { l.indexOf(it) % 2 }
        assertNull(DuelRules.edge(moves, 0L))
        assertEquals(DuelRules.place(0), DuelRules.edge(moves, s[l[0]].inMs + 1_000)!!, 1f)
        assertEquals(DuelRules.place(1), DuelRules.edge(moves, s[l[1]].inMs + 1_000)!!, 1f)
        assertNull(DuelRules.edge(moves, s[l[3]].outMs + 1_000))
    }

    @Test
    fun rowsUseTheRoom() {
        val (size, rows) = DuelRules.rows(listOf(2f, 2f, 2f, 2f), room = 1_000f, high = 600f, most = 430f)
        assertEquals(2, rows.size)
        assertTrue(size > 200f)
        assertEquals(4, rows.sumOf { it.count() })
    }

    @Test
    fun theSingerIsReadAndKept() {
        val read = parseTtml("""<tt><body><div><p begin="1.0" end="2.0" ttm:agent="v1"><span begin="1.0" end="2.0">Hello</span></p><p begin="3.0" end="4.0" ttm:agent="v2">Goodbye</p></div></body></tt>""").lines
        assertEquals(listOf<String?>("v1", "v2"), read.map { it.singer })
        assertEquals(read, decodeCachedLyric(encodeCachedLyric(1L, Lyrics.Synced(read, 5.0)))!!.lyrics!!.lines)
    }

    @Test
    fun aSongIsNewUntilItIsKnown() {
        val lines = listOf("one of these", "stay a while", "two of these", "stay a while", "three of these", "stay a while", "go home").mapIndexed { i, t -> LyricLine(4_000L + i * 3_000L, t) }
        val s = scenes(lines)
        val l = sung(s)
        assertEquals(emptySet(), SongMemory(3, emptyList()).loved(s))
        assertEquals(setOf(l[5]), SongMemory(12, emptyList()).loved(s))
        // They went back to another line than the one the song repeats.
        val back = listOf(9_500L..12_500L, 9_800L..12_000L)
        assertEquals(setOf(l[2]), SongMemory(12, back).loved(s))
        assertEquals(back, StageMemory.decode(StageMemory.encode(back)))
    }

    @Test
    fun anAlbumGoesOnThroughItsLastWord() {
        val lines = listOf(LyricLine(4_000, "I left it at the door"), LyricLine(8_000, "I left it at the door, my"))
        val s = scenes(lines, 100_000L)
        val film = AlbumFilm(3, 10, follows = true, songs = emptyList())
        assertEquals(95_400L, FilmRules.ending(s, 100_000L, film))
        assertNull(FilmRules.ending(s, 100_000L, null))
        assertEquals("door", FilmRules.word(s))
        assertNull(FilmRules.ending(scenes(listOf(LyricLine(97_000, "to the very end")), 100_000L), 100_000L, film))
        assertNotNull(FilmRules.ending(s, 100_000L, film.copy(follows = false)))
    }
}
