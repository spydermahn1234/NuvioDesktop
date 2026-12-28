// FORK (Spyder): fork:morning-after, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday.morning

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.iptv.matchday.MatchdayNotesState
import com.nuvio.app.features.iptv.matchday.MatchdayRules
import com.nuvio.app.features.remote.RemotePadDo
import com.nuvio.app.features.remote.RemotePadMirror
import com.nuvio.app.features.remote.RemotePadScreen
import com.nuvio.app.features.tonight.TonightKey
import com.nuvio.app.features.tonight.room.RoomWord
import java.time.ZoneId

/** What the magazine is about, right now. [notes] null: the editorial verdict is not offered. */
internal class MorningHere(
    val now: Long, val zone: ZoneId, val kept: MorningKept, val clock: (Long) -> String, val notes: MatchdayNotesState? = null, val print: (MorningIssue) -> String = { "" },
    /** The match report can be asked for again. */
    val more: Boolean = false, val still: Boolean = false, val covered: Boolean = false,
)

/** What the pages can do. Nothing here plays anything. */
internal class MorningDo(
    val reveal: (key: String, watched: Boolean) -> Unit, val hide: (String) -> Unit, val page: (key: String, chapter: String) -> Unit, val editorial: (MorningIssue) -> Unit,
    /** Asks for what the pages of an open issue need; true: again, because the reader said so. */
    val facts: (MorningIssue, Boolean) -> Unit, val drop: () -> Unit, val leave: () -> Unit,
)

/** When a page came, and whether OK was down before anybody could have read it. */
private class Arm { var at = 0L; var early = false }

/** What the shell draws. */
internal class MorningShown(
    val id: String, val page: MorningPage, val crumb: List<String>, val issue: List<String>, val words: List<RoomWord>, /** -1: the words only say what the keys do. */ val word: Int, val row: Int, /** The rows have the keys. */ val inRows: Boolean,
    val opened: String?, val contents: List<String> = emptyList(), val at: Int = 0, val count: String? = null, val help: String = "",
)

private val Oks = setOf(Key.Enter, Key.NumPadEnter, Key.DirectionCenter, Key.Spacebar)
/** A press of the page before does not reveal anything on this one. */
internal const val MORNING_ARM_MS = 600L

/** fork:morning-after - all the pages, and what each key does. */
@Composable
internal fun MorningScreen(desk: MorningDesk, here: MorningHere, act: MorningDo, modifier: Modifier = Modifier, millis: () -> Long = System::currentTimeMillis) {
    val spot = desk.spot ?: return
    val pages = remember(here.zone, here.clock) { MorningPages(here.zone, here.clock) }
    val doing by rememberUpdatedState(act)
    val all = here.kept.issues
    val reader = here.kept.reader
    val record = spot.issue?.let { k -> all.firstOrNull { it.key == k } }
    val published = record != null && MorningRules.state(record) == MorningState.Published
    // The one place where it is decided. From here on a locked page has the safe record only; the other one is not handed on.
    val open = record?.takeIf { published && reader.open(it.key) }
    val safe = record?.takeIf { open == null }?.let { MorningRules.safe(it, reader) }
    val list = remember(all, reader) { MorningRules.archive(all).map { MorningRules.safe(it, reader) } }

    var said by remember { mutableStateOf("") }
    var opened by remember { mutableStateOf<String?>(null) }
    val arm = remember { Arm() }
    val sight = "${spot.id}|${open != null}"
    LaunchedEffect(sight) { said = ""; opened = null }
    remember(sight) { arm.at = millis() + MORNING_ARM_MS }
    LaunchedEffect(open?.key, open?.homeScore, open?.awayScore) { open?.let { doing.facts(it, false) } }

    val chapters = open?.let { MorningRules.chapters(it, all, reader) }.orEmpty()
    // A chapter that has gone gives its page to the one that stands in its place now.
    val chapter = spot.chapter?.takeIf { open != null }?.let { c -> c.takeIf { it in chapters } ?: chapters.lastOrNull { it.ordinal < c.ordinal } ?: chapters.firstOrNull() }
    val print = open?.let(here.print)
    // A verdict that is on its way is only for the page it was asked for, and for the match as it was then.
    LaunchedEffect(chapter) { if (chapter != MorningChapter.Verdict) doing.drop() }
    LaunchedEffect(print) { doing.drop() }
    LaunchedEffect(open?.key, chapter) { if (open != null && chapter != null && spot.kind == MorningKind.Chapter) doing.page(open.key, chapter.id) }

    fun back() { if (!desk.back()) doing.leave() }
    fun issue(of: MorningSafe) { desk.push(MorningSpot(MorningKind.Issue, of.key)) }
    fun toArchive() = if (open != null) desk.push(MorningSpot(MorningKind.Chapter, open.key, MorningChapter.Archive)) else desk.push(MorningSpot(MorningKind.Archive))
    fun contents() { open?.let { desk.push(MorningSpot(MorningKind.Contents, it.key)) } }
    fun read(c: MorningChapter, turn: Boolean = false) { open?.let { i -> MorningSpot(MorningKind.Chapter, i.key, c).let { if (turn) desk.turn(it) else desk.push(it) } } }

    // ---- The archive. ----
    val filters = remember(list) {
        val seasons = list.map { it.season }.distinct()
        val kinds = list.mapNotNull { it.competition }.distinct().sorted()
        listOf<Pair<String?, (MorningSafe) -> Boolean>>(null to { true }) + (if (seasons.size > 1) seasons.map { s -> s to { i: MorningSafe -> i.season == s } } else emptyList()) + (if (kinds.size > 1) kinds.map { k -> k to { i: MorningSafe -> i.competition == k } } else emptyList())
    }
    fun archivePage(): MorningPage {
        val at = filters.indexOfFirst { it.first == desk.filter }.coerceAtLeast(0)
        val row = if (filters.size < 2) null else MorningRow(FILTER, "Show", filters[at].first ?: "All issues", step = { by -> desk.filter = filters[FanartRules.wrap(at + by, filters.size)].first })
        return pages.archive(list.filter(filters[at].second), row, ::issue)
    }

    val sequence: List<MorningChapter?> = listOf<MorningChapter?>(null) + chapters
    // ---- What can be done with an open issue. What takes something away stands last. ----
    fun morePage(i: MorningIssue): MorningPage {
        val noted = here.notes != null && print != null && print in reader.notes
        return MorningPage(
            over = listOf(chapter?.title ?: "The cover"), big = "More", large = 96, art = MorningArt.Seats,
            rows = listOfNotNull(
                MorningRow("contents", "Contents") { desk.back(); contents() },
                MorningRow("cover", "The cover") { desk.push(MorningSpot(MorningKind.Issue, i.key)) }.takeIf { chapter != null },
                MorningRow("facts", "Look for more facts", "ESPN’s match report") { doing.facts(i, true); said = "Nuvio asks once, as soon as the source allows it. A chapter comes when there is something for it." }.takeIf { here.more },
                MorningRow("editorial", "Editorial verdict", if (here.notes == MatchdayNotesState.Asking) "Asking ChatGPT" else "One request to ChatGPT") { desk.back(); read(MorningChapter.Verdict, turn = true); doing.editorial(i) }.takeIf { here.notes != null && !noted },
                MorningRow("sources", "Sources", listOfNotNull(i.report?.source ?: if (i.feed == "Espn") "ESPN" else i.feed, MorningRules.quote(i)?.evidence).distinct().joinToString(", ")) { said = "The score and the events are of ${here.clock(i.revision)}${i.report?.let { ", the match report is of ${here.clock(it.at)}" }.orEmpty()}." },
                MorningRow("hide", "Hide the result") { doing.hide(i.key); desk.lock(i.key) },
            ),
        )
    }

    val onContents = open != null && spot.kind == MorningKind.Contents
    val more = open != null && spot.kind == MorningKind.More
    val archive = spot.kind == MorningKind.Archive || chapter == MorningChapter.Archive && open != null && !more
    val page = when {
        spot.kind == MorningKind.Archive -> archivePage()
        record == null -> pages.none(waiting = all.any { MorningRules.state(it) != MorningState.Withdrawn })
        open == null -> pages.guard(safe!!)
        more -> morePage(open)
        onContents -> MorningPage(over = listOf("Inside this edition"), big = "Contents", large = 110, art = MorningArt.Room)
        chapter == MorningChapter.Archive -> archivePage()
        chapter != null -> pages.chapter(chapter, open, all, reader, if (here.notes != null) reader.notes[print] else null) ?: pages.verdict(open)
        else -> pages.cover(open)
    }

    // ---- The words. On an open page they say what the keys do; on a locked one they are chosen. ----
    fun turnPage(by: Int) {
        val at = sequence.indexOf(chapter)
        val to = at + by
        if (at < 0 || to !in sequence.indices) return
        sequence[to].let { c -> if (c == null) desk.turn(MorningSpot(MorningKind.Issue, open!!.key)) else read(c, turn = chapter != null) }
    }
    val archiveWord = RoomWord("archive", "The archive") { toArchive() }.takeIf { list.isNotEmpty() }
    val backWord = RoomWord("back", "Back") { back() }
    val chosen = open == null && !archive
    val first = open?.let { reader.access[it.key]?.page }?.let { p -> chapters.firstOrNull { it.id == p } } ?: chapters.firstOrNull()
    val words: List<RoomWord> = when {
        archive && open == null -> listOf(backWord)
        safe != null -> listOfNotNull(
            RoomWord("reveal", "Reveal result") { doing.reveal(safe.key, false) }.takeIf { published }, RoomWord("watched", "I watched this match") { doing.reveal(safe.key, true) }.takeIf { published }, archiveWord, backWord,
        )
        record == null -> listOfNotNull(archiveWord, backWord)
        more || onContents -> listOf(backWord)
        chapter == null -> listOfNotNull(first?.let { c -> RoomWord("read", if (c == chapters.firstOrNull()) "Read issue" else "Go on reading") { read(c) } }, RoomWord("contents", "Contents") { contents() }, RoomWord("more", "More") { desk.push(MorningSpot(MorningKind.More, open!!.key)) })
        else -> listOfNotNull(
            RoomWord("previous", "Previous") { turnPage(-1) }, RoomWord("contents", "Contents") { contents() }, RoomWord("next", "Next") { turnPage(1) }.takeIf { chapter != chapters.last() },
            RoomWord("more", "More") { desk.push(MorningSpot(MorningKind.More, open!!.key, chapter)) }.takeIf { !archive },
        )
    }

    // ---- What has the keys, by name. ----
    val names = if (onContents) chapters.map { it.id } else if (page.rows.isNotEmpty()) page.rows.map { it.id } else words.map { it.id }
    val kept = desk.focus[spot.id]
    val always = archive || more
    val inRows = page.rows.isNotEmpty() && (always || kept != null)
    val at = names.indexOf(kept).takeIf { it >= 0 } ?: if (archive && names.firstOrNull() == FILTER && names.size > 1) 1 else 0
    fun look(i: Int) { said = ""; names.getOrNull(i)?.let { desk.focus[spot.id] = it } }

    fun ok() {
        when {
            onContents -> chapters.getOrNull(at)?.let { read(it) }
            inRows -> page.rows.getOrNull(at)?.let { row -> val run = row.ok; if (run != null) run() else if (row.more != null) opened = if (opened == row.id) null else row.id else row.step?.invoke(1) }
            chosen -> words.getOrNull(at)?.let { w -> if ((w.id == "reveal" || w.id == "watched") && (arm.early || millis() < arm.at)) return; w.run() }
            chapter == null -> words.firstOrNull()?.run?.invoke()
            else -> desk.push(MorningSpot(MorningKind.More, open!!.key, chapter))
        }
    }
    val half = (chapters.size + 1) / 2
    fun step(key: TonightKey) {
        when {
            onContents -> when (key) {
                TonightKey.Up -> look(FanartRules.clamp(at - 1, names.size))
                TonightKey.Down -> look(FanartRules.clamp(at + 1, names.size))
                TonightKey.Left -> if (at >= half) look(at - half)
                TonightKey.Right -> if (at < half) look(minOf(at + half, names.lastIndex).coerceAtLeast(at))
                else -> Unit
            }
            chosen -> when (key) {
                TonightKey.Left -> look(FanartRules.wrap(at - 1, names.size))
                TonightKey.Right -> look(FanartRules.wrap(at + 1, names.size))
                else -> Unit
            }
            key == TonightKey.Up -> if (inRows && at > 0) look(at - 1) else if (inRows && !always) desk.focus.remove(spot.id) else if (open != null && !more) contents()
            key == TonightKey.Down -> if (page.rows.isNotEmpty()) look(if (inRows) FanartRules.clamp(at + 1, names.size) else 0)
            key == TonightKey.Left || key == TonightKey.Right -> {
                val by = if (key == TonightKey.Left) -1 else 1
                val turn = page.rows.getOrNull(at)?.step?.takeIf { inRows }
                if (turn != null) turn(by) else if (open != null && !more) turnPage(by)
            }
            else -> Unit
        }
    }
    val shownWord = if (chosen) at else -1
    // The focus of a locked page is kept by name from the first frame, so that a word that comes or goes does not move it to another one.
    SideEffect { if ((chosen || always || onContents) && desk.spot == spot && desk.focus[spot.id] == null) names.getOrNull(at)?.let { desk.focus[spot.id] = it } }

    val label = record?.let { pages.issueLabel(it.number, it.season) }.orEmpty()
    val crumb = listOf("The Morning After") + when { archive -> listOf("The archive"); onContents -> listOf("Contents"); more -> listOf("More"); chapter != null -> listOf(chapter.title); else -> emptyList() }
    val total = sequence.size + 1
    val count = if (open == null || more) null else when { onContents -> 2; chapter == null -> 1; else -> chapters.indexOf(chapter) + 3 }.let { "${"%02d".format(it)} / ${"%02d".format(total)}" }
    val state = here.notes?.takeIf { chapter == MorningChapter.Verdict && it != MatchdayNotesState.Idle && it != MatchdayNotesState.Done }?.label
    val helps = said.ifEmpty { state ?: if (more && page.rows.getOrNull(at)?.id == "editorial") "OK sends the public facts of this match to OpenAI once, on your own ChatGPT plan, and nothing about you." else "" }

    // The phone is told what stands on this page, and of a locked one that is the fixture.
    RemotePadMirror(
        if (here.covered) null else RemotePadScreen(
            place = "morning", heading = crumb.last(), row = label.joinToString(" / "), title = if (inRows) page.rows.getOrNull(at)?.label.orEmpty() else if (onContents) chapters.getOrNull(at)?.title.orEmpty() else if (chosen) words.getOrNull(at)?.label.orEmpty() else page.big,
            facts = page.facts.firstOrNull().orEmpty(), up = "Contents".takeIf { open != null && !onContents && !more }, left = "Previous".takeIf { chapter != null && !more }, right = "Next".takeIf { open != null && !onContents && !more && chapter != chapters.lastOrNull() },
            key = if (open != null && chapter != null && !archive && !inRows) "More" else "Open",
        ),
    ) { asked ->
        when (asked) {
            RemotePadDo.Up -> step(TonightKey.Up)
            RemotePadDo.Down -> step(TonightKey.Down)
            RemotePadDo.Left -> step(TonightKey.Left)
            RemotePadDo.Right -> step(TonightKey.Right)
            RemotePadDo.Ok, RemotePadDo.Go -> ok()
            RemotePadDo.Hold, RemotePadDo.Wake -> Unit
        }
    }

    MorningShell(
        MorningShown(spot.id, page, crumb, label, words, shownWord, at, inRows, opened, if (onContents) chapters.map { it.title } else emptyList(), at, count, helps), here,
        modifier.onPreviewKeyEvent { e ->
            // OK that was down already when this page came is a press of the page before.
            if (e.key in Oks) { if (e.type == KeyEventType.KeyDown) { if (millis() < arm.at) arm.early = true } }
            false
        },
        onWord = { i -> if (!chosen || i == at) words.getOrNull(i)?.run?.invoke() else look(i) },
        onRow = { i -> if (inRows && i == at) ok() else look(i) }, onContents = { i -> if (i == at) ok() else look(i) },
        onStep = { by -> step(if (by > 0) TonightKey.Down else TonightKey.Up) }, onBack = ::back, onHome = { doing.leave() },
    ) { key ->
        // On a slow frame a second press can come before the page has changed.
        if (key != TonightKey.Back && desk.spot != spot) return@MorningShell
        when (key) {
            TonightKey.Back -> back()
            TonightKey.Ok -> { ok(); arm.early = false }
            else -> step(key)
        }
    }
}

private const val FILTER = "filter"
