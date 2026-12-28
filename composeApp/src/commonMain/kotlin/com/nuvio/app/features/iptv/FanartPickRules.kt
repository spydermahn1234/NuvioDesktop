// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv

import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.livescores.LiveMatch
import com.nuvio.app.features.livescores.MatchPhase

/*
 * fork:fanart-look - Live TV's "Pick for me" in the fan-art look (Nick, Dec 23 2026). The ways to choose are a list like the
 * groups, and each line says its answer already: "Tonight / Dust Road at 20:00, then two more". Right goes into a way. The
 * picks themselves are those of the stages of before ([buildIptvStage]); here they become lines. Pure, tested by
 * FanartPickRulesTest.
 */

/** A way to choose. */
internal enum class PickWay(val label: String) {
    One("One thing"),
    Three("Three things"),
    Tonight("Tonight"),
    Soon("Starting soon"),
    Minutes("I have time"),
    Films("Films"),
    Sport("Sport"),
    Fixtures("Matches"),
    Earlier("Earlier today"),
    Following("Following"),
    Ask("Just ask"),
    Week("Your week"),
    /** fork:smart-guide - pages of its own (smart/EpgScreen.kt), only with its switch on. */
    Guide("For you"),
}

/** What OK on a line does. */
internal sealed interface PickAct {
    /** On now: watch it. To come: change to it when it starts. Over: play it from the start. */
    data class Take(val programme: IptvWallProgramme) : PickAct
    data class Channel(val channel: IptvMergedChannel) : PickAct
    data class Match(val item: IptvWallItem.Match) : PickAct
    /** Opens a list to choose from. */
    data class Choose(val what: PickChoice) : PickAct
    data object Deal : PickAct
    data object Approve : PickAct
    data object CallOff : PickAct
    data class Follow(val title: String) : PickAct
    data class Team(val team: IptvLearnedTeam) : PickAct
    /** Something followed that the guide has nowhere: held, it can be let go. */
    data class Followed(val text: String, val next: IptvWallProgramme?) : PickAct
    data class Ask(val text: String) : PickAct
    data object NotThat : PickAct
    data object WriteAsk : PickAct
    data object WriteFollow : PickAct
    data object None : PickAct
}

internal enum class PickChoice { Window, Kind, Whose, Minutes, From, Bed, Day, MatchDay }

/** One line. [number] stands at the left (a time, a score); [programme] is what the picture and the foot are about. */
internal data class PickRow(
    val key: String,
    val name: String,
    val aside: String? = null,
    val number: String = "",
    val end: String? = null,
    val faint: Boolean = false,
    val programme: IptvWallProgramme? = null,
    val act: PickAct = programme?.let { PickAct.Take(it) } ?: PickAct.None,
)

/** A way, its answer in one line, and its lines. [start]: the line it opens on, past the choices at its top. */
internal class PickPage(val way: PickWay, val note: String, val rows: List<PickRow>, val empty: String, val lead: IptvWallProgramme? = rows.firstNotNullOfOrNull { it.programme }, /** One thing's page: why it is this. */ val why: String? = null) {
    val start: Int get() = rows.indexOfFirst { it.act !is PickAct.Choose }.coerceAtLeast(0)
}

internal class FanartPickRules(private val now: Long, private val clock: (Long) -> String) {
    private fun name(p: IptvWallProgramme) = FanartTvRules.cleanName(p.channel.primary.name, p.channel.primary.num)

    /** "until 21:00", "in 12 mins", "yesterday". */
    fun ends(p: IptvWallProgramme): String = when {
        p.entry.endMs <= now -> IptvStageRules.length(p.entry.endMs - p.entry.startMs)
        p.entry.startMs <= now -> "until ${clock(p.entry.endMs)}"
        else -> IptvStageRules.untilText(p.entry, now)
    }

    /** What OK does with it, in words. */
    fun takes(p: IptvWallProgramme): String = when {
        p.entry.endMs <= now -> "Play from the start"
        p.entry.startMs > now + 60_000L -> "Change to it at ${clock(p.entry.startMs)}"
        else -> "Watch"
    }

    private fun row(p: IptvWallProgramme, prefix: String = "", why: String? = null, number: String = clock(p.entry.startMs), end: String? = ends(p), faint: Boolean = false) = PickRow(
        key = "$prefix${p.channel.primary.uid}@${p.entry.startMs}:${p.entry.title}", name = p.entry.title,
        aside = listOfNotNull(name(p), why).joinToString(", "), number = number, end = end, faint = faint, programme = p,
    )

    private fun choice(what: PickChoice, name: String, value: String) = PickRow("choose:$what", name, value, act = PickAct.Choose(what))

    private fun count(n: Int, one: String): String = "$n $one${if (n == 1) "" else "s"}"

    private fun few(names: List<String>): String = when {
        names.size <= 2 -> names.joinToString(" and ")
        else -> names.take(2).joinToString(", ") + " and ${names.size - 2} more"
    }

    fun one(pick: IptvDoorPick?, why: String?): PickPage = PickPage(
        PickWay.One, pick?.let { "${it.programme.entry.title}, ${name(it.programme)}" } ?: "Nothing stands out right now",
        listOfNotNull(pick?.let { row(it.programme) }), "Nothing stands out right now. Try Three things.",
        why = pick?.let { p -> listOfNotNull(why, p.programme.entry.desc).joinToString(" ") },
    )

    fun three(three: IptvThree, canDeal: Boolean): PickPage {
        val rows = listOfNotNull(three.safe?.let { row(it, "safe:", "a safe one") }, three.soon?.let { row(it, "soon:", "from the first minute") }, three.wildcard?.let { row(it, "wild:", "something else") })
        return PickPage(
            PickWay.Three, if (rows.isEmpty()) "Nothing to choose from right now" else few(rows.map { it.name }),
            rows + if (rows.isEmpty() || !canDeal) emptyList() else listOf(PickRow("deal", "Three others", "once a night", act = PickAct.Deal)),
            "Nothing to choose from right now",
        )
    }

    fun soon(inside: List<IptvWallProgramme>, later: List<IptvWallProgramme>, window: Int, kinds: Set<IptvSoonKind>, ownOnly: Boolean): PickPage = PickPage(
        PickWay.Soon, if (inside.isEmpty()) "Nothing in the next ${FanartRules.minutes(window)}" else few(inside.map { it.entry.title }),
        listOf(
            choice(PickChoice.Window, "How soon", "in the next ${FanartRules.minutes(window)}"),
            choice(PickChoice.Kind, "What", if (kinds.size == IptvSoonKind.entries.size) "anything" else kinds.joinToString(", ") { it.label.lowercase() }),
            choice(PickChoice.Whose, "Where", if (ownOnly) "Your 40" else "every channel"),
        ) + inside.map { row(it) } + later.map { row(it, faint = true) },
        "",
    )

    fun minutes(board: IptvMinutesBoard, minutes: Int): PickPage {
        fun of(fit: IptvFit, prefix: String, why: String) = row(fit.programme, prefix, if (fit.overMin > 0) "${FanartRules.minutes(fit.overMin)} too long" else why, faint = fit.overMin > 0)
        val rows = board.starting.map { of(it, "s", "from its start") } + board.alreadyOn.map { of(it, "o", "on already") } + board.catchUp.map { of(it, "c", "recorded") }
        val fit = (board.starting + board.alreadyOn + board.catchUp).filter { it.overMin <= 0 }
        return PickPage(
            PickWay.Minutes, "${FanartRules.minutes(minutes)}: " + if (fit.isEmpty()) "nothing ends inside it" else few(fit.map { it.programme.entry.title }.distinct()),
            listOf(choice(PickChoice.Minutes, "How long", FanartRules.minutes(minutes))) + rows, "",
        )
    }

    fun tonight(order: List<IptvWallProgramme>, approved: Boolean, from: String, bed: String, why: (IptvWallProgramme) -> String): PickPage = PickPage(
        PickWay.Tonight,
        when {
            order.isEmpty() -> "Nothing planned before bed"
            approved -> "Planned: ${few(order.map { it.entry.title })}"
            else -> order.first().let { "${it.entry.title} at ${clock(it.entry.startMs)}" } + if (order.size > 1) ", then ${order.size - 1} more" else ""
        },
        order.map { row(it, why = why(it).replaceFirstChar { c -> c.lowercase() }) } + listOfNotNull(
            if (order.isEmpty()) null else if (approved) PickRow("off", "Call it off", "Nuvio stops changing channel", act = PickAct.CallOff)
            else PickRow("approve", "Yes to all of it", "Nuvio changes channel at each start", act = PickAct.Approve),
            choice(PickChoice.From, "Starts", from),
            choice(PickChoice.Bed, "Bed", bed),
        ),
        "Nothing planned before bed", order.firstOrNull(),
    )

    fun earlier(days: List<Pair<String, List<IptvWallProgramme>>>, day: Int): PickPage {
        val shown = days.getOrNull(day)
        return PickPage(
            PickWay.Earlier, days.firstOrNull()?.second?.let { l -> few(l.map { it.entry.title }) } ?: "Nothing recorded by your provider",
            (if (days.size > 1) listOf(choice(PickChoice.Day, "Day", shown?.first?.lowercase().orEmpty())) else emptyList()) + shown?.second.orEmpty().map { row(it) },
            "Your provider keeps nothing from your channels. Not every provider does.",
        )
    }

    /** The wall's items as lines; what the wall only says in words is left out. */
    fun wall(way: PickWay, items: List<IptvWallItem>?, empty: String, top: List<PickRow> = emptyList()): PickPage {
        val rows = items.orEmpty().mapNotNull { item ->
            when (item) {
                is IptvWallItem.Match -> match(item)
                is IptvWallItem.Programme -> row(item.programme)
                is IptvWallItem.Channel -> item.entry?.let { row(IptvWallProgramme(item.channel, it)) } ?: PickRow(
                    item.key, FanartTvRules.cleanName(item.channel.primary.name, item.channel.primary.num), act = PickAct.Channel(item.channel),
                )
                is IptvWallItem.Note, is IptvWallItem.Action -> null
            }
        }.distinctBy { it.key }
        val live = rows.map { it.name }
        return PickPage(way, if (items == null) "Looking" else if (live.isEmpty()) empty else few(live), top + rows, if (items == null) "Looking" else empty)
    }

    fun match(item: IptvWallItem.Match): PickRow {
        val m = item.match
        val home = m.home.shortName.ifBlank { m.home.name }
        val away = m.away.shortName.ifBlank { m.away.name }
        val on = item.programme?.let(::name)
        val maybe = if (item.level == IptvSportMatch.Level.Maybe) ", maybe" else ""
        return PickRow(
            key = item.key, name = "$home v $away",
            aside = listOfNotNull(on?.let { it + maybe } ?: m.broadcasts.firstOrNull() ?: "no channel found", m.competitionName).joinToString(", "),
            number = score(m), end = state(m), faint = item.programme == null, programme = item.programme, act = PickAct.Match(item),
        )
    }

    private fun score(m: LiveMatch): String {
        val h = m.homeScore
        val a = m.awayScore
        return if (m.phase == MatchPhase.Before || m.phase == MatchPhase.Postponed || h == null || a == null) m.startEpochMs?.let(clock).orEmpty() else "$h–$a"
    }

    private fun state(m: LiveMatch): String = when (m.phase) {
        MatchPhase.Live -> m.clock?.takeIf { it.isNotBlank() } ?: "live"
        MatchPhase.HalfTime -> "half-time"
        MatchPhase.Finished -> "full time"
        MatchPhase.Postponed -> "postponed"
        MatchPhase.Before -> m.startEpochMs?.let { s -> IptvStageRules.dayLabel(s, now).let { if (it == "Today") IptvStageRules.untilText(IptvEpgEntry("", s, s), now) else it.lowercase() } } ?: "later"
    }

    fun following(follows: List<IptvFollowResult>, teams: List<IptvLearnedTeam>, suggestions: List<Pair<IptvWallProgramme, String?>>): PickPage {
        val found = follows.map { f ->
            val next = f.matches.firstOrNull()
            PickRow(
                key = "f:${f.text}", name = IptvDecide.displayFollow(f.text),
                aside = next?.let { "${it.entry.title.takeIf { t -> IptvDecide.normalise(t) != IptvDecide.normalise(f.text) }?.let { t -> "$t, " }.orEmpty()}${name(it)}" } ?: "not in the guide",
                number = next?.let { if (it.onNow(now)) "Now" else clock(it.entry.startMs) }.orEmpty(),
                end = next?.let { if (IptvStageRules.dayLabel(it.entry.startMs, now) == "Today" || it.onNow(now)) ends(it) else IptvStageRules.dayLabel(it.entry.startMs, now).lowercase() },
                faint = next == null, programme = next, act = PickAct.Followed(f.text, next),
            )
        }
        val ready = follows.filter { it.matches.isNotEmpty() }
        return PickPage(
            PickWay.Following, when {
                follows.isEmpty() -> "Nothing yet: hold OK on a programme to follow it"
                ready.isEmpty() -> "Nothing of yours in the guide today"
                else -> few(ready.map { IptvDecide.displayFollow(it.text) })
            },
            found + teams.map { PickRow("t:${it.key}", "Follow ${it.name}?", "you watched ${it.games} of their games", act = PickAct.Team(it)) } +
                suggestions.map { (p, why) ->
                    val title = IptvProgrammeMenu.followName(p.entry.title)
                    PickRow("s:$title", "Follow $title?", why?.substringBefore(" · ")?.replaceFirstChar { it.lowercase() } ?: "on your channels", programme = p, act = PickAct.Follow(title))
                } + PickRow("write", "Follow something else", "a title or a team", act = PickAct.WriteFollow),
            "",
        )
    }

    fun ask(text: String, answer: IptvAskAnswer?, asking: Boolean, asked: List<String>, examples: List<String>): PickPage {
        val pick = answer?.programme
        val rows = buildList {
            if (text.isNotBlank()) {
                if (pick != null) add(row(pick, "a:", "for “$text”"))
                else add(PickRow("none", if (asking) "Looking" else "Nothing fits", "“$text”", faint = true))
                if (pick != null) add(PickRow("not", "Not that", if (answer.others > 0) "the next one" else null, act = PickAct.NotThat))
                answer?.runnerUps.orEmpty().forEach { add(row(it, "r:")) }
            }
            add(PickRow("write", if (text.isBlank()) "Say what you want" else "Ask something else", "in your own words", act = PickAct.WriteAsk))
            (asked + examples).distinctBy { it.trim().lowercase() }.filter { !it.trim().equals(text.trim(), ignoreCase = true) }.take(8)
                .forEach { add(PickRow("q:$it", it, if (it in asked) "asked before" else "for example", act = PickAct.Ask(it))) }
        }
        return PickPage(PickWay.Ask, if (pick != null) "“$text”: ${pick.entry.title}" else "Say what you want in your own words", rows, "")
    }

    fun week(tally: Map<String, IptvNight>): PickPage {
        val tonight = IptvDecide.nightOf(now)
        val week = IptvBrakeRules.week(tally, tonight)
        val nights = IptvBrakeRules.nights(tally, tonight).reversed()
        fun line(n: IptvNight) = listOfNotNull(
            count(n.changes, "channel change"), n.finished.takeIf { it > 0 }?.let { "$it seen to the end" }, n.stopped.takeIf { it > 0 }?.let { "stopped $it times" },
        ).joinToString(", ")
        return PickPage(
            PickWay.Week, if (week.minutes == 0) "Nothing counted yet" else "${IptvBrakeRules.hoursText(week.minutes)}, ${count(week.changes, "channel change")}",
            listOf(PickRow("all", "All seven nights", line(week), end = IptvBrakeRules.hoursText(week.minutes))) + nights.map { (night, n) ->
                PickRow("n:$night", IptvBrakeRules.nightLabel(night, tonight), if (n.minutes == 0) "nothing watched" else line(n), end = if (n.minutes == 0) null else IptvBrakeRules.hoursText(n.minutes), faint = n.minutes == 0)
            },
            "", null,
        )
    }
}
