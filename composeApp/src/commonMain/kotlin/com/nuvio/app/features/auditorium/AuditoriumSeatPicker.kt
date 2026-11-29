package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium (pick your seat), not in UmbraProjects. See CLAUDE.md.

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.input.key.Key
import com.nuvio.app.features.remote.RemoteSeatPick
import com.nuvio.app.features.remote.RemoteSeats
import com.nuvio.app.features.remote.RemoteSeatsScreen
import kotlin.math.roundToInt

/** fork:auditorium seat - where the hall is seen from this frame, and the seat the crowd and the rows are cut at. */
internal class SeatPose(val view: SeatView?, val seat: SeatChoice?)

/**
 * fork:auditorium seat - the view from [target], gliding over [SeatRules.TRANSITION_MS] when it changes. The rows and
 * the people switch to the new seat half way. Null all along is exactly the view from behind (a null view).
 */
@Composable
internal fun rememberSeatPose(target: SeatChoice?, viewOf: (SeatChoice) -> SeatView): SeatPose {
    val holder = remember { SeatGlide(target) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(target) {
        if (target == holder.to) return@LaunchedEffect
        holder.fromView = holder.current(progress.value, viewOf) ?: SeatView.Behind
        holder.from = if (progress.value < 0.5f) holder.from else holder.to
        holder.to = target
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMillis = SeatRules.TRANSITION_MS, easing = FastOutSlowInEasing))
    }
    val p = progress.value
    return SeatPose(view = holder.current(p, viewOf), seat = if (p < 0.5f) holder.from else holder.to)
}

private class SeatGlide(initial: SeatChoice?) {
    var from: SeatChoice? = initial
    var to: SeatChoice? = initial
    var fromView: SeatView = SeatView.Behind

    fun current(p: Float, viewOf: (SeatChoice) -> SeatView): SeatView? {
        val end = to?.let(viewOf)
        if (p >= 1f) return end
        return SeatRules.lerp(fromView, end ?: SeatView.Behind, p)
    }
}

/** fork:auditorium seat - an arrow key as a seat move (Up is towards the screen), or null. */
internal fun seatMoveFor(key: Key): SeatMove? = when (key) {
    Key.DirectionLeft -> SeatMove.Left
    Key.DirectionRight -> SeatMove.Right
    Key.DirectionUp -> SeatMove.Up
    Key.DirectionDown -> SeatMove.Down
    else -> null
}

/**
 * fork:auditorium seat - one hall's seat choice: the hall's seats ([layout]), the planned crowd once it is sized
 * ([planned]), and where you sit ([seat], starting at the usual seat). Every change is kept as the usual seat.
 */
internal class HallSeats(val layout: CrowdLayout, val title: String, usual: SeatChoice?) {
    var seat: SeatChoice? by mutableStateOf(SeatRules.clampSeat(usual, layout))
        private set
    private var plan: CrowdPlan by mutableStateOf(CrowdPlan.Empty)

    /** The crowd as the hall plans it (same layout, size, seed and theme), so the phone knows who sits where. */
    fun planned(plan: CrowdPlan) {
        this.plan = plan
    }

    fun taken(): Set<Pair<Int, Int>> = SeatRules.taken(plan, seat)

    fun move(move: SeatMove) = set(SeatRules.move(seat, move, layout, taken()))

    fun pick(pick: RemoteSeatPick) {
        if (pick.behind) {
            set(null)
            return
        }
        val row = layout.rows.getOrNull(pick.row) ?: return
        if (pick.col !in row.cols || (pick.row to pick.col) in taken()) return
        set(SeatChoice(pick.row, pick.col.toFloat()))
    }

    private fun set(next: SeatChoice?) {
        if (next == seat) return
        seat = next
        AuditoriumSettingsRepository.setUsualSeat(next)
    }

    fun remoteScreen(): RemoteSeatsScreen {
        val here = seat
        return RemoteSeatsScreen(
            title = title,
            rows = SeatRules.rowsPattern(layout, taken()),
            row = here?.row,
            col = here?.col?.roundToInt(),
        )
    }
}

/**
 * fork:auditorium seat - the seating plan on the phone while [open] (the doors and the opening), cleared after. A
 * tap moves you only while it is still open.
 */
@Composable
internal fun PublishHallSeats(launchKey: String, seats: HallSeats, open: () -> Boolean) {
    LaunchedEffect(launchKey) {
        val owner = Any()
        try {
            snapshotFlow { if (open()) seats.remoteScreen() else null }.collect { screen ->
                if (screen == null) {
                    RemoteSeats.clear(owner)
                } else {
                    RemoteSeats.publish(owner, screen) { pick -> if (open()) seats.pick(pick) }
                }
            }
        } finally {
            RemoteSeats.clear(owner)
        }
    }
}
