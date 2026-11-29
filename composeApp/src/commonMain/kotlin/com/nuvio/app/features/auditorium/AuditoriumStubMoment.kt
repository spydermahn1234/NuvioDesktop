package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium ticket stubs, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import com.nuvio.app.features.player.PlayerLaunch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt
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
    theme: AuditoriumTheme,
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
        theme = theme,
    )
    if (!crowd) return
    val size: CrowdSize? = withTimeoutOrNull(STUB_SIZE_WAIT_MS) { snapshotFlow { crowdSize() }.first { it != null } }
    if (size != null) TicketStubsRepository.setSize(launchKey, size)
}

/** The moment's clock, kept per launch so it plays once however often the gate recomposes. */
private class StubMomentClock {
    var elapsedMs by mutableLongStateOf(0L)
}

/**
 * fork:auditorium stubs - the stub's moment over the hall: up in the lower right corner, torn, and away (~3 s), only
 * while [beforePreshow] (the doors or the opening) and only for a launch that made a stub. Never over the screen
 * ([TicketStubMomentRules.placement] at the frame's [camera]).
 */
@Composable
internal fun TicketStubMoment(launchKey: String, beforePreshow: Boolean, camera: Float) {
    val box by TicketStubsRepository.state.collectAsState()
    val stub = remember(box, launchKey) { TicketStubsRepository.stubFor(launchKey) }
    val clock = remember(launchKey) { StubMomentClock() }
    val hasStub = stub != null
    LaunchedEffect(launchKey, hasStub) {
        if (!hasStub) return@LaunchedEffect
        var start = -1L
        val from = clock.elapsedMs
        while (clock.elapsedMs < TicketStubMomentRules.TOTAL_MS) {
            withFrameNanos { now ->
                if (start < 0L) start = now
                clock.elapsedMs = from + (now - start) / 1_000_000L
            }
        }
    }
    if (stub == null || !beforePreshow) return
    val pose = TicketStubMomentRules.at(clock.elapsedMs)
    if (!pose.visible) return
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val viewW = with(density) { maxWidth.toPx() }
        val viewH = with(density) { maxHeight.toPx() }
        if (viewW <= 0f || viewH <= 0f) return@BoxWithConstraints
        val screen = AuditoriumRules.screenAt(camera, viewW, viewH)
        val rect = TicketStubMomentRules.placement(viewW, viewH, screen)
        if (rect.width < 40f) return@BoxWithConstraints
        val hidden = viewH - rect.y + rect.height * 0.3f
        val y = rect.y + (1f - pose.rise) * hidden
        Box(
            Modifier
                .offset { IntOffset(rect.x.roundToInt(), y.roundToInt()) }
                .size(width = with(density) { rect.width.toDp() }, height = with(density) { rect.height.toDp() }),
        ) {
            TicketStubArt(stub = stub, modifier = Modifier.fillMaxSize(), tear = pose.tear)
        }
    }
}
