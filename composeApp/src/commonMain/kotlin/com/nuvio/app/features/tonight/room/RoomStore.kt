// FORK (Spyder): fork:read-the-room, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.tonight.room

import com.nuvio.app.features.tonight.TonightStorage
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Where the feature keeps its few things, for the profile that is open. */
internal interface RoomDisk {
    fun get(key: String): String?
    fun put(key: String, value: String)
}

private object ProfileDisk : RoomDisk {
    override fun get(key: String): String? = TonightStorage.getString(key)
    override fun put(key: String, value: String) = TonightStorage.putString(key, value)
}

/** What each profile allowed. All of it is off until somebody turns it on. */
@Serializable
internal data class RoomConsent(
    val name: Boolean = false,
    val history: Boolean = false,
    val learn: Boolean = false,
    val byte: Boolean = false,
    val notes: Boolean = false,
)

/** The switch itself, and which way What to watch opens. [quiet]: the night (ISO date) that was to be left alone. */
@Serializable
internal data class RoomSwitch(val on: Boolean = false, val last: Boolean = false, val quiet: String = "")

/** Approved by the viewer, and theirs to change. Minutes after midnight; days 1 (Monday) to 7. */
@Serializable
internal data class RoomPrefs(val shortFilms: Boolean = false, val freeFrom: Int = 19 * 60, val freeDays: Set<Int> = emptySet())

/** One film on one evening: no title, only what is counted. */
@Serializable
internal data class RoomNight(val night: String, val minutes: Int, val work: Boolean)

/** [dismissed]: the day a pattern was turned down. */
@Serializable
internal data class RoomEvidence(val nights: List<RoomNight> = emptyList(), val dismissed: String = "")

@Serializable
internal data class RoomNoteKept(val note: String, val atMs: Long)

/** [attempts]: every request that was confirmed, by its id, written down before it is sent. */
@Serializable
internal data class RoomNotesKept(val notes: Map<String, RoomNoteKept> = emptyMap(), val attempts: List<String> = emptyList())

internal data class RoomKept(
    val switch: RoomSwitch = RoomSwitch(),
    val consent: RoomConsent = RoomConsent(),
    val prefs: RoomPrefs = RoomPrefs(),
    val evidence: RoomEvidence = RoomEvidence(),
    val notes: RoomNotesKept = RoomNotesKept(),
    val plan: EveningPlan? = null,
)

/** fork:read-the-room - what is kept between evenings, each part under a key of its own. Moods, reasons, guests and blocked times never come here. */
internal class RoomStore(private val disk: RoomDisk) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _state = MutableStateFlow(RoomKept())
    val state: StateFlow<RoomKept> = _state.asStateFlow()
    private var loaded = false

    fun load() {
        if (loaded) return
        loaded = true
        _state.value = RoomKept(
            read(SWITCH, RoomSwitch.serializer()) ?: RoomSwitch(), read(CONSENT, RoomConsent.serializer()) ?: RoomConsent(),
            read(PREFS, RoomPrefs.serializer()) ?: RoomPrefs(), read(EVIDENCE, RoomEvidence.serializer()) ?: RoomEvidence(),
            read(NOTES, RoomNotesKept.serializer()) ?: RoomNotesKept(), read(PLAN, EveningPlan.serializer()),
        )
    }

    /** Nothing of the last profile stays in memory. */
    fun forgetProfile() {
        loaded = false
        _state.value = RoomKept()
    }

    private fun <T> read(key: String, of: KSerializer<T>): T? = runCatching { disk.get(key)?.takeIf { it.isNotBlank() }?.let { json.decodeFromString(of, it) } }.getOrNull()
    private fun <T> write(key: String, of: KSerializer<T>, value: T?) {
        runCatching { disk.put(key, if (value == null) "" else json.encodeToString(of, value)) }
    }

    fun switch(edit: (RoomSwitch) -> RoomSwitch) = change { copy(switch = edit(switch)) }
    fun prefs(edit: (RoomPrefs) -> RoomPrefs) = change { copy(prefs = edit(prefs)) }
    fun evidence(edit: (RoomEvidence) -> RoomEvidence) = change { copy(evidence = edit(evidence)) }
    fun notes(edit: (RoomNotesKept) -> RoomNotesKept) = change { copy(notes = edit(notes)) }
    fun plan(plan: EveningPlan?) = change { copy(plan = plan) }

    /** What was made from something goes with the permission for it. */
    fun consent(edit: (RoomConsent) -> RoomConsent) = change {
        val next = edit(consent)
        copy(
            consent = next,
            evidence = if (next.learn && next.history) evidence else RoomEvidence(),
            // The attempts stay: they hold no title.
            notes = if (next.notes) notes else RoomNotesKept(attempts = notes.attempts),
        )
    }

    /** Everything the feature made, but for the switch and what was allowed. */
    fun clear() = change { RoomKept(switch = switch.copy(last = false, quiet = ""), consent = consent) }

    private fun change(edit: RoomKept.() -> RoomKept) {
        load()
        val was = _state.value
        val now = was.edit()
        if (now == was) return
        _state.value = now
        if (now.switch != was.switch) write(SWITCH, RoomSwitch.serializer(), now.switch)
        if (now.consent != was.consent) write(CONSENT, RoomConsent.serializer(), now.consent)
        if (now.prefs != was.prefs) write(PREFS, RoomPrefs.serializer(), now.prefs)
        if (now.evidence != was.evidence) write(EVIDENCE, RoomEvidence.serializer(), now.evidence)
        if (now.notes != was.notes) write(NOTES, RoomNotesKept.serializer(), now.notes)
        if (now.plan != was.plan) write(PLAN, EveningPlan.serializer(), now.plan)
    }

    companion object {
        private const val SWITCH = "room.v1.switch"
        private const val CONSENT = "room.v1.consent"
        private const val PREFS = "room.v1.prefs"
        private const val EVIDENCE = "room.v1.evidence"
        private const val NOTES = "room.v1.notes"
        private const val PLAN = "room.v1.plan"

        fun ofProfile() = RoomStore(ProfileDisk)
    }
}

internal data class RoomInsight(val short: Int, val of: Int)

/** fork:read-the-room - what may be asked of the evenings that were counted. Pure; tested in RoomStoreTest. */
internal object RoomInsights {
    const val SHORT = 100
    const val DAYS = 30L
    private const val LEAST = 5

    /** The first film of a night counts, and only that one. Without a word about tomorrow's work it is not counted. */
    fun count(kept: RoomEvidence, night: String, minutes: Int?, work: Boolean?): RoomEvidence {
        if (work == null || minutes == null || minutes <= 0 || kept.nights.any { it.night == night }) return kept
        return kept.copy(nights = recent(kept.nights + RoomNight(night, minutes, work), night))
    }

    private fun recent(nights: List<RoomNight>, today: String): List<RoomNight> {
        val from = LocalDate.parse(today).minusDays(DAYS)
        return nights.filter { runCatching { LocalDate.parse(it.night) > from }.getOrDefault(false) }
    }

    /** Four of five evenings at least, five of them or more, within 30 days, and not turned down in that time. */
    fun pattern(kept: RoomKept, today: String): RoomInsight? {
        if (!kept.consent.learn || !kept.consent.history || kept.prefs.shortFilms) return null
        val turned = kept.evidence.dismissed.takeIf { it.isNotEmpty() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (turned != null && turned.plusDays(DAYS) > LocalDate.parse(today)) return null
        val work = recent(kept.evidence.nights, today).filter { it.work }.distinctBy { it.night }
        val short = work.count { it.minutes < SHORT }
        return if (work.size >= LEAST && short * 5 >= work.size * 4) RoomInsight(short, work.size) else null
    }
}
