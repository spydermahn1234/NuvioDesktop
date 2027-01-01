package com.nuvio.app.features.music.fanart

/** Stage uses a 1920-wide virtual viewport independent of physical DPI. Reserve controls below a scrollable body. */
internal object StageAiReviewLayout {
    data class Metrics(val scale: Float, val padding: Float, val gap: Float, val mapWidth: Float, val mapHeight: Float)
    fun forHeight(virtualHeight: Float): Metrics {
        val scale = (virtualHeight / 1080f).coerceIn(.60f, 1f)
        return Metrics(scale, 36f * scale, 14f * scale, 420f * scale, 236f * scale)
    }
}
