package com.nuvio.app.features.player
// FORK (Spyder): "You know this face", not in UmbraProjects. See CLAUDE.md.

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import com.nuvio.app.features.seenpeople.SeenPeople
import com.nuvio.app.features.seenpeople.SeenPeopleSettingsRepository
import com.nuvio.app.features.tmdb.TmdbService
import com.nuvio.app.features.watched.WatchedRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** The film's own start comes first; nobody asks who somebody is in its first seconds. */
private const val SEEN_PEOPLE_AFTER_MS = 5_000L

/**
 * fork:seen-people - looks up, once the film is running, which of your titles each person on Who is this is in, one after
 * the other, so that the lines are there before the page is opened. Nothing runs with the switch off.
 */
@Composable
internal fun PlayerScreenRuntime.BindSeenPeopleEffect() {
    val settings by SeenPeopleSettingsRepository.state.collectAsState()
    if (!settings.enabled || isIptvPlayback || isYouTubeVideoPlayback || isProviderDiagnosticVideoPlayback) return
    val runtime = this
    val people = playerMetaCast
    LaunchedEffect(parentMetaType, parentMetaId, people) {
        runtime.playerSeenLines = emptyMap()
        if (people.isEmpty()) return@LaunchedEffect
        val media = TmdbService.normalizeMediaType(parentMetaType)
        if (media != "movie" && media != "tv") return@LaunchedEffect
        snapshotFlow { runtime.playbackSnapshot.durationMs }.first { it > 0L }
        delay(SEEN_PEOPLE_AFTER_MS)
        withContext(Dispatchers.Default) {
            WatchedRepository.ensureLoaded()
            val playing = TmdbService.ensureTmdbId(parentMetaId, media)?.toIntOrNull() ?: return@withContext
            val seen = SeenPeople.seenTitles()
            people.filter { it.name.isNotBlank() }.take(PauseOverlayCastLimit).forEach { person ->
                val line = try {
                    SeenPeople.line(person, playing, media == "tv", seen)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (line != null) runtime.playerSeenLines += person.name to line
            }
        }
    }
}
