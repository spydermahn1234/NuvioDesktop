package com.nuvio.app.features.music

import com.nuvio.app.core.ui.requestFocusLogged
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.focusProperties
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.music.library.MusicSearchHistory
import androidx.compose.runtime.collectAsState // fork:music
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.ViewModule
import kotlinx.coroutines.CancellationException
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.QueueMusic

/**
 * fork:navbar-search - the Music tab's search. The tab is the Library; the app bar's Search, on this tab, types into
 * [query], and while it holds something the tab shows the search's rows in the Library's place.
 */
internal object MusicTabState {
    private var typed by mutableStateOf("")

    /** What is in the app bar's box. Clearing it clears the search too. */
    var query: String
        get() = typed
        set(value) {
            typed = value
            if (value.isBlank()) submitted = ""
        }

    /**
     * fork:navbar-search - the search being shown: set by Enter (or a voice search, or a genre chip), like the films and
     * shows search, which also waits for Enter. Typing alone only changes [query] and its predictions.
     */
    var submitted by mutableStateOf("")

    /** Searches [text] now and clears the box for follow-up searches (history keeps what was run). */
    fun search(text: String) {
        submitted = text.trim()
        typed = ""
    }

    /**
     * The tab draws no search box: the app bar's Search searches the open tab (Music here), so the page always starts
     * right under the bar. Kept as a flag for the screens that trim their top by it.
     */
    val barHosted: Boolean = true

    /** The page under the box (the Library's view, the start screen or the results): Escape and Enter go there. */
    val bodyFocus = FocusRequester()

    /** The row of icons under the box (the Library's views, or Search's kinds): Down from the box and its buttons. */
    val pillsFocus = FocusRequester()

    /** Down from the bar: onto that row. */
    fun focusPills(): Boolean = pillsFocus.requestFocusLogged()

    /** Crates' first stop on its left panel (the open shelf, or All shelves): Down from the view pills. */
    val cratesEntry = FocusRequester()

    /** Enter was pressed before the results came in: they take focus when they arrive. */
    var focusResultsWhenReady by mutableStateOf(false)
}

/** fork:music-navbar - the recent searches the bar-hosted box offers, highlighted row [picked] (-1 for none). */
class MusicBarSuggestions(
    val items: List<String>,
    val picked: Int,
    val onPick: (String) -> Unit,
    /** The panel's "Clear history"; the YouTube box hands its own. */
    val onClear: () -> Unit = { com.nuvio.app.features.music.library.MusicSearchHistory.clear() },
)

/**
 * fork:music-navbar - what the app's top bar needs from the Music search box it hosts: the recent searches to hang
 * under the bar (drawn by the bar, like its own search history), and the search shortcut, which focuses this box.
 */
object MusicTopBarSearch {
    var suggestions by mutableStateOf<MusicBarSuggestions?>(null)
        internal set

    internal var focusRequests by mutableIntStateOf(0)
        private set

    /** The search key on the Music tab: into the Music box rather than the video search. */
    fun requestFocus() {
        focusRequests++
    }

    /**
     * fork:voice-control - a search asked for by voice: into the box, on the Search section, with the
     * keyboard sent to the results when they arrive (as Enter does). The tab searches when the text changes.
     */
    fun searchFor(query: String) {
        if (query.isBlank()) return
        MusicTabState.search(query)
        MusicTabState.focusResultsWhenReady = true
    }
}
