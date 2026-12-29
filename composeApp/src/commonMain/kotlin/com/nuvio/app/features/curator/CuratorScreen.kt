// FORK (Spyder): fork:curator, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.curator

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.LocalScreenCovered
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.TabBackHandler
import com.nuvio.app.core.ui.keyLayer
import com.nuvio.app.core.ui.navigationKey
import com.nuvio.app.core.ui.requestFocusLogged
import com.nuvio.app.core.ui.unclaimedSecondaryClick
import com.nuvio.app.features.home.fanart.FanartArrows
import com.nuvio.app.features.home.fanart.FanartWakePress
import com.nuvio.app.features.home.fanart.FanartArt
import com.nuvio.app.features.home.fanart.FanartClock
import com.nuvio.app.features.home.fanart.FanartCutHost
import com.nuvio.app.features.home.fanart.FanartCutKind
import com.nuvio.app.features.home.fanart.FanartCutLines
import com.nuvio.app.features.home.fanart.FanartCutter
import com.nuvio.app.features.home.fanart.FanartFacts
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartLeave
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartPicture
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartSettingsRepository
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.alpha
import com.nuvio.app.features.home.fanart.fanartAlpha
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.home.fanart.minus
import com.nuvio.app.features.home.shelves.ShelfHomeMemory
import com.nuvio.app.features.home.shelves.ShelfToneArea
import com.nuvio.app.features.home.shelves.ShelfToneRules
import com.nuvio.app.features.music.fanart.FanartMusicRules
import com.nuvio.app.features.music.fanart.MusicFindLine
import com.nuvio.app.features.music.fanart.MusicLine
import com.nuvio.app.features.music.fanart.MusicLines
import com.nuvio.app.features.remote.RemotePadDo
import com.nuvio.app.features.remote.RemotePadMirror
import com.nuvio.app.features.remote.RemotePadScreen
import com.nuvio.app.features.tonight.rememberTonightBright
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

/*
 * fork:curator - the pages of The Curator, drawn from what CuratorArchive holds. One root owns every key, as on every page of the look.
 * Nothing here asks a model or looks anything up: that is [CuratorHost]'s, and only for what a page needs or a word asks for.
 */

/** What the pages need of the app. */
internal interface CuratorHost {
    fun change(edit: (CuratorShelf) -> CuratorShelf)
    fun create(draft: CuratorDraft, again: Boolean): String
    fun accept(ticket: String)
    fun cancel(ticket: String)

    /** The picture of a work, or null. */
    suspend fun picture(ref: CuratorRef): FanartPicture?
    suspend fun minutes(ref: CuratorRef): Int?
    suspend fun match(ref: CuratorRef): CuratorRef?
    suspend fun choices(ref: CuratorRef): List<CuratorRef>

    fun started(ref: CuratorRef): Boolean
    fun premiere(ref: CuratorRef): Boolean

    /** False: it is not for this profile any more. */
    fun allowed(ref: CuratorRef): Boolean
    fun play(ref: CuratorRef, asPremiere: Boolean)
    fun details(ref: CuratorRef, shown: String?)
    fun settings()
    fun usage()
}

internal data class CuratorModel(
    val archive: CuratorArchiveState,
    val work: CuratorWork = CuratorWork.Idle,
    /** Why nothing new can be written now; null: it can. */
    val blocked: CuratorWhy? = null,
    val music: Boolean = true,
    val language: String = "en",
    val still: Boolean = false,
)

private class Choice(val title: String, val fact: String? = null, val stays: Boolean = false, val run: () -> Unit)

private val WordAreas = listOf(
    ShelfToneArea(0.03f, 0.12f, 0.56f, 0.8f, 0f), ShelfToneArea(0.03f, 0.04f, 0.6f, 0.11f, 0f), ShelfToneArea(0.03f, 0.86f, 0.66f, 0.96f, 0f), ShelfToneRules.CLOCK,
)

private val CuratorKind.word: StringResource get() = when (this) {
    CuratorKind.Film -> Res.string.curator_kind_film
    CuratorKind.Series -> Res.string.curator_kind_series
    CuratorKind.Documentary -> Res.string.curator_kind_documentary
    CuratorKind.Album -> Res.string.curator_kind_album
}

private fun two(n: Int): String = n.toString().padStart(2, '0')

/** "films, series and albums". */
@Composable
private fun mixOf(kinds: List<CuratorKind>): String {
    val words = kinds.map {
        stringResource(when (it) {
            CuratorKind.Film -> Res.string.curator_mix_film
            CuratorKind.Series -> Res.string.curator_mix_series
            CuratorKind.Documentary -> Res.string.curator_mix_documentary
            CuratorKind.Album -> Res.string.curator_mix_album
        })
    }
    val all = if (words.size < 2) words.firstOrNull().orEmpty() else stringResource(Res.string.curator_mix_and, words.dropLast(1).joinToString(", "), words.last())
    return all.replaceFirstChar { it.uppercase() }
}

/** What the form says in large, and under it. */
private fun said(work: CuratorWork, blocked: CuratorWhy?): Pair<StringResource, StringResource> = when (work) {
    CuratorWork.Idle -> if (blocked == null) Res.string.curator_form_ready to Res.string.curator_form_ready_note else said(blocked)
    is CuratorWork.Preparing -> if (work.sent) Res.string.curator_form_writing to Res.string.curator_form_writing_note else Res.string.curator_form_preparing to Res.string.curator_form_preparing_note
    is CuratorWork.Done -> Res.string.curator_form_done to Res.string.curator_form_done_note
    is CuratorWork.Known -> Res.string.curator_form_known to Res.string.curator_form_known_note
    is CuratorWork.Short -> Res.string.curator_form_short to Res.string.curator_form_short_note
    is CuratorWork.Cancelled -> Res.string.curator_form_cancelled to if (work.sent) Res.string.curator_form_cancelled_sent else Res.string.curator_form_cancelled_note
    is CuratorWork.Failed -> said(work.why)
}

private fun said(why: CuratorWhy): Pair<StringResource, StringResource> = when (why) {
    CuratorWhy.TooFew -> Res.string.curator_fail_few to Res.string.curator_fail_few_note
    CuratorWhy.Busy -> Res.string.curator_fail_busy to Res.string.curator_fail_busy_note
    CuratorWhy.Offline -> Res.string.curator_fail_offline to Res.string.curator_fail_offline_note
    CuratorWhy.AnotherService -> Res.string.curator_fail_service to Res.string.curator_fail_service_note
    CuratorWhy.SignIn -> Res.string.curator_fail_sign_in to Res.string.curator_fail_sign_in_note
    CuratorWhy.NotAllowed -> Res.string.curator_fail_allowed to Res.string.curator_fail_allowed_note
    CuratorWhy.Limit -> Res.string.curator_fail_limit to Res.string.curator_fail_limit_note
    CuratorWhy.Timeout -> Res.string.curator_fail_timeout to Res.string.curator_fail_timeout_note
    CuratorWhy.Answer -> Res.string.curator_fail_answer to Res.string.curator_fail_answer_note
    CuratorWhy.Disk -> Res.string.curator_fail_disk to Res.string.curator_fail_disk_note
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun CuratorScreen(nav: CuratorNav, model: CuratorModel, host: CuratorHost, modifier: Modifier = Modifier, leave: FanartLeave? = null, onExit: () -> Unit) {
    remember { FanartSettingsRepository.ensureLoaded() }
    val covered = LocalScreenCovered.current
    val act by rememberUpdatedState(host)
    val now by rememberUpdatedState(model)
    val shelf = model.archive.shelf
    val scope = rememberCoroutineScope()
    val cuts = remember { FanartCutter() }
    val pictures = remember { mutableStateMapOf<String, FanartPicture?>() }
    val lengths = remember { mutableStateMapOf<String, Int>() }
    var finding by remember { mutableStateOf<Pair<String, List<CuratorRef>?>?>(null) }
    var menu by remember { mutableStateOf<Int?>(null) }

    // ---- Where we are. An issue that is gone leaves its pages. ----
    val latest = model.archive.issues.first()
    val place = nav.place?.takeIf { it.issue == null || model.archive.issue(it.issue!!) != null } ?: CuratorPlace.Cover(latest.id)
    SideEffect { if (nav.place != place) { nav.clear(); nav.go(place) } }
    val saved = remember(model.archive, nav.savedPicks) { savedOf(model.archive, nav.savedPicks) }
    val standing = model.archive.issues

    /** The issue a page is about: on the Newsstand and in Saved the one in focus. */
    fun issueOf(of: CuratorPlace): CuratorIssue? = when (of) {
        CuratorPlace.Newsstand -> standing.getOrNull(FanartRules.clamp(nav.row(of), standing.size))
        CuratorPlace.Saved -> saved.getOrNull(FanartRules.clamp(nav.row(of), saved.size))?.first
        else -> of.issue?.let(model.archive::issue)
    }
    fun picksOf(of: CuratorPlace): List<CuratorPick> = issueOf(of)?.let { CuratorRules.picks(it, shelf) }.orEmpty()
    fun linksOf(of: CuratorPlace): List<CuratorLink> = issueOf(of)?.let { CuratorRules.links(it, shelf) }.orEmpty()
    fun keyOf(of: CuratorPlace): String? = when (of) {
        is CuratorPlace.Contents -> picksOf(of).let { it.getOrNull(FanartRules.clamp(nav.row(of), it.size)) }?.key
        is CuratorPlace.Pick -> of.pick
        is CuratorPlace.Links -> of.pick
        is CuratorPlace.Find -> of.pick
        is CuratorPlace.Album -> of.pick
        CuratorPlace.Saved -> saved.getOrNull(FanartRules.clamp(nav.row(of), saved.size))?.second
        else -> null
    }
    fun refOf(of: CuratorPlace, key: String? = keyOf(of)): CuratorRef? = issueOf(of)?.let { issue -> key?.let { CuratorRules.ref(issue, it, shelf) } }
    fun worksOf(of: CuratorPlace): CuratorPages.Works {
        val ref = refOf(of)
        return CuratorPages.Works(ref?.matched == true, ref != null && (ref.kind != CuratorKind.Album || model.music), ref?.matched == true && ref.type == "movie" && act.premiere(ref))
    }
    /** The form shows what runs, and else only what it asked for itself. */
    val work = model.work.takeIf { it.ticket == nav.ticket || it is CuratorWork.Preparing } ?: CuratorWork.Idle
    fun wordsOf(of: CuratorPlace): List<CuratorDo> = when (of) {
        is CuratorPlace.Cover -> CuratorPages.cover()
        is CuratorPlace.Intro -> CuratorPages.intro()
        is CuratorPlace.Contents -> CuratorPages.contents(worksOf(of))
        is CuratorPlace.Pick -> CuratorPages.pick(worksOf(of), last = picksOf(of).lastOrNull()?.key == of.pick, linked = CuratorRules.linkOf(linksOf(of), of.pick) >= 0)
        is CuratorPlace.Links -> CuratorPages.links(linksOf(of).size)
        is CuratorPlace.Find -> CuratorPages.find(finding?.second?.isNotEmpty() == true)
        is CuratorPlace.Album, CuratorPlace.Subject -> emptyList()
        CuratorPlace.Newsstand -> CuratorPages.newsstand()
        CuratorPlace.Saved -> CuratorPages.saved(saved.isNotEmpty(), nav.undo != null)
        CuratorPlace.Form -> CuratorPages.form(work)
    }

    // ---- The works of the open issue are looked up once, by name and year; what is found is kept. ----
    val open = issueOf(place)
    val stand = if (place != CuratorPlace.Newsstand) emptyList() else CuratorRules.standTop(FanartRules.clamp(nav.row(place), standing.size), standing.size).let { from -> standing.subList(from, minOf(from + 3, standing.size)) }
    val wanted = if (stand.isNotEmpty()) stand.mapNotNull { issue -> CuratorRules.coverKey(issue, shelf)?.let { issue to it } }
    else open?.let { issue -> CuratorRules.picks(issue, shelf).map { issue to it.key } }.orEmpty()
    val unknown = wanted.filter { (issue, key) -> CuratorRules.ref(issue, key, shelf)?.matched == false }.map { (issue, key) -> CuratorRules.pickId(issue.id, key) }
    val tried = remember { HashSet<String>() }
    LaunchedEffect(unknown, model.archive.profile) {
        for (id in unknown) {
            // One that was not found is not looked up again on this visit.
            if ("${model.archive.profile}|$id" in tried) continue
            val (issue, key) = id.substringBeforeLast('|') to id.substringAfterLast('|')
            val ref = now.archive.issue(issue)?.ref(key) ?: continue
            val found = quietly { act.match(ref) }
            tried += "${model.archive.profile}|$id"
            if (found == null) continue
            act.change { it.copy(matches = it.matches + (id to found)) }
        }
    }

    // ---- The picture: the work a page is about, the cover's else. ----
    fun artKey(of: CuratorPlace): Pair<CuratorIssue, String>? = issueOf(of)?.let { issue -> (keyOf(of) ?: CuratorRules.coverKey(issue, shelf))?.let { issue to it } }
    val shownOf = if (place == CuratorPlace.Form || place == CuratorPlace.Subject) CuratorRules.coverKey(latest, shelf)?.let { latest to it }
    else (place as? CuratorPlace.Links)?.let { of -> linksOf(of).getOrNull(nav.row(of))?.let { link -> open?.let { it to CuratorRules.seenFrom(link, of.pick).second } } } ?: artKey(place)
    val asked = (listOfNotNull(shownOf) + wanted).distinctBy { CuratorRules.pickId(it.first.id, it.second) }.mapNotNull { (issue, key) -> CuratorRules.ref(issue, key, shelf)?.let { CuratorRules.pickId(issue.id, key) to it } }
    LaunchedEffect(asked) {
        for ((id, ref) in asked) if (id !in pictures || pictures[id] == null && ref.matched) pictures[id] = quietly { act.picture(ref) }
    }
    val shownId = shownOf?.let { CuratorRules.pickId(it.first.id, it.second) }
    var picture by remember { mutableStateOf<FanartPicture?>(null) }
    LaunchedEffect(shownId, shownId?.let { pictures[it] }) {
        if (picture != null && !cuts.hurried) delay(FanartMotion.ART_WAIT_MS)
        picture = shownId?.let { pictures[it] }
    }
    val readable = rememberTonightBright(picture, WordAreas)

    val timed = (place as? CuratorPlace.Pick)?.let { refOf(it) } ?: refOf(place).takeIf { place is CuratorPlace.Contents }
    LaunchedEffect(timed) {
        val ref = timed?.takeIf { it.matched && it.minutes == null && it.kind != CuratorKind.Album && it.type == "movie" } ?: return@LaunchedEffect
        val id = ref.mediaId ?: return@LaunchedEffect
        if (id !in lengths) quietly { act.minutes(ref) }?.let { lengths[id] = it }
    }

    // A note counts as read once it is on the screen because somebody went there: never by focus, and never under another page.
    LaunchedEffect(place, covered) {
        val of = place as? CuratorPlace.Pick ?: return@LaunchedEffect
        if (covered) return@LaunchedEffect
        repeat(2) { withFrameNanos { } }
        act.change { it.copy(read = it.read + (of.issue to it.read[of.issue].orEmpty() + of.pick), opened = it.opened + (of.issue to of.pick)) }
        val at = now.archive.issue(of.issue)?.let { issue -> CuratorRules.picks(issue, now.archive.shelf).indexOfFirst { it.key == of.pick } } ?: -1
        if (at >= 0) nav.setRow(CuratorPlace.Contents(of.issue), at)
    }

    // What can be the title that was not found.
    LaunchedEffect(place) {
        val of = place as? CuratorPlace.Find ?: return@LaunchedEffect
        finding = of.key to null
        val ref = now.archive.issue(of.issue)?.ref(of.pick) ?: return@LaunchedEffect
        finding = of.key to quietly { act.choices(ref) }.orEmpty()
    }

    // ---- The gallery, on the pages that are more picture than words. ----
    var input by remember { mutableIntStateOf(0) }
    var idle by remember { mutableStateOf(false) }
    val canIdle = !covered && menu == null && picture != null && (place is CuratorPlace.Cover || place is CuratorPlace.Contents)
    LaunchedEffect(input, canIdle, idle) {
        if (!canIdle) idle = false
        if (!canIdle || idle) return@LaunchedEffect
        delay(FanartMotion.IDLE_AFTER_MS)
        idle = true
    }
    fun wake() {
        idle = false
        input++
    }
    val drift = remember { Animatable(0f) }
    LaunchedEffect(idle, model.still) {
        if (idle && !model.still) drift.animateTo(1f, infiniteRepeatable(tween(FanartMotion.DRIFT_MS, easing = FanartMotion.Ease), RepeatMode.Reverse))
        else drift.animateTo(0f, tween(1_200, easing = FanartMotion.Ease))
    }
    val bright by animateFloatAsState(if (picture == null) 0f else if (idle) 1f else if (place == CuratorPlace.Subject) minOf(readable, 0.3f) else readable, tween(if (idle) FanartMotion.IDLE_FADE_MS else 600), label = "curatorBright")

    // ---- Going about. ----
    fun slash(dir: Int) { if (!model.still) cuts.start(scope, FanartCutKind.Slash, dir, quick = true) }
    fun depth(dir: Int) { if (!model.still) cuts.plan(FanartCutKind.Depth, dir) }
    fun go(to: CuratorPlace) {
        slash(1)
        menu = null
        nav.go(to)
    }
    fun back() {
        slash(-1)
        if (!nav.back()) {
            nav.clear()
            onExit()
        }
    }
    /** An issue's list, on the note opened last. */
    fun contents(issue: CuratorIssue) {
        val to = CuratorPlace.Contents(issue.id)
        if (to !in nav.stack) CuratorRules.picks(issue, shelf).indexOfFirst { it.key == shelf.opened[issue.id] }.takeIf { it >= 0 }?.let { nav.setRow(to, it) }
        go(to)
    }
    fun links(of: CuratorPlace, key: String) {
        val at = CuratorRules.linkOf(linksOf(of), key)
        val issue = issueOf(of) ?: return
        if (at < 0) return
        val to = CuratorPlace.Links(issue.id, key)
        val there = to in nav.stack
        go(to)
        if (!there) nav.setRow(to, at)
    }
    fun undoable(edit: (CuratorShelf) -> CuratorShelf, undo: (CuratorShelf) -> CuratorShelf) {
        act.change(edit)
        nav.undo = undo
    }
    fun saveIssue(id: String) = act.change { if (id in it.savedIssues) it.copy(savedIssues = it.savedIssues - id) else it.copy(savedIssues = it.savedIssues + (id to System.currentTimeMillis())) }
    fun savePick(id: String) = act.change { if (id in it.savedPicks) it.copy(savedPicks = it.savedPicks - id) else it.copy(savedPicks = it.savedPicks + (id to System.currentTimeMillis())) }
    fun draft(edit: (CuratorDraft) -> CuratorDraft) = act.change { it.withForm(edit) }
    val blockedNote = stringResource(Res.string.curator_title_blocked)
    val hiddenNote = stringResource(Res.string.curator_hidden_note)
    fun start(of: CuratorPlace, asPremiere: Boolean) {
        val ref = refOf(of)?.takeIf { it.matched } ?: return
        if (!act.allowed(ref)) NuvioToastController.show(blockedNote)
        else if (ref.type == "series") act.details(ref, null)
        else act.play(ref, asPremiere)
    }
    fun details(of: CuratorPlace) {
        val ref = refOf(of)?.takeIf { it.matched } ?: return
        val issue = issueOf(of) ?: return
        if (!act.allowed(ref)) NuvioToastController.show(blockedNote)
        else if (ref.kind == CuratorKind.Album) { if (model.music) go(CuratorPlace.Album(issue.id, ref.key)) }
        else act.details(ref, picture?.takeIf { !it.blurred }?.url)
    }
    fun create(again: Boolean) {
        if (!CuratorRules.ready(shelf.form)) go(CuratorPlace.Subject) else nav.ticket = act.create(shelf.form.copy(subject = CuratorRules.subject(shelf.form.subject)), again)
    }
    fun editSubject() {
        nav.typed = shelf.form.subject
        nav.letter = 0
        nav.byKeys = false
        nav.suggested = -1
        go(CuratorPlace.Subject)
    }
    fun subjectDone(text: String) {
        draft { it.copy(subject = CuratorRules.subject(text)) }
        if (model.work !is CuratorWork.Preparing) nav.ticket = null
        back()
    }

    fun run(what: CuratorDo) {
        val issue = issueOf(place)
        when (what) {
            CuratorDo.Open -> when (place) {
                is CuratorPlace.Cover -> go(CuratorPlace.Intro(place.issue))
                CuratorPlace.Form -> ((work as? CuratorWork.Done)?.issue ?: (work as? CuratorWork.Known)?.issue)?.let { slash(1); nav.swap(CuratorPlace.Cover(it)) }
                else -> issue?.let { go(CuratorPlace.Cover(it.id)) }
            }
            CuratorDo.Others, CuratorDo.Issues -> go(CuratorPlace.Newsstand)
            CuratorDo.Saved -> go(CuratorPlace.Saved)
            CuratorDo.Browse, CuratorDo.All -> issue?.let(::contents)
            CuratorDo.First -> issue?.let { of -> CuratorRules.picks(of, shelf).firstOrNull()?.let { go(CuratorPlace.Pick(of.id, it.key)) } }
            CuratorDo.Read -> issue?.let { of -> keyOf(place)?.let { go(CuratorPlace.Pick(of.id, it)) } }
            CuratorDo.Play -> start(place, asPremiere = false)
            CuratorDo.Premiere -> start(place, asPremiere = true)
            CuratorDo.Find -> issue?.let { of -> keyOf(place)?.let { go(CuratorPlace.Find(of.id, it)) } }
            CuratorDo.SaveIssue -> issue?.let { saveIssue(it.id) }
            CuratorDo.SavePick -> issue?.let { of -> keyOf(place)?.let { savePick(CuratorRules.pickId(of.id, it)) } }
            CuratorDo.Next -> picksOf(place).let { all -> all.getOrNull(all.indexOfFirst { it.key == keyOf(place) } + 1) }?.let { slash(1); nav.swap(CuratorPlace.Pick(issue!!.id, it.key)) }
            CuratorDo.Links -> keyOf(place)?.let { links(place, it) }
            CuratorDo.OpenLink -> (place as? CuratorPlace.Links)?.let { of -> linksOf(of).getOrNull(nav.row(of))?.let { go(CuratorPlace.Pick(of.issue, CuratorRules.seenFrom(it, of.pick).second)) } }
            CuratorDo.NextLink -> linksOf(place).size.let { if (it > 1) { depth(1); nav.setRow(place, (nav.row(place) + 1) % it) } }
            CuratorDo.Commission -> go(CuratorPlace.Form)
            CuratorDo.Continue -> saved.getOrNull(FanartRules.clamp(nav.row(place), saved.size))?.let { (of, key) ->
                (key ?: CuratorRules.nextUnread(of, shelf)?.key ?: CuratorRules.picks(of, shelf).firstOrNull()?.key)?.let { go(CuratorPlace.Pick(of.id, it)) }
            }
            CuratorDo.Remove -> saved.getOrNull(FanartRules.clamp(nav.row(place), saved.size))?.let { (of, key) ->
                val id = if (key == null) of.id else CuratorRules.pickId(of.id, key)
                if (key == null) shelf.savedIssues[id]?.let { at -> undoable({ it.copy(savedIssues = it.savedIssues - id) }) { it.copy(savedIssues = it.savedIssues + (id to at)) } }
                else shelf.savedPicks[id]?.let { at -> undoable({ it.copy(savedPicks = it.savedPicks - id) }) { it.copy(savedPicks = it.savedPicks + (id to at)) } }
            }
            CuratorDo.Undo -> nav.undo?.let { act.change(it); nav.undo = null }
            CuratorDo.OtherSaved -> { slash(1); nav.savedPicks = !nav.savedPicks; nav.setRow(place, 0); nav.undo = null }
            CuratorDo.Create -> create(again = false)
            CuratorDo.CreateAnother -> create(again = true)
            CuratorDo.EditSubject -> editSubject()
            CuratorDo.Keep -> act.accept(work.ticket)
            CuratorDo.Settings -> act.settings()
            CuratorDo.Cancel -> if (work is CuratorWork.Preparing || work is CuratorWork.Short) { nav.ticket = work.ticket; act.cancel(work.ticket) } else back()
            CuratorDo.UseTitle -> (place as? CuratorPlace.Find)?.let { of ->
                val chosen = finding?.takeIf { it.first == of.key }?.second?.let { it.getOrNull(FanartRules.clamp(nav.row(of), it.size)) } ?: return@let
                val asIs = now.archive.issue(of.issue)?.ref(of.pick) ?: return@let
                act.change { it.copy(matches = it.matches + (CuratorRules.pickId(of.issue, of.pick) to chosen.copy(key = of.pick, kind = asIs.kind))) }
                back()
            }
            CuratorDo.NoTitle -> back()
        }
    }

    // A finished issue opens only while the form that asked for it is still the page.
    LaunchedEffect(work, place, covered) {
        val done = work as? CuratorWork.Done ?: return@LaunchedEffect
        if (covered || place != CuratorPlace.Form || done.ticket != nav.ticket || menu != null) return@LaunchedEffect
        slash(1)
        nav.swap(CuratorPlace.Cover(done.issue))
    }

    // ---- The menu. ----
    val on = stringResource(Res.string.curator_menu_on)
    val off = stringResource(Res.string.curator_menu_off)
    val choices: List<Choice> = buildList {
        val issue = issueOf(place)
        val key = keyOf(place)
        val pickId = if (issue != null && key != null) CuratorRules.pickId(issue.id, key) else null
        if (place is CuratorPlace.Contents || place is CuratorPlace.Pick) {
            if (key != null && CuratorRules.linkOf(linksOf(place), key) >= 0) add(Choice(stringResource(Res.string.curator_links)) { links(place, key) })
            if (place is CuratorPlace.Contents) add(Choice(stringResource(Res.string.curator_introduction)) { go(CuratorPlace.Intro(place.issue)) })
            if (pickId != null) add(Choice(stringResource(if (pickId in shelf.savedPicks) Res.string.curator_menu_unsave_pick else Res.string.curator_menu_save_pick)) { savePick(pickId) })
            if (refOf(place)?.matched == true && (refOf(place)?.kind != CuratorKind.Album || model.music)) add(Choice(stringResource(Res.string.curator_menu_details)) { details(place) })
            if (pickId != null && picksOf(place).size > 1) add(Choice(stringResource(Res.string.curator_menu_hide)) {
                act.change { it.copy(hidden = it.hidden + pickId) }
                NuvioToastController.show(hiddenNote)
                if (place is CuratorPlace.Pick) issue?.let(::contents)
            })
            if (issue != null && shelf.hidden.any { it.startsWith("${issue.id}|") }) add(Choice(stringResource(Res.string.curator_menu_unhide)) { act.change { s -> s.copy(hidden = s.hidden.filterNotTo(HashSet()) { it.startsWith("${issue.id}|") }) } })
        }
        if (place == CuratorPlace.Form && shelf.handed != null) {
            if (work !is CuratorWork.Preparing) add(Choice(stringResource(Res.string.curator_menu_let_go)) { nav.ticket = null; act.change { it.copy(handed = null) } })
        } else if (place == CuratorPlace.Form) {
            CuratorKind.entries.filter { it != CuratorKind.Album || model.music }.forEach { kind ->
                add(Choice(mixOf(listOf(kind)), if (kind in shelf.form.kinds) on else off, stays = true) { draft { it.copy(kinds = CuratorRules.toggled(it.kinds, kind)) } })
            }
            add(Choice(stringResource(Res.string.curator_menu_personal), if (shelf.personal) on else off, stays = true) { act.change { it.copy(personal = !it.personal) } })
        }
        if (place != CuratorPlace.Form) add(Choice(stringResource(Res.string.curator_commission_title)) { go(CuratorPlace.Form) })
        add(Choice(stringResource(Res.string.curator_menu_weekly), stringResource(if (shelf.weekly) Res.string.curator_menu_weekly_on else Res.string.curator_menu_weekly_off), stays = true) { act.change { it.copy(weekly = !it.weekly) } })
        add(Choice(stringResource(Res.string.curator_menu_usage), stringResource(Res.string.curator_menu_usage_note)) { act.usage() })
    }
    fun choose(i: Int) {
        val choice = choices.getOrNull(i) ?: return
        if (!choice.stays) menu = null
        choice.run()
    }

    // ---- Keys. ----
    val foot = wordsOf(place)
    val word = nav.word(place, foot)
    /** Under the letters: what was typed, once it is long enough, and then the suggestions. */
    val offered = listOfNotNull(CuratorRules.subject(nav.typed).takeIf { it.length in CuratorRules.SUBJECT }) + (CuratorRules.SUGGESTED - CuratorRules.subject(nav.typed))
    fun type(ch: Char) {
        if (nav.typed.length < CuratorRules.SUBJECT.last && !(ch == ' ' && nav.typed.isEmpty())) nav.typed += ch
        nav.suggested = -1
    }
    fun pressLetter(i: Int) {
        nav.letter = i
        nav.byKeys = false
        when (i) {
            FanartMusicRules.LETTERS.length -> type(' ')
            FanartMusicRules.LETTERS.length + 1 -> nav.typed = nav.typed.dropLast(1)
            else -> type(FanartMusicRules.LETTERS[i])
        }
    }
    fun turnPick(by: Int) {
        val of = place as? CuratorPlace.Pick ?: return
        val all = picksOf(of)
        val to = all.getOrNull(all.indexOfFirst { it.key == of.pick } + by) ?: return
        depth(by)
        nav.swap(CuratorPlace.Pick(of.issue, to.key))
    }
    fun turnForm(row: Int, by: Int) {
        if (work is CuratorWork.Preparing) return
        // What was brought along is what the issue is about: its sorts and its number are those of the picks.
        if (row > 0 && shelf.handed != null) return
        nav.ticket = null
        when (row) {
            0 -> editSubject()
            1 -> CuratorRules.MIXES.filter { model.music || CuratorKind.Album !in it }.let { all -> draft { it.copy(kinds = all[FanartRules.wrap((all.indexOf(it.kinds).takeIf { at -> at >= 0 } ?: if (by > 0) -1 else 0) + by, all.size)]) } }
            2 -> CuratorRules.LENGTHS.let { all -> draft { it.copy(length = all[FanartRules.wrap(all.indexOf(it.length) + by, all.size)]) } }
        }
    }
    fun arrows(dx: Int, dy: Int) {
        menu?.let { at ->
            if (dy != 0) menu = FanartRules.clamp(at + dy, choices.size)
            return
        }
        fun sideways() { if (dx != 0 && foot.isNotEmpty()) nav.setWord(place, foot, FanartRules.clamp(nav.word(place, foot) + dx, foot.size)) }
        fun rows(count: Int) {
            if (dy == 0) return sideways()
            val to = FanartRules.clamp(nav.row(place) + dy, count)
            if (to == nav.row(place)) return
            depth(dy)
            nav.setRow(place, to)
        }
        when (place) {
            is CuratorPlace.Contents -> rows(picksOf(place).size)
            CuratorPlace.Saved -> rows(saved.size)
            is CuratorPlace.Find -> rows(finding?.second?.size ?: 0)
            is CuratorPlace.Pick -> if (dy != 0) turnPick(dy) else sideways()
            CuratorPlace.Newsstand -> when {
                dy != 0 -> nav.footed = dy > 0
                nav.footed -> sideways()
                else -> nav.setRow(place, FanartRules.clamp(nav.row(place) + dx, standing.size))
            }
            CuratorPlace.Form -> {
                val row = if (work is CuratorWork.Preparing) 3 else nav.row(place)
                if (dy != 0) { if (work !is CuratorWork.Preparing) nav.setRow(place, FanartRules.clamp(row + dy, 4)) } else if (row == 3) sideways() else if (row > 0) turnForm(row, dx)
            }
            CuratorPlace.Subject -> when {
                nav.suggested >= 0 -> if (dy != 0) nav.suggested = (nav.suggested + dy).coerceIn(-1, offered.lastIndex)
                dx != 0 -> { nav.letter = FanartRules.wrap(nav.letter + dx, FanartMusicRules.KEYS); nav.byKeys = false }
                dy > 0 -> nav.suggested = 0
                // Up from the letters: the subject is as it should be.
                dy < 0 -> if (CuratorRules.subject(nav.typed).length in CuratorRules.SUBJECT) subjectDone(nav.typed)
            }
            else -> sideways()
        }
    }
    fun enter() {
        menu?.let { return choose(it) }
        when {
            place == CuratorPlace.Newsstand && !nav.footed -> run(CuratorDo.Open)
            place == CuratorPlace.Form && work !is CuratorWork.Preparing && nav.row(place) < 3 -> when (nav.row(place)) { 0 -> editSubject(); 1 -> menu = 0; else -> turnForm(2, 1) }
            place == CuratorPlace.Subject -> when {
                nav.suggested >= 0 -> offered.getOrNull(nav.suggested)?.let(::subjectDone)
                !nav.byKeys -> pressLetter(nav.letter)
                CuratorRules.subject(nav.typed).length in CuratorRules.SUBJECT -> subjectDone(nav.typed)
            }
            else -> foot.getOrNull(nav.word(place, foot))?.let(::run)
        }
    }
    fun openMenu() { if (place != CuratorPlace.Subject && place !is CuratorPlace.Find) menu = if (menu == null) 0 else null }
    fun hold() {
        if (menu != null) return
        if ((place is CuratorPlace.Contents || place is CuratorPlace.Pick) && refOf(place)?.matched == true) details(place) else openMenu()
    }
    fun backKey() { if (menu != null) menu = null else back() }

    val root = remember { FocusRequester() }
    var enterAt by remember { mutableLongStateOf(0L) }
    var held by remember { mutableStateOf(false) }
    var backDown by remember { mutableStateOf(false) }
    var swallowUp by remember { mutableStateOf<Key?>(null) }
    val wakePress = remember { FanartWakePress<Key>() }
    fun onKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown && event.type != KeyEventType.KeyUp) return false
        val key = event.navigationKey()
        val down = event.type == KeyEventType.KeyDown
        if (wakePress.consume(event.key, down)) return true
        if (idle) {
            // An arrow brings the words back and does its work; any other key only wakes the page.
            val moves = key in FanartArrows
            if (down) {
                wake()
                if (!moves) {
                    wakePress.begin(event.key)
                    enterAt = 0L
                    held = false
                    backDown = false
                }
            }
            if (!moves || !down) return true
        }
        if (down) input++
        if (!down && swallowUp == event.key) {
            swallowUp = null
            enterAt = 0L
            held = false
            backDown = false
            return true
        }
        val plain = !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed
        if (plain && place == CuratorPlace.Subject && menu == null) {
            val letter = if (down) event.utf16CodePoint.takeIf { it in 32..0xFFFF && it != 127 && it.toChar().let { c -> !c.isISOControl() && c.isDefined() } && (it < 0xE000 || it > 0xF8FF) }?.toChar() else null
            if (letter != null) {
                type(letter)
                nav.letter = FanartMusicRules.letterOf(letter.lowercaseChar(), nav.letter)
                nav.byKeys = true
                swallowUp = event.key
                return true
            }
            if (event.key == Key.Spacebar) {
                if (down) { type(' '); nav.byKeys = true }
                return true
            }
            if (event.key == Key.Backspace && event.utf16CodePoint == BACKSPACE && nav.typed.isNotEmpty()) {
                if (down) { nav.typed = nav.typed.dropLast(1); nav.byKeys = true; swallowUp = event.key }
                return true
            }
        }
        if (event.key == Key.Back || key == Key.Backspace || key == Key.Escape) {
            if (down) backDown = true else if (backDown) {
                backDown = false
                backKey()
            }
            return true
        }
        if (key == Key.Enter || key == Key.NumPadEnter) {
            val at = System.currentTimeMillis()
            if (down) {
                if (enterAt == 0L) {
                    enterAt = at
                    held = false
                } else if (!held && at - enterAt >= FanartMotion.HOLD_MS) {
                    held = true
                    hold()
                }
            } else if (enterAt != 0L) {
                val long = at - enterAt >= FanartMotion.HOLD_MS
                enterAt = 0L
                if (!held) if (long) hold() else enter()
            }
            return true
        }
        if (!plain) return false
        val what: () -> Unit = when (key) {
            Key.DirectionLeft -> { { arrows(-1, 0) } }
            Key.DirectionRight -> { { arrows(1, 0) } }
            Key.DirectionUp -> { { arrows(0, -1) } }
            Key.DirectionDown -> { { arrows(0, 1) } }
            Key.Menu, Key.V, Key.I -> { { openMenu() } }
            else -> return false
        }
        if (down) what()
        return true
    }

    LaunchedEffect(covered) {
        enterAt = 0L
        held = false
        backDown = false
        swallowUp = null
        wakePress.clear()
        if (covered) return@LaunchedEffect
        repeat(FOCUS_TRIES) {
            delay(40)
            if (root.requestFocusLogged()) return@LaunchedEffect
        }
    }
    // Back from a mouse or by voice does not come as a key.
    TabBackHandler(enabled = !covered) { backKey() }

    // ---- What the pages say. ----
    val numbers = stringArrayResource(Res.array.curator_numbers)
    fun number(n: Int): String = numbers.getOrNull(n) ?: n.toString()
    val name = stringResource(Res.string.curator_name)
    @Composable
    fun lengthOf(ref: CuratorRef): Int? = ref.minutes ?: ref.mediaId?.let { lengths[it] }
    @Composable
    fun factsOf(ref: CuratorRef): List<String> = when (ref.kind) {
        CuratorKind.Album -> listOfNotNull(ref.artist, stringResource(ref.kind.word), ref.year?.toString())
        CuratorKind.Film -> listOfNotNull(stringResource(ref.kind.word), ref.year?.toString(), lengthOf(ref)?.let(FanartRules::minutes))
        else -> listOfNotNull(stringResource(ref.kind.word), ref.year?.toString(), lengthOf(ref)?.takeIf { ref.type == "movie" }?.let(FanartRules::minutes))
    }
    @Composable
    fun label(what: CuratorDo, of: CuratorPlace): String {
        val issue = issueOf(of)
        val ref = refOf(of)
        return when (what) {
            CuratorDo.Open -> stringResource(Res.string.curator_open)
            CuratorDo.Others -> stringResource(Res.string.curator_others)
            CuratorDo.Saved -> stringResource(Res.string.curator_saved)
            CuratorDo.Browse -> stringResource(Res.string.curator_browse, number(picksOf(of).size))
            CuratorDo.First -> stringResource(Res.string.curator_first)
            CuratorDo.Read -> stringResource(Res.string.curator_read)
            CuratorDo.Play -> stringResource(when {
                ref?.kind == CuratorKind.Album -> Res.string.curator_play_album
                ref?.type == "series" -> Res.string.curator_episodes
                ref != null && act.started(ref) -> Res.string.curator_resume
                else -> Res.string.curator_play
            })
            CuratorDo.Premiere -> stringResource(Res.string.curator_premiere)
            CuratorDo.Find -> stringResource(Res.string.curator_find)
            CuratorDo.SaveIssue -> stringResource(if (issue != null && issue.id in shelf.savedIssues) Res.string.curator_issue_saved else Res.string.curator_save_issue)
            CuratorDo.SavePick -> stringResource(if (issue != null && CuratorRules.pickId(issue.id, keyOf(of).orEmpty()) in shelf.savedPicks) Res.string.curator_pick_saved else Res.string.curator_save)
            CuratorDo.Next -> stringResource(Res.string.curator_next)
            CuratorDo.All -> stringResource(Res.string.curator_all)
            CuratorDo.Links -> stringResource(Res.string.curator_links)
            CuratorDo.OpenLink -> (of as? CuratorPlace.Links)?.let { at -> linksOf(at).getOrNull(nav.row(at))?.let { refOf(at, CuratorRules.seenFrom(it, at.pick).second)?.title } }.orEmpty().let { stringResource(Res.string.curator_open_title, it) }
            CuratorDo.NextLink -> stringResource(Res.string.curator_next_link)
            CuratorDo.Commission -> stringResource(Res.string.curator_commission)
            CuratorDo.Continue -> stringResource(when {
                nav.savedPicks -> Res.string.curator_read
                issue != null && CuratorRules.nextUnread(issue, shelf) == null -> Res.string.curator_read_again
                else -> Res.string.curator_continue_reading
            })
            CuratorDo.Remove -> stringResource(Res.string.curator_remove)
            CuratorDo.Undo -> stringResource(Res.string.curator_undo)
            CuratorDo.OtherSaved -> stringResource(if (nav.savedPicks) Res.string.curator_saved_issues else Res.string.curator_saved_picks)
            CuratorDo.Issues -> stringResource(if (of == CuratorPlace.Saved) Res.string.curator_browse_issues else Res.string.curator_newsstand)
            CuratorDo.Create -> stringResource(Res.string.curator_create)
            CuratorDo.CreateAnother -> stringResource(Res.string.curator_create_another)
            CuratorDo.EditSubject -> stringResource(Res.string.curator_edit_subject)
            CuratorDo.Keep -> stringResource(Res.string.curator_keep_short, number((work as? CuratorWork.Short)?.picks ?: 0))
            CuratorDo.Settings -> stringResource(Res.string.curator_settings)
            CuratorDo.Cancel -> stringResource(Res.string.curator_cancel)
            CuratorDo.UseTitle -> stringResource(Res.string.curator_use_title)
            CuratorDo.NoTitle -> stringResource(Res.string.curator_none_of_these)
        }
    }

    // ---- The phone. ----
    val padTitle = refOf(place)?.title ?: issueOf(place)?.text?.title ?: name
    RemotePadMirror(
        if (covered) null else RemotePadScreen(
            place = "", heading = name, row = issueOf(place)?.text?.title.orEmpty(), title = padTitle, art = picture?.url,
            key = foot.getOrNull(word)?.let { label(it, place) } ?: "Open",
        ),
    ) { ask ->
        wake()
        when (ask) {
            RemotePadDo.Up -> arrows(0, -1)
            RemotePadDo.Down -> arrows(0, 1)
            RemotePadDo.Left -> arrows(-1, 0)
            RemotePadDo.Right -> arrows(1, 0)
            RemotePadDo.Ok, RemotePadDo.Go -> enter()
            RemotePadDo.Hold -> hold()
            RemotePadDo.Wake -> Unit
        }
    }

    // ---- Drawing. ----
    val wordsAlpha = fanartAlpha(animateFloatAsState(if (idle) 0f else 1f, tween(if (idle) FanartMotion.IDLE_FADE_MS else FanartMotion.FADE_MS), label = "curatorWords"))
    val menuAlpha = fanartAlpha(animateFloatAsState(if (menu != null) 1f else 0f, tween(FanartMotion.FADE_MS), label = "curatorMenu"))
    var wheel by remember { mutableFloatStateOf(0f) }
    var pointer by remember { mutableStateOf<Offset?>(null) }

    BoxWithConstraints(
        modifier.fillMaxSize().then(leave?.screen() ?: Modifier).background(FanartInk.Dark)
            .keyLayer("Curator", active = !covered) { root.requestFocusLogged() }
            .focusGroup().focusRequester(root).onPreviewKeyEvent(::onKey).onKeyEvent { it.key == Key.Enter || it.key == Key.NumPadEnter }.focusable()
            .unclaimedSecondaryClick({ !idle }) { openMenu() }
            .onPointerEvent(PointerEventType.Move, PointerEventPass.Initial) { event ->
                val at = event.changes.firstOrNull()?.position ?: return@onPointerEvent
                val before = pointer
                pointer = at
                if (before != null && (abs(at.x - before.x) > 2f || abs(at.y - before.y) > 2f)) wake()
            }
            .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { event ->
                if (idle) event.changes.forEach { it.consume() }
                wake()
                root.requestFocusLogged()
            }
            .onPointerEvent(PointerEventType.Scroll, PointerEventPass.Main) { event ->
                val was = idle
                wake()
                if (was) return@onPointerEvent
                wheel += event.changes.sumOf { (it.scrollDelta.y + it.scrollDelta.x).toDouble() }.toFloat()
                if (abs(wheel) < 1f) return@onPointerEvent
                val by = if (wheel > 0) 1 else -1
                wheel = 0f
                if (menu == null && place == CuratorPlace.Newsstand) { nav.footed = false; arrows(by, 0) } else if (place != CuratorPlace.Subject) arrows(0, by)
            },
    ) {
        // Drawn on a page 1920 wide, whatever the screen is; a taller screen has its foot lower.
        val density = LocalDensity.current
        val unit = with(density) { maxWidth.toPx() } / 1920f
        if (unit <= 0f) return@BoxWithConstraints
        val height: Dp = (with(density) { maxHeight.toPx() } / unit).dp
        val lift = ((height.value - 1080f) / 2f).coerceAtLeast(0f)
        CompositionLocalProvider(LocalDensity provides Density(unit, 1f), LocalFanartFont provides fanartFontFamily()) {
            Box(Modifier.size(1920.dp, height).clipToBounds()) {
                Box(Modifier.fillMaxSize().then(leave?.picture() ?: Modifier)) {
                    FanartArt(picture, Modifier.fillMaxSize(), drift = { drift.value }, cuts = cuts, bare = picture == null) { url, painter -> ShelfHomeMemory.shownArtPainter = url to painter }
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - bright }.background(FanartInk.Dark))
                }
                FanartCutHost(place, key = place.key + if (place == CuratorPlace.Saved) nav.savedPicks else "", cutter = cuts, modifier = Modifier.fillMaxSize().alpha(wordsAlpha * (1f - menuAlpha))) { of ->
                    val issue = issueOf(of)
                    val live = of == place
                    val words = wordsOf(of)
                    val at = nav.word(of, words)
                    Box(Modifier.fillMaxSize()) {
                        val flat = of == CuratorPlace.Newsstand
                        if (flat) Box(Modifier.fillMaxSize().background(FanartInk.Dark))
                        @Composable
                        fun big(text: String, large: Int = 150, lines: Int = 2, width: Int = CURATOR_COLUMN) = CuratorBig(text, large, width, lines = lines)
                        @Composable
                        fun body(text: String, size: Int = 42) = FanartText(text, size, FontWeight.Light, FanartInk.Light, Modifier.padding(top = 26.dp).width(900.dp), shadow = true, maxLines = 7, lineHeight = 1.22f)
                        @Composable
                        fun page(top: Int, content: @Composable () -> Unit) = Column(Modifier.offset(CURATOR_X.dp, (top + lift).dp)) { content() }
                        fun tapRow(i: Int, then: () -> Unit) { if (live && menu == null) if (nav.row(of) == i) then() else { depth(if (i > nav.row(of)) 1 else -1); nav.setRow(of, i) } }

                        when (of) {
                            is CuratorPlace.Cover -> if (issue != null) {
                                CuratorCrumb(stringResource(Res.string.curator_discover), name)
                                page(216) {
                                    FanartFacts(listOf(stringResource(Res.string.curator_issue, two(issue.number)), dateOf(issue.createdAtMs, model.language)), 40, FontWeight.Light, FanartInk.Light, Modifier.padding(bottom = 30.dp), shadow = true)
                                    big(issue.text.title)
                                    body(issue.text.deck, 50)
                                }
                            }
                            is CuratorPlace.Intro -> if (issue != null) {
                                CuratorCrumb(name, stringResource(Res.string.curator_introduction))
                                page(206) {
                                    FanartFacts(listOf(stringResource(Res.string.curator_issue, two(issue.number)), issue.text.title), 40, FontWeight.Light, FanartInk.Light, Modifier.padding(bottom = 22.dp), shadow = true)
                                    big(issue.text.heading, 136)
                                    body(issue.text.introduction)
                                }
                            }
                            is CuratorPlace.Contents -> if (issue != null) {
                                CuratorCrumb(name, issue.text.title)
                                val mixed = CuratorRules.mixed(issue, shelf)
                                CuratorList(
                                    picksOf(of).mapIndexed { i, pick ->
                                        val ref = CuratorRules.ref(issue, pick.key, shelf)
                                        CuratorRow(
                                            pick.key, two(i + 1), ref?.title.orEmpty(), beside = if (!mixed || ref == null) emptyList() else listOf(ref.artist ?: stringResource(ref.kind.word)),
                                            under = if (mixed && ref != null) factsOf(ref) else emptyList(), hook = pick.hook.takeIf { !mixed },
                                        )
                                    },
                                    FanartRules.clamp(nav.row(of), picksOf(of).size), issue.id, { i -> tapRow(i) { run(CuratorDo.Read) } }, { i -> if (live) { nav.setRow(of, i); openMenu() } },
                                    Modifier.fillMaxSize().offset(y = (192 + lift).dp),
                                )
                            }
                            is CuratorPlace.Pick -> if (issue != null) {
                                CuratorCrumb(name, issue.text.title)
                                val all = picksOf(of)
                                val pick = issue.text.picks.firstOrNull { it.key == of.pick }
                                val ref = refOf(of)
                                if (pick != null && ref != null) page(270) {
                                    val facts = if (ref.kind == CuratorKind.Film) listOfNotNull(ref.year?.toString(), lengthOf(ref)?.let(FanartRules::minutes)) else factsOf(ref)
                                    Row(Modifier.padding(bottom = 26.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                        FanartText(stringResource(Res.string.curator_position, two(all.indexOfFirst { it.key == of.pick } + 1), two(all.size)), 40, FontWeight.Black, FanartInk.Light, shadow = true)
                                        FanartFacts(facts, 40, FontWeight.Light, FanartInk.Light, lead = true, shadow = true)
                                    }
                                    big(ref.title)
                                    body(pick.note)
                                }
                            }
                            is CuratorPlace.Links -> if (issue != null) {
                                CuratorCrumb(name, stringResource(Res.string.curator_links))
                                linksOf(of).getOrNull(nav.row(of))?.let { link ->
                                    val (from, to) = CuratorRules.seenFrom(link, of.pick)
                                    val all = picksOf(of).map { it.key }
                                    page(270) {
                                        Row(Modifier.padding(bottom = 26.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                            FanartText(issue.text.title, 38, FontWeight.Black, FanartInk.Light, shadow = true)
                                            FanartFacts(listOf(stringResource(Res.string.curator_link_position, two(all.indexOf(from) + 1), two(all.indexOf(to) + 1))), 38, FontWeight.Light, FanartInk.Light, lead = true, shadow = true)
                                        }
                                        big(refOf(of, from)?.title.orEmpty(), 112, lines = 1)
                                        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                            val second = refOf(of, to)?.title.orEmpty()
                                            val size = rememberFit(second, 112, CURATOR_COLUMN - 80, 1)
                                            FanartText("/", size, FontWeight.SemiBold, FanartInk.Accent, shadow = true, lineHeight = 0.98f)
                                            FanartText(second, size, FontWeight.Black, FanartInk.Light, Modifier.width((CURATOR_COLUMN - 80).dp), shadow = true, maxLines = 2, lineHeight = 0.98f)
                                        }
                                        body(link.text)
                                    }
                                }
                            }
                            CuratorPlace.Newsstand -> {
                                CuratorCrumb(name, stringResource(Res.string.curator_newsstand), shadow = false)
                                CuratorStand(
                                    standing.map { one -> CuratorCover(one.id, two(one.number), one.text.title, CuratorRules.coverKey(one, shelf)?.let { pictures[CuratorRules.pickId(one.id, it)] }) },
                                    FanartRules.clamp(nav.row(of), standing.size), !nav.footed, tall = (height.value - 1080f + 766f).toInt(),
                                    onCover = { i -> tapRow(i) { run(CuratorDo.Open) }; nav.footed = false }, modifier = Modifier.offset(y = 146.dp),
                                )
                            }
                            CuratorPlace.Saved -> {
                                CuratorCrumb(name, stringResource(if (nav.savedPicks) Res.string.curator_saved_picks else Res.string.curator_saved_issues))
                                if (saved.isEmpty()) page(430) { big(stringResource(Res.string.curator_nothing_saved), 110) }
                                else CuratorList(
                                    saved.map { (one, key) ->
                                        val ref = key?.let { CuratorRules.ref(one, it, shelf) }
                                        if (key != null) CuratorRow(CuratorRules.pickId(one.id, key), null, ref?.title.orEmpty(), hook = one.text.picks.firstOrNull { it.key == key }?.hook)
                                        else CuratorRow(
                                            one.id, two(one.number), one.text.title,
                                            under = listOf(
                                                stringResource(Res.string.curator_progress, CuratorRules.readCount(one, shelf), CuratorRules.picks(one, shelf).size),
                                                CuratorRules.nextUnread(one, shelf)?.let { stringResource(Res.string.curator_up_next, CuratorRules.ref(one, it.key, shelf)?.title.orEmpty()) } ?: stringResource(Res.string.curator_all_read),
                                            ),
                                        )
                                    },
                                    FanartRules.clamp(nav.row(of), saved.size), nav.savedPicks, { i -> tapRow(i) { run(CuratorDo.Continue) } }, { i -> if (live) nav.setRow(of, i) }, Modifier.fillMaxSize().offset(y = (192 + lift).dp),
                                )
                            }
                            CuratorPlace.Form -> {
                                CuratorCrumb(name, stringResource(Res.string.curator_commission_title))
                                val (large, small) = said(work, model.blocked)
                                val busy = work is CuratorWork.Preparing
                                page(186) {
                                    big(if (work is CuratorWork.Short) stringResource(large, number(work.picks)) else stringResource(large), 124, lines = 1)
                                    Column(Modifier.padding(top = 46.dp).graphicsLayer { alpha = if (busy) 0.5f else 1f }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(
                                            stringResource(Res.string.curator_subject) to CuratorRules.subject(shelf.form.subject).ifEmpty { stringResource(Res.string.curator_no_subject) },
                                            stringResource(Res.string.curator_include) to (shelf.handed?.chosen?.joinToString(", ") { it.title } ?: mixOf(shelf.form.kinds)),
                                            stringResource(Res.string.curator_length) to stringResource(Res.string.curator_picks, number(shelf.form.length)).replaceFirstChar { it.uppercase() },
                                        ).forEachIndexed { i, (what, value) ->
                                            val lit = !busy && nav.row(of) == i
                                            Box(Modifier.size(1_500.dp, 82.dp).pointerInput(i) { detectTapGestures { if (!busy && live) { nav.setRow(of, i); enter() } } }, contentAlignment = Alignment.CenterStart) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                                                    FanartText(what, 50, FontWeight.Light, FanartInk.Light, Modifier.alignByBaseline(), shadow = true)
                                                    FanartText("/", 50, FontWeight.SemiBold, FanartInk.Accent, Modifier.alignByBaseline(), shadow = true)
                                                    FanartText(value, if (!lit) 50 else if (value.length <= 28) 64 else 50, if (lit) FontWeight.Black else FontWeight.SemiBold, FanartInk.Light, Modifier.alignByBaseline().width(1_150.dp), shadow = true)
                                                }
                                            }
                                        }
                                    }
                                    body(stringResource(small), 36)
                                }
                            }
                            CuratorPlace.Subject -> {
                                MusicFindLine(nav.typed, nav.letter, live && nav.suggested < 0, FanartInk.Light, ::pressLetter)
                                Box(Modifier.offset(y = 430.dp)) {
                                    FanartText(stringResource(if (offered.size > CuratorRules.SUGGESTED.size || offered.firstOrNull() == CuratorRules.subject(nav.typed)) Res.string.curator_use_subject else Res.string.curator_suggestions), 34, FontWeight.Light, FanartInk.Light, Modifier.offset(60.dp, 0.dp), shadow = true)
                                    MusicLines(
                                        offered.map { MusicLine(it, it) }, nav.suggested.coerceAtLeast(0), resetKey = "suggested", ink = FanartInk.Light, width = 1_700, rowHeight = 84, rows = 6, thin = 48, heavy = 74,
                                        onLine = { i -> offered.getOrNull(i)?.let(::subjectDone) }, onLineSecondary = {}, modifier = Modifier.offset(y = 64.dp), lit = nav.suggested >= 0,
                                    )
                                }
                            }
                            is CuratorPlace.Find -> {
                                CuratorCrumb(name, stringResource(Res.string.curator_find))
                                val found = finding?.takeIf { it.first == of.key }?.second
                                page(170) {
                                    big(issue?.ref(of.pick)?.title.orEmpty(), 96, lines = 1)
                                    body(stringResource(if (found == null) Res.string.curator_find_looking else if (found.isEmpty()) Res.string.curator_find_none else Res.string.curator_find_note), 38)
                                }
                                if (!found.isNullOrEmpty()) MusicLines(
                                    found.map { MusicLine(it.mediaId.orEmpty(), it.title, listOfNotNull(it.artist, it.year?.toString(), stringResource(it.kind.word))) }, FanartRules.clamp(nav.row(of), found.size), resetKey = of.key, ink = FanartInk.Light,
                                    width = 1_800, rowHeight = 88, rows = 5, thin = 48, heavy = 68, onLine = { i -> tapRow(i) { run(CuratorDo.UseTitle) } }, onLineSecondary = {}, modifier = Modifier.offset(y = (430 + lift).dp),
                                )
                            }
                            is CuratorPlace.Album -> Unit
                        }
                        if (words.isNotEmpty()) CuratorWords(
                            words.map { label(it, of) }, at, lit = when (of) { CuratorPlace.Newsstand -> nav.footed; CuratorPlace.Form -> work is CuratorWork.Preparing || nav.row(of) == 3; else -> true },
                            onWord = { i ->
                                if (live && menu == null) {
                                    nav.setWord(of, words, i)
                                    if (of == CuratorPlace.Newsstand) nav.footed = true
                                    if (of == CuratorPlace.Form) nav.setRow(of, 3)
                                    words.getOrNull(i)?.let(::run)
                                }
                            },
                            modifier = Modifier.align(Alignment.BottomStart).padding(start = CURATOR_X.dp, bottom = 54.dp), shadow = !flat,
                        )
                    }
                }
                if (menuAlpha > 0f) {
                    Box(Modifier.fillMaxSize().alpha(menuAlpha)) {
                        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.96f }.background(FanartInk.Dark))
                        CuratorCrumb(name, refOf(place)?.title ?: issueOf(place)?.text?.title ?: stringResource(Res.string.curator_commission_title), shadow = false)
                        MusicLines(
                            choices.map { MusicLine(it.title, it.title, listOfNotNull(it.fact)) }, menu ?: 0, resetKey = "menu", ink = FanartInk.Light, width = 1_720, rowHeight = 96, rows = 7, thin = 52, heavy = 74,
                            onLine = { i -> if (menu == i) choose(i) else menu = i }, onLineSecondary = {}, modifier = Modifier.offset(80.dp, (190 + lift).dp),
                        )
                    }
                }
                val clock by produceState(LocalTime.now()) {
                    while (true) {
                        delay(5_000)
                        value = LocalTime.now()
                    }
                }
                Box(Modifier.align(Alignment.TopEnd).padding(top = 50.dp, end = 60.dp).width(220.dp), contentAlignment = Alignment.TopEnd) {
                    FanartClock(clock.hour * 60 + clock.minute, FanartInk.Light, shadow = place != CuratorPlace.Newsstand)
                }
                FanartCutLines(cuts)
            }
        }
    }
}

/** What was saved, newest first: whole issues, or single picks with the issue they are in. */
internal fun savedOf(archive: CuratorArchiveState, picks: Boolean): List<Pair<CuratorIssue, String?>> =
    if (!picks) archive.shelf.savedIssues.entries.sortedByDescending { it.value }.mapNotNull { archive.issue(it.key)?.to(null) }
    else archive.shelf.savedPicks.entries.sortedByDescending { it.value }.mapNotNull { (id, _) -> archive.issue(id.substringBeforeLast('|'))?.let { issue -> id.substringAfterLast('|').takeIf { key -> issue.ref(key) != null }?.let { issue to it } } }

private fun dateOf(ms: Long, language: String): String =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMMM yyyy", if (language == "en") Locale.UK else Locale.forLanguageTag(language)))

private suspend fun <T> quietly(ask: suspend () -> T?): T? = try {
    ask()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Throwable) {
    null
}

private const val BACKSPACE = 8
private const val FOCUS_TRIES = 50
