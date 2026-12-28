// FORK (Spyder): fork:curator, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.curator

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** A page of The Curator. */
internal sealed interface CuratorPlace {
    val key: String
    /** The issue it is a page of. */
    val issue: String? get() = null

    data class Cover(override val issue: String) : CuratorPlace { override val key get() = "cover:$issue" }
    data class Intro(override val issue: String) : CuratorPlace { override val key get() = "intro:$issue" }
    data class Contents(override val issue: String) : CuratorPlace { override val key get() = "contents:$issue" }
    data class Pick(override val issue: String, val pick: String) : CuratorPlace { override val key get() = "pick:$issue|$pick" }
    /** The link in focus is the row of the place. [pick]: where it was opened from. */
    data class Links(override val issue: String, val pick: String) : CuratorPlace { override val key get() = "links:$issue|$pick" }
    data class Find(override val issue: String, val pick: String) : CuratorPlace { override val key get() = "find:$issue|$pick" }
    /** Music's own page of an album. */
    data class Album(override val issue: String, val pick: String) : CuratorPlace { override val key get() = "album:$issue|$pick" }
    data object Newsstand : CuratorPlace { override val key get() = "newsstand" }
    data object Saved : CuratorPlace { override val key get() = "saved" }
    data object Form : CuratorPlace { override val key get() = "form" }
    data object Subject : CuratorPlace { override val key get() = "subject" }
}

/** What a word at the foot does. */
internal enum class CuratorDo {
    Open, Others, Saved, Browse, First, Read, Play, Premiere, Find, SaveIssue, SavePick, Next, All, Links, OpenLink, NextLink,
    Commission, Continue, Remove, Undo, OtherSaved, Issues, Create, CreateAnother, EditSubject, Keep, Settings, Cancel, UseTitle, NoTitle,
}

/** Where the reader is. Each page keeps its row and its word, so that Back finds them as they were. */
internal class CuratorNav {
    val stack = mutableStateListOf<CuratorPlace>()
    val place: CuratorPlace? get() = stack.lastOrNull()
    private val rows = mutableStateMapOf<String, Int>()
    private val words = mutableStateMapOf<String, Pair<CuratorDo, Int>>()

    /** Newsstand: the line at the foot has the keys, not the covers. */
    var footed by mutableStateOf(false)
    /** Saved: single picks, not whole issues. */
    var savedPicks by mutableStateOf(false)
    /** The confirmation this form waits for; null once the form was left. */
    var ticket by mutableStateOf<String?>(null)
    var typed by mutableStateOf("")
    var letter by mutableIntStateOf(0)
    /** The last thing done to the subject was typing on a keyboard. */
    var byKeys by mutableStateOf(false)
    /** The suggestion in focus; -1: the letters have the keys. */
    var suggested by mutableIntStateOf(-1)
    /** Puts back what was just removed. */
    var undo by mutableStateOf<((CuratorShelf) -> CuratorShelf)?>(null)

    fun row(of: CuratorPlace): Int = rows[of.key] ?: 0
    fun setRow(of: CuratorPlace, row: Int) { rows[of.key] = row }

    /** The word in focus among [all]: the one it was, or what stands in its place now. */
    fun word(of: CuratorPlace, all: List<CuratorDo>): Int {
        val (word, at) = words[of.key] ?: return 0
        return all.indexOf(word).takeIf { it >= 0 } ?: at.coerceIn(0, (all.size - 1).coerceAtLeast(0))
    }
    fun setWord(of: CuratorPlace, all: List<CuratorDo>, to: Int) { all.getOrNull(to)?.let { words[of.key] = it to to } }

    /** A page that is open already is gone back to. Only a cover opened from the Newsstand is new, so that Back leads there. */
    fun go(to: CuratorPlace) {
        val there = if (to is CuratorPlace.Cover && place == CuratorPlace.Newsstand) -1 else stack.indexOf(to)
        if (there >= 0) {
            while (stack.size > there + 1) forget(stack.removeAt(stack.lastIndex))
            return
        }
        fresh(to)
        stack += to
    }

    /** [to] in the place of the page that is open. */
    fun swap(to: CuratorPlace) {
        if (stack.isEmpty()) return go(to)
        val left = stack.removeAt(stack.lastIndex)
        // Up and Down on a pick keep the word in focus.
        if (left is CuratorPlace.Pick && to is CuratorPlace.Pick) words[left.key]?.let { words[to.key] = it }
        forget(left)
        if (to in stack) go(to) else {
            if (to !is CuratorPlace.Pick) fresh(to)
            stack += to
        }
    }

    /** False: there is nothing to go back to. */
    fun back(): Boolean {
        if (stack.size <= 1) return false
        forget(stack.removeAt(stack.lastIndex))
        return true
    }

    private fun forget(left: CuratorPlace) {
        if (left == CuratorPlace.Form) ticket = null
        if (left == CuratorPlace.Saved) undo = null
    }

    private fun fresh(to: CuratorPlace) {
        words.remove(to.key)
        if (to !is CuratorPlace.Contents && to != CuratorPlace.Newsstand) rows.remove(to.key)
        if (to == CuratorPlace.Newsstand) footed = false
    }

    fun clear() {
        stack.clear()
        rows.clear()
        words.clear()
        ticket = null
        undo = null
        typed = ""
        savedPicks = false
        footed = false
    }
}

/** What the words at the foot of a page are; the pure part of the pages, tested in CuratorNavTest. */
internal object CuratorPages {
    /** What a pick can do, as things are now. */
    data class Works(val matched: Boolean, val playable: Boolean, val premiere: Boolean)

    fun cover(): List<CuratorDo> = listOf(CuratorDo.Open, CuratorDo.Others, CuratorDo.Saved)
    fun intro(): List<CuratorDo> = listOf(CuratorDo.Browse, CuratorDo.First)

    /** A work that was not found can still be read. */
    fun contents(of: Works): List<CuratorDo> = listOfNotNull(CuratorDo.Read, start(of), CuratorDo.SaveIssue)

    fun pick(of: Works, last: Boolean, linked: Boolean): List<CuratorDo> = listOfNotNull(
        start(of), CuratorDo.Premiere.takeIf { of.matched && of.playable && of.premiere }, CuratorDo.SavePick, if (last) CuratorDo.All else CuratorDo.Next, CuratorDo.Links.takeIf { linked },
    )

    private fun start(of: Works): CuratorDo? = if (!of.playable) null else if (of.matched) CuratorDo.Play else CuratorDo.Find

    fun links(count: Int): List<CuratorDo> = listOfNotNull(CuratorDo.OpenLink, CuratorDo.NextLink.takeIf { count > 1 }, CuratorDo.All)
    fun newsstand(): List<CuratorDo> = listOf(CuratorDo.Open, CuratorDo.SaveIssue, CuratorDo.Commission)

    fun saved(any: Boolean, undo: Boolean): List<CuratorDo> = listOfNotNull(
        CuratorDo.Undo.takeIf { undo }, CuratorDo.Continue.takeIf { any }, CuratorDo.Remove.takeIf { any }, CuratorDo.Issues.takeIf { !any }, CuratorDo.OtherSaved,
    )

    fun form(work: CuratorWork): List<CuratorDo> = when (work) {
        CuratorWork.Idle, is CuratorWork.Cancelled -> listOf(CuratorDo.Create, CuratorDo.EditSubject, CuratorDo.Cancel)
        is CuratorWork.Preparing -> listOf(CuratorDo.Issues, CuratorDo.Cancel)
        is CuratorWork.Done -> listOf(CuratorDo.Open, CuratorDo.Issues)
        is CuratorWork.Known -> listOf(CuratorDo.Open, CuratorDo.CreateAnother, CuratorDo.Cancel)
        is CuratorWork.Short -> listOf(CuratorDo.Keep, CuratorDo.Cancel)
        is CuratorWork.Failed -> when (work.why) {
            CuratorWhy.TooFew -> listOf(CuratorDo.EditSubject, CuratorDo.Create, CuratorDo.Cancel)
            CuratorWhy.AnotherService, CuratorWhy.SignIn, CuratorWhy.NotAllowed -> listOf(CuratorDo.Settings, CuratorDo.Create, CuratorDo.Cancel)
            else -> listOf(CuratorDo.Create, CuratorDo.EditSubject, CuratorDo.Cancel)
        }
    }

    fun find(any: Boolean): List<CuratorDo> = listOfNotNull(CuratorDo.UseTitle.takeIf { any }, CuratorDo.NoTitle)
}
