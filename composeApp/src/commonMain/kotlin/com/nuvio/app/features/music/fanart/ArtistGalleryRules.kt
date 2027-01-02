// FORK UI (Spyder): one fingerprint decision shared by every artist-picture provider.
package com.nuvio.app.features.music.fanart

internal data class GalleryReview(val rejected: Set<String>, val checked: Set<String>, val hidden: Set<String>, val restore: Set<String>)
internal object ArtistGalleryRules {
    const val WANTED = 8
    private const val DISTANCE = 4

    // Same 64 x 36 luma hash and distance used by the existing open-art visual filter.
    fun fingerprint(luma: FloatArray): Long? {
        if (luma.size != 64 * 36 || luma.any { !it.isFinite() || it !in 0f..1f }) return null
        var hash = 0L
        for (y in 0 until 8) for (x in 0 until 8) {
            val a = (y * 35 / 7) * 64 + x * 63 / 8
            val b = (y * 35 / 7) * 64 + (x + 1) * 63 / 8
            hash = (hash shl 1) or if (luma[a] > luma[b]) 1L else 0L
        }
        return hash
    }
    private fun usable(hash: Long) = hash.countOneBits() in 4..60
    fun equivalent(a: Long, b: Long): Boolean = usable(a) && usable(b) && (a xor b).countOneBits() <= DISTANCE

    /** Each supplied hash already passed the local face, contrast and detail checks. */
    fun uniqueAccepted(visuallyAccepted: List<Long>): Int {
        val unique = ArrayList<Long>()
        for (hash in visuallyAccepted) if (usable(hash) && unique.none { equivalent(it, hash) }) unique += hash
        return unique.size
    }
    fun needsFallback(visuallyAccepted: List<Long>) = uniqueAccepted(visuallyAccepted) < WANTED

    /** Bring back only original rejections represented in this gallery; other artists' rejections stay intact. */
    fun review(gallery: Collection<String>, rejected: Set<String>, hashes: Map<String, Long>): GalleryReview {
        val hidden = HashSet<String>()
        val restore = HashSet<String>()
        for (url in gallery) {
            for (original in rejected) {
                if (url == original || (hashes[url]?.let { a -> hashes[original]?.let { b -> equivalent(a, b) } } == true)) {
                    hidden += url
                    restore += original
                }
            }
        }
        return GalleryReview(rejected, gallery.toSet(), hidden, restore)
    }
}
