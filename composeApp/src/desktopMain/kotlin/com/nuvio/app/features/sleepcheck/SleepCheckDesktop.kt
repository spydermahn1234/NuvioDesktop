// FORK (Spyder): Sleep check, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.sleepcheck

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.features.player.desktop.NativeAudioDuck
import com.nuvio.app.features.player.desktop.NativePlayerBridge
import com.nuvio.app.features.screensaver.DesktopScreensaver
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/** fork:sleep-check - the settings' store, the idle clock, the dark screen and the HUD's card. Started in Main.kt. */
object SleepCheckDesktop {
    fun start() {
        SleepCheckInput.system = DesktopScreensaver::lastInputAtMs
        SleepCheckInput.dark = DesktopScreensaver::sleepNow
        SleepCheckCard.show = { head, title, line, note, answers -> run(script(head, title, line, note, answers)) }
        SleepCheckCard.restart = { run("window.nuvioSleepRestart&&window.nuvioSleepRestart()") }
        SleepCheckCard.close = { run("window.nuvioShowChoice&&window.nuvioShowChoice('','',[],0)") }
        // Off the UI thread: a store's first open can block for seconds on this PC (see DesktopStorage.preload).
        Thread({
            val store = DesktopStorage.store("nuvio_sleep_check")
            SleepCheckSettingsRepository.load(store.getString("settings"))
            SleepCheckSettingsRepository.persist = { store.putString("settings", it) }
        }, "sleep-check-settings").apply { isDaemon = true }.start()
    }

    private fun list(words: List<String>) = JsonArray(words.map { JsonPrimitive(it) }).toString()

    internal fun script(head: List<String>, title: String, line: String, note: String, answers: List<String>): String =
        "window.nuvioShowChoice&&window.nuvioShowChoice(${JsonPrimitive(title)},${JsonPrimitive(line)},${list(answers)},0,0," +
            "{kind:'sleep',head:${list(head)},note:${JsonPrimitive(note)},runMs:${SleepCheckRules.WAIT_MS}})"

    private fun run(script: String): Boolean {
        val handles = runCatching { NativeAudioDuck.liveHandles() }.getOrDefault(emptyList())
        handles.forEach { handle -> runCatching { NativePlayerBridge.runJavaScript(handle, script) } }
        return handles.isNotEmpty()
    }
}
