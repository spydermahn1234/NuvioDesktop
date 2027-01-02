// FORK UI (Spyder): persistent URL fingerprints; existing local light/face model, no AI calls.
package com.nuvio.app.features.music.fanart

import coil3.Image
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.nuvio.app.features.music.library.CreditsStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch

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
                val request = ImageRequest.Builder(context).data(url).size(size, size).memoryCachePolicy(CachePolicy.DISABLED).build()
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
        ArtistGalleryRules.fingerprint(luma)?.let { keep(url, it) }
        ArtistOpenArtRules.visual(cinematicArtistFace(picture), luma)?.hash
    }
    /** Keep the existing wide/large-square face-quality floor for new sources; never upscale a tiny avatar as art. */
    suspend fun acceptOfficial(url: String): Boolean {
        val picture = image(url, 2048) ?: throw ArtistPhotoUnavailable()
        val wide = picture.width >= 1280 && picture.height >= 720 && picture.width.toFloat() / picture.height in 1.45f..2.4f
        val square = picture.width >= 1600 && picture.height >= 1600 && picture.width.toFloat() / picture.height in 0.9f..1.1f
        return (wide || square) && verifiedQuality(url, picture) != null
    }

    /** Bounded primary audit: only locally accepted and visually distinct images count toward the next-provider gate. */
    suspend fun needsFallback(urls: List<String>, rejected: Set<String> = emptySet()): Boolean {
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
        return ArtistGalleryRules.needsFallback(proven)
    }

    /** Append only fresh, locally accepted, non-rejected and distinguishable photos. Existing art is never removed. */
    suspend fun acceptedNew(existing: List<String>, candidates: List<String>, rejected: Set<String>): List<String> {
        val seen = existing.mapNotNull(::known).toMutableList()
        val blocked = rejected.mapNotNull(::known).toMutableList()
        val added = ArrayList<String>()
        // Primary audit has already hashed most current pictures; fill a bounded gap before comparing the new ones.
        withTimeoutOrNull(20_000L) {
            for (batch in (existing + rejected.filter { it in existing }).distinct().filter { known(it) == null }.take(24).chunked(2)) {
                val hashes = coroutineScope { batch.map { url -> async { url to fingerprint(url) } }.map { it.await() } }
                for ((url, hash) in hashes) if (hash != null) { seen += hash; if (url in rejected) blocked += hash }
            }
            for (batch in candidates.distinct().filter { it !in existing && it !in rejected }.take(24).chunked(2)) {
                val hashes = coroutineScope { batch.map { url -> async {
                    url to accepted.of(url) {
                        val hash = image(url, 720)?.let { verifiedQuality(url, it) }
                        hash to (hash != null)
                    }
                } }.map { it.await() } }
                for ((url, hash) in hashes) {
                    if (hash == null || ArtistGalleryRules.uniqueAccepted(listOf(hash)) == 0 || (seen + blocked).any { ArtistGalleryRules.equivalent(it,hash) }) continue
                    added += url; seen += hash
                }
            }
        }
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
