package com.nuvio.app.features.calendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.fanart.FanartPageRules
import com.nuvio.app.features.home.fanart.FanartRowsPage
import com.nuvio.app.features.trakt.TraktCalendarEntry

/*
 * fork:fanart-look - the calendar as days: a day is a row of the look's own page (FanartRowsPage.kt). Left and Right go
 * from one day with something in it to the next, Up and Down through what is out that day. It opens on today.
 */
internal object FanartCalendarRules {
    private val DAYS = arrayOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    private val MONTHS = arrayOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

    /** "Today", "Tomorrow", "Yesterday", "Friday" inside the coming week, then "Friday 8 January". */
    fun day(key: String, today: String): String {
        val date = runCatching { java.time.LocalDate.parse(key) }.getOrNull() ?: return key
        val now = java.time.LocalDate.parse(today)
        val name = DAYS[date.dayOfWeek.value % 7]
        return when (val away = now.until(date, java.time.temporal.ChronoUnit.DAYS)) {
            0L -> "Today"
            1L -> "Tomorrow"
            -1L -> "Yesterday"
            in 2L..6L -> name
            else -> "$name ${date.dayOfMonth} ${MONTHS[date.monthValue - 1]}" + if (away !in -180L..300L) " ${date.year}" else ""
        }
    }

    /** One line for each show or film of a day: the show's episodes that day together, by the time they are on. */
    fun titles(entries: List<TraktCalendarEntry>): List<List<TraktCalendarEntry>> = entries
        .distinctBy { listOf(it.contentId, it.type, it.seasonNumber, it.episodeNumber) }
        .groupBy { it.type to it.contentId }.values
        .map { g -> g.sortedWith(compareBy({ it.seasonNumber ?: 0 }, { it.episodeNumber ?: 0 })) }
        .sortedWith(compareBy({ it.first().airAt ?: "~" }, { it.first().title }))

    /** "S2 E5" or "S2 E1 to E8", "21:00", "Finale", "Watched". */
    fun facts(group: List<TraktCalendarEntry>, watched: Boolean, time: (String?) -> String?): List<String> {
        val first = group.first()
        val last = group.last()
        val which = when {
            first.seasonNumber == null || first.episodeNumber == null -> if (first.type == "movie") "Film" else null
            group.size == 1 -> "S${first.seasonNumber} E${first.episodeNumber}"
            first.seasonNumber == last.seasonNumber -> "S${first.seasonNumber} E${first.episodeNumber} to E${last.episodeNumber}"
            else -> "${group.size} episodes"
        }
        return listOfNotNull(which, time(first.airAt), "Finale".takeIf { group.any { it.isFinale } }, "Watched".takeIf { watched })
    }

    fun rows(byDate: Map<String, List<TraktCalendarEntry>>, today: String): List<HomeCatalogSection> =
        byDate.entries.filter { it.value.isNotEmpty() }.sortedBy { it.key }.map { (key, entries) ->
            FanartPageRules.row(
                key, day(key, today),
                titles(entries).map { g ->
                    val e = g.first()
                    MetaPreview(id = e.contentId, type = e.type, name = e.title, poster = e.posterUrl, description = g.singleOrNull()?.episodeTitle)
                },
            )
        }

    /** The first day from [today] on that has something; else the last one there is. */
    fun start(rows: List<HomeCatalogSection>, today: String): String? = (rows.firstOrNull { it.key >= today } ?: rows.lastOrNull())?.key
}

@Composable
internal fun FanartCalendar(
    byDate: Map<String, List<TraktCalendarEntry>>,
    today: String,
    note: String,
    isWatched: (TraktCalendarEntry) -> Boolean,
    onMonth: (year: Int, month: Int) -> Unit,
    onBack: () -> Unit,
    onOpen: (TraktCalendarEntry) -> Unit,
    onPosterLongClick: ((MetaPreview) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val rows = remember(byDate, today) { FanartCalendarRules.rows(byDate, today) }
    FanartRowsPage(
        key = "calendar",
        title = "Calendar",
        rows = rows,
        note = note,
        onBack = onBack,
        onPosterClick = { item -> byDate.values.asSequence().flatten().firstOrNull { it.contentId == item.id && it.type == item.type }?.let(onOpen) },
        onPosterLongClick = onPosterLongClick,
        modifier = modifier,
        startRow = FanartCalendarRules.start(rows, today),
        wraps = false,
        facts = { day, item ->
            val group = byDate[day].orEmpty().filter { it.contentId == item.id && it.type == item.type }
            if (group.isEmpty()) emptyList()
            else FanartCalendarRules.facts(FanartCalendarRules.titles(group).first(), group.all(isWatched), ::calendarAirTimeLabel)
        },
        // The months around the day in focus are fetched, so going on always finds more.
        onRow = { day -> day.split('-').let { p -> onMonth(p[0].toInt(), p[1].toInt()) } },
    )
}
