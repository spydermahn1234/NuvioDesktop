package com.nuvio.app.features.preroll

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PremiereTriviaRulesTest {
    private fun fact(n: Int, topic: String? = null) = TriviaSlide("Fact number $n.", heading = "H$n", topic = topic)
    private fun reveal(n: Int, difficulty: String? = null, topic: String? = null) =
        TriviaQuestion("Question number $n?", answer = "Answer $n.", difficulty = difficulty, topic = topic)

    private val pack = TriviaPack((1..4).map { fact(it) }, (1..4).map { reveal(it) })
    private fun ids(of: TriviaPack) = of.slides.map(PremiereTriviaRules::id) + of.questions.map(PremiereTriviaRules::id)

    @Test
    fun anEveningIsTwoAndTwoAndTheNextOneIsNew() {
        val first = PremiereTriviaRules.choose(pack, emptyMap(), emptyList())
        assertEquals(2 to 2, first.slides.size to first.questions.size)
        val second = PremiereTriviaRules.choose(pack, ids(first).associateWith { 100L }, emptyList())
        assertTrue(ids(first).intersect(ids(second).toSet()).isEmpty())
        // All of it was shown: what was seen longest ago comes back.
        val third = PremiereTriviaRules.choose(pack, ids(first).associateWith { 100L } + ids(second).associateWith { 200L }, emptyList())
        assertEquals(ids(first).toSet(), ids(third).toSet())
    }

    @Test
    fun whatWasSkippedComesFirstNextTime() {
        val first = PremiereTriviaRules.choose(pack, emptyMap(), emptyList())
        // Only the first card was seen.
        val next = PremiereTriviaRules.choose(pack, mapOf(ids(first).first() to 5L), emptyList())
        assertTrue(first.slides[1] in next.slides)
        assertTrue(first.slides[0] !in next.slides)
    }

    @Test
    fun aSmallPackAndASmallLimitAreEnough() {
        assertEquals(1, PremiereTriviaRules.choose(TriviaPack(questions = listOf(reveal(1))), emptyMap(), emptyList()).questions.size)
        assertEquals(1, PremiereTriviaRules.choose(pack, emptyMap(), emptyList(), facts = 1, questions = 0).let { it.slides.size + it.questions.size })
        val broken = TriviaQuestion("Which?", listOf("A", "B", "C"), 7)
        assertTrue(PremiereTriviaRules.choose(TriviaPack(questions = listOf(broken)), emptyMap(), emptyList()).isEmpty)
    }

    @Test
    fun topicsTakeTurns() {
        val same = TriviaPack(listOf(fact(1, "music"), fact(2, "music"), fact(3, "effects")))
        assertEquals(listOf("music", "effects"), PremiereTriviaRules.choose(same, emptyMap(), emptyList()).slides.map { it.topic })
    }

    @Test
    fun rightAnswersMakeItHarderAndMissesEasier() {
        val both = TriviaPack(questions = listOf(reveal(1, "easy"), reveal(2, "easy"), reveal(3, "hard"), reveal(4, "hard")))
        fun levels(outcomes: List<Boolean>) = PremiereTriviaRules.choose(both, emptyMap(), outcomes).questions.map { it.difficulty }
        assertEquals(listOf("easy", "hard"), levels(emptyList()).toList())
        assertEquals(listOf("easy", "hard"), levels(listOf(true)).toList())
        assertEquals(listOf("hard", "hard"), levels(listOf(false, true, true)).toList())
        assertEquals(listOf("easy", "easy"), levels(listOf(true, false, false)).toList())
    }

    @Test
    fun anIdIsOfTheWordsAlone() {
        assertEquals(PremiereTriviaRules.id(TriviaSlide("The  Shark, was late!")), PremiereTriviaRules.id(TriviaSlide("the shark was late", heading = "Other")))
        assertNotEquals(PremiereTriviaRules.id(fact(1)), PremiereTriviaRules.id(fact(2)))
        assertEquals(PremiereTriviaRules.revision(pack), PremiereTriviaRules.revision(pack.copy(slides = pack.slides.reversed())))
        assertNotEquals(PremiereTriviaRules.revision(pack), PremiereTriviaRules.revision(pack.copy(slides = pack.slides.drop(1))))
    }

    @Test
    fun wikipediasNameIsNotACard() {
        val wiki = TriviaPack(listOf(TriviaSlide(TriviaWikipedia.ATTRIBUTION), fact(1)), origin = TriviaOrigin.Wikipedia)
        assertEquals(listOf(fact(1)), PremiereTriviaRules.choose(wiki, emptyMap(), emptyList()).slides)
    }

    @Test
    fun revealingAndSkippingAreNotAnswers() {
        val hidden = PreShowStage.Question(0, null)
        assertEquals(hidden, hidden.advance(0, 2)) // Nothing goes on by itself while the answer is hidden.
        val told = hidden.reveal()
        assertEquals(PreShowStage.Question(0, null, revealed = true), told)
        assertEquals(told, told.answer(1))
        assertEquals(PreShowStage.Question(1, null), told.advance(0, 2))
        assertEquals(PreShowStage.Question(1, null), hidden.skip(2))
        assertEquals(PreShowStage.Finished, PreShowStage.Question(1, null).skip(2))
        assertEquals(PreShowStage.Question(0, 1), PreShowStage.Question(0, 1).reveal())
    }
}
