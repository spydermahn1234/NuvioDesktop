package com.nuvio.app.features.lights.goallights
// FORK (Spyder): Nick's goal lights, not in UmbraProjects. See CLAUDE.md.

import com.nuvio.app.features.home.shelves.ShelfArtBulb
import com.nuvio.app.features.home.shelves.ShelfArtBulbKind
import com.nuvio.app.features.home.shelves.ShelfArtLightsRules
import com.nuvio.app.features.home.shelves.ShelfBulbColour
import com.nuvio.app.features.lights.LightsSettings
import com.nuvio.app.features.livescores.LiveMatch
import com.nuvio.app.features.livescores.LiveTeam
import com.nuvio.app.features.livescores.ScoreEvent
import com.nuvio.app.features.livescores.ScoreEventKind
import com.nuvio.app.features.livescores.isFavouriteTeam
import com.nuvio.app.features.music.beatlights.BeatLightsSettings

/*
 * fork:goal-lights - when a Live scores favourite scores, the picked lights flash the team's colours for 4 s, then go
 * back as they were; an opponent's goal dims them briefly. Pure rules only: nothing calls this yet (ROADMAP.md › 5).
 */

enum class GoalLightAction { Flash, Dim }

/** What the room does for one score: [team] is the scorer for a flash, the favourite that conceded for a dim. */
data class GoalLightCue(val action: GoalLightAction, val team: LiveTeam, val match: LiveMatch, val key: String)

/** One step of the pattern: [colour] null keeps the light's own colour. */
internal data class GoalLightStep(val colour: ShelfBulbColour?, val percent: Int, val holdMs: Long)

/** Where the app is when a goal comes in. An external player counts as [Film]. */
enum class GoalScreen { Idle, LiveTv, Film }

object GoalLightRules {
    /** At most one cue (flash or dim) this often. */
    const val RATE_LIMIT_MS = 20_000L
    const val FLASH_MS = 4_000L
    const val FLASH_STEP_MS = 500L
    const val FLASH_PERCENT = 100
    const val DIM_MS = 1_500L
    const val DIM_PERCENT = 20

    private val scoring = setOf(ScoreEventKind.Goal, ScoreEventKind.Try, ScoreEventKind.Points)

    /**
     * The cue for [event], or null. Only goals, tries and points with a side count (VAR's "Goal ruled out", cards,
     * kick-off and the rest never light anything). Own goals follow forHome, which LiveScoreDiff sets to the side whose
     * score rose. A favourite scoring flashes (both sides favourites: flash); a favourite conceding dims.
     */
    fun cueFor(event: ScoreEvent, favourites: List<LiveTeam>): GoalLightCue? {
        if (event.kind !in scoring) return null
        val forHome = event.forHome ?: return null
        val scorer = if (forHome) event.match.home else event.match.away
        val other = if (forHome) event.match.away else event.match.home
        return when {
            isFavouriteTeam(scorer, favourites) -> GoalLightCue(GoalLightAction.Flash, scorer, event.match, event.key)
            isFavouriteTeam(other, favourites) -> GoalLightCue(GoalLightAction.Dim, other, event.match, event.key)
            else -> null
        }
    }

    /** Flash: primary and secondary in turn, 500 ms each, 4 s in all. Dim: the light's own colour, low, briefly. */
    internal fun steps(action: GoalLightAction, primary: ShelfBulbColour, secondary: ShelfBulbColour): List<GoalLightStep> =
        when (action) {
            GoalLightAction.Flash -> List((FLASH_MS / FLASH_STEP_MS).toInt()) { i ->
                GoalLightStep(if (i % 2 == 0) primary else secondary, FLASH_PERCENT, FLASH_STEP_MS)
            }
            GoalLightAction.Dim -> listOf(GoalLightStep(null, DIM_PERCENT, DIM_MS))
        }

    /** Idle and Live TV always; a film (or an external player) only with "During films too". */
    fun runs(screen: GoalScreen, duringFilms: Boolean): Boolean = when (screen) {
        GoalScreen.Idle, GoalScreen.LiveTv -> true
        GoalScreen.Film -> duringFilms
    }

    /** The lights that can flash: the beat lights' WiZ and Govee LAN lights (LAN only, no Govee cloud). */
    fun bulbs(beat: BeatLightsSettings, lights: LightsSettings): List<ShelfArtBulb> =
        ShelfArtLightsRules.bulbs(beat, lights).filter { it.kind != ShelfArtBulbKind.GoveeCloud }

    /**
     * Whether [bulb] may be used now: not while the beat lights hold it (music playing), and no Govee LAN light during
     * a film (Movie DreamView owns the Govee lights then, Switchboard README).
     */
    fun usable(bulb: ShelfArtBulb, screen: GoalScreen, beatHolds: Boolean): Boolean = when {
        beatHolds -> false
        bulb.kind == ShelfArtBulbKind.GoveeLan && screen == GoalScreen.Film -> false
        else -> true
    }
}

/** One cue per [GoalLightRules.RATE_LIMIT_MS]; flashes and dims share it. */
class GoalLightGate {
    private var last: Long? = null

    fun take(nowMs: Long): Boolean {
        val before = last
        if (before != null && nowMs - before < GoalLightRules.RATE_LIMIT_MS) return false
        last = nowMs
        return true
    }
}
