// FORK (Spyder): fork:morning-after, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday.morning

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Where the magazine was opened from, and so where Back leads in the end. */
internal enum class MorningFrom { Home, Matchday }

internal enum class MorningKind { Issue, Contents, Chapter, Archive, More }

/** One page of the magazine. [issue] null: the archive by itself, or no issue at all. */
internal data class MorningSpot(val kind: MorningKind, val issue: String? = null, val chapter: MorningChapter? = null) {
    val id: String get() = "${kind.name}|${issue.orEmpty()}|${chapter?.id.orEmpty()}"
}

/**
 * fork:morning-after - where the reader is, in memory only. It says which page is wanted and never whether it may be shown: whatever is wanted of an issue
 * that is not open is drawn as its locked page (MorningScreen), so no way here leads past the guard, Back included.
 */
internal class MorningDesk {
    var from by mutableStateOf<MorningFrom?>(null)
        private set
    var stack by mutableStateOf(emptyList<MorningSpot>())
        private set
    val spot: MorningSpot? get() = stack.lastOrNull()
    /** The line or the word in focus on each page, by name. */
    val focus = mutableStateMapOf<String, String>()
    /** What the archive is narrowed to: a season and a competition, by name; null: all of it. */
    var filter by mutableStateOf<String?>(null)

    fun open(from: MorningFrom, issue: String?) {
        focus.clear()
        filter = null
        this.from = from
        stack = listOf(MorningSpot(MorningKind.Issue, issue))
    }

    fun push(to: MorningSpot) { if (spot != to) stack = stack.takeWhile { it != to } + to }

    /** Turning a page: Back does not go through every page that was turned. */
    fun turn(to: MorningSpot) { stack = stack.dropLast(1).let { under -> if (under.lastOrNull() == to) under else under + to } }

    /** False: there is nothing under it. */
    fun back(): Boolean {
        if (stack.size <= 1) return false
        stack = stack.dropLast(1)
        return true
    }

    /** The result was hidden: nothing of the issue stays under the page. */
    fun lock(issue: String) {
        stack = stack.filter { it.issue != issue } + MorningSpot(MorningKind.Issue, issue)
        focus.keys.filter { issue in it }.forEach(focus::remove)
    }

    fun close() {
        from = null
        stack = emptyList()
        focus.clear()
        filter = null
    }
}
