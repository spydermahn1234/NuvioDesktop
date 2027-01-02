// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import co.touchlab.kermit.Logger
import coil3.compose.LocalPlatformContext
import coil3.compose.asPainter
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartVoiceFamily
import com.nuvio.app.features.music.LyricLine
import com.nuvio.app.features.music.parts.Part
import com.nuvio.app.features.music.parts.SongParts
import com.nuvio.app.features.music.visualiser.Onset
import com.nuvio.app.features.music.visualiser.SongShape
import com.nuvio.app.features.music.visualiser.TrackMap
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * fork:lyric-show - the words of a song as a show. A line fills the page like a poster, in rows as wide as the screen, and
 * whoever is in the picture stands in the middle of it: some words are behind them, some in front. The look's pink slash
 * goes through each word as it is sung, and each letter it has gone past takes its colour. A long note makes its letters grow with the sound. The chorus
 * turns the page pink. What is where, and when, is in FanartShowRules; this only draws it. What a line does besides standing
 * there is chosen by FanartDirector and drawn by FanartActs.kt.
 */

/** Words are laid out once at this size, and only scaled. */
internal const val SET = 200f
private const val UNSUNG = 0.22f
/** In front of the singer there is more to read it against. */
private const val UNSUNG_FRONT = 0.36f
internal const val SLASH_LEAN = 0.2926f
/** Letters are set this much closer. */
private const val TIGHT = 0.035f
/** Half of the slash across, at its widest: a letter is behind it only when nothing of it is on the letter. */
private const val SLASH_HALF = 0.063f
internal const val PAGE = 1920f
private const val CUT_WAIT_MS = 1_900L
private const val CUT_STAY_MS = 500L
private const val CUT_READY_MS = 1_000L
private const val STEP_MS = 140
private const val BAR_TOP = 150f
private const val BAR_FOOT = 906f
/** The words of the portrait are set this long before it. */
private const val PORTRAIT_BEFORE_MS = 40_000L
private const val PORTRAIT_LEAST_MS = 5_000L
/** fork:third-act - a face this high can be seen to speak; two people who talk change at least once in so many lines. */
private const val FACE_NEAR = 190f
private const val TALK_NEAR = 3
private const val RHYME_LEAD = 1.24f
private const val FILL_SIZE = 96f
/** A song that was opened by the one before it begins with the picture as bright as it was seen there. */
private const val OPENED_MS = 1_100f
/** The pictures of the great moment are read this long before it. */
private const val PASSING_BEFORE_MS = 25_000L

/** The picture at [url] to be drawn at once; null when it does not come. */
private suspend fun loadPainter(context: coil3.PlatformContext, url: String, cacheOnly:Boolean = false): androidx.compose.ui.graphics.painter.Painter? = runCatching {
    val request=coil3.request.ImageRequest.Builder(context).data(url).size(1920,1080).apply {
        if(cacheOnly) networkCachePolicy(coil3.request.CachePolicy.DISABLED)
    }.build()
    (coil3.SingletonImageLoader.get(context).execute(request) as? coil3.request.SuccessResult)?.image?.asPainter(context)
}.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()

private val log = Logger.withTag("StageShow")

/** What does not stand on the page as a poster does: drawn on its own. */
private val APART = setOf(FanartDirector.Act.Duel, FanartDirector.Act.Loved, FanartDirector.Act.Rhyme)

internal class ShowWord(val word: FanartShowRules.Word, val cell: FanartShowRules.Cell, val layout: TextLayoutResult, val lands: Long = word.fromMs) {
    /** Where each letter ends, in the middle of the gap to the next. */
    val ends = word.text.indices.map { layout.getBoundingBox(it).right + SET * TIGHT / 2f }
    /** fork:the-band - the word in every weight, the lightest first; only where it is drawn alone. */
    var weights: List<TextLayoutResult> = emptyList()
    var choice: StageGestureAssessment.Choice? = null
    private var prepared = false
    private var plan: StageDelivery.Plan? = null
    fun delivery(parts: SongParts?): StageDelivery.Plan? {
        if (!prepared) {
            plan = StageDelivery.prepare(word,ends,parts)
            prepared = true
        }
        return plan
    }
}

internal class ShowScene(val scene: FanartShowRules.Scene, val words: List<ShowWord>, val act: FanartDirector.Act = FanartDirector.Act.Poster, val more: SceneMore = SceneMore.NONE, val cue: StageStory.Cue? = null)

/**
 * Who is in the picture at [url], and how much of them is there: they come when the picture under them has settled, and go
 * before the next. The words stand where they stood until then, and step out for a moment to change places: [words].
 */
internal class ShowCutout {
    var cut by mutableStateOf<StageCutout?>(null)
    /** The picture they are in. */
    var url: String? = null
    /** fork:match-cut - how that picture lies on the page. */
    var frame by mutableStateOf(PictureFrame.NONE)
    val alpha = Animatable(0f)
    val words = Animatable(1f)
}

@Composable
internal fun rememberShowCutout(url: String?, /** fork:shot-list - the change was planned, between two lines. */ planned: Boolean = false, frame: PictureFrame = PictureFrame.NONE): ShowCutout {
    val state = remember { ShowCutout() }
    val context = LocalPlatformContext.current
    LaunchedEffect(url, frame) {
        val since = System.currentTimeMillis()
        launch { state.words.animateTo(1f, tween(STEP_MS)) }
        if (planned && url != null && StageCutouts.ready(url)) {
            // Whoever was there goes while the line before ends; the new line is set for the new picture before it is there.
            if (state.alpha.value > 0f) state.alpha.animateTo(0f, tween(ShotRules.LEAD_MS.toInt()))
            val found = StageCutouts.of(context, url)
            delay(ShotRules.LEAD_MS - (System.currentTimeMillis() - since))
            state.words.snapTo(0f)
            state.frame = frame
            state.cut = found
            state.url = url
            launch { state.words.animateTo(1f, tween(STEP_MS)) }
            if (found != null) {
                // Not before the picture they are in.
                delay(FanartMotion.ART_FADE_MS - (System.currentTimeMillis() - since))
                state.alpha.animateTo(1f, tween(FanartMotion.FADE_MS))
            }
            return@LaunchedEffect
        }
        if (state.alpha.value > 0f) state.alpha.animateTo(0f, tween(FanartMotion.FADE_MS))
        // Known beforehand, they come as soon as the picture has faded in.
        val wait = if (url != null && StageCutouts.ready(url)) CUT_READY_MS else CUT_WAIT_MS
        // Somebody who goes through the pictures does not stop at each one.
        if (url != null && !StageCutouts.ready(url)) delay(CUT_STAY_MS)
        val found = url?.let { StageCutouts.of(context, it) }
        if (found != null) delay(wait - (System.currentTimeMillis() - since))
        if (found !== state.cut || state.frame != frame) {
            state.words.animateTo(0f, tween(STEP_MS))
            state.frame = frame
            state.cut = found
            state.url = url
            launch { state.words.animateTo(1f, tween(STEP_MS)) }
        }
        if (found != null) state.alpha.animateTo(1f, tween(FanartMotion.ART_FADE_MS))
    }
    return state
}

@Composable
internal fun FanartShow(
    title: String,
    artist: String,
    lines: List<LyricLine>,
    durationMs: Long,
    position: State<Long>,
    map: TrackMap?,
    /** fork:the-band - the song taken apart, as far as that is done. */
    parts: SongParts?,
    /** The parts of the song, its drops and its quiet stretches. */
    shape: SongShape,
    /** fork:it-remembers */
    memory: SongMemory,
    /** fork:album-film - the album this song is played in, and from when it goes over into the next ([endsAt]). */
    film: AlbumFilm?,
    endsAt: Long?,
    cutout: ShowCutout,
    /** The artist's picture on the page; null while the cover stands in. */
    art: String?,
    /** The same picture with its depth, once that is known. */
    place: ShownPlace,
    /** How bright the picture is under the words, 0..1. */
    dimmed: () -> Float,
    /** How much of the title and the time is on the screen: on a pink page they stand on black. */
    chrome: () -> Float,
    reduced: Boolean,
    modifier: Modifier = Modifier,
    /** fork:word-signs */
    wordSigns: Boolean = true,
    /** fork:shot-list - which picture is there when, and what is in each of them. */
    shots: ShotList? = null,
    looks: Map<String, PictureFacts> = emptyMap(),
    /** fork:fourth-act - how [art] lies on the page, and all the [arts] there are, each with its own place. */
    frame: PictureFrame = PictureFrame.NONE,
    arts: List<String> = emptyList(),
    frames: Map<String, PictureFrame> = emptyMap(),
    taste: StageTaste = StageTaste(),
    cinema: StageCinema.Plan? = null,
    quality: StageQualityMonitor? = null,
    direction: StageDirection? = null,
    narrative: StageStory.Plan? = null,
    performance: StagePersonality.Run? = null,
    directedProduction: StagePersonality.Production? = null,
    onPlan: (StageChoreography.Plan) -> Unit = {},
    onWorldHold: (StageWorldDelivery.ArtHold?) -> Unit = {},
    academy: StageCoachRules.History? = null,
    academyActive: Boolean = true,
    cueActs: Map<Int, FanartDirector.Act> = emptyMap(),
    visionTrace: ByteVision? = null,
    auditVisible: Boolean = false,
    unleashed: Boolean = false,
    smartTypography: Boolean = false,
    interludeRenderer: EnvironmentRenderer? = null,
    listening: StageListening? = null,
    livingArt: LivingArtMode = LivingArtMode.Off,
    onWorldEvidence: suspend (List<StageCoachRules.Evidence>) -> Unit = {},
) {
    val context = LocalPlatformContext.current
    val production = (directedProduction ?: performance?.production)?.takeUnless { reduced }
    val font = LocalFanartFont.current
    val resolver = LocalFontFamilyResolver.current
    // On the page's own units, so a layout does not depend on the window.
    val measurer = remember(resolver) { TextMeasurer(resolver, Density(1f), LayoutDirection.Ltr, 96) }
    val scenes = remember(title, lines, durationMs) { FanartShowRules.scenes(title, lines, durationMs) }
    val story = cinema ?: remember(shape, durationMs) { StageCinema.plan(shape, durationMs) }
    val score = direction ?: remember(story, reduced) { StageDirection.plan(story, emptyList(), reduced) }
    // With full audio analysis, the accent wipe starts on the section, rather than anticipating it by lyric lead-in.
    val choruses = remember(story, reduced, map?.complete) {
        if (reduced) emptyList() else if (map?.complete == true) {
            val sections = story.cues.filter { it.beat == StageCinema.Beat.Chorus || it.beat == StageCinema.Beat.Finale }
                .map { com.nuvio.app.features.music.visualiser.SongSection(it.startMs, it.endMs, com.nuvio.app.features.music.visualiser.SectionKind.Chorus) }
            FanartShowRules.choruses(sections, durationMs, leadMs = 0L)
        } else FanartShowRules.choruses(shape.parts, durationMs)
    }
    val at by remember(scenes) { derivedStateOf { FanartShowRules.sceneAt(scenes, position.value) } }
    // fork:stage-director
    val sung = remember(lines) { lines.map { it.text }.filter { it.isNotBlank() } }
    val directions by rememberDirections(title, artist, sung)
    // Lines already on their way stay as they are when the parts become known.
    val bandFrom = remember(title, lines, parts != null) { if (parts == null) null else if (parts.complete) 0L else position.value + 2_000L }
    val bass = remember(parts) { parts?.let(::BassLine) }
    val sceneLines = remember(scenes) { scenes.indices.filter { scenes[it].kind == FanartShowRules.Kind.Line } }
    val voices = remember(lines, directions, sceneLines) { DuelRules.voices(lines, directions.second)?.takeIf { it.size == sceneLines.size } }
    val fights = remember(voices, scenes) { voices?.let { DuelRules.lines(scenes, sceneLines, it) }.orEmpty() }
    // fork:third-act
    val hooks = remember(shape) { Growth.of(shape) }
    // fork:big-moment - once the song has been heard whole: a moment that wanders is none.
    val moment = remember(shape, durationMs, map?.complete, taste, reduced) { if (reduced || map?.complete != true || taste.share(StageTaste.MOMENT) == 0f) null else MomentRules.of(shape, durationMs) }
    val extras = remember(hooks, art != null, shots, looks, moment, taste, arts) {
        StageExtras(person = art != null, choruses = hooks, shots = shots, looks = looks, moment = moment,
            taste = taste, worldArts = arts.distinct().size)
    }
    // fork:shot-list - a better plan begins with the next part of the song: the line you are reading does not change.
    val grid = remember(map, map?.complete, reduced) {
        if (reduced || map == null || !map.complete) emptyList() else map.beat?.beatsMs?.map { it.toLong() }.orEmpty()
    }
    var high by remember { mutableStateOf(1080f) }
    val lighting = remember(livingArt, reduced, story.still, production, art, looks[art], frame, high) {
        if (livingArt == LivingArtMode.Off || reduced || story.still || art == null ||
            high <= 0f || !high.isFinite() || frame.scale < 1f) null else {
            val heads = StageQuality.faces(looks[art], frame, high)
            LivingArtRules.margin(heads, art.hashCode() % 2 == 0)?.let { margin ->
                StageLivingArt(livingArt.resolve(production), margin, high, Color(production?.accent ?: 0xFFFFD7AC))
            }
        }
    }
    val plans = remember(scenes, reduced, cueActs, unleashed) { arrayOfNulls<StageReview.Report>(1) }
    var worldBook by remember(scenes,reduced) { mutableStateOf(StageWorldDelivery.Book()) }
    // One low-rate clock for scheduling/expiry, independent of the lyric animation clock.
    val worldTick by remember(scenes,position) { derivedStateOf { position.value/500L } }
    fun updateWorld(next:StageWorldDelivery.Book) {
        if(next==worldBook) return
        val before=worldBook
        next.misses.drop(before.misses.size).forEach { m ->
            log.i { "Stage world ${m.slot.act.name}: scene ${m.slot.scene} declined — ${m.reason.label}${m.owner?.let { ": $it" }.orEmpty()}" }
        }
        for(slot in next.slots) {
            val old=before.slot(slot.scene)
            if(old?.phase!=slot.phase) log.i { "Stage world ${slot.act.name}: scene ${slot.scene} ${slot.phase.name.lowercase()}" }
        }
        worldBook=next
    }
    // No evidence comes from planning or draw-time speculation. Only the delivery ledger's terminal events.
    val academySeen = remember(scenes, reduced) { mutableSetOf<StageCoachRules.Evidence>() }
    LaunchedEffect(worldBook, scenes) {
        val fresh = StageCoachRules.evidence(worldBook, scenes).filter { academySeen.add(it) }
        if (!reduced && academyActive && fresh.isNotEmpty()) onWorldEvidence(fresh)
    }
    val baseReview = remember(unleashed, production, taste, cueActs, scenes, shape, map, reduced, directions, bandFrom, fights, memory, extras, story, grid, frames, high, art, shots, looks) {
        val clock = Snapshot.withoutReadObservation { position.value }
        val from = PlanRules.from(scenes, shape, clock)
        // Worlds use a playback delivery ledger below, separate from the ordinary score:
        // metadata may replan future lyrics but cannot spend a world's render quota.
        val ordinary = extras.forWorlds(scenes.size, emptyMap())
        val loved = memory.loved(scenes)
        val proposed=if(reduced) FanartDirector.Show(List(scenes.size){FanartDirector.Act.Poster},emptyList(),null)
        else FanartDirector.plan(scenes,shape,directions.acts + cueActs,bandFrom,fights,loved,
            ordinary,cinema=story) { a,b->map?.count(Onset.KICK,a,b) ?: 0 }
        val enriched = if (unleashed && !reduced) StageUnleashed.enrich(scenes, story, production?.signature,
            taste, proposed, directions.acts + cueActs) else proposed
        StageReview.rehearse(scenes,enriched,grid,reduced,shots,art,looks,frames,high,plans[0],from,
            cinema=story, taste=taste, alternates={
                val assetless = StageExtras(person=false, choruses=ordinary.choruses, shots=ordinary.shots,
                    looks=ordinary.looks, moment=ordinary.moment, taste=taste, worldFrom=scenes.size)
                listOf(ordinary, assetless).map { variant ->
                    FanartDirector.plan(scenes,shape,emptyMap(),bandFrom,fights,loved,variant,cinema=story) { a,b->map?.count(Onset.KICK,a,b) ?: 0 }
                }
            })
    }
    SideEffect { plans[0]=baseReview }
    val heavy = remember(font) { TextStyle(fontFamily = font, fontWeight = FontWeight.Black, fontSize = SET.sp, letterSpacing = (SET * -TIGHT).sp) }
    val prior = remember(scenes, reduced) { arrayOf(StageChoreography.Plan()) }
    val previousPiles = remember(scenes, reduced) { arrayOf(emptyList<PileRules.Pile>()) }
    val basePiles = remember(scenes,baseReview.show,shape,production,heavy,measurer,reduced) {
        if(reduced) emptyList() else PileRules.plan(scenes,shape,{
            baseReview.show.acts[it] !in APART && baseReview.show.acts[it]!=FanartDirector.Act.Window
        }) { measurer.measure(it,heavy,softWrap=false,maxLines=1).size.width/SET }
            .filterNot { production?.quietStart==true && it.startMs<24000L }
    }
    val baseSpans=remember(scenes,baseReview.show,basePiles,grid) {
        StageChoreography.phrases(scenes,baseReview.show.acts)+basePiles.map { StageChoreography.pile(it,grid) }
    }
    val bookInput=worldBook
    val queuedWorlds=remember(baseReview,worldBook,worldTick,reduced,extras,score,shape,story,endsAt,looks,art,frames,high,baseSpans,academy) {
        if(reduced) StageWorldDelivery.Book() else StageWorldDelivery.schedule(scenes,baseReview.show.acts,
            Snapshot.withoutReadObservation { position.value },worldBook, conflict={ i ->
                StageWorldDelivery.owner(scenes[i],baseSpans+prior[0].spans,previousPiles[0])
            }, preference={ academy?.rank(it) ?: 0 }) { act,i->
            val sc=scenes[i]
            art!=null && extras.worldArts>=StageWorlds.required(act) && extras.taste.takes(act,i) &&
                (extras.allows(act,sc.inMs) || looks[art]?.allows(act)==true) &&
                looks.values.any { f->f.allows(act) } &&
                story.allowsAccent(sc.words.first().fromMs,sc.words.last().toMs,null) &&
                (endsAt==null || sc.outMs<endsAt) && score.peak?.let { sc.inMs<it+2400L && sc.outMs>it-1800L } != true &&
                shape.drops.none { it in sc.inMs-950L..sc.outMs+950L } &&
                baseReview.show.cuts.none { it.atMs<sc.outMs && it.endMs>sc.inMs }
        }
    }
    SideEffect { if(worldBook==bookInput) updateWorld(queuedWorlds) }
    val review=remember(baseReview,queuedWorlds) { StageWorldDelivery.review(baseReview,queuedWorlds) }
    val show=review.show
    val audit = remember(scenes, unleashed, reduced) { StageEffectAudit() }
    LaunchedEffect(audit, review, auditVisible) {
        if (auditVisible) log.i { "Stage proposed/selected: " + audit.plan(review, scenes) }
    }
    DisposableEffect(audit) {
        onDispose { if (audit.report().isNotBlank()) log.i { "Stage observed: " + audit.report() } }
    }
    // Prepare only one upcoming photographic act from the actual artist gallery.
    // A cache miss may load the already selected art asynchronously before the phrase.
    // Never block playback or resurrect an act halfway through a line.
    val upcomingWorld by remember(scenes,queuedWorlds,position,reduced) { derivedStateOf {
        if(reduced) null else queuedWorlds.slots.firstOrNull { slot ->
            !queuedWorlds.failed(slot.scene) && position.value in scenes[slot.scene].inMs-StageWorldDelivery.LOOK_AHEAD until scenes[slot.scene].outMs
        }?.scene
    } }
    var worldReady by remember(scenes) { mutableStateOf<WorldReady?>(null) }
    LaunchedEffect(upcomingWorld,art,arts,looks) {
        val i=upcomingWorld
        val slot=i?.let { queuedWorlds.slot(it) }
        if(i==null || slot==null || art==null) { worldReady=null; return@LaunchedEffect }
        if(worldReady?.scene==i && worldReady?.hero==art) return@LaunchedEffect
        if(slot.phase.ordinal>=StageWorldDelivery.Phase.Composed.ordinal) return@LaunchedEffect
        worldReady=null
        val deadline=StageWorldDelivery.deadline(scenes[i])
        if(position.value>=deadline) return@LaunchedEffect
        val act=slot.act
        val primary=looks[art] ?: return@LaunchedEffect
        val hero=loadPainter(context,art,cacheOnly=true) ?: loadPainter(context,art) ?: return@LaunchedEffect
        val images=mutableListOf(WorldAsset(art,hero,primary))
        val candidates=arts.distinct().filter { it!=art && it in looks }.mapNotNull { url ->
            val f=looks[url] ?: return@mapNotNull null
            val photo=StageWorlds.Photo(f.width.toFloat(),f.height.toFloat(),f.faces)
            val grade=StageWorlds.assetScore(act,photo,high) ?: return@mapNotNull null
            Triple(url,f,grade)
        }.sortedByDescending { it.third }
        fun assetsReady() {
            if(position.value<deadline && worldBook.slot(i)?.act==act && !worldBook.failed(i) &&
                images.size>=StageWorlds.required(act)) {
                // Do not invalidate a composition already accepted during optional photo decodes.
                if((worldBook.slot(i)?.phase?.ordinal ?: 0) < StageWorldDelivery.Phase.Composed.ordinal) {
                    worldReady=WorldReady(i,art,images.toList())
                    updateWorld(worldBook.phase(i,StageWorldDelivery.Phase.Assets,art))
                    log.i { "Stage world ${act.name}: scene $i asset-ready (${images.size} genuine photo(s)); composition pending" }
                }
            }
        }
        if(act==FanartDirector.Act.TypeArchitecture) assetsReady()
        var loads=0
        for((url,fact) in candidates.take(4)) {
            if(position.value>=deadline || (worldBook.slot(i)?.phase?.ordinal ?: 0)>=StageWorldDelivery.Phase.Composed.ordinal) break
            val painter=loadPainter(context,url,cacheOnly=true) ?: if(act!=FanartDirector.Act.TypeArchitecture &&
                images.size<StageWorlds.required(act) && loads<2) {
                loads++; loadPainter(context,url)
            } else null
            painter?.let { images+=WorldAsset(url,it,fact) }
        }
        assetsReady()
    }
    val phrases = remember(scenes, show, reduced) {
        if (reduced) emptyList() else StageChoreography.phrases(scenes, show.acts)
    }
    val piles = remember(scenes, show, production, shape, heavy, measurer, reduced) {
        val fresh = if (reduced) emptyList() else PileRules.plan(scenes, shape, {
            show.acts[it] !in APART && show.acts[it] != FanartDirector.Act.Window && show.acts[it] !in StageWorlds.acts
        }) { measurer.measure(it, heavy, softWrap = false, maxLines = 1).size.width / SET }
        val clock = Snapshot.withoutReadObservation { position.value }
        val committed = prior[0].at(clock)
        // Only make this decision before a word has fallen. Never withdraw a committed pile.
        val allowed = fresh.filterNot { pile ->
            (production?.quietStart == true && pile.startMs < 24000L &&
                previousPiles[0].none { it.owns(clock) && it.startMs == pile.startMs }) ||
            (committed != null && committed.lead != StageChoreography.Lead.Pile && committed.crosses(pile.startMs, pile.endMs)) ||
                phrases.any { if(it.world) it.crosses(pile.startMs,pile.endMs) else it.owns(pile.startMs) && it.start < pile.startMs }
        }
        PileRules.revise(previousPiles[0], allowed, clock)
    }
    SideEffect {
        previousPiles[0] = piles
    }
    // fork:director-camera
    val moves = remember(scenes, shape) {
        // The arc itself supplies the approach to a drop; keep the old long-note motion at half depth.
        CameraRules.moves(scenes, shape, includeDrops = false).map { it.copy(depth = it.depth * 0.5f) }
    }
    // Aim through the same crop as the photograph, including after resize.
    val towards = remember(place.place, place.frame, looks, high) {
        val facts = place.place?.let { looks[it.url] }?.takeIf { it.whole }
        val eyes = facts?.let { StageVision.Projection(it, place.frame, high).eyes }
        if (eyes != null) Offset(eyes.x - PAGE / 2f, eyes.y - high / 2f)
        else StageQuality.faces(facts, place.frame, high).firstOrNull()?.let {
            Offset((it.left + it.right - PAGE) / 2f, (it.top + it.bottom - high) / 2f)
        } ?: Offset.Zero
    }
    // fork:word-signs - a word that names a thing brings a picture of it.
    val signs = remember(scenes, show, directions, wordSigns, reduced) {
        if (!wordSigns || reduced) emptyMap() else SignRules.plan(scenes, show.acts, directions.signs.mapNotNull { (n, s) -> sceneLines.getOrNull(n)?.let { it to s } }.toMap())
    }
    val singleTake = remember(story, reduced, shots) {
        if (reduced || shots == null) null else StageCameraPlan.take(story)?.takeIf { span ->
            shots.shots.none { it.fromMs in span }
        }
    }
    val treatmentHistory = remember(scenes, reduced) { arrayOfNulls<List<StageTreatments.Cue>>(1) }
    val treatments = remember(scenes, show, production, story, singleTake, signs, reduced, arts, taste, score, piles, grid, phrases) {
        val fresh = StageTreatments.plan(scenes, show.acts, story, signs.keys, reduced, arts.filter { it.isNotBlank() }.distinct().size,
            allowLetters = taste.score(StageTaste.LETTER_MATCH) > -StageTaste.MOST,
            allowSheet = taste.score(StageTaste.CONTACT_SHEET) > -StageTaste.MOST,
            allowFocus = taste.score(StageTaste.RACK_FOCUS) > -StageTaste.MOST,
            priority = production?.priority(taste) ?: StageTreatments.KindOf.entries.toList(),
            reverse = production?.edition == 3 && !production.familiar)
        val atMs = Snapshot.withoutReadObservation { position.value }
        val old = treatmentHistory[0]
        StageTreatments.revise(old, fresh.map { StageChoreography.align(it, grid) }, atMs).filter { cue ->
            val committed = old?.contains(cue) == true && atMs in cue.fromMs until cue.toMs
            committed || (!score.reserved(cue.fromMs, cue.toMs) &&
                !(cue.kind == StageTreatments.KindOf.ContactSheet && singleTake != null &&
                    cue.fromMs <= singleTake.last && cue.toMs > singleTake.first) &&
                prior[0].at(atMs)?.crosses(cue.fromMs, cue.toMs) != true &&
                phrases.none { it.crosses(cue.fromMs, cue.toMs) } &&
                show.cuts.none { it.atMs < cue.toMs && it.endMs > cue.fromMs } &&
                piles.none { it.overlaps(cue.fromMs, cue.toMs) })
        }.also { treatmentHistory[0] = it }
    }
    val upcomingSheet by remember(treatments, position) { derivedStateOf {
        treatments.firstOrNull { it.kind == StageTreatments.KindOf.ContactSheet && position.value in it.fromMs - 6_000L until it.toMs }
    } }
    // At most three cached painters for the upcoming instrumental scene; never begin late if a photo is missing.
    var sheetReady by remember { mutableStateOf<Triple<StageTreatments.Cue, String, List<androidx.compose.ui.graphics.painter.Painter>>?>(null) }
    LaunchedEffect(upcomingSheet, art, arts, shots) {
        val cue = upcomingSheet
        if (cue != null && sheetReady?.first == cue && sheetReady?.second == art) return@LaunchedEffect
        sheetReady = null
        if (cue == null) return@LaunchedEffect
        val hero = art?.takeIf { it in arts } ?: return@LaunchedEffect
        val sides = arts.filter { it.isNotBlank() && it != hero }.distinct().take(2)
        if (sides.size != 2) return@LaunchedEffect
        val list = listOf(sides[0], hero, sides[1]).map { loadPainter(context, it) }
        if (list.all { it != null } && position.value <= cue.fromMs) sheetReady = Triple(cue, hero, list.filterNotNull())
    }
    // fork:song-idea
    val idea = directions.idea?.takeIf { !reduced && taste.share(StageTaste.IDEA) > 0f }
    // fork:big-moment - the faces that go by, read before they are wanted.
    val montageHistory = remember(scenes, reduced) { arrayOf(emptyList<Shot>()) }
    val passing = remember(moment, map, arts, looks, shots, singleTake, phrases, piles, treatments, score, grid, show, endsAt, durationMs) {
        val clock = Snapshot.withoutReadObservation { position.value }
        val old = montageHistory[0]
        val fresh = moment?.let { m ->
            // A pile owns the drop. Its last airborne frame can lead into a beat montage.
            val afterBurst = piles.firstOrNull { it.owns(m.atMs) }?.endMs ?: m.atMs
            val afterFinale = score.peak?.takeIf { kotlin.math.abs(it - m.atMs) < 2400L }?.plus(2400L) ?: m.atMs
            val earliest = maxOf(afterBurst, afterFinale, show.cuts.firstOrNull {
                m.atMs in it.atMs until it.endMs
            }?.endMs ?: m.atMs)
            val entrance = grid.firstOrNull { it in earliest..(earliest + 500L) } ?: earliest
            MomentRules.faces(m.copy(atMs = entrance), map?.beat?.beatsMs?.toList().orEmpty(),
                arts, looks, shots?.at(entrance)?.url ?: art)
        }.orEmpty()
        when {
            old.isNotEmpty() && clock in old.first().fromMs until old.last().fromMs -> old
            fresh.isEmpty() || fresh.first().fromMs < clock -> emptyList()
            else -> {
                val start = fresh.first().fromMs
                val end = fresh.last().fromMs
                if ((singleTake != null && start <= singleTake.last && end > singleTake.first) || end > (endsAt ?: durationMs) || score.reserved(start, end) || phrases.any { it.crosses(start, end) } ||
                    piles.any { it.overlaps(start, end) } || treatments.any { it.fromMs < end && it.toMs > start } ||
                    show.cuts.any { it.atMs < end && it.endMs > start }) emptyList() else fresh
            }
        }
    }
    val choreography = remember(phrases, piles, grid, treatments, passing, score, reduced) {
        val spans = buildList<StageChoreography.Span> {
            piles.forEach { add(StageChoreography.pile(it, grid)) }
            addAll(phrases.filterNot { phrase -> piles.any { it.overlaps(phrase.start, phrase.end) } })
            treatments.forEach { add(StageChoreography.Span(StageChoreography.Lead.Treatment, it.fromMs, it.toMs)) }
            if (passing.isNotEmpty()) add(StageChoreography.Span(StageChoreography.Lead.Montage, passing.first().fromMs, passing.last().fromMs))
            score.peak?.takeIf { peak -> none { it.crosses(peak - 1800L, peak + 2400L) } }?.let {
                add(StageChoreography.Span(StageChoreography.Lead.Finale, it - 1800L, it + 2400L, it))
            }
        }
        StageChoreography.Plan(spans)
    }
    SideEffect {
        montageHistory[0] = passing
        prior[0] = choreography
        onPlan(choreography)
    }
    // Retain only the adjacent pair, and never arm a late or half-decoded transition.
    val pairDue by remember(shots, position, reduced) { derivedStateOf {
        if (reduced) null else StagePhotoEdit.upcoming(shots,position.value)
    } }
    var pairReady by remember { mutableStateOf<StagePhotoEdit.Ready?>(null) }
    LaunchedEffect(pairDue, position) {
        pairReady = null
        val pair = pairDue ?: return@LaunchedEffect
        if (position.value >= pair.at || art != pair.before) return@LaunchedEffect
        val old = loadPainter(context,pair.before) ?: return@LaunchedEffect
        val next = loadPainter(context,pair.after) ?: return@LaunchedEffect
        if (position.value < pair.at) pairReady = StagePhotoEdit.Ready(pair,old,next)
    }
    val editPlan: StagePhotoEdit.Plan? = remember(pairReady,frames,looks,high,narrative,scenes,choreography,show) {
        pairReady?.pair?.let { pair ->
            if (choreography.spans.any { it.start < pair.at+820L && it.end > pair.at } ||
                show.cuts.any { it.atMs < pair.at+820L && it.endMs > pair.at }) return@let null
            val a = looks[pair.before] ?: return@let null
            val b = looks[pair.after] ?: return@let null
            val i = FanartShowRules.sceneAt(scenes,pair.at)
            StagePhotoEdit.plan(a,b,frames[pair.before] ?: PictureFrame.NONE,
                frames[pair.after] ?: PictureFrame.NONE,high,narrative?.cues?.getOrNull(i),pair.after.hashCode() xor i)
        }
    }
    val painted = remember { androidx.compose.runtime.mutableStateMapOf<String, androidx.compose.ui.graphics.painter.Painter>() }
    val nearIt by remember(passing) { derivedStateOf {
        passing.isNotEmpty() && position.value in passing.first().fromMs - PASSING_BEFORE_MS until passing.last().fromMs
    } }
    LaunchedEffect(nearIt, passing) {
        if (!nearIt) { painted.clear(); return@LaunchedEffect }
        for (s in passing.filter { it.url.isNotEmpty() }) if (s.url !in painted) loadPainter(context, s.url)?.let { painted[s.url] = it }
    }
    val montageReady = remember(passing) { arrayOfNulls<Boolean>(1) }
    val stills = remember(scenes, show, map) {
        scenes.indices.filter { show.acts[it] == FanartDirector.Act.Stop }.mapNotNull { i ->
            val beats = map?.beat?.beatsMs
            val b = beats?.binarySearch(scenes[i].inMs.toDouble())?.let { if (it < 0) -it - 1 else it }
            StopRules.still(scenes[i], scenes.getOrNull(i + 1), if (beats != null && b != null && b in 0 until beats.size - 1) (beats[b + 1] - beats[b]).toLong() else null)
        }
    }
    LaunchedEffect(shape, show) { if (map?.complete == true) log.i { "$title: ${shape.describe()}. ${show.describe()}, signs ${signs.size}, idea ${idea?.name?.lowercase() ?: "none"}, moment ${moment?.let { "${it.atMs / 60_000}:${(it.atMs / 1_000 % 60).toString().padStart(2, '0')}" } ?: "none"}" } }
    fun voiceOf(i: Int) = voices?.getOrNull(sceneLines.indexOf(i)) ?: 0
    val duels = remember(show, voices) { DuelRules.moves(scenes, show.acts, ::voiceOf) }
    // Where the album goes on, the portrait is done before that, or there is none.
    val last = show.portrait?.let { scenes[it] }?.let { s -> if (endsAt == null) s else s.copy(outMs = endsAt).takeIf { endsAt - s.inMs >= PORTRAIT_LEAST_MS } }
    fun windowed(i: Int) = scenes.getOrNull(i)?.takeIf { show.acts.getOrNull(i) == FanartDirector.Act.Window }
    var mosaic by remember { mutableStateOf<StageMosaic?>(null) }
    val written = remember { Animatable(0f) }
    val soon by remember(last) { derivedStateOf { last != null && position.value > last.inMs - PORTRAIT_BEFORE_MS } }
    LaunchedEffect(art, soon, scenes, high, FanartInk.Accent, frame) {
        if (!soon || art == null) {
            written.snapTo(0f)
            mosaic = null
            return@LaunchedEffect
        }
        if (mosaic?.url != art) written.snapTo(0f)
        val text = scenes.filter { it.kind == FanartShowRules.Kind.Line }.joinToString(" ") { s -> s.words.joinToString(" ") { it.text } }
        val made = runCatching { makeMosaic(context, art, text, high, resolver, font, FanartInk.Accent, frame = frame) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull() ?: return@LaunchedEffect
        mosaic = made
        written.animateTo(1f, tween(FanartMotion.FADE_MS))
    }
    /** How much brighter the picture is than it has to be under words. */
    fun light(now: Long): Float {
        if (piles.any { it.owns(now) }) return .42f * choreography.reveal(now)
        val owner = choreography.at(now)?.lead
        if (owner == StageChoreography.Lead.Montage || owner == StageChoreography.Lead.Treatment) return 0f
        val i = FanartShowRules.sceneAt(scenes, now)
        val window = maxOf(windowed(i - 1)?.let { FanartDirector.windowLight(it.words.last(), it.outMs, now) } ?: 0f, windowed(i)?.let { FanartDirector.windowLight(it.words.last(), it.outMs, now) } ?: 0f)
        // The next picture is already under the black page of the way over.
        val over = if (endsAt != null && film?.follows == true && now >= endsAt + FanartDirector.OPEN_MS) 1f else if (film != null && film.number > 1 && scenes.first().outMs > OPENED_MS) 1f - FanartDirector.smooth(now / OPENED_MS) else 0f
        return maxOf(window, over, if (last != null && mosaic != null) FanartDirector.photo(FanartShowRules.through(last, now)) * written.value else 0f)
    }
    // Nothing else may change the picture while it is looked at itself.
    val looking by remember(scenes, show) { derivedStateOf { windowed(at)?.let { position.value >= it.words.last().fromMs } == true || last != null && mosaic != null && position.value >= last.inMs } }
    SideEffect {
        FanartStageMemory.light = { light(position.value) }
        // fork:stage-taste - what "More of this" is about: the greatest thing on the page now, or a moment ago.
        FanartStageMemory.doing = {
            val now = position.value
            val i = FanartShowRules.sceneAt(scenes, now)
            fun own(n: Int) = show.acts.getOrNull(n)?.takeIf { it != FanartDirector.Act.Poster && scenes[n].kind == FanartShowRules.Kind.Line }?.name
            when {
                moment != null && now in moment.calmFrom..moment.endMs + 1_500L -> StageTaste.MOMENT
                treatments.any { now in it.fromMs until it.toMs } -> when (treatments.first { now in it.fromMs until it.toMs }.kind) {
                    StageTreatments.KindOf.Letters -> StageTaste.LETTER_MATCH
                    StageTreatments.KindOf.ContactSheet -> StageTaste.CONTACT_SHEET
                    StageTreatments.KindOf.RackFocus -> StageTaste.RACK_FOCUS
                }
                own(i) != null -> own(i)
                place.place != null && SoloRules.there(scenes.getOrNull(i), now) > 0f -> StageTaste.SOLO
                now - (scenes.getOrNull(i)?.inMs ?: 0L) < 2_500L && own(i - 1) != null -> own(i - 1)
                idea != null && IdeaRules.level(hooks, now) > 0.05f -> StageTaste.IDEA
                else -> null
            }
        }
    }
    val cut = cutout.cut
    // A chorus is pink only with somebody on the page: without them the picture stays, and only the slash goes over it. It
    // does not turn pink halfway either, when they are found later.
    fun pageAt(ms: Long): ClosedFloatingPointRange<Float>? {
        val lead = choreography.at(ms)?.lead
        if (lead != null && lead != StageChoreography.Lead.Finale) return null
        val curtain = score.curtain(ms)
        if (curtain != null) return if (lead == StageChoreography.Lead.Finale && curtain > 0f) 0f..curtain else null
        return choreography.pageTime(ms, choruses)?.let { FanartShowRules.pink(choruses, it) }
    }
    val chorus by remember(choruses, score) { derivedStateOf {
        if (score.curtain(position.value) != null) choruses.size else choruses.indexOfLast { position.value >= it.first }
    } }
    val turns = remember(chorus, choruses) { mutableStateOf(cut?.image != null) }
    val paged = turns.value && cut?.image != null
    val held by remember(choruses, score, choreography) { derivedStateOf {
        pageAt(position.value) != null
    } }
    SideEffect {
        if (cut?.image == null) turns.value = false
        FanartStageMemory.pink = paged && held || looking
    }
    DisposableEffect(Unit) { onDispose { FanartStageMemory.pink = false; FanartStageMemory.light = null; FanartStageMemory.doing = null } }

    val matchLayouts = remember(treatments, scenes, heavy, measurer) {
        treatments.filter { it.kind == StageTreatments.KindOf.Letters }.associateWith { cue ->
            (scenes[cue.first].words.single().text + scenes[cue.last].words.single().text).toSet()
                .associateWith { ch -> measurer.measure(ch.toString(), heavy, softWrap = false, maxLines = 1) }
        }
    }
    val focusPlanes = remember(place.place, cut, art, cutout.url) {
        val depth = place.place?.takeIf { it.url == art }
        val faceBox = cut?.takeIf { cutout.url == art }?.faces?.firstOrNull()
        if (depth == null || faceBox == null) null else runCatching {
            val near = depth.depth(cut?.eyes?.let { eyes ->
                val dx = (faceBox.right - faceBox.left) * .28f
                val dy = (faceBox.bottom - faceBox.top) * .12f
                FanartShowRules.Box(maxOf(0f, eyes.x - dx), maxOf(0f, eyes.y - dy),
                    minOf(1f, eyes.x + dx), minOf(1f, eyes.y + dy))
            } ?: faceBox)
            val far = minOf(depth.depth(FanartShowRules.Box(0.04f, 0.12f, 0.22f, 0.50f)),
                depth.depth(FanartShowRules.Box(0.78f, 0.12f, 0.96f, 0.50f)))
            StageTreatments.focusPlanes(near, far)
        }.getOrNull()
    }
    val vision = remember(looks[art], frame, high) {
        looks[art]?.takeIf { it.field != null }?.let { StageVision.Projection(it, frame, high) }
    }
    val thin = remember(font) { TextStyle(fontFamily = font, fontWeight = FontWeight.Light, fontSize = SET.sp, letterSpacing = (SET * 0.03f).sp) }

    val fine = remember(font) { TextStyle(fontFamily = font, fontWeight = FontWeight.ExtraLight, fontSize = SET.sp, letterSpacing = (SET * -0.02f).sp) }
    val voiced = fanartVoiceFamily()
    val weights = remember(voiced) { VOICE_WEIGHTS.map { heavy.copy(fontFamily = voiced, fontWeight = FontWeight(it)) } }

    // Once fitted, the actual lyric cells, photo pan and mask survive incidental
    // metadata refreshes until this act ends. A seek may decline an unarmed effect.
    data class HeldWorld(val scene:Int,val hero:String,val visual:WorldVisual,val cut:StageCutout?,val maskFrame:PictureFrame)
    var heldWorld by remember(scenes) { mutableStateOf<HeldWorld?>(null) }
    val armDue by remember(upcomingWorld,scenes,position) { derivedStateOf {
        upcomingWorld?.takeIf { i -> position.value>=scenes[i].inMs-StageWorldDelivery.HOLD_LEAD }
    } }
    val maskSettled by remember(cut,cutout,art,frame) { derivedStateOf {
        cut?.image!=null && cutout.url==art && cutout.frame==frame &&
            cutout.alpha.value>=.98f && cutout.words.value>=.98f
    } }
    // Preflight runs before the sung words, not inside a 120ms Canvas window.
    // A seek into an unprepared scene remains an ordinary poster.
    LaunchedEffect(armDue,worldReady,art,frame,high,cut,maskSettled,choreography,worldTick,reduced) {
        val i=armDue ?: return@LaunchedEffect
        val slot=worldBook.slot(i) ?: return@LaunchedEffect
        if(worldBook.failed(i) || reduced) return@LaunchedEffect
        if(heldWorld?.scene==i && heldWorld?.hero==art && heldWorld?.visual?.tall==high) return@LaunchedEffect
        val sc=scenes[i]; val act=slot.act
        val clock=position.value
        fun reject(reason:StageWorldDelivery.Reason) { updateWorld(worldBook.reject(i,clock,reason)) }
        val available=worldReady?.takeIf { it.scene==i && it.hero==art }
        val readyMask=act!=FanartDirector.Act.DoubleExposure || maskSettled
        if(clock>=StageWorldDelivery.deadline(sc)) {
            reject(when {
                available==null -> StageWorldDelivery.Reason.AssetsMissed
                !readyMask -> StageWorldDelivery.Reason.MaskMissing
                else -> StageWorldDelivery.Reason.Deadline
            });return@LaunchedEffect
        }
        if(available==null || !readyMask) return@LaunchedEffect
        val f=looks[art] ?: return@LaunchedEffect
        if(!f.allows(act) || !StageQuality.framingGrade(f,frame,high).clear) {
            reject(StageWorldDelivery.Reason.UnsafeArt);return@LaunchedEffect
        }
        val owner=StageWorldDelivery.owner(sc,choreography.spans,piles)
            ?: if(endsAt!=null && sc.outMs>=endsAt) "closing sequence" else null
        if(owner!=null) {
            updateWorld(worldBook.reject(i,clock,StageWorldDelivery.Reason.Ownership,owner=owner))
            return@LaunchedEffect
        }
        val who=cut?.let { singer(it,high,cutout.frame) }
        val body=if(maskSettled) who?.behind else null
        val laid=sc.words.map { measurer.measure(it.text,heavy,softWrap=false,maxLines=1) }
        val giant=if(act==FanartDirector.Act.TypeArchitecture) StageWorlds.keyword(sc)?.let { n ->
            measurer.measure(sc.words[n].text.uppercase(),heavy,softWrap=false,maxLines=1)
        } else null
        fun metric(l:TextLayoutResult)=MonumentRules.Glyph(l.size.width/SET,l.firstBaseline/SET,(l.size.height-l.firstBaseline)/SET)
        var why="unknown composition veto"
        val visual=worldVisual(act,sc,available,laid.map(::metric),frame,high,giant,body) { why=it }
        if(visual==null) {
            log.i { "Stage world ${act.name}: scene $i geometry veto: $why" }
            reject(StageWorldDelivery.Reason.UnsafeGeometry);return@LaunchedEffect
        }
        val hero=art ?: return@LaunchedEffect
        heldWorld=HeldWorld(i,hero,visual,cut.takeIf { body!=null },cutout.frame)
        updateWorld(worldBook.phase(i,StageWorldDelivery.Phase.Composed,hero))
        onWorldHold(StageWorldDelivery.ArtHold(hero,sc.inMs-StageWorldDelivery.HOLD_LEAD,sc.outMs))
        log.i { "Stage world ${act.name}: scene $i composition-ready; committed full-cover artwork and measured lyric cells" }
    }
    LaunchedEffect(heldWorld,art,high,reduced,worldTick) {
        val h=heldWorld ?: return@LaunchedEffect
        val sc=scenes[h.scene];val clock=position.value
        if(worldBook.slot(h.scene)==null && clock<sc.inMs) {
            heldWorld=null;onWorldHold(null)
        } else if(art!=h.hero && clock in sc.inMs-StageWorldDelivery.HOLD_LEAD until sc.outMs) {
            updateWorld(worldBook.reject(h.scene,clock,StageWorldDelivery.Reason.ManualArt))
            heldWorld=null;onWorldHold(null)
        } else if(high!=h.visual.tall || reduced || clock>=sc.outMs || clock<sc.inMs-StageWorldDelivery.HOLD_LEAD) {
            if(high!=h.visual.tall && clock<sc.outMs) updateWorld(worldBook.reject(h.scene,clock,StageWorldDelivery.Reason.UnsafeGeometry))
            if(clock<sc.inMs-StageWorldDelivery.HOLD_LEAD) updateWorld(worldBook.unarm(h.scene))
            heldWorld=null;onWorldHold(null)
        }
    }
    DisposableEffect(scenes) { onDispose { onWorldHold(null) } }
    val ready = remember(unleashed, story, smartTypography, piles, scenes, show, narrative, map, place.place, cut, cutout.frame, high, heavy, measurer, art, looks, frame, heldWorld) { HashMap<Int, ShowScene>() }
    fun scene(i: Int): ShowScene? = scenes.getOrNull(i)?.let { s ->
        ready.getOrPut(i) {
            val who = cut?.let { singer(it, high, cutout.frame) }
            val face = who?.faces?.firstOrNull()?.takeIf { it.left > 120f && it.right < PAGE - 120f && it.right - it.left < 900f }
            val mouth = cut?.let { c -> c.mouth?.let { m -> crop(c, high, cutout.frame).let { (corner, area) -> Offset(corner.x + m.x * area.width, corner.y + m.y * area.height) } } }
                ?: face?.let { Offset((it.left + it.right) / 2f, it.top + (it.bottom - it.top) * 0.78f) }
            val planned = if (piles.any { it.overlaps(s.inMs, s.outMs) }) FanartDirector.Act.Poster
                else show.acts.getOrElse(i) { FanartDirector.Act.Poster }
            // Without somebody a line for them is a poster, and only a face that is near speaks.
            val near = face != null && face.bottom - face.top >= FACE_NEAR
            // fork:words-inside - only where the depth of this picture is known by now.
            val inside = if (planned != FanartDirector.Act.Inside || face == null || s.words.isEmpty()) null else place.place?.takeIf { it.url == cutout.url }?.let { p ->
                val (corner, area) = crop(cut, high, cutout.frame)
                fun share(b: FanartShowRules.Box) = FanartShowRules.Box((b.left - corner.x) / area.width, (b.top - corner.y) / area.height, (b.right - corner.x) / area.width, (b.bottom - corner.y) / area.height)
                InsideRules.of(face, who.faces, high, { p.depth(share(it)) }, { b, than -> p.nearer(share(b), than) })
            }
            var held = when {
                FanartDirector.portraitFallback(planned, near) != planned || planned == FanartDirector.Act.Fill && cut?.image == null -> FanartDirector.Act.Poster
                planned == FanartDirector.Act.Inside && inside == null -> FanartDirector.Act.Poster
                planned == FanartDirector.Act.Count && s.words.none { NumberRules.of(it.text) != null } || planned == FanartDirector.Act.Mirror && s.words.size < 2 -> FanartDirector.Act.Poster
                else -> planned
            }
            val growth = if (reduced || s.words.isEmpty() || s.kind != FanartShowRules.Kind.Line) Growth.NONE else Growth.at(hooks, s.words.first().fromMs)
            // fork:third-act - the second of two people who talk has letters of their own, and near a change each has a side.
            val voice = if (reduced || held != FanartDirector.Act.Poster || s.kind != FanartShowRules.Kind.Line) null else voices?.let { voiceOf(i) }
            val talks = voice != null && voice != 2 && sceneLines.indexOf(i).let { n -> (n - TALK_NEAR..n + TALK_NEAR).any { voices?.getOrNull(it)?.let { v -> v != voice } == true } }
            val whisper = held == FanartDirector.Act.Whisper
            val rawCue = narrative?.cues?.getOrNull(i)?.takeIf {
                !reduced && held == FanartDirector.Act.Poster && s.kind == FanartShowRules.Kind.Line &&
                    piles.none { p -> p.overlaps(s.inMs, s.outMs) }
            }
            val cue = if (unleashed && rawCue != null && !talks)
                StageUnleashed.phrase(rawCue, story.beat(s.words.firstOrNull()?.fromMs ?: s.inMs), StageReview.fast(s))
                else rawCue
            val style = when {
                whisper -> thin
                cue == null || talks -> heavy
                else -> heavy.copy(fontWeight = FontWeight(cue.weight),
                    letterSpacing = (SET * (if (cue.theme == StageStory.Theme.Distance) -.02f + .05f * cue.strength
                        else if (cue.weight <= 500) .005f else -TIGHT) +
                        SET * (cue.production?.tracking ?: 0f)).sp)
            }
            val typography = if (smartTypography && cue != null && !talks && voice != 1)
                StageTypography.plan(s.words, cue.mark, cue.weight, StageReview.fast(s), high)
            else null
            val laid = s.words.mapIndexed { n, word ->
                val text = if (voice == 1) word.text.lowercase().takeIf { it.length == word.text.length } ?: word.text
                    else word.text
                val type = when {
                    voice == 1 -> fine
                    typography == null -> style
                    else -> style.copy(fontWeight = FontWeight(typography.weight(n)),
                        letterSpacing = (style.letterSpacing.value + SET * typography.tracking).sp)
                }
                measurer.measure(text, type, softWrap = false, maxLines = 1)
            }
            // Real font metrics, no fake cutout and no decorative text boxes.
            val monument = if (held == FanartDirector.Act.Monument && !reduced &&
                cut?.image != null && cutout.url == art && cutout.frame == frame && who?.behind != null) {
                MonumentRules.keyword(s)?.let { keyword ->
                    val t = s.words[keyword].text.uppercase()
                    val giant = measurer.measure(t, heavy, softWrap = false, maxLines = 1)
                    fun metric(l: TextLayoutResult) = MonumentRules.Glyph(l.size.width / SET, l.firstBaseline / SET, (l.size.height - l.firstBaseline) / SET)
                    MonumentRules.plan(keyword, laid.map(::metric), metric(giant), who.faces, high, who.behind)
                        ?.let { MonumentVisual(it, giant) }
                }
            } else null
            if (held == FanartDirector.Act.Monument && monument == null) held = FanartDirector.Act.Poster
            val fixed=heldWorld?.takeIf { h->h.scene==i && h.hero==art && h.visual.tall==high && h.visual.act==held }
            val world=fixed?.visual
            if(held in StageWorlds.acts && world==null) held=FanartDirector.Act.Poster
            val firsts = s.words.mapIndexed { n, w -> if (w.text.isEmpty()) 0f else laid[n].getBoundingBox(0).width / SET }
            val band = held == FanartDirector.Act.Band
            val widths = laid.map { it.size.width / SET }
            val cells = if (world != null) world.foreground else if (monument != null) monument.plan.foreground else if (whisper) whisperCells(laid.map { it.size.width / SET }) else if (band) s.words.indices.map { n ->
                bandCell(FanartShowRules.poster(listOf(laid[n].size.width / SET), listOf(firsts[n]), who, listOf(FanartShowRules.hasTail(s.words[n].text))).single())
            } else if (held == FanartDirector.Act.Mirror) RoomRules.mirror(widths, who?.faces.orEmpty())
            else if (held == FanartDirector.Act.Rapid) widths.map { w -> RoomRules.best(who?.faces.orEmpty(), w, 1f, 430f).let { (box, _) -> RoomRules.cells(listOf(w), box.copy(bottom = minOf(box.bottom, 760f)), 0.5f, 430f).single() } }
            else if (talks) RoomRules.cells(widths, RoomRules.side(voice == 1, who?.faces.orEmpty()), if (voice == 1) 1f else 0f)
            else if (held == FanartDirector.Act.Inside) RoomRules.cells(widths, inside!!.box, 0.5f, 380f)
            // In front of everybody, and beside the face.
            else if (held == FanartDirector.Act.Mouth) FanartShowRules.poster(widths, firsts, FanartShowRules.Singer(who!!.faces, null), s.words.map { FanartShowRules.hasTail(it.text) })
            else {
                val subject = who ?: StageQuality.faces(looks[art], frame, high).takeIf { it.isNotEmpty() }
                    ?.let { FanartShowRules.Singer(it, null) }
                FanartShowRules.poster(widths, firsts, subject, s.words.map { FanartShowRules.hasTail(it.text) },
                    quick = StageReview.fast(s), vision = vision, typography = typography).map { cell ->
                        val set = cell.grown(growth.size * (cue?.size ?: 1f))
                        // Begin a recurring phrase in front, then permit the measured cutout to wrap it.
                        if (cue != null && cue.total > 1 && cue.motif == 1 && subject?.faces.orEmpty().none { faceBox ->
                            faceBox.shared(FanartShowRules.Box(set.x, set.base - set.size * FanartShowRules.CAP,
                                set.x + set.width, set.base + set.size * .2f)) > 0f
                        })
                            set.copy(front = true) else set
                    }
            }
            val protectedFaces = if (cue == null) emptyList() else
                who?.faces?.takeIf { it.isNotEmpty() } ?: StageQuality.faces(looks[art],frame,high)
            ShowScene(
                s,
                s.words.mapIndexed { n, w -> ShowWord(w, cells[n], laid[n], landing(w, map)).also { item ->
                    if (band || held == FanartDirector.Act.Force)
                        item.weights = weights.map { style -> measurer.measure(w.text, style, softWrap = false, maxLines = 1) }
                    if (cue != null) item.choice = StageGestureAssessment.choose(
                        StageKinetics.choose(cue,w.held,w.toMs-w.fromMs),n,cells,protectedFaces,vision,high,w.held,w.text.hashCode())
                } },
                held,
                SceneMore(
                    growth, face, who?.faces.orEmpty(), mouth,
                    digits = if (held == FanartDirector.Act.Count) s.words.map { w -> NumberRules.of(w.text)?.let { measurer.measure(it, heavy, softWrap = false, maxLines = 1) } } else emptyList(),
                    hits = if (held == FanartDirector.Act.Rapid) RapRules.hits(s.words) else emptyList(),
                    foot = if (held == FanartDirector.Act.Count || held == FanartDirector.Act.Rapid) whisperCells(widths, 70f, 880f, 1_640f) else emptyList(),
                    inside = inside,
                    monument = monument,
                    world = world,
                ),
                cue,
            )
        }
    }
    // The pages that are set in another way: the lines of a fight, those that have grown, and the word the next song is seen through.
    val fought = remember(scenes, show, high, heavy, measurer) { HashMap<Int, DuelLine>() }
    val grown = remember(scenes, show, high, heavy, measurer) { HashMap<Int, SetLine>() }
    val over = remember(scenes, endsAt, durationMs, heavy, measurer) {
        if (endsAt == null) null else FilmRules.word(scenes)?.let { w -> ShowWord(FilmRules.window(w, endsAt, durationMs), FanartShowRules.Cell(0f, 0f, SET, 0f, 0), measurer.measure(w, heavy, softWrap = false, maxLines = 1)) }
    }
    val album by produceState(emptyList<FloatArray?>(), film, endsAt) {
        if (film != null && !film.follows && endsAt != null) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { albumLoudness(film.songs.map { it.first }, 40) }
    }
    val chapter = remember(film, font, measurer) {
        film?.let { measurer.measure("Song ${it.number} of ${it.of}", TextStyle(fontFamily = font, fontWeight = FontWeight.Light, fontSize = 38.sp), softWrap = false, maxLines = 1) }
    }
    // fork:third-act - four lines of rap on one page.
    val rhymed = remember(ready) { HashMap<Int, RhymePage?>() }
    fun rhymePage(i: Int): RhymePage? {
        if (show.acts.getOrNull(i) != FanartDirector.Act.Rhyme) return null
        var first = i
        while (show.acts.getOrNull(first - 1) == FanartDirector.Act.Rhyme) first--
        val from = first + (i - first) / RapRules.PAGE_LINES * RapRules.PAGE_LINES
        return rhymed.getOrPut(from) {
            val rhymes = RapRules.rhymes(scenes, List(RapRules.PAGE_LINES) { from + it }) ?: return@getOrPut null
            val laid = rhymes.scenes.map { l -> scenes[l].words.map { measurer.measure(it.text, heavy, softWrap = false, maxLines = 1) } }
            val widest = laid.maxOf { l -> l.sumOf { it.size.width.toDouble() }.toFloat() / SET + FanartShowRules.GAP * 1.2f * (l.size - 1) }
            val (box, size) = RoomRules.best(cut?.let { singer(it, high, cutout.frame).faces }.orEmpty(), widest, RHYME_LEAD * RapRules.PAGE_LINES, 170f, foot = 1_010f)
            val top = (box.top + box.bottom) / 2f - size * RHYME_LEAD * RapRules.PAGE_LINES / 2f
            RhymePage(
                rhymes,
                rhymes.scenes.mapIndexed { l, scene ->
                    var x = box.left + (box.right - box.left - widest * size) / 2f
                    scenes[scene].words.mapIndexed { n, w ->
                        val wide = laid[l][n].size.width / SET * size
                        ShowWord(w, FanartShowRules.Cell(x, top + size * (RHYME_LEAD * l + 1.05f), size, wide, l), laid[l][n]).also { x += wide + FanartShowRules.GAP * 1.2f * size }
                    }
                },
                scenes[from].inMs, scenes[from + RapRules.PAGE_LINES - 1].outMs,
            )
        }
    }
    // Kept when the picture changes: the lines they came from need not be set again for them.
    val fallen = remember(piles, heavy, measurer, high) { HashMap<Int, ShowWord>() }
    fun fallenWord(i: Int, n: Int): ShowWord? = scenes.getOrNull(i)?.words?.getOrNull(n)?.let { w ->
        fallen.getOrPut(i * 1_000 + n) { scene(i)?.words?.getOrNull(n) ?: measurer.measure(w.text, heavy, softWrap = false, maxLines = 1).let { l -> ShowWord(w, FanartShowRules.Cell(PAGE / 2f, 540f, 120f, l.size.width / SET * 120f, 0), l) } }
    }
    val fills = remember(ready) { HashMap<Int, List<Tile>>() }
    // The next one is set before it is wanted.
    // Set current and next lyric layouts outside the draw pass; keep all layers on the same cached layout.
    remember(at, ready) { scene(at); scene(at + 1) }

    // The quality monitor reads the real measured lyric cells, not a second lyric layout.
    // Query on a trivia boundary or changed picture/plan, never on every animation frame.
    val inspect by rememberUpdatedState<(Long, Long) -> StageQuality.Occupancy>({ from, to ->
        val first = (FanartShowRules.sceneAt(scenes, (from - 400L).coerceAtLeast(0L)) - 1).coerceAtLeast(0)
        val indices = (first until scenes.size).takeWhile { scenes[it].inMs <= to + 400L }
            .filter { scenes[it].outMs >= from - 400L && scenes[it].words.isNotEmpty() }
        val upcoming = shots?.shots.orEmpty().filter { it.fromMs in from..to }.map { it.url }
        val faces = cut?.let { singer(it, high, cutout.frame).faces }.orEmpty() +
            (listOfNotNull(art) + upcoming).distinct().flatMap { url ->
                StageQuality.faces(looks[url], frames[url] ?: PictureFrame.NONE, high)
            }
        val broad = upcoming.any { it != art } || indices.size > 12
        val words = if (broad && indices.isNotEmpty()) {
            listOf(FanartShowRules.Box(36f, 118f, PAGE - 36f, minOf(high - 36f, 930f)))
        } else indices.take(12).flatMap { n ->
            val h = scene(n) ?: return@flatMap emptyList()
            StageQuality.words(h.words.map { it.cell }, h.act !in setOf(FanartDirector.Act.Poster, FanartDirector.Act.Weight,
                FanartDirector.Act.Band, FanartDirector.Act.Whisper, FanartDirector.Act.Mirror, FanartDirector.Act.Monument) + StageWorlds.acts, high)
        }
        StageQuality.Occupancy(faces, words)
    })
    DisposableEffect(quality, art, cut, cutout.frame, high, show, shots, frames) {
        val reader: (Long, Long) -> StageQuality.Occupancy = { from, to -> inspect(from, to) }
        quality?.bind(reader)
        onDispose { quality?.unbind(reader) }
    }

    Canvas(modifier.fillMaxSize()) {
        val unit = size.width / PAGE
        if (unit <= 0f) return@Canvas
        val tall = size.height / unit
        if (tall != high) {
            high = tall
            // Invalidate measured lyric cells immediately on viewport change, not one frame later.
            ready.clear()
        }
        // fork:third-act - where a line says stop, everything does.
        val clock = position.value
        val running = piles.firstOrNull { it.owns(clock) }
        performance?.visible = if (running != null && clock >= running.burstMs) StagePersonality.BURST else 0
        val lead = choreography.at(clock)?.lead
        val now = if (lead != null && lead != StageChoreography.Lead.Phrase) clock else StopRules.shown(stills, clock)
        val curtain = score.curtain(now)?.takeIf { lead == StageChoreography.Lead.Finale }
        val turn = pageAt(now)
        val window = windowed(at)?.takeIf { lead == StageChoreography.Lead.Phrase || lead == null }?.let { s -> FanartDirector.window(s.words.last(), s.outMs, now) }
        // fork:big-moment - the faces go by before the page turns.
        val music = parts?.takeIf { it.has(now) }
        val motion = story.frame(now, if (reduced) 0f else FanartShowRules.pulse(map?.sinceLast(Onset.KICK, now, 500L)), music?.level(Part.Bass, now) ?: 0f, music?.level(Part.Voice, now) ?: 0f, reduced)
        // Stay with the same face in the build: the camera is the hero, not a second montage competing with it.
        val montage = if (lead != StageChoreography.Lead.Montage) {
            montageReady[0] = null
            false
        } else montageReady[0] ?: passing.all { it.url.isEmpty() || it.url in painted }.also { montageReady[0] = it }
        val face = if (!montage) null else passing
            .indexOfLast { now >= it.fromMs }.takeIf { it in 0 until passing.lastIndex }
            ?.let { passing[it] }?.takeIf { it.url in painted }
        val calm = moment?.calm(now) ?: 0f
        val pink = turn?.takeIf { paged && face == null && (window == null || window.black < 1f) }
        val rest = StageChoreography.rest(story.impacts, now)
        val mix = StageChoreography.mix(motion.beat, lead, show.acts.getOrNull(at) != FanartDirector.Act.Poster,
            story.still, if (lead == null) maxOf(calm, rest) else 0f)
        val note = narrative?.cues?.getOrNull(at)?.takeIf { !reduced && lead == null }
        val priorNote = narrative?.cues?.getOrNull(at - 1)
        val blend = StageChoreography.smooth((now - scenes[at].inMs) / 500f)
        fun gain(a: Float?, b: Float?): Float = if (note == null) 1f else
            (a ?: 1f) * (1f - blend) + (b ?: 1f) * blend
        val restAfterBurst = if (production?.quietStart == true && lead == null)
            .44f + .56f * StageChoreography.smooth((now - 10000L) / 14000f) else 1f
        val decor = score.decor(now) * mix.accents * gain(priorNote?.decor, note?.decor) * restAfterBurst
        val travel = score.travel(now) * choreography.travel(now) * mix.camera * gain(priorNote?.motion, note?.motion) * (production?.camera ?: 1f)
        val kick = (motion.kick * travel * (production?.signature?.pulse ?: 1f) * (production?.profile?.pulse ?: 1f) * mix.pulse * gain(priorNote?.pulse, note?.pulse)).coerceAtMost(1f)
        val drop = if (lead == null) show.cuts.lastOrNull { now >= it.atMs } else null
        // fork:stage-place - at the end the camera is back, so that the words write the picture where it is.
        val seen = place.place?.takeIf { !reduced && place.there.value > 0f }
        // fork:solo-page
        val solo = if (seen == null) 0f else travel * SoloRules.there(scenes.getOrNull(at), now) * taste.share(StageTaste.SOLO).coerceAtMost(1f)
        val lens = if (reduced) motion.lens else StageCameraPlan.lens(motion.lens, story, shots, now)
        val base = StageCamera(lens.push, lens.x, lens.y)
        val steadyGroup = scene(at)?.act in StageWorlds.acts || frame.scale < 1f || (looks[art]?.faces?.size ?: cut?.faces?.size ?: 0) > 1
        val directed = if (seen == null || steadyGroup) StageCamera.STILL else CameraRules.at(base, moves, story.impacts, now, towards.x, towards.y)
        val listeningFrame = listening?.frame(now)
        val cameraShare = if (listeningFrame == null) 1f else 1f + (listeningFrame.camera - 1f) *
            score.decor(now) * LivingArtRules.clearance(now, choreography.spans)
        val still = directed.copy(push = directed.push.coerceIn(0f, 0.22f)).part(travel * cameraShare * place.moves.value * if (last == null) 1f else 1f - FanartDirector.smooth((now - last.inMs + 2_500L) / 2_500f))
        val camera = if (solo <= 0f || steadyGroup) still else still.copy(far = 0.07f * solo * (parts?.takeIf { it.has(now) }?.level(Part.Bass, now) ?: (kick * 0.6f)), near = 0.045f * solo * kick)
        val aligned = cutout.url == art && cutout.frame == frame &&
            (seen == null || (seen.url == art && place.frame == frame))
        // A falling word commits this shot through the last frame of the burst.
        // Draw live lyrics on their own clock before any chapter, montage or wipe can take over.
        if (visionTrace != null) {
            visionTrace.scene = at
            visionTrace.actual = ""
            visionTrace.decision = review.decisions.getOrNull(at)?.let {
                it.proposed.name + " → " + it.act.name + " · " + it.reason.take(120)
            }.orEmpty()
        }
        fun observed(name: String, primary: Boolean = false) {
            if (visionTrace != null) visionTrace.actual = (visionTrace.actual + " " + name).trim().take(180)
            if (!auditVisible) return
            val expected = if (primary && scenes[at].kind == FanartShowRules.Kind.Line) show.acts[at].name else null
            if (audit.hit(at, name, expected) && expected != null && expected != name)
                log.i { "Stage scene $at: $expected replaced by $name at playback" }
        }
        fun explain(active: String) {
            quality?.record(clock) {
                StageReview.describe(review, at, active, motion.beat, clock, choreography, shots, looks[art], frame, tall,
                    if (reduced) 0f else maxOf(travel, decor, kick)) +
                    StageCameraPlan.caption(art, looks[art], singleTake?.contains(clock) == true) + narrative?.caption(at).orEmpty() + production?.caption.orEmpty() +
                    listeningFrame?.label?.takeIf { it.isNotEmpty() }?.let { "\nAudio · " + it }.orEmpty() +
                    (if (unleashed) "\nUnleashed" else "") + audit.caption()
            }
        }
        // Artwork worlds own only the photo plane for one complete, readable lyric.
        // Same Stage controls and popup director sit above this Canvas, unchanged.
        val worldScene=scene(at)?.takeIf { h ->
            h.act in StageWorlds.acts && h.more.world!=null && !reduced && h.more.world.tall==tall &&
                heldWorld?.hero==art && heldWorld?.scene==at &&
                running==null && face==null && window==null && turn==null &&
                (drop==null || now>=drop.endMs) && (endsAt==null || now<endsAt) &&
                (lead==null || lead==StageChoreography.Lead.Phrase) &&
                (h.act!=FanartDirector.Act.DoubleExposure ||
                    heldWorld?.cut?.image!=null)
        }
        if(worldScene!=null) {
            val visual=worldScene.more.world!!
            var worked=false
            scale(unit,Offset.Zero) {
                val cutMask: (DrawScope.()->Unit)?=if(visual.act==FanartDirector.Act.DoubleExposure) {
                    {
                        val held=heldWorld!!
                        val c=held.cut!!
                        val (corner,area)=crop(c,tall,held.maskFrame)
                        drawImage(c.image!!,dstOffset=IntOffset(corner.x.roundToInt(),corner.y.roundToInt()),
                            dstSize=IntSize(area.width.roundToInt(),area.height.roundToInt()),
                            blendMode=androidx.compose.ui.graphics.BlendMode.DstIn,filterQuality=FilterQuality.Medium)
                    }
                } else null
                val portrait: (DrawScope.(Float)->Unit)?=heldWorld?.takeIf { it.cut?.image!=null }?.let { h ->
                    { amount ->
                        val c=h.cut!!
                        val (corner,area)=crop(c,tall,h.maskFrame)
                        drawImage(c.image!!,dstOffset=IntOffset(corner.x.roundToInt(),corner.y.roundToInt()),
                            dstSize=IntSize(area.width.roundToInt(),area.height.roundToInt()),alpha=amount.coerceIn(0f,1f),
                            filterQuality=FilterQuality.Medium,
                            colorFilter=ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(.90f,.90f,.90f,1f) }))
                    }
                }
                worked=!worldBook.failed(at) && drawWorld(visual,worldScene.scene,now,kick,dimmed(),portrait,cutMask)
                if(!worked) {
                    updateWorld(worldBook.reject(at,clock,StageWorldDelivery.Reason.RenderVeto,keep=true))
                    drawWorldPoster(visual,dimmed(),portrait)
                    monumentForeground(worldScene.words,now,FanartShowRules.come(worldScene.scene,now)*(1f-FanartShowRules.gone(worldScene.scene,now)))
                }
                if(worked) {
                    monumentForeground(worldScene.words,now,FanartShowRules.come(worldScene.scene,now)*(1f-FanartShowRules.gone(worldScene.scene,now)))
                    com.nuvio.app.core.ui.FirstDraws.saw(visual.act)
                    val next=worldBook.rendered(at,now,scenes)
                    if(next!=worldBook) {
                        updateWorld(next)
                        log.i { "Stage world ${visual.act.name}: rendered meaningful scene $at" }
                    }
                }
            }
            if(worked) {
                observed(worldScene.act.name, true)
                if(FanartStageMemory.commentary) explain(worldScene.act.name)
                return@Canvas
            }
            observed("Poster", true)
            // The verified held photo + fixed lyric fallback was drawn above. Never
            // switch back to a newly reframed base midway through the bar.
            return@Canvas
        }
        val attempt=heldWorld?.takeIf { it.scene==at && it.hero==art && clock>=scenes[at].inMs && clock<scenes[at].outMs }
        if(attempt!=null && worldScene==null && !worldBook.failed(at)) {
            val owner=when {
                running!=null -> "running pile"
                face!=null -> "active montage"
                window!=null -> "lyric window"
                turn!=null -> "chorus/page turn"
                drop!=null && now<drop.endMs -> "impact cut"
                endsAt!=null && now>=endsAt -> "closing sequence"
                lead!=null && lead!=StageChoreography.Lead.Phrase -> lead.name
                attempt.visual.tall!=tall -> "viewport changed"
                reduced -> "reduced motion"
                attempt.visual.act==FanartDirector.Act.DoubleExposure && attempt.cut?.image==null -> "cutout unavailable"
                else -> "world scene/layout unavailable"
            }
            updateWorld(worldBook.reject(at,clock,StageWorldDelivery.Reason.Ownership,keep=true,owner=owner))
        }
        // Monument is a single deliberately framed shot, not a layer of floating words.
        // Use the live real cutout with the same camera/frame as its full-screen photo.
        // If the cutout is not settled or another treatment owns the frame, the ordinary
        // lyric path below is the fallback. Never simulate segmentation.
        val monument = scene(at)?.takeIf { h ->
            h.act == FanartDirector.Act.Monument && h.more.monument != null && !reduced &&
                aligned && cutout.alpha.value >= .98f && cutout.words.value >= .98f && cut?.image != null &&
                running == null && face == null && window == null && turn == null &&
                (drop == null || now >= drop.endMs) && (endsAt == null || now < endsAt) &&
                (lead == null || lead == StageChoreography.Lead.Phrase)
        }
        if (monument != null) {
            observed("Monument", true)
            if (FanartStageMemory.commentary) explain("Monument")
            scale(unit, Offset.Zero) {
                val bright = dimmed().coerceIn(0f, 1f)
                // Hold the normal full-cover picture absolutely steady while typography is fitted.
                if (seen != null) drawRect(seen.picture(StageCamera.STILL, tall, place.frame, PlaceLook(bright = bright)),
                    Offset.Zero, Size(PAGE,tall), alpha = place.there.value)
                val alpha = FanartShowRules.come(monument.scene,now) * (1f-FanartShowRules.gone(monument.scene,now))
                monumentScenery(monument.more.monument!!, now, monument.scene, alpha, kick)
                val c = cut!!
                val (corner,area) = crop(c,tall,cutout.frame)
                val people = seen?.takeIf { it.url == cutout.url }?.people(c,StageCamera.STILL,tall,cutout.frame,PlaceLook(bright = .90f))
                if (people != null) drawRect(people,Offset.Zero,Size(PAGE,tall))
                else drawImage(c.image!!,dstOffset=IntOffset(corner.x.roundToInt(),corner.y.roundToInt()),
                    dstSize=IntSize(area.width.roundToInt(),area.height.roundToInt()), filterQuality=FilterQuality.Medium,
                    colorFilter=ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(.90f,.90f,.90f,1f) }))
                monumentForeground(monument.words,now,alpha)
                com.nuvio.app.core.ui.FirstDraws.saw(FanartDirector.Act.Monument)
            }
            return@Canvas
        }
        if (running != null) {
            observed("Word pile", true)
            if (FanartStageMemory.commentary) explain("Word pile")
            scale(unit, Offset.Zero) {
                if (seen != null) drawRect(
                    seen.picture(camera, tall, place.frame, PlaceLook(bright = dimmed().coerceIn(0f, 1f).let { it + (1f - it) * light(now) })),
                    Offset.Zero, Size(PAGE, tall), alpha = place.there.value
                )
                for (index in (at - 1)..at) {
                    val line = scene(index) ?: continue
                    if (line.scene.kind != FanartShowRules.Kind.Line) continue
                    val poster = if (line.act == FanartDirector.Act.Poster) line else ShowScene(line.scene, line.words)
                    act(poster, now, 1f, false, false, kick, map, reduced, tall, parts, cinemaBeat = motion.beat)
                    act(poster, now, 1f, true, false, kick, map, reduced, tall, parts, cinemaBeat = motion.beat)
                }
                pile(running, now, 1f, false, tall, kick, looks[art]?.field?.lightSide ?: 0f) { i, n -> fallenWord(i, n) }
            }
            return@Canvas
        }
        // A word window reveals the photograph alone. Keep both lyric layers, cutouts,
        // wipes and signs out of the aperture from the opening frame through the dive.
        val albumWindow = if (lead == null && film?.follows == true && endsAt != null &&
            now >= endsAt && durationMs > endsAt && over != null) {
            FanartDirector.window(over.word, durationMs - 250L, now)
        } else null
        val mask = albumWindow ?: window
        val glyph = if (albumWindow != null) over else if (window != null) scene(at)?.words?.lastOrNull() else null
        if (mask != null && glyph != null) {
            observed("Window", true)
            if (FanartStageMemory.commentary) explain("Window")
            com.nuvio.app.core.ui.FirstDraws.saw("the page seen through a word")
            scale(unit, Offset.Zero) {
                // The flat photo is already beneath the canvas. Match its light for depth-backed art.
                if (seen != null) {
                    val brightness = dimmed().coerceIn(0f, 1f).let { it + (1f - it) * light(now) }
                    drawRect(seen.picture(camera, tall, place.frame, PlaceLook(bright = brightness)),
                        Offset.Zero, Size(PAGE, tall), alpha = place.there.value)
                }
                seenThrough(glyph, mask, tall)
            }
            return@Canvas
        }
        val water = idea?.let { decor * IdeaRules.level(hooks, now) * taste.share(StageTaste.IDEA).coerceAtMost(1f) * (1f - calm) * (1f - light(now)) } ?: 0f
        // What a drop has cut does not come back whole.
        // And under the page of the way into the next song nothing stands.
        val closed = lead == null && film != null && endsAt != null && now >= endsAt + FanartDirector.OPEN_MS
        fun stands(i: Int) = !closed && (i == at || windowed(i) == null) && show.acts.getOrNull(i) !in APART && !(drop != null && drop.whole && drop.scene == i)
        val drawn = lead == null && last != null && mosaic != null && now >= last.inMs
        val current = scene(at)
        val ordinary = listOfNotNull(scene(at - 1)?.takeIf {
            // A fitted architectural shot owns its frame; do not overlap the adjacent lyric.
            it.act != FanartDirector.Act.Monument && it.act !in StageWorlds.acts && current?.act != FanartDirector.Act.Monument && current?.act !in StageWorlds.acts &&
                stands(at - 1) && FanartShowRules.gone(it.scene, now) < 1f
        }, current?.takeIf { stands(at) && !(drawn && written.value >= 1f) })
        val accentPath = (pink ?: turn?.takeIf { curtain != null && !paged })?.let {
            if (curtain == null || curtain >= 1f) pinkPage(it, tall)
            else pinkPage(0f..(curtain / 2f), tall).apply {
                addPath(pinkPage((1f - curtain / 2f)..1f, tall))
            }
        }
        val reveal = light(now)
        val treatment = treatments.firstOrNull { now in it.fromMs until it.toMs }?.takeIf {
            lead == StageChoreography.Lead.Treatment && !closed && !drawn && turn == null && window == null && face == null &&
                (drop == null || now >= drop.endMs) && taste.score(when (it.kind) {
                    StageTreatments.KindOf.Letters -> StageTaste.LETTER_MATCH
                    StageTreatments.KindOf.ContactSheet -> StageTaste.CONTACT_SHEET
                    StageTreatments.KindOf.RackFocus -> StageTaste.RACK_FOCUS
                }) > -StageTaste.MOST
        }
        val match = treatment?.takeIf { it.kind == StageTreatments.KindOf.Letters && it in matchLayouts &&
            show.acts.getOrNull(it.first) == FanartDirector.Act.Poster && show.acts.getOrNull(it.last) == FanartDirector.Act.Poster }
        val sheet = treatment?.takeIf { it.kind == StageTreatments.KindOf.ContactSheet }?.let { cue ->
            sheetReady?.takeIf { it.first == cue && it.second == art }?.third?.let { cue to it }
        }
        val focus = treatment?.takeIf { it.kind == StageTreatments.KindOf.RackFocus && seen?.url == art && art != null && focusPlanes != null &&
            show.acts.getOrNull(it.first) == FanartDirector.Act.Poster }
            ?.let { StageTreatments.focus(StageTreatments.phase(it, now)) }
        val focusDepth = focusPlanes?.let { StageTreatments.blend(it.first, it.second, focus?.towardFar ?: 0f) } ?: 0f
        val focusAmount = focus?.amount ?: 0f
        val here = if (match == null) ordinary else emptyList()
        if (performance != null && (match != null || sheet != null || focus != null) && treatment != null)
            performance.visible = StagePersonality.flag(treatment.kind)
        val link = if (note?.echo != null && current != null && current in here && turn == null &&
            now - current.scene.inMs in 0L..300L && treatment == null && !drawn && !closed)
            inherit(scene(at - 1), current, note.echo, now) else null
        val edit = pairReady?.takeIf { ready ->
            !reduced && editPlan != null && ready.pair == pairDue && ready.pair.after == art &&
                clock - ready.pair.at in 0L until editPlan.duration &&
                lead == null && treatment == null && turn == null && !closed && !drawn &&
                (drop == null || now >= drop.endMs) && here.none { it.act == FanartDirector.Act.Fill || it.act == FanartDirector.Act.Inside }
        }
        val editPhase = if (edit != null && editPlan != null) (clock-edit.pair.at)/editPlan.duration.toFloat() else 1f
        val artGain = if (lighting != null && lead == null &&
            edit == null && face == null && turn == null && !drawn && !closed && mask == null &&
            (drop == null || now >= drop.endMs) && (seen == null || (seen.url == art && place.frame == frame)) &&
            (endsAt == null || now < endsAt) && here.none { it.act == FanartDirector.Act.Fill || it.act == FanartDirector.Act.Inside }
        ) LivingArtRules.strength(now, durationMs, story.cue(now)?.tone(now)?.energy ?: 0f,
            decor * (1f - calm) * (1f - reveal) * LivingArtRules.clearance(now, choreography.spans) * (listeningFrame?.light ?: 1f)) else 0f
        // Desaturate the background only. A separately drawn singer keeps the original colour.
        val silver = if (lighting?.mode == LivingArtMode.Noir) artGain * .92f else 0f
        if (auditVisible) {
            if (sheet != null) observed("Contact sheet", true)
            else if (match != null) observed("Letter match", true)
            else if (current != null && scenes[at].kind == FanartShowRules.Kind.Line && !closed && !drawn &&
                FanartShowRules.come(current.scene, now) * cutout.words.value > .05f) {
                if (drop?.whole == true && drop.scene == at) observed("Drop", true)
                else if (current.act in StageWorlds.acts || current.act == FanartDirector.Act.Monument) observed("Poster", true)
                else observed(current.act.name, true)
            }
            if (edit != null) observed("Photo edit")
            if (focus != null) observed("Rack focus")
            if (face != null) observed("Montage")
            if (curtain != null) observed("Curtain")
            if (pink != null) observed("Page turn")
            if (drawn) observed("Mosaic")
            if (artGain > .01f) observed("Living art")
            if (current != null && current.act == FanartDirector.Act.Poster) {
                val active = current.words.firstOrNull { it.choice != null && now in it.word.fromMs until it.word.toMs }
                active?.choice?.let { observed(it.gesture.name) }
            }
        }
        if (FanartStageMemory.commentary) explain(when {
            edit != null -> "Photo · " + editPlan?.cut?.name
            sheet != null -> "Contact sheet"
            focus != null -> "Rack focus"
            match != null -> "Letter match"
            face != null -> "Montage"
            curtain != null -> "Curtain"
            pink != null -> "Page turn"
            drawn -> "Mosaic"
            drop != null && now < drop.endMs -> "Drop"
            else -> current?.words?.firstOrNull { it.choice != null && now in it.word.fromMs until it.word.toMs }?.let { active ->
                val choice = active.choice!!
                val timing = active.delivery(parts)
                choice.gesture.name + " · " + (choice.gain*100).roundToInt() + "%" +
                    (if (timing == null) "" else " · " + timing.beats.size + (if (timing.measured) " vocal" else " estimated"))
            } ?: current?.act?.name ?: "Hold"
        })
        if (sheet != null) {
            scale(unit, Offset.Zero) { contactSheet(sheet.second, StageTreatments.phase(sheet.first, now), tall) }
            return@Canvas
        }
        scale(unit, Offset.Zero) {
            if (seen != null) {
                val b = dimmed().coerceIn(0f, 1f).let { it + (1f - it) * reveal }
                drawRect(seen.picture(camera, tall, place.frame, PlaceLook(bright = b, gray = silver, focusAmount = focusAmount, focusDepth = focusDepth)), Offset.Zero, Size(PAGE, tall), alpha = place.there.value)
            }
            if (artGain > 0f) lighting?.paint(this, now, artGain)
            if (unleashed && !reduced && lead == null && edit == null && face == null && turn == null &&
                !closed && !drawn && mask == null && treatment == null && (drop == null || now >= drop.endMs) &&
                (endsAt == null || now < endsAt) && here.none { it.act == FanartDirector.Act.Fill || it.act == FanartDirector.Act.Inside }) {
                val clear = score.decor(now) * LivingArtRules.clearance(now, choreography.spans) *
                    (1f - calm) * (1f - reveal)
                val power = StageUnleashed.strength(motion.beat, story.still, clear)
                val ink = Color(production?.profile?.light ?: production?.signature?.ink ?: 0xFFB99AFBL)
                val bounds = Size(PAGE, tall)
                val start = maxOf(story.cue(now)?.startMs ?: 0L, shots?.at(now)?.fromMs ?: 0L)
                val gpu = interludeRenderer != null && !story.still && power > 0f &&
                    environment(interludeRenderer, bounds, now, map, parts, listeningFrame?.light ?: 1f, ink, power)
                if (power > .01f) observed(if (gpu) "Environment" else "Light wings")
                stageWings(bounds, now, start, production?.signature, ink, power * (if (gpu) .65f else 1f), story.still)
            } else if (!unleashed && interludeRenderer != null && !reduced && !story.still && lead == null &&
                scenes[at].kind == FanartShowRules.Kind.Rest && edit == null && face == null &&
                turn == null && !closed && !drawn && mask == null && (drop == null || now >= drop.endMs) &&
                (endsAt == null || now < endsAt)) {
                val gap = scenes[at]
                val opacity = EnvironmentRules.interlude(now, gap.inMs, gap.outMs) *
                    score.decor(now) * LivingArtRules.clearance(now, choreography.spans) *
                    (1f - calm) * (1f - reveal)
                if (opacity > 0f && environment(interludeRenderer, Size(PAGE, tall), now, map, parts,
                    listeningFrame?.light ?: 1f, Color(production?.accent ?: 0xFFB99AFB), opacity)) observed("Environment")
            }
            if (edit != null && editPlan != null) {
                val b = dimmed().coerceIn(0f,1f).let { it+(1f-it)*reveal }
                photoEdit(edit,editPlan,frames[edit.pair.before] ?: PictureFrame.NONE,frame,tall,b,editPhase)
            }
            if (face != null) painted[face.url]?.let { passing(it, frames[face.url] ?: PictureFrame.NONE, 0.62f, now - face.fromMs, tall) }
            if (production != null && lead == null && turn == null && !drawn && !closed &&
                scenes[at].kind == FanartShowRules.Kind.Title) {
                val titleScene = scenes[at]
                val fade = FanartShowRules.come(titleScene, now) * (1f - FanartShowRules.gone(titleScene, now))
                albumMark(production, tall, fade * decor, FanartShowRules.through(titleScene, now))
            }
            if (note?.theme != null && idea == null && treatment == null && turn == null && !drawn && !closed &&
                taste.share(StageTaste.IDEA) > 0f) {
                val s = scenes[at]
                val fade = StageChoreography.smooth(minOf(now - s.inMs, s.outMs - now) / 420f)
                storyLight(note, now, tall, fade * decor * (1f - reveal) * (1f - calm))
            }
            fun both(draw: DrawScope.(onPink: Boolean) -> Unit) = when {
                pink == null -> draw(false)
                pink.start <= 0f && pink.endInclusive >= 1f -> draw(true)
                else -> {
                    val page = accentPath!!
                    clipPath(page) { draw(true) }
                    clipPath(page, androidx.compose.ui.graphics.ClipOp.Difference) { draw(false) }
                }
            }
            if (pink != null) drawPath(accentPath!!, production?.let {
                if (unleashed) androidx.compose.ui.graphics.lerp(Color(it.profile?.light ?: it.signature.ink), Color.White, .26f)
                else androidx.compose.ui.graphics.lerp(FanartInk.Accent, Color(it.accent), .30f)
            } ?: FanartInk.Accent)
            else if (accentPath != null) drawPath(accentPath, FanartInk.Accent, alpha = .22f)
            if (turn != null && (pink != null || !paged)) {
                val edges = if (curtain == null) listOf(turn.start, turn.endInclusive)
                    else if (curtain >= 1f) emptyList() else listOf(curtain / 2f, 1f - curtain / 2f)
                for (edge in edges) if (edge > 0f && edge < 1f) edgeAt(edge, tall).let { (a, b) ->
                    drawLine(if (paged) FanartInk.Light else FanartInk.Accent, a, b, if (paged) 14f else 40f)
                }
            }
            // fork:the-band - the instruments, behind everybody: with a line of the band, and where nobody sings.
            if (parts != null && !reduced && pink == null && parts.has(now)) {
                val there = here.maxOfOrNull { if (it.act == FanartDirector.Act.Band || it.scene.kind == FanartShowRules.Kind.Rest) FanartShowRules.come(it.scene, now) * (1f - FanartShowRules.gone(it.scene, now)) else 0f } ?: 0f
                val instrumentGain = if (here.any { it.act == FanartDirector.Act.Band }) score.decor(now) else decor
                if (there > 0f && instrumentGain > 0f) band(parts, bass, map, now, instrumentGain * there * cutout.words.value, tall)
            }
            // fork:it-remembers - behind the title the song begins with.
            if (at <= 1 && scenes.first().kind == FanartShowRules.Kind.Title && !reduced) marks(memory.plays + 1, now, (1f - FanartShowRules.gone(scenes.first(), now)) * (1f - light(now)), tall)
            fun DrawScope.named(onPink: Boolean, over: Boolean) = if (calm > 0f || decor <= 0f) Unit else here.forEach { h -> signs[scenes.indexOf(h.scene)]?.let { sign(it, h, now, cutout.words.value * decor, onPink, kick, tall, over) } }
            both { onPink ->
                if (match == null && idea != null) idea(idea, water, now, before = false, onPink, kick, tall)
                // fork:third-act - every chorus has more in the air.
                if (idea == null) here.lastOrNull { it.more.growth.pieces > 0 }?.let { h -> risen(h.more.growth, now, decor * FanartShowRules.come(h.scene, now) * (1f - FanartShowRules.gone(h.scene, now) * if (current !== h) 1f else 0f) * (1f - light(now)), onPink, kick, tall) }
                named(onPink, over = false)
                here.forEach { act(it, now, cutout.words.value * (if (it.scene.kind == FanartShowRules.Kind.Rest) decor else 1f), front = false, onPink, kick, map, reduced, tall, parts, solo = solo > 0f, cinemaBeat = motion.beat, link = link) }
                named(onPink, over = true)
            }
            cut?.image?.let { image ->
                val c = cut
                // Under a window and in the photograph they are part of the picture itself.
                val shown = if (face != null || !aligned) 0f else cutout.alpha.value * (1f - light(now)) * StageDynamics.ease((editPhase-.7f)/.3f)
                if (shown > 0f) {
                    // Preserve the photograph's own light, with a static contrast floor for the words.
                    val lit = pink?.let { it.endInclusive - it.start } ?: 0f
                    val bright = 0.90f
                    val whole = pink != null && lit >= 1f
                    val near = if (whole) 1f + 0.012f * kick else 1f
                    val (corner, area) = crop(c, tall, cutout.frame)
                    scale(near, Offset(PAGE / 2f, tall)) {
                        val moved = seen?.takeIf { it.url == cutout.url }?.people(c, camera, tall, cutout.frame, PlaceLook(bright = bright, focusAmount = focusAmount, focusDepth = focusDepth))
                        if (moved != null) drawRect(moved, Offset.Zero, Size(PAGE, tall), alpha = shown)
                        else drawImage(
                            image, dstOffset = IntOffset(corner.x.roundToInt(), corner.y.roundToInt()), dstSize = IntSize(area.width.roundToInt(), area.height.roundToInt()),
                            alpha = shown, colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(bright, bright, bright, 1f) }), filterQuality = FilterQuality.Medium,
                        )
                    }
                }
            }
            // fork:third-act - whoever stands there, made of the words.
            cut?.image?.takeIf { aligned }?.let { image ->
                for (h in here) if (h.act == FanartDirector.Act.Fill) {
                    val i = scenes.indexOf(h.scene)
                    val set = fills.getOrPut(i) { tiles(h.words.map { it.layout.size.width / SET }, FanartShowRules.Box(0f, 0f, PAGE, high), FILL_SIZE) }
                    val (corner, area) = crop(cut, tall, cutout.frame)
                    filled(h, set, FILL_SIZE, now, FanartShowRules.come(h.scene, now) * (1f - FanartShowRules.gone(h.scene, now)) * cutout.alpha.value * (1f - light(now)), kick, tall) {
                        val moved = seen?.takeIf { it.url == cutout.url }?.people(cut, camera, tall, cutout.frame, PlaceLook())
                        if (moved != null) drawRect(moved, Offset.Zero, Size(PAGE, tall), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
                        else drawImage(image, dstOffset = IntOffset(corner.x.roundToInt(), corner.y.roundToInt()), dstSize = IntSize(area.width.roundToInt(), area.height.roundToInt()), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn, filterQuality = FilterQuality.Medium)
                    }
                }
            }
            both { onPink ->
                if (match == null && idea != null) idea(idea, water, now, before = true, onPink, kick, tall)
                here.forEach { h ->
                    val depth = h.more.inside
                    val there = seen?.takeIf { aligned && it.url == cutout.url && depth != null && !onPink }
                    if (there == null || depth == null) act(h, now, cutout.words.value, front = true, onPink, kick, map, reduced, tall, parts, cinemaBeat = motion.beat, link = link)
                    else inside(h, now, FanartShowRules.come(h.scene, now) * (1f - FanartShowRules.gone(h.scene, now)) * cutout.words.value, tall, { there.mask(camera, tall, cutout.frame, depth.depth, it) }) {
                        act(h, now, cutout.words.value, front = true, onPink, kick, map, reduced, tall, parts)
                    }
                }
                if (!closed && match == null) listOfNotNull(rhymePage(at - 1), rhymePage(at)).distinct().forEach { p ->
                    rhymed(p, now, FanartDirector.smooth((now - p.inMs) / 240f) * (1f - ((now - p.outMs) / FanartShowRules.GO_MS.toFloat()).coerceIn(0f, 1f)) * cutout.words.value, onPink, kick)
                }
                if (drop != null && drop.whole && now < drop.endMs) scene(drop.scene)?.let { pieces(it, (now - drop.atMs) / (drop.endMs - drop.atMs).toFloat(), onPink, tall) }
                val bars = chrome()
                if (onPink && bars > 0f) {
                    drawRect(FanartInk.Dark, Offset(0f, 0f), Size(PAGE, BAR_TOP), alpha = bars)
                    drawRect(FanartInk.Dark, Offset(0f, BAR_FOOT), Size(PAGE, tall - BAR_FOOT), alpha = bars)
                }
            }
            if (match != null) matchLayouts[match]?.let { laid ->
                letterMatch(match, scenes[match.first].words.single().text, scenes[match.last].words.single().text, laid, now, tall)
            }
            if (stills.any { now == it.first }) stopped(1f, tall)
            // fork:two-voices
            val edge = if (reduced || match != null) null else DuelRules.edge(duels, now)
            if (edge != null) {
                fun side(second: Boolean) = (at downTo maxOf(0, at - 6)).firstOrNull { show.acts.getOrNull(it) == FanartDirector.Act.Duel && voiceOf(it).let { v -> v == 2 || (v == 1) == second } }
                val speaks = (at downTo 0).firstOrNull { show.acts.getOrNull(it) == FanartDirector.Act.Duel }?.let(::voiceOf) ?: 0
                fun line(i: Int?) = i?.let { n -> fought.getOrPut(n) { val w = scenes[n].words; duelLine(w, voiceOf(n), w.map { measurer.measure(it.text, heavy, softWrap = false, maxLines = 1) }, w.map { measurer.measure(it.text.lowercase(), fine, softWrap = false, maxLines = 1) }, tall) } }
                duel(edge, line(side(second = false))?.first, line(side(second = true))?.second, speaks, parts?.takeIf { it.has(now) }?.level(Part.Voice, now) ?: kick, now, tall)
            }
            // fork:it-remembers
            for (i in listOf(at - 1, at)) if (match == null && show.acts.getOrNull(i) == FanartDirector.Act.Loved) {
                val s = scenes[i]
                val line = grown.getOrPut(i) { SetLine(s.words, s.words.map { measurer.measure(it.text, heavy, softWrap = false, maxLines = 1) }, 70f, PAGE - 140f, tall * 0.8f, tall / 2f, right = false, centred = true, most = 760f) }
                loved(s, line, if (pink != null) FanartInk.Light else FanartInk.Accent, now, kick, tall)
            }
            if (drop != null) {
                val since = now - drop.atMs
                // A single readable diagonal punctuation, not a full-screen flash on top of the chorus wipe.
                if (score.decor(now) >= 1f && since < FanartDirector.SWEEP_MS) edgeAt(1f - since / FanartDirector.SWEEP_MS.toFloat(), tall).let { (a, b) -> drawLine(FanartInk.Accent, a, b, 34f) }
            }
            if (chapter != null && at == 0 && scenes.first().kind == FanartShowRules.Kind.Title && scenes.first().outMs > 1_500L)
                drawText(chapter, FanartInk.Light, Offset((PAGE - chapter.size.width) / 2f, 874f), 1f - FanartShowRules.gone(scenes.first(), now), Shadow(FanartInk.Dark.copy(alpha = 0.75f), Offset.Zero, 14f))
            if (drawn) com.nuvio.app.core.ui.FirstDraws.saw("the portrait")
            if (pink != null) com.nuvio.app.core.ui.FirstDraws.saw("the page in colour")
            if (drawn) mosaic?.let { portrait(it, FanartShowRules.through(last!!, now), written.value, tall) }
            // fork:album-film
            if (lead == null && film != null && endsAt != null && now >= endsAt && durationMs > endsAt) {
                if (!film.follows) wholeAlbum(film, album, (now - endsAt) / (durationMs - endsAt).toFloat(), tall)
            }
        }
    }
}

/** One scene, the words that are [front] of the singer or those behind. */
internal fun DrawScope.act(s: ShowScene, now: Long, there: Float, front: Boolean, onPink: Boolean, kick: Float, map: TrackMap?, reduced: Boolean, tall: Float, parts: SongParts? = null, solo: Boolean = false, cinemaBeat: StageCinema.Beat? = null, link: WordCarry? = null) {
    if (s.act == FanartDirector.Act.Monument || s.act in StageWorlds.acts) {
        // A planned photographic act which does not own this frame must still show every word.
        if (front) monumentForeground(s.words,now,FanartShowRules.come(s.scene,now)*(1f-FanartShowRules.gone(s.scene,now))*there)
        return
    }
    val come = FanartShowRules.come(s.scene, now)
    val gone = FanartShowRules.gone(s.scene, now)
    val alpha = come * (1f - gone) * there
    if (alpha <= 0.004f) return
    com.nuvio.app.core.ui.FirstDraws.saw(s.act) // fork:stage-rehearsal
    val ink = if (onPink) FanartInk.Dark else FanartInk.Light
    if (s.scene.kind == FanartShowRules.Kind.Rest) {
        // fork:solo-page - the picture plays; the slashes only count down to the voice.
        val through = if (solo) SoloRules.counted(s.scene, now) else FanartShowRules.through(s.scene, now)
        if (!front && through != null) rest(through, if (solo) alpha * (through * 6f).coerceAtMost(1f) else alpha, kick, if (onPink) FanartInk.Light else FanartInk.Accent, tall)
    } else {
        // The line comes up to you, and when it has been sung you go through it.
        val phase = cinemaBeat?.takeIf { s.act == FanartDirector.Act.Poster }?.let { StageCinema.phrase(it, come, gone, reduced) }
        val near = phase?.let { 1f + it.push } ?: if (reduced) 1f else (0.93f + 0.07f * come) * (1f + 0.34f * gone * gone) * (1f + (0.007f + s.more.growth.step) * kick)
        val through = if (reduced) 0.5f else FanartShowRules.through(s.scene, now)
        withTransform({
            if (phase != null) translate(phase.x, phase.y)
            val emphasis = if (s.cue?.mark == StageStory.Mark.Strong || s.cue?.mark == StageStory.Mark.Repeat)
                1f + .016f * kick else 1f
            scale(near * emphasis, near * emphasis, Offset(PAGE / 2f, FanartShowRules.TOP + FanartShowRules.HIGH / 2f))
        }) {
            if (s.act == FanartDirector.Act.Weight) {
                withTransform({ translate(0f, 16f * kick) }) {
                    s.words.forEachIndexed { n, w -> if (w.cell.front == front) heavy(w, now, alpha, if (front && onPink) FanartInk.Light else ink, onPink, n) }
                }
            } else {
                val here = if (front && onPink) FanartInk.Light else ink
                val sungInk = if (onPink) here else FanartInk.Accent
                fun DrawScope.line(color: Color, sung: Boolean) {
                    val gesture = if (!reduced && !onPink && !sung && link == null && s.act == FanartDirector.Act.Poster)
                        StageKinetics.choose(s.cue,false,400L) else StageKinetics.Gesture.Still
                    val driver = if (gesture == StageKinetics.Gesture.Magnet || gesture == StageKinetics.Gesture.Domino)
                        s.words.indexOfFirst { now >= it.word.fromMs && now < it.word.toMs } else -1
                    for ((index,w) in s.words.withIndex()) if (w.cell.front == front && w !== link?.old) {
                        val carry = link?.takeIf { it.next === w }
                        val strength = if (carry == null) alpha else maxOf(alpha, there * carry.left * .75f)
                        word(w, if (sung) Long.MAX_VALUE else now, strength, color, onPink, front, kick, map,
                            reduced, if (phase != null) 0f else FanartShowRules.drift(w.cell.row, through),
                            if (sung) null else parts, s.cue, carry,
                            if (driver >= 0 && kotlin.math.abs(index-driver) == 1 && s.words[driver].cell.row == w.cell.row)
                                StageKinetics.neighbour(gesture,index-driver,FanartShowRules.sung(s.words[driver].word,now))
                            else StageKinetics.rest)
                    }
                }
                when (s.act) {
                    FanartDirector.Act.Band -> voiced(s, now, alpha, front, here, sungInk, parts)
                    FanartDirector.Act.Fall -> falling(s, now, come * there * (1f - gone * gone), here, sungInk, front, 1, tall)
                    FanartDirector.Act.Rise -> falling(s, now, come * there * (1f - gone * gone), here, sungInk, front, -1, tall)
                    FanartDirector.Act.Turn -> if (front) turning(s, now, alpha, here, sungInk, tall)
                    FanartDirector.Act.Whisper -> if (front) whispered(s, now, alpha, here, onPink, tall)
                    FanartDirector.Act.Burn -> burning(s, now, alpha, front, sungInk, tall, words = { line(here, sung = false) }, embers = { line(if (onPink) FanartInk.Light else here, sung = true) })
                    FanartDirector.Act.Heart, FanartDirector.Act.Forever, FanartDirector.Act.Rainbow, FanartDirector.Act.Spiral -> if (front) written(s, lineOf(s.act)!!, now, alpha, here, sungInk, kick, tall)
                    FanartDirector.Act.Wave, FanartDirector.Act.Blow, FanartDirector.Act.Break, FanartDirector.Act.Grow, FanartDirector.Act.Echo,
                    FanartDirector.Act.Swing, FanartDirector.Act.Jump, FanartDirector.Act.Blink, FanartDirector.Act.Run ->
                        moving(s.act, s, now, alpha, front, here, sungInk, if (front) UNSUNG_FRONT else UNSUNG, kick, tall)
                    // fork:third-act
                    FanartDirector.Act.Wet -> wet(s, now, alpha, front, here, tall) { line(here, sung = false) }
                    FanartDirector.Act.Freeze -> frozen(s, now, alpha, front, tall) { line(here, sung = false) }
                    FanartDirector.Act.Night -> line(here, sung = false)
                    FanartDirector.Act.Old -> gateAt(now).let { off -> withTransform({ translate(off.x, off.y) }) { line(here, sung = false) }; if (front) oldFilm(now, alpha, onPink, tall) }
                    FanartDirector.Act.Mirror -> if (front) mirrored(s, now, alpha) { w, strength -> word(w, now, strength, here, onPink, front, kick, map, reduced, 0f, parts) }
                    FanartDirector.Act.Count -> counted(s, now, alpha, front, here, sungInk, kick, tall)
                    FanartDirector.Act.Orbit -> line(here, sung = false) // Legacy safety net.
                    FanartDirector.Act.Mouth -> if (front) spokenLine(s, now, alpha, here, sungInk, parts?.takeIf { it.has(now) }?.level(Part.Voice, now) ?: 0.5f)
                    // The shape is made of them; it is drawn over whoever stands there.
                    FanartDirector.Act.Fill -> Unit
                    FanartDirector.Act.Rapid -> if (front) rapid(s, now, alpha, here, sungInk)
                    FanartDirector.Act.Force -> forceful(s, now, alpha, front, here, sungInk, parts)
                    FanartDirector.Act.Shake -> shaken(now, kick).let { off -> withTransform({ translate(off.x, off.y) }) { line(here, sung = false) } }
                    else -> line(here, sung = false)
                }
            }
        }
    }
}

internal fun DrawScope.word(w: ShowWord, now: Long, alpha: Float, ink: Color, onPink: Boolean, front: Boolean, kick: Float, map: TrackMap?, reduced: Boolean, drift: Float, parts: SongParts? = null, cue: StageStory.Cue? = null, carry: WordCarry? = null, neighbour: StageKinetics.Pose = StageKinetics.rest, waitOverride: Float? = null, shadowEnabled: Boolean = true) {
    val c = w.cell
    val sung = FanartShowRules.sung(w.word, now)
    val k = c.size / SET
    val wide = c.width / k
    val cap = FanartShowRules.CAP * SET
    val lean = SLASH_LEAN * cap
    // Where the slash crosses the baseline: from before the first letter to after the last.
    val gain = w.choice?.gain ?: 1f
    val delivery = if (cue != null && !reduced && !onPink && sung > 0f && sung < 1f)
        w.delivery(parts) else null
    val beat = delivery?.active(sung)
    val accent = if (beat == null) 0f else {
        val u = (sung-beat.start)/(beat.end-beat.start)
        4f*u*(1f-u)*beat.force*gain
    }
    val sweep = delivery?.sweep(sung)
    val edge = if (sweep == null || beat == null) -lean + (wide + lean)*sung
        else wide*sweep - (if (beat.start == 0f) lean*(1f-sweep/beat.right).coerceAtLeast(0f) else 0f)
    val wait = waitOverride ?: if (front) UNSUNG_FRONT else UNSUNG
    val grows = w.word.held && !reduced && map != null && sung > 0f && sung < 1f
    // On the pink page the slash is light, and the words stay as they are.
    val sungInk = when {
        onPink -> ink
        cue?.mood == StageStory.Mood.Anger -> Color(0xFFFF8799)
        cue?.mood == StageStory.Mood.Resolve -> Color(0xFFEADFFF)
        cue?.theme == StageStory.Theme.Water -> Color(0xFF9CCFFF)
        cue?.theme == StageStory.Theme.Fire -> Color(0xFFFFB28A)
        cue?.production != null -> androidx.compose.ui.graphics.lerp(Color(cue.production.signature.ink),
            Color(cue.production.accent), if (cue.motif > 1) .68f else .32f)
        cue?.mood == StageStory.Mood.Intimate -> Color(0xFFC2A6FF)
        else -> FanartInk.Accent
    }
    val rawPose = if (reduced || onPink || cue == null || carry != null || sung <= 0f || sung >= 1f)
        neighbour else {
        val gesture = w.choice?.gesture ?: StageKinetics.choose(cue,w.word.held,w.word.toMs-w.word.fromMs)
        val voice = parts?.takeIf { it.has(now) }?.level(Part.Voice,now) ?: kick
        StageKinetics.pose(gesture,sung,voice,w.word.text.hashCode())
    }
    val pose = StageGestureAssessment.amount(rawPose,gain)
    fun DrawScope.letters(strength: Float, ink: Color) {
        val top = Offset(0f, -w.layout.firstBaseline)
        // A shadow is not drawn fainter with its letters, so it is made so.
        val shadow = if (front && shadowEnabled) Shadow(FanartInk.Dark.copy(alpha = 0.75f * strength), Offset.Zero, 30f / k) else null
        if (pose.split != 0f) {
            val seam = -cap*.48f
            val off = SET*pose.split
            clipRect(-SET,-SET*1.5f,wide+SET,seam) { drawText(w.layout,ink,Offset(off,top.y),strength,shadow) }
            clipRect(-SET,seam,wide+SET,SET*.5f) { drawText(w.layout,ink,Offset(-off,top.y),strength,shadow) }
            return
        }
        if (!grows) {
            drawText(w.layout, ink, top, strength, shadow)
            return
        }
        // The voice itself where it is known; before that a band of the whole sound.
        val loud = parts?.takeIf { it.has(now) }?.level(Part.Voice, now) ?: map!!.heldBand(4 + w.cell.row * 3 % 9, now)
        scale(1f, 1f + gain*(FanartShowRules.stretch(sung, loud)-1f), Offset.Zero) { drawText(w.layout, ink, top, strength, shadow) }
    }
    withTransform({
        translate(c.x + drift + (carry?.dx ?: 0f), c.base + (carry?.dy ?: 0f))
        if (pose !== StageKinetics.rest) {
            val pivot = Offset(c.width*.5f,-c.size*FanartShowRules.CAP*.5f)
            translate(pose.x*c.size,pose.y*c.size)
            rotate(pose.angle*(c.size*2f/c.width.coerceAtLeast(1f)).coerceAtMost(1f),pivot)
            scale(pose.sx,pose.sy,pivot)
        }
        // The word that is being sung comes a little nearer with the voice.
        if (parts != null && !reduced && sung > 0f && sung < 1f && parts.has(now)) scale(1f + gain * 0.05f * parts.level(Part.Voice, now) * minOf(1f, sung * 8f, (1f - sung) * 8f), Offset(c.width / 2f, -c.size * FanartShowRules.CAP / 2f))
        scale(k, k, Offset.Zero)
    }) {
        if (pose.echo > .003f) {
            val step = pose.echo*SET
            drawText(w.layout,sungInk,Offset(-step,step*.45f-w.layout.firstBaseline),alpha*pose.echo)
            drawText(w.layout,sungInk,Offset(-step*1.7f,step*.8f-w.layout.firstBaseline),alpha*pose.echo*.48f)
        }
        val up = SET * 1.5f
        val down = SET * 0.5f
        when {
            sung >= 1f -> letters(alpha, sungInk)
            sung <= 0f -> letters(alpha * wait, ink)
            else -> {
                val lit = Path().apply {
                    moveTo(-SET, -up)
                    lineTo(edge + SLASH_LEAN * up, -up)
                    lineTo(edge - SLASH_LEAN * down, down)
                    lineTo(-SET, down)
                    close()
                }
                clipPath(lit, androidx.compose.ui.graphics.ClipOp.Difference) { letters(alpha * wait, ink) }
                val past = if (onPink) 0f else FanartShowRules.past(w.ends, edge - SET * SLASH_HALF)
                clipPath(lit) {
                    if (past <= 0f) {
                        letters(alpha, ink)
                    } else {
                        clipRect(-SET, -up, past, down) { letters(alpha, sungInk) }
                        clipRect(past, -up, wide + SET, down) { letters(alpha, ink) }
                    }
                }
                // Illuminate the complete active glyph even while the diagonal is in its left bearing.
                if (!onPink) {
                    val next = w.ends.firstOrNull { it > past } ?: wide
                    if (next > past) clipRect(past, -up, next, down) { letters(alpha, ink) }
                }
                if (beat != null && accent > .001f) {
                    // Lift only the measured glyph span of the active syllable. No extra lyric layer persists.
                    clipRect(beat.left*wide,-up,beat.right*wide,down) {
                        drawText(w.layout,FanartInk.Light,Offset(0f,-w.layout.firstBaseline),alpha*accent*.34f)
                    }
                }
                val over = cap + SET * 0.13f
                val under = SET * 0.13f
                drawLine(
                    if (onPink) FanartInk.Light else FanartInk.Accent, Offset(edge + SLASH_LEAN * over, -over), Offset(edge - SLASH_LEAN * under, under),
                    strokeWidth = SET * (0.075f + 0.045f * kick + .036f*accent), alpha = alpha,
                )
            }
        }
    }
}

/** Nobody sings: three great slashes behind the singer, filling from the foot until the words come back. */
private fun DrawScope.rest(through: Float, alpha: Float, kick: Float, ink: Color, tall: Float) {
    val mid = tall / 2f - 30f
    repeat(3) { i ->
        val part = (through * 3f - i).coerceIn(0f, 1f)
        val half = 330f * (1f + 0.05f * kick)
        val x = PAGE / 2f + (i - 1) * 470f
        fun bar(from: Float, to: Float, strength: Float) = drawLine(
            ink, Offset(x + SLASH_LEAN * from, mid - from), Offset(x + SLASH_LEAN * to, mid - to), strokeWidth = 86f, alpha = alpha * strength,
        )
        bar(half, -half, UNSUNG)
        if (part > 0f) bar(-half + 2f * half * part, -half, 1f)
    }
}

/** Both ends of the pink page's edge [share] of the way across; it leans as the slash does. */
private fun edgeAt(share: Float, tall: Float): Pair<Offset, Offset> {
    val lean = SLASH_LEAN * tall / 2f + 12f
    val x = -lean + share * (PAGE + 2f * lean)
    return Offset(x + lean, 0f) to Offset(x - lean, tall)
}

private fun pinkPage(pink: ClosedFloatingPointRange<Float>, tall: Float): Path {
    val (a, b) = edgeAt(pink.start, tall)
    val (c, d) = edgeAt(pink.endInclusive, tall)
    return Path().apply {
        if (pink.start <= 0f) { moveTo(-20f, 0f) } else moveTo(a.x, a.y)
        if (pink.endInclusive >= 1f) { lineTo(PAGE + 20f, 0f); lineTo(PAGE + 20f, tall) } else { lineTo(c.x, c.y); lineTo(d.x, d.y) }
        if (pink.start <= 0f) lineTo(-20f, tall) else lineTo(b.x, b.y)
        close()
    }
}

/** A word that is [size] of its place, in the middle of it: nothing moves onto a face. */
private fun FanartShowRules.Cell.grown(share: Float) = if (share >= 1f) this else copy(x = x + width * (1f - share) / 2f, base = base - size * FanartShowRules.CAP * (1f - share) / 2f, size = size * share, width = width * share)

/** Where the picture lies on the page: it fills it, as FanartArt's does. */
private fun crop(c: StageCutout, tall: Float, frame: PictureFrame): Pair<Offset, Size> {
    val s = max(PAGE / c.width, tall / c.height) * frame.scale
    val area = Size(c.width * s, c.height * s)
    return Offset((PAGE - area.width) / 2f + frame.x, (tall - area.height) / 2f + frame.y) to area
}

/** Who is in the picture, on the page's units. */
private fun singer(c: StageCutout, tall: Float, frame: PictureFrame): FanartShowRules.Singer {
    val (corner, area) = crop(c, tall, frame)
    return FanartShowRules.Singer(
        c.faces.map { FanartShowRules.Box(corner.x + it.left * area.width, corner.y + it.top * area.height, corner.x + it.right * area.width, corner.y + it.bottom * area.height) },
        if (c.image == null) null else { b ->
            c.cover(FanartShowRules.Box((b.left - corner.x) / area.width, (b.top - corner.y) / area.height, (b.right - corner.x) / area.width, (b.bottom - corner.y) / area.height))
        },
    )
}

/** Carry just one shared word, within its measured row. Leave other transitions alone. */
internal class WordCarry(val old: ShowWord, val next: ShowWord, val left: Float, val dx: Float, val dy: Float)

private fun inherit(previous: ShowScene?, next: ShowScene, pair: Pair<Int,Int>, time: Long): WordCarry? {
    if (previous?.cue == null || next.cue == null || previous.scene.outMs != next.scene.inMs) return null
    val a = previous.words.getOrNull(pair.first) ?: return null
    val b = next.words.getOrNull(pair.second) ?: return null
    val from = a.cell
    val to = b.cell
    if (from.front != to.front || from.row != to.row || to.size <= 0f ||
        from.size / to.size !in .78f..1.26f || kotlin.math.abs(from.base - to.base) > .14f * to.size) return null
    val x = from.x + (from.width - to.width) * .5f
    val low = next.words.getOrNull(pair.second - 1)?.cell?.takeIf { it.row == to.row }
        ?.let { it.x + it.width + .15f * to.size } ?: FanartShowRules.LEFT
    val high = next.words.getOrNull(pair.second + 1)?.cell?.takeIf { it.row == to.row }
        ?.let { it.x - .15f * to.size } ?: (FanartShowRules.LEFT + FanartShowRules.WIDE)
    if (x < low || x + to.width > high || kotlin.math.abs(x - to.x) > .38f * to.size) return null
    val left = 1f - StageChoreography.smooth((time - next.scene.inMs) / 300f)
    return WordCarry(a, b, left, (x - to.x) * left, (from.base - to.base) * left)
}

// A quiet wash behind the subject. Density follows returns of the image in the text.
private fun DrawScope.storyLight(cue: StageStory.Cue, ms: Long, tall: Float, amount: Float) {
    if (amount <= .001f || tall <= 0f) return
    val tint = when (cue.theme) {
        StageStory.Theme.Water -> Color(0xFF508DDA)
        StageStory.Theme.Fire -> Color(0xFFFF764E)
        StageStory.Theme.Light -> Color(0xFFFFD999)
        else -> return
    }
    val level = cue.strength
    val top = tall * (.84f - .66f * level)
    val intensity = amount * (.08f + .15f * level)
    drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(
        listOf(Color.Transparent, tint.copy(alpha = intensity)), startY = top, endY = tall),
        Offset.Zero, Size(PAGE, tall))
    if (cue.theme == StageStory.Theme.Light) return
    val rain = cue.theme == StageStory.Theme.Water
    for (i in 0 until (8 + 46 * level).toInt()) {
        val speed = (if (rain) 1600L else 4600L) + (i * 131L % 850L)
        val p = ((ms + i * 557L) % speed).toFloat() / speed
        val x = (i * 733 % 1990).toFloat() - p * 64f
        val y = if (rain) p * tall else tall - p * (tall - top)
        val ink = tint.copy(alpha = intensity * 4f * p * (1f - p))
        if (rain) drawLine(ink, Offset(x,y), Offset(x-2f, y+14f+12f*level), 1.8f)
        else drawCircle(ink, 1.5f + (i % 3), Offset(x,y))
    }
}

// Repeat the album's mark at the title and coda. The brighter stroke indexes the chapter.
private fun DrawScope.albumMark(p: StagePersonality.Production, tall: Float, gain: Float, phase: Float) {
    if (gain <= 0f || p.chapter <= 0) return
    val count = 5 + p.motif * 2
    val focus = (p.chapter - 1).mod(count)
    val center = PAGE / 2f
    val y = tall * .84f
    for (i in 0 until count) {
        val x = center + (i - count / 2) * 46f
        val t = StageChoreography.smooth(phase * 5f - i * .12f)
        val ink = Color(if (i == focus) p.signature.ink else p.accent)
            .copy(alpha = gain.coerceIn(0f, 1f) * t * (if (i == focus) .95f else .42f))
        val h = if (i == focus) 18f else 8f
        when (p.motif) {
            0 -> drawLine(ink, Offset(x - 5f, y + h), Offset(x + 5f, y - h), 5f)
            1 -> drawCircle(ink, h * .55f, Offset(x, y))
            else -> drawLine(ink, Offset(x - h, y), Offset(x + h, y), 5f)
        }
    }
}

