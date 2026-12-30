package com.nuvio.app.features.setup

import com.nuvio.app.core.storage.DesktopStorage

/**
 * Per account (it lives in the account's settings folder, like everything the wizard sets), never
 * profile-scoped and never synced: each new account on this PC gets the wizard and this fork's
 * new-install defaults once.
 */
private const val firstRunWizardPreferencesName = "nuvio_first_run_wizard"
private const val eligibleKey = "eligible"
private const val completedVersionKey = "completed_version"
private const val defaultsAppliedKey = "defaults_applied"

internal actual object FirstRunWizardStorage {
    private val state = FirstRunWizardState(DesktopStorage.store(firstRunWizardPreferencesName)) { DesktopStorage.isFreshAccount }

    actual fun isEligible(): Boolean = state.isEligible()
    actual fun completedVersion(): Int = state.completedVersion()
    actual fun setCompletedVersion(version: Int) = state.setCompletedVersion(version)
    actual fun defaultsApplied(): Boolean = state.defaultsApplied()
    actual fun markDefaultsApplied() = state.markDefaultsApplied()
    actual fun text(key: String): String? = state.text(key)
    actual fun setText(key: String, value: String) = state.setText(key, value)
}

/** Per-account markers; flush only the one-time decisions, not ordinary page progress. */
internal class FirstRunWizardState(private val store: DesktopStorage.Store, private val freshAccount: () -> Boolean) {
    fun isEligible(): Boolean {
        store.getBoolean(eligibleKey)?.let { return it }
        val eligible = freshAccount()
        store.putBoolean(eligibleKey, eligible)
        store.flush()
        return eligible
    }

    fun completedVersion(): Int = store.getInt(completedVersionKey) ?: 0
    fun setCompletedVersion(version: Int) {
        store.putInt(completedVersionKey, version)
        store.flush()
    }

    fun defaultsApplied(): Boolean = store.getBoolean(defaultsAppliedKey) ?: false
    fun markDefaultsApplied() {
        // Queueing this write is not enough: other preference stores may reach disk first.
        store.putBoolean(defaultsAppliedKey, true)
        store.flush()
    }

    fun text(key: String): String? = store.getString(key)
    fun setText(key: String, value: String) = store.putString(key, value)
}
