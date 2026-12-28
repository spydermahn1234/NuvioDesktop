// FORK (Spyder): fork:smart-guide, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.smart

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate

internal enum class EpgPlace(val crumb: String) {
    ForYou("For you"), Explore("Explore"), Soon("Starting soon"), Beyond("Hidden channels"), Like("More like this"), Watchlist("On your watchlist"),
    Week("Week ahead"), Day("Week ahead"), Filter("Week ahead"), Missed("Catch-up"), Others("Other showings"), Later("Later tonight"), Details("Details"),
    Build("My channel"), Pin("My channel"), Line("My channel"), Swap("My channel"), Save("My channel"), Saved("My channel"), Change("Schedule change"),
    Prefs("Preferences"), Interests("Preferences"), Clear("Preferences"),
}

/** What had the keys, by name, and where it stood: when it goes, its neighbour has them. */
internal data class EpgFocus(val row: String? = null, val at: Int = 0, val word: String? = null, val foot: Boolean? = null)

/** fork:smart-guide - where the viewer is and what is being made. In memory only; kept for the session, so coming back from the player or the guide is coming back to the same line. */
internal class EpgDesk {
    private var scope: String? = null

    /** The pages are open, over the ways of Pick for me. */
    var open by mutableStateOf(false)
    var stack by mutableStateOf(listOf(EpgPlace.ForYou))
        private set
    val focus = mutableStateMapOf<EpgPlace, EpgFocus>()
    val place: EpgPlace get() = stack.last()

    /** The programme that Details, More like this and Other showings are about. */
    var about by mutableStateOf<Airing?>(null)
    var documentaries by mutableStateOf(true)
    var filter by mutableStateOf(EpgKindFilter.Everything)
    var day by mutableStateOf<LocalDate?>(null)
    /** The programme last in focus on each day: it speaks for that day then. */
    val dayPick = mutableStateMapOf<LocalDate, String>()

    var form by mutableStateOf<EpgForm?>(null)
    /** A line-up to look at. Nothing of it is kept until it is saved. */
    var line by mutableStateOf<EpgLine?>(null)
    var swapAt by mutableStateOf(0)
    var saved by mutableStateOf<List<Pair<Airing, EpgSaved>>>(emptyList())
    /** The change that the viewer left for later. */
    var put by mutableStateOf<String?>(null)
    /** Preferences as they are being changed. */
    var draft by mutableStateOf<EpgPrefs?>(null)

    /** Another playlist or profile: nothing of the last one stays. */
    fun enter(of: String) {
        if (scope == of) return
        clear()
        scope = of
    }

    fun clear() {
        scope = null
        stack = listOf(EpgPlace.ForYou)
        focus.clear()
        dayPick.clear()
        about = null
        form = null
        line = null
        saved = emptyList()
        put = null
        draft = null
        day = null
        filter = EpgKindFilter.Everything
        documentaries = true
    }

    fun go(to: EpgPlace, fresh: Boolean = true) {
        if (fresh) focus.remove(to)
        stack = stack.takeWhile { it != to } + to
    }

    /** One page back; false when there is none. */
    fun back(): Boolean {
        if (stack.size == 1) return false
        if (place == EpgPlace.Prefs) draft = null
        stack = stack.dropLast(1)
        return true
    }

    /** Out of the making of a line-up, to where it was begun. */
    fun leave(vararg of: EpgPlace) {
        stack = stack.filterNot { it in of }.ifEmpty { listOf(EpgPlace.ForYou) }
    }
}
