package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd, not in UmbraProjects. See CLAUDE.md.

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * fork:auditorium crowd - the pure rules: how full the hall is, who sits where, and everyone's pose at a moment.
 *
 * Like [AuditoriumRules], every value is a pure function of the plan and the moment, so the crowd can be scrubbed,
 * skipped and tested frame by frame. Times inside are on the Normal-length timeline; the moment's elapsed time is
 * mapped back onto it first.
 *
 * Who is in when: about 35% of the plan (the seats furthest from the aisles first) is already sitting when the doors
 * open; about 25% walk in during the doors (arrivals over its first ~55%, every walk done by [DOORS_MS] - 600 ms);
 * the other ~40% are latecomers who creep in through the pre-show in groups of 1-3, spread over [PRESHOW_SPREAD_MS],
 * front-loaded (most in its first three minutes, a few stragglers to the end).
 *
 * People move at a human pace: about 0.45 rows a second down the aisle, 0.9 seats a second along a row (quicker when the
 * doors would close before they sit), a pause of
 * 0.6-1.4 s at the end of their row looking for the seat, 900 ms to sit down and settle, 800 ms to stand up.
 *
 * [murmur] and [activity] cannot see the plan (the sound only knows the crowd's size), so they follow the same
 * schedule in outline: arrivals through the doors, a quiet floor through the pre-show with small swells at an
 * outline of the latecomers' arrival times (the plan's own front-loading formula, for a group count guessed from the
 * size, so it does not line up with the actual groups exactly), leaving between the closing's house lights coming up
 * and its fade.
 */
object CrowdRules {
    /** The doors phase (house lights full, curtains closed, the hall fills), at Normal length. */
    const val DOORS_MS = 12_000L
    /** With a crowd, the closing holds with the lights up this much longer before the fade, so people can leave. */
    const val CLOSING_LINGER_MS = 7_000L
    /** Latecomers come in over this much of the pre-show (it runs about ten minutes of trailers and trivia). */
    const val PRESHOW_SPREAD_MS = 540_000L

    // ---- how full ----

    /** TMDB popularity at or above this is a hit right now: sold out. */
    private const val POP_SOLD_OUT = 80.0
    /** TMDB popularity at or above this: packed. */
    private const val POP_PACKED = 30.0
    /** A recent film (within a year) with this many votes is a big new release: sold out. */
    private const val VOTES_RECENT_SOLD_OUT = 1_500
    /** A recent film with this many votes is doing fine: busy (new films have few votes yet). */
    private const val VOTES_RECENT_BUSY = 300
    /** All-time famous: busy. */
    private const val VOTES_BUSY = 5_000
    /** Known: quiet. Fewer than this is a handful of people. */
    private const val VOTES_QUIET = 800

    /**
     * How full the hall is for this film. Null facts (TMDB unknown or slow) give [CrowdSize.Busy].
     *
     * In order: popularity 80+ or a recent film (released within a year of [nowYear]) with 1500+ votes is sold out;
     * popularity 30+ is packed; a recent film with 300+ votes, or any film with 5000+ votes, is busy; 800+ votes is
     * quiet; anything else is a handful. With no numbers at all it is busy; with a popularity but no vote count, a
     * popularity under 30 is quiet.
     */
    fun sizeFor(facts: CrowdFacts?, nowYear: Int): CrowdSize {
        if (facts == null) return CrowdSize.Busy
        val pop = facts.popularity?.takeIf { it.isFinite() }
        val votes = facts.voteCount
        val year = facts.releaseYear
        val recent = year != null && abs(nowYear - year) <= 1
        if (pop == null && votes == null) return CrowdSize.Busy
        if (pop != null && pop >= POP_SOLD_OUT) return CrowdSize.SoldOut
        if (recent && votes != null && votes >= VOTES_RECENT_SOLD_OUT) return CrowdSize.SoldOut
        if (pop != null && pop >= POP_PACKED) return CrowdSize.Packed
        if (votes == null) return CrowdSize.Quiet
        if (recent && votes >= VOTES_RECENT_BUSY) return CrowdSize.Busy
        if (votes >= VOTES_BUSY) return CrowdSize.Busy
        if (votes >= VOTES_QUIET) return CrowdSize.Quiet
        return CrowdSize.Handful
    }

    /** A stable seed for a film, so the same film always gets the same crowd. Never negative. */
    fun seedFor(metaId: String): Int {
        var h = 0
        for (c in metaId) h = 31 * h + c.code
        return h and 0x7fffffff
    }

    /** The doors phase's length at [length]. */
    fun doorsMs(length: AuditoriumLength): Long = (DOORS_MS * length.scale).toLong()

    // ---- the plan ----

    /** How fast people move, in rows or columns per second. */
    private const val ROWS_PER_SEC = 0.45f
    private const val COLS_PER_SEC = 0.9f
    /** Latecomers crouch in the dark, a little slower. */
    private const val LATE_ROWS_PER_SEC = 0.4f
    private const val LATE_COLS_PER_SEC = 0.8f
    /** On the way out, a touch quicker (the film is over and the lights are up). */
    private const val LEAVE_ROWS_PER_SEC = 0.55f
    private const val LEAVE_COLS_PER_SEC = 1.1f
    private const val FRONT_ENTRY_ROW = -0.8f
    private const val BACK_ENTRY_ROWS = 1.6f
    private const val BACK_EXIT_ROWS = 2.4f
    private const val FADE_IN_MS = 400f
    private const val SIT_MS = 900f
    private const val STAND_MS = 800f
    /** Stopped at the end of their row, looking for the seat. */
    private const val PAUSE_MIN_MS = 600f
    private const val PAUSE_MAX_MS = 1_400f
    /** Gait: steps a second (one bob a step). */
    private const val STEPS_PER_SEC = 1.4f
    /** The first doors arrival (0 means already seated when the doors open). */
    private const val DOORS_FIRST_MS = 300L
    /** Doors arrivals are spread over this share of the doors. */
    private const val DOORS_ARRIVE_SHARE = 0.55f
    /** Every doors walk is finished by this. */
    private const val DOORS_DONE_MS = DOORS_MS - 600L
    /** The first latecomers come in a few seconds into the pre-show. */
    private const val LATE_FIRST_MS = 4_000L
    /** Shares of the plan: already seated, and latecomers (the rest walk in during the doors). */
    private const val SEATED_SHARE = 0.35f
    private const val LATE_SHARE = 0.40f
    /** Crouched latecomers stand this high (a little per person). */
    private const val CROUCH_MIN = 0.65f
    private const val CROUCH_SPAN = 0.1f

    private data class Seat(val row: Int, val col: Int)

    private enum class Role { Seated, Doors, Late }

    private class Draft(
        val seat: Seat,
        val group: Int,
        var latecomer: Boolean,
        val tall: Boolean,
    ) {
        var role: Role = Role.Doors
        var shape: PatronShape = PatronShape.Short
        var fromFront: Boolean = false
        var aisleRight: Boolean = false
        var arriveMs: Long = 0L
        var partner: Int = -1
        var stays: Boolean = false
    }

    /** Who sits where and when they come in. [AuditoriumTheme.DriveIn] (no seats) gives [CrowdPlan.Empty]. */
    fun plan(
        layout: CrowdLayout,
        size: CrowdSize,
        seed: Int,
        theme: AuditoriumTheme,
        facts: CrowdFacts?,
        obstruct: Boolean,
    ): CrowdPlan {
        if (theme == AuditoriumTheme.DriveIn) return CrowdPlan.Empty
        val rows = layout.rows
        val seats = ArrayList<Seat>()
        rows.forEachIndexed { r, row -> row.cols.distinct().sorted().forEach { seats.add(Seat(r, it)) } }
        if (seats.isEmpty()) return CrowdPlan.Empty
        val rng = Random(seed)
        val palace = theme == AuditoriumTheme.Palace

        val rowCount = rows.size
        val maxAbsCol = IntArray(rowCount) { r -> max(1, rows[r].cols.maxOfOrNull { abs(it) } ?: 1) }
        val baseWeight = HashMap<Seat, Float>()
        for (s in seats) {
            val f = if (rowCount <= 1) 0.55f else s.row / (rowCount - 1f)
            val d = (f - 0.55f) / 0.6f
            val rowW = 0.45f + 0.55f * max(0f, 1f - d * d)
            val x = s.col / maxAbsCol[s.row].toFloat()
            val colW = 0.25f + exp(-x * x * 2.2f)
            baseWeight[s] = rowW * colW
        }

        val target = (seats.size * size.share).roundToInt().coerceIn(1, seats.size)
        val taken = HashSet<Seat>()
        val drafts = ArrayList<Draft>()
        var groupCount = 0
        val sparse = size.share < 0.7f

        fun weightOf(s: Seat): Float {
            var w = baseWeight[s] ?: 0.1f
            if (sparse && (Seat(s.row, s.col - 1) in taken || Seat(s.row, s.col + 1) in taken)) w *= 0.3f
            return w
        }

        fun pickFree(): Seat? {
            val free = seats.filter { it !in taken }
            if (free.isEmpty()) return null
            var total = 0f
            for (s in free) total += weightOf(s)
            if (!(total > 0f)) return free[rng.nextInt(free.size)]
            var r = rng.nextFloat() * total
            for (s in free) {
                r -= weightOf(s)
                if (r <= 0f) return s
            }
            return free.last()
        }

        // The tall one right in front of you: the last row with seats, the seat nearest its centre.
        if (obstruct) {
            val lastSeatRow = rows.indices.lastOrNull { rows[it].cols.isNotEmpty() }
            if (lastSeatRow != null) {
                val col = rows[lastSeatRow].cols.minWithOrNull(compareBy<Int>({ abs(it) }, { it }))
                if (col != null) {
                    val s = Seat(lastSeatRow, col)
                    taken.add(s)
                    drafts.add(Draft(s, groupCount++, latecomer = false, tall = true).also { it.role = Role.Seated })
                }
            }
        }

        // Everyone else comes in groups of 1-4 who sit together.
        val groups = ArrayList<List<Draft>>()
        while (drafts.size < target) {
            val anchor = pickFree() ?: break
            val roll = rng.nextFloat()
            val want = (if (roll < 0.3f) 1 else if (roll < 0.7f) 2 else if (roll < 0.88f) 3 else 4)
                .coerceAtMost(target - drafts.size)
            val run = freeRunAround(anchor, rows[anchor.row].cols, taken)
            val g = min(want, run.size).coerceAtLeast(1)
            val anchorIdx = run.indexOf(anchor.col).coerceAtLeast(0)
            val lo = (anchorIdx - rng.nextInt(0, g)).coerceIn(0, max(0, run.size - g))
            val members = ArrayList<Draft>()
            val gid = groupCount++
            for (k in lo until min(run.size, lo + g)) {
                val s = Seat(anchor.row, run[k])
                if (s in taken) continue
                taken.add(s)
                val d = Draft(s, gid, latecomer = false, tall = false)
                drafts.add(d)
                members.add(d)
            }
            if (members.isEmpty()) {
                taken.add(anchor)
                val d = Draft(anchor, gid, latecomer = false, tall = false)
                drafts.add(d)
                members.add(d)
            }
            groups.add(members)
        }

        // Who is in when. Already seated: the groups furthest from the aisles (centre-ish, any row), so the doors
        // walks are the shorter ones. Latecomers: groups of 1-3, at random. Everyone else walks in during the doors.
        run {
            val total = drafts.size
            val seatedTarget = (total * SEATED_SHARE).roundToInt()
            val minLate = when {
                groups.size < 2 -> 0
                size == CrowdSize.Handful -> 1
                else -> 2
            }
            val lateTarget = max(minLate, (total * LATE_SHARE).roundToInt())
            var seated = drafts.count { it.tall }
            fun depth(members: List<Draft>): Float {
                val row = rows[members[0].seat.row]
                val reach = max(1f, abs(aisleOf(row, false) - aisleOf(row, true)) / 2f)
                return members.maxOf { d ->
                    min(abs(d.seat.col - aisleOf(row, false)), abs(d.seat.col - aisleOf(row, true)))
                } / reach
            }
            val byDepth = groups.map { it to depth(it) + 0.35f * rng.nextFloat() }.sortedByDescending { it.second }
            val left = ArrayList<List<Draft>>()
            // Keep at least one group for the doors and one (two in a Quiet+ hall) for the pre-show.
            val keep = min(groups.size, minLate + 1)
            var seatedGroups = 0
            for ((members, _) in byDepth) {
                if (seated < seatedTarget && seated + members.size <= seatedTarget + 1 && seatedGroups < groups.size - keep) {
                    members.forEach { it.role = Role.Seated }
                    seated += members.size
                    seatedGroups++
                } else {
                    left.add(members)
                }
            }
            var late = 0
            val candidates = left.shuffled(rng).sortedBy { if (it.size <= 3) 0 else 1 }
            val lateGroups = ArrayList<List<Draft>>()
            for (members in candidates) {
                if (lateGroups.size >= candidates.size - 1 && candidates.size > 1) break // one walks in at the doors
                if (late >= lateTarget) break
                if (late + members.size > lateTarget + 1 && late >= minLate) continue
                lateGroups.add(members)
                late += members.size
            }
            for (members in lateGroups) members.forEach { it.role = Role.Late; it.latecomer = true }
        }

        // Looks.
        val sizes = HashMap<Draft, Float>()
        for (d in drafts) {
            d.shape = adultShape(rng, palace)
            // The one in front of you has the hair (or the hat) for it: the hall draws the head from its shape.
            if (d.tall) d.shape = if (palace) PatronShape.Hat else if (rng.nextBoolean()) PatronShape.Curly else PatronShape.Bun
            sizes[d] = if (d.tall) 1.1f + 0.1f * rng.nextFloat() else 0.85f + 0.35f * rng.nextFloat()
        }
        if (!palace) {
            for (members in groups) {
                if (members.size < 2) continue
                for (k in 1 until members.size) if (rng.nextFloat() < 0.3f) members[k].shape = PatronShape.Kid
            }
        }

        // Partners: neighbours within a group, in pairs from one end.
        for (members in groups) {
            val sorted = members.sortedBy { it.seat.col }
            var k = 0
            while (k + 1 < sorted.size) {
                sorted[k].partner = drafts.indexOf(sorted[k + 1])
                sorted[k + 1].partner = drafts.indexOf(sorted[k])
                k += 2
            }
        }

        // Aisles and doors.
        for (d in drafts) d.aisleRight = nearerRight(rows[d.seat.row], d.seat.col.toFloat())
        val allGroups = ArrayList<List<Draft>>()
        drafts.filter { it.tall }.forEach { allGroups.add(listOf(it)) }
        allGroups.addAll(groups)
        for (members in allGroups) {
            val meanCol = members.sumOf { it.seat.col }.toFloat() / members.size
            val right = nearerRight(rows[members[0].seat.row], meanCol)
            val front = when (members[0].role) {
                Role.Seated -> false
                Role.Doors -> rng.nextFloat() < 0.35f
                // Latecomers mostly slip in from behind you; a few by the side door by the screen.
                Role.Late -> rng.nextFloat() < 0.15f
            }
            for (d in members) {
                d.aisleRight = right
                d.fromFront = front
            }
        }

        // The ones already in their seats when the doors open.
        for (d in drafts) if (d.role == Role.Seated) d.arriveMs = 0L

        // When the doors groups come in: spread over the first ~55% of the doors, the longest walks first, the
        // deepest seat in a row first. Each walk is then pulled earlier if needed, so all are done by DOORS_DONE_MS.
        fun walkOf(d: Draft): Float = walkTimes(draftPatron(d, 0, 1f, PatronProp.None, 0f, 0f, null), layout, PAUSE_MAX_MS).totalMs
        val doorsGroups = groups.filter { it[0].role == Role.Doors }
            .map { it to it.maxOf { d -> walkOf(d) } + 3_000f * rng.nextFloat() }
            .sortedByDescending { it.second }
            .map { it.first }
        val span = DOORS_MS * DOORS_ARRIVE_SHARE - DOORS_FIRST_MS
        doorsGroups.forEachIndexed { i, members ->
            val start = DOORS_FIRST_MS + span * (i + 0.1f + rng.nextFloat() * 0.7f) / max(1, doorsGroups.size)
            val row = rows[members[0].seat.row]
            val inOrder = members.sortedByDescending { abs(it.seat.col - aisleOf(row, it.aisleRight)) }
            var at = start
            for (d in inOrder) {
                d.arriveMs = at.toLong()
                at += 400f + 600f * rng.nextFloat()
            }
        }
        for (d in drafts) {
            if (d.role != Role.Doors) continue
            val latest = DOORS_DONE_MS - walkOf(d).toLong() - 1L
            d.arriveMs = min(d.arriveMs, latest).coerceAtLeast(DOORS_FIRST_MS)
        }

        // Latecomers: through the pre-show, front-loaded ([lateCurve]: most in the first three minutes, a few
        // stragglers to the end), each group together, staggered 0.4-1 s, deepest seat first.
        val lateGroups = groups.filter { it[0].role == Role.Late }.shuffled(rng)
        lateGroups.forEachIndexed { k, members ->
            val u = (k + 0.2f + 0.6f * rng.nextFloat()) / lateGroups.size
            val gaps = LongArray(members.size) { if (it == 0) 0L else 400L + rng.nextInt(0, 601) }
            val lastStart = PRESHOW_SPREAD_MS - gaps.sum()
            var at = (LATE_FIRST_MS + (PRESHOW_SPREAD_MS - LATE_FIRST_MS) * lateCurve(u)).toLong().coerceIn(LATE_FIRST_MS, lastStart)
            val row = rows[members[0].seat.row]
            members.sortedByDescending { abs(it.seat.col - aisleOf(row, it.aisleRight)) }.forEachIndexed { m, d ->
                at += gaps[m]
                d.arriveMs = at
            }
        }

        // Who stays for the after-credits scene.
        if (facts?.afterCredits == true && drafts.isNotEmpty()) {
            val want = max(3 + rng.nextInt(0, 4), (drafts.size * 0.1f).roundToInt()).coerceAtMost(drafts.size)
            val order = drafts.indices.shuffled(rng)
            var count = 0
            for (i in order) {
                if (count >= want) break
                if (drafts[i].stays) continue
                drafts[i].stays = true
                count++
                val partner = drafts[i].partner
                if (partner >= 0 && count < want && !drafts[partner].stays) {
                    drafts[partner].stays = true
                    count++
                }
            }
        }

        // Ids in arrival order: the doors first, then the latecomers.
        val ordered = drafts.indices.sortedWith(compareBy<Int>({ if (drafts[it].latecomer) 1 else 0 }, { drafts[it].arriveMs }))
        val newId = IntArray(drafts.size)
        ordered.forEachIndexed { id, old -> newId[old] = id }
        val patrons = ordered.mapIndexed { id, old ->
            val d = drafts[old]
            val roll = rng.nextFloat()
            val prop = when {
                roll < 0.15f -> PatronProp.Popcorn
                roll < 0.30f -> PatronProp.Drink
                !palace && roll < 0.50f -> PatronProp.Phone
                else -> PatronProp.None
            }
            draftPatron(
                d, id, sizes[d] ?: 1f, prop, rng.nextFloat(), rng.nextFloat(),
                if (d.partner >= 0) newId[d.partner] else null,
            )
        }
        return CrowdPlan(size, patrons)
    }

    private fun draftPatron(
        d: Draft,
        id: Int,
        size: Float,
        prop: PatronProp,
        tone: Float,
        fidget: Float,
        partner: Int?,
    ): Patron = Patron(
        id = id,
        row = d.seat.row,
        col = d.seat.col,
        shape = d.shape,
        size = size,
        tone = tone,
        prop = prop,
        fromFront = d.fromFront,
        aisleRight = d.aisleRight,
        arriveMs = d.arriveMs,
        latecomer = d.latecomer,
        tall = d.tall,
        stays = d.stays,
        fidget = fidget,
        partner = partner,
    )

    /** The free seats next to each other (no aisle between) around [anchor] in its row, ascending. */
    private fun freeRunAround(anchor: Seat, cols: List<Int>, taken: Set<Seat>): List<Int> {
        val sorted = cols.distinct().sorted()
        val i = sorted.indexOf(anchor.col)
        if (i < 0) return listOf(anchor.col)
        var lo = i
        while (lo - 1 >= 0 && sorted[lo - 1] == sorted[lo] - 1 && Seat(anchor.row, sorted[lo - 1]) !in taken) lo--
        var hi = i
        while (hi + 1 < sorted.size && sorted[hi + 1] == sorted[hi] + 1 && Seat(anchor.row, sorted[hi + 1]) !in taken) hi++
        return sorted.subList(lo, hi + 1).toList()
    }

    private val palaceShapes: List<Pair<PatronShape, Float>> = listOf(
        PatronShape.Hat to 3f, PatronShape.Short to 2f, PatronShape.Bun to 2f, PatronShape.Long to 2f,
        PatronShape.Bald to 1.5f, PatronShape.Curly to 1.5f, PatronShape.Ponytail to 0.5f,
    )
    private val modernShapes: List<Pair<PatronShape, Float>> = listOf(
        PatronShape.Short to 3f, PatronShape.Long to 2.5f, PatronShape.Ponytail to 1.5f, PatronShape.Curly to 1.5f,
        PatronShape.Cap to 1.2f, PatronShape.Bun to 1f, PatronShape.Bald to 1f, PatronShape.Beanie to 1f,
        PatronShape.Hood to 1f,
    )

    private fun adultShape(rng: Random, palace: Boolean): PatronShape {
        val table = if (palace) palaceShapes else modernShapes
        var r = rng.nextFloat() * table.sumOf { it.second.toDouble() }.toFloat()
        for ((shape, w) in table) {
            r -= w
            if (r <= 0f) return shape
        }
        return table.last().first
    }

    // ---- geometry ----

    private fun aisleOf(row: CrowdRowLayout, right: Boolean): Float {
        val a = if (right) row.rightAisle else row.leftAisle
        return if (a.isFinite()) a else 0f
    }

    private fun nearerRight(row: CrowdRowLayout, col: Float): Boolean =
        abs(col - aisleOf(row, true)) < abs(col - aisleOf(row, false))

    /** The aisle's column at a fractional [row], between the two rows' aisles (the nearest row's outside the hall). */
    private fun aisleColAt(layout: CrowdLayout, row: Float, right: Boolean): Float {
        val rows = layout.rows
        if (rows.isEmpty()) return 0f
        val r = (if (row.isFinite()) row else 0f).coerceIn(0f, (rows.size - 1).toFloat())
        val i0 = floor(r).toInt().coerceIn(0, rows.size - 1)
        val i1 = min(i0 + 1, rows.size - 1)
        val f = r - i0
        return lerp(aisleOf(rows[i0], right), aisleOf(rows[i1], right), f)
    }

    private fun lastRowOf(layout: CrowdLayout): Int = (layout.rows.size - 1).coerceAtLeast(0)

    private fun rowLayout(layout: CrowdLayout, row: Int): CrowdRowLayout? = layout.rows.getOrNull(row)

    // ---- the walk in ----

    private class WalkTimes(
        val startRow: Float,
        val aisleMs: Float,
        val pauseMs: Float,
        val stepMs: Float,
        val seatAisleCol: Float,
    ) {
        val totalMs: Float get() = aisleMs + pauseMs + stepMs + SIT_MS
    }

    /** 0..1 of the way through the latecomers' spread for a group at [u] 0..1 of them: front-loaded (u^2.5). */
    private fun lateCurve(u: Float): Float = clamp01(u).pow(2.5f)

    /** Their pause at the end of the row, 0.6..1.4 s. */
    private fun pauseOf(p: Patron): Float = PAUSE_MIN_MS + (PAUSE_MAX_MS - PAUSE_MIN_MS) * hash01(p.id, 71)

    /** [pauseMs]: the plan passes the longest pause (it does not know the final ids yet), so its timings are safe. */
    private fun walkTimes(p: Patron, layout: CrowdLayout, pauseMs: Float = pauseOf(p)): WalkTimes {
        val lastRow = lastRowOf(layout)
        val startRow = if (p.fromFront) FRONT_ENTRY_ROW else lastRow + BACK_ENTRY_ROWS
        val rowSpeed = if (p.latecomer) LATE_ROWS_PER_SEC else ROWS_PER_SEC
        val colSpeed = if (p.latecomer) LATE_COLS_PER_SEC else COLS_PER_SEC
        val seatAisle = aisleColAt(layout, p.row.toFloat(), p.aisleRight)
        var aisleMs = abs(startRow - p.row) / rowSpeed * 1000f
        var stepMs = abs(p.col - seatAisle) / colSpeed * 1000f
        if (!p.latecomer) {
            // A huge hall: hurry, so the doors walk still finishes in time (always against the longest pause).
            val room = DOORS_DONE_MS - DOORS_FIRST_MS - SIT_MS - PAUSE_MAX_MS - 1f
            val need = aisleMs + stepMs
            if (need > room && need > 0f) {
                val k = room / need
                aisleMs *= k
                stepMs *= k
            }
        }
        return WalkTimes(startRow, aisleMs, pauseMs, stepMs, seatAisle)
    }

    /** Working pose for one person before the neighbours and idle motion are added. */
    private class Work(
        var row: Float,
        var col: Float,
        var rise: Float = 0f,
        var turn: Float = 0f,
        var lean: Float = 0f,
        var bob: Float = 0f,
        var torch: Float = 0f,
        var visible: Float = 1f,
        var seated: Boolean = true,
        /** The row they are side-stepping along, or -1. */
        var stepRow: Int = -1,
        var stepAisle: Float = 0f,
        var stepSeat: Float = 0f,
    )

    private fun seated(p: Patron): Work = Work(p.row.toFloat(), p.col.toFloat())

    private fun hidden(p: Patron): Work = Work(p.row.toFloat(), p.col.toFloat(), visible = 0f, seated = false)

    /** A small bob per step, [STEPS_PER_SEC] steps a second. */
    private fun gait(ms: Float): Float = 0.03f * abs(sin(PI.toFloat() * STEPS_PER_SEC * ms / 1000f))

    /** How high a crouching latecomer walks, 0.65..0.75. */
    private fun crouchOf(p: Patron): Float = CROUCH_MIN + CROUCH_SPAN * hash01(p.id, 61)

    /**
     * The walk in, [sinceArrive] ms after they came into view: down the aisle, a pause at the end of the row (looking
     * along it for the seat, then turning in), side-stepping along the row, then sitting down with a settle.
     * [crouch]: walk crouched (a latecomer in the dark); [torch]: with a phone torch pointed at the floor.
     */
    private fun walkIn(p: Patron, layout: CrowdLayout, sinceArrive: Float, crouch: Boolean, torch: Boolean = false): Work {
        if (!(sinceArrive >= 0f)) return hidden(p)
        val w = walkTimes(p, layout)
        val up = if (crouch) crouchOf(p) else 1f
        val visible = if (p.fromFront) clamp01(sinceArrive / FADE_IN_MS) else 1f
        val t = sinceArrive
        val light = if (torch) 1f else 0f
        val dir = if (p.col >= w.seatAisleCol) 1f else -1f
        if (t < w.aisleMs) {
            val u = t / max(1f, w.aisleMs)
            val row = lerp(w.startRow, p.row.toFloat(), u)
            return Work(
                row = row, col = aisleColAt(layout, row, p.aisleRight), rise = up, bob = gait(t),
                torch = light, visible = visible, seated = false,
            )
        }
        val t1 = t - w.aisleMs
        if (t1 < w.pauseMs) {
            // Stopped in the aisle: look along the row for the seat, back, then turn in.
            val u = t1 / max(1f, w.pauseMs)
            val look = dir * 0.75f * hold(clamp01(u / 0.6f))
            val turnIn = dir * 0.9f * smoothstep(0.75f, 1f, u)
            return Work(
                row = p.row.toFloat(), col = w.seatAisleCol, rise = up, turn = if (u < 0.6f) look else turnIn,
                torch = light, visible = visible, seated = false,
            )
        }
        val t2 = t1 - w.pauseMs
        if (t2 < w.stepMs) {
            val u = t2 / max(1f, w.stepMs)
            return Work(
                row = p.row.toFloat(), col = lerp(w.seatAisleCol, p.col.toFloat(), u), rise = up, turn = 0.9f * dir,
                bob = gait(t2), torch = light, visible = visible, seated = false,
                stepRow = p.row, stepAisle = w.seatAisleCol, stepSeat = p.col.toFloat(),
            )
        }
        val t3 = t2 - w.stepMs
        if (t3 < SIT_MS) {
            // Down over the first 80%, then a small settle into the seat; the turn eases back to the screen.
            val u = t3 / SIT_MS
            val down = smoothstep(0f, 0.8f, u)
            val settle = if (u > 0.7f) -0.02f * sin(PI.toFloat() * (u - 0.7f) / 0.3f) else 0f
            return Work(
                row = p.row.toFloat(), col = p.col.toFloat(), rise = up * (1f - down), turn = 0.9f * dir * (1f - down),
                bob = settle, torch = light * (1f - smoothstep(0f, 0.6f, u)), visible = visible, seated = false,
            )
        }
        return seated(p)
    }

    // ---- the walk out ----

    private class Leave(
        val stand: Float,
        val side: Float,
        val stepMs: Float,
        val aisleMs: Float,
        val front: Boolean,
        val right: Boolean,
        val aisleCol: Float,
        val exitRow: Float,
    )

    /**
     * Everyone's way out in the closing (stayers have none), keyed by index in the plan. They stand once the lights
     * start coming up; along a row they queue behind whoever is nearer the aisle (0.3 s apart). Front rows mostly
     * leave by the side door by the screen, and anyone whose door would not get them out by the linger's end takes the
     * other one. A walk that would still not be out in time is quickened just enough (at most 2x).
     */
    private fun closingSchedule(plan: CrowdPlan, layout: CrowdLayout): Map<Int, Leave> {
        val lastRow = lastRowOf(layout)
        val deadline = (AuditoriumRules.CLOSE_FADE_START + CLOSING_LINGER_MS - 200L).toFloat()
        val lightsStart = AuditoriumRules.CLOSE_LIGHTS_START.toFloat()
        class Pending(val index: Int, val own: Float, val right: Boolean, val aisle: Float, val dist: Float)
        val queues = HashMap<Pair<Int, Boolean>, MutableList<Pending>>()
        plan.patrons.forEachIndexed { i, p ->
            if (p.stays) return@forEachIndexed
            val row = rowLayout(layout, p.row)
            val right = if (row != null) nearerRight(row, p.col.toFloat()) else p.aisleRight
            val aisle = aisleColAt(layout, p.row.toFloat(), right)
            val dist = abs(p.col - aisle)
            // The aisle end of the row gets going at once; further in they stand early and wait their turn.
            val own = lightsStart + hash01(p.id, 7) * 700f
            queues.getOrPut(p.row to right) { ArrayList() }.add(Pending(i, own, right, aisle, dist))
        }
        val out = HashMap<Int, Leave>()
        for (queue in queues.values) {
            queue.sortBy { it.dist }
            var prevSide = -1f
            for (q in queue) {
                val p = plan.patrons[q.index]
                var side = max(q.own + STAND_MS, if (prevSide < 0f) 0f else prevSide + 300f)
                prevSide = side
                val frontChance = 0.15f + 0.6f * (1f - p.row / max(1f, lastRow.toFloat()))
                var front = hash01(p.id, 11) < frontChance
                val stepAt = q.dist / LEAVE_COLS_PER_SEC * 1000f
                fun aisleTo(f: Boolean) = abs((if (f) FRONT_ENTRY_ROW else lastRow + BACK_EXIT_ROWS) - p.row) / LEAVE_ROWS_PER_SEC * 1000f
                // Their door would not get them out in time but the other one would: they take the other one.
                if (side + stepAt + aisleTo(front) > deadline && side + stepAt + aisleTo(!front) <= deadline) front = !front
                val exitRow = if (front) FRONT_ENTRY_ROW else lastRow + BACK_EXIT_ROWS
                var stepMs = stepAt
                var aisleMs = aisleTo(front)
                val need = stepMs + aisleMs
                if (side + need > deadline) {
                    if (deadline - side < need * 0.5f) side = max(lightsStart + STAND_MS, deadline - need * 0.5f)
                    val k = if (need > 0f) min(1f, (deadline - side) / need) else 1f
                    stepMs *= k
                    aisleMs *= k
                }
                val stand = min(q.own, side - STAND_MS)
                out[q.index] = Leave(stand, side, stepMs, aisleMs, front, q.right, q.aisle, exitRow)
            }
        }
        return out
    }

    private fun walkOut(p: Patron, layout: CrowdLayout, leave: Leave, t: Float): Work {
        if (t < leave.stand) return seated(p)
        val dir = if (leave.aisleCol >= p.col) 1f else -1f
        if (t < leave.stand + STAND_MS) {
            val u = (t - leave.stand) / STAND_MS
            return Work(p.row.toFloat(), p.col.toFloat(), rise = easeOut(u), bob = 0.035f * sin(PI.toFloat() * u), seated = false)
        }
        if (t < leave.side) return Work(p.row.toFloat(), p.col.toFloat(), rise = 1f, turn = 0.3f * dir, seated = false)
        val t2 = t - leave.side
        if (t2 < leave.stepMs) {
            val u = t2 / max(1f, leave.stepMs)
            return Work(
                row = p.row.toFloat(), col = lerp(p.col.toFloat(), leave.aisleCol, u), rise = 1f, turn = 0.9f * dir,
                bob = gait(t2), seated = false, stepRow = p.row, stepAisle = leave.aisleCol, stepSeat = p.col.toFloat(),
            )
        }
        val t3 = t2 - leave.stepMs
        if (t3 < leave.aisleMs) {
            val u = t3 / max(1f, leave.aisleMs)
            val row = lerp(p.row.toFloat(), leave.exitRow, u)
            val visible = if (leave.front) clamp01((leave.aisleMs - t3) / FADE_IN_MS) else 1f
            return Work(row, aisleColAt(layout, row, leave.right), rise = 1f, bob = gait(t2), visible = visible, seated = false)
        }
        return Work(leave.exitRow, aisleColAt(layout, leave.exitRow, leave.right), rise = 1f, visible = 0f, seated = false)
    }

    // ---- frames ----

    /** Everyone's pose at [moment]. */
    fun frame(plan: CrowdPlan, layout: CrowdLayout, moment: CrowdMoment, length: AuditoriumLength): CrowdFrame {
        val patrons = plan.patrons
        if (patrons.isEmpty()) return CrowdFrame(emptyList())
        val t = phaseMs(moment, length)
        val time = if (moment.timeSec.isFinite()) moment.timeSec else 0f
        val lights = clamp01(moment.houseLights)
        val phase = moment.phase
        val leaves = if (phase == CrowdPhase.Closing) closingSchedule(plan, layout) else emptyMap()

        val torches = if (phase == CrowdPhase.Preshow) torchGroups(patrons) else emptySet()

        val work = patrons.mapIndexed { i, p ->
            when (phase) {
                // arriveMs 0: already in their seat when the doors open.
                CrowdPhase.Doors -> when {
                    p.latecomer -> hidden(p)
                    p.arriveMs <= 0L -> seated(p)
                    else -> walkIn(p, layout, (t - p.arriveMs).toFloat(), crouch = false)
                }
                CrowdPhase.Opening -> if (p.latecomer) hidden(p) else seated(p)
                CrowdPhase.Preshow ->
                    if (p.latecomer) walkIn(p, layout, (t - p.arriveMs).toFloat(), crouch = true, torch = i in torches) else seated(p)
                // A latecomer is in their seat for the glide if they came in before the pre-show ended (one still
                // walking then is sat down too: it is dark and the camera is gliding).
                CrowdPhase.Glide -> if (!p.latecomer || moment.preshowPlayedMs.coerceAtLeast(0L) >= p.arriveMs) seated(p) else hidden(p)
                CrowdPhase.Closing -> {
                    val leave = leaves[i]
                    if (p.stays || leave == null) seated(p) else walkOut(p, layout, leave, t.toFloat())
                }
            }
        }

        // Seated neighbours half-stand and lean away while someone passes along their row.
        val walkers = work.indices.filter { work[it].stepRow >= 0 && work[it].visible > 0f }
        if (walkers.isNotEmpty()) {
            for (i in work.indices) {
                val me = work[i]
                if (!me.seated || me.visible <= 0f) continue
                val p = patrons[i]
                for (j in walkers) {
                    if (j == i) continue
                    val w = work[j]
                    if (w.stepRow != p.row) continue
                    val lo = min(w.stepAisle, w.stepSeat)
                    val hi = max(w.stepAisle, w.stepSeat)
                    val c = p.col.toFloat()
                    if (c <= lo || c >= hi) continue
                    val d = abs(w.col - c)
                    if (d >= 0.8f) continue
                    val s = 1f - smoothstep(0.25f, 0.8f, d)
                    me.rise = max(me.rise, 0.45f * s)
                    val away = if (c >= w.col) 1f else -1f
                    val lean = away * 0.3f * s
                    if (abs(lean) > abs(me.lean)) me.lean = lean
                }
            }
        }

        val indexOfId = HashMap<Int, Int>()
        patrons.forEachIndexed { i, p -> indexOfId[p.id] = i }
        val straggler = patrons.firstOrNull { it.prop == PatronProp.Phone && !it.latecomer }?.id
        val closingT = t.toFloat()

        val poses = patrons.mapIndexed { i, p ->
            val w = work[i]
            var turn = w.turn
            var lean = w.lean
            var bob = w.bob
            var phone = 0f
            if (w.seated && w.visible > 0f) {
                val watching = phase == CrowdPhase.Closing && p.stays && closingT >= AuditoriumRules.CLOSE_LIGHTS_START.toFloat()
                val bias = if (watching) {
                    val row = rowLayout(layout, p.row)
                    if (row != null && nearerRight(row, p.col.toFloat())) 1f else -1f
                } else 0f
                turn += idleTurn(p.id, p.fidget, time, lights, bias, if (watching) 0.35f else 0f)
                // Whispering to a partner while the lights are up.
                val partnerIndex = p.partner?.let { indexOfId[it] }
                if (partnerIndex != null && partnerIndex != i && work[partnerIndex].seated) {
                    val toward = if (patrons[partnerIndex].col >= p.col) 1f else -1f
                    val env = whisper(p.id, p.partner, time) * smoothstep(0.3f, 0.42f, lights)
                    val l = toward * 0.35f * env
                    if (abs(l) > abs(lean)) lean = l
                    turn += toward * 0.3f * env
                }
                if (p.prop == PatronProp.Popcorn) bob += popcorn(p.id, time)
                if (p.prop == PatronProp.Phone && phase != CrowdPhase.Preshow && phase != CrowdPhase.Glide) {
                    phone = phoneLevel(p.id, lights, p.id == straggler)
                }
            }
            val slouch = if (!p.tall) 0f else if (moment.videoOnScreen) 1f else when (phase) {
                CrowdPhase.Doors -> 0f
                // The crowd's opening always follows the doors, so it is shorter by the fade-in (openingSettledMs
                // with fromDoors): slouched by the time it settles.
                CrowdPhase.Opening -> smoothstep(
                    (AuditoriumRules.OPEN_SETTLED - AuditoriumRules.OPEN_FADE_IN_END - 1500L).toFloat(),
                    (AuditoriumRules.OPEN_SETTLED - AuditoriumRules.OPEN_FADE_IN_END - 300L).toFloat(),
                    t.toFloat(),
                )
                CrowdPhase.Preshow, CrowdPhase.Glide -> 1f
                CrowdPhase.Closing -> 0f
            }
            PatronPose(
                row = w.row,
                col = w.col,
                rise = clamp01(w.rise),
                turn = turn.coerceIn(-1f, 1f),
                lean = lean.coerceIn(-1f, 1f),
                bob = bob,
                phone = clamp01(phone),
                torch = clamp01(w.torch),
                visible = clamp01(w.visible),
                slouch = clamp01(slouch),
            ).let { pose -> // fork:auditorium reactions
                val partnerCol = p.partner?.let { indexOfId[it] }?.let { patrons[it] }?.takeIf { it.row == p.row }?.col
                CrowdReactions.alter(p, pose, moment.reaction, w.seated && w.visible > 0f, partnerCol, time)
            }
        }
        return CrowdFrame(poses)
    }

    /**
     * The plan indices of latecomers whose group uses a phone torch (about half of the groups). The plan keeps no
     * group id, so a group is found again as the latecomers in the same row, by the same aisle and door, arriving
     * within 2.5 s of each other (a group's members come in 0.4-1 s apart); the group's first arrival decides.
     */
    private fun torchGroups(patrons: List<Patron>): Set<Int> {
        val late = patrons.indices.filter { patrons[it].latecomer }
        val out = HashSet<Int>()
        for (i in late) {
            val p = patrons[i]
            var first = p.arriveMs
            for (j in late) {
                val q = patrons[j]
                if (q.row == p.row && q.aisleRight == p.aisleRight && q.fromFront == p.fromFront &&
                    abs(q.arriveMs - p.arriveMs) <= 2_500L && q.arriveMs < first
                ) first = q.arriveMs
            }
            if (hash01((first / 100L).toInt(), p.row * 31 + 5) < 0.5f) out.add(i)
        }
        return out
    }

    // ---- idle motion ----

    /** An occasional head turn: one chance a cycle (7-13 s per person), held a few seconds, rarer in the dark. */
    private fun idleTurn(id: Int, fidget: Float, timeSec: Float, lights: Float, bias: Float, boost: Float): Float {
        val period = 7f + 6f * hash01(id, 21)
        val x = timeSec + hash01(id, 22) * period
        val cycle = floor(x / period)
        val local = x - cycle * period
        val c = cycle.toInt()
        val chance = (0.25f + 0.45f * clamp01(fidget)) * (0.3f + 0.7f * lights) + boost
        val gate = clamp01((chance - hash01(id * 7 + 1, c)) / 0.08f)
        if (gate <= 0f) return 0f
        val dur = 2.2f + 1.8f * hash01(id, c + 5_000)
        val start = max(0f, period - dur) * hash01(id + 31, c)
        val u = (local - start) / dur
        if (u <= 0f || u >= 1f) return 0f
        val raw = hash01(id + 77, c) * 2f - 1f
        val amp = if (bias != 0f) bias * (0.25f + 0.25f * abs(raw)) else raw * 0.5f
        return amp * hold(u) * gate
    }

    /** 0..1 how far into a whisper the pair is (the same for both: keyed by the lower id). */
    private fun whisper(id: Int, partner: Int?, timeSec: Float): Float {
        val key = min(id, partner ?: id)
        val period = 6f + 4f * hash01(key, 41)
        val x = timeSec + hash01(key, 42) * period
        val cycle = floor(x / period)
        val c = cycle.toInt()
        if (hash01(key * 5 + 3, c) > 0.5f) return 0f
        val dur = 2.5f + 1.5f * hash01(key, c + 9_000)
        val start = max(0f, period - dur) * hash01(key + 13, c)
        val u = (x - cycle * period - start) / dur
        if (u <= 0f || u >= 1f) return 0f
        return hold(u)
    }

    /** A popcorn eater's small bob now and then. */
    private fun popcorn(id: Int, timeSec: Float): Float {
        val period = 4f + 2f * hash01(id, 51)
        val x = timeSec + hash01(id, 52) * period
        val cycle = floor(x / period)
        val c = cycle.toInt()
        if (hash01(id * 3 + 2, c) > 0.5f) return 0f
        val start = (period - 1f) * hash01(id + 17, c)
        val u = (x - cycle * period - start) / 1f
        if (u <= 0f || u >= 1f) return 0f
        val s = sin(PI.toFloat() * u)
        return 0.02f * s * s
    }

    /** Phones go dark one by one as the lights dim (thresholds 0.56..0.9); one straggler holds on to 0.12. */
    private fun phoneLevel(id: Int, lights: Float, straggler: Boolean): Float {
        val th = if (straggler) 0.12f else 0.56f + 0.34f * hash01(id, 3)
        return smoothstep(th - 0.03f, th + 0.03f, lights)
    }

    /** Up over the first quarter, held, back down over the last quarter; flat at both ends. */
    private fun hold(u: Float): Float = smoothstep(0f, 0.25f, u) * (1f - smoothstep(0.75f, 1f, u))

    // ---- sound ----

    /** The murmur through the pre-show, as a share of the lit hall's: a quiet floor under the trailers. */
    const val PRESHOW_MURMUR_SHARE = 0.22f
    /** A latecomer group's whispered "sorry, excuse me" on top of the floor. */
    private const val SWELL = 0.08f

    /**
     * The latecomer groups' arrival times in outline (Normal-length ms into the pre-show), for the sound, which
     * cannot see the plan: the plan's own front-loaded formula at mid-jitter, for a group count guessed from [size].
     */
    private fun lateOutline(size: CrowdSize): List<Float> {
        val n = when (size) {
            CrowdSize.Handful -> 2
            CrowdSize.Quiet -> 4
            CrowdSize.Busy -> 8
            CrowdSize.Packed -> 11
            CrowdSize.SoldOut -> 14
        }
        return (0 until n).map { k ->
            val u = (k + 0.5f) / n
            LATE_FIRST_MS + (PRESHOW_SPREAD_MS - LATE_FIRST_MS) * lateCurve(u)
        }
    }

    /** 0..1 how much a latecomer group is arriving around [t] (a ~3 s swell a little after each outline time). */
    private fun lateSwell(size: CrowdSize, t: Float): Float {
        var v = 0f
        for (at in lateOutline(size)) v = max(v, bump(t, at + 1_000f, 1_600f))
        return v
    }

    /**
     * 0..1 how loud the crowd's murmur is at [moment]: rising through the doors as the hall fills (from a decent
     * start: a third are in already), hushing to a quiet floor ([PRESHOW_MURMUR_SHARE]) as the house lights go down,
     * that floor through the pre-show with small swells as latecomers come in, and down to silence over the glide.
     */
    fun murmur(size: CrowdSize, moment: CrowdMoment, length: AuditoriumLength): Float {
        val base = 0.35f + 0.65f * size.share
        val floor = PRESHOW_MURMUR_SHARE * base
        val t = phaseMs(moment, length).toFloat()
        val lights = clamp01(moment.houseLights)
        val v = when (moment.phase) {
            CrowdPhase.Doors -> {
                // The hall fades in over the first 900 ms; arrivals over the first 55%, each walk a few seconds more.
                val arrived = smoothstep(0f, DOORS_MS * DOORS_ARRIVE_SHARE + 4_000f, t)
                base * (0.4f + 0.6f * arrived) * smoothstep(0f, AuditoriumRules.OPEN_FADE_IN_END.toFloat(), t)
            }
            CrowdPhase.Opening -> floor + (base - floor) * smoothstep(0.35f, 0.9f, lights)
            CrowdPhase.Preshow -> floor + SWELL * lateSwell(size, t)
            CrowdPhase.Glide -> floor * (1f - smoothstep(0f, AuditoriumRules.GLIDE_DURATION * 0.6f, t))
            CrowdPhase.Closing -> {
                val up = smoothstep(AuditoriumRules.CLOSE_LIGHTS_START.toFloat(), AuditoriumRules.CLOSE_LIGHTS_END.toFloat(), t)
                val fade = 1f - smoothstep(
                    (AuditoriumRules.CLOSE_FADE_START + CLOSING_LINGER_MS).toFloat(),
                    (AuditoriumRules.CLOSE_END + CLOSING_LINGER_MS).toFloat(),
                    t,
                )
                0.8f * base * up * fade
            }
        }
        return clamp01(v)
    }

    /**
     * 0..1 how much moving about there is at [moment] (seat creaks and footsteps for the sound). It cannot see the
     * plan, so it follows the schedule in outline: high through the doors' arrivals, a little as the opening starts,
     * small blips around the latecomers' outline times through the pre-show, none in the glide, and high while people
     * leave in the closing.
     */
    fun activity(size: CrowdSize, moment: CrowdMoment, length: AuditoriumLength): Float {
        val t = phaseMs(moment, length).toFloat()
        val scale = 0.5f + 0.5f * size.share
        val v = when (moment.phase) {
            CrowdPhase.Doors ->
                smoothstep(0f, 1_200f, t) * (1f - smoothstep(DOORS_MS * 0.6f, DOORS_DONE_MS.toFloat(), t)) * scale
            CrowdPhase.Opening -> 0.1f * (1f - smoothstep(0f, AuditoriumRules.OPEN_DIM_END.toFloat(), t))
            CrowdPhase.Preshow -> 0.18f * lateSwell(size, t)
            CrowdPhase.Glide -> 0f
            CrowdPhase.Closing -> {
                val start = AuditoriumRules.CLOSE_LIGHTS_START.toFloat()
                val end = (AuditoriumRules.CLOSE_FADE_START + CLOSING_LINGER_MS).toFloat()
                smoothstep(start, start + 1_200f, t) * (1f - smoothstep(end - 2_500f, end, t)) * scale
            }
        }
        return clamp01(v)
    }

    // ---- helpers ----

    /**
     * Ms into the moment's phase on the rules' timeline: the pre-show is the real trailers and trivia, which run at
     * their own length whatever [AuditoriumLength] says, so it is never scaled; every other phase is mapped back
     * onto Normal.
     */
    private fun phaseMs(moment: CrowdMoment, length: AuditoriumLength): Long =
        if (moment.phase == CrowdPhase.Preshow) moment.elapsedMs.coerceAtLeast(0L) else normalMs(moment.elapsedMs, length)

    /** Elapsed time mapped back onto the Normal-length timeline; never negative. */
    private fun normalMs(elapsedMs: Long, length: AuditoriumLength): Long {
        val e = elapsedMs.coerceAtLeast(0L)
        val scale = length.scale
        return if (!(scale > 0f) || !scale.isFinite()) e else (e / scale).toLong()
    }

    private fun bump(t: Float, centre: Float, halfWidth: Float): Float {
        val u = abs(t - centre) / halfWidth
        if (u >= 1f) return 0f
        val s = 1f - u
        return s * s * (3f - 2f * s)
    }

    private fun clamp01(v: Float): Float = if (v.isNaN()) 0f else v.coerceIn(0f, 1f)

    private fun lerp(a: Float, b: Float, f: Float): Float = a + (b - a) * clamp01(f)

    private fun easeOut(u: Float): Float {
        val x = clamp01(u)
        return 1f - (1f - x) * (1f - x)
    }

    private fun smoothstep(e0: Float, e1: Float, x: Float): Float {
        if (e1 == e0) return if (x >= e1) 1f else 0f
        val u = clamp01((x - e0) / (e1 - e0))
        return u * u * (3f - 2f * u)
    }

    /** A fixed integer hash of two numbers, 0..1. */
    private fun hash01(a: Int, b: Int): Float {
        var h = a * 0x27d4eb2d xor (b * 0x165667b1) xor 0x5bd1e995
        h = h xor (h ushr 15)
        h *= 0x2c1b3c6d
        h = h xor (h ushr 12)
        h *= 0x297a2d39
        h = h xor (h ushr 15)
        return (h ushr 8).toFloat() / 16_777_216f
    }
}
