package com.nuvio.app.features.lights.goallights
// FORK (Spyder): Nick's goal lights, not in UmbraProjects. See CLAUDE.md.

import co.touchlab.kermit.Logger
import com.nuvio.app.features.home.shelves.GoveeLanStatus
import com.nuvio.app.features.home.shelves.ShelfArtBulb
import com.nuvio.app.features.home.shelves.ShelfArtBulbKind
import com.nuvio.app.features.home.shelves.ShelfArtLightsRules
import com.nuvio.app.features.home.shelves.ShelfArtLightsWire
import com.nuvio.app.features.home.shelves.ShelfBulbColour
import com.nuvio.app.features.home.shelves.WizPilot
import com.nuvio.app.features.lights.LightsController
import com.nuvio.app.features.lights.LightsSettings
import com.nuvio.app.features.lights.LightsSettingsRepository
import com.nuvio.app.features.livescores.LiveScoreEngine
import com.nuvio.app.features.livescores.LiveScoreSettingsRepository
import com.nuvio.app.features.livescores.ScoreEvent
import com.nuvio.app.features.music.MusicPlayback
import com.nuvio.app.features.music.beatlights.BeatLightsRules
import com.nuvio.app.features.music.beatlights.BeatLightsSettings
import com.nuvio.app.features.music.beatlights.BeatLightsSettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * fork:goal-lights - the engine, in the shape of ShelfArtLights. Listens to LiveScoreEngine.scoring; when Goal lights
 * is on and a favourite scores, the picked WiZ / Govee LAN lights flash the team's colours for 4 s (an opponent's goal:
 * a short dim), then go back exactly as they were. Every change runs inside LightsController.room, so it never overlaps
 * a Lights out scene: a Start queued meanwhile waits behind the 4 s block and captures the restored room.
 */
object GoalLights {
    private val log = Logger.withTag("GoalLights")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val gate = GoalLightGate()
    private var started = false

    /** Bumped when a player starts: a running flash sees it, stops and restores at once. */
    @Volatile
    private var generation = 0

    /** Whether the in-app player shows live TV now (set by the player; false when it shows a film or is closed). */
    @Volatile
    var liveTv: Boolean = false
        private set

    private const val ASK_TIMEOUT_MS = 800
    private const val LAN_GAP_MS = 60L

    /** Man United red and white, for the test when no favourite has colours. */
    private val TEST_COLOURS = GoalLightColours.pair(GoalLightColours.fromHex("da291c"), GoalLightColours.WHITE, null)

    private sealed interface Capture {
        val bulb: ShelfArtBulb
        val on: Boolean

        class Wiz(override val bulb: ShelfArtBulb, val pilot: WizPilot) : Capture { override val on get() = pilot.on }
        class Lan(override val bulb: ShelfArtBulb, val status: GoveeLanStatus) : Capture { override val on get() = status.on }
    }

    /** Starts listening to the live scores. Safe to call more than once. */
    fun start() {
        synchronized(this) {
            if (started) return
            started = true
        }
        LightsSettingsRepository.ensureLoaded()
        LightsController.onPlaybackStarting { generation++ }
        scope.launch {
            LiveScoreEngine.scoring.collect { event ->
                try {
                    onEvent(event)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Throwable) {
                    log.w(error) { "Goal lights failed" }
                }
            }
        }
    }

    /** The player reports what it shows: true live TV, false a film, null closed. */
    fun playerShows(liveTv: Boolean?) {
        this.liveTv = liveTv == true
    }

    fun screen(): GoalScreen = when {
        !LightsController.playbackUp.value -> GoalScreen.Idle
        liveTv -> GoalScreen.LiveTv
        else -> GoalScreen.Film // an external player counts as a film
    }

    /** Flashes the first favourite's colours (or red and white) on the picked lights; ignores the gate and the screen. */
    fun test() {
        val settings = GoalLightSettingsRepository.state.value
        if (!settings.enabled) return
        scope.launch {
            val favourite = LiveScoreSettingsRepository.state.value.favourites.firstOrNull()
            val colours = GoalLightColours.fromHex(favourite?.color)
                ?.let { GoalLightColours.pair(it, GoalLightColours.fromHex(favourite?.altColor), null) }
                ?: TEST_COLOURS
            val bulbs = pickedBulbs(settings, GoalScreen.Idle)
            log.i { "Test flash on ${bulbs.size} light(s)" }
            if (bulbs.isNotEmpty()) play("test", GoalLightAction.Flash, bulbs, colours)
        }
    }

    private suspend fun onEvent(event: ScoreEvent) {
        val settings = GoalLightSettingsRepository.state.value
        if (!settings.enabled) return // off by default: nothing is ever sent to a bulb
        val favourites = LiveScoreSettingsRepository.state.value.favourites
        val cue = GoalLightRules.cueFor(event, favourites) ?: return
        val screen = screen()
        if (!GoalLightRules.runs(screen, settings.duringFilms)) return
        if (!gate.take(System.currentTimeMillis())) {
            log.i { "${cue.action} for ${cue.team.name} skipped: one every 20 s" }
            return
        }
        val bulbs = pickedBulbs(settings, screen)
        log.i { "${cue.action} for ${cue.team.name} on ${bulbs.size} light(s) ($screen)" }
        if (bulbs.isEmpty()) return
        val colours = GoalTeamColours.of(cue.team, cue.match, favourites)
        play(cue.team.name, cue.action, bulbs, colours)
    }

    private fun pickedBulbs(settings: GoalLightSettings, screen: GoalScreen): List<ShelfArtBulb> {
        val lights = LightsSettingsRepository.snapshot()
        val beat = BeatLightsSettingsRepository.state.value
        return GoalLightRules.bulbs(beat, lights)
            .filter { it.id in settings.bulbs && GoalLightRules.usable(it, screen, beatHolds(it, beat, lights)) }
    }

    /** The beat lights own a light while the music plays (beat lights on, or Lights out's "Music: beat lights"). */
    private fun beatHolds(bulb: ShelfArtBulb, beat: BeatLightsSettings, lights: LightsSettings): Boolean {
        if (!beat.enabled && !lights.musicTurnsOnBeatLights) return false
        val owned = when (bulb.kind) {
            ShelfArtBulbKind.Wiz -> beat.hasWiz && beat.wizAddress.trim() == bulb.address
            ShelfArtBulbKind.GoveeLan -> beat.goveeLights.any { it.ip == bulb.address }
            ShelfArtBulbKind.GoveeCloud -> false
        }
        return owned && runCatching { MusicPlayback.player.state.value.isPlaying }.getOrDefault(false)
    }

    private fun play(
        label: String,
        action: GoalLightAction,
        bulbs: List<ShelfArtBulb>,
        colours: Pair<ShelfBulbColour, ShelfBulbColour>,
    ) {
        val gen = generation
        val steps = GoalLightRules.steps(action, colours.first, colours.second)
        LightsController.room("goal lights: $label") {
            if (gen != generation) return@room
            // How each light is now; a light that does not answer is left out (and so never changed).
            val captured = coroutineScope { bulbs.map { async { capture(it) } }.awaitAll() }.filterNotNull()
            // A dim never turns on a light that was off.
            val used = if (action == GoalLightAction.Dim) captured.filter { it.on } else captured
            if (used.isEmpty()) return@room
            try {
                steps.forEachIndexed { i, step ->
                    if (gen != generation) return@room
                    used.forEach { send(it, step, first = i == 0) }
                    delay(step.holdMs)
                }
            } finally {
                withContext(NonCancellable) { restore(used) }
            }
        }
    }

    private fun send(cap: Capture, step: GoalLightStep, first: Boolean) {
        val address = cap.bulb.address
        runCatching {
            val colour = step.colour
            when (cap) {
                is Capture.Wiz -> ShelfArtLightsWire.send(
                    address,
                    BeatLightsRules.WIZ_PORT,
                    if (colour != null) {
                        ShelfArtLightsRules.wizColourBody(colour, step.percent)
                    } else {
                        wizDim(step.percent)
                    },
                )
                is Capture.Lan -> {
                    val port = BeatLightsRules.GOVEE_COMMAND_PORT
                    if (colour != null && first && !cap.status.on) {
                        ShelfArtLightsWire.send(address, port, ShelfArtLightsRules.goveeLanTurn(true))
                    }
                    if (first) ShelfArtLightsWire.send(address, port, ShelfArtLightsRules.goveeLanBrightness(step.percent))
                    if (colour != null) ShelfArtLightsWire.send(address, port, ShelfArtLightsRules.goveeLanColour(colour))
                }
            }
        }.onFailure { log.w { "Could not set ${cap.bulb.label}: ${it.message}" } }
    }

    /** Dims a WiZ bulb and keeps its colour or scene (no "state": a dim never switches a light on). */
    private fun wizDim(percent: Int): String =
        """{"method":"setPilot","params":{"dimming":${percent.coerceIn(ShelfArtLightsRules.MIN_DIMMING, 100)}}}"""

    private fun capture(bulb: ShelfArtBulb): Capture? = runCatching {
        when (bulb.kind) {
            ShelfArtBulbKind.Wiz -> ShelfArtLightsRules.wizPilotOf(
                ShelfArtLightsWire.ask(bulb.address, BeatLightsRules.WIZ_PORT, ShelfArtLightsRules.WIZ_GET_PILOT, null, ASK_TIMEOUT_MS),
            )?.let { Capture.Wiz(bulb, it) }
            ShelfArtBulbKind.GoveeLan -> ShelfArtLightsRules.goveeLanStatusOf(
                ShelfArtLightsWire.ask(
                    bulb.address,
                    BeatLightsRules.GOVEE_COMMAND_PORT,
                    ShelfArtLightsRules.GOVEE_DEV_STATUS,
                    BeatLightsRules.GOVEE_REPLY_PORT,
                    ASK_TIMEOUT_MS,
                ),
            )?.let { Capture.Lan(bulb, it) }
            ShelfArtBulbKind.GoveeCloud -> null // LAN only
        }
    }.getOrNull().also { if (it == null) log.w { "${bulb.label} did not answer; leaving it out" } }

    private suspend fun restore(used: List<Capture>) {
        used.forEach { cap ->
            runCatching {
                when (cap) {
                    is Capture.Wiz -> ShelfArtLightsWire.send(
                        cap.bulb.address,
                        BeatLightsRules.WIZ_PORT,
                        ShelfArtLightsRules.wizRestoreBody(cap.pilot),
                    )
                    is Capture.Lan -> ShelfArtLightsRules.goveeLanRestore(cap.status).forEach { body ->
                        ShelfArtLightsWire.send(cap.bulb.address, BeatLightsRules.GOVEE_COMMAND_PORT, body)
                        delay(LAN_GAP_MS)
                    }
                }
            }.onFailure { log.w { "Could not restore ${cap.bulb.label}: ${it.message}" } }
        }
    }
}
