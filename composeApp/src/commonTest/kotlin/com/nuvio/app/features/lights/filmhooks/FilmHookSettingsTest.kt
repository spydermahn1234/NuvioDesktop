package com.nuvio.app.features.lights.filmhooks
// FORK (Spyder): Nick's film hooks, not in UmbraProjects. See CLAUDE.md.

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FilmHookSettingsTest {
    private val sent = mutableListOf<String>()

    // The repository and FilmHooks are global objects: every test starts from the defaults and leaves nothing behind.
    @BeforeTest
    fun reset() {
        FilmHookSettingsRepository.persist = null
        FilmHookSettingsRepository.load("{}")
        FilmHooks.transmit = { sent += it }
    }

    @AfterTest
    fun tidy() {
        FilmHookSettingsRepository.persist = null
        FilmHookSettingsRepository.load("{}")
        FilmHooks.transmit = FilmHookSender::send
    }

    private fun message(kind: FilmHookKind) =
        FilmHookMessage(FilmHookEvent.START, seq = 1, kind = kind, id = "tmdb:603", positionS = 0, title = "The Matrix")

    @Test
    fun offByDefault() {
        assertFalse(FilmHookSettings().enabled)
        assertEquals(FilmHookSettings(), FilmHookSettingsRepository.state.value)
    }

    @Test
    fun setEnabledPersistsOnceAndLoadsBack() {
        var saved: String? = null
        var saves = 0
        FilmHookSettingsRepository.persist = { saved = it; saves++ }

        FilmHookSettingsRepository.setEnabled(true)
        assertEquals(1, saves)
        val payload = assertNotNull(saved)
        assertTrue(payload.contains("\"enabled\":true"), payload)

        FilmHookSettingsRepository.persist = null
        FilmHookSettingsRepository.load("{}")
        assertFalse(FilmHookSettingsRepository.state.value.enabled)
        FilmHookSettingsRepository.load(payload)
        assertTrue(FilmHookSettingsRepository.state.value.enabled)
    }

    @Test
    fun sendsNothingWhileOff() {
        assertFalse(FilmHooks.send(message(FilmHookKind.Film)))
        assertFalse(FilmHooks.send(message(FilmHookKind.Episode)))
        assertEquals(emptyList<String>(), sent)
    }

    @Test
    fun onSendsOneEncodedLineAndNothingForLive() {
        FilmHookSettingsRepository.setEnabled(true)
        assertFalse(FilmHooks.send(message(FilmHookKind.Live)))
        assertEquals(emptyList<String>(), sent)
        val film = message(FilmHookKind.Film)
        assertTrue(FilmHooks.send(film))
        assertEquals(listOf(film.encode()), sent)
    }
}
