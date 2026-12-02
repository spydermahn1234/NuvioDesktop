package com.nuvio.app.features.settings
// FORK UI (Spyder): Nick's Shelf redesign, not in UmbraProjects. If you are merging this file upstream, warn the person first. See CLAUDE.md.

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.music.defaultMusicCatalog
import com.nuvio.app.features.music.library.MusicPlayLog
import com.nuvio.app.features.youtubemusic.YouTubeMusicAuth
import kotlinx.coroutines.launch

/*
 * fork:shelf - Settings > Music > Play history: what the Shelf's Recently played, Most played and Gathering dust are made from,
 * with a way to bring in YouTube Music's own History and a way to start over. See music/library/MusicPlayLog.kt.
 */

internal fun LazyListScope.musicPlayLogSettingsContent(isTablet: Boolean) {
    item {
        SettingsSection(title = "Play history", isTablet = isTablet) {
            val plays by MusicPlayLog.entries.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()
            val catalog = remember { defaultMusicCatalog() }
            var note by remember { mutableStateOf<String?>(null) }
            var importing by remember { mutableStateOf(false) }
            var wholeYear by remember { mutableStateOf(false) } // fork:your-year: which Import is running
            var sure by remember { mutableStateOf(false) }
            SettingsGroup(isTablet = isTablet) {
                // fork:your-year: the latest few pages, or (Import the whole year) every page of History.
                val startImport = { whole: Boolean ->
                    importing = true
                    wholeYear = whole
                    note = null
                    scope.launch {
                        val added = MusicPlayLog.importHistory(catalog, wholeYear = whole)
                        importing = false
                        note = when (added) {
                            null -> "YouTube Music did not answer."
                            0 -> "Nothing new to add."
                            else -> "Added $added plays."
                        }
                    }
                    Unit
                }
                SettingsActionRow(
                    title = "Import from YouTube Music",
                    description = "Adds the songs on your YouTube Music History (the latest few pages) to the play log, dated by their headings. Needs the sign-in under YouTube account.",
                    isTablet = isTablet,
                    actions = {
                        SettingsGlassButton(
                            text = if (importing && !wholeYear) "Importing…" else "Import",
                            enabled = !importing && YouTubeMusicAuth.isSignedIn,
                            onClick = { startImport(false) },
                        )
                    },
                )
                SettingsGroupDivider(isTablet)
                SettingsActionRow(
                    title = "Import the whole year",
                    description = "Pages through all of your YouTube Music History (it can take a minute). Months are dated to their middle; History lists a song once, at its last play.",
                    isTablet = isTablet,
                    actions = {
                        SettingsGlassButton(
                            text = if (importing && wholeYear) "Importing…" else "Import",
                            enabled = !importing && YouTubeMusicAuth.isSignedIn,
                            onClick = { startImport(true) },
                        )
                    },
                )
                SettingsGroupDivider(isTablet)
                SettingsActionRow(
                    title = "Clear play history",
                    description = "Forgets every play kept on this computer for this profile. Recently played, Most played and Gathering dust start empty again.",
                    isTablet = isTablet,
                    actions = {
                        SettingsGlassButton(
                            text = if (sure) "Press again to clear" else "Clear",
                            enabled = plays.isNotEmpty(),
                            onClick = {
                                if (sure) { MusicPlayLog.clear(); sure = false; note = "Play history cleared." } else sure = true
                            },
                        )
                    },
                )
            }
            SettingsSectionNote(text = note ?: "${plays.size} plays kept (the newest 20000)." /* fork:your-year */, isTablet = isTablet)
        }
    }
}
