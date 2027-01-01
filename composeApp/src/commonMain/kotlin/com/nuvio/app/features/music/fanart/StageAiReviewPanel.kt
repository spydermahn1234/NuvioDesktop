package com.nuvio.app.features.music.fanart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.features.discover.AiSingleRequest
import com.nuvio.app.features.discover.ChatGptPlan
import com.nuvio.app.features.discover.DiscoverAiClient
import com.nuvio.app.features.discover.DiscoverAiProvider
import com.nuvio.app.features.discover.DiscoverAiSettings
import com.nuvio.app.features.discover.DiscoverAiPromptText
import com.nuvio.app.features.discover.DiscoverAiSettingsRepository
import com.nuvio.app.features.profiles.ProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** The existing ChatGPT transport is the production dependency; tests can supply a completed response without a network. */
internal class StageAiReviewDependencies(
    val settings: () -> DiscoverAiSettings = DiscoverAiSettingsRepository::snapshot,
    val profile: () -> Int = { ProfileRepository.activeProfileId },
    val accountRevision: (Int) -> Int = ChatGptPlan::signInsOf,
    val contextRevision: () -> Int = { ChatGptPlan.changes },
    val cooldown: (DiscoverAiSettings) -> Int = DiscoverAiClient::rateLimitedForSeconds,
    val clock: () -> Long = System::currentTimeMillis,
    val send: suspend (DiscoverAiSettings, DiscoverAiPromptText, AiSingleRequest) -> Result<String> =
        { settings, prompt, one -> DiscoverAiClient.complete(settings, prompt, webSearch = false, single = one) },
    val cache: StageAiReviewCache = stageAiReviewBook,
    val coachOwner: () -> StageCoachOwner? = { StageCoachOwner.current() },
    val coachStore: StageCoachRepository = stageCoachRepository,
)

internal class StageAiReviewSession(private val scope: CoroutineScope, private val deps: StageAiReviewDependencies = StageAiReviewDependencies()) {
    var capture: (() -> StageAiReviewRules.Shot?)? = null
    var shot by mutableStateOf<StageAiReviewRules.Shot?>(null)
        private set
    var advice by mutableStateOf<StageAiReviewRules.Advice?>(null)
        private set
    var message by mutableStateOf("")
        private set
    var waiting by mutableStateOf(false)
        private set
    var coaching by mutableStateOf<StageCoachRules.History?>(null)
        private set
    var coachMessage by mutableStateOf("")
        private set
    var coachBusy by mutableStateOf(false)
        private set
    var coachApplied by mutableStateOf(false)
        private set
    private data class Approval(val owner: StageCoachOwner, val profile: Int, val revision: Int, val context: Int,
                                val account: String?, val model: String, val shot: StageAiReviewRules.Shot,
                                val answer: StageAiReviewRules.Advice)
    @kotlin.concurrent.Volatile private var approval: Approval? = null
    private var job: Job? = null
    private var request: AiSingleRequest? = null
    @kotlin.concurrent.Volatile private var generation = 0

    /** Freeze the actual current geometry before the menu fades the lyric canvas out. Local only. */
    fun freeze() {
        close()
        shot = capture?.invoke()
        advice = null
        coachApplied = false
        coachMessage = ""
        message = when {
            shot == null -> "No measured Words shot yet. Open this from a settled Words scene."
            shot!!.choices.isEmpty() -> "No locally proven safe alternatives. Keep the local Director's choice."
            else -> "Review this captured shot. Nothing is sent yet."
        }
    }

    fun close() {
        generation++
        approval = null
        request?.drop()
        request = null
        job?.cancel()
        job = null
        waiting = false
    }

    suspend fun loadCoaching() {
        val owner = deps.coachOwner() ?: return
        val loaded = withContext(Dispatchers.IO) { runCatching { deps.coachStore.load(owner) }.getOrNull() }
        if (deps.coachOwner() == owner) coaching = loaded
    }

    val coachAvailable: Boolean get() = deps.coachOwner() != null

    fun localSuggestion(): StageAiReviewRules.Choice? = shot?.let { s ->
        coaching?.let { StageCoachRules.suggest(it, s) }
    }

    private fun approved(a: Approval): Boolean {
        val now = deps.settings()
        return approval == a && deps.coachOwner() == a.owner && deps.profile() == a.profile &&
            deps.accountRevision(a.profile) == a.revision && deps.contextRevision() == a.context &&
            now.provider == DiscoverAiProvider.ChatGpt && now.isConfigured &&
            now.chatGptAccount == a.account && now.effectiveModel == a.model
    }

    fun lesson(): StageCoachRules.Lesson? = approval?.takeIf(::approved)?.let {
        StageCoachRules.lesson(it.shot, it.answer)
    }

    /** Remote OK applies only after a recommendation exists, and only on this explicit approval. */
    fun primary() {
        if (advice == null) submit() else learn()
    }

    fun learn() {
        if (coachBusy || coachApplied) return
        val a = approval?.takeIf(::approved) ?: return
        val lesson = StageCoachRules.lesson(a.shot, a.answer) ?: return
        coachBusy = true
        scope.launch {
            val next = withContext(Dispatchers.IO) {
                runCatching { deps.coachStore.change(a.owner, { approved(a) }) { it.teach(lesson) } }.getOrNull()
            }
            coachBusy = false
            if (!approved(a)) return@launch
            if (next == null) { coachMessage = "Coaching could not be saved. Nothing changed."; return@launch }
            coaching = next
            coachApplied = true
            coachMessage = "Learned locally · next tracks only. Framing advice stays in future reviews."
        }
    }

    /** Undo and reset are independent of ChatGPT availability. They never affect this track's already frozen plan. */
    fun undoCoaching() = editCoaching { it.undo() }
    fun resetCoaching() = editCoaching(reset = true) { StageCoachRules.History() }

    private fun editCoaching(reset: Boolean = false, edit: (StageCoachRules.History) -> StageCoachRules.History) {
        if (coachBusy) return
        val owner = deps.coachOwner() ?: return
        coachBusy = true
        scope.launch {
            val next = withContext(Dispatchers.IO) {
                runCatching { if (reset) deps.coachStore.reset(owner) { deps.coachOwner() == owner } else deps.coachStore.change(owner, { deps.coachOwner() == owner }, edit) }.getOrNull()
            }
            coachBusy = false
            if (deps.coachOwner() != owner) return@launch
            if (next != null) { coaching = next; coachMessage = "Coaching updated for future tracks." }
            else coachMessage = "Coaching could not be saved. Nothing changed."
        }
    }

    private fun keepApproval(owner: StageCoachOwner?, profile: Int, revision: Int, context: Int,
                             settings: DiscoverAiSettings, captured: StageAiReviewRules.Shot, answer: StageAiReviewRules.Advice) {
        approval = owner?.let { Approval(it, profile, revision, context, settings.chatGptAccount,
            settings.effectiveModel, captured, answer) }
    }

    /** A second explicit OK, on the privacy panel, is the only place that can make a request. */
    fun submit() {
        val captured = shot ?: return
        if (waiting || advice != null || captured.choices.isEmpty()) return
        val settings = deps.settings()
        if (settings.provider != DiscoverAiProvider.ChatGpt || !settings.isConfigured) {
            message = "Sign in to ChatGPT and accept AI privacy settings first. No other provider will be used."
            return
        }
        val profile = deps.profile()
        val revision = deps.accountRevision(profile)
        val context = deps.contextRevision()
        val owner = deps.coachOwner()
        val key = StageAiReviewCache.Key(profile, revision, settings.effectiveModel, captured, owner, context)
        deps.cache.cached(key)?.let {
            keepApproval(owner, profile, revision, context, settings, captured, it)
            advice = it
            message = "Cached review. No new request."
            return
        }
        val prompt = StageAiReviewRules.prompt(captured)
        if (prompt.user.length > 12_000) {
            message = "This geometry is too large for the small review budget. Local Director remains active."
            return
        }
        if (deps.cooldown(settings) > 0) {
            message = "ChatGPT plan allowance is unavailable. Local Director remains active."
            return
        }
        if (!deps.cache.begin(key, deps.clock())) {
            message = "Review already attempted, or cooldown active. No repeat request."
            return
        }
        val run = ++generation
        fun stillWanted(): Boolean {
            val now = deps.settings()
            return generation == run && deps.profile() == profile && context == deps.contextRevision() &&
                now.provider == DiscoverAiProvider.ChatGpt && now.isConfigured &&
                now.chatGptAccount == settings.chatGptAccount && now.effectiveModel == settings.effectiveModel
        }
        val one = AiSingleRequest(::stillWanted)
        request = one
        waiting = true
        message = "ChatGPT is reviewing geometry. Back cancels waiting; playback stays local."
        job = scope.launch {
            val result = try {
                deps.send(settings, prompt, one)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Result.failure(error)
            }
            if (!stillWanted()) {
                if (generation == run) { waiting = false; message = "Account changed; review discarded." }
                return@launch
            }
            waiting = false
            request = null
            val valid = result.getOrNull()?.let { StageAiReviewRules.answer(captured, it) }
            if (valid == null) {
                message = "No valid review returned. Local Director remains active. No retry or paid fallback."
            } else {
                deps.cache.keep(key, valid)
                keepApproval(owner, profile, revision, context, settings, captured, valid)
                advice = valid
                message = "Creative preview only. No scene, playback or lyric changes applied."
            }
        }
    }
}

@Composable
internal fun StageAiReviewPanel(session: StageAiReviewSession, scroll: ScrollState, onBack: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF101016))) {
    val metrics = StageAiReviewLayout.forHeight(maxHeight.value)
    val ink = Color.White
    val accent = Color(0xFFCAA7FF)
    fun pct(value: Float) = "${(value * 100).roundToInt()}%"
    @Composable fun text(value: String, size: Int, color: Color = ink, bold: Boolean = false) =
        BasicText(value, style = TextStyle(color = color, fontSize = (size * metrics.scale).sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, lineHeight = (size * 1.25f * metrics.scale).sp))
    Column(Modifier.fillMaxSize().padding(horizontal = (90f * metrics.scale).dp, vertical = metrics.padding.dp),
        verticalArrangement = Arrangement.spacedBy(metrics.gap.dp)) {
        val shot = session.shot
        val lesson = session.lesson()
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(metrics.gap.dp)) {
        text("DIRECTOR  /  AI REHEARSAL REVIEW", 28, accent, true)
        text("Review the composition.", 62, bold = true)
        text("Optional · ChatGPT plan · geometry only · no API-key fallback", 27, accent)
        if (shot != null) {
            text("${shot.time / 60000}:${(shot.time / 1000 % 60).toString().padStart(2, '0')}  /  ${shot.beat}   ·   ${shot.viewport.faces.size} face areas   ·   ${shot.viewport.lyrics.size} lyric areas", 30)
            text("Local framing ${shot.currentGrade.score.roundToInt()}/100  ·  ${shot.choices.size} locally cleared geometry choices", 29)
        }
        text("Only anonymous rectangles, numeric framing and section/treatment labels go to ChatGPT. No song name, artwork, lyrics, images or audio. One request uses your plan allowance. Check ChatGPT Settings / Usage for allowance and any enabled extra credits; Nuvio never switches to an API key or another provider.", 25)
        text(session.message, 30, accent, true)
        val learned = session.coaching
        text("LOCAL COACH  /  ${learned?.count ?: 0} APPROVED LESSONS", 25, accent, true)
        if (!session.coachAvailable) text("A verified local Nuvio profile is needed to save coaching.", 25)
        else if (learned == null) text("Preparing local coaching…", 25)
        else {
            session.localSuggestion()?.let { candidate ->
                text("Local Coach suggests ${candidate.id} for this section · ${candidate.popup?.anchor?.name ?: "framing preview"} (no AI call).", 26)
            } ?: text("No compatible learned recommendation for this geometry yet.", 25)
            text("Trivia preferences gently break ties between equally safe, same-width slots on future tracks. Framing preferences only rank future review choices. Undo or clear in Stage menu.", 24)
            text("DIRECTOR ACADEMY · ${learned.observations} local delivery observations. Existing safe photographic effects only. No AI call; clear learning in Stage menu.", 24)
        }
        if (session.coachMessage.isNotBlank()) text(session.coachMessage, 25, accent, true)
        if (shot != null) Row(horizontalArrangement = Arrangement.spacedBy(34.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                text("LOCAL GEOMETRY MAP", 22, accent, true)
                Canvas(Modifier.size(metrics.mapWidth.dp, metrics.mapHeight.dp).background(Color(0xFF25232D))) {
                    fun outline(x: Float, y: Float, w: Float, h: Float, color: Color) {
                        val l = (x / StageQuality.WIDTH).coerceIn(0f,1f) * size.width
                        val t = (y / shot.tall).coerceIn(0f,1f) * size.height
                        val r = ((x + w) / StageQuality.WIDTH).coerceIn(0f,1f) * size.width
                        val b = ((y + h) / shot.tall).coerceIn(0f,1f) * size.height
                        if (r > l && b > t) drawRect(color, Offset(l,t), Size(r-l,b-t), style=Stroke(2.dp.toPx()))
                    }
                    (session.advice?.winner?.faceAreas ?: shot.viewport.faces).forEach { f -> outline(f.left,f.top,f.right-f.left,f.bottom-f.top,accent) }
                    shot.viewport.lyrics.forEach { f -> outline(f.left,f.top,f.right-f.left,f.bottom-f.top,Color.LightGray) }
                    session.advice?.winner?.popup?.let { p -> outline(p.x,p.y,p.width.toFloat(),p.height,Color(0xFF77E9AA)) }
                }
                text("PURPLE  faces  /  WHITE  lyrics  /  GREEN  recommendation", 18)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                session.advice?.let { a ->
                    text("CREATIVE PICK  ${a.winner.id}   /   CURRENT SHOT ${a.rating}/5", 35, bold = true)
                    text(a.reason.label, 30)
                    val f = a.winner.frame
                    val vertical = shot.tall
                    text("Frame  ·  zoom ${pct(f.scale)}  ·  X ${pct(f.x / StageQuality.WIDTH)}  ·  Y ${pct(f.y / vertical)}", 27)
                    a.winner.popup?.let { p ->
                        text("Trivia  ·  ${p.anchor.name}  ·  x ${pct(p.x / StageQuality.WIDTH)}  y ${pct(p.y / vertical)}  ·  width ${pct(p.width / StageQuality.WIDTH)}", 27)
                    } ?: text(if (shot.popupAllowed) "No clear perimeter slot; actual trivia stays with the local Director."
                        else "Trivia is off or reserved by the local timing rules.", 27)
                } ?: text("The model reviews these measurements, not the actual picture. Stage always keeps its local motion and timing rules.", 28)
            }
        }
        }
        // Actions are outside the scrollable content: always visible in a short / DPI-scaled viewport.
        if (shot?.choices?.isNotEmpty() == true && session.advice == null && !session.waiting) {
            text("SENDS: anonymous geometry only · one ChatGPT request · uses plan allowance (see account Usage for extra credits)", 22, accent)
        } else if (lesson != null && !session.coachApplied) {
            text("TEACHES: ${lesson.beat} · ${lesson.anchor?.let { "trivia ${it.name}" } ?: "no trivia change"} · ${lesson.frame?.let { "frame ${it.name} in reviews only" } ?: "no camera change"} · local save only", 22, accent)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            if (shot?.choices?.isNotEmpty() == true && session.advice == null && !session.waiting) {
                Box(Modifier.background(accent).clickable { session.submit() }.padding(horizontal = 25.dp, vertical = 14.dp)) {
                    text("OK  /  SEND ONE GEOMETRY REVIEW", 29, Color.Black, true)
                }
            }
            if (lesson != null && !session.coachApplied && !session.coachBusy) {
                Box(Modifier.background(accent).clickable { session.learn() }.padding(horizontal = 25.dp, vertical = 14.dp)) {
                    text("OK  /  TEACH LOCAL COACH", 29, Color.Black, true)
                }
            }
            Box(Modifier.clickable(onClick = onBack).padding(horizontal = 18.dp, vertical = 14.dp)) {
                text("BACK  /  RETURN TO STAGE", 25, accent)
            }
        }
        }
    }
}
