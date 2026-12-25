package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd (people fill the hall before the film), not in UmbraProjects. See CLAUDE.md.

/**
 * fork:auditorium crowd - the shared model.
 *
 * The crowd is planned once per launch ([CrowdRules.plan]: who sits where, what they look like, when they come in) and
 * then posed per frame ([CrowdRules.frame]), as a pure function of where the hall's sequence is ([CrowdMoment]), so it
 * can be scrubbed, skipped and tested frame by frame like [AuditoriumRules]. The hall draws the poses
 * ([AuditoriumCrowdArt.kt]); the desktop plays the murmur from [CrowdRules.murmur] and [CrowdRules.activity].
 */

/** How full the hall is, from the film's TMDB numbers ([CrowdRules.sizeFor]). [share] is the share of seats taken. */
enum class CrowdSize(val share: Float) {
    Handful(0.08f),
    Quiet(0.25f),
    Busy(0.55f),
    Packed(0.8f),
    SoldOut(0.97f),
}

/** What TMDB says about the film, for the crowd. A null number is unknown. */
data class CrowdFacts(
    val popularity: Double?,
    val voteCount: Int?,
    val releaseYear: Int?,
    /** TMDB tags it with an after-credits or during-credits scene (keywords 179430 / 179431). */
    val afterCredits: Boolean,
    /** fork:auditorium reactions - TMDB's average rating 0..10 (the applause at the end), or null. */
    val voteAverage: Double? = null,
    /** fork:auditorium reactions - TMDB's genre names (a laugh only fits a comedy). */
    val genres: List<String> = emptyList(),
)

/**
 * One row of real seats, as the hall lays them out. A seat's centre is at `centre + stagger + col * seatWidth` in the
 * hall's own pixels; [cols] are the grid columns that hold a seat (the aisles have none), ascending. The aisles' middles
 * are the fractional columns [leftAisle] and [rightAisle]. The column grid is the row's own (rows differ in seat width
 * and stagger), so a column number means a different x in each row.
 */
data class CrowdRowLayout(val cols: List<Int>, val leftAisle: Float, val rightAisle: Float)

/** The hall's seats. Row 0 is the front row (by the screen, smallest); the last row is the one nearest the camera. */
data class CrowdLayout(
    val rows: List<CrowdRowLayout>,
    /** fork:auditorium walk - the doors in the side walls by the screen: this many of row 0's seats out from its aisles. */
    val doorOut: Float = 1.9f,
)

/** A silhouette's head and hair. Palace halls lean to [Hat] and [Bun]; Modern to everything but [Hat]. */
enum class PatronShape { Short, Long, Ponytail, Bun, Curly, Bald, Beanie, Cap, Hood, Hat, Kid }

/** What they hold up where it can be seen. [Phone] glows while the house lights are up. */
enum class PatronProp { None, Popcorn, Drink, Phone }

/** One person in the planned crowd. */
data class Patron(
    val id: Int,
    /** Their seat: a row of [CrowdLayout] and one of that row's [CrowdRowLayout.cols]. */
    val row: Int,
    val col: Int,
    val shape: PatronShape,
    /** Head and shoulder scale, about 0.85..1.2 (a [PatronShape.Kid] is smaller on top of this). */
    val size: Float,
    /** 0..1 how light their clothes are (only seen while the house lights are up; silhouettes after). */
    val tone: Float,
    val prop: PatronProp,
    /** Comes in by the door in the side wall by the screen (true) or down the stairs from behind the camera (false). */
    val fromFront: Boolean,
    /** Uses the right aisle (true) or the left one. */
    val aisleRight: Boolean,
    /**
     * When they come into view: ms into the doors phase, or into the pre-show for a [latecomer] (Normal length).
     * 0 (not a latecomer): already in their seat when the doors open (about a third of the hall, and the [tall] one).
     */
    val arriveMs: Long,
    /**
     * Creeps in crouched during the pre-show (about 40% of the hall, in groups of 1-3 over
     * [CrowdRules.PRESHOW_SPREAD_MS]); about half of the groups light the way with a phone torch.
     */
    val latecomer: Boolean,
    /** The one right in front of you who sits up tall and blocks the bottom of the screen. At most one per plan. */
    val tall: Boolean,
    /** Stays in their seat through the closing (the film has an after-credits scene). */
    val stays: Boolean,
    /** 0..1 how much they move about once seated. */
    val fidget: Float,
    /** The [id] of the person beside them they lean in and whisper to, or null. */
    val partner: Int?,
    /** fork:auditorium walk - on the stairs they walk this far out from the aisle's line: beside whoever they came with. */
    val lane: Float = 0f,
    /** fork:auditorium walk - misses a stair on the way in, and the popcorn goes everywhere. At most one per plan. */
    val spills: Boolean = false,
)

data class CrowdPlan(val size: CrowdSize, val patrons: List<Patron>) {
    /** fork:auditorium walk - everyone's ways in and out once worked out, so that a frame only looks them up. */
    internal val ways = CrowdWays()

    companion object {
        val Empty = CrowdPlan(CrowdSize.Handful, emptyList())
    }
}

/** Where the hall's sequence is, for the crowd. [Doors] is new: house lights full, curtains closed, the hall fills. */
enum class CrowdPhase { Doors, Opening, Preshow, Glide, Closing }

/**
 * One moment of the hall, for the crowd.
 *
 * - [elapsedMs]: ms into [phase] at the launch's real length (the rules map it back onto Normal themselves).
 * - [timeSec]: the hall's free-running clock (idle motion that never stops: head turns, whispers, popcorn).
 * - [houseLights]: the frame's house lights, 0..1.
 * - [videoOnScreen]: a native video surface sits on the screen (the pre-show plays there); nothing may be drawn over
 *   the screen, so the tall person is fully slouched and the hall also keeps every head below the screen.
 * - [preshowPlayedMs]: see the field.
 */
data class CrowdMoment(
    val phase: CrowdPhase,
    val elapsedMs: Long,
    val timeSec: Float,
    val houseLights: Float,
    val videoOnScreen: Boolean,
    /**
     * How long the pre-show played (real ms, mapped onto Normal like [elapsedMs]), once it is over: latecomers who came
     * in by then (even one still walking) sit through the glide; those due later never came.
     */
    val preshowPlayedMs: Long = 0L,
    /** fork:auditorium reactions - what the audience is reacting to right now (a scare, a laugh...), or null. */
    val reaction: CrowdReaction? = null,
)

/** One person's pose at a moment. Every value is in the hall's abstract seat grid, not pixels. */
data class PatronPose(
    /** Fractional row: walking between rows. Below 0 is the front by the screen; at or past the last row is behind it. */
    val row: Float,
    /** Fractional column in [row]'s grid (when [row] is fractional, the hall interpolates x between the two rows). */
    val col: Float,
    /** 0 seated, 1 standing (walking); between for sitting down or half-standing to let someone past. */
    val rise: Float,
    /** -1 looking (or walking) left .. 0 facing the screen .. 1 right. */
    val turn: Float,
    /** -1..1 sideways lean (towards a whispering partner, or out of someone's way). */
    val lean: Float,
    /** Small vertical bob in head heights (walking gait, settling into the seat, popcorn). */
    val bob: Float,
    /** 0..1 their phone's glow on their face. */
    val phone: Float,
    /** 0..1 a phone torch pointed at the floor (some latecomers finding their seat; off once they sit). */
    val torch: Float,
    /** 0..1 shown (0 = not in the hall, or gone). */
    val visible: Float,
    /** 0..1 how far the tall person has sunk down (1 = their head is clear of the screen). 0 for everyone else. */
    val slouch: Float,
    /** fork:auditorium walk - which way their body points, in degrees: 0 the screen, 90 right, 180 toward you. */
    val heading: Float = 0f,
    /** fork:auditorium walk - both feet, while they are on them; null sitting down. */
    val stride: PatronStride? = null,
    val act: PatronAct = PatronAct.None,
)

/** fork:auditorium walk - the popcorn that went everywhere: where, and how long ago ([ageSec]). */
data class CrowdSpill(val row: Float, val col: Float, val ageSec: Float)

/**
 * The crowd at one moment: [poses] lines up with [CrowdPlan.patrons], index for index. fork:auditorium walk - [doorLeft]
 * and [doorRight] are 0..1 how far the doors by the screen stand open; [usher] stands by the right one.
 */
data class CrowdFrame(
    val poses: List<PatronPose>,
    val doorLeft: Float = 0f,
    val doorRight: Float = 0f,
    val usher: PatronPose? = null,
    val spill: CrowdSpill? = null,
)

/** What the hall needs to draw the crowd for one frame. Null on [AuditoriumHall] = no crowd. */
data class CrowdScene(
    val size: CrowdSize,
    val seed: Int,
    val facts: CrowdFacts?,
    /** Settings: someone sits up tall in front of you. */
    val obstruct: Boolean,
    val length: AuditoriumLength,
    val moment: CrowdMoment,
    /** fork:auditorium seat - where you sit; null = the default view behind the last row. Your seat stays empty. */
    val seat: SeatChoice? = null,
)
