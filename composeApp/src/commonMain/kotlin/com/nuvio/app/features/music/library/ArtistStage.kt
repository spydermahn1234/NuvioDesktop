package com.nuvio.app.features.music.library
// FORK UI (Spyder): Nick's artist page redesign, not in UmbraProjects. If you are merging this file upstream, warn the person first. See CLAUDE.md.

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException

/*
 * fork:artist-stage - the redesigned artist page (Music settings, "New artist page"), built like the new album page.
 *
 *  - The hero fills the first screen: the artist's photo, darkened, with the logo, the facts, the stats in words, the genres
 *    and a row of labelled buttons, Play Essentials first.
 *  - Moving down scrolls the hero away to three panels as tall as the window: about the artist (or the song the keyboard is
 *    on in Essentials), the lens tabs in the middle (Essentials, Discography), and the library side with Similar taste.
 *
 * Panel sizes depend on the window only, never on what they hold. All play / dialog / Add logic that the old page has stays
 * in MusicArtistScreen; this draws, reports taps, and plays the Essentials queue itself.
 */

// region hero

// endregion

// region side panels

/** The artist's Wikipedia opening, asked once per name per session (a miss is kept too, so it is not asked again). */
internal object StageWikipedia {
    private val kept = HashMap<String, String?>()

    fun peek(name: String): String? = kept[name.lowercase()]

    suspend fun load(name: String): String? {
        val key = name.lowercase()
        if (kept.containsKey(key)) return kept[key]
        val text = try {
            WikipediaClient.artistText(name)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            return null // offline: asked again next time
        }?.takeIf(::looksLikeMusicianText)
        kept[key] = text
        return text
    }
}

// endregion

// region centre

// endregion

// region more menu

// endregion
