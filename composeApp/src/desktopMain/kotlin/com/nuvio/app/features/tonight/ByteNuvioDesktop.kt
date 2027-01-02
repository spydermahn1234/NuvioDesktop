package com.nuvio.app.features.tonight

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.features.profiles.ProfileRepository
import kotlinx.coroutines.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

@Serializable
internal data class ByteDisk(
    val profile: Int, val identity: String, val target: String = UUID.randomUUID().toString(),
    val since: String = Instant.now().toString(), val options: Set<ByteOption> = emptySet(),
    val pages: List<BytePage> = emptyList(), val seen: Map<String, Long> = emptyMap(),
    val pending: Map<String,String> = emptyMap(), val announced: Boolean = false, val sent: String = "",
    val feedback: List<ByteFeedback> = emptyList(),
    val artistRequests: List<ByteArtistRequest> = emptyList(), val artistPhotos: List<ByteLocalPhoto> = emptyList(),
    val studio: ByteStudio = ByteStudio()
) {
    fun withVote(expectedTarget: String, page: BytePage, vote: ByteVote?): ByteDisk? {
        if (expectedTarget != target || ByteOption.enabled !in options ||
            page.section != ByteSection.discovery || page !in pages) return null
        return copy(feedback = BytePreferences.rate(feedback, page, vote))
    }
}

internal class ByteQueue(
    initial: ByteDisk, private val save: (ByteDisk) -> Unit, private val active: () -> Boolean,
    private val context: (Set<ByteOption>, String) -> JsonObject = ByteMedia::snapshot,
    private val importArtwork: suspend (ByteArtistRequest, List<ByteCuratedPhoto>, List<ByteLocalPhoto>) -> ByteArtistImport = { _, _, _ -> ByteArtistImport(emptyList(), "unavailable") },
    private val control: suspend (JsonObject) -> String
) {
    var disk = initial
        private set
    var studioWakeAttempted = false
        private set
    var studioWakeFailed = false
        private set
    private fun commit(next: ByteDisk) {
        save(next)
        disk = next
    }

    suspend fun sync(api: ByteInbox, owner: Long, share: Boolean, now: Instant = Instant.now()): Int {
        require(ByteOption.enabled in disk.options && active())
        studioWakeAttempted = false
        studioWakeFailed = false
        val today = LocalDate.ofInstant(now, ZoneId.systemDefault())
        val since = maxOf(Instant.parse(disk.since), now.minusSeconds(172800))
        val daily = ByteOption.daily in disk.options && disk.sent != today.toString()
        if (share || daily || !disk.announced) {
            val data = if (share || daily)
                BytePreferences.snapshot(disk.options, disk.feedback, context(disk.options, "context"))
                else JsonObject(emptyMap())
            check(active())
            api.post(ByteWire.SNAPSHOT, buildJsonObject {
                put("target", disk.target)
                put("at", now.toString())
                put("daily", ByteOption.daily in disk.options)
                put("context", data)
            })
            commit(disk.copy(announced = true, sent = if (daily || share) today.toString() else disk.sent))
        }
        fun receipt(id: String, status: String, data: JsonObject? = null) {
            check(active())
            api.post(ByteWire.RECEIPT, buildJsonObject {
                put("target", disk.target)
                put("id", id)
                put("status", status)
                if (data != null) put("context", data)
            })
            commit(disk.copy(pending = disk.pending - id))
        }
        // Post only manually authorized, unexpired queued artist requests for this exact paired target.
        if (ByteOption.artistArtwork in disk.options) {
            for (request in disk.artistRequests.filter { !it.posted && it.pending(now) }.take(ByteArtistGallery.MAX_REQUESTS)) {
                check(active())
                api.post(ByteArtistGallery.REQUEST, request.wire(disk.target, now))
                commit(disk.copy(artistRequests = disk.artistRequests.map {
                    if (it.id == request.id) it.copy(posted = true) else it
                }))
            }
        }
        if (ByteOption.studio in disk.options) {
            for (request in disk.studio.requests.filter { !it.posted && it.live(now) && it.song.valid() }.take(ByteStudio.LIMIT)) {
                check(active())
                api.post(ByteStudio.REQUEST, request.wire(disk.target, now))
                commit(disk.copy(studio = disk.studio.copy(requests = disk.studio.requests.map {
                    if (it.id == request.id) it.copy(posted = true) else it
                })))
                // Persist the actual request before signalling Byte. A wake failure must
                // never repost the request or prevent the existing bridge from accepting a reply.
                if (active()) {
                    studioWakeAttempted = true
                    val woke = try {
                        api.wakeStudio(disk.target, request.id, active)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        false
                    }
                    studioWakeFailed = studioWakeFailed || !woke
                }
            }
        }
        // Never persist outgoing context payloads. A failed read needs a fresh request.
        disk.pending.forEach { (id,status) -> receipt(id, status) }
        var count = 0
        for (comment in api.comments(since)) {
            check(active())
            val cmd = ByteWire.parse(comment, owner, disk.target, now, since) ?: continue
            val id = cmd.str("id")
            if (id in disk.seen) continue
            val seen = disk.seen.filterValues { it >= since.epochSecond } + (id to now.epochSecond)
            val type = cmd.str("type")
            var studio = disk.studio
            var pages = disk.pages
            var data: JsonObject? = null
            val status = when {
                type == ByteStudio.ACTION -> {
                    if (ByteOption.studio !in disk.options) "disabled"
                    else disk.studio.accept(cmd, now)?.let { studio = it; "applied" } ?: "invalid"
                }
                type == ByteArtistGallery.ACTION -> {
                    val response = ByteArtistGallery.reply(cmd, disk.artistRequests, now)
                    if (ByteOption.artistArtwork !in disk.options) "disabled"
                    else if (response == null) "invalid"
                    else {
                        val (request, photos) = response
                        val result = importArtwork(request, photos, disk.artistPhotos)
                        check(active())
                        val kept = (disk.artistPhotos + result.photos.filter { it.artist == request.artist })
                            .distinctBy { it.artist.channel to it.localUri }.take(ByteArtistGallery.MAX_TOTAL)
                        // Commit the request completion and receipt marker together, before posting any acknowledgement.
                        commit(disk.copy(artistPhotos = kept, artistRequests = disk.artistRequests.map {
                            if (it.id == request.id) it.copy(result = result.result) else it
                        }, seen = seen, pending = disk.pending + (id to result.result)))
                        receipt(id, result.result)
                        count++
                        continue
                    }
                }
                type.endsWith(".set") -> runCatching {
                    pages = ByteWire.merge(pages, ByteWire.pages(cmd, today), today)
                    "applied"
                }.getOrDefault("invalid")
                type.endsWith(".read") -> {
                    data = context(disk.options, type.split('.')[1]).takeIf { it.isNotEmpty() }
                    if (data == null) "disabled" else "applied"
                }
                ByteOption.playback !in disk.options -> "disabled"
                else -> {
                    // A crash after a skip must not skip a second time on restart.
                    commit(disk.copy(seen = seen, pending = disk.pending + (id to "uncertain")))
                    control(cmd)
                }
            }
            val retry = if (data != null) "read_again" else status
            commit(disk.copy(seen = seen, studio = studio, pages = pages, pending = disk.pending + (id to retry)))
            receipt(id, status, data)
            count++
        }
        return count
    }
}

// The old five-minute cadence would hide an instant reply. Poll more frequently
// only for a short window after a manually posted Studio request; then back off.
internal object ByteStudioPoll {
    const val FAST_WINDOW_MS = 120_000L
    fun delayMs(fastUntil: Long, now: Long, pending: Boolean, playback: Boolean): Long =
        if (pending && now < fastUntil) 10_000L else if (playback) 45_000L else 300_000L
}

internal object ByteDesktop {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val locked = AtomicBoolean()
    private val state = ByteNuvio.state
    private val file by lazy { DesktopStorage.accountDir.resolve("byte-v1.json") }
    private var disk: ByteDisk? = null
    private var github: ByteGithub? = null
    private var next = 0L
    private var studioFastUntil = 0L
    private var loaded = false

    private fun save(value: ByteDisk) {
        Files.createDirectories(file.parent)
        val tmp = Files.createTempFile(file.parent, "byte", ".tmp")
        try {
            Files.writeString(tmp, Json.encodeToString(ByteDisk.serializer(), value))
            Files.move(tmp, file, ATOMIC_MOVE, REPLACE_EXISTING)
        } finally { Files.deleteIfExists(tmp) }
        disk = value
    }

    private fun visiblePhotos(d: ByteDisk): List<ByteLocalPhoto> =
        if (ByteOption.artistArtwork !in d.options || !ready(d)) emptyList()
        else d.artistPhotos.filter {
            ByteArtistGallery.validStoredPhoto(it) &&
                ByteArtistDownloads.owned(DesktopStorage.accountDir.resolve("byte-artist-art"), d.target, it.localUri)
        }

    private fun ready(d: ByteDisk): Boolean {
        val p = ProfileRepository.state.value.activeProfile ?: return false
        return p.profileIndex == d.profile && ProfileRepository.activeProfileId == d.profile && p.id == d.identity
    }

    fun start() {
        ByteNuvio.toggle = { run(option = it) }
        ByteNuvio.sync = { run(manual = true, share = it) }
        ByteNuvio.tune = ByteMedia::tune
        ByteNuvio.rate = ::rate
        ByteNuvio.requestStudio = ::requestStudio
        ByteNuvio.requestArtist = ::requestArtist
        ByteNuvio.importPersonalArtwork = ::choosePersonalArtwork
        scope.launch {
            while (isActive) {
                run()
                delay(5000)
            }
        }
    }

    // Accept only a currently displayed discovery pick for the paired target and profile.
    // A vote never triggers a network request; the existing snapshot choices govern sharing.
    private fun rate(target: String, page: BytePage, vote: ByteVote?): Boolean {
        if (!locked.compareAndSet(false, true)) return false
        val d = disk
        val updated = d?.takeIf(::ready)?.let { runCatching { it.withVote(target, page, vote) }.getOrNull() }
        if (d == null || updated == null) {
            locked.set(false)
            return false
        }
        scope.launch {
            try {
                if (!ready(d)) return@launch
                save(updated)
                state.value = if (ready(updated)) state.value.copy(
                    feedback = updated.feedback,
                    status = if (ByteOption.feedback in updated.options) "Feedback saved · next snapshot"
                        else "Feedback saved on this PC"
                ) else ByteView()
            } catch (e: Exception) {
                if (ready(d)) state.value = state.value.copy(status = "Couldn't save feedback · try again")
            } finally {
                locked.set(false)
            }
        }
        return true
    }

    private fun requestStudio(target: String, song: StudioSong): Boolean {
        if (!locked.compareAndSet(false, true)) return false
        val d = disk
        val updated = d?.takeIf { ready(it) && it.target == target &&
            it.options.containsAll(setOf(ByteOption.enabled, ByteOption.studio)) }
            ?.studio?.enqueue(song, UUID.randomUUID().toString(), Instant.now())
        if (d == null || updated == null) { locked.set(false); return false }
        scope.launch {
            try {
                if (!ready(d)) return@launch
                save(d.copy(studio = updated))
                if (ready(d)) state.value = state.value.copy(studio = updated)
                next = 0
            } catch (_: Exception) {
                if (ready(d)) state.value = state.value.copy(status = "Could not save Studio request")
                return@launch
            } finally {
                locked.set(false)
            }
            run(manual = true)
        }
        return true
    }

    // OS file picker stays local and is never invoked by a remote command.
    private val choosingArtwork = AtomicBoolean()
    private fun choosePersonalArtwork(target: String, artist: ByteArtistIdentity) {
        if (!choosingArtwork.compareAndSet(false, true)) return
        java.awt.EventQueue.invokeLater {
            try {
                val current = state.value
                if (current.target != target || !artist.valid() ||
                    !current.options.containsAll(setOf(ByteOption.enabled, ByteOption.artistArtwork))) return@invokeLater
                val parent = java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow
                val confirm = javax.swing.JOptionPane.showConfirmDialog(parent,
                    "Select photos you have permission to use for ${artist.name}. The photos stay on this PC.",
                    "Add personal artist artwork", javax.swing.JOptionPane.OK_CANCEL_OPTION)
                if (confirm != javax.swing.JOptionPane.OK_OPTION) return@invokeLater
                val chooser = javax.swing.JFileChooser().apply {
                    dialogTitle = "Add photos of ${artist.name}"
                    isMultiSelectionEnabled = true
                    fileSelectionMode = javax.swing.JFileChooser.FILES_ONLY
                    fileFilter = javax.swing.filechooser.FileNameExtensionFilter("JPEG / PNG images", "jpg", "jpeg", "png")
                    isAcceptAllFileFilterUsed = false
                }
                if (chooser.showOpenDialog(parent) != javax.swing.JFileChooser.APPROVE_OPTION) return@invokeLater
                val paths = chooser.selectedFiles.map { it.toPath() }.take(ByteArtistGallery.MAX_PHOTOS)
                if (paths.isEmpty()) return@invokeLater
                if (!locked.compareAndSet(false, true)) {
                    javax.swing.JOptionPane.showMessageDialog(parent, "Byte is syncing. Please try again shortly.")
                    return@invokeLater
                }
                scope.launch {
                    val d = disk
                    try {
                        if (d == null || !ready(d) || d.target != target ||
                            !d.options.containsAll(setOf(ByteOption.enabled, ByteOption.artistArtwork))) return@launch
                        val result = ByteArtistDownloads.importPersonal(DesktopStorage.accountDir.resolve("byte-artist-art"),
                            target, artist, paths, d.artistPhotos, { ready(d) })
                        if (!ready(d)) return@launch
                        val updated = d.copy(artistPhotos = (d.artistPhotos + result.photos)
                            .distinctBy { it.artist.channel to it.localUri }.take(ByteArtistGallery.MAX_TOTAL))
                        save(updated)
                        state.value = state.value.copy(artistPhotos = visiblePhotos(updated))
                        val message = when {
                            result.photos.isNotEmpty() -> "Added ${result.photos.size} artist photos"
                            result.result == "gallery_full" -> "Artist gallery is full"
                            else -> "No new photos passed the image quality checks"
                        }
                        withContext(Dispatchers.Main) { com.nuvio.app.core.ui.NuvioToastController.show(message) }
                    } catch (_: Exception) {
                        withContext(Dispatchers.Main) { com.nuvio.app.core.ui.NuvioToastController.show("Could not import artist photos") }
                    } finally { locked.set(false) }
                }
            } finally { choosingArtwork.set(false) }
        }
    }

    private fun requestArtist(target: String, artist: ByteArtistIdentity): Boolean {
        if (!locked.compareAndSet(false, true)) return false
        val d = disk
        val queued = d?.takeIf { ready(it) && it.target == target &&
            it.options.containsAll(setOf(ByteOption.enabled, ByteOption.artistArtwork)) }?.let {
            ByteArtistGallery.enqueue(it.artistRequests, artist, UUID.randomUUID().toString(), Instant.now())
        }
        if (d == null || queued == null) { locked.set(false); return false }
        scope.launch {
            try {
                if (!ready(d)) return@launch
                save(d.copy(artistRequests = queued))
                if (ready(d)) state.value = state.value.copy(artistRequests = queued)
                next = 0
            } catch (_: Exception) {
                if (ready(d)) state.value = state.value.copy(status = "Could not save artist request")
            } finally {
                locked.set(false)
            }
            // This is a request, not a model call. The ordinary bridge transports it.
            run(manual = true)
        }
        return true
    }

    private fun run(option: ByteOption? = null, manual: Boolean = false, share: Boolean = false) {
        if (!locked.compareAndSet(false, true)) return
        scope.launch {
            try {
                if (!loaded) {
                    if (Files.exists(file)) disk = Json.decodeFromString(ByteDisk.serializer(), Files.readString(file))
                    loaded = true
                }
                val p = ProfileRepository.state.value.activeProfile
                val old = disk
                if (p == null || (old != null && !ready(old))) {
                    state.value = ByteView(status = "Open the paired profile to use Byte")
                    return@launch
                }
                if (option != null) {
                    val requested = state.value.profile
                    if (requested != p.profileIndex) return@launch
                    if (option == ByteOption.enabled && old != null) {
                        Files.deleteIfExists(file)
                        github = null
                        studioFastUntil = 0L
                        disk = null
                        state.value = ByteView(profile = requested)
                        return@launch
                    }
                    if (old == null && option != ByteOption.enabled) return@launch
                    val d = old ?: ByteDisk(requested, p.id)
                    val flags = if (option in d.options) d.options - option else d.options + option
                    save(d.copy(options = flags, announced = d.announced && option != ByteOption.daily,
                        sent = if (option == ByteOption.studio) d.sent else "",
                        studio = if (ByteOption.studio in flags) d.studio else ByteStudio(),
                        artistRequests = if (ByteOption.artistArtwork in flags) d.artistRequests else emptyList(),
                        artistPhotos = if (ByteOption.artistArtwork in flags) d.artistPhotos else emptyList()))
                    next = 0
                }
                val d = disk
                if (d == null) {
                    state.value = ByteView(profile = p.profileIndex)
                    return@launch
                }
                val previous = state.value
                state.value = ByteView(d.profile, d.options, d.pages,
                    if (previous.options.isEmpty()) "Waiting for sync" else previous.status,
                    identity = d.identity, target = d.target, feedback = d.feedback,
                    artistRequests = d.artistRequests, artistPhotos = visiblePhotos(d), studio = d.studio)
                if (!manual && System.currentTimeMillis() < next) return@launch
                state.value = state.value.copy(busy = true)
                next = System.currentTimeMillis() + 300000
                val path = Path.of(System.getProperty("user.home"), ".nuvio-byte")
                if (!Files.exists(path)) github = null
                val api = github ?: ByteGithub.connect().also { github = it }
                val queue = ByteQueue(d, ::save, { ready(d) },
                    importArtwork = { request, photos, old ->
                        ByteArtistDownloads.importPhotos(DesktopStorage.accountDir.resolve("byte-artist-art"), d.target,
                            request, photos, old, { ready(d) && ByteOption.artistArtwork in (disk?.options ?: emptySet()) })
                    }) { command ->
                    withContext(Dispatchers.Main) {
                        if (ready(d) && Instant.now() < Instant.parse(command.str("expires"))) ByteMedia.control(command)
                        else "expired"
                    }
                }
                val count = queue.sync(api, api.verify(), share)
                val time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
                val checkedAt = System.currentTimeMillis()
                if (queue.studioWakeAttempted) studioFastUntil = checkedAt + ByteStudioPoll.FAST_WINDOW_MS
                val waiting = ByteOption.studio in queue.disk.options &&
                    queue.disk.studio.requests.any { it.posted && it.live(Instant.now()) }
                if (!waiting) studioFastUntil = 0L
                next = checkedAt + ByteStudioPoll.delayMs(studioFastUntil, checkedAt, waiting, ByteOption.playback in d.options)
                val status = if (queue.studioWakeFailed && waiting) "Direction queued · instant wake unavailable"
                    else "Synced $time · $count new"
                state.value = if (ready(d)) state.value.copy(status = status, pages = queue.disk.pages,
                    artistRequests = queue.disk.artistRequests, artistPhotos = visiblePhotos(queue.disk), studio = queue.disk.studio) else ByteView()
            } catch (e: Exception) {
                github = null
                state.value = state.value.copy(status = (e as? ByteProblem)?.reason ?: "Sync failed · check connection or local storage")
            } finally {
                state.value = state.value.copy(busy = false)
                locked.set(false)
            }
        }
    }
}
