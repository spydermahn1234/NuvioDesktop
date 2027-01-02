// fork:byte - desktop-only, bounded photo fetch; a remote command cannot give the image loader a URL.
package com.nuvio.app.features.tonight

import com.nuvio.app.features.music.fanart.ArtistGalleryFingerprints
import com.nuvio.app.features.music.fanart.ArtistArtworkTier
import com.nuvio.app.features.music.fanart.artistArtworkTier
import com.nuvio.app.features.music.fanart.StageArts
import com.nuvio.app.features.music.library.MusicLibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.time.Instant
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import javax.net.ssl.HttpsURLConnection

internal object ByteArtistDownloads {
    private const val MAX_BYTES = 12 * 1024 * 1024
    private const val MAX_PIXELS = 32_000_000L
    private val targetId = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

    // Validate every resolved address even for our fixed public hosts. No special-use IPv4/IPv6 or local networks.
    internal fun publicAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress ||
            address.isSiteLocalAddress || address.isMulticastAddress) return false
        val b = address.address.map { it.toInt() and 255 }
        return if (b.size == 4) {
            b[0] !in setOf(0,10,127) && b[0] < 224 &&
                !(b[0] == 100 && b[1] in 64..127) && !(b[0] == 169 && b[1] == 254) &&
                !(b[0] == 172 && b[1] in 16..31) &&
                !(b[0] == 192 && b[1] in setOf(0,168)) &&
                !(b[0] == 198 && b[1] in setOf(18,19,51)) &&
                !(b[0] == 203 && b[1] == 0)
        } else b.size == 16 && b[0] in 0x20..0x3f && !(b[0] == 0x20 && b[1] == 1 && b[2] == 0x0d && b[3] == 0xb8)
    }

    private fun fetch(uri: URI): ByteArray {
        require(ByteArtistGallery.imageUri(uri.toString()) == uri)
        val resolved = InetAddress.getAllByName(uri.host)
        require(resolved.isNotEmpty() && resolved.all(::publicAddress))
        val http = uri.toURL().openConnection(java.net.Proxy.NO_PROXY) as HttpsURLConnection
        try {
            http.instanceFollowRedirects = false
            http.useCaches = false
            http.connectTimeout = 4000
            http.readTimeout = 5000
            http.setRequestProperty("User-Agent", "Nuvio-Byte-ArtistArtwork/1.0")
            http.setRequestProperty("Accept", "image/jpeg,image/png")
            require(http.responseCode == 200) // never follow a redirect, not even to another allowed host
            require(http.contentType?.substringBefore(';')?.trim()?.lowercase() in setOf("image/jpeg", "image/png"))
            require(http.contentLengthLong <= MAX_BYTES)
            val bytes = ByteArrayOutputStream()
            val deadline = System.nanoTime() + 10_000_000_000L
            http.inputStream.use { input ->
                val buffer = ByteArray(16_384)
                while (true) {
                    require(System.nanoTime() < deadline)
                    val read = input.read(buffer)
                    if (read < 0) break
                    require(bytes.size() + read <= MAX_BYTES)
                    bytes.write(buffer, 0, read)
                }
            }
            return bytes.toByteArray()
        } finally { http.disconnect() }
    }

    // Confirm raster magic, check dimensions before decoding, then re-encode to a clean JPEG without embedded metadata.
    internal fun clean(bytes: ByteArray, personal: Boolean = false): ByteArray {
        require(bytes.size in 8..MAX_BYTES)
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)
        val jpeg = bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte() && bytes[2] == 0xff.toByte()
        require(jpeg || bytes.copyOfRange(0, 8).contentEquals(png))
        val image = ImageIO.createImageInputStream(ByteArrayInputStream(bytes)).use { stream ->
            require(stream != null)
            val reader = ImageIO.getImageReaders(stream).asSequence().firstOrNull() ?: error("Not a raster image")
            try {
                require(reader.formatName.lowercase() in setOf("jpeg", "jpg", "png"))
                reader.setInput(stream, true, true)
                val w = reader.getWidth(0); val h = reader.getHeight(0)
                require(w in 1..10000 && h in 1..10000 && w.toLong() * h <= MAX_PIXELS)
                // Native source dimensions, before any decoder can enlarge a thumbnail.
                val ratio = w.toFloat() / h
                val full = artistArtworkTier(w,h) in setOf(ArtistArtworkTier.Full, ArtistArtworkTier.FullPortrait)
                // Explicitly chosen originals may be near-HD; never relax automatic source checks.
                val personalSize = personal && ((w >= 960 && h >= 540 && ratio in 1.45f..2.4f) ||
                    (w >= 900 && h >= 1100 && ratio in .65f..0.9f) ||
                    (w >= 1000 && h >= 1000 && ratio in .9f..1.1f))
                require(full || personalSize)
                reader.read(0)
            } finally { reader.dispose() }
        }
        val scale = (2560.0 / maxOf(image.width, image.height)).coerceAtMost(1.0)
        val raster = BufferedImage((image.width * scale).toInt().coerceAtLeast(1),
            (image.height * scale).toInt().coerceAtLeast(1), BufferedImage.TYPE_INT_RGB)
        raster.createGraphics().let { graphics ->
            try {
                graphics.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC)
                graphics.drawImage(image, 0, 0, raster.width, raster.height, null)
            } finally { graphics.dispose(); image.flush() }
        }
        val out = ByteArrayOutputStream()
        val writer = ImageIO.getImageWritersByFormatName("jpeg").asSequence().firstOrNull() ?: error("No JPEG writer")
        try {
            ImageIO.createImageOutputStream(out).use { sink ->
                writer.output = sink
                val params = writer.defaultWriteParam
                params.compressionMode = ImageWriteParam.MODE_EXPLICIT
                params.compressionQuality = .94f
                writer.write(null, javax.imageio.IIOImage(raster, null, null), params)
            }
        } finally { writer.dispose(); raster.flush() }
        return out.toByteArray().also { require(it.size in 1..MAX_BYTES) }
    }

    private fun cache(root: Path, target: String, bytes: ByteArray): Pair<URI, Boolean> {
        require(targetId.matches(target))
        val directory = root.resolve(target)
        Files.createDirectories(directory)
        require(!Files.isSymbolicLink(root) && !Files.isSymbolicLink(directory))
        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
        val file = directory.resolve("$sha.jpg")
        require(!Files.isSymbolicLink(file))
        if (Files.isRegularFile(file)) return file.toUri() to false
        // Existing accepted files are never evicted. The cap also bounds orphaned files after a crash.
        Files.list(directory).use { files ->
            val owned = files.filter { it.fileName.toString().matches(Regex("[0-9a-f]{64}\\.jpg")) &&
                Files.isRegularFile(it, java.nio.file.LinkOption.NOFOLLOW_LINKS) }.toList()
            require(owned.size < 128 && owned.sumOf { Files.size(it) } + bytes.size <= 256L * 1024 * 1024)
        }
        run {
            val tmp = Files.createTempFile(directory, "photo-", ".tmp")
            try {
                Files.write(tmp, bytes)
                Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } finally { Files.deleteIfExists(tmp) }
        }
        return file.toUri() to true
    }

    /** Recheck local manifest URIs before publishing them after restart. No remote-supplied or external path reaches Coil. */
    fun owned(root: Path, target: String, uri: String): Boolean = runCatching {
        require(targetId.matches(target))
        val u = URI(uri)
        require(u.scheme == "file" && u.host == null && u.rawAuthority == null && u.query == null && u.fragment == null)
        val directory = root.resolve(target).toAbsolutePath().normalize()
        val path = Path.of(u).toAbsolutePath().normalize()
        path.parent == directory && path.fileName.toString().matches(Regex("[0-9a-f]{64}\\.jpg")) &&
            !Files.isSymbolicLink(root) && !Files.isSymbolicLink(directory) &&
            Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)
    }.getOrDefault(false)

    /** The local chooser is the only caller. No file path is accepted from the Byte wire. */
    suspend fun importPersonal(root: Path, target: String, artist: ByteArtistIdentity, files: List<Path>,
                               previous: List<ByteLocalPhoto>, active: () -> Boolean,
                               knownPictures: () -> List<String> = { StageArts.known(artist.name, artist.channel).orEmpty() },
                               rejectedPictures: () -> Set<String> = { MusicLibraryRepository.state.value.settings.leftOutPictures },
                               checkPhoto: suspend (String) -> Boolean = { true },
                               admit: suspend (List<String>, List<String>, Set<String>) -> List<String> = { existing, candidates, rejected ->
                                   ArtistGalleryFingerprints.acceptedNew(existing, candidates, rejected)
                               }): ByteArtistImport = withContext(Dispatchers.IO) {
        if (!active() || !targetId.matches(target) || !artist.valid())
            return@withContext ByteArtistImport(emptyList(), "unavailable")
        val old = previous.filter { it.artist.channel == artist.channel }
        val room = minOf(ByteArtistGallery.MAX_PHOTOS - old.size, ByteArtistGallery.MAX_TOTAL - previous.size)
        if (room <= 0) return@withContext ByteArtistImport(emptyList(), "gallery_full")
        val existing = knownPictures() + old.map { it.localUri }
        val fresh = LinkedHashSet<URI>()
        val candidates = ArrayList<ByteLocalPhoto>()
        var partial = false
        var kept = emptyList<ByteLocalPhoto>()
        try {
            for (path in files.distinct().take(ByteArtistGallery.MAX_PHOTOS)) {
                ensureActive()
                if (!active()) return@withContext ByteArtistImport(emptyList(), "unavailable")
                try {
                    require(Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS))
                    require(Files.size(path) in 8L..MAX_BYTES.toLong())
                    val bytes = Files.newInputStream(path).use { it.readNBytes(MAX_BYTES + 1) }
                    val (local, created) = cache(root, target, clean(bytes, personal = true))
                    if (created) fresh += local
                    val uri = local.toString()
                    if (uri !in rejectedPictures() && uri !in existing &&
                        candidates.none { it.localUri == uri } && checkPhoto(uri))
                        candidates += ByteLocalPhoto(artist, uri, ByteArtistGallery.personalSource, personal = true)
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { partial = true }
                if (candidates.size >= room) break
            }
            if (!active()) return@withContext ByteArtistImport(emptyList(), "unavailable")
            val accepted = admit((knownPictures() + existing).distinct(), candidates.map { it.localUri }, rejectedPictures()).toSet()
            if (!active()) return@withContext ByteArtistImport(emptyList(), "unavailable")
            kept = candidates.filter { it.localUri in accepted }.take(room)
            ByteArtistImport(kept, when {
                kept.isNotEmpty() && partial -> "partial_artwork"
                kept.isNotEmpty() -> "applied"
                partial -> "unavailable"
                else -> "no_new_artwork"
            })
        } finally {
            val keep = kept.map { it.localUri }.toSet()
            for (uri in fresh.filter { it.toString() !in keep }) runCatching { Files.deleteIfExists(Path.of(uri)) }
        }
    }

    suspend fun importPhotos(root: Path, target: String, request: ByteArtistRequest, photos: List<ByteCuratedPhoto>,
                       previous: List<ByteLocalPhoto>, active: () -> Boolean,
                       fetchBytes: (URI) -> ByteArray = ::fetch,
                       knownPictures: () -> List<String> = { StageArts.known(request.artist.name, request.artist.channel).orEmpty() },
                       rejectedPictures: () -> Set<String> = { MusicLibraryRepository.state.value.settings.leftOutPictures },
                       checkPhoto: suspend (String) -> Boolean = { ArtistGalleryFingerprints.acceptOfficial(it) },
                       admit: suspend (List<String>, List<String>, Set<String>) -> List<String> = { existing, candidates, rejected ->
                           ArtistGalleryFingerprints.acceptedNew(existing, candidates, rejected)
                       }): ByteArtistImport = withContext(Dispatchers.IO) {
        if (!active() || !request.pending(Instant.now()) || !targetId.matches(target) || !request.artist.valid())
            return@withContext ByteArtistImport(emptyList(), "unavailable")
        val old = previous.filter { it.artist.channel == request.artist.channel }
        val room = minOf(ByteArtistGallery.MAX_PHOTOS - old.size, ByteArtistGallery.MAX_TOTAL - previous.size)
        if (room <= 0) return@withContext ByteArtistImport(emptyList(), "gallery_full")
        val candidates = ArrayList<ByteLocalPhoto>()
        var partial = false
        val created = LinkedHashSet<URI>()
        var keep = emptySet<String>()
        try {
        val former = old.map { it.localUri }
        val existing = knownPictures() + former
        val rejected = rejectedPictures()
        // This runs on the existing background Byte sync path, never the playback/rendering thread.
        val deadline = System.nanoTime() + 45_000_000_000L
        for (photo in photos.distinctBy { it.image }.filterNot { p -> old.any { it.source.image == p.image } }.take(ByteArtistGallery.MAX_PHOTOS)) {
            ensureActive()
            if (System.nanoTime() >= deadline) { partial = true; break }
            if (!active() || !request.pending(Instant.now())) return@withContext ByteArtistImport(emptyList(), "unavailable")
            if (!ByteArtistGallery.licensedPhoto(photo)) { partial = true; continue }
            try {
                val (local, fresh) = cache(root, target, clean(fetchBytes(requireNotNull(ByteArtistGallery.imageUri(photo.image)))))
                if (fresh) created += local
                val uri = local.toString()
                if (uri !in rejected && uri !in existing && candidates.none { it.localUri == uri } &&
                    checkPhoto(uri))
                    candidates += ByteLocalPhoto(request.artist, uri, photo)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { partial = true }
            if (candidates.size >= room) break
        }
        if (!active() || !request.pending(Instant.now())) return@withContext ByteArtistImport(emptyList(), "unavailable")
        val latest = knownPictures() + existing
        val currentRejected = rejectedPictures()
        val accepted = admit(latest.distinct(), candidates.map { it.localUri }, currentRejected).toSet()
        if (!active() || !request.pending(Instant.now())) return@withContext ByteArtistImport(emptyList(), "unavailable")
        val kept = candidates.filter { it.localUri in accepted }.take(room)
        keep = kept.map { it.localUri }.toSet()
        ByteArtistImport(kept, when {
            partial && kept.isNotEmpty() -> "partial_artwork"
            partial -> "unavailable"
            kept.isNotEmpty() -> "applied"
            else -> "no_new_artwork"
        })
        } finally {
            // Delete only temp-cache photos created by this import and not admitted to the gallery.
            // Never remove pre-existing files or anything supplied by a remote reply.
            for (uri in created.filter { it.toString() !in keep })
                runCatching { Files.deleteIfExists(Path.of(uri)) }
        }
    }
}
