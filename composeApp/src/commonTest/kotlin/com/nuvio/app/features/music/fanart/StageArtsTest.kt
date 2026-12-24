// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.MusicScreenRules.MUSIC
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** fork:more-pictures - many pictures of an artist, and only of that artist. */
class StageArtsTest {
    private val jackson = listOf("Michael Jackson")
    private fun film(title: String, genres: List<Int> = listOf(MUSIC, 99), part: String? = null, order: Int = 0, id: Int = title.hashCode(), votes: Int = 10) = ScreenTitle(id, false, title, votes, genres, part, order)

    @Test
    fun songsBeginWithDifferentPicturesAndAllAreShown() {
        val arts = List(30) { "p$it" }
        assertEquals(StageArts.first(arts, "abc"), StageArts.first(arts, "abc"))
        assertTrue(List(20) { StageArts.first(arts, "song$it") }.distinct().size > 10)
        var now = StageArts.first(arts, "abc")
        val seen = List(30) { now.also { now = StageArts.after(arts, now) } }
        assertEquals(arts.toSet(), seen.toSet())
        assertEquals("p0", StageArts.after(arts, "gone"))
        assertNull(StageArts.first(emptyList(), "abc"))
    }

    @Test
    fun aFilmIsAboutTheArtistOnlyWhenItSaysSo() {
        val found = listOf(film("Michael Jackson's This Is It"), film("Michael Jackson: Live in Bucharest"), film("Man in the Mirror: The Michael Jackson Story"), film("Michael Jackson", genres = listOf(18)), film("Michael and Janet Jackson"))
        assertEquals(found.take(2), MusicScreenRules.byName(found, jackson))
        assertTrue(MusicScreenRules.says("Oasis: Supersonic", listOf("Oasis")) && MusicScreenRules.says("Blues Brothers 2000", listOf("The Blues Brothers")))
        assertFalse(MusicScreenRules.says("Dancing Queen", listOf("Queen")) || MusicScreenRules.says("Queens of Pop", listOf("Queen")))
    }

    @Test
    fun aNamesakeIsNotTheArtist() {
        val roles = listOf(film("Moonwalker", part = "Self", order = 0), film("We Are the World", part = "Self", order = 9), film("The Wiz", genres = listOf(MUSIC), part = "Scarecrow"))
        assertTrue(MusicScreenRules.isArtist("Michael Jackson", "Sound", roles, jackson))
        assertFalse(MusicScreenRules.isArtist("Michael Jackson", "Acting", listOf(film("A Western", genres = listOf(37))), jackson))
        assertFalse(MusicScreenRules.isArtist("Michael Jackson Jr.", "Sound", roles, jackson))
        assertEquals(roles.take(1), MusicScreenRules.byPart(roles, jackson))
    }

    @Test
    fun picturesOfOneNightDoNotComeInARow() = assertEquals(listOf("a1", "b1", "a2", "a3"), MusicScreenRules.mixed(listOf(listOf("a1", "a2", "a3"), listOf("b1", "a1"))))

    @Test
    fun theAnswersAreRead() {
        val films = MusicScreenRules.parseFilms("""{"results":[{"id":13576,"title":"This Is It","vote_count":1200,"genre_ids":[99,10402],"backdrop_path":"/a.jpg","adult":false},{"id":2,"title":"No picture","backdrop_path":null}]}""")
        assertEquals(listOf(13576 to 1200), films.map { it.id to it.votes })
        val credits = MusicScreenRules.parseCredits("""{"cast":[{"id":5,"media_type":"tv","name":"A Show","backdrop_path":"/b.jpg","character":"Self","genre_ids":[10402]}]}""")
        assertTrue(credits.single().show && credits.single().part == "Self")
        val tag = """{"data":{"tags":[{"id":1,"name":"oasis","category":"Nature"},{"id":143976,"name":"Oasis (band)","category":"Music"}]}}"""
        assertEquals(143976, MusicScreenRules.parseTag(tag, listOf("Oasis")))
        val photos = """{"data":[{"id":"a","path":"https://w/a.jpg","purity":"sfw","category":"people","dimension_x":3840,"ratio":"1.78"},{"id":"b","path":"https://w/b.jpg","purity":"sfw","category":"people","dimension_x":3840,"ratio":"0.69"},{"id":"c","path":"https://w/c.jpg","purity":"sfw","category":"general","dimension_x":3840,"ratio":"1.78"}]}"""
        assertEquals(listOf("https://w/a.jpg"), MusicScreenRules.parsePhotos(photos))
        assertEquals(emptyList(), MusicScreenRules.parseFilms("<html>"))
    }
}
