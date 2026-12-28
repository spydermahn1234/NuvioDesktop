package com.nuvio.app.core.ui

import kotlin.system.exitProcess

actual fun platformExitApp() {
    com.nuvio.app.features.music.parts.ModelGate.beforeExit { // fork:clean-close
        runCatching { com.nuvio.app.core.storage.DesktopStorage.flushAll() }
        runCatching { com.nuvio.app.features.player.desktop.DisplayRefreshSwitcher.restoreNow() }
        runCatching { com.nuvio.app.features.music.potoken.BotGuardBrowser.stopAllAtExit() }
    }
    exitProcess(0)
}
