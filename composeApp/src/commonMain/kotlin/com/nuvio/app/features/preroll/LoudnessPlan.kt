package com.nuvio.app.features.preroll

import com.nuvio.app.features.trailer.TrailerPlaybackSource
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * A constant volume for music and trailers: a fixed gain per stream, then a limiter; trailers have a compressor between them.
 *
 * `loudnorm` in one pass cannot know what is coming, so it rides the gain: a quiet intro was lifted, and when the
 * band came in the gain was pulled down again over the next ten seconds (the "starts loud, then dips" on a song like
 * Virtual Insanity). Here the level between sources is set once, before the first sample, from what is known about the
 * stream (YouTube's own loudness figure, a measurement kept from an earlier play, else what the kind of programme
 * usually is), and nothing rides afterwards.
 *
 * Music has no compressor (Dec 25 2026). It had a gentle one, 2:1 over -10 dBFS with a 400 ms release, and every kick drum
 * turned the whole song down for a moment: measured, a steady tone under drums moved by 2.5 dB at no gain and 5 dB on a
 * song turned up 3 dB. As in BitChord, a song now gets its one gain and a limiter just under full scale, for the odd peak;
 * and it is turned up by 3 dB at most, because a quiet song turned up further has its peaks held down by that limiter.
 *
 * Trailers aim at [LOUDNESS_TARGET_LUFS] (LoudnessTarget.kt): the film's level, which stays untouched. Music aims at
 * [MUSIC_LOUDNESS_TARGET_LUFS], the level YouTube and Spotify play at: the Music tab is listened to on its own, next to
 * other apps in the Windows mixer, not between films.
 */

/** What kind of programme a stream is: the assumption made when nothing is known about it, and how hard it is held. */
internal enum class LoudnessClass(
    /** Integrated loudness assumed for a stream nothing is known about: typical of the class as mastered. */
    val assumedLufs: Double,
    /** The integrated loudness the gain brings a stream of this class to. */
    val targetLufs: Double,
    /** The compressor's settings, or null for a class that is never compressed. */
    val compressor: LoudnessCompressor?,
    /** Linear sample ceiling of the limiter. */
    val limiterCeiling: Double,
    /** The most a stream of this class is turned up. */
    val maxGainDb: Double,
) {
    /**
     * Album masters sit around -9 to -14 LUFS. Never compressed, so a song keeps its own dynamics. At the film's -24 a song
     * at 100% sounded like a third of the volume of any other music app (user report, 2026-11-04).
     */
    Music(assumedLufs = -11.0, targetLufs = MUSIC_LOUDNESS_TARGET_LUFS, compressor = null, limiterCeiling = 0.985, maxGainDb = 3.0),

    /** Trailers are mastered hot with loud bangs; held harder, so a finale cannot spike. */
    Trailer(
        assumedLufs = -12.0,
        targetLufs = LOUDNESS_TARGET_LUFS.toDouble(),
        compressor = LoudnessCompressor(thresholdDb = -22, ratio = 4.0),
        limiterCeiling = 0.8,
        maxGainDb = 9.0,
    ),
}

/** A compressor's threshold in dBFS, after the gain (the programme then sits at its class's target), and its ratio. */
internal class LoudnessCompressor(val thresholdDb: Int, val ratio: Double)

/** Music's target: what YouTube and Spotify normalise to, so 100% here is as loud as 100% there. */
internal const val MUSIC_LOUDNESS_TARGET_LUFS = -14.0

/** The loudness YouTube normalises to; its per-stream `loudnessDb` is the offset from this. */
internal const val YOUTUBE_REFERENCE_LUFS = -14.0

/** The most a stream is turned down by a plan. Beyond this the figure is not believed. */
internal const val MIN_GAIN_DB = -30.0

/**
 * The integrated loudness YouTube's `loudnessDb` implies, or null when it is missing or not believable. YouTube
 * reports how far the stream is above its reference, and turns it down by that much.
 */
internal fun lufsFromYouTube(loudnessDb: Double?): Double? =
    loudnessDb?.takeIf { it.isFinite() && it in -20.0..20.0 }?.let { YOUTUBE_REFERENCE_LUFS + it }

/** The gain in dB that brings a stream of [lufs] (or the class's assumption) to [target]. */
internal fun planGainDb(
    lufs: Double?,
    loudnessClass: LoudnessClass,
    target: Double = loudnessClass.targetLufs,
): Double = (target - (lufs ?: loudnessClass.assumedLufs)).coerceIn(MIN_GAIN_DB, loudnessClass.maxGainDb)

/** A dB figure to one decimal in plain notation (never `1.0E-4`), as ffmpeg and mpv read it. */
internal fun formatDb(db: Double): String {
    val tenths = (db * 10).roundToInt()
    if (tenths == 0) return "0"
    val sign = if (tenths < 0) "-" else ""
    val magnitude = abs(tenths)
    return "$sign${magnitude / 10}.${magnitude % 10}"
}

/**
 * The libavfilter expressions, in order: the fixed gain, the class's compressor if it has one (30 ms attack, 400 ms
 * release) and a limiter. The limiter's `level=disabled` matters: left on, it normalises the output back up to full scale.
 */
internal fun staticLoudnessChain(loudnessClass: LoudnessClass, gainDb: Double): List<String> = listOfNotNull(
    "volume=${formatDb(gainDb)}dB",
    loudnessClass.compressor?.let { "acompressor=threshold=${it.thresholdDb}dB:ratio=${it.ratio}:attack=30:release=400:makeup=1" },
    "alimiter=limit=${loudnessClass.limiterCeiling}:attack=5:release=60:level=disabled",
)

/** [staticLoudnessChain] as the value of mpv's `af` option, with [extra] expressions (a fade, say) after it. */
internal fun loudnessAfValue(loudnessClass: LoudnessClass, gainDb: Double, extra: List<String> = emptyList()): String =
    mpvAudioFilterValue(*(staticLoudnessChain(loudnessClass, gainDb) + extra).toTypedArray())

/** The chain for a trailer played from [sourceUrl]: YouTube's figure for it when the resolver saw one, else the class's. */
internal fun trailerLoudnessChain(sourceUrl: String?): List<String> =
    staticLoudnessChain(
        LoudnessClass.Trailer,
        planGainDb(StreamLoudnessBook.lufsFor(sourceUrl), LoudnessClass.Trailer),
    )

/** Every URL a source can be opened from, its fallbacks included. */
internal fun TrailerPlaybackSource.streamUrls(): List<String> =
    generateSequence(this) { it.fallback }
        .flatMap { sequenceOf(it.videoUrl, it.audioUrl) }
        .filterNotNull()
        .filter { it.isNotBlank() }
        .toList()

/**
 * What YouTube said about each stream's loudness, by URL, so a surface that is only handed a URL can still plan its gain.
 * Kept in memory only (URLs expire within hours). Copy-on-write; a lost update only means a stream is planned from the
 * class's assumption instead.
 */
internal object StreamLoudnessBook {
    private const val CAPACITY = 300

    @Volatile
    private var lufsByUrl: Map<String, Double> = emptyMap()

    /** Notes [loudnessDb] (YouTube's figure) for each of [urls]. Nothing is kept for a figure that is not believable. */
    fun record(urls: Iterable<String>, loudnessDb: Double?) {
        val lufs = lufsFromYouTube(loudnessDb) ?: return
        recordLufs(urls, lufs)
    }

    /** Notes an already-converted integrated loudness ([lufs]) for each of [urls]. */
    fun recordLufs(urls: Iterable<String>, lufs: Double) {
        val next = LinkedHashMap(lufsByUrl)
        for (url in urls) {
            next.remove(url)
            next[url] = lufs
        }
        while (next.size > CAPACITY) next.remove(next.keys.first())
        lufsByUrl = next
    }

    /** The loudness noted for the first of [urls] that has one. */
    fun lufsFor(vararg urls: String?): Double? {
        val book = lufsByUrl
        return urls.firstNotNullOfOrNull { url -> url?.let(book::get) }
    }

    internal fun clearForTest() {
        lufsByUrl = emptyMap()
    }
}
