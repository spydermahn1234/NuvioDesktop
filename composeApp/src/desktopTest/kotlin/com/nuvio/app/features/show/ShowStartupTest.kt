// FORK (Spyder): fork:the-show, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.show

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking

class ShowStartupTest {
    @Test fun interruptedAccountWaitCanResume() = runBlocking {
        val startup = ShowStartup()
        var defaults = 0
        var opened = 0
        assertFailsWith<CancellationException> {
            startup.run({ defaults++ }, { true }, { false }, { throw CancellationException("covered") }, { opened++ })
        }
        assertEquals(0, opened)
        var waits = 0
        startup.run({ defaults++ }, { true }, { false }, { waits++ }, { opened++ })
        startup.run({ defaults++ }, { true }, { false }, {}, { opened++ })
        assertEquals(2, defaults)
        assertEquals(14, waits)
        assertEquals(1, opened)
    }

    @Test fun upgradesNeverOpenSetupOrWaitForAccount() = runBlocking {
        val startup = ShowStartup()
        var defaults = 0
        startup.run({ defaults++ }, { false }, { error("not fresh") }, { error("not fresh") }, { error("not fresh") })
        startup.run({ defaults++ }, { true }, { false }, {}, { error("already decided") })
        assertEquals(1, defaults)
    }

    @Test fun accountRestoredAtTheLastWaitStillSkipsSetup() = runBlocking {
        val startup = ShowStartup()
        var waits = 0
        var checks = 0
        startup.run({}, { true }, { checks++; waits >= 14 }, { waits++ }, { error("restored account must skip") })
        assertEquals(14, waits)
        assertEquals(15, checks)
    }

    @Test fun setupCompletedElsewhereDuringWaitIsNotOpenedAgain() = runBlocking {
        var fresh = true
        val startup = ShowStartup()
        startup.run({}, { fresh }, { false }, { fresh = false }, { error("already completed") })
    }
}
