package com.nuvio.app.features.preroll
// FORK (Spyder): fork:catch-up, not in UmbraProjects. See CLAUDE.md.

import co.touchlab.kermit.Logger
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.playbackEpisodeNumber
import com.nuvio.app.features.details.playbackSeasonNumber
import com.nuvio.app.features.discover.AiOneSubmission
import com.nuvio.app.features.discover.AiSingleRequest
import com.nuvio.app.features.discover.DiscoverAiClient
import com.nuvio.app.features.discover.DiscoverAiException
import com.nuvio.app.features.discover.DiscoverAiPromptText
import com.nuvio.app.features.discover.DiscoverAiProvider
import com.nuvio.app.features.discover.DiscoverAiSettings
import com.nuvio.app.features.discover.DiscoverAiSettingsRepository
import com.nuvio.app.features.library.LibraryClock
import com.nuvio.app.features.player.PlayerLaunch
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.settings.ThemeSettingsRepository
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.TimeSource

/** Where a deck came from, for the log and the tests. */
internal enum class CatchUpFrom { Cache, Request, Overview }

/**
 * The race for the first two seconds, apart from everything it races for: [plan] is asked again just before anything is shown, and
 * an answer to another boundary than that is not shown.
 */
internal class CatchUpRace(
    private val scope: CoroutineScope,
    private val plan: suspend () -> CatchUpPlan?,
    private val cached: (CatchUpPlan) -> CatchUpPicks?,
    /** Starts or joins the launch's one request; null when there is none to be had. */
    private val request: (CatchUpPlan) -> kotlinx.coroutines.Deferred<CatchUpPicks?>?,
) {
    /** The deck within [budgetMs] of now, or null: the episode starts. */
    suspend fun run(budgetMs: Long): Pair<CatchUpDeck, CatchUpFrom>? {
        var first: CatchUpPlan? = null
        // Each in a job of its own: what blocks a thread must not hold the clock up.
        val picks = withTimeoutOrNull(budgetMs) {
            val asked = scope.async { runCatching { plan() }.getOrNull() }.await() ?: return@withTimeoutOrNull null
            first = asked
            cached(asked)?.let { it to CatchUpFrom.Cache } ?: request(asked)?.await()?.let { it to CatchUpFrom.Request }
        }
        val before = first ?: return null
        // The details are here by now, so this does not wait for anything.
        val now = withTimeoutOrNull(RECHECK_MS) { scope.async { runCatching { plan() }.getOrNull() }.await() } ?: return null
        val held = picks?.takeIf { now.digest == before.digest && now.episode == before.episode && now.season == before.season }
        val deck = CatchUpRules.deck(now, held?.first)
        if (deck.memories.isEmpty()) return null
        return deck to (held?.second ?: CatchUpFrom.Overview)
    }

    private companion object {
        const val RECHECK_MS = 250L
    }
}

/**
 * The recap on the ChatGPT plan, and with no AI at all: only sentences the add-on wrote about episodes that were watched. The plan
 * picks among them. The other services keep [PreviouslyOnRepository]'s cards.
 */
internal object CatchUpRepository {
    private val log = Logger.withTag("CatchUp")
    private const val HOUR_MS = 3_600_000L

    /** From the gate to the first card or the episode, whatever has to be found. */
    const val BUDGET_MS = 2_000L

    private val workScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val submissions = AiOneSubmission<CatchUpPicks>(workScope)

    /** Another service that was chosen and set up keeps the recap it had. */
    fun takes(settings: DiscoverAiSettings = DiscoverAiSettingsRepository.snapshot()): Boolean =
        settings.provider == DiscoverAiProvider.ChatGpt || !settings.isConfigured

    private fun planFor(meta: MetaDetails, launch: PlayerLaunch): CatchUpPlan? {
        val season = launch.seasonNumber ?: return null
        val episode = launch.episodeNumber ?: return null
        if (!PreshowSettings.previouslyOnEnabled.value) return null
        val main = meta.videos.mapNotNull { video ->
            val s = video.playbackSeasonNumber() ?: return@mapNotNull null
            val e = video.playbackEpisodeNumber() ?: return@mapNotNull null
            video to (s to e)
        }
        val watchedAt = main.associate { (video, at) -> video.id to WatchedRepository.watchedAtEpochMs(launch.parentMetaId, launch.parentMetaType, at.first, at.second) }
        val episodes = main.map { (video, at) ->
            CatchUpEpisode(id = video.id, season = at.first, episode = at.second, released = video.released, overview = video.overview, completed = watchedAt[video.id] != null)
        }
        val resume = isResumeLaunch(launch)
        // As before: a resume counts from when this episode was last played, a start from the last watched one before it.
        val from = if (resume) {
            launch.videoId?.let { WatchProgressRepository.progressForVideo(it)?.lastUpdatedEpochMs }
        } else {
            main.filter { (video, at) -> watchedAt[video.id] != null && at.first >= 1 && (at.first < season || at.first == season && at.second < episode) }
                .maxWithOrNull(compareBy({ it.second.first }, { it.second.second }))?.let { watchedAt[it.first.id] }
        }
        return CatchUpRules.plan(
            episodes = episodes,
            roles = meta.cast.mapNotNull { it.role },
            season = season,
            episode = episode,
            today = CurrentDateProvider.todayIsoDate(),
            resume = resume,
            breakFromMs = from,
            nowMs = LibraryClock.nowEpochMs(),
            breakOnly = PreshowSettings.previouslyOnBreakOnly.value,
            gapMs = PreshowSettings.previouslyOnBreakHours.value * HOUR_MS,
        )
    }

    /** What to show before [launch], or null to start it. Takes [BUDGET_MS] at the most; at most one request per [launchKey]. */
    suspend fun deckFor(launchKey: String, launch: PlayerLaunch): CatchUpDeck? {
        val began = TimeSource.Monotonic.markNow()
        val settings = DiscoverAiSettingsRepository.snapshot()
        val profile = ProfileRepository.activeProfileId
        val language = ThemeSettingsRepository.selectedAppLanguage.value.code
        fun key(plan: CatchUpPlan) = CatchUpRules.cacheKey(profile, launch.parentMetaId, plan, settings.effectiveModel, language)
        val found = CatchUpRace(
            scope = workScope,
            plan = {
                val meta = MetaDetailsRepository.peekAny(launch.parentMetaType, launch.parentMetaId)
                    ?: MetaDetailsRepository.fetch(launch.parentMetaType, launch.parentMetaId)
                if (ProfileRepository.activeProfileId != profile) null else meta?.let { planFor(it, launch) }
            },
            cached = { plan -> if (settings.isConfigured) TriviaCache.get(key(plan))?.catchUp else null },
            request = { plan ->
                if (!settings.isConfigured) null
                else submissions.begin(launchKey, key(plan), wanted = { sameAsker(settings, profile) }) { single -> pick(settings, plan, key(plan), single) }
            },
        ).run(BUDGET_MS)
        log.i {
            if (found == null) "catch-up S${launch.seasonNumber}E${launch.episodeNumber}: nothing to show after ${began.elapsedNow().inWholeMilliseconds} ms"
            else "catch-up S${launch.seasonNumber}E${launch.episodeNumber}: ${found.first.memories.size} memories, ${found.first.characters.size} characters, from ${found.second.name.lowercase()} in ${began.elapsedNow().inWholeMilliseconds} ms"
        }
        return found?.first
    }

    /** The gate has gone: a request that is not on its way yet stays here. One that is goes into the cache for this same boundary. */
    fun leave(launchKey: String) = submissions.leave(launchKey)

    private fun sameAsker(settings: DiscoverAiSettings, profile: Int): Boolean {
        val now = DiscoverAiSettingsRepository.snapshot()
        return PreshowSettings.previouslyOnEnabled.value && now.isConfigured && now.provider == settings.provider &&
            now.chatGptAccount == settings.chatGptAccount && now.effectiveModel == settings.effectiveModel && ProfileRepository.activeProfileId == profile
    }

    private suspend fun pick(settings: DiscoverAiSettings, plan: CatchUpPlan, key: String, single: AiSingleRequest): CatchUpPicks? {
        val prompt: DiscoverAiPromptText = CatchUpRules.prompt(plan)
        val outcome = DiscoverAiClient.complete(settings, prompt, single = single)
        val text = outcome.getOrNull()
        if (text == null) {
            log.w { "catch-up: no answer (${outcome.exceptionOrNull()?.let { (it as? DiscoverAiException)?.error?.let { e -> e::class.simpleName } ?: it::class.simpleName }}), sent=${single.sent}" }
            return null
        }
        val picks = CatchUpRules.parse(text, plan)
        log.i { "catch-up: ${picks?.memories?.size ?: 0} memories and ${picks?.characters?.size ?: 0} characters picked from ${plan.evidence.size} sentences" }
        if (picks != null) {
            TriviaCache.put(key, TriviaCacheEntry(builtAtEpochMs = System.currentTimeMillis(), model = settings.effectiveModel, mode = "catch_up", catchUp = picks))
        }
        return picks
    }
}
