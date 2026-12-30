package com.nuvio.app.features.setup

import com.nuvio.app.core.storage.DesktopStorage
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FirstRunWizardStateTest {
    private fun state(file: Path, fresh: Boolean) = FirstRunWizardState(DesktopStorage.Store(file, flushDelayMs = 60_000L)) { fresh }

    @Test fun freshEligibilityAndDefaultsSurviveAnImmediateReopen() {
        val file = Files.createTempDirectory("nuvio-first-run").resolve("settings.properties")
        val first = state(file, true)
        assertTrue(first.isEligible())
        // Reopening in a later process no longer reports a fresh account directory.
        val reopened = state(file, false)
        assertTrue(reopened.isEligible())
        assertFalse(reopened.defaultsApplied())
        reopened.markDefaultsApplied()
        val afterInterruption = state(file, false)
        assertTrue(afterInterruption.isEligible())
        assertTrue(afterInterruption.defaultsApplied())
        assertEquals(0, afterInterruption.completedVersion())
        afterInterruption.setCompletedVersion(FIRST_RUN_WIZARD_VERSION)
        assertEquals(FIRST_RUN_WIZARD_VERSION, state(file, false).completedVersion())
    }

    @Test fun upgradeDoesNotBecomeEligibleAndAccountsStayIndependent() {
        val dir = Files.createTempDirectory("nuvio-first-run")
        val existing = dir.resolve("existing.properties")
        assertFalse(state(existing, false).isEligible())
        assertFalse(state(existing, true).isEligible())
        val fresh = state(dir.resolve("new.properties"), true)
        assertTrue(fresh.isEligible())
        assertFalse(fresh.defaultsApplied())
        assertEquals(0, fresh.completedVersion())
    }
}
