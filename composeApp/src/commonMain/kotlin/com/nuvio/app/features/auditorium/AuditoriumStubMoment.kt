package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium ticket stubs, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.runtime.snapshotFlow
import com.nuvio.app.features.player.PlayerLaunch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock

/** How long the gate waits for the crowd to be chosen before leaving the stub without a size. */
private const val STUB_SIZE_WAIT_MS = 15_000L

/**
 * fork:auditorium stubs - from the gate, as the hall's first stage starts: records [launchKey]'s stub (once; the
 * repository ignores a re-entry), then gives it the crowd's size once [crowdSize] knows it. Nothing with the setting off.
 */
internal suspend fun recordHallStub(
    launchKey: String,
    launch: PlayerLaunch,
    crowd: Boolean,
    crowdSize: () -> CrowdSize?,
) {
    if (!AuditoriumSettingsRepository.state.value.stubs) return
    TicketStubsRepository.record(
        launchKey = launchKey,
        filmId = launch.parentMetaId,
        title = launch.title,
        year = launch.releaseYear,
        posterUrl = launch.poster,
        backdropUrl = launch.background,
        atMs = Clock.System.now().toEpochMilliseconds(),
    )
    if (!crowd) return
    val size: CrowdSize? = withTimeoutOrNull(STUB_SIZE_WAIT_MS) { snapshotFlow { crowdSize() }.first { it != null } }
    if (size != null) TicketStubsRepository.setSize(launchKey, size)
}
