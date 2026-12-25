package com.nuvio.app.features.iptv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.selectionTextColor
import com.nuvio.app.features.livescores.LiveMatch
import com.nuvio.app.features.livescores.LiveScoreEngine
import com.nuvio.app.features.tmdb.TmdbService
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * fork:live-tv-on-now - what IptvOnNow.kt works out, drawn in the Live TV tab's own glass: the wall of tiles
 * (live sport with scores, films, the usual channels) and the page a film or a recorded programme opens, with
 * Start from the beginning. IptvScreen owns the highlight and the keys; these only draw and report clicks.
 */

/** The guide's programmes for a merged channel: the first copy the guide knows. */
internal fun iptvGuideEntries(playlist: IptvPlaylist, channel: IptvMergedChannel): List<IptvEpgEntry> =
    channel.sources.firstNotNullOfOrNull { source -> IptvEpgRepository.guideEntries(playlist, source).takeIf { it.isNotEmpty() } }.orEmpty()

/** fork:live-tv-sports-hub - Fix Channel for a match on [playlist]: the pinned channels and the uids it is not on. */
internal fun iptvSportFix(
    playlist: IptvPlaylist,
    settings: IptvSettings,
    byRef: Map<String, IptvMergedChannel>,
): (LiveMatch) -> Pair<List<IptvMergedChannel>, Set<Int>> = fix@{ match ->
    if (settings.sportLinks.isEmpty()) return@fix emptyList<IptvMergedChannel>() to emptySet()
    val pinned = IptvSportLinks.pinned(settings.sportLinks, match, playlist.id).mapNotNull { byRef[IptvRepository.channelRef(playlist.id, it)] }
    val excluded = IptvSportLinks.excluded(settings.sportLinks, match, playlist.id)
        .mapNotNullTo(HashSet()) { byRef[IptvRepository.channelRef(playlist.id, it)]?.primary?.uid }
    pinned to excluded
}

/** The wall for [playlist], from the guide as it stands; pure once the guide and the settings are read. */
internal fun buildIptvWall(
    playlist: IptvPlaylist,
    content: IptvPlaylistContent,
    merged: List<IptvMergedChannel>,
    settings: IptvSettings,
    matches: List<LiveMatch>,
    now: Long,
    /** fork:live-tv-triage - the categories the triage kept; null = all. The viewer's own channels are never left out. */
    shownCategories: Set<String>? = null,
    /** fork:live-tv-evening - the typed line of Just ask and how many answers "Not that" has passed. */
    ask: String = "",
    askSkips: Int = 0,
): IptvWallModel {
    val categoryNames = content.categoryNames
    val channels = merged.mapNotNull { channel ->
        if (!shownCategories.keeps(channel)) return@mapNotNull null
        val around = iptvGuideEntries(playlist, channel).filter { it.endMs > now - 5 * 60_000L && it.startMs < now + 12 * 3_600_000L }
        if (around.isEmpty()) null else IptvChannelNow(channel, around, categoryNames[channel.primary.categoryId].orEmpty())
    }
    val byRef = HashMap<String, IptvMergedChannel>()
    merged.forEach { channel -> channel.sources.forEach { byRef[IptvRepository.channelRef(playlist.id, it.key)] = channel } }
    val prefix = IptvRepository.channelRef(playlist.id, "")
    // What is usually on at this hour, then the starred channels, then the last ones watched.
    val likely = IptvUsuals.rank(settings.plays.filter { it.ref.startsWith(prefix) }, now) + settings.favourites + settings.recents
    val usuals = likely.asSequence().mapNotNull { byRef[it] }.distinctBy { it.primary.uid }.take(8).toList()
    // fork:live-tv-departure - the board looks at the lineup's channels when there is one, else at every channel.
    val soon = if (settings.departure) {
        val lineupKeys = settings.lineup[playlist.id]?.toHashSet()?.takeIf { settings.lineupOn && it.isNotEmpty() }
        IptvDeparture.buckets(channels, now, only = lineupKeys?.let { keys -> { channel: IptvMergedChannel -> channel.sources.any { it.key in keys } } })
    } else {
        emptyList()
    }
    // fork:live-tv-decide - the four "decide for me" sections, built from the lineup (or the usual channels) and the guide.
    val sections = if (settings.decide) {
        val lineupKeys = settings.lineup[playlist.id]?.toHashSet()?.takeIf { settings.lineupOn && it.isNotEmpty() }
        val inLineup: ((IptvMergedChannel) -> Boolean)? = lineupKeys?.let { keys -> { channel: IptvMergedChannel -> channel.sources.any { it.key in keys } } }
        val own = if (lineupKeys != null) merged.filter { inLineup!!(it) } else (usuals + (settings.favourites + settings.recents).mapNotNull { byRef[it] }).distinctBy { it.primary.uid }
        val past = own.flatMap { channel ->
            iptvGuideEntries(playlist, channel).filter { it.endMs <= now && it.startMs >= now - 24 * 3_600_000L }.map { IptvWallProgramme(channel, it) }
        }.filter { IptvCatchup.available(playlist, it.channel, it.entry, now) }
        val night = IptvDecide.nightOf(now)
        val three = IptvDecide.three(channels, usuals, inLineup, now, IptvDecide.rotationFor(settings.shuffle, night))
        val board = IptvDecide.minutes(channels, past, now, settings.minutes)
        val ahead = if (settings.follows.isEmpty()) emptyList() else merged.flatMap { channel ->
            iptvGuideEntries(playlist, channel).filter { it.endMs > now }.map { IptvWallProgramme(channel, it) }
        }
        IptvDecide.sections(
            three = three,
            board = board,
            minutes = settings.minutes,
            canReshuffle = IptvDecide.canReshuffle(settings.shuffle, night),
            earlier = IptvDecide.earlier(past, settings.follows, now),
            followResults = IptvDecide.follows(settings.follows, ahead, inLineup),
        )
    } else {
        emptyMap()
    }
    // fork:live-tv-evening - Tonight's running order and Just ask, over the lineup (or the usual channels).
    val evening = if (settings.evening) {
        val lineupKeys = settings.lineup[playlist.id]?.toHashSet()?.takeIf { settings.lineupOn && it.isNotEmpty() }
        val ownUids = (usuals + (settings.favourites + settings.recents).mapNotNull { byRef[it] }).map { it.primary.uid }.toHashSet()
        fun allowed(channel: IptvMergedChannel): Boolean =
            if (lineupKeys != null) channel.sources.any { it.key in lineupKeys } else channel.primary.uid in ownUids
        val guide = channels.filter { allowed(it.channel) }.flatMap { on -> on.entries.map { IptvWallProgramme(on.channel, it) } }
        val usualKeys = usuals.map { it.primary.key }.toHashSet()
        val bedMs = IptvRunningOrder.bedtimeMs(now, com.nuvio.app.features.tonight.TonightSettingsRepository.state.value.bedMinuteOfDay)
        val slots = IptvRunningOrder.build(guide, settings.follows, usualKeys, now, bedMs)
        val answer = if (ask.isBlank()) null else IptvAsk.answer(ask, guide, settings.follows, usualKeys, now, askSkips)
        mapOf(
            IptvRunningOrder.SECTION to IptvEveningRows.order(slots, IptvRunningOrder.approved(playlist.id, slots, settings.reminders), bedMs),
            IptvAsk.SECTION to IptvEveningRows.ask(ask, answer),
        )
    } else {
        emptyMap()
    }
    return IptvWall.build(
        channels, matches, usuals, now, soon, sections + evening,
        fix = iptvSportFix(playlist, settings, byRef),
        names = if (matches.isEmpty()) null else IptvSportMatch.ChannelNames.of(merged),
    )
}

/**
 * The wall's model, rebuilt off the UI thread when the guide, the scores or the viewer's lists change, and every
 * couple of minutes as programmes start and end. Null until the first one is ready.
 */
@Composable
internal fun rememberIptvWall(
    playlist: IptvPlaylist,
    content: IptvPlaylistContent?,
    merged: List<IptvMergedChannel>?,
    settings: IptvSettings,
    now: Long,
    guideVersion: Int,
    shownCategories: Set<String>? = null,
    ask: String = "",
    askSkips: Int = 0,
): IptvWallModel? {
    val matches by LiveScoreEngine.followed.collectAsStateWithLifecycle()
    val tick = now / 120_000L
    // What the wall is built from, less the clock, the guide and the scores: a wall built from the same answers a
    // few minutes ago is shown on return while the fresh one is built.
    val answers = listOf(
        playlist.id, shownCategories, settings.plays.size, settings.favourites, settings.recents, settings.departure,
        settings.lineup[playlist.id], settings.decide, settings.minutes, settings.shuffle, settings.follows,
        settings.evening, settings.reminders.size, ask, askSkips,
    )
    val model = produceState(
        remember { merged?.let { IptvWallCache.recent(answers, it, System.currentTimeMillis()) } },
        playlist.id, merged, guideVersion, tick, matches, settings.plays.size, settings.favourites, settings.recents, shownCategories,
        settings.departure, settings.lineup[playlist.id],
        settings.decide, settings.minutes, settings.shuffle, settings.follows,
        settings.evening, settings.reminders.size, ask, askSkips,
    ) {
        value = if (content == null || merged == null) {
            null
        } else {
            withContext(Dispatchers.Default) { buildIptvWall(playlist, content, merged, settings, matches, System.currentTimeMillis(), shownCategories, ask, askSkips) }
                .also { IptvWallCache.put(answers, merged, it) }
        }
    }
    return model.value
}

/**
 * The last wall built, so coming back to the Sport or Films stage (or On Now) shows it on the first frame instead of
 * "Reading the guide..." while a fresh one is built. Cleared with the stage cache when idle Live TV is released.
 */
internal object IptvWallCache {
    private class Entry(val answers: List<Any?>, val merged: List<IptvMergedChannel>, val value: IptvWallModel, val builtAt: Long)

    @Volatile
    private var entry: Entry? = null

    fun recent(answers: List<Any?>, merged: List<IptvMergedChannel>, now: Long): IptvWallModel? {
        val current = entry ?: return null
        return current.value.takeIf {
            current.merged === merged && current.answers == answers && now - current.builtAt <= IptvStageModelCache.STALE_SHOWN_MS
        }
    }

    fun put(answers: List<Any?>, merged: List<IptvMergedChannel>, value: IptvWallModel) {
        entry = Entry(answers, merged, value, System.currentTimeMillis())
    }

    fun clear() {
        entry = null
    }
}

/** Film artwork and blurb from TMDB by title; nothing without a TMDB key, and the card then shows the channel's logo. */
internal object IptvFilmArt {
    data class Art(val poster: String?, val backdrop: String?, val overview: String?, val year: String?, val title: String? = null)

    private val none = Art(null, null, null, null, null)
    private val found = ConcurrentHashMap<String, Art>()

    private fun key(title: String, year: Int? = null): String =
        "${IptvOnNow.filmQuery(title).first.lowercase()}:${year ?: ""}"

    /** What is already known, without a request. */
    fun peek(title: String, year: Int? = null): Art? = found[key(title, year)]?.takeIf { it !== none }

    suspend fun find(title: String, yearHint: Int? = null): Art? {
        val (query, titleYear) = IptvOnNow.filmQuery(title)
        val year = yearHint ?: titleYear
        val key = key(title, year)
        found[key]?.let { return it.takeIf { art -> art !== none } }
        if (query.isBlank()) return null
        val wanted = IptvDecide.normalise(query)
        val wantedCompact = wanted.replace(" ", "")
        val results = try {
            withContext(Dispatchers.Default) {
                val primary = TmdbService.searchTitles(query, mediaType = "movie", year = year)
                if (primary.isNotEmpty() || year == null) primary else TmdbService.searchTitles(query, mediaType = "movie", year = null)
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            return null // not remembered: the next look may have a connection
        }
        val matching = results.filter { r ->
            listOfNotNull(r.title, r.originalTitle).any { raw ->
                val norm = IptvDecide.normalise(raw)
                norm == wanted || norm.replace(" ", "") == wantedCompact
            }
        }
        val pool = matching.ifEmpty { results }
        val best = pool.sortedWith(
            compareBy<com.nuvio.app.features.tmdb.TmdbSearchResult> { r ->
                val ry = r.releaseDate?.take(4)?.toIntOrNull()
                when {
                    year == null || ry == null -> 1
                    ry == year -> 0
                    kotlin.math.abs(ry - year) == 1 -> 1
                    else -> 2
                }
            }.thenByDescending { it.popularity }.thenByDescending { it.voteCount },
        ).firstOrNull()
        val art = if (best == null) {
            none
        } else {
            Art(
                poster = best.posterPath?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w342$it" },
                backdrop = best.backdropPath?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w780$it" },
                overview = best.overview?.takeIf { it.isNotBlank() },
                year = best.releaseDate?.take(4)?.takeIf { it.length == 4 },
                title = best.title?.takeIf { it.isNotBlank() },
            )
        }
        found[key] = art
        return art.takeIf { it !== none }
    }
}

@Composable
internal fun ProgressLine(progress: Float, height: Dp = 3.dp) {
    val tokens = MaterialTheme.nuvio
    val fraction = progress.coerceIn(0f, 1f)
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.14f)),
    ) {
        if (fraction > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction)
                    .clip(shape)
                    .background(tokens.colors.accent),
            )
        }
    }
}
