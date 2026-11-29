package com.nuvio.app.features.remote
// FORK (Spyder): Nick's Auditorium (pick your seat), not in UmbraProjects. See CLAUDE.md.

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/*
 * fork:auditorium seat - the Auditorium's seating plan as the phone shows it. While a hall's doors are open (and
 * during its opening) the TV publishes the rows, which seats the audience has taken and where you sit; a tap on the
 * phone comes back as a row and a column and moves you there.
 */

/**
 * The seating plan. [rows] go front (by the screen) to back; each is its first column and one letter per column up to
 * its last: `.` no seat there (an aisle), `o` free, `x` taken. [row]/[col] is your seat, null behind the last row.
 */
data class RemoteSeatsScreen(
    val title: String,
    val rows: List<Pair<Int, String>>,
    val row: Int?,
    val col: Int?,
)

/** A seat tapped on the phone; [Behind] (row -1) is back to the view behind the last row. */
data class RemoteSeatPick(val row: Int, val col: Int) {
    val behind: Boolean get() = row < 0

    companion object {
        val Behind = RemoteSeatPick(-1, 0)

        /** `<row> <col>` or `back` (the words after PICK_SEAT). */
        fun parse(words: List<String>): RemoteSeatPick? {
            val first = words.getOrNull(0) ?: return null
            if (first.equals("back", ignoreCase = true)) return Behind
            val row = first.toIntOrNull()?.takeIf { it in 0..99 } ?: return null
            val col = words.getOrNull(1)?.toIntOrNull()?.takeIf { it in -999..999 } ?: return null
            return RemoteSeatPick(row, col)
        }
    }
}

object RemoteSeats {
    private val _current = MutableStateFlow<RemoteSeatsScreen?>(null)

    /** The seating plan while a seat can be chosen; null otherwise. */
    val current: StateFlow<RemoteSeatsScreen?> = _current.asStateFlow()

    private var owner: Any? = null
    private var handler: ((RemoteSeatPick) -> Unit)? = null

    fun publish(owner: Any, screen: RemoteSeatsScreen, onPick: (RemoteSeatPick) -> Unit) {
        this.owner = owner
        handler = onPick
        _current.value = screen
    }

    fun clear(owner: Any) {
        if (this.owner !== owner) return
        this.owner = null
        handler = null
        _current.value = null
    }

    /** Runs a phone's tap; call on the UI thread. False when no seating plan is up. */
    fun pick(pick: RemoteSeatPick): Boolean {
        val run = handler ?: return false
        run(pick)
        return true
    }
}
