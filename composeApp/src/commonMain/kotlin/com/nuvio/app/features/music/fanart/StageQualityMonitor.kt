// FORK UI (Spyder): a shared local geometry snapshot, never a screen capture or pixel stream.
package com.nuvio.app.features.music.fanart

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/** The show owns its measured lyrics; pop-ups ask about the entire time they will be visible. */
internal class StageQualityMonitor {
    // Sample only when the developer panel is open. No snapshot writes in the draw pass.
    private var sample = Long.MIN_VALUE
    var commentary = ""
        private set
    fun record(ms: Long, describe: () -> String) {
        if (ms / 200L != sample) {
            sample = ms / 200L
            commentary = describe()
        }
    }

    var revision by mutableIntStateOf(0)
        private set
    private var reader: ((Long, Long) -> StageQuality.Occupancy)? = null

    fun bind(read: (Long, Long) -> StageQuality.Occupancy) {
        reader = read
        revision++
    }

    fun unbind(read: (Long, Long) -> StageQuality.Occupancy) {
        if (reader !== read) return
        reader = null
        revision++
    }

    fun inspect(from: Long, to: Long): StageQuality.Occupancy? = reader?.invoke(from, to)
}
