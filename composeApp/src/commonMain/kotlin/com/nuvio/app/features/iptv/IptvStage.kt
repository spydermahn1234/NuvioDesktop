package com.nuvio.app.features.iptv

import com.nuvio.app.features.home.fanart.FanartRules
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.serialization.Serializable

/** fork:live-tv-stage - one line asked on Just ask. */
@Serializable
data class IptvAsked(val text: String, val at: Long)

/**
 * fork:live-tv-stage (Settings -> Live TV -> Stage): Live TV as full-screen stages, one decision each, laid out as the
 * mockups ("Nuvio Live TV: Less to choose"): a centred heading, a strip of the stages, then two equal side panels round
 * a centre, or three equal columns. Nothing moves or resizes with what is in it. Pure rules here, tested by
 * IptvStageTest; the screen is IptvStageScreen.kt.
 */
enum class IptvStage(val label: String) {
    /** fork:live-tv-front-door - the front door: one pick, favourites and scores. First, and where Live TV opens. */
    Door("Home"),
    /** fork:live-tv-consolidate - the channel list's Sport, Sports fixtures and Films sections, drawn by the wall. */
    Sport("Sport"),
    Fixtures("Fixtures"),
    Films("Films"),
    Three("Three things"),
    Soon("Starting soon"),
    Minutes("I have time"),
    Order("Tonight"),
    Earlier("Earlier today"),
    Following("Following"),
    Ask("Just ask"),
    Lineup("Your 40"),
    /** fork:live-tv-brakes - the honest tally; on the strip only with Brakes on. */
    Week("Your week"),
    /** fork:live-tv-views - the extra ways to see everything, each on the strip only when switched on in Settings. */
    Map("Map"),
    Mosaic("For you now"),
    River("River"),
    Wall("Picture wall"),
    Grid("Tonight grid"),
    Dial("Dial"),
}

/** What the departure board can be narrowed to. */
enum class IptvSoonKind(val label: String) { Films("Films"), Sport("Sport"), Other("Everything else") }

object IptvStageRules {
    val SOON_WINDOWS = listOf(15, 30, 60)
    private const val MINUTE = 60_000L

    fun soonKind(entry: IptvEpgEntry): IptvSoonKind = when (entry.kind) {
        IptvProgrammeKind.FILM -> IptvSoonKind.Films
        IptvProgrammeKind.SPORT -> IptvSoonKind.Sport
        else -> IptvSoonKind.Other
    }

    /**
     * The departure board: programmes that have not begun, starting inside [windowMin], of the [kinds] asked, on the
     * lineup when [lineupOnly]. Second: up to [later] more from past the window, shown dimmed so the board never looks
     * empty when something good is just outside it.
     */
    fun departures(
        upcoming: List<IptvWallProgramme>,
        now: Long,
        windowMin: Int,
        kinds: Set<IptvSoonKind>,
        lineupOnly: Boolean,
        lineupUids: Set<Int>,
        later: Int = 4,
    ): Pair<List<IptvWallProgramme>, List<IptvWallProgramme>> {
        val wanted = upcoming.asSequence()
            .filter { it.entry.startMs > now }
            .filter { soonKind(it.entry) in kinds }
            .filter { !lineupOnly || lineupUids.isEmpty() || it.channel.primary.uid in lineupUids }
            .sortedWith(compareBy({ it.entry.startMs }, { it.channel.primary.name }))
            .toList()
        val limit = now + windowMin * MINUTE
        return wanted.filter { it.entry.startMs <= limit } to wanted.filter { it.entry.startMs > limit }.take(later)
    }

    fun clock(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(ms).atZone(zone).let { "%02d:%02d".format(it.hour, it.minute) }

    /** "55 min", "1h 55m". */
    fun length(ms: Long): String {
        val minutes = (ms / MINUTE).toInt().coerceAtLeast(0)
        return FanartRules.minutes(minutes)
    }

    /** "Today", "Yesterday", then the weekday. */
    fun dayLabel(ms: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val day = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return when (day) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            today.plusDays(1) -> "Tomorrow"
            else -> day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.UK)
        }
    }

    /** "Sat 22:20". */
    fun weekLabel(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val at = Instant.ofEpochMilli(ms).atZone(zone)
        return at.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.UK) + " " + clock(ms, zone)
    }

    /** Programmes grouped by the day they were shown, today first, best first inside a day (the order given). */
    fun byDay(list: List<IptvWallProgramme>, now: Long, zone: ZoneId = ZoneId.systemDefault()): List<Pair<String, List<IptvWallProgramme>>> =
        list.groupBy { Instant.ofEpochMilli(it.entry.startMs).atZone(zone).toLocalDate() }
            .entries.sortedByDescending { it.key }
            .map { (_, items) -> dayLabel(items.first().entry.startMs, now, zone) to items }

    /** Where a followed thing was found: "on now, Sky Sports F1", "tonight 20:00 on BBC One", "Saturday 22:20 on BBC One". */
    fun foundText(p: IptvWallProgramme, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val channel = p.channel.primary.name
        if (p.onNow(now)) return "on now, $channel"
        val day = dayLabel(p.entry.startMs, now, zone)
        val whenText = if (day == "Today") "tonight ${clock(p.entry.startMs, zone)}" else "$day ${clock(p.entry.startMs, zone)}"
        return "$whenText on $channel"
    }

    /** "On now", "in 2 min", "in 3 h", "in 2 days". */
    fun untilText(entry: IptvEpgEntry, now: Long): String {
        if (entry.startMs <= now) return "On now"
        val minutes = (entry.startMs - now + MINUTE - 1) / MINUTE
        return when {
            minutes < 60 -> "in ${FanartRules.minutes(minutes.toInt())}"
            minutes < 24 * 60 -> "in ${minutes / 60} h"
            else -> "in ${minutes / (24 * 60)} days"
        }
    }
}
