package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd, not in UmbraProjects. See CLAUDE.md.

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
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
 * [murmur] and [activity] cannot see the plan (the sound only knows the crowd's size), so they follow the same
 * schedule in outline: arrivals over the first 70% of the doors, latecomers at about 7 s and 21 s into the pre-show,
 * leaving between the closing's house lights coming up and its fade.
 */
object CrowdRules {
    /** The doors phase (house lights full, curtains closed, the hall fills), at Normal length. */
    const val DOORS_MS = 14_000L
    /** With a crowd, the closing holds with the lights up this much longer before the fade, so people can leave. */
    const val CLOSING_LINGER_MS = 6_000L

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
    private const val ROWS_PER_SEC = 1.1f
    private const val COLS_PER_SEC = 2.2f
    private const val LATE_ROWS_PER_SEC = 0.8f
    private const val LATE_COLS_PER_SEC = 1.6f
    private const val LEAVE_ROWS_PER_SEC = 1.4f
    private const val LEAVE_COLS_PER_SEC = 2.6f
    private const val FRONT_ENTRY_ROW = -0.8f
    private const val BACK_ENTRY_ROWS = 1.6f
    private const val BACK_EXIT_ROWS = 2.4f
    private const val FADE_IN_MS = 400f
    private const val SIT_MS = 450f
    private const val STAND_MS = 600f
    /** Every doors walk is finished by this. */
    private const val DOORS_DONE_MS = DOORS_MS - 600L

    private data class Seat(val row: Int, val col: Int)

    private class Draft(
        val seat: Seat,
        val group: Int,
        val latecomer: Boolean,
        val tall: Boolean,
    ) {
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
                    drafts.add(Draft(s, groupCount++, latecomer = false, tall = true))
                }
            }
        }

        // Latecomers' seats are kept empty through the doors.
        val lateCount = when (size) {
            CrowdSize.Handful -> rng.nextInt(0, 2)
            CrowdSize.SoldOut -> 2
            else -> rng.nextInt(1, 3)
        }
        repeat(lateCount) {
            if (drafts.size < target) {
                val s = pickFree()
                if (s != null) {
                    taken.add(s)
                    drafts.add(Draft(s, groupCount++, latecomer = true, tall = false))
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
            val front = !members[0].tall && rng.nextFloat() < 0.35f
            for (d in members) {
                d.aisleRight = right
                d.fromFront = front
            }
        }

        // When the doors groups come in: spread over the first ~70% of the doors, deepest seat in a row first.
        val spread = groups.shuffled(rng)
        val span = DOORS_MS * 0.7f - 300f
        drafts.filter { it.tall }.forEach { it.arriveMs = 400L + rng.nextInt(0, 600) }
        spread.forEachIndexed { i, members ->
            val start = 300f + span * (i + rng.nextFloat() * 0.8f) / max(1, spread.size)
            val row = rows[members[0].seat.row]
            val inOrder = members.sortedByDescending { abs(it.seat.col - aisleOf(row, it.aisleRight)) }
            var at = start
            for (d in inOrder) {
                d.arriveMs = at.toLong()
                at += 200f + 300f * rng.nextFloat()
            }
        }
        // The whole walk of everyone is done by DOORS_DONE_MS.
        for (d in drafts) {
            if (d.latecomer) continue
            val walk = walkTimes(draftPatron(d, 0, sizes[d] ?: 1f, PatronProp.None, 0f, 0f, null), layout)
            val latest = DOORS_DONE_MS - walk.totalMs.toLong() - 1L
            d.arriveMs = min(d.arriveMs, latest).coerceAtLeast(0L)
        }

        // Latecomers: about 7 s and 21 s into the pre-show, from behind you.
        var lateIndex = 0
        for (d in drafts) {
            if (!d.latecomer) continue
            d.fromFront = false
            d.arriveMs = if (lateIndex == 0) 7_000L + rng.nextInt(-1_500, 1_501) else 21_000L + rng.nextInt(-2_500, 2_501)
            lateIndex++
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
        val stepMs: Float,
        val seatAisleCol: Float,
    ) {
        val totalMs: Float get() = aisleMs + stepMs + SIT_MS
    }

    private fun walkTimes(p: Patron, layout: CrowdLayout): WalkTimes {
        val lastRow = lastRowOf(layout)
        val startRow = if (p.fromFront) FRONT_ENTRY_ROW else lastRow + BACK_ENTRY_ROWS
        val rowSpeed = if (p.latecomer) LATE_ROWS_PER_SEC else ROWS_PER_SEC
        val colSpeed = if (p.latecomer) LATE_COLS_PER_SEC else COLS_PER_SEC
        val seatAisle = aisleColAt(layout, p.row.toFloat(), p.aisleRight)
        var aisleMs = abs(startRow - p.row) / rowSpeed * 1000f
        var stepMs = abs(p.col - seatAisle) / colSpeed * 1000f
        if (!p.latecomer) {
            // A huge hall: hurry, so the doors walk still finishes in time.
            val room = DOORS_DONE_MS - SIT_MS - 1f
            val need = aisleMs + stepMs
            if (need > room && need > 0f) {
                val k = room / need
                aisleMs *= k
                stepMs *= k
            }
        }
        return WalkTimes(startRow, aisleMs, stepMs, seatAisle)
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

    private fun gait(ms: Float): Float = 0.03f * abs(sin(PI.toFloat() * 2f * ms / 1000f))

    private fun walkIn(p: Patron, layout: CrowdLayout, sinceArrive: Float, crouch: Boolean): Work {
        if (!(sinceArrive >= 0f)) return hidden(p)
        val w = walkTimes(p, layout)
        val up = if (crouch) 0.6f else 1f
        val visible = if (p.fromFront) clamp01(sinceArrive / FADE_IN_MS) else 1f
        val t = sinceArrive
        val torch = if (crouch) 1f else 0f
        if (t < w.aisleMs) {
            val u = t / max(1f, w.aisleMs)
            val row = lerp(w.startRow, p.row.toFloat(), u)
            return Work(
                row = row, col = aisleColAt(layout, row, p.aisleRight), rise = up, bob = gait(t),
                torch = torch, visible = visible, seated = false,
            )
        }
        val t2 = t - w.aisleMs
        if (t2 < w.stepMs) {
            val u = t2 / max(1f, w.stepMs)
            val dir = if (p.col >= w.seatAisleCol) 1f else -1f
            return Work(
                row = p.row.toFloat(), col = lerp(w.seatAisleCol, p.col.toFloat(), u), rise = up, turn = 0.9f * dir,
                bob = gait(t), torch = torch, visible = visible, seated = false,
                stepRow = p.row, stepAisle = w.seatAisleCol, stepSeat = p.col.toFloat(),
            )
        }
        val t3 = t2 - w.stepMs
        if (t3 < SIT_MS) {
            val u = t3 / SIT_MS
            return Work(
                row = p.row.toFloat(), col = p.col.toFloat(), rise = up * (1f - easeOut(u)),
                bob = 0.025f * sin(PI.toFloat() * 2f * u) * (1f - u), torch = torch * (1f - u),
                visible = visible, seated = false,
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

    /** Everyone's way out in the closing (stayers have none), keyed by index in the plan. */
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
            val own = lightsStart + (lastRow - p.row).coerceAtLeast(0) * 250f + hash01(p.id, 7) * 1400f
            queues.getOrPut(p.row to right) { ArrayList() }.add(Pending(i, own, right, aisle, abs(p.col - aisle)))
        }
        val out = HashMap<Int, Leave>()
        for (queue in queues.values) {
            queue.sortBy { it.dist }
            var prevSide = -1f
            for (q in queue) {
                val p = plan.patrons[q.index]
                var side = max(q.own + STAND_MS, if (prevSide < 0f) 0f else prevSide + 150f)
                prevSide = side
                val frontChance = 0.2f + 0.35f * (1f - p.row / max(1f, lastRow.toFloat()))
                val front = hash01(p.id, 11) < frontChance
                val exitRow = if (front) FRONT_ENTRY_ROW else lastRow + BACK_EXIT_ROWS
                var stepMs = q.dist / LEAVE_COLS_PER_SEC * 1000f
                var aisleMs = abs(exitRow - p.row) / LEAVE_ROWS_PER_SEC * 1000f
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
        val t = normalMs(moment.elapsedMs, length)
        val time = if (moment.timeSec.isFinite()) moment.timeSec else 0f
        val lights = clamp01(moment.houseLights)
        val phase = moment.phase
        val leaves = if (phase == CrowdPhase.Closing) closingSchedule(plan, layout) else emptyMap()

        val work = patrons.mapIndexed { i, p ->
            when (phase) {
                CrowdPhase.Doors -> if (p.latecomer) hidden(p) else walkIn(p, layout, (t - p.arriveMs).toFloat(), crouch = false)
                CrowdPhase.Opening -> if (p.latecomer) hidden(p) else seated(p)
                CrowdPhase.Preshow -> if (p.latecomer) walkIn(p, layout, (t - p.arriveMs).toFloat(), crouch = true) else seated(p)
                // A latecomer is in their seat for the glide if the pre-show ran long enough for them to come in.
                CrowdPhase.Glide -> if (!p.latecomer || normalMs(moment.preshowPlayedMs, length) >= p.arriveMs) seated(p) else hidden(p)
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
            )
        }
        return CrowdFrame(poses)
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

    /** 0..1 how loud the crowd's murmur is at [moment] (hushes as the house lights go down; silent in the pre-show). */
    fun murmur(size: CrowdSize, moment: CrowdMoment, length: AuditoriumLength): Float {
        val base = 0.35f + 0.65f * size.share
        val t = normalMs(moment.elapsedMs, length).toFloat()
        val lights = clamp01(moment.houseLights)
        val v = when (moment.phase) {
            CrowdPhase.Doors -> {
                if (t < 300f) 0f else {
                    // Arrivals spread over the first 70% of the doors, and each walk takes a few seconds more.
                    val arrived = smoothstep(0f, DOORS_MS * 0.7f + 2_500f, t)
                    base * max(0.15f, arrived)
                }
            }
            CrowdPhase.Opening -> base * smoothstep(0.35f, 0.9f, lights)
            CrowdPhase.Preshow, CrowdPhase.Glide -> 0f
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
     * blips around the latecomers (~7 s and ~21 s into the pre-show; only the first for a handful), none in the glide,
     * and high while people leave in the closing.
     */
    fun activity(size: CrowdSize, moment: CrowdMoment, length: AuditoriumLength): Float {
        val t = normalMs(moment.elapsedMs, length).toFloat()
        val scale = 0.5f + 0.5f * size.share
        val v = when (moment.phase) {
            CrowdPhase.Doors ->
                smoothstep(0f, 1_200f, t) * (1f - smoothstep(DOORS_MS * 0.7f, DOORS_DONE_MS.toFloat(), t)) * scale
            CrowdPhase.Opening -> 0.1f * (1f - smoothstep(0f, AuditoriumRules.OPEN_DIM_END.toFloat(), t))
            CrowdPhase.Preshow -> {
                val first = bump(t, 7_000f, 3_500f)
                val second = if (size == CrowdSize.Handful) 0f else bump(t, 21_000f, 4_000f)
                0.18f * max(first, second)
            }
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
