package com.nuvio.app.features.lights.filmhooks
// FORK (Spyder): Nick's film hooks, not in UmbraProjects. See CLAUDE.md.

/** Puts one encoded line on the network (desktop: UDP broadcast, FilmHookSender.desktop.kt). Never throws. */
internal expect object FilmHookSender {
    fun send(line: String)
}

/** fork:film-hooks - the one door out: nothing leaves while the switch is off, and Live TV never sends. */
object FilmHooks {
    internal var transmit: (String) -> Unit = FilmHookSender::send

    /** True when [message] went out; tests swap [transmit] for a recorder. */
    fun send(message: FilmHookMessage): Boolean {
        if (!FilmHookSettingsRepository.state.value.enabled) return false
        if (!FilmHookRules.sends(message.kind)) return false
        transmit(message.encode())
        return true
    }
}
