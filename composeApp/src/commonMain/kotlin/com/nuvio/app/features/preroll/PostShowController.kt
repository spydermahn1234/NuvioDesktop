package com.nuvio.app.features.preroll

import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import co.touchlab.kermit.Logger
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.player.skip.SkipInterval
import com.nuvio.app.features.profiles.ProfileRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * The post-show for the film now playing. One instance for the app, because a single player is on
 * screen at a time.
 *
 * The common player publishes *what is playing* ([setFilm]); the platform surface feeds in *where
 * playback is* ([onTick]) and *what was pressed* ([press]). Everything that decides anything lives
 * in [PostShowTracker] and [PostShowView.press], which are tested; this class only holds state and
 * starts the request.
 */
object PostShowController {
    private val log = Logger.withTag("PostShow")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** The film being played: its identity for the request, its title for the screen, and its credits markers. */
    data class Film(
        val type: String,
        val id: String,
        val title: String,
        val intervals: List<SkipInterval>,
        val scope: PostShowScope = PostShowScope.Film,
    )

    private val tracker = PostShowTracker()

    /** fork:film-guide - which showing this is. An answer for an earlier one is not shown and takes no keys. */
    private var session = 0L
    private var profile = 0

    /** fork:film-guide - the credits have run out under the cards. */
    var ended by mutableStateOf(false)
        private set

    /** fork:film-guide - whether something follows this film by itself (App.kt sets it for the player's route). */
    var whatNext: (() -> Boolean)? = null

    /** fork:film-guide - null while no player can show a clip and leave no trace, see [FilmReplayHost]. */
    var replayHost: FilmReplayHost? by mutableStateOf(null)
    private var nowPlaying by mutableStateOf<Film?>(null)
    private var job: Job? = null

    /** The cards have been shown, closed or abandoned for this playback; they will not come back. */
    private var spent by mutableStateOf(false)

    /** True from the moment the cards are requested until they are closed (the video stays full size while loading). */
    private var loading by mutableStateOf(false)

    var pack by mutableStateOf<PostShowPack?>(null)
        private set
    var questions by mutableStateOf<List<ShuffledQuestion>>(emptyList())
        private set
    var view by mutableStateOf(PostShowView(PreShowStage.Finished))
        private set

    /** The cards are up: the video belongs in the corner box. */
    val active: State<Boolean> = derivedStateOf { pack != null }

    /**
     * The cards are loading or up. While true the player does not act on the file ending (exit,
     * autoplay, playlist advance): the cards run on past the last frame and the player carries on
     * once they close.
     */
    val showing: Boolean get() = loading || pack != null

    val title: String get() = nowPlaying?.title.orEmpty()

    /** fork:film-guide - the film's picture as its page has it; nothing is looked up for it. */
    val art: String? get() = nowPlaying?.let { MetaDetailsRepository.peekAny(it.type, it.id)?.background }

    /** The cards are about a season or series finale, not a film. */
    val isFinale: Boolean get() = nowPlaying?.scope.let { it != null && it != PostShowScope.Film }

    /**
     * A finale's cards are still to come this playback. While true the player holds back the
     * next-episode card and autoplay, which would otherwise carry the viewer off the screen just as
     * the cards are due. Clears when the cards close or fail, and the player carries on as usual.
     */
    val pending: Boolean
        get() = nowPlaying?.let { it.scope != PostShowScope.Film && !spent && PostShowRepository.isReady(it.scope) } == true

    fun setFilm(value: Film?) {
        nowPlaying = value
    }

    /** fork:film-guide - the player's screen goes: what was not sent for this film yet stays unsent. */
    fun leavePlayer() {
        nowPlaying?.takeIf { it.scope == PostShowScope.Film }?.let { PostShowRepository.leave(it.id) }
        setFilm(null)
    }

    /** A new playback attempt, or the player leaving. Forgets everything. */
    fun reset() {
        clear()
        spent = false
        ended = false
        tracker.reset()
    }

    fun onTick(positionMs: Long, durationMs: Long) {
        if (showing && profile != ProfileRepository.activeProfileId) return close()
        val current = nowPlaying ?: return
        if (!PreshowSettings.postShowEnabled.value) return
        tracker.onTick(positionMs, durationMs, current.intervals, showing = loading || pack != null).forEach {
            when (it) {
                PostShowSignal.Prefetch -> PostShowRepository.prefetchFor(current.type, current.id, current.scope)
                PostShowSignal.Start -> start(current)
                PostShowSignal.Stop -> close()
            }
        }
    }

    private fun start(current: Film) {
        if (!PostShowRepository.isReady(current.scope)) {
            spent = true
            return
        }
        loading = true
        ended = false
        profile = ProfileRepository.activeProfileId
        val mine = ++session
        job?.cancel()
        job = scope.launch {
            val result = PostShowRepository.packFor(current.type, current.id, current.scope)
            val ready = result.getOrNull()?.takeUnless { it.isEmpty }
            // Closed (or reset) while the request was out: the answer is cached, but nobody wants it now.
            if (!loading || mine != session) return@launch
            if (ready == null) {
                log.i { "post-show ${current.title}: nothing to show (${result.exceptionOrNull()})" }
                loading = false
                spent = true
                return@launch
            }
            show(ready)
        }
    }

    internal fun show(value: PostShowPack) {
        val asked = value.askableQuestions()
        questions = asked
        view = PostShowView(initialPreShowStage(value.cards.size, asked.size))
        if (view.stage == PreShowStage.Finished) {
            loading = false
            return
        }
        pack = value
        log.i { "post-show shown: ${value.cards.size} cards, ${asked.size} questions" }
    }

    fun close() {
        clear()
        spent = true
    }

    private fun clear() {
        if (view.guide?.previewing == true) replayHost?.stop()
        session++
        job?.cancel()
        job = null
        loading = false
        pack = null
        view = PostShowView(PreShowStage.Finished)
    }

    /** fork:film-guide - the file is over; the player holds its end while the cards are up ([showing]), so a page stays readable. */
    fun onEnded() {
        if (pack != null) ended = true
    }

    /** What the card in sight offers besides itself. */
    val doors: List<GuideDoor>
        get() {
            val shown = pack ?: return emptyList()
            val card = (view.stage as? PreShowStage.Slide)?.let { shown.cards.getOrNull(it.index) } ?: return emptyList()
            return if (isFinale) emptyList() else FilmGuideRules.offers(shown.cards, card, shown.guide)
        }

    fun guideContext(): GuideContext? = pack?.guide?.let { guide ->
        GuideContext(guide, ended = ended, whatNext = ended && whatNext?.invoke() == true, replay = { id -> replayHost?.clipFor(id) != null })
    }

    /** A word of a card, clicked. */
    fun open(door: GuideDoor) {
        val at = doors.indexOf(door)
        if (at >= 0 && view.guide == null) view = view.copy(door = at, guide = door.opened())
    }

    /** A word at the foot of a page, clicked. */
    fun act(action: GuideAction) {
        val open = view.guide ?: return
        val context = guideContext() ?: return
        follow(GuideViewRules.act(open.copy(focus = action), action, context), open)
    }

    private fun follow(step: GuideStep, open: GuideView) {
        when (step) {
            is GuideStep.Stay -> view = view.copy(guide = step.view)
            GuideStep.Up -> view = view.copy(guide = open.parent)
            GuideStep.Leave -> close()
            is GuideStep.Replay -> replay(step.itemId, open)
            GuideStep.StopReplay -> {
                replayHost?.stop()
                view = view.copy(guide = open.copy(previewing = false))
            }
        }
    }

    private fun replay(itemId: String, open: GuideView) {
        val host = replayHost ?: return
        val clip = host.clipFor(itemId) ?: return
        val mine = session
        view = view.copy(guide = open.copy(previewing = true))
        val over = {
            // Once, and only on the page it was started from.
            if (mine == session && view.guide?.previewing == true) view = view.copy(guide = open.copy(previewing = false))
        }
        if (!host.play(clip, over)) over()
    }

    fun press(code: Int) {
        PostShowKey.fromCode(code)?.let(::press)
    }

    fun press(key: PostShowKey) {
        val shown = pack ?: return
        view.guide?.let { open ->
            guideContext()?.let { return follow(GuideViewRules.press(open, key, it), open) }
        }
        if (key == PostShowKey.Back) {
            close()
            return
        }
        val stage = view.stage
        val options = (stage as? PreShowStage.Question)?.let { questions.getOrNull(it.index)?.options?.size } ?: 0
        view = view.press(key, shown.cards.size, questions.size, options, doors)
        if (view.stage == PreShowStage.Finished) close()
    }

    /** The card's reading time is up: same as pressing Right. */
    fun autoAdvance() {
        if (!view.waits) press(PostShowKey.Right)
    }
}
