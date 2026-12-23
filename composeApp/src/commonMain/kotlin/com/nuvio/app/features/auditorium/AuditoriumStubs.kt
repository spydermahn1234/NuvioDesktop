package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium ticket stubs (a keepsake of every film watched in the hall), not in UmbraProjects.
// See CLAUDE.md.

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

/**
 * fork:auditorium stubs - one film night in the hall: the ticket stub it left. Recorded when the hall opens for a film
 * ([TicketStubsRepository.record]), sized when the crowd is chosen, marked [finished] when the film plays to its end.
 */
@Serializable
data class TicketStub(
    /** Sequential, never reused (the box's own counter), shown as 000127. */
    val number: Int,
    val filmId: String,
    val title: String,
    val year: Int? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    /** When the hall opened, epoch ms. */
    val atMs: Long,
    /** The PC's offset from UTC then, in minutes, so the stamp shows the local time it was. */
    val zoneMinutes: Int = 0,
    /** Read by no one since there is one hall; kept so that the tickets of the old halls still load. */
    val theme: AuditoriumTheme = AuditoriumRules.HALL,
    /** How full the hall was; null without a crowd (the setting off, or the drive-in). */
    val size: CrowdSize? = null,
    /** Where you sat ([SeatChoice]); null = the default view, and the stub names no seat. */
    val seatRow: Int? = null,
    val seatCol: Float? = null,
    /** The film played to its natural end (the closing ran, or would have). */
    val finished: Boolean = false,
)

/** The box: the stubs, newest first, and the next ticket number. Stored as one JSON payload. */
@Serializable
data class TicketStubBox(
    val next: Int = 1,
    val stubs: List<TicketStub> = emptyList(),
)

/** A date, as the stub prints it. */
data class StubDate(val year: Int, val month: Int, val day: Int, val weekday: Int, val hour: Int, val minute: Int)

/** fork:auditorium stubs - the pure rules: numbering, the box, and what a stub says. */
object TicketStubRules {
    /** The most stubs the box keeps; the oldest go first. */
    const val CAP = 500

    fun numberText(number: Int): String = number.coerceAtLeast(0).toString().padStart(6, '0')

    fun sizeText(size: CrowdSize?): String? = when (size) {
        null -> null
        CrowdSize.Handful -> "A handful in"
        CrowdSize.Quiet -> "A quiet house"
        CrowdSize.Busy -> "A busy house"
        CrowdSize.Packed -> "Packed"
        CrowdSize.SoldOut -> "Sold out"
    }

    /** "Row F, Seat 12" from a [SeatChoice] (row 0 is the front row, A; column 0 is about the row's middle). */
    fun seatText(row: Int?, col: Float?): String? {
        if (row == null || col == null) return null
        val letter = 'A' + row.coerceIn(0, 25)
        val seat = (col.roundToInt() + 12).coerceAtLeast(1)
        return "Row $letter, Seat $seat"
    }

    /** The ticket's one line: the day, the time, the seat, and "Sold out" when it was. */
    fun facts(stub: TicketStub): List<String> {
        val d = date(stub.atMs, stub.zoneMinutes)
        return listOfNotNull(
            "${d.day} ${LONG_MONTHS[d.month - 1]} ${d.year}", timeText(stub),
            seatText(stub)?.substringBefore(","), seatText(stub)?.substringAfter(", "),
            sizeText(stub.size)?.takeIf { stub.size == CrowdSize.SoldOut && stub.seatRow == null },
        )
    }

    /** On the part that is torn off: your seat, or the ticket's own number from the back of the hall. */
    fun bigNumber(stub: TicketStub): String = seatText(stub)?.substringAfter("Seat ") ?: stub.number.toString()

    fun seatText(stub: TicketStub): String? = seatText(stub.seatRow, stub.seatCol)

    /** The local date-time of [atMs] at [zoneMinutes] from UTC (proleptic Gregorian, no library needed). */
    fun date(atMs: Long, zoneMinutes: Int): StubDate {
        val local = atMs + zoneMinutes * 60_000L
        val days = local.floorDiv(86_400_000L)
        val msOfDay = local.mod(86_400_000L)
        // Howard Hinnant's civil_from_days.
        val z = days + 719_468L
        val era = z.floorDiv(146_097L)
        val doe = z - era * 146_097L
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = (doy - (153 * mp + 2) / 5 + 1).toInt()
        val m = (if (mp < 10) mp + 3 else mp - 9).toInt()
        val y = (yoe + era * 400 + if (m <= 2) 1 else 0).toInt()
        // 1970-01-01 was a Thursday (index 3 with Monday = 0).
        val weekday = (days + 3L).mod(7L).toInt()
        val minutes = (msOfDay / 60_000L).toInt()
        return StubDate(y, m, d, weekday, minutes / 60, minutes % 60)
    }

    private val LONG_MONTHS = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December",
    )
    private val LONG_DAYS = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

    fun weekday(stub: TicketStub): String = LONG_DAYS[date(stub.atMs, stub.zoneMinutes).weekday]

    fun timeText(stub: TicketStub): String {
        val d = date(stub.atMs, stub.zoneMinutes)
        return "${d.hour.toString().padStart(2, '0')}:${d.minute.toString().padStart(2, '0')}"
    }

    /** A new stub with the box's next number; [add] puts it in. */
    fun newStub(
        box: TicketStubBox,
        filmId: String,
        title: String,
        year: Int?,
        posterUrl: String?,
        backdropUrl: String?,
        atMs: Long,
        zoneMinutes: Int,
    ): TicketStub = TicketStub(
        number = box.next.coerceAtLeast(1),
        filmId = filmId,
        title = title.ifBlank { "Feature Presentation" },
        year = year,
        posterUrl = posterUrl?.takeIf { it.isNotBlank() },
        backdropUrl = backdropUrl?.takeIf { it.isNotBlank() },
        atMs = atMs,
        zoneMinutes = zoneMinutes,
    )

    /** [stub] in the box, newest first, at most [CAP]; the counter moves past it. */
    fun add(box: TicketStubBox, stub: TicketStub): TicketStubBox = TicketStubBox(
        next = maxOf(box.next, stub.number + 1),
        stubs = (listOf(stub) + box.stubs.filter { it.number != stub.number }).take(CAP),
    )

    /** [edit] applied to the stub numbered [number]; the box unchanged when it is not there. */
    fun edit(box: TicketStubBox, number: Int, edit: (TicketStub) -> TicketStub): TicketStubBox {
        if (box.stubs.none { it.number == number }) return box
        return box.copy(stubs = box.stubs.map { if (it.number == number) edit(it) else it })
    }

    /** A box read back: newest first, capped, the counter past every stub it holds. */
    fun tidy(box: TicketStubBox): TicketStubBox {
        val stubs = box.stubs.distinctBy { it.number }.sortedByDescending { it.number }.take(CAP)
        val next = maxOf(box.next, (stubs.maxOfOrNull { it.number } ?: 0) + 1, 1)
        return TicketStubBox(next = next, stubs = stubs)
    }

    /** The box page's header: "47 films · 12 sold out · 30 to the end". */
    fun header(stubs: List<TicketStub>): String {
        if (stubs.isEmpty()) return "No tickets yet"
        val parts = mutableListOf(if (stubs.size == 1) "1 film" else "${stubs.size} films")
        val soldOut = stubs.count { it.size == CrowdSize.SoldOut }
        if (soldOut > 0) parts += "$soldOut sold out"
        val finished = stubs.count { it.finished }
        if (finished > 0) parts += "$finished to the end"
        return parts.joinToString(" · ")
    }
}

/**
 * fork:auditorium stubs - the box. Kept by AuditoriumDesktop (store `nuvio_auditorium_stubs`, key `box`).
 *
 * Which launch made which stub is only known for this run ([launches]): launch ids restart with the app, so a stored
 * stub never matches a later run's launch. One stub per launch, however often the gate re-enters for it.
 */
object TicketStubsRepository {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _state = MutableStateFlow(TicketStubBox())
    val state: StateFlow<TicketStubBox> = _state.asStateFlow()

    /** Set by the desktop side: where the box is kept. */
    internal var persist: ((String) -> Unit)? = null

    /** Set by the desktop side: the PC's offset from UTC at an instant, in minutes. */
    internal var zoneMinutesAt: (Long) -> Int = { 0 }

    /** This run's launches: launch key -> ticket number. */
    private val launches = mutableMapOf<String, Int>()

    internal fun load(payload: String?) {
        if (payload.isNullOrBlank()) return
        runCatching { json.decodeFromString(TicketStubBox.serializer(), payload) }
            .onSuccess { _state.value = TicketStubRules.tidy(it) }
    }

    /** Tests only: an empty box and no launches. */
    internal fun resetForTest() {
        launches.clear()
        _state.value = TicketStubBox()
    }

    private fun save() {
        persist?.invoke(json.encodeToString(TicketStubBox.serializer(), _state.value))
    }

    /** The stub [launchKey] made this run, if it made one (and it is still in the box). */
    fun stubFor(launchKey: String): TicketStub? {
        val number = launches[launchKey] ?: return null
        return _state.value.stubs.firstOrNull { it.number == number }
    }

    /** Records [launchKey]'s stub, or returns the one it already made. */
    fun record(
        launchKey: String,
        filmId: String,
        title: String,
        year: Int?,
        posterUrl: String?,
        backdropUrl: String?,
        atMs: Long,
    ): TicketStub {
        stubFor(launchKey)?.let { return it }
        val zone = runCatching { zoneMinutesAt(atMs) }.getOrDefault(0)
        var made: TicketStub? = null
        _state.update { box ->
            val stub = TicketStubRules.newStub(box, filmId, title, year, posterUrl, backdropUrl, atMs, zone)
            made = stub
            TicketStubRules.add(box, stub)
        }
        val stub = made ?: error("no stub made")
        launches[launchKey] = stub.number
        save()
        return stub
    }

    private fun change(launchKey: String, edit: (TicketStub) -> TicketStub): Boolean {
        val number = launches[launchKey] ?: return false
        val before = _state.value
        _state.update { TicketStubRules.edit(it, number, edit) }
        if (_state.value == before) return false
        save()
        return true
    }

    /** The crowd was chosen for [launchKey]'s hall. */
    fun setSize(launchKey: String, size: CrowdSize): Boolean = change(launchKey) { it.copy(size = size) }

    /** fork:auditorium seat - where you sat for [launchKey] (for the seat picker to call once chosen). */
    fun setSeat(launchKey: String, seat: SeatChoice?): Boolean =
        change(launchKey) { it.copy(seatRow = seat?.row, seatCol = seat?.col) }

    /** [launchKey]'s film played to its natural end. False when it made no stub this run (or was already marked). */
    fun markFinished(launchKey: String): Boolean = change(launchKey) { it.copy(finished = true) }
}

/**
 * fork:auditorium stubs - the ticket's moment after the film (fork:premiere): it is printed up out of a pink line, the
 * slash tears it, and the pink part falls away.
 */
object TicketStubMomentRules {
    /** The ticket, in units of the 1920 x 1080 page. */
    const val TICKET_WIDTH = 1240f
    const val TICKET_HEIGHT = 430f
    /** The share of the ticket's width that is kept (left of the slash); the rest is torn off. */
    const val BODY_SHARE = 0.72f

    const val RISE_FROM = 200L
    const val RISE_TO = 1_500L
    const val TEAR_FROM = 2_500L
    const val TEAR_TO = 3_000L
    const val FALL_FROM = 2_950L
    const val FALL_TO = 4_450L
    const val KEPT_FROM = 3_400L
    const val TOTAL_MS = 5_800L

    /** 0 below its line .. 1 all the way up. */
    fun rise(ms: Long): Float = out(AuditoriumRules.ramp(ms, RISE_FROM, RISE_TO))

    /** The slash's way through the ticket. */
    fun tear(ms: Long): Float = AuditoriumRules.easeInOut(AuditoriumRules.ramp(ms, TEAR_FROM, TEAR_TO))

    /** How far the torn part has fallen. */
    fun fall(ms: Long): Float = AuditoriumRules.ramp(ms, FALL_FROM, FALL_TO).let { it * it * (3f - 2f * it) }

    private fun out(p: Float): Float = 1f - (1f - p) * (1f - p) * (1f - p)
}
