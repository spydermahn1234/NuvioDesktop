package com.nuvio.app.features.calendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.type
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.mdblist.MdbListCalendarRepository
import com.nuvio.app.features.simkl.SimklCalendarRepository
import com.nuvio.app.features.tracking.CalendarSource
import com.nuvio.app.features.tracking.CalendarSourceRepository
import com.nuvio.app.features.tracking.TrackingProviderRegistry
import com.nuvio.app.features.tracking.resolveCalendarSource
import com.nuvio.app.features.trakt.TraktCalendarEntry
import com.nuvio.app.features.trakt.TraktCalendarRepository
import com.nuvio.app.features.trakt.TraktPlatformClock
import com.nuvio.app.features.trakt.addMonth
import com.nuvio.app.features.trakt.epochMsToUtcDate
import com.nuvio.app.features.watched.WatchedRepository
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.calendar_connect_mdblist
import nuvio.composeapp.generated.resources.calendar_connect_trakt
import nuvio.composeapp.generated.resources.calendar_load_failed
import org.jetbrains.compose.resources.stringResource
import nuvio.composeapp.generated.resources.*

/** The calendar: which source it reads, and the months it asks for. FanartCalendar.kt draws it. */
@Composable
fun CalendarScreen(
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onItemClick: ((TraktCalendarEntry) -> Unit)? = null,
) {
    val selectedCalendarSource by remember {
        CalendarSourceRepository.ensureLoaded()
        CalendarSourceRepository.uiState
    }.collectAsStateWithLifecycle()
    val connectedProviderIds by TrackingProviderRegistry.connectedProviderIds
        .collectAsStateWithLifecycle()
    val calendarSource = remember(selectedCalendarSource, connectedProviderIds) {
        resolveCalendarSource(selectedCalendarSource) { providerId ->
            providerId in connectedProviderIds
        }
    }
    val uiState by remember(calendarSource) {
        when (calendarSource) {
            CalendarSource.MDBLIST -> {
                MdbListCalendarRepository.ensureLoaded()
                MdbListCalendarRepository.uiState
            }
            CalendarSource.SIMKL -> {
                SimklCalendarRepository.ensureLoaded()
                SimklCalendarRepository.uiState
            }
            CalendarSource.TRAKT -> {
                TraktCalendarRepository.ensureLoaded()
                TraktCalendarRepository.uiState
            }
            CalendarSource.NUVIO -> {
                NuvioCalendarRepository.ensureLoaded()
                NuvioCalendarRepository.uiState
            }
        }
    }.collectAsStateWithLifecycle()
    val watchedState by WatchedRepository.uiState.collectAsStateWithLifecycle()

    // UTC "today", consistent with how the repository buckets entries.
    val today = remember(uiState.hasLoaded) { epochMsToUtcDate(TraktPlatformClock.nowEpochMs()) }
    val todayKey = remember(today) { dateKey(today.year, today.month, today.day) }

    var monthOffset by rememberSaveable { mutableIntStateOf(0) }
    val displayed = remember(today.year, today.month, monthOffset) {
        addMonth(today.year, today.month, monthOffset)
    }
    val displayYear = displayed.first
    val displayMonth = displayed.second
    val isWatched: (TraktCalendarEntry) -> Boolean = remember(watchedState.watchedKeys) {
        { entry ->
            if (entry.type == "movie") {
                WatchedRepository.isWatched(id = entry.contentId, type = "movie")
            } else {
                entry.seasonNumber != null && entry.episodeNumber != null &&
                    WatchedRepository.isWatched(
                        id = entry.contentId,
                        type = entry.type,
                        season = entry.seasonNumber,
                        episode = entry.episodeNumber,
                    )
            }
        }
    }

    // Page months in on demand so the user can go arbitrarily far forward/back.
    LaunchedEffect(displayYear, displayMonth, calendarSource) {
        when (calendarSource) {
            CalendarSource.MDBLIST ->
                MdbListCalendarRepository.ensureMonthsAround(displayYear, displayMonth)
            CalendarSource.SIMKL ->
                SimklCalendarRepository.ensureMonthsAround(displayYear, displayMonth)
            CalendarSource.TRAKT ->
                TraktCalendarRepository.ensureMonthsAround(displayYear, displayMonth)
            CalendarSource.NUVIO ->
                NuvioCalendarRepository.ensureMonthsAround(displayYear, displayMonth)
        }
    }

    // fork:fanart-look - the days as rows of the look's own page (FanartCalendar.kt).
    FanartCalendar(
        byDate = uiState.entriesByDate,
        today = todayKey,
        note = when {
            !uiState.isAuthenticated && uiState.hasLoaded -> when (calendarSource) {
                CalendarSource.MDBLIST -> stringResource(Res.string.calendar_connect_mdblist)
                CalendarSource.SIMKL -> stringResource(Res.string.calendar_connect_your_simkl_account_to_see)
                else -> stringResource(Res.string.calendar_connect_trakt)
            }
            uiState.isLoading || !uiState.hasLoaded -> "Loading"
            uiState.errorMessage != null -> stringResource(Res.string.calendar_load_failed)
            else -> "Nothing of yours is on the way"
        },
        isWatched = isWatched,
        // The fetch above follows the month shown.
        onMonth = { y, m -> monthOffset = (y - today.year) * 12 + (m - today.month) },
        onBack = { onBack?.invoke() },
        onOpen = { onItemClick?.invoke(it) },
        onPosterLongClick = null,
        modifier = modifier,
    )
}

/**
 * The local clock time of an airing ("21:00"), or null when the source gave no real time —
 * a bare date, or a midnight placeholder in the source's own offset.
 */
internal fun calendarAirTimeLabel(airAt: String?): String? {
    val raw = airAt?.trim()?.takeIf { 'T' in it } ?: return null
    if (raw.substringAfter('T').startsWith("00:00:00")) return null
    val instant = runCatching { java.time.OffsetDateTime.parse(raw).toInstant() }
        .recoverCatching { java.time.Instant.parse(raw) }
        .getOrNull() ?: return null
    return java.time.format.DateTimeFormatter.ofPattern("HH:mm")
        .withZone(java.time.ZoneId.systemDefault())
        .format(instant)
}

private fun dateKey(year: Int, month: Int, day: Int): String {
    val mm = if (month < 10) "0$month" else "$month"
    val dd = if (day < 10) "0$day" else "$day"
    return "${year.toString().padStart(4, '0')}-$mm-$dd"
}
