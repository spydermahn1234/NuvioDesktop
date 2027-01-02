// FORK UI (Spyder): bounded, visited-artist-only refresh; no library-wide crawl.
package com.nuvio.app.features.music.fanart

import co.touchlab.kermit.Logger
import com.nuvio.app.features.music.library.CreditsStorage
import com.nuvio.app.features.music.library.MusicLibraryRepository
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.streams.epochMs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal data class ArtistRefreshTarget(val profile: Int, val name: String, val browseId: String?) {
    val key: String get() = "$profile|${StageWork.artistKey(browseId, name)}"
}
internal data class ArtistRefreshRequest(val target: ArtistRefreshTarget, val own: List<String>, val current: List<String>, val manual: Boolean, val due: Long)
internal enum class ArtistRefreshAdmission { Queued, Already, CoolingDown, Busy }
internal data class ArtistRefreshResult(val added: Int, val answered: Boolean, val musicBrainzBusy: Boolean = false) {
    fun status(): String = when {
        added > 0 -> "Added $added new ${if (added == 1) "picture" else "pictures"}" + if (musicBrainzBusy) " · MusicBrainz busy" else if (!answered) " · partial check" else ""
        musicBrainzBusy -> "Provider busy · MusicBrainz (partial check)"
        answered -> "No new accepted pictures"
        else -> "Some artwork sources unavailable"
    }
}

/** The policy is pure: no jobs/IO, testable with a clock and persistent time inputs. Call under the scheduler lock. */
internal class ArtistRefreshQueue(private val capacity: Int = 4) {
    private val waiting = LinkedHashMap<String, ArtistRefreshRequest>()
    private var running: String? = null
    private var nextBackground = 0L
    companion object {
        const val MANUAL_GAP = 2 * 60_000L
        const val BACKGROUND_GAP = 12 * 60 * 60_000L
        const val BETWEEN_BACKGROUND = 5 * 60_000L
        const val BACKGROUND_GRACE = 60_000L
        fun dueForBackground(now: Long, lastChecked: Long?) = lastChecked != null && now >= lastChecked && now - lastChecked >= BACKGROUND_GAP
    }

    fun add(request: ArtistRefreshRequest, now: Long, lastAttempt: Long?, lastChecked: Long?): ArtistRefreshAdmission {
        val key = request.target.key
        if (running == key) return ArtistRefreshAdmission.Already
        val existing = waiting[key]
        if (existing != null && (!request.manual || existing.manual)) return ArtistRefreshAdmission.Already
        if (request.manual && lastAttempt != null && (now < lastAttempt || now - lastAttempt < MANUAL_GAP)) return ArtistRefreshAdmission.CoolingDown
        if (!request.manual && !dueForBackground(now, lastChecked)) return ArtistRefreshAdmission.CoolingDown
        if (existing == null && waiting.size >= capacity) {
            val dropped = waiting.values.firstOrNull { !it.manual && request.manual } ?: return ArtistRefreshAdmission.Busy
            waiting.remove(dropped.target.key)
        }
        waiting[key] = request
        return ArtistRefreshAdmission.Queued
    }

    fun take(now: Long): ArtistRefreshRequest? {
        if (running != null) return null
        val selected = waiting.values.firstOrNull { it.manual && it.due <= now }
            ?: waiting.values.firstOrNull { !it.manual && maxOf(it.due, nextBackground) <= now }
            ?: return null
        waiting.remove(selected.target.key)
        running = selected.target.key
        if (!selected.manual) nextBackground = now + BETWEEN_BACKGROUND
        return selected
    }
    fun waitMs(now: Long): Long? = waiting.values.minOfOrNull {
        ((if (it.manual) it.due else maxOf(it.due, nextBackground)) - now).coerceAtLeast(1L)
    }
    fun done(target: ArtistRefreshTarget) { if (running == target.key) running = null }
    fun contains(target: ArtistRefreshTarget): Boolean = running == target.key || target.key in waiting
}

internal object ArtistArtworkRefresh {
    private val log = Logger.withTag("ArtistArtworkRefresh")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val queue = ArtistRefreshQueue()
    private val lock = Any()
    private val _status = MutableStateFlow<Map<String,String>>(emptyMap())
    val status = _status.asStateFlow()
    private const val ATTEMPT = "artist-refresh-attempt-v1|"
    private const val CHECKED = "artist-refresh-checked-v1|"

    private fun stamp(prefix: String, key: String) = CreditsStorage.get(prefix + key)?.toLongOrNull()
    private fun stamp(prefix: String, key: String, now: Long) = CreditsStorage.put(prefix + key, now.toString())
    private fun setStatus(target: ArtistRefreshTarget, text: String) {
        _status.update { old -> (old - target.key + (target.key to text)).entries.toList().takeLast(60).associate { it.toPair() } }
    }
    private fun active(target: ArtistRefreshTarget) = target.profile == ProfileRepository.activeProfileId

    init {
        scope.launch {
            while (true) {
                val next = synchronized(lock) { queue.take(epochMs()) }
                if (next == null) {
                    val wait = synchronized(lock) { queue.waitMs(epochMs()) }
                    if (wait == null) wake.receive() else withTimeoutOrNull(wait) { wake.receive() }
                    continue
                }
                val target = next.target
                try {
                    if (!active(target)) { if(next.manual) setStatus(target, "Profile changed") ; continue }
                    stamp(ATTEMPT, target.key, epochMs())
                    stamp(CHECKED, target.key, epochMs())
                    if (next.manual) setStatus(target, "Searching…")
                    val rejected = MusicLibraryRepository.state.value.settings.leftOutPictures
                    val result = StageArts.refresh(target.name, target.browseId, next.own, next.current, rejected, next.manual) { active(target) }
                    if (active(target)) {
                        if (next.manual || _status.value[target.key] == "Searching…") setStatus(target, result.status())
                        log.i { "Artist artwork refresh: ${result.added} new accepted unique pictures, ${if (result.answered) "answered" else "partial/unavailable"}" }
                    } else if (next.manual || _status.value[target.key] == "Searching…") setStatus(target, "Profile changed")
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Throwable) { if (next.manual || _status.value[target.key] == "Searching…") setStatus(target, "Artwork refresh unavailable") }
                finally { synchronized(lock) { queue.done(target) } }
            }
        }
    }

    private fun add(target: ArtistRefreshTarget, own: List<String>, current: List<String>, manual: Boolean): ArtistRefreshAdmission {
        if (!active(target) || target.name.isBlank()) return ArtistRefreshAdmission.Busy
        val now = epochMs()
        val request = ArtistRefreshRequest(target, own, current, manual, now + if (manual) 0L else ArtistRefreshQueue.BACKGROUND_GRACE)
        val answer = synchronized(lock) {
            queue.add(request, now, stamp(ATTEMPT,target.key), stamp(CHECKED,target.key)).also { result ->
                if (manual && result == ArtistRefreshAdmission.Queued) setStatus(target, "Queued…")
                else if (manual && result == ArtistRefreshAdmission.Already && _status.value[target.key] != "Queued…") setStatus(target, "Searching…")
            }
        }
        if (answer == ArtistRefreshAdmission.Queued) wake.trySend(Unit)
        return answer
    }
    fun request(target: ArtistRefreshTarget, own: List<String>, current: List<String>) = add(target, own, current, true)

    /** Called only on a visited/playing artist. First visit establishes the check time, never re-queries immediately. */
    suspend fun observe(target: ArtistRefreshTarget, own: List<String>, current: List<String>): ArtistRefreshAdmission? {
        if (!active(target) || target.name.isBlank()) return null
        val now = epochMs()
        val checked = stamp(CHECKED,target.key)
        if (checked == null) { stamp(CHECKED,target.key, now); return null }
        if (!ArtistRefreshQueue.dueForBackground(now, checked) || synchronized(lock) { queue.contains(target) }) return null
        val rejected = MusicLibraryRepository.state.value.settings.leftOutPictures
        if (ArtistGalleryFingerprints.needsFallback(current, rejected)) return add(target, own, current, false)
        stamp(CHECKED,target.key, now)
        return null
    }
}
