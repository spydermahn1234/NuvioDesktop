// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.TrackMapBook
import com.nuvio.app.features.music.visualiser.audioMapKey

internal actual fun albumLoudness(videoIds: List<String>, parts: Int): List<FloatArray?> = videoIds.map { id ->
    val map = audioMapKey(id)?.let(TrackMapBook::get)?.takeIf { it.frames > parts } ?: return@map null
    val steps = FloatArray(parts) { i ->
        val from = map.frames * i / parts
        val to = (map.frames * (i + 1) / parts).coerceAtLeast(from + 1)
        (from until to).sumOf { map.level(it).toDouble() }.toFloat() / (to - from)
    }
    val most = steps.max().coerceAtLeast(0.01f)
    FloatArray(parts) { (steps[it] / most).coerceIn(0f, 1f) }
}
