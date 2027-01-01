// FORK UI (Spyder): explicit, reversible local approval; not another AI caller.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.features.profiles.ProfileRepository

/** No song, photo, lyrics, AI response or account credential in the learned data. */
internal object StageCoachRules {
    const val LIMIT = 24
    enum class FrameHint { Hold, Wider, Closer, Left, Right }
    data class Lesson(val beat: StageCinema.Beat, val anchor: StageQuality.Anchor?, val frame: FrameHint?)
    // Outcomes store only generic effect labels; scene indices are transient deduplication keys.
    data class Outcome(val act: FanartDirector.Act, val rendered: Boolean)
    data class Evidence(val scene: Int, val outcome: Outcome)
    private val worlds = setOf(FanartDirector.Act.Gallery, FanartDirector.Act.TypeArchitecture, FanartDirector.Act.DoubleExposure)
    const val OUTCOME_LIMIT = 36
    fun evidence(book: StageWorldDelivery.Book, scenes: List<FanartShowRules.Scene>): List<Evidence> {
        val accepted = book.shown.mapNotNull { (act, ms) ->
            val i = scenes.indexOfFirst { it.inMs == ms }
            if (act in worlds && i >= 0) Evidence(i, Outcome(act, true)) else null
        }
        val declined = book.misses.mapNotNull { miss ->
            val slot = miss.slot
            val quality = when (miss.reason) {
                StageWorldDelivery.Reason.UnsafeArt, StageWorldDelivery.Reason.UnsafeGeometry -> slot.phase.ordinal < StageWorldDelivery.Phase.Composed.ordinal
                StageWorldDelivery.Reason.RenderVeto -> slot.phase == StageWorldDelivery.Phase.Composed
                else -> false
            }
            if (quality && slot.scene in scenes.indices && slot.act in worlds &&
                accepted.none { it.scene == slot.scene && it.outcome.act == slot.act }) Evidence(slot.scene, Outcome(slot.act, false)) else null
        }
        return accepted + declined
    }
    fun eligible(signal: Evidence) = signal.scene >= 0 && signal.outcome.act in worlds
    data class History(val lessons: List<Lesson> = emptyList(), val outcomes: List<Outcome> = emptyList()) {
        val observations get() = outcomes.size
        fun rank(act: FanartDirector.Act): Int {
            val samples = outcomes.filter { it.act == act }
            if (samples.size < 3) return 0
            return (samples.count { it.rendered } * 2 - samples.size) * 100 / (samples.size + 3)
        }
        fun observe(new: List<Outcome>) = copy(outcomes = (outcomes + new.filter { it.act in worlds }).takeLast(OUTCOME_LIMIT))
        val count get() = lessons.size
        fun anchor(beat: StageCinema.Beat) = lessons.lastOrNull { it.beat == beat && it.anchor != null }?.anchor
        fun frame(beat: StageCinema.Beat) = lessons.lastOrNull { it.beat == beat && it.frame != null }?.frame
        fun teach(lesson: Lesson): History {
            // Reapproving a cached review, or another identical recommendation, changes no weight.
            if ((lesson.anchor == null || anchor(lesson.beat) == lesson.anchor) &&
                (lesson.frame == null || frame(lesson.beat) == lesson.frame)) return this
            return copy(lessons = (lessons + lesson).takeLast(LIMIT))
        }
        fun undo() = copy(lessons = lessons.dropLast(1))
    }
    fun frameHint(current: PictureFrame, proposed: PictureFrame): FrameHint = when {
        proposed.scale < current.scale - .015f -> FrameHint.Wider
        proposed.x < current.x - 16f -> FrameHint.Left
        proposed.x > current.x + 16f -> FrameHint.Right
        proposed.scale > current.scale + .015f -> FrameHint.Closer
        else -> FrameHint.Hold
    }

    /** A lesson is possible only from one of the original locally cleared, validated review choices. */
    fun lesson(shot: StageAiReviewRules.Shot, answer: StageAiReviewRules.Advice): Lesson? {
        val chosen = shot.choices.singleOrNull { it == answer.winner && it.grade.clear } ?: return null
        if (answer.rating !in 1..5) return null
        val anchor = chosen.popup?.takeIf { shot.popupAllowed && it.grade.clear }?.anchor
        if (chosen.popup != null && anchor == null) return null
        // A locked composition never teaches a camera preference. Its verified trivia placement may still teach.
        val frame = if (shot.reserved || shot.lead != null) null else frameHint(shot.current, chosen.frame)
        if (anchor == null && frame == null) return null
        return Lesson(shot.beat, anchor, frame)
    }

    /** Local suggestion for the next review, not a camera command. No new AI prompt. */
    fun suggest(history: History, shot: StageAiReviewRules.Shot): StageAiReviewRules.Choice? {
        val anchor = history.anchor(shot.beat).takeIf { shot.popupAllowed }
        val frame = history.frame(shot.beat).takeUnless { shot.reserved || shot.lead != null }
        if (anchor == null && frame == null) return null
        fun affinity(c: StageAiReviewRules.Choice): Int =
            (if (anchor != null && c.popup?.let { it.anchor == anchor && it.grade.clear } == true) 2 else 0) +
                (if (frame != null && frameHint(shot.current, c.frame) == frame) 1 else 0)
        return shot.choices.filter {
            it.grade.clear && (it.popup == null || shot.popupAllowed && it.popup.grade.clear)
        }.maxWithOrNull(compareBy<StageAiReviewRules.Choice> { affinity(it) }.thenBy { it.grade.score })
            ?.takeIf { affinity(it) > 0 }
    }

    fun encode(history: History): String = "v2|" + history.lessons.takeLast(LIMIT).joinToString("|") {
        "${it.beat.name},${it.anchor?.name ?: "-"},${it.frame?.name ?: "-"}"
    } + ";" + history.outcomes.filter { it.act in worlds }.takeLast(OUTCOME_LIMIT).joinToString("|") {
        "${it.act.name},${if (it.rendered) "1" else "0"}"
    }

    fun decode(raw: String?): History {
        if (raw == null || raw.length > 4096) return History()
        val fields = when {
            raw.startsWith("v1|") -> listOf(raw.removePrefix("v1|"), "")
            raw.startsWith("v2|") -> raw.removePrefix("v2|").split(';').takeIf { it.size == 2 } ?: return History()
            else -> return History()
        }
        val rows = fields[0].split('|')
        if (rows.size > LIMIT) return History()
        val lessons = rows.mapNotNull {
            val parts = it.split(',')
            if (parts.size != 3) return@mapNotNull null
            val beat = StageCinema.Beat.entries.firstOrNull { b -> b.name == parts[0] } ?: return@mapNotNull null
            val anchor = StageQuality.Anchor.entries.firstOrNull { a -> a.name == parts[1] }
            val frame = FrameHint.entries.firstOrNull { f -> f.name == parts[2] }
            if ((parts[1] != "-" && anchor == null) || (parts[2] != "-" && frame == null) || (anchor == null && frame == null)) return@mapNotNull null
            Lesson(beat, anchor, frame)
        }
        val outcomeRows = fields[1].split('|')
        val outcomes = if (outcomeRows.size > OUTCOME_LIMIT) emptyList() else outcomeRows.mapNotNull { row ->
            val bits = row.split(',')
            if (bits.size != 2 || bits[1] !in setOf("0", "1")) return@mapNotNull null
            val act = worlds.firstOrNull { it.name == bits[0] } ?: return@mapNotNull null
            Outcome(act, bits[1] == "1")
        }
        return History(lessons, outcomes)
    }
}

/** Per local Nuvio account/profile, not per ChatGPT API identity; never part of the sync payload. */
internal data class StageCoachOwner(val account: String, val profile: String) {
    val key: String get() = "v1|${account.length}:$account|${profile.length}:$profile"
    companion object {
        fun current(): StageCoachOwner? {
            val auth = AuthRepository.state.value as? AuthState.Authenticated ?: return null
            if (auth.userId.isBlank()) return null
            val p = ProfileRepository.state.value.activeProfile
                ?.takeIf { it.userId == auth.userId && it.profileIndex == ProfileRepository.activeProfileId } ?: return null
            // Cloud profiles have an immutable ID. Local anonymous profiles have no server ID and
            // are isolated by their unique anonymous account slot. Never use an unverified cloud index.
            val stable = p.id.takeIf { it.isNotBlank() } ?: if (auth.isAnonymous) "local-${p.profileIndex}" else return null
            return StageCoachOwner(auth.userId, stable)
        }
    }
}

internal interface StageCoachStore {
    fun load(owner: StageCoachOwner): String?
    /** True only when the local store has durably kept the value. */
    fun save(owner: StageCoachOwner, value: String): Boolean
}

internal expect object StageCoachStorage : StageCoachStore {
    override fun load(owner: StageCoachOwner): String?
    override fun save(owner: StageCoachOwner, value: String): Boolean
}

internal class StageCoachRepository(private val store: StageCoachStore = StageCoachStorage) {
    private data class TrackKey(val owner: StageCoachOwner, val loadId: Long, val song: String)
    private data class Track(val history: StageCoachRules.History, val observed: MutableSet<StageCoachRules.Evidence> = mutableSetOf(), var blocked: Boolean = false)
    private val tracks = LinkedHashMap<TrackKey, Track>()

    /** Stable for this playback even if Stage is closed and reopened. Never invalidated by coaching edits. */
    fun forTrack(owner: StageCoachOwner, loadId: Long, song: String): StageCoachRules.History = synchronized(this) {
        val key = TrackKey(owner, loadId, song)
        tracks[key]?.let { return@synchronized it.history }
        val kept = StageCoachRules.decode(store.load(owner))
        tracks[key] = Track(kept)
        while (tracks.size > 16) tracks.remove(tracks.keys.first())
        kept
    }

    fun load(owner: StageCoachOwner) = synchronized(this) { StageCoachRules.decode(store.load(owner)) }
    /** Bounded playback-local deduplication, including reopen and seeks. */
    fun observe(owner: StageCoachOwner, loadId: Long, song: String, signals: List<StageCoachRules.Evidence>, wanted: () -> Boolean): StageCoachRules.History? = synchronized(this) {
        if (!wanted()) return@synchronized null
        val track = tracks[TrackKey(owner, loadId, song)] ?: return@synchronized null
        if (track.blocked) return@synchronized null
        val fresh = mutableListOf<StageCoachRules.Evidence>()
        for (signal in signals.filter(StageCoachRules::eligible)) {
            val seen = track.observed + fresh
            if (seen.any { it.scene == signal.scene && it.outcome.act == signal.outcome.act }) continue
            val limit = if (signal.outcome.rendered) 1 else StageWorldDelivery.MAX_TRIES
            if (seen.count { it.outcome == signal.outcome } >= limit) continue
            fresh += signal
        }
        val before = StageCoachRules.decode(store.load(owner))
        if (!wanted()) return@synchronized null
        if (fresh.isEmpty()) return@synchronized before
        val after = before.observe(fresh.map { it.outcome })
        if (after != before && !store.save(owner, StageCoachRules.encode(after))) return@synchronized null
        track.observed.addAll(fresh)
        after
    }
    /** Reset blocks this playback's ledger from refilling the cleared data. */
    fun reset(owner: StageCoachOwner, wanted: () -> Boolean): StageCoachRules.History? = synchronized(this) {
        if (!wanted()) return@synchronized null
        val empty = StageCoachRules.History()
        if (!store.save(owner, StageCoachRules.encode(empty))) return@synchronized null
        tracks.filterKeys { it.owner == owner }.values.forEach { it.blocked = true }
        empty
    }


    /** Local indices may be reused after deletion; remove that index's lessons on the delete path. */
    fun removeAnonymousProfile(account: String, index: Int) = synchronized(this) {
        val owner = StageCoachOwner(account, "local-$index")
        tracks.keys.removeAll { it.owner == owner }
        store.save(owner, StageCoachRules.encode(StageCoachRules.History()))
    }

    /** The owner and approval must still be current immediately before the write. */
    fun change(owner: StageCoachOwner, wanted: () -> Boolean, transform: (StageCoachRules.History) -> StageCoachRules.History): StageCoachRules.History? = synchronized(this) {
        if (!wanted()) return@synchronized null
        val before = StageCoachRules.decode(store.load(owner))
        val next = transform(before)
        if (!wanted()) return@synchronized null
        if (next != before && !store.save(owner, StageCoachRules.encode(next))) return@synchronized null
        next
    }
}

internal val stageCoachRepository = StageCoachRepository()
