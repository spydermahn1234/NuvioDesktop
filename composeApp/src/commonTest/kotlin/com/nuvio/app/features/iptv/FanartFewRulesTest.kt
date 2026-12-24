// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** fork:fanart-look - Fewer channels: what is counted, what the slashes say and what is saved. */
class FanartFewRulesTest {
    private val regions = mapOf("uk-ent" to "GB", "uk-sport" to "GB", "uk-asian" to "GB", "ie" to "IE", "fr" to "FR")
    private val content = content()

    private fun content(): IptvPlaylistContent {
        val categories = listOf("uk-ent" to "UK | Entertainment", "uk-sport" to "UK | Sports", "uk-asian" to "UK | Hindi", "ie" to "IE | News", "fr" to "FR | Cinema", "loop" to "24/7 Shows")
        var uid = 0
        fun some(category: String, vararg names: String) = names.map { IptvChannel(uid = ++uid, key = "$category-$it", num = uid, name = it, categoryId = category) }
        val channels = some("uk-ent", "##### UK ENTERTAINMENT #####", "UK: BBC One HD", "UK: Dave", "UK: Film4", "UK: E4") + some("uk-sport", "UK: Sky Sports Main Event", "UK: TNT Sports 1") +
            some("uk-asian", "UK: Zee TV") + some("ie", "IE: RTE News") + some("fr", "FR: Canal Cinema", "FR: Cine Soir") + some("loop", "24/7 Westerns")
        return IptvPlaylistContent(IptvPlaylist(id = "p", type = IptvPlaylistType.M3u, name = "Test"), categories.map { IptvCategory(it.first, it.second) }, channels)
    }

    private val book = FewBook.of(content, regions)
    private val britain = FewAnswers(setOf("GB"), null, setOf("Entertainment", "Sport"))

    @Test
    fun theBiggestCountryIsFirstAndNoCountryLast() {
        val options = book.options(FewPlace.Countries, britain)
        assertEquals(listOf("GB", "FR", "IE", IptvTriageRules.NO_REGION), options.map { it.id })
        assertEquals(listOf(8, 2, 1, 1), options.map { it.channels })
        assertEquals(listOf(true, false, false, false), options.map { it.on })
        // Not the provider's own heading.
        assertEquals("8 channels, such as BBC One, Dave and Film4.", FanartFewRules.foot(options.first()))
        assertEquals("1 channel, such as RTE News.", FanartFewRules.foot(options[2]))
    }

    @Test
    fun theLanguagesAreTheCountriesOwnUntilOneIsChanged() {
        assertEquals(setOf("en"), book.languages(britain))
        assertEquals(setOf("en", "fr"), book.languages(britain.copy(regions = setOf("GB", "FR"))))
        assertEquals(setOf("sa"), book.languages(britain.copy(languages = setOf("sa", "pl"))))
        assertEquals(emptyList(), book.options(FewPlace.Languages, FewAnswers()))
    }

    @Test
    fun eachQuestionCountsInsideTheOnesBeforeIt() {
        assertEquals(8, book.left(FewPlace.Countries, britain))
        assertEquals(7, book.left(FewPlace.Languages, britain))
        assertEquals(7, book.left(FewPlace.Kinds, britain))
        assertEquals(2, book.left(FewPlace.Done, britain.copy(kinds = setOf("Sport"))))
        assertEquals(0, book.left(FewPlace.Done, britain.copy(languages = emptySet())))
        assertEquals(listOf("Entertainment", "Sport"), book.options(FewPlace.Kinds, britain).map { it.id })
    }

    @Test
    fun whatIsCountedIsWhatIsKept() {
        for (answers in listOf(britain, britain.copy(kinds = setOf("Sport")), FewAnswers(setOf("GB", "FR", "IE"), setOf("en"), setOf("News", "Films", "Entertainment")))) {
            val kept = IptvTriageRules.keptCategories(content, book.triage(answers), regions)
            assertEquals(IptvTriageRules.channelCount(content, kept), book.left(FewPlace.Done, answers))
        }
        // Only kinds that are there are saved.
        assertEquals(IptvTriage(setOf("GB"), setOf("Sport"), setOf("en")), book.triage(britain.copy(kinds = setOf("Sport", "Radio"))))
    }

    @Test
    fun theSlashesAreThePlaylist() {
        fun questions(a: FewAnswers) = listOf(FewPlace.Countries, FewPlace.Languages, FewPlace.Kinds).map { book.options(it, a) }
        val first = FanartFewRules.field(questions(britain).take(1), "FR")
        assertEquals(FanartFewRules.FIELD, first.size)
        // 8 of 12 are in, 2 of 12 are the choice in focus, which is out.
        assertEquals(139, first.count { it == FewSlash.In })
        assertEquals(34, first.count { it == FewSlash.HereOut })
        assertTrue(first.take(139).all { it == FewSlash.In })
        val focused = FanartFewRules.field(questions(britain).take(1), "GB")
        assertEquals(139, focused.count { it == FewSlash.HereIn })
        // After all questions only what is left is bright.
        val done = FanartFewRules.field(questions(britain.copy(kinds = setOf("Sport"))), null)
        assertTrue(done.count { it == FewSlash.In } in 30..38, "${done.count { it == FewSlash.In }}")
        assertEquals(0, FanartFewRules.field(questions(FewAnswers()), null).count { it != FewSlash.Out })
        // A choice of one channel in very many still has its slash.
        val tiny = listOf(FewOption("a", "A", 50_000, true, emptyList()), FewOption("b", "B", 1, false, emptyList()))
        assertEquals(1, FanartFewRules.field(listOf(tiny), "b").count { it == FewSlash.HereOut })
    }

    @Test
    fun theAnswersInPlainWords() {
        fun say(a: FewAnswers) = FanartFewRules.sentence(book.options(FewPlace.Countries, a), book.options(FewPlace.Languages, a), book.options(FewPlace.Kinds, a))
        assertEquals("Channels from the United Kingdom and Ireland, in English. Entertainment and general, Sport and News.", say(FewAnswers(setOf("GB", "IE"), null, setOf("Entertainment", "Sport", "News"))))
        assertEquals("No country is chosen, so no channel is left.", say(FewAnswers()))
        assertEquals("No kind of channel is chosen, so no channel is left.", say(britain.copy(kinds = emptySet())))
        assertEquals("A, B and 3 more", FanartFewRules.join(listOf("A", "B", "C", "D", "E"), 2))
    }

    @Test
    fun tenFavouritesAreTheMostAndNothingEmptyIsSaved() {
        val ten = (1..10).toList()
        assertEquals(ten, FanartFewRules.pick(ten, 11))
        assertEquals(ten - 4, FanartFewRules.pick(ten, 4))
        assertEquals(listOf(3, 1), FanartFewRules.pick(listOf(3), 1))
        assertEquals(listOf(FewDeed.Save, FewDeed.All, FewDeed.Leave), FanartFewRules.deeds(5, saved = true))
        assertEquals(listOf(FewDeed.Leave), FanartFewRules.deeds(0, saved = false))
    }
}
