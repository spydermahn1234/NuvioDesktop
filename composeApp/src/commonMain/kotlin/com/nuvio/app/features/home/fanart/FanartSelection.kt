// FORK (Spyder): stable selection restoration for the Fanart TV interface.
package com.nuvio.app.features.home.fanart

/** Remember content identity as well as its old position, without retaining a whole catalog row. */
internal data class FanartSelection(val cardId: String, val index: Int) {
    companion object {
        /** An empty row has no selection; do not replace its previously remembered anchor. */
        fun at(ids: List<String>, index: Int): FanartSelection? =
            ids.getOrNull(index)?.let { FanartSelection(it, index) }

        /** Preserve the same title across insertions, sorting and refresh; otherwise keep the nearest valid slot. */
        fun resolve(saved: FanartSelection?, ids: List<String>): Int {
            if (ids.isEmpty()) return 0
            if (saved == null) return 0
            val fallback = saved.index.coerceIn(0, ids.lastIndex)
            if (ids[fallback] == saved.cardId) return fallback
            return ids.indexOf(saved.cardId).takeIf { it >= 0 } ?: fallback
        }
    }
}
