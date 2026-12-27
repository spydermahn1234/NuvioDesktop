package com.nuvio.app.features.music

import com.nuvio.app.features.trailer.YouTubeSearchHit
import kotlin.math.abs
import kotlin.math.log10

private val NON_ALNUM = Regex("[^\\p{L}\\p{N}]+")
private val ARTICLES = setOf("the", "a", "an")

private fun tokens(text: String): List<String> = text.lowercase().split(NON_ALNUM).filter { it.isNotEmpty() }
private fun squash(text: String): String = text.lowercase().filter { it.isLetterOrDigit() }

/** Uploads that are not the track's music video, unless the word is part of the track's own title. */
private val UNWANTED = setOf(
    "lyrics", "lyric", "live", "cover", "remix", "reaction", "reacts", "karaoke", "instrumental",
    "audio", "visualizer", "visualiser", "slowed", "reverb", "nightcore", "sped", "8d", "tutorial",
    "lesson", "mashup", "shorts", "tiktok", "acoustic", "piano", "guitar", "behind", "making",
)

/** Words that any upload of the song itself may carry beside its name. */
private val PLAIN_UPLOAD = ARTICLES + setOf(
    "official", "music", "video", "audio", "mv", "hd", "hq", "4k", "uhd", "remaster", "remastered", "lyrics", "lyric", "visualizer",
    "visualiser", "album", "version", "feat", "ft", "featuring", "and", "with", "topic", "vevo", "explicit", "upgrade",
)

/** "Get Lucky (feat. X) - 2011 Remaster" to "Get Lucky": the part a video title is sure to carry. */
internal fun coreTrackTitle(title: String): String =
    title.replace(Regex("\\([^)]*\\)|\\[[^]]*]"), " ").substringBefore(" - ").trim()

/**
 * Ranks YouTube search results for the official music video of [title] by [artist], best first, up
 * to [limit]. A hit must carry every significant word of the track's title and name the artist in
 * its title or channel, must not be lyrics, live, a cover, a remix or just the audio, and must run
 * about as long as the track ([durationSeconds], 0 when unknown). Among those, official uploads from
 * verified or VEVO channels win, a "- Topic" channel (the audio upload) is marked down, and views
 * break ties. [sameRecording] is for a song's sound: a title with any word that is not the song's, the artist's or an ordinary
 * upload's is another recording ("Drunk" is not "Drunk in Love", nor "The A Team | Later... with Jools Holland" the album's).
 */
internal fun rankMusicVideoHits(
    hits: List<YouTubeSearchHit>,
    title: String,
    artist: String,
    durationSeconds: Int,
    limit: Int = 3,
    sameRecording: Boolean = false,
): List<YouTubeSearchHit> {
    val wanted = tokens(coreTrackTitle(title)).filterNot { it in ARTICLES }.toSet()
    val artistKey = squash(artist)
    if (wanted.isEmpty() || artistKey.isEmpty()) return emptyList()
    val ownWords = tokens(title).toSet()
    val expected = ownWords + tokens(artist) + PLAIN_UPLOAD
    return hits.withIndex().mapNotNull { (index, hit) ->
        val words = tokens(hit.title).toSet()
        if (!words.containsAll(wanted)) return@mapNotNull null
        if (artistKey !in squash(hit.title + hit.channel)) return@mapNotNull null
        if (words.any { it in UNWANTED && it !in ownWords && !(sameRecording && it in PLAIN_UPLOAD) }) return@mapNotNull null
        if (sameRecording && words.any { it !in expected && it.toIntOrNull() == null }) return@mapNotNull null
        if (durationSeconds > 0) {
            val allowed = maxOf(20, durationSeconds / 5)
            if (hit.durationSeconds <= 0 || abs(hit.durationSeconds - durationSeconds) > allowed) return@mapNotNull null
        }
        val channel = hit.channel.lowercase()
        var score = 0
        if ("official" in words) score += 3
        if ("video" in words || "mv" in words) score += 2
        if (hit.verified) score += 2
        if (channel.endsWith("vevo")) score += 2
        if ("topic" in tokens(hit.channel)) score -= 5
        if (hit.views > 0) score += (log10(hit.views.toDouble()) / 2.5).toInt().coerceIn(0, 3)
        if (durationSeconds > 0 && abs(hit.durationSeconds - durationSeconds) * 20 <= durationSeconds) score += 2
        Triple(score, index, hit)
    }
        .sortedWith(compareByDescending<Triple<Int, Int, YouTubeSearchHit>> { it.first }.thenBy { it.second })
        .take(limit)
        .map { it.third }
}

/** Words that say a sharp upload was made sharp by a machine, or is not the video at all. */
private val NOT_THE_VIDEO = setOf("ai", "upscaled", "upscale", "enhanced", "interpolated", "60fps", "50fps", "edit", "dance", "part", "teaser", "trailer")
private val SHARP_UPLOAD = setOf("1080p", "720p", "1440p", "2160p", "full", "short", "shortened", "film", "clip", "original", "restored", "edition")
private val SAYS_VIDEO = setOf("video", "mv", "clip", "film")

/**
 * fork:sharper-video - uploads that may stand in for a song's coarse video: those of [rankMusicVideoHits] whose title says nothing
 * unexpected, and that are a video by their own words or come from the artist's channel (many a "HD" upload is one still picture).
 */
internal fun sharpVideoHits(hits: List<YouTubeSearchHit>, title: String, artist: String, durationSeconds: Int): List<YouTubeSearchHit> {
    val expected = tokens(title).toSet() + tokens(artist) + PLAIN_UPLOAD + SHARP_UPLOAD
    return rankMusicVideoHits(hits, title, artist, durationSeconds, limit = 10).filter { hit ->
        val words = tokens(hit.title)
        words.none { it in NOT_THE_VIDEO && it !in tokens(title) } && words.all { it in expected || it.toIntOrNull() != null } &&
            (words.any { it in SAYS_VIDEO } || hit.verified || hit.channel.lowercase().endsWith("vevo"))
    }.take(2)
}
