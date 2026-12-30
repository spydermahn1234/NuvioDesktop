// FORK UI (Spyder): local Stage scheduling and pacing.
package com.nuvio.app.features.music.fanart

internal object StageWork {
    /** Stable artist identity, even if an artwork lookup has not completed. */
    fun artistKey(id: String?, name: String?): String =
        id?.takeIf { it.isNotBlank() }?.let { "id:$it" } ?: "name:${name.orEmpty().trim().lowercase()}"

    fun prepare(playing: Boolean, menu: Boolean, show: Boolean, lyrics: Boolean): Boolean =
        playing && !menu && show && lyrics

    /** Let densely sung lines breathe, even in the last chorus. */
    fun highlight(from: Long, to: Long, last: Long?): Boolean =
        to - from >= 1_000L && (last == null || from - last >= 3_000L)
}
