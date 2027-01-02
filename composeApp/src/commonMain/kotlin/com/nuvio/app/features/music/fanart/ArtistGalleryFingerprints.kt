// FORK UI (Spyder): persistent URL fingerprints; existing local light/face model, no AI calls.
package com.nuvio.app.features.music.fanart

import coil3.Image
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Precision
import com.nuvio.app.features.music.library.CreditsStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch

internal enum class ArtistArtworkTier { Full, FullPortrait, SparsePortrait }

/** Classify native decoded dimensions, never from provider URL labels or an upscaled thumbnail. */
internal fun artistArtworkTier(width: Int, height: Int): ArtistArtworkTier? {
    if (width <= 0 || height <= 0) return null
    val ratio = width.toFloat() / height
    val wide = width >= 1280 && height >= 720 && ratio in 1.45f..2.4f
    val square = width >= 1600 && height >= 1600 && ratio in 0.9f..1.1f
    val fullPortrait = width >= 1280 && height >= 1600 && ratio in .65f..0.9f
    val portrait = width >= 1000 && height >= 1000 && ratio in 0.65f..1.1f
    return when {
        wide || square -> ArtistArtworkTier.Full
        fullPortrait -> ArtistArtworkTier.FullPortrait
        portrait -> ArtistArtworkTier.SparsePortrait
        else -> null
    }
}

internal object ArtistGalleryFingerprints {
    private const val KEY = "artist-picture-fingerprint-v1|"
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Default)
    private val hashes = WarmStore<Long>(128, scope)
    private val accepted = WarmStore<Long>(128, scope)

    fun known(url: String): Long? = CreditsStorage.get(KEY + url)?.toLongOrNull()
    private fun keep(url: String, hash: Long) { if (known(url) != hash) CreditsStorage.put(KEY + url, hash.toString()) }

    private suspend fun image(url: String, size: Int): Image? = withTimeoutOrNull(5_000L) {
        withContext(Dispatchers.Default) {
            try {
                val context = PlatformContext.INSTANCE
                val request = ImageRequest.Builder(context).data(url).size(size, size).precision(Precision.INEXACT).memoryCachePolicy(CachePolicy.DISABLED).build()
                (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Throwable) { null }
        }
    }
    private fun light(image: Image) = lightOf(image, 64, 36, 16f / 9f)
    private suspend fun fingerprint(url: String): Long? = known(url) ?: hashes.of(url) {
        val hash = image(url, 720)?.let(::light)?.let(ArtistGalleryRules::fingerprint)
        if (hash != null) keep(url, hash)
        hash to (hash != null)
    }
    private suspend fun verifiedQuality(url: String, picture: Image): Long? = withContext(Dispatchers.Default) {
        val luma = light(picture) ?: return@withContext null
        // Keep the established centre-crop fingerprint for previous rejection and duplicate matching.
        val centreHash = ArtistGalleryRules.fingerprint(luma)
        if (centreHash != null) keep(url, centreHash)
        val aspect = picture.width.toFloat() / picture.height
        if (aspect in .65f..0.9f) {
            // Check face, detail and contrast on the actual feasible vertical crop, not the centre of a torso.
            val visual = cinematicArtistPortrait(picture) ?: return@withContext null
            (centreHash ?: visual.hash).also { keep(url, it) }
        } else ArtistOpenArtRules.visual(cinematicArtistFace(picture), luma)?.hash
    }
    internal data class OfficialQuality(val hash: Long, val tier: ArtistArtworkTier) {
        val full: Boolean get() = tier == ArtistArtworkTier.Full
        val fullSize: Boolean get() = tier != ArtistArtworkTier.SparsePortrait
    }
    private data class QualitySample(val quality: OfficialQuality?)
    private val sized = WarmStore<QualitySample>(128, scope)

    /** Real decoded dimensions, no enlarged avatar. Both tiers require the same face and visual quality. */
    private suspend fun quality(url: String): OfficialQuality? {
        val sample = sized.of(url) {
            val picture = image(url, 2048) ?: throw ArtistPhotoUnavailable()
            val tier = artistArtworkTier(picture.width, picture.height)
            val result = tier?.let { verifiedQuality(url, picture)?.let { hash -> OfficialQuality(hash, tier) } }
            // A not-yet-warm face model may return no result; never persist that as a rejection.
            QualitySample(result) to (result != null || tier == null)
        } ?: throw ArtistPhotoUnavailable()
        return sample.quality
    }

    suspend fun acceptOfficial(url: String): Boolean = quality(url)?.fullSize == true

    /** Only call with candidates from successfully verified explicit artist profiles. Even full-size
     * tall portraits stay in this automatic fallback pool; Byte may accept them on an explicit request. */
    suspend fun splitOfficial(urls: List<String>, onPartial: () -> Unit = {}): Pair<List<String>, List<String>> {
        val full = ArrayList<String>()
        val portraits = ArrayList<String>()
        for (url in urls.distinct().take(8)) {
            val q = try { quality(url) }
            catch (e: CancellationException) { throw e }
            catch (_: Throwable) { onPartial(); null }
            if (q != null) {
                if (q.full) full += url else portraits += url
            }
        }
        return full to portraits
    }

    /** Bounded audit: preserve prior quality threshold for provider escalation and refresh cadence. */
    private suspend fun acceptedHashes(urls: List<String>, rejected: Set<String>): List<Long> {
        val rejectedHashes = rejected.mapNotNull(::known)
        val proven = ArrayList<Long>()
        withTimeoutOrNull(15_000L) {
            for (batch in urls.distinct().filter { it !in rejected }.take(24).chunked(3)) {
                proven += coroutineScope { batch.map { url -> async {
                    accepted.of(url) {
                        val hash = image(url, 720)?.let { verifiedQuality(url, it) }
                        hash to (hash != null)
                    }
                } }.mapNotNull { it.await() } }.filter { hash -> rejectedHashes.none { ArtistGalleryRules.equivalent(hash, it) } }
                if (!ArtistGalleryRules.needsFallback(proven)) break
            }
        }
        return proven
    }

    suspend fun needsFallback(urls: List<String>, rejected: Set<String> = emptySet()): Boolean =
        ArtistGalleryRules.needsFallback(acceptedHashes(urls, rejected))

    /** Landscapes/full-resolution square photos have priority. Fill only the missing unique slots. */
    suspend fun sparsePortraits(fullCandidates: List<String>, verifiedPortraits: List<String>, rejected: Set<String>): List<String> {
        if (verifiedPortraits.isEmpty()) return emptyList()
        val full = ArrayList<Long>()
        val seen = ArrayList<Long>()
        val rejectedHashes = rejected.mapNotNull(::known)
        val complete = withTimeoutOrNull(15_000L) {
            for (batch in fullCandidates.distinct().filter { it !in rejected }.take(24).chunked(3)) {
                val accepted = coroutineScope { batch.map { url -> async {
                    try { quality(url) }
                    catch (e: CancellationException) { throw e }
                    catch (_: Throwable) { null }
                } }.mapNotNull { it.await() } }
                for (q in accepted) {
                    if (rejectedHashes.any { ArtistGalleryRules.equivalent(it, q.hash) }) continue
                    seen += q.hash
                    if (q.full) full += q.hash
                }
                if (!ArtistGalleryRules.needsFallback(full) || !ArtistGalleryRules.needsFallback(seen)) break
            }
            true
        }
        // A rich gallery or an incomplete review is not permission to add lower-resolution art.
        if (complete != true || !ArtistGalleryRules.needsFallback(full) || !ArtistGalleryRules.needsFallback(seen)) return emptyList()
        val banned = (rejected + fullCandidates).mapNotNull(::known)
        val added = ArrayList<String>()
        for (url in verifiedPortraits.distinct().filter { it !in rejected && it !in fullCandidates }.take(8)) {
            if (!ArtistGalleryRules.needsFallback(seen)) break
            val q = try { quality(url) }
            catch (e: CancellationException) { throw e }
            catch (_: Throwable) { null }
            val hash = q?.takeUnless { it.full }?.hash ?: continue
            if (ArtistGalleryRules.uniqueAccepted(listOf(hash)) == 0 || (seen + banned).any { ArtistGalleryRules.equivalent(it, hash) }) continue
            added += url
            seen += hash
        }
        return added
    }

    /** Append only fresh, locally accepted, non-rejected and distinguishable photos. Existing art is never removed. */
    suspend fun acceptedNew(existing: List<String>, candidates: List<String>, rejected: Set<String>, onPartial: () -> Unit = {}): List<String> {
        val seen = existing.mapNotNull(::known).toMutableList()
        val blocked = rejected.mapNotNull(::known).toMutableList()
        val added = ArrayList<String>()
        // Primary audit has already hashed most current pictures; fill a bounded gap before comparing the new ones.
        val finished = withTimeoutOrNull(20_000L) {
            for (batch in (existing + rejected.filter { it in existing }).distinct().filter { known(it) == null }.take(24).chunked(2)) {
                val hashes = coroutineScope { batch.map { url -> async { url to fingerprint(url) } }.map { it.await() } }
                for ((url, hash) in hashes) if (hash != null) { seen += hash; if (url in rejected) blocked += hash }
            }
            for (batch in candidates.distinct().filter { it !in existing && it !in rejected }.take(24).chunked(2)) {
                val hashes = coroutineScope { batch.map { url -> async {
                    url to accepted.of(url) {
                        val hash = try {
                            val picture = image(url, 720)
                            if (picture == null) { onPartial(); null } else verifiedQuality(url, picture)
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Throwable) { onPartial(); null }
                        hash to (hash != null)
                    }
                } }.map { it.await() } }
                for ((url, hash) in hashes) {
                    if (hash == null || ArtistGalleryRules.uniqueAccepted(listOf(hash)) == 0 || (seen + blocked).any { ArtistGalleryRules.equivalent(it,hash) }) continue
                    added += url; seen += hash
                }
            }
            true
        }
        if (finished != true) onPartial()
        return added
    }

    /** Progressively review photos; uninspected variants stay out of Stage until checked. */
    suspend fun review(urls: List<String>, rejected: Set<String>, publish: (GalleryReview) -> Unit = {}): GalleryReview {
        if (rejected.isEmpty()) return ArtistGalleryRules.review(urls, rejected, emptyMap())
        val observed = LinkedHashMap<String, Long>()
        // New rejections are persisted in app scope even if Stage is closed. Legacy exact matches can be backfilled;
        // do not download every historical rejection on every artist change.
        rejected.forEach { known(it)?.let { h -> observed[it] = h } }
        val backfill = urls.distinct().filter { it in rejected && it !in observed }.take(8)
        for (batch in backfill.chunked(2)) coroutineScope { batch.map { url -> async { url to fingerprint(url) } }.map { it.await() } }
            .forEach { (url, h) -> if (h != null) observed[url] = h }
        if (observed.isEmpty()) return ArtistGalleryRules.review(urls, rejected, emptyMap())
        // Publish already-known images immediately. Newly discovered ones wait for their bounded fingerprint attempt.
        val checked = ArrayList<String>()
        for (url in urls.distinct()) {
            val h = known(url)
            if (h != null) observed[url] = h
            if (h != null || url in rejected) checked += url
        }
        publish(ArtistGalleryRules.review(checked, rejected, observed))
        for (batch in urls.distinct().filter { it !in checked }.chunked(2)) {
            coroutineScope { batch.map { url -> async { url to fingerprint(url) } }.map { it.await() } }
                .forEach { (url, h) -> if (h != null) observed[url] = h }
            checked += batch
            publish(ArtistGalleryRules.review(checked, rejected, observed))
        }
        return ArtistGalleryRules.review(checked, rejected, observed)
    }
    suspend fun allowed(urls: List<String>, rejected: Set<String>): List<String> =
        if (rejected.isEmpty()) urls else urls - review(urls, rejected).hidden
    suspend fun rememberRejected(url: String) { fingerprint(url) }
    fun rememberRejectedInBackground(url: String) { scope.launch { rememberRejected(url) } }
}
