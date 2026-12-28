// FORK (Spyder): fork:matchday, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nuvio.app.features.iptv.IptvWallItem

/** [Now] is the match as it stands: the programme before it, the match, half-time, the report. */
internal enum class MatchdayPlace(val crumb: String) {
    Now("Programme"), Programme("Programme"), Story("The story so far"), Preview("Match preview"), Team("Team news"), Others("Team news"), Tactics("Tactics"),
    Watch("Where to watch"), Channels("Choose channel"), Events("Match events"), Stats("Statistics"), Ratings("Player ratings"), Table("The bigger picture"),
    Results("This week’s results"), Next("Next fixture"), Reminders("Reminders"), Analysis("Analysis"),
}

/** What has the keys, by name, and where it stood. */
internal data class MatchdayFocus(val row: String? = null, val rowAt: Int = 0, val word: String? = null, val wordAt: Int = 0, val foot: Boolean = true)

/** fork:matchday - where the viewer is, in memory only. It is kept while a channel plays, so coming back from it is coming back to the same word. */
internal class MatchdayDesk {
    private var scope: String? = null
    private var profile = 0

    /** The match whose pages are open, as it was on the line it was opened from. */
    var item by mutableStateOf<IptvWallItem.Match?>(null)
        private set
    var stack by mutableStateOf(listOf(MatchdayPlace.Now))
        private set
    val place: MatchdayPlace get() = stack.last()
    val focus = mutableStateMapOf<MatchdayPlace, MatchdayFocus>()
    private val snaps = mutableStateMapOf<MatchdayKey, MatchdaySnap>()

    val open: Boolean get() = item != null

    /** Another profile or playlist: nothing of the last one stays. */
    fun enter(profile: Int, playlist: String) {
        val of = "$profile|$playlist"
        if (scope == of) return
        clear()
        scope = of
        this.profile = profile
    }

    private fun key(of: IptvWallItem.Match) = MatchdayKey(profile, of.match.feed, of.match.competitionKey, of.match.id)

    fun show(of: IptvWallItem.Match, seenAt: Long? = null) {
        focus.clear()
        stack = listOf(MatchdayPlace.Now)
        item = of
        see(MatchdaySnap(of.match, seenAt))
    }

    /** The match as it is known now. */
    val snap: MatchdaySnap? get() = item?.let { snaps[key(it)] ?: MatchdaySnap(it.match, null) }

    fun see(new: MatchdaySnap) {
        val of = item ?: return
        if (new.match.id != of.match.id || new.match.feed != of.match.feed) return
        val k = key(of)
        val next = MatchdayRules.reduce(snaps[k], new)
        if (next != snaps[k]) snaps[k] = next
    }

    fun go(to: MatchdayPlace) {
        focus.remove(to)
        stack = stack.takeWhile { it != to } + to
    }

    /** One page back; false when there is none. */
    fun back(): Boolean {
        if (stack.size == 1) return false
        stack = stack.dropLast(1)
        return true
    }

    /** To the first page of the match, as it was left. */
    fun home() { stack = listOf(MatchdayPlace.Now) }

    fun close() {
        item = null
        stack = listOf(MatchdayPlace.Now)
        focus.clear()
    }

    fun clear() {
        close()
        snaps.clear()
        scope = null
    }
}
