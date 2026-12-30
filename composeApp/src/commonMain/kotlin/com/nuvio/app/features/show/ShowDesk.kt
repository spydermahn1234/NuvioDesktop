// FORK (Spyder): fork:the-show, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.show

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nuvio.app.features.home.fanart.FanartAccent
import com.nuvio.app.features.home.fanart.FanartView
import com.nuvio.app.features.navbar.NavBarEntry
import com.nuvio.app.features.tonight.TonightKey

/** Where a word of the show leads to. */
internal sealed interface ShowGo {
    /** A page of Settings by its name. */
    data class Settings(val page: String) : ShowGo
    data class Place(val entry: NavBarEntry) : ShowGo
    data object Morning : ShowGo
}

/** A line of a setup page: a switch, or something to connect. */
internal class ShowRow(val id: String, val label: String, val value: String, val help: String, /** Done, or switched on. */ val good: Boolean, val toggle: (() -> Unit)? = null, val go: ShowGo? = null)

internal class ShowPlace(val label: String, val on: Boolean, val toggle: () -> Unit)

/** All the show knows and changes of the app. The real one is in ShowWiring.kt; tests have one of their own. */
internal interface ShowHands {
    fun facts(): ShowFacts
    fun on(item: ShowItem): Boolean
    fun set(item: ShowItem, on: Boolean)
    fun tryIt(item: ShowItem): ShowGo?
    fun places(): List<ShowPlace>
    fun rows(step: ShowStep): List<ShowRow>
    /** How a row of titles is shown: the place of a FanartView. */
    fun view(): Int
    fun setView(index: Int)
    fun accent(): Int
    fun setAccent(index: Int)
    fun go(to: ShowGo)
}

/** What is remembered: a few short words, for each account on this PC. */
internal interface ShowDisk {
    fun get(key: String): String?
    fun put(key: String, value: String)
    /** The first setup is finished or was left out. */
    fun setUp()
}

internal enum class ShowWayKind(val ms: Int) { Letters(2_100), Slash(620), Doors(1_150), Open(700), Fade(300) }

/** From one page to the next. No [from]: Home; no [to]: Home as well. */
internal class ShowWay(val kind: ShowWayKind, val from: ShowPage?, val to: ShowPage?, val dir: Int, val at: Long, val fromSince: Long)

internal enum class ShowSay { Tick, On, Off, Pass, Through }

/** fork:the-show - which page is up, what is in focus, and what every key does. It draws nothing, and has its time from [clock]. Tested in ShowDeskTest. */
internal class ShowDesk(private val hands: ShowHands, private val disk: ShowDisk, private val clock: () -> Long) {
    var open by mutableStateOf(false)
        private set
    /** Home may be seen, and has the keys: the last doors are opening, or the first slash is on its way. */
    var leaving by mutableStateOf(false)
        private set
    var pages by mutableStateOf<List<ShowPage>>(emptyList())
        private set
    var at by mutableIntStateOf(0)
        private set
    var since by mutableStateOf(0L)
        private set
    var way by mutableStateOf<ShowWay?>(null)
        private set
    /** The word in focus at the foot; on a page of rows -1 while the rows have the keys. */
    var word by mutableIntStateOf(0)
        private set
    var row by mutableIntStateOf(0)
        private set
    /** When each feature was switched on in this show, for its slash and its scene. */
    var onSince by mutableStateOf<Map<ShowItem, Long>>(emptyMap())
        private set
    /** The page goes on by itself then; 0: it does not. */
    private var auto = 0L
    private var setup = false
    /** Told of every sound worth making. */
    var say: (ShowSay) -> Unit = {}
    /** Skips to the end of the trailer's sound as well. */
    var onTrailer: (Boolean) -> Unit = {}

    val page: ShowPage? get() = pages.getOrNull(at)
    /** Goes up with each opening, so that Home is brought forward for it. */
    var turn by mutableIntStateOf(0)
        private set
    /** Selecting a different colour must wake the canvas even if this page was completely still. */
    var colourRevision by mutableIntStateOf(0)
        private set

    // ---- What is remembered. ----

    private fun set(key: String): Set<String> = disk.get(key).orEmpty().split(',').filterTo(LinkedHashSet()) { it.isNotEmpty() }
    fun seen(): Set<String> = set(SEEN)
    private fun see(items: Collection<ShowItem>) {
        val now = seen()
        val next = now + items.map { it.name }
        if (next.size != now.size) disk.put(SEEN, next.joinToString(","))
    }

    fun news(): ShowNews {
        val f = hands.facts()
        if (f.fresh && !ShowRules.seasoned(f)) return ShowNews(setup = true)
        return ShowNews(count = ShowRules.news(f, seen(), hands::on).size)
    }

    /** True once for each lot of new things: the Home line then has its word in focus. */
    fun announce(n: ShowNews): Boolean {
        if (!n.any) return false
        val name = if (n.setup) "setup" else ShowRules.news(hands.facts(), seen(), hands::on).joinToString("+") { it.name }
        if (disk.get(ANNOUNCED) == name) return false
        disk.put(ANNOUNCED, name)
        return true
    }

    /** Somebody who knows Nuvio on a new installation: the first setup is over before it began. */
    fun skipSetupOfPro(): Boolean {
        val f = hands.facts()
        if (!f.fresh || !ShowRules.seasoned(f)) return false
        disk.setUp()
        return true
    }

    // ---- Opening and going. ----

    /** [all]: from Settings, so what was seen comes again. False when there is nothing to show. */
    fun openNews(all: Boolean = false): Boolean {
        val f = hands.facts()
        val items = if (all) ShowRules.all(f) else ShowRules.news(f, seen(), hands::on)
        return start(ShowRules.newsPages(items), 0, false)
    }

    fun openSetup(asked: Boolean = false): Boolean {
        val pages = ShowRules.setupPages(hands.facts(), hands::on, asked)
        // It goes on where it was left.
        val was = disk.get(AT).takeUnless { asked }
        return start(pages, pages.indexOfFirst { name(it) == was }.coerceAtLeast(0), true)
    }

    private fun start(to: List<ShowPage>, first: Int, isSetup: Boolean): Boolean {
        if (to.isEmpty()) return false
        // Replacing an open trailer (for example, opening setup) is an exit too.
        if (open && !leaving && page == ShowPage.Trailer) onTrailer(false)
        val now = clock()
        setup = isSetup
        pages = to
        at = first
        onSince = emptyMap()
        focus()
        since = now
        open = true
        leaving = false
        turn++
        travel(ShowWayKind.Open, null, page, 1, now)
        if (page == ShowPage.Trailer) onTrailer(true)
        return true
    }

    private fun focus() {
        auto = 0L
        word = if (page.let { it is ShowPage.Setup && it.step in ROWS }) -1 else 0
        row = 0
    }

    private fun travel(kind: ShowWayKind, from: ShowPage?, to: ShowPage?, dir: Int, now: Long) {
        way = ShowWay(kind, from, to, dir, now, since)
        when (kind) {
            ShowWayKind.Letters -> say(ShowSay.Through)
            ShowWayKind.Slash, ShowWayKind.Doors -> say(ShowSay.Pass)
            else -> Unit
        }
    }

    private fun goTo(index: Int, kind: ShowWayKind, dir: Int) {
        val from = page
        if (from == ShowPage.Trailer) onTrailer(false)
        (from as? ShowPage.Scene)?.let { see(listOf(it.item)) }
        val now = clock()
        at = index
        travel(kind, from, page, dir, now)
        focus()
        since = now + kind.ms
        if (setup) disk.put(AT, page?.let(::name).orEmpty())
    }

    fun next(kind: ShowWayKind = ShowWayKind.Slash) {
        if (at + 1 < pages.size) goTo(at + 1, if (pages[at + 1] is ShowPage.Scene) kind else ShowWayKind.Slash, 1) else finish()
    }

    private fun back() {
        // The trailer is not gone back to.
        if (at == 0 || pages[at - 1] == ShowPage.Trailer) leave() else goTo(at - 1, ShowWayKind.Slash, -1)
    }

    /** Away in the middle: what was changed stays, and the rest is there the next time. */
    fun leave() {
        if (!open || leaving) return
        if (page == ShowPage.Trailer) onTrailer(false)
        depart(ShowWayKind.Slash)
    }

    /** A covered or disposed host cannot animate its exit; close the trailer now. */
    fun interruptTrailer() {
        if (!open || page != ShowPage.Trailer) return
        leave()
        val ending = way ?: return
        tick(ending.at + ending.kind.ms)
    }

    /** The end was reached: all of it was seen. */
    private fun finish() {
        see(pages.filterIsInstance<ShowPage.Scene>().map { it.item })
        if (setup) {
            // The features without a switch are all there; the sleep check had its line.
            see(ShowItem.entries.filter { it.ready } + ShowItem.Sleep)
            disk.setUp()
            disk.put(AT, "")
        }
        depart(ShowWayKind.Doors)
    }

    private fun depart(kind: ShowWayKind) {
        travel(kind, page, null, -1, clock())
        auto = 0L
        leaving = true
    }

    /** Called for every frame: ends what is over, and goes on where that was asked for. */
    fun tick(now: Long) {
        way?.let { w ->
            if (now - w.at < w.kind.ms) return
            way = null
            if (w.to == null) { open = false; leaving = false; pages = emptyList(); at = 0; return }
        }
        if (auto in 1..now && open) next(ShowWayKind.Letters)
    }

    /** The trailer has come to its end. */
    fun trailerOver() { if (page == ShowPage.Trailer && way?.to != null || page == ShowPage.Trailer && way == null) next(ShowWayKind.Letters) }

    // ---- The words at the foot. ----

    fun words(p: ShowPage?): List<String> = when (p) {
        null, ShowPage.Trailer -> emptyList()
        ShowPage.Reveal -> listOf("Open Nuvio")
        is ShowPage.Setup -> if (at == 0) listOf("Next", "Leave setup out") else listOf("Next", "Finish later")
        is ShowPage.Scene -> buildList {
            val on = hands.on(p.item)
            if (p.item.ready || on) add(NEXT) else { add(ON); add(LATER) }
            hands.tryIt(p.item)?.let { add(if (it is ShowGo.Settings) SETTINGS else TRY) }
            if (!p.item.ready && on) add(OFF)
        }
    }

    fun rows(p: ShowPage?): List<ShowRow> = (p as? ShowPage.Setup)?.takeIf { it.step in ROWS }?.let { hands.rows(it.step) }.orEmpty()

    private fun toggle(item: ShowItem, on: Boolean) {
        val now = clock()
        hands.set(item, on)
        onSince = if (on) onSince + (item to now) else onSince - item
        word = 0
        // It shows what it does, and then goes on.
        auto = if (on) now + SHOWN_MS else 0L
        say(if (on) ShowSay.On else ShowSay.Off)
    }

    private fun act(p: ShowPage) {
        val chosen = words(p).getOrNull(word) ?: return
        when (p) {
            ShowPage.Trailer -> Unit
            ShowPage.Reveal -> finish()
            is ShowPage.Setup -> if (word == 0) next(ShowWayKind.Letters) else {
                if (at == 0) { see(ShowItem.entries); disk.setUp(); disk.put(AT, "") }
                leave()
            }
            is ShowPage.Scene -> when (chosen) {
                ON -> toggle(p.item, true)
                OFF -> toggle(p.item, false)
                NEXT -> next(if (hands.on(p.item) || p.item.ready) ShowWayKind.Letters else ShowWayKind.Slash)
                LATER -> next()
                else -> hands.tryIt(p.item)?.let { auto = 0L; hands.go(it) }
            }
        }
    }

    // ---- Keys. ----

    fun key(k: TonightKey) {
        if (!open || leaving) return
        if (way != null) {
            // Whatever is on its way is there at once. OK does no more than that: it never does what was not named on the screen yet.
            val now = clock()
            way = null
            if (since > now) since = now
            if (k == TonightKey.Ok) return
        }
        val p = page ?: return
        if (p == ShowPage.Trailer) { if (k == TonightKey.Back) leave() else next(ShowWayKind.Letters); return }
        if (k == TonightKey.Back) { back(); return }
        if (p is ShowPage.Setup && setupKey(p.step, k)) return
        when (k) {
            TonightKey.Left, TonightKey.Right -> {
                auto = 0L
                val n = words(p).size
                if (n > 1) { word = (word + if (k == TonightKey.Right) 1 else -1).mod(n); say(ShowSay.Tick) }
            }
            TonightKey.Ok -> act(p)
            else -> auto = 0L
        }
    }

    /** True when the page itself has taken the key. */
    private fun setupKey(step: ShowStep, k: TonightKey): Boolean {
        val dx = when (k) { TonightKey.Left -> -1; TonightKey.Right -> 1; else -> 0 }
        when (step) {
            // Up and Down are the words there, since the arrows to the sides change what the page is about.
            ShowStep.Titles, ShowStep.Colour -> {
                if (dx != 0) {
                    if (step == ShowStep.Titles) hands.setView((hands.view() + dx).mod(FanartView.entries.size))
                    else {
                        hands.setAccent((hands.accent() + dx).mod(FanartAccent.entries.size))
                        colourRevision++
                    }
                    say(ShowSay.Tick)
                    return true
                }
                if (k == TonightKey.Ok) return false
                word = if (k == TonightKey.Down) 1 else 0
                return true
            }
            ShowStep.Places -> {
                val places = hands.places()
                if (row >= places.size) {
                    // The foot: Up goes back to the pictures.
                    if (k != TonightKey.Up) return false
                    row = 0
                    word = 0
                    return true
                }
                if (dx != 0) { row = (row + dx).coerceIn(0, places.lastIndex); say(ShowSay.Tick) }
                else if (k == TonightKey.Down) { row = places.size; word = 0 }
                else if (k == TonightKey.Ok) places.getOrNull(row)?.let { say(if (it.on) ShowSay.Off else ShowSay.On); it.toggle() }
                return true
            }
            else -> {
                val rows = hands.rows(step)
                if (word >= 0) {
                    if (k != TonightKey.Up || rows.isEmpty()) return false
                    word = -1
                    return true
                }
                when (k) {
                    TonightKey.Up -> row = (row - 1).coerceAtLeast(0)
                    TonightKey.Down -> if (row < rows.lastIndex) row++ else word = 0
                    else -> rows.getOrNull(row)?.let { r ->
                        if (r.toggle != null) { say(if (r.good) ShowSay.Off else ShowSay.On); r.toggle.invoke() } else if (k == TonightKey.Ok) r.go?.let(hands::go)
                    }
                }
                if (k == TonightKey.Up || k == TonightKey.Down) say(ShowSay.Tick)
                return true
            }
        }
    }

    /** The mouse: a click puts the focus there, a second one does it. */
    fun tapWord(i: Int) {
        if (way != null || leaving) return
        val onFoot = page.let { it !is ShowPage.Setup || it.step == ShowStep.Titles || it.step == ShowStep.Colour || word >= 0 && (it.step in ROWS || row >= hands.places().size) }
        if (onFoot && word == i) page?.let(::act) else {
            auto = 0L
            word = i
            if ((page as? ShowPage.Setup)?.step == ShowStep.Places) row = hands.places().size
        }
    }

    fun tapRow(i: Int) {
        if (way != null || leaving) return
        val here = row == i && (page as? ShowPage.Setup)?.let { it.step == ShowStep.Places || word < 0 } == true
        row = i
        if ((page as? ShowPage.Setup)?.step in ROWS) word = -1 else word = 0
        if (here) key(TonightKey.Ok)
    }

    /** What stands on the page, for the phone and for a screen reader. */
    fun title(): String = when (val p = page) {
        null -> ""
        ShowPage.Trailer -> "New in Nuvio"
        ShowPage.Reveal -> "All done"
        is ShowPage.Scene -> p.item.label
        is ShowPage.Setup -> name(p.step)
    }

    companion object {
        const val SEEN = "show_seen"
        const val ANNOUNCED = "show_announced"
        const val AT = "show_setup_at"
        const val SHOWN_MS = 6_200L
        const val ON = "Switch on"
        const val OFF = "Switch off"
        const val NEXT = "Next"
        const val LATER = "Not now"
        const val TRY = "Try it now"
        const val SETTINGS = "Its settings"
        val ROWS = setOf(ShowStep.Links, ShowStep.Film, ShowStep.Evening)

        fun name(step: ShowStep): String = when (step) {
            ShowStep.Titles -> "How titles look"
            ShowStep.Colour -> "Colour"
            ShowStep.Places -> "Your places"
            ShowStep.Links -> "What Nuvio needs"
            ShowStep.Film -> "Films and series"
            ShowStep.Evening -> "Home and music"
        }

        fun name(p: ShowPage): String = when (p) {
            ShowPage.Trailer -> "Trailer"
            ShowPage.Reveal -> "Reveal"
            is ShowPage.Setup -> p.step.name
            is ShowPage.Scene -> p.item.name
        }
    }
}
