package com.nuvio.app.features.lights.filmhooks
// FORK (Spyder): Nick's film hooks, not in UmbraProjects. See CLAUDE.md.

import co.touchlab.kermit.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Clock

/** Puts one encoded line on the network (desktop: UDP broadcast, FilmHookSender.desktop.kt). Never throws. */
internal expect object FilmHookSender {
    fun send(line: String)
}

/** The film of the last START, for events that come after the player has gone (the Auditorium's closing). */
data class FilmHookFilm(val kind: FilmHookKind, val id: String, val title: String)

/** fork:film-hooks - the one door out: nothing leaves while the switch is off, and Live TV never sends. */
object FilmHooks {
    private val log = Logger.withTag("FilmHooks")

    internal var transmit: (String) -> Unit = FilmHookSender::send

    /** Where seq starts on the first event sent (so a restart doesn't reuse seqs a receiver remembers). */
    internal var clock: () -> Long = { Clock.System.now().toEpochMilliseconds() }

    /** The seq of the next event sent; null until the first one. Tests reset it. */
    internal var nextSeq: Long? = null

    var lastFilm: FilmHookFilm? = null
        internal set

    /** True when [message] went out; tests swap [transmit] for a recorder. */
    fun send(message: FilmHookMessage): Boolean {
        if (!FilmHookSettingsRepository.state.value.enabled) return false
        if (!FilmHookRules.sends(message.kind)) return false
        transmit(message.encode())
        return true
    }

    /** Sends [event] with the next seq and logs it to nuvio.log; the seq moves on only when it went out. */
    fun announce(event: FilmHookEvent, kind: FilmHookKind, id: String, positionMs: Long, title: String): Boolean {
        if (event == FilmHookEvent.START) lastFilm = FilmHookFilm(kind, id, title)
        val seq = nextSeq ?: clock()
        val message = FilmHookMessage(event, seq, kind, id, positionMs.coerceAtLeast(0L) / 1000, title)
        if (!send(message)) return false
        nextSeq = seq + 1
        val line = message.encode()
        log.i { "sent $line" }
        return true
    }

    /**
     * Settings' Send test events: [FilmHookRules.TEST_SEQUENCE] as a film with id `test`, [FilmHookRules.TEST_GAP_MS]
     * apart. Null (nothing launched) while the switch is off; the test's START doesn't replace [lastFilm].
     */
    fun sendTest(scope: CoroutineScope): Job? {
        if (!FilmHookSettingsRepository.state.value.enabled) return null
        return scope.launch {
            FilmHookRules.TEST_SEQUENCE.forEachIndexed { index, event ->
                if (index > 0) delay(FilmHookRules.TEST_GAP_MS)
                val film = lastFilm
                announce(event, FilmHookKind.Film, FilmHookRules.TEST_ID, 0L, FilmHookRules.TEST_TITLE)
                lastFilm = film
            }
        }
    }
}
