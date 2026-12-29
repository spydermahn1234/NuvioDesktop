package com.nuvio.app.features.setup

/** Current revision of the first setup (features/show). Bump it only when everybody new since then has to see it again. */
internal const val FIRST_RUN_WIZARD_VERSION = 1

internal expect object FirstRunWizardStorage {
    /**
     * Whether this installation is entitled to the auto-opening wizard.
     *
     * Answered from the platform's fresh-install signal the first time it is asked and persisted
     * immediately: that signal is only accurate inside the process that creates the app data
     * directory, so a wizard interrupted by a crash would otherwise never resume.
     */
    fun isEligible(): Boolean

    /** 0 when the wizard has never been finished or skipped. */
    fun completedVersion(): Int

    fun setCompletedVersion(version: Int)

    /** Whether the one-time new-installation defaults pass has already run. */
    fun defaultsApplied(): Boolean

    fun markDefaultsApplied()

    /** fork:the-show - the few short words the show remembers (features/show). */
    fun text(key: String): String?
    fun setText(key: String, value: String)
}
