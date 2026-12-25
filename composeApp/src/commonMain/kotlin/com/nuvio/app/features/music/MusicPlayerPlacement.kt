package com.nuvio.app.features.music

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * fork:music
 *
 * The bar and the corner card can be dragged anywhere in the window and made wider or narrower, so
 * the player can sit out of the way while the rest of the app is in use. A placement is an offset
 * from where the player normally sits plus an optional width; it is kept for the session, and a
 * double-click on the player puts it back.
 */

/** How far the person has moved a player from its usual spot, and how wide they made it (null: the usual width). */
data class MusicPlayerPlacement(val dx: Dp = 0.dp, val dy: Dp = 0.dp, val width: Dp? = null) {
    val isDefault: Boolean get() = this == Default

    /** Lifted off the bottom edge: the page no longer needs to leave room under it. */
    val isFloating: Boolean get() = dy < -FLOAT_THRESHOLD

    companion object {
        val Default = MusicPlayerPlacement()
        private val FLOAT_THRESHOLD = 24.dp
    }
}
