// FORK (Spyder): fork:smart-guide, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.smart

import com.nuvio.app.features.iptv.FanartTvRules
import com.nuvio.app.features.iptv.IptvCatchup
import com.nuvio.app.features.iptv.IptvChannelKind
import com.nuvio.app.features.iptv.IptvChannelNow
import com.nuvio.app.features.iptv.IptvEpgEntry
import com.nuvio.app.features.iptv.IptvGuideText
import com.nuvio.app.features.iptv.IptvLineupRules
import com.nuvio.app.features.iptv.IptvMergedChannel
import com.nuvio.app.features.iptv.IptvOnNow
import com.nuvio.app.features.iptv.IptvPlaylist
import com.nuvio.app.features.iptv.IptvProgrammeKind
import com.nuvio.app.features.iptv.IptvSettings
import com.nuvio.app.features.iptv.IptvSportLinks
import com.nuvio.app.features.iptv.IptvSportMatch
import com.nuvio.app.features.iptv.IptvTriageRules
import com.nuvio.app.features.iptv.IptvUsuals
import com.nuvio.app.features.iptv.IptvWallProgramme
import com.nuvio.app.features.iptv.keeps
import com.nuvio.app.features.library.LibraryItem
import com.nuvio.app.features.livescores.LiveMatch

/** The whole guide as [Airing]s, past and to come. [guided]: there is a guide at all. */
internal class EpgIndex(val past: List<Airing>, val ahead: List<Airing>, val guided: Boolean) {
    private val keys: Map<String, Airing> = (past + ahead).associateBy { it.key }
    private val same: Map<String, List<Airing>> = (past + ahead).filter { it.contentId != null }.groupBy { it.contentId!! }
    fun at(key: String): Airing? = keys[key]
    /** Every showing of the very same thing. */
    fun same(a: Airing): List<Airing> = a.contentId?.let { same[it] }.orEmpty()
}

/** fork:smart-guide - what the app knows, as the rules want it. Reads only. Run off the screen's thread. */
internal object EpgSources {
    private val documentary = Regex("""\b(documentar(y|ies)|docuseries)\b""", RegexOption.IGNORE_CASE)
    private val year = Regex("""\b(19|20)\d{2}\b""")

    /** The films on the watchlist whose year is known. A series there says no episode, so nothing certain can be said of it. */
    fun watchlist(items: List<LibraryItem>): Set<String> = items.filter { it.type == "movie" }
        .mapNotNullTo(HashSet()) { i -> EpgRules.contentId(i.name, film = true, year = i.releaseInfo?.let { year.find(it)?.value?.toIntOrNull() }, episode = null) }

    /** [merged] has no hidden and no thrown out channels any more. [matches]: those of the teams that are followed. */
    fun index(
        playlist: IptvPlaylist, categories: Map<String, String>, merged: List<IptvMergedChannel>, lineup: List<IptvMergedChannel>, settings: IptvSettings,
        kept: Set<String>?, matches: List<LiveMatch>, interests: Set<String>, guide: (IptvMergedChannel) -> List<IptvEpgEntry>, now: Long,
    ): EpgIndex {
        val prefix = "${playlist.id}:"
        val favourites = settings.favourites.toHashSet()
        val usualRefs = IptvUsuals.rank(settings.plays.filter { it.ref.startsWith(prefix) }, now).take(USUAL).toHashSet()
        val mine = lineup.mapTo(HashSet()) { it.primary.uid }
        val wanted = EpgTopic.entries.filter { it.id in interests }
        val known = HashMap<String, Set<String>>()
        val none = emptySet<String>()
        var guided = false
        val past = ArrayList<Airing>()
        val ahead = ArrayList<Airing>()
        val sport = ArrayList<IptvWallProgramme>()
        for (ch in merged) {
            val category = categories[ch.primary.categoryId].orEmpty()
            val kind = IptvTriageRules.kindOf(category)
            if (kind == IptvChannelKind.Adult || IptvLineupRules.isSeparatorChannel(ch.primary.name)) continue
            val favourite = ch.sources.any { prefix + it.key in favourites }
            val usual = ch.sources.any { prefix + it.key in usualRefs }
            val own = favourite || usual || ch.primary.uid in mine
            if (!own && (!kept.keeps(ch) || IptvGuideText.fillerChannel(ch.primary.name, category) != null)) continue
            val name = FanartTvRules.cleanName(ch.primary.name, ch.primary.num)
            val days = IptvCatchup.source(playlist, ch)?.archiveDays ?: 0
            for (entry in guide(ch)) {
                if (entry.endMs <= entry.startMs || entry.title.isBlank() || IptvGuideText.isShopping(entry.title)) continue
                guided = true
                val over = entry.endMs <= now
                if (over && entry.startMs < now - BEHIND) continue
                val programme = IptvWallProgramme(ch, entry)
                val film = IptvOnNow.isFilm(entry, IptvChannelNow(ch, emptyList(), category))
                val what = when {
                    film -> EpgKind.Film
                    entry.kind == IptvProgrammeKind.SPORT -> EpgKind.Sport
                    entry.kind == IptvProgrammeKind.NEWS -> EpgKind.News
                    entry.kind == IptvProgrammeKind.KIDS -> EpgKind.Kids
                    kind == IptvChannelKind.Documentaries || documentary.containsMatchIn(entry.title) || entry.desc?.let(documentary::containsMatchIn) == true -> EpgKind.Documentary
                    else -> null
                }
                val topics = if (wanted.isEmpty()) none else known.getOrPut(entry.title + "\u0001" + entry.desc.orEmpty() + (if (what == EpgKind.Sport) "\u0002" else "")) {
                    val text = entry.title + " " + entry.desc.orEmpty()
                    wanted.filter { it.isAbout(text) || it == EpgTopic.Sport && what == EpgKind.Sport }.mapTo(HashSet()) { it.id }.ifEmpty { none }
                }
                if (!over && matches.isNotEmpty()) sport += programme
                (if (over) past else ahead) += Airing(
                    title = entry.title, channelKey = ch.primary.key, channel = name, startMs = entry.startMs, endMs = entry.endMs, kind = what,
                    desc = entry.desc, episode = entry.episode, contentId = EpgRules.contentId(entry.title, film, entry.year, entry.episode), topics = topics,
                    favourite = favourite, usual = usual, fresh = entry.isNew || entry.isLive,
                    replay = over && days > 0 && IptvCatchup.available(playlist, ch, entry, now), keptDays = days, programme = programme,
                )
            }
        }
        // Followed: a series by its whole name, a team by a match of its own that the guide names both sides of.
        val follows = settings.follows.mapTo(HashSet()) { EpgRules.name(it) }
        val live = HashSet<String>()
        for (match in matches) {
            val start = match.startEpochMs ?: continue
            val label = IptvSportLinks.matchLabel(match)
            IptvSportMatch.candidatesFor(match, sport.filter { it.entry.startMs < start + HOUR && it.entry.endMs > start }, now)
                .filter { it.level == IptvSportMatch.Level.Showing && !EpgRules.otherTeam(it.programme.entry.title, label) }
                .forEach { live += "${it.programme.channel.primary.key}@${it.programme.entry.startMs}" }
        }
        fun marked(a: Airing): Airing = when {
            a.key in live -> a.copy(followed = true, fresh = true, kind = EpgKind.Sport)
            a.name in follows -> a.copy(followed = true)
            else -> a
        }
        return EpgIndex(past.map(::marked), ahead.map(::marked), guided)
    }

    private const val USUAL = 8
    private const val HOUR = 60 * MIN
    private const val BEHIND = 8 * 24 * HOUR
}

/** What the pages show, worked out at once so that going from one to the next is instant. */
internal class EpgView(
    val ask: EpgAsk, val index: EpgIndex, val forYou: List<Airing>, val known: Boolean, val soon: List<Airing>, val documentaries: List<Airing>, val beyond: List<Airing>,
    val watchlist: List<Airing>, val week: List<EpgDay>, val missed: List<Airing>, val later: List<Airing>, val change: EpgChange?,
) {
    companion object {
        fun of(index: EpgIndex, ask: EpgAsk, zone: java.time.ZoneId, week: EpgKindFilter, plan: EpgPlan?): EpgView {
            // One that ended since the guide was read is in neither place.
            val open = index.ahead.filter { it.endMs > ask.now }
            val (three, known) = EpgRules.forYou(open, ask)
            return EpgView(
                ask, index, three, known, EpgRules.soon(open, ask), EpgRules.beyond(open, ask, { it.kind == EpgKind.Documentary }), EpgRules.beyond(open, ask, { true }),
                EpgRules.watchlist(open, ask), EpgRules.week(open, ask, zone, week::takes), EpgRules.missed(index.past + index.ahead.filter { it.endMs <= ask.now }, open, ask),
                EpgRules.later(open, ask), plan?.let { EpgPlanner.change(it, index.ahead, ask.now) },
            )
        }
    }
}

/** What the week shows. */
internal enum class EpgKindFilter(val label: String) {
    Everything("Everything"), Favourites("Your favourites"), Films("Films"), Documentaries("Documentaries"), Sport("Sport"), Followed("What you follow");

    fun takes(a: Airing): Boolean = when (this) {
        Everything -> true
        Favourites -> a.favourite
        Films -> a.kind == EpgKind.Film
        Documentaries -> a.kind == EpgKind.Documentary
        Sport -> a.kind == EpgKind.Sport
        Followed -> a.followed
    }
}
