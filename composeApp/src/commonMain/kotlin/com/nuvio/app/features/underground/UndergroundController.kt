// FORK UI (Spyder): The Underground, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.underground

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the rest of Nuvio does for these pages: its own ways to play and to open, and no other. */
internal interface UgHost {
    /** "Play", "Resume", or "Episodes" for a series. */
    fun playWord(ref: UgRef): String
    fun play(ref: UgRef)
    fun offersPremiere(ref: UgRef): Boolean
    fun premiere(ref: UgRef)
    fun details(ref: UgRef)
    fun playAlbum(album: UgAlbum)
    fun openArtist(ref: UgRef)
    /** Opens Search on [name]. */
    fun find(name: String)
    /** There is something that could play a film. */
    val canPlay: Boolean
    fun started(ref: UgRef): Boolean
    /** What is saved in Nuvio, to start from. */
    fun library(type: UgType): List<UgRef>
    fun say(text: String)
}

internal enum class UgPlace { Landing, Types, Depth, Results, Deeper, Path, Controls, More, Why, Vault, Blind, Issue, Edit, Add, Seed, Menu, Notes }

/** Where the user is on one page; it stays while another page lies over it. */
internal data class UgFrame(val place: UgPlace, val row: Int = 0, val action: Int = 0, /** The keys are on the line at the foot, not on the values over it. */ val foot: Boolean = false, val pick: UgPick? = null)

internal enum class UgShelf(val label: String) { Journeys("Saved journeys"), Picks("Saved picks"), History("History") }

internal enum class UgLoad { Idle, Loading, Failed, Done }

internal enum class UgKey { Up, Down, Left, Right, Ok, Hold, Back, Menu }

internal class UgAction(val label: String, val run: () -> Unit)

/** One line of a list. [step]: how far in it stands. */
internal data class UgRow(val key: String, val title: String, val facts: List<String> = emptyList(), val value: String? = null, val step: Int = 0, val number: String? = null)

/** All that a page shows; the screen draws it and nothing else, and the phone is told the same. */
internal class UgView(
    val place: UgPlace,
    val crumb: Pair<String, String>,
    /** The small line over the large words. */
    val over: List<String> = emptyList(),
    val title: String? = null,
    val facts: List<String> = emptyList(),
    val body: String? = null,
    val small: String? = null,
    val rows: List<UgRow> = emptyList(),
    val row: Int = 0,
    val actions: List<UgAction> = emptyList(),
    val action: Int = 0,
    val foot: Boolean = true,
    val depth: Int? = null,
    /** The title in focus, for its picture. */
    val ref: UgRef? = null,
    /** Said in the place of a list that is empty. */
    val note: String? = null,
    val typed: String? = null,
    val letter: Int = -1,
)

/**
 * fork:underground - all that happens in The Underground, for one profile. The pages are a pile ([frames]): going back shows the
 * one below as it was left. Keys come in by [key]; what is on the screen comes out of [view]. Nothing here asks an AI by itself.
 */
internal class UndergroundController(
    val store: UndergroundStore,
    private val source: UgSource,
    val notes: UndergroundNotes?,
    var host: UgHost,
    private val scope: CoroutineScope,
    /** Where the ranking is worked out: not on the thread that draws. */
    private val work: CoroutineContext,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val random: Random = Random.Default,
) {
    val frames = mutableStateListOf(UgFrame(UgPlace.Landing))
    private val top: UgFrame get() = frames.last()

    var settings by mutableStateOf(store.desk.settings)
        private set
    var type by mutableStateOf(store.desk.type)
        private set
    private var seeds by mutableStateOf(store.desk.seeds)
    private var albumsShown by mutableStateOf(store.desk.albums)
    /** What is being changed and is not kept yet. */
    private var draft by mutableStateOf<UgSettings?>(null)
    /** The draft as it was when a page over it was opened. */
    private var before: UgSettings? = null

    // ---- Results. ----
    var pool by mutableStateOf<UgPool?>(null)
        private set
    var ranking by mutableStateOf<UgRanking?>(null)
        private set
    var load by mutableStateOf(UgLoad.Idle)
        private set
    private val pools = LinkedHashMap<String, UgPool>()
    private var turn = 0
    private var job: Job? = null
    private var chosen: String? = null
    /** The look-up that [pool] is of. */
    private var poolOf: String? = null

    private val facts = mutableStateMapOf<String, UgFacts>()
    private val albums = mutableStateMapOf<String, List<UgAlbum>>()

    // ---- What is kept. ----
    var journeys by mutableStateOf(store.journeys)
        private set
    var picks by mutableStateOf(store.picks)
        private set
    var history by mutableStateOf(store.history)
        private set
    private var rejected by mutableStateOf(store.rejected)
    private var journeyId by mutableStateOf(store.desk.journey)
    val journey: UgJourney? get() = journeys.firstOrNull { it.id == journeyId }

    // ---- Go deeper. ----
    var anchor by mutableStateOf<String?>(null)
        private set
    private var proposals by mutableStateOf<List<UgPick>>(emptyList())
    private var proposed by mutableIntStateOf(0)
    private var deeperPool by mutableStateOf<UgPool?>(null)
    private var deeperMode by mutableStateOf(UgMode.Measured)
    private var deeperLoad by mutableStateOf(UgLoad.Idle)
    /** It is compared with another group than the stop before. */
    private var newGroup by mutableStateOf(false)
    private var deeperTurn = 0
    private var deeperJob: Job? = null

    private var shelf by mutableStateOf(UgShelf.Journeys)
    private var undo by mutableStateOf<(() -> Unit)?>(null)
    /** What cannot be taken back was pressed once. */
    private var sure by mutableStateOf(false)

    // ---- Blind Premiere. ----
    var attempt by mutableStateOf<UgAttempt?>(null)
        private set
    private var blindLoad by mutableStateOf(UgLoad.Idle)
    private var blindJob: Job? = null
    private val blindSeen = HashSet<String>()
    private var shown by mutableStateOf(false)

    var issue by mutableStateOf<UgDraft?>(null)
        private set
    private var issueBefore: UgDraft? = null

    // ---- Choosing where to start. ----
    private var typed by mutableStateOf("")
    private var letter by mutableIntStateOf(0)
    private var found by mutableStateOf<List<UgRef>?>(null)
    private var foundFor by mutableStateOf("")
    private var findJob: Job? = null

    /** The list that is asked about on the page of the notes. */
    private var noteFor by mutableStateOf<List<UgPick>>(emptyList())
    private var noteTurn by mutableIntStateOf(0)
    private var digits = ""
    private var digitsAt = 0L

    val seed: UgRef? get() = seeds[type]
    /** Who the list really starts from: music without a choice starts from an artist who is played a lot. */
    private val from: UgRef? get() = seed ?: pool?.takeIf { load == UgLoad.Done }?.seed

    private fun poolKey() = UgLiveSource.key(type, seed, settings.country.takeIf { type != UgType.Music })

    private fun keepDesk() { store.desk = UgDesk(settings, type, seeds, albumsShown, journeyId) }

    private fun keepJourneys(all: List<UgJourney>) {
        journeys = UgJourneys.kept(all, journeyId)
        store.journeys = journeys
    }

    // ---- The pile of pages. ----

    private fun set(frame: UgFrame) { frames[frames.lastIndex] = frame }
    private fun push(place: UgPlace, row: Int = 0, foot: Boolean = false, pick: UgPick? = null) {
        sure = false
        undo = null
        frames += UgFrame(place, row, foot = foot, pick = pick)
    }

    private fun pop() {
        sure = false
        undo = null
        if (frames.size > 1) frames.removeAt(frames.lastIndex)
    }

    /** Takes pages away down to the newest [place]; when it is not in the pile it is put on the first page. */
    private fun backTo(place: UgPlace) {
        val at = frames.indexOfLast { it.place == place }
        if (at >= 0) while (frames.lastIndex > at) frames.removeAt(frames.lastIndex)
        else {
            while (frames.size > 1) frames.removeAt(frames.lastIndex)
            if (place != UgPlace.Landing) push(place)
        }
    }

    /** The page is left or another profile came: nothing goes on that nobody waits for. */
    fun leave() {
        attempt?.revoke()
        notes?.drop()
    }

    /** A film or a series from its own page: the start of a new journey. */
    fun startFrom(ref: UgRef) {
        val of = when {
            ref.kind == UgKind.Series -> UgType.Series
            ref.genres.any { it.equals("Documentary", ignoreCase = true) } -> UgType.Documentaries
            ref.music -> UgType.Music
            else -> UgType.Films
        }
        type = of
        seeds = seeds + (of to ref)
        while (frames.size > 1) frames.removeAt(frames.lastIndex)
        saw(ref, null, null)
        begin(ref, null, null, settings.depth)
        push(UgPlace.Deeper)
        propose()
    }

    // ---- Results. ----

    private fun openResults(of: UgType) {
        type = of
        chosen = null
        backTo(UgPlace.Landing)
        push(UgPlace.Results)
        keepDesk()
        refresh()
    }

    private fun lately(): List<Set<String>> = history.asSequence().distinctBy { it.ref.key }.take(UgRanker.LATELY).map { it.ref.genres.toSet() }.toList()
    private fun favourites(): List<Set<String>> = picks.map { it.ref.genres.toSet() }

    /** Works the list out again. The pool is looked up once and then stays as it is; a late answer changes nothing. */
    fun refresh() {
        val mine = ++turn
        job?.cancel()
        val key = poolKey()
        val of = type
        val start = seed
        val with = settings
        val known = pools[key]
        if (known == null || key != poolOf) load = UgLoad.Loading
        val recent = lately()
        val liked = favourites()
        val out = rejected.mapTo(HashSet()) { it.key }
        job = scope.launch {
            val found = known ?: source.pool(of, start, with.country.takeIf { of != UgType.Music })
            if (mine != turn) return@launch
            if (found == null) {
                pool = null
                poolOf = null
                ranking = null
                load = UgLoad.Failed
                return@launch
            }
            hold(key, found)
            val next = withContext(work) { UgRanker.rank(found, with, recent, liked, out, seed = start ?: found.seed) }
            if (mine != turn) return@launch
            pool = found
            poolOf = key
            ranking = next
            load = UgLoad.Done
            val at = next.all.indexOfFirst { it.of.ref.key == chosen }.coerceAtLeast(0)
            chosen = next.all.getOrNull(at)?.of?.ref?.key
            val i = frames.indexOfLast { it.place == UgPlace.Results }
            if (i >= 0) frames[i] = frames[i].copy(row = at)
        }
    }

    private fun hold(key: String, found: UgPool) {
        pools.remove(key)
        pools[key] = found
        while (pools.size > POOLS) pools.remove(pools.keys.first())
    }

    private val list: List<UgPick> get() = ranking?.all.orEmpty().takeIf { load != UgLoad.Loading }.orEmpty()
    private fun current(): UgPick? = when (top.place) {
        UgPlace.Results -> list.getOrNull(top.row)
        UgPlace.Deeper -> proposals.getOrNull(proposed)
        else -> top.pick
    }

    private fun album(ref: UgRef): UgAlbum? = albums[ref.key]?.firstOrNull()

    /** The title that has been in focus for a moment: its length, its picture and its record are looked up. */
    fun look(ref: UgRef?) {
        if (ref == null || top.place == UgPlace.Blind) return
        if (ref.key !in facts) scope.launch { source.facts(ref)?.let { facts[ref.key] = it } }
        if (ref.kind == UgKind.Artist && ref.key !in albums) scope.launch { source.albums(ref)?.let { albums[ref.key] = it } }
    }

    fun artOf(ref: UgRef?): String? = ref?.let { it.art ?: facts[it.key]?.art }

    private fun saw(ref: UgRef, depth: Double?, by: String?) {
        history = listOf(UgSeen(ref, nowMs(), depth, by)) + history.filterNot { it.ref.key == ref.key }
        store.history = history
        history = store.history
    }

    private fun saw(pick: UgPick) = saw(pick.of.ref, pick.depth, groupOf(pick)?.metric?.takeIf { pick.depth != null })

    private fun groupOf(pick: UgPick): UgCohort? = (if (frames.any { it.place == UgPlace.Deeper }) deeperPool ?: pool else pool)?.cohort?.takeIf { pick.of.ref.key in it.depths }

    // ---- What can be done with one thing. ----

    private fun playAction(pick: UgPick): UgAction = playAction(pick.of.ref) { saw(pick) }

    private fun playAction(ref: UgRef, first: () -> Unit = {}): UgAction = when (ref.kind) {
        UgKind.Album -> UgAction("Play album") { first(); host.playAlbum(UgAlbum(ref.id, ref.name)) }
        UgKind.Artist -> album(ref)?.let { a -> UgAction("Play album") { first(); host.playAlbum(a) } } ?: UgAction("Open artist") { first(); host.openArtist(ref) }
        else -> UgAction(host.playWord(ref)) { first(); host.play(ref) }
    }

    private fun saveAction(ref: UgRef, reason: String): UgAction {
        val of = if (albumsShown && ref.kind == UgKind.Artist) album(ref)?.let { UgRef(UgKind.Album, it.id, it.title, it.year, poster = it.cover, by = ref.name) } ?: ref else ref
        val saved = picks.any { it.ref.key == of.key }
        return UgAction(if (saved) "Saved" else "Save") {
            picks = if (saved) picks.filterNot { it.ref.key == of.key } else listOf(UgSaved(of, nowMs(), reason)) + picks
            store.picks = picks
        }
    }

    private fun details(ref: UgRef) {
        if (ref.music) host.openArtist(if (ref.kind == UgKind.Album) UgRef(UgKind.Artist, "", ref.by ?: ref.name) else ref) else host.details(ref)
    }

    fun reason(pick: UgPick, seed: UgRef?): String {
        noteTurn
        notes?.note(seed, evidence(pick, seed))?.reason?.let { return it }
        return UgWords.reason(pick.of, seed, pick.depth, groupOf(pick), names())
    }

    private fun names(): Map<String, String> = (listOf(pool, deeperPool).flatMap { p -> p?.candidates.orEmpty() }).associate { it.ref.key to it.ref.name }

    private fun evidence(pick: UgPick, seed: UgRef?): UgEvidence {
        val c = pick.of
        return UgEvidence(c.ref, listOfNotNull(
            UgWords.reason(c, seed, null, null, names()).trimEnd('.'),
            c.tags.takeIf { it.isNotEmpty() }?.let { "genres: " + it.joinToString(", ") },
            c.ref.year?.let { "from $it" },
        ).distinct())
    }

    /** Where the pick in focus came from. */
    private fun origin(): UgRef? = if (frames.any { it.place == UgPlace.Deeper }) journey?.node(anchor)?.ref else from

    // ---- Go deeper. ----

    private fun node(ref: UgRef, target: Int, depth: Double?, group: UgCohort?, reason: String) =
        UgNode(random.nextLong().toULong().toString(16), ref = ref, target = target.coerceIn(0, 100), depth = depth, cohort = group?.id.takeIf { depth != null }, measuredBy = group?.metric.takeIf { depth != null }, reason = reason, atMs = nowMs(), filters = settings)

    private fun begin(root: UgRef, depth: Double?, group: UgCohort?, target: Int) {
        val j = UgJourneys.start(random.nextLong().toULong().toString(16), UgWords.journeyName(root), type, node(root, target, depth, group, ""))
        journeyId = j.id
        anchor = j.active
        keepJourneys(listOf(j) + journeys)
        keepDesk()
    }

    private fun follow(at: String, ref: UgRef, target: Int, depth: Double?, group: UgCohort?, reason: String): Boolean {
        val j = journey ?: return false
        val next = UgJourneys.follow(j, at, node(ref, target, depth, group, reason)) ?: return false
        anchor = next.active
        keepJourneys(journeys.map { if (it.id == next.id) next else it })
        // fork:prove-it - where both were measured in one group the new stop is the less known.
        val was = next.node(at)
        if (depth != null && was?.depth != null && was.cohort == group?.id) com.nuvio.app.core.prove.Prove.that(depth > was.depth, "underground.deeper", "${was.depth.toInt()} to ${depth.toInt()}")
        return true
    }

    /** From the list or from "Why this?": it becomes a stop, after what the list started from. */
    private fun goDeeper(pick: UgPick) {
        val group = groupOf(pick)
        val start = from
        val why = reason(pick, start)
        val here = journey?.takeIf { it.type == type }?.path()?.lastOrNull { it.ref.key == start?.key }
        if (here == null) {
            if (start == null || start.key == pick.of.ref.key) begin(pick.of.ref, pick.depth, group, settings.depth)
            else begin(start, group?.depths?.get(start.key), group, settings.depth - 10)
        }
        val at = here?.id ?: journey!!.active
        if (journey!!.node(at)!!.ref.key != pick.of.ref.key) follow(at, pick.of.ref, settings.depth, pick.depth, group, why)
        saw(pick)
        deeperPool = pool
        backTo(UgPlace.Results)
        push(UgPlace.Deeper)
        propose()
    }

    /** What could come after [anchor]. [fresh]: compared with those near to it, not with the group of before. */
    private fun propose(fresh: Boolean = false) {
        val j = journey ?: return
        val at = j.node(anchor) ?: return
        val mine = ++deeperTurn
        deeperJob?.cancel()
        proposals = emptyList()
        proposed = 0
        deeperLoad = UgLoad.Loading
        val here = deeperPool?.takeIf { !fresh && (it.cohort?.depths?.containsKey(at.ref.key) ?: it.candidates.any { c -> c.ref.key == at.ref.key }) }
        val with = settings.copy(depth = (at.target + 10).coerceAtMost(100))
        val country = settings.country.takeIf { j.type != UgType.Music }
        val key = UgLiveSource.key(j.type, at.ref, country)
        val without = (j.path(at.id).map { it.ref.key } + at.children.mapNotNull { j.node(it)?.ref?.key }).toSet()
        val recent = lately()
        val out = rejected.mapTo(HashSet()) { it.key }
        deeperJob = scope.launch {
            val found = here ?: pools[key] ?: source.pool(j.type, at.ref, country)
            if (mine != deeperTurn) return@launch
            if (found == null) {
                deeperLoad = UgLoad.Failed
                return@launch
            }
            if (here == null) hold(key, found)
            // Only within one group does "less known than the last" mean anything.
            val below = found.cohort?.depths?.get(at.ref.key)
            val next = withContext(work) { UgRanker.rank(found, with, recent, emptyList(), out, without, at.ref, below ?: if (found.cohort != null) -1.0 else null) }
            if (mine != deeperTurn) return@launch
            deeperPool = found
            newGroup = at.cohort != null && found.cohort?.id != at.cohort
            deeperMode = next.mode
            proposals = next.picks.ifEmpty { next.unranked }
            deeperLoad = UgLoad.Done
        }
    }

    private fun openPath() {
        val j = journey ?: return
        push(UgPlace.Path, row = j.path().indexOfFirst { it.id == (anchor ?: j.active) }.let { if (it < 0) j.path().lastIndex else it })
    }

    private fun deeperFrom(id: String) {
        anchor = id
        val at = frames.indexOfLast { it.place == UgPlace.Deeper }
        if (at >= 0) backTo(UgPlace.Deeper) else push(UgPlace.Deeper)
        propose()
    }

    private fun switchTo(id: String) {
        val j = journey ?: return
        val next = j.copy(active = j.tip(id))
        anchor = next.active
        keepJourneys(journeys.map { if (it.id == j.id) next else it })
        backTo(UgPlace.Path)
        set(top.copy(row = next.path().indexOfFirst { it.id == id }.coerceAtLeast(0)))
    }

    /** Exactly where it was left: the stop, the way to it and the choices of then. */
    private fun resume(j: UgJourney) {
        journeyId = j.id
        type = j.type
        settings = j.here.filters.sound()
        anchor = j.active
        deeperPool = null
        keepDesk()
        com.nuvio.app.core.prove.Prove.that(UgJourneys.sound(j) && j.path().last().id == j.active, "underground.continue", "${j.path().size} stops") // fork:prove-it
        openPath()
    }

    private fun other(node: UgNode, j: UgJourney): Pair<UgNode, List<UgNode>>? {
        val on = j.path().map { it.id }
        val kids = node.children.filter { it !in on }.mapNotNull(j::node)
        if (kids.isNotEmpty()) return node to kids
        return j.node(node.parent)?.let { p -> p to j.beside(node.id) }?.takeIf { it.second.isNotEmpty() }
    }

    // ---- Settings. ----

    private fun edit(change: (UgSettings) -> UgSettings) { draft = change(draft ?: settings) }

    private fun openDepth() {
        draft = settings
        push(UgPlace.Depth)
    }

    private fun openControls() {
        before = draft
        if (draft == null) draft = settings
        push(UgPlace.Controls)
    }

    private fun commit(to: UgPlace?) {
        draft?.let { settings = it.sound() }
        draft = null
        before = null
        keepDesk()
        com.nuvio.app.core.prove.Prove.that(store.desk.settings == settings, "underground.depth", "${settings.depth}") // fork:prove-it
        while (top.place == UgPlace.Controls || top.place == UgPlace.More || top.place == UgPlace.Depth) pop()
        when {
            to == UgPlace.Results && top.place != UgPlace.Results -> openResults(type)
            top.place == UgPlace.Results -> refresh()
            top.place == UgPlace.Deeper -> propose()
        }
    }

    /** How many pass the draft's limits; null when those of another country would first have to be looked up. */
    private fun matches(): Int? {
        val s = draft ?: settings
        if (type != UgType.Music && s.country != settings.country) return null
        val p = pools[poolKey()] ?: return null
        val out = rejected.mapTo(HashSet()) { it.key }
        return p.candidates.count { UgRanker.passes(it, s, out, setOfNotNull(p.seed?.key)) }
    }

    /** Looks the list up behind the controls, so that the matches can be counted before Apply. */
    fun warm() {
        if (top.place in setOf(UgPlace.Controls, UgPlace.More, UgPlace.Depth) && poolKey() !in pools && load != UgLoad.Loading) refresh()
    }

    // ---- Blind Premiere. ----

    private fun surprise() {
        push(UgPlace.Blind)
        blindSeen.clear()
        another()
    }

    private fun another() {
        attempt?.revoke()
        attempt = null
        shown = false
        blindLoad = UgLoad.Loading
        blindJob?.cancel()
        blindJob = scope.launch {
            val key = UgLiveSource.key(UgType.Films, null, settings.country)
            val found = pools[key] ?: source.pool(UgType.Films, null, settings.country)?.also { hold(key, it) }
            val out = rejected.mapTo(HashSet()) { it.key }
            val all = found?.let { p -> withContext(work) { UgRanker.rank(p, settings, lately(), favourites(), out, blindSeen) } }?.picks.orEmpty().take(BLIND_FROM).shuffled(random)
            for (pick in all.take(BLIND_LOOKS)) {
                val ref = pick.of.ref
                blindSeen += ref.key
                val about = source.facts(ref)
                val words = if (about?.certificate != null && about.minutes != null) source.warnings(ref) else null
                val f = UgBlindFacts(about?.minutes, about?.certificate, words, host.started(ref) || pick.of.had, host.canPlay)
                if (UgBlindRules.fits(ref, f) && !UgBlindRules.names(ref, words.orEmpty())) {
                    facts[ref.key] = about!!
                    attempt = UgAttempt(ref, f, random)
                    blindLoad = UgLoad.Done
                    return@launch
                }
            }
            blindLoad = UgLoad.Failed
        }
    }

    private fun startPremiere() {
        val now = attempt ?: return
        // Looked at again right before: it may have been started elsewhere, or nothing may be able to play it any more.
        if (!host.canPlay || host.started(now.ref)) return host.say("This film cannot be a surprise any more. Try another")
        if (!now.claim(now.ref)) {
            // Left and come back to: that choice is over. A second press right after the first starts nothing more.
            if (!now.started) another()
            return
        }
        saw(now.ref, null, null)
        com.nuvio.app.core.prove.Prove.that(shown, "underground.named", now.ref.name) // fork:prove-it
        if (host.offersPremiere(now.ref)) host.premiere(now.ref) else host.play(now.ref)
    }

    // ---- An issue. ----

    private fun openIssue() {
        val j = journey ?: return
        issue = UgDraft(random.nextLong().toULong().toString(16), j.name, j.path().map { UgStop(it.ref, null) }, nowMs())
        push(UgPlace.Issue)
        j.path().filter { it.ref.kind == UgKind.Artist }.forEach { look(it.ref) }
    }

    private fun publish() {
        val d = issue ?: return
        val reader = UndergroundCurator.reader
        if (UgIssueRules.problem(d, reader) == null && reader?.open(d) == true) {
            store.drafts = store.drafts.filterNot { it.id == d.id }
            issue = null
            pop()
        } else host.say("The Curator could not take it")
    }

    private fun keepDraft() {
        val d = issue ?: return
        store.drafts = listOf(d.copy(atMs = nowMs())) + store.drafts.filterNot { it.id == d.id }
        host.say("The draft is kept on this PC")
        pop()
    }

    /** What could be added: other stops of the journey, and what was saved. */
    private fun addable(): List<UgRef> {
        val have = issue?.stops.orEmpty().mapTo(HashSet()) { it.ref.key }
        return (journey?.nodes.orEmpty().map { it.ref } + picks.map { it.ref } + history.map { it.ref }).distinctBy { it.key }.filter { it.key !in have }
    }

    private fun editStops(change: (List<UgStop>) -> List<UgStop>) { issue = issue?.let { it.copy(stops = change(it.stops)) } }

    // ---- Where to start. ----

    private fun openSeed() {
        typed = ""
        letter = 0
        found = null
        foundFor = ""
        push(UgPlace.Seed, row = if (starts().isEmpty()) -1 else 0)
    }

    private fun starts(): List<UgRef> {
        if (typed.isNotBlank()) return found.orEmpty()
        val fits: (UgRef) -> Boolean = { r -> when (type) { UgType.Music -> r.kind == UgKind.Artist; UgType.Series -> r.kind == UgKind.Series; else -> r.kind == UgKind.Film } }
        return (history.map { it.ref } + picks.map { it.ref } + host.library(type)).filter(fits).distinctBy { it.key }.take(40)
    }

    private fun search() {
        findJob?.cancel()
        val text = typed.trim()
        if (text.length < 2) {
            found = null
            return
        }
        val of = type
        findJob = scope.launch {
            delay(SEARCH_WAIT_MS)
            val all = source.search(of, text)
            if (typed.trim() != text || type != of) return@launch
            found = all.orEmpty()
            foundFor = text
        }
    }

    private fun startWith(ref: UgRef?) {
        seeds = if (ref == null) seeds - type else seeds + (type to ref)
        openResults(type)
    }

    /** A letter or a number from a keyboard. False when nothing here is typed into. */
    fun type(ch: Char): Boolean {
        when {
            top.place == UgPlace.Seed -> {
                if (typed.length < 60 && !(ch == ' ' && typed.isEmpty())) typed += ch
                set(top.copy(row = -1))
                search()
            }
            top.place == UgPlace.Edit -> issue = issue?.let { if (it.title.length < 60) it.copy(title = it.title + ch) else it }
            ch.isDigit() && onDepth() -> {
                val now = nowMs()
                digits = if (now - digitsAt > DIGITS_MS || digits.length >= 3) "$ch" else digits + ch
                digitsAt = now
                if (digits.toInt() > 100) digits = "$ch"
                edit { it.copy(depth = digits.toInt()) }
            }
            else -> return false
        }
        return true
    }

    private fun onDepth(): Boolean = !top.foot && (top.place == UgPlace.Depth || top.place == UgPlace.Controls && top.row == 0)

    /** Takes the last letter away; false when there is none, and then the key is Back. */
    fun erase(): Boolean {
        if (top.place == UgPlace.Seed && typed.isNotEmpty()) {
            typed = typed.dropLast(1)
            search()
            return true
        }
        if (top.place == UgPlace.Edit && issue?.title?.isNotEmpty() == true) {
            issue = issue?.let { it.copy(title = it.title.dropLast(1)) }
            return true
        }
        return false
    }

    // ---- The menu of a page. ----

    private fun menu(under: UgFrame): List<UgAction> {
        val pick = when (under.place) { UgPlace.Results -> list.getOrNull(under.row); UgPlace.Deeper -> proposals.getOrNull(proposed); else -> under.pick }
        fun go(run: () -> Unit) = { pop(); run() }
        val note = if (pick != null && notes?.possible == true) UgAction("Add editorial notes", go { openNotes(pick) }) else null
        val open = pick?.let { p -> UgAction(if (p.of.ref.music) "Open artist" else "Details", go { saw(p); details(p.of.ref) }) }
        return when (under.place) {
            UgPlace.Landing -> listOfNotNull(
                UgAction("Discovery controls", go(::openControls)),
                journey?.let { UgAction("My journey", go { anchor = it.active; openPath() }) },
                UgAction("Choose where to start", go(::openSeed)),
                UgAction("Reset", go { settings = UgSettings(); seeds = seeds - type; keepDesk(); host.say("Depth, filters and start are as they were at first") }),
            )
            UgPlace.Results -> UgType.entries.filter { it != type }.map { t -> UgAction(t.label, go { openResults(t) }) } + listOfNotNull(
                UgAction("Choose where to start", go(::openSeed)),
                if (seed != null) UgAction("Start from nothing", go { startWith(null) }) else null,
                UgAction("Set depth", go(::openDepth)),
                UgAction("Discovery controls", go(::openControls)),
                if (type == UgType.Music) UgAction(if (albumsShown) "Show the artists" else "Show the albums", go { albumsShown = !albumsShown; keepDesk() }) else null,
                open, note,
            )
            UgPlace.Deeper -> listOfNotNull(UgAction("Discovery controls", go(::openControls)), open, note)
            UgPlace.Why -> listOfNotNull(open, note)
            UgPlace.Path -> {
                val j = journey ?: return emptyList()
                val at = j.path().getOrNull(under.row) ?: return emptyList()
                other(at, j)?.second.orEmpty().map { n -> UgAction("Go over to ${n.ref.name}", go { switchTo(n.id) }) } +
                    UgAction(if (at.ref.music) "Open artist" else "Details", go { details(at.ref) })
            }
            UgPlace.Vault -> vaultRef(under)?.let { r -> listOf(UgAction(if (r.music) "Open artist" else "Details", go { details(r) }), UgAction("Find title", go { host.find(r.name) })) }.orEmpty()
            else -> emptyList()
        }
    }

    private fun vaultRef(f: UgFrame): UgRef? = when (shelf) {
        UgShelf.Journeys -> saved().getOrNull(f.row)?.here?.ref
        UgShelf.Picks -> picks.getOrNull(f.row)?.ref
        UgShelf.History -> history.getOrNull(f.row)?.ref
    }

    private fun saved(): List<UgJourney> = journeys.filter { it.saved }

    private fun openNotes(pick: UgPick) {
        // The one in focus first, then those after it.
        val all = if (top.place == UgPlace.Results) list.drop(top.row) else listOf(pick)
        noteFor = all.take(UgNoteRules.MOST)
        push(UgPlace.Notes)
    }

    private fun sendNotes() {
        val seed = origin()
        val how = notes?.confirm(seed, noteFor.map { evidence(it, seed) }) { noteTurn++ }
        when (how) {
            UgAsked.Sent, UgAsked.Joined -> host.say("ChatGPT writes the notes. They come in by themselves")
            UgAsked.Cached -> host.say("These were asked for already")
            UgAsked.Resting -> host.say("Your ChatGPT plan has reached its limit for now")
            else -> host.say("This needs ChatGPT, signed in under Settings > Discover > AI")
        }
        pop()
    }

    // ---- What a page shows. ----

    fun view(): UgView {
        val f = top
        val here = "The Underground"
        return when (f.place) {
            UgPlace.Landing, UgPlace.Types -> UgView(
                f.place, "Discover" to here, title = here, facts = listOf("${settings.depth}% depth", UgWords.bucket(settings.depth)),
                body = if (f.place == UgPlace.Types) "What are you looking for?" else "Find something you’d never think to search for.",
                actions = if (f.place == UgPlace.Types) UgType.entries.map { t -> UgAction(t.label) { openResults(t) } } else listOf(
                    UgAction("Explore") { push(UgPlace.Types); set(top.copy(action = type.ordinal)) },
                    UgAction("Set depth", ::openDepth),
                    UgAction("The Vault") { shelf = UgShelf.Journeys; push(UgPlace.Vault) },
                    UgAction("Surprise me", ::surprise),
                ),
                action = f.action, ref = journey?.here?.ref,
            )
            UgPlace.Depth -> (draft ?: settings).let { s ->
                UgView(
                    f.place, here to "Set depth", depth = s.depth, title = UgWords.bucket(s.depth), foot = f.foot, action = f.action,
                    actions = listOf(UgAction("Show picks") { commit(UgPlace.Results) }, UgAction("Fine-tune", ::openControls), UgAction("Reset") { edit { it.copy(depth = UgSettings.DEPTH) } }),
                    ref = pool?.candidates?.filter { it.ref.art != null }?.let { all -> all.getOrNull(UgWords.bucketIndex(s.depth) * (all.size - 1).coerceAtLeast(0) / 7)?.ref },
                )
            }
            UgPlace.Results -> results(f, here)
            UgPlace.Deeper -> deeper(f, here)
            UgPlace.Path -> path(f, here)
            UgPlace.Controls, UgPlace.More -> controls(f, here)
            UgPlace.Why -> why(f, here)
            UgPlace.Vault -> vault(f, here)
            UgPlace.Blind -> blind(f, here)
            UgPlace.Issue -> issuePage(f, here)
            UgPlace.Edit, UgPlace.Add -> editing(f, here)
            UgPlace.Seed -> {
                val rows = starts()
                UgView(
                    f.place, here to "Where to start", rows = rows.map { UgRow(it.key, it.name, listOfNotNull(it.year?.take(4))) }, row = f.row, foot = false, typed = typed, letter = if (f.row < 0) letter else -1,
                    over = listOf(if (typed.isBlank()) "Yours" else type.label), ref = rows.getOrNull(f.row),
                    note = if (rows.isNotEmpty()) null else if (typed.isBlank()) "Type the name of ${if (type == UgType.Music) "an artist" else "a ${type.one}"}" else if (foundFor != typed.trim()) "Looking" else "Nothing found",
                )
            }
            UgPlace.Menu -> {
                val under = frames.getOrNull(frames.lastIndex - 1) ?: f
                UgView(f.place, here to "Menu", rows = menu(under).map { UgRow(it.label, it.label) }, row = f.row, foot = false)
            }
            UgPlace.Notes -> UgView(
                f.place, here to "Editorial notes", title = "Ask ChatGPT?",
                body = "One request on your ChatGPT plan, for ${UgWords.count(noteFor.size, "pick")}: ${noteFor.joinToString(", ") { it.of.ref.name }}.",
                small = "What leaves this PC: these names, ${origin()?.let { "${it.name}, " }.orEmpty()}their genres and years, and how they are related. Not your history, your account or your place. The plan’s allowance is shared with ChatGPT itself.",
                actions = listOf(UgAction("Cancel", ::pop), UgAction("Ask once", ::sendNotes)), action = f.action, ref = noteFor.firstOrNull()?.of?.ref,
            )
        }
    }

    private fun results(f: UgFrame, here: String): UgView {
        val picks = list
        val pick = picks.getOrNull(f.row)
        val r = ranking
        val rows = picks.map { p ->
            val ref = p.of.ref
            val a = if (ref.kind == UgKind.Artist) album(ref) else null
            val about = if (ref.kind == UgKind.Artist) a?.let { if (albumsShown) listOfNotNull(ref.name, "Album", it.year) else listOfNotNull(it.title, it.kind ?: "Album", it.year) }.orEmpty() else UgWords.facts(ref, facts[ref.key]?.minutes)
            UgRow(ref.key, if (albumsShown && a != null) a.title else ref.name, about + if (p.depth == null && r?.mode == UgMode.Measured) listOf("not ranked") else emptyList())
        }
        val start = from
        return UgView(
            f.place, here to type.label, over = UgWords.over(type, settings.depth, r, start), rows = rows, row = f.row, action = f.action, ref = pick?.of?.ref,
            small = if (load == UgLoad.Done) UgWords.under(r, pool?.cohort, settings.depth) else null,
            note = when {
                load == UgLoad.Failed -> if (type == UgType.Music) "Deezer did not answer" else "TMDB did not answer"
                load != UgLoad.Done -> "Looking"
                picks.isEmpty() -> if (type == UgType.Music && start == null) "Choose an artist to start from" else "Nothing fits these filters"
                else -> null
            },
            actions = if (pick == null) (if (load == UgLoad.Loading) emptyList() else listOfNotNull(if (load == UgLoad.Failed) UgAction("Try again", ::refresh) else UgAction("Edit filters", ::openControls), UgAction("Change seed", ::openSeed)))
            else {
                val why = UgAction("Why this?") { saw(pick); push(UgPlace.Why, pick = pick) }
                val rest = listOf(UgAction("Go deeper") { goDeeper(pick) }, saveAction(pick.of.ref, reason(pick, start)))
                if (pick.of.ref.music) listOf(playAction(pick), why) + rest else listOf(why, playAction(pick)) + rest
            },
        )
    }

    private fun deeper(f: UgFrame, here: String): UgView {
        val j = journey
        val at = j?.node(anchor)
        val pick = proposals.getOrNull(proposed)
        val target = ((at?.target ?: settings.depth) + 10).coerceAtMost(100)
        val mine = UgAction("My journey", ::openPath)
        val measured = deeperMode == UgMode.Measured && pick?.depth != null
        return UgView(
            f.place, here to "Go deeper", over = listOfNotNull(at?.let { "From ${it.ref.name}" }, at?.let { "${it.target}%" }), title = pick?.of?.ref?.name,
            facts = if (pick == null) emptyList() else if (measured) listOf("$target%", if (newGroup) "Related branch" else "Next depth") else listOf("Another route", "$target% wanted"),
            body = pick?.let { reason(it, at?.ref) }, ref = pick?.of?.ref ?: at?.ref,
            small = if (pick == null) null else if (newGroup && measured) "Compared with another group now: ${deeperPool?.cohort?.size} ${deeperPool?.cohort?.metric}" else if (measured) "${UgWords.percent(pick.depth!!)} of ${deeperPool?.cohort?.size} ${deeperPool?.cohort?.metric}" else "How well known it is cannot be told",
            note = when {
                pick != null -> null
                deeperLoad == UgLoad.Loading -> "Looking"
                deeperLoad == UgLoad.Failed -> "No answer. Try again"
                else -> "Nothing deeper in this group"
            },
            actions = when {
                pick != null && at != null -> listOfNotNull(
                    UgAction("Follow") {
                        val group = deeperPool?.cohort
                        saw(pick)
                        if (follow(at.id, pick.of.ref, target, pick.depth, group, reason(pick, at.ref))) propose()
                    },
                    UgAction("Another pick") { if (proposals.size < 2) host.say("There is no other one here") else proposed = (proposed + 1) % proposals.size }, mine,
                )
                deeperLoad == UgLoad.Loading || at == null -> listOf(mine)
                deeperLoad == UgLoad.Failed -> listOf(UgAction("Try again") { propose() }, mine)
                else -> listOf(UgAction("Branch here") { propose(fresh = true) }, UgAction("Change filters", ::openControls), mine)
            },
            action = f.action,
        )
    }

    private fun path(f: UgFrame, here: String): UgView {
        val j = journey ?: return UgView(f.place, here to "The Rabbit Hole", note = "No journey yet")
        val way = j.path()
        val at = way.getOrNull(f.row) ?: way.last()
        val more = other(at, j)
        return UgView(
            f.place, here to "The Rabbit Hole", over = listOf(j.name, UgWords.count(way.size, "stop")),
            rows = way.mapIndexed { i, n -> UgRow(n.id, n.ref.name, number = (i + 1).toString().padStart(2, '0'), step = i) }, row = f.row.coerceAtMost(way.lastIndex), action = f.action, ref = at.ref,
            facts = more?.let { (p, kids) -> listOf("Another route from ${p.ref.name}") + kids.map { it.ref.name }.take(3) }.orEmpty(),
            actions = listOf(
                UgAction("Branch here") { deeperFrom(at.id) },
                UgAction(if (j.saved) "Saved" else "Save journey") { if (j.saved) host.say("It is in The Vault") else keepJourneys(journeys.map { if (it.id == j.id) it.copy(saved = true) else it }) },
                UgAction("Create issue", ::openIssue),
            ),
        )
    }

    private fun controls(f: UgFrame, here: String): UgView {
        val s = draft ?: settings
        val rows = if (f.place == UgPlace.More) UgControls.more(type) else UgControls.front(type)
        val n = matches()
        return UgView(
            f.place, here to if (f.place == UgPlace.More) "More filters" else "Discovery controls", rows = rows.map { UgRow(it.name, UgControls.label(it, type), value = UgControls.value(it, s)) },
            row = f.row, foot = f.foot, action = f.action, ref = null,
            small = when { n != null -> "${UgWords.count(n, "match", "matches")} in all"; load == UgLoad.Loading -> "Counting"; s.country != settings.country -> "Another country is looked up when you apply"; else -> "" },
            actions = listOf(
                UgAction("Apply") { commit(null) },
                if (f.place == UgPlace.More) UgAction("Fewer", ::pop) else UgAction("More filters") { push(UgPlace.More) },
                UgAction("Reset") { draft = UgSettings() },
            ),
        )
    }

    private fun why(f: UgFrame, here: String): UgView {
        val pick = f.pick ?: return UgView(f.place, here to "Why this?")
        val ref = pick.of.ref
        val start = origin()
        val about = facts[ref.key]
        noteTurn
        val caveat = notes?.note(start, evidence(pick, start))?.caveat ?: UgWords.caveat(pick.of, about?.minutes, UgControls::language)
        val out = rejected.any { it.key == ref.key }
        return UgView(
            f.place, here to "Why this?", title = ref.name, body = reason(pick, start), ref = ref, action = f.action,
            over = listOfNotNull(start?.let { "From ${it.name}" }, pick.depth?.let { "${UgWords.percent(it)} depth" } ?: "depth not known"),
            facts = caveat?.let { listOf("Worth knowing", it) }.orEmpty(),
            small = groupOf(pick)?.let { "Relative to ${it.size} ${it.metric}" },
            actions = listOfNotNull(
                playAction(pick),
                if (!ref.music && host.offersPremiere(ref)) UgAction("Premiere") { saw(pick); host.premiere(ref) } else null,
                UgAction("Go deeper") { goDeeper(pick) },
                saveAction(ref, reason(pick, start)),
                UgAction(if (out) "Undo" else "Not for me") {
                    rejected = if (out) rejected.filterNot { it.key == ref.key } else rejected + ref
                    store.rejected = rejected
                    refresh()
                },
            ),
        )
    }

    private fun vault(f: UgFrame, here: String): UgView {
        val rows = when (shelf) {
            UgShelf.Journeys -> saved().map { UgRow(it.id, it.name, listOf(UgWords.count(it.path().size, "stop"), "Continue from ${it.here.ref.name}")) }
            UgShelf.Picks -> picks.map { UgRow(it.ref.key, it.ref.name, listOfNotNull(it.ref.by, it.ref.year?.take(4), it.ref.genres.firstOrNull())) }
            UgShelf.History -> history.map { UgRow(it.ref.key, it.ref.name, listOfNotNull(it.ref.year?.take(4), it.depth?.let { d -> "${UgWords.percent(d)} of ${it.measuredBy}" })) }
        }
        val at = f.row.coerceIn(0, rows.lastIndex.coerceAtLeast(0))
        val ref = vaultRef(f.copy(row = at))
        fun to(s: UgShelf) = UgAction(s.label) { shelf = s; sure = false; undo = null; set(top.copy(row = 0, action = 0)) }
        val others = UgShelf.entries.filter { it != shelf }.map(::to)
        val main = when {
            rows.isEmpty() -> null
            shelf == UgShelf.Journeys -> UgAction("Continue") { saved().getOrNull(at)?.let(::resume) }
            else -> ref?.let { r -> UgAction("Open") { details(r) } }
        }
        val away = when {
            undo != null -> UgAction("Undo") { undo?.invoke(); undo = null }
            rows.isEmpty() -> null
            shelf == UgShelf.Journeys -> UgAction("Remove") {
                val j = saved()[at]
                keepJourneys(journeys.map { if (it.id == j.id) it.copy(saved = false) else it })
                undo = { keepJourneys((listOf(j) + journeys.filterNot { it.id == j.id })) }
            }
            shelf == UgShelf.Picks -> UgAction("Remove") {
                val was = picks
                picks = picks.filterIndexed { i, _ -> i != at }
                store.picks = picks
                undo = { picks = was; store.picks = was }
            }
            else -> UgAction(if (sure) "Sure? Press OK again" else "Clear history") {
                if (!sure) sure = true else {
                    sure = false
                    history = emptyList()
                    store.history = emptyList()
                }
            }
        }
        return UgView(
            f.place, here to "The Vault", over = listOf(shelf.label, "${rows.size}"), rows = rows, row = at, action = f.action, ref = ref,
            small = UgWords.statistics(history).joinToString(" / ").ifEmpty { null },
            note = if (rows.isEmpty()) when (shelf) { UgShelf.Journeys -> "No saved journeys yet"; UgShelf.Picks -> "No saved picks yet"; UgShelf.History -> "Nothing opened here yet" } else null,
            actions = listOfNotNull(main) + others + listOfNotNull(away),
        )
    }

    private fun blind(f: UgFrame, here: String): UgView {
        val now = attempt
        val crumb = here to "Blind Premiere"
        if (now == null) return UgView(
            f.place, crumb, title = "Go in blind.", body = if (blindLoad == UgLoad.Loading) "Looking for a film" else if (!host.canPlay) "Nothing here can play a film yet. Add an add-on first." else "No film fits now. It must be one you have not started, with a certificate and the official words about what is in it.",
            actions = if (blindLoad == UgLoad.Loading) emptyList() else listOf(UgAction("Try another", ::another), UgAction("Back") { back() }), action = f.action,
        )
        val another = UgAction("Try another") { another(); set(top.copy(action = 0)) }
        val facts = listOfNotNull(now.ref.genres.firstOrNull(), now.facts.minutes?.let { com.nuvio.app.features.home.fanart.FanartRules.minutes(it) }, now.facts.certificate)
        if (shown) return UgView(
            f.place, crumb, title = now.ref.name, facts = listOfNotNull(now.ref.year?.take(4)) + facts, body = now.facts.warnings, ref = now.ref, action = f.action,
            actions = listOf(UgAction(if (host.offersPremiere(now.ref)) "Start Premiere" else "Play", ::startPremiere), UgAction("Details") { details(now.ref) }, another),
        )
        return UgView(
            f.place, crumb, title = "Go in blind.", facts = facts, body = now.facts.warnings, action = f.action,
            small = "Nuvio names a film before it plays it, on the page of its sources too. So its name comes first, and the Premiere after it.",
            actions = listOf(UgAction("Reveal title") { now.reveal(); shown = true; set(top.copy(action = 0)) }, another),
        )
    }

    private fun issuePage(f: UgFrame, here: String): UgView {
        val d = issue ?: return UgView(f.place, here to "Create an issue")
        val reader = UndergroundCurator.reader
        val problem = UgIssueRules.problem(d, reader)
        val few = reader != null && d.stops.size < reader.minimum
        return UgView(
            f.place, here to "Create an issue", over = listOf("The Curator", "New issue"), title = d.title, facts = d.stops.map { s -> s.album?.title?.let { "${s.ref.name}: $it" } ?: s.ref.name },
            body = "Turn ${if (d.stops.size == 1) "this stop" else "these ${UgWords.count(d.stops.size, "stop")}"} into a saved ${if (d.stops.any { it.ref.music }) "reading and listening" else "reading and watching"} guide.",
            small = problem ?: "Uses your ChatGPT plan. What The Curator gets: the title and the names above.", ref = d.stops.firstOrNull()?.ref, action = f.action,
            actions = listOf(
                when {
                    reader == null -> UgAction("Save draft", ::keepDraft)
                    few -> UgAction("Add pick") { push(UgPlace.Add) }
                    problem != null -> UgAction("Save draft", ::keepDraft)
                    else -> UgAction(if (reader.asksItself) "Continue to The Curator" else "Create issue", ::publish)
                },
                UgAction("Edit picks") { issueBefore = d; push(UgPlace.Edit) },
                UgAction("Cancel") { back() },
            ),
        )
    }

    private fun editing(f: UgFrame, here: String): UgView {
        val d = issue ?: return UgView(f.place, here to "Edit picks")
        if (f.place == UgPlace.Add) {
            val all = addable()
            return UgView(
                f.place, here to "Add a pick", rows = all.map { UgRow(it.key, it.name, listOfNotNull(it.by, it.year?.take(4))) }, row = f.row, action = f.action, ref = all.getOrNull(f.row), note = if (all.isEmpty()) "Nothing else was saved or opened here" else null,
                actions = listOf(UgAction(if (all.isEmpty()) "Back" else "Add") { all.getOrNull(f.row)?.let { r -> editStops { it + UgStop(r) }; look(r) }; pop() }),
            )
        }
        val at = f.row - 1
        val stop = d.stops.getOrNull(at)
        fun shift(by: Int) { val to = at + by; if (to in d.stops.indices) { editStops { UgIssueRules.move(it, at, by) }; set(top.copy(row = to + 1)) } }
        val records = stop?.ref?.takeIf { it.kind == UgKind.Artist }?.let { albums[it.key] }.orEmpty()
        return UgView(
            f.place, here to "Edit picks", over = listOf(d.title.ifBlank { "No title" }, UgWords.count(d.stops.size, "stop")),
            rows = listOf(UgRow("title", d.title.ifEmpty { "Type a title" }, listOf("Title", "type to change it"))) + d.stops.map { UgRow(it.ref.key, it.ref.name, listOfNotNull(it.album?.title, it.album?.year)) },
            row = f.row, action = f.action, ref = stop?.ref,
            actions = listOfNotNull(
                UgAction("Done") { issueBefore = null; pop() },
                if (stop != null) UgAction("Up") { shift(-1) } else null,
                if (stop != null) UgAction("Down") { shift(1) } else null,
                if (records.isNotEmpty()) UgAction("Next record") { val i = records.indexOfFirst { it.id == stop?.album?.id }; editStops { all -> all.mapIndexed { n, s -> if (n == at) s.copy(album = records.getOrNull(i + 1)) else s } } } else null,
                if (stop != null && d.stops.size > 1) UgAction("Remove") { editStops { it.filterIndexed { i, _ -> i != at } }; set(top.copy(row = (f.row).coerceAtMost(d.stops.size - 1), action = 0)) } else null,
                UgAction("Add pick") { push(UgPlace.Add) },
            ),
        )
    }

    // ---- Keys. ----

    /** One page up; false on the first page, and then Back is Discover's own. */
    fun back(): Boolean {
        when (top.place) {
            UgPlace.Landing -> return false
            UgPlace.Depth -> draft = null
            UgPlace.Controls -> draft = before.also { before = null }
            UgPlace.Blind -> {
                attempt?.revoke()
                attempt = null
                blindJob?.cancel()
            }
            UgPlace.Edit -> issueBefore?.let { issue = it; issueBefore = null }
            UgPlace.Issue -> issue = null
            UgPlace.Seed -> findJob?.cancel()
            UgPlace.Deeper -> {
                deeperTurn++
                deeperJob?.cancel()
            }
            else -> Unit
        }
        pop()
        return true
    }

    /** A click on a line: into focus, and a second one does what OK does. */
    fun tapRow(i: Int) { if (i == top.row && !top.foot) key(UgKey.Ok) else moveTo(i) }

    fun tapAction(i: Int) {
        val v = view()
        set(top.copy(action = i, foot = if (v.foot) top.foot else true))
        v.actions.getOrNull(i)?.run?.invoke()
    }

    fun tapLetter(i: Int) {
        letter = i
        press(i)
    }

    private fun press(i: Int) {
        val letters = com.nuvio.app.features.music.fanart.FanartMusicRules.LETTERS
        when (i) {
            letters.length -> type(' ')
            letters.length + 1 -> erase()
            else -> type(letters[i])
        }
    }

    private fun moveTo(i: Int) {
        sure = false
        undo = null
        set(top.copy(row = i, foot = false))
        if (top.place == UgPlace.Results) chosen = list.getOrNull(i)?.of?.ref?.key
    }

    fun key(k: UgKey): Boolean {
        val f = top
        if (k == UgKey.Back) return back()
        val v = view()
        if (k == UgKey.Menu || k == UgKey.Hold && v.ref == null || k == UgKey.Hold && f.place in setOf(UgPlace.Landing, UgPlace.Path)) {
            if (f.place != UgPlace.Menu && menu(f).isNotEmpty()) push(UgPlace.Menu)
            return true
        }
        if (k == UgKey.Hold) {
            // Never on a page that keeps a name back.
            if (f.place != UgPlace.Blind) v.ref?.let { r -> current()?.let(::saw); details(r) }
            return true
        }
        val turn = when (k) { UgKey.Left, UgKey.Up -> -1; else -> 1 }
        when (f.place) {
            UgPlace.Menu -> when (k) {
                UgKey.Up, UgKey.Down -> set(f.copy(row = (f.row + turn).coerceIn(0, v.rows.lastIndex.coerceAtLeast(0))))
                UgKey.Ok -> menu(frames[frames.lastIndex - 1]).getOrNull(f.row)?.run?.invoke()
                else -> Unit
            }
            UgPlace.Seed -> when {
                f.row < 0 -> when (k) {
                    UgKey.Left, UgKey.Right -> letter = Math.floorMod(letter + turn, com.nuvio.app.features.music.fanart.FanartMusicRules.KEYS)
                    UgKey.Down -> if (v.rows.isNotEmpty()) set(f.copy(row = 0))
                    UgKey.Ok -> press(letter)
                    else -> Unit
                }
                k == UgKey.Up || k == UgKey.Down -> set(f.copy(row = (f.row + turn).coerceIn(-1, v.rows.lastIndex)))
                k == UgKey.Ok -> starts().getOrNull(f.row)?.let(::startWith)
                else -> Unit
            }
            UgPlace.Depth, UgPlace.Controls, UgPlace.More -> when (k) {
                UgKey.Left, UgKey.Right ->
                    if (f.foot) set(f.copy(action = (f.action + turn).coerceIn(0, v.actions.lastIndex)))
                    else edit { UgControls.stepped(if (f.place == UgPlace.Depth) UgControl.Depth else (if (f.place == UgPlace.More) UgControls.more(type) else UgControls.front(type))[f.row], it, turn) }
                UgKey.Down -> if (!f.foot) if (f.row < v.rows.lastIndex) set(f.copy(row = f.row + 1)) else set(f.copy(foot = true))
                UgKey.Up -> if (f.foot) set(f.copy(foot = false)) else if (f.row > 0) set(f.copy(row = f.row - 1))
                else -> v.actions.getOrNull(f.action)?.run?.invoke()
            }
            else -> when (k) {
                UgKey.Left, UgKey.Right -> if (v.actions.isNotEmpty()) {
                    sure = false
                    set(f.copy(action = (f.action.coerceAtMost(v.actions.lastIndex) + turn).coerceIn(0, v.actions.lastIndex)))
                }
                UgKey.Up, UgKey.Down -> when {
                    v.rows.isNotEmpty() -> moveTo((v.row + turn).coerceIn(0, v.rows.lastIndex))
                    // Up goes back along the way, and nothing that was gone to is lost.
                    f.place == UgPlace.Deeper -> {
                        val j = journey
                        val to = if (turn < 0) j?.node(anchor)?.parent else j?.path()?.let { way -> way.getOrNull(way.indexOfFirst { it.id == anchor } + 1)?.id }
                        if (to != null && to != anchor) {
                            anchor = to
                            propose()
                        }
                    }
                }
                else -> v.actions.getOrNull(f.action.coerceAtMost(v.actions.lastIndex.coerceAtLeast(0)))?.run?.invoke()
            }
        }
        return true
    }

    private companion object {
        const val POOLS = 8
        const val BLIND_FROM = 40
        const val BLIND_LOOKS = 10
        const val SEARCH_WAIT_MS = 450L
        const val DIGITS_MS = 1_500L
    }
}
