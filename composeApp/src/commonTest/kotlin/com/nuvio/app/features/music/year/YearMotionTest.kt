// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import kotlin.test.Test
import kotlin.test.assertEquals

class YearMotionTest {
    @Test
    fun aCountHalfwayIsGroupedLikeTheStory() {
        assertEquals("2,105", YearMotionRules.countUp("4,210", 0.5f))
        assertEquals("19", YearMotionRules.countUp("38", 0.5f))
        assertEquals("1,000", YearMotionRules.countUp("2,000", 0.5f))
    }

    @Test
    fun aCountStartsAtZero() {
        assertEquals("0", YearMotionRules.countUp("4,210", 0f))
        assertEquals("0", YearMotionRules.countUp("38", -0.2f))
    }

    @Test
    fun aFinishedCountIsTheFigureExactly() {
        assertEquals("4,210", YearMotionRules.countUp("4,210", 1f))
        assertEquals("1,234,567", YearMotionRules.countUp("1,234,567", 1.5f))
    }

    @Test
    fun aFigureWithNoDigitsIsLeftAlone() {
        assertEquals("ALL", YearMotionRules.countUp("ALL", 0f))
        assertEquals("", YearMotionRules.countUp("", 0.5f))
    }
}
