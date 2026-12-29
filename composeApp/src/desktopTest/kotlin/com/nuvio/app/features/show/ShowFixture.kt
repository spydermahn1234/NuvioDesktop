// FORK (Spyder): fork:the-show, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.show

import com.nuvio.app.features.tonight.TonightKey
import kotlin.test.assertTrue

/** An invented Nuvio for the tests: nothing is kept outside of memory, and the clock is moved by hand. */
internal class ShowFixture(var f: ShowFacts, on: Set<ShowItem> = emptySet(), val disk: HashMap<String, String> = HashMap()) {
    var now = 1_000L
    val switched = on.toMutableSet()
    val went = ArrayList<ShowGo>()
    val said = ArrayList<ShowSay>()
    var setUps = 0
    var trailers = 0
    private val shown = linkedMapOf("Live TV" to true, "What to watch" to true, "Music" to true, "YouTube" to false, "Discover" to true)
    private val lines = linkedMapOf("Premiere in a cinema" to true, "Trailers first" to true, "Era ident" to false, "Intermission" to false, "Watch-along" to false, "You know this face" to false, "Sleep check" to false)
    private var viewAt = 0
    private var accentAt = 0

    val hands = object : ShowHands {
        override fun facts() = f
        override fun on(item: ShowItem) = item.ready || item in switched
        override fun set(item: ShowItem, on: Boolean) { if (on) switched += item else switched -= item }
        override fun tryIt(item: ShowItem): ShowGo? = if (on(item)) ShowGo.Settings("Playback") else null
        override fun places() = shown.map { (k, v) -> ShowPlace(k, v) { shown[k] = !shown.getValue(k) } }
        override fun rows(step: ShowStep) = when (step) {
            ShowStep.Links -> listOf(
                ShowRow("a", "Add-ons", if (f.addons > 0) "${f.addons} add-ons" else "None yet", "They bring the films and series, and what plays them. Without one, Nuvio has nothing to play. OK opens the page where you add one.", f.addons > 0, go = ShowGo.Settings("Addons")),
                ShowRow("l", "Live TV", if (f.playlists > 0) "1 playlist" else "No playlist", "Your provider's address, or a playlist file.", f.playlists > 0, go = ShowGo.Settings("Iptv")),
                ShowRow("t", "TMDB key", if (f.tmdb) "There" else "None", "Free, from themoviedb.org.", f.tmdb, go = ShowGo.Settings("Keys")),
                ShowRow("r", "Ratings key", "None", "Free, from mdblist.com.", false, go = ShowGo.Settings("Keys")),
                ShowRow("d", "Debrid", "Not connected", "Only if you have such an account.", false, go = ShowGo.Settings("Debrid")),
                ShowRow("h", "Watch history", "On this PC only", "With Trakt, what you watched is known on every device.", false, go = ShowGo.Settings("TraktAuthentication")),
                ShowRow("y", "YouTube account", "Signed out", "For your subscriptions.", false, go = ShowGo.Settings("YouTubeAccount")),
                ShowRow("i", "An AI", "None", "Your ChatGPT plan will do.", false, go = ShowGo.Settings("Discover")),
            )
            ShowStep.Film, ShowStep.Evening -> lines.map { (k, v) -> ShowRow(k, k, if (v) "On" else "Off", "Premiere on a title's page opens a cinema hall, with trailers, trivia and an audience.", v, toggle = { lines[k] = !lines.getValue(k) }) }
            else -> emptyList()
        }
        override fun view() = viewAt
        override fun setView(index: Int) { viewAt = index }
        override fun accent() = accentAt
        override fun setAccent(index: Int) { accentAt = index }
        override fun go(to: ShowGo) { went += to }
    }
    val store = object : ShowDisk {
        override fun get(key: String) = disk[key]
        override fun put(key: String, value: String) { disk[key] = value }
        override fun setUp() { setUps++; f = f.copy(fresh = false) }
    }
    val desk = ShowDesk(hands, store) { now }.also { d -> d.say = { said += it }; d.onTrailer = { trailers += if (it) 1 else -1 } }

    fun pass(ms: Long) { repeat((ms / 50).toInt()) { now += 50; desk.tick(now) } }
    /** The key, and the way it starts to its end. */
    fun key(k: TonightKey) { desk.key(k); if (desk.way != null) pass(2_600) }
    fun does(word: String) {
        val at = desk.words(desk.page).indexOf(word)
        assertTrue(at >= 0, "no \"$word\" in ${desk.words(desk.page)}")
        while (desk.word != at) desk.key(TonightKey.Right)
        key(TonightKey.Ok)
    }

    companion object {
        val PRO = ShowFacts(addons = 5, watched = 900, playlists = 1, tmdb = true, ratings = true, history = true, youTube = true, ai = true, debrid = true, lights = 3)
    }
}
