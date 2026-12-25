package com.nuvio.app.core.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp

/**
 * Geometry of the shelf card that was long-pressed, captured in root coordinates
 * right before the long-press callback fires. Used as the start frame of the
 * shared-element zoom in [NuvioPosterZoomActionOverlay].
 */
data class PosterZoomAnchor(
    val boundsInRoot: Rect,
    val imageUrl: String?,
    val cornerRadius: Dp,
    /**
     * The card's own second choice, carried so the preview degrades exactly as the card does.
     * A poster-service URL (PostersPlus/RPDB) 404s for any title the service has no art for, and
     * without this the preview showed an empty card for a poster that is visibly on screen.
     */
    val fallbackImageUrl: String? = null,
)

/**
 * Hand-off slot between the pressed card and the overlay host. The card stashes
 * its anchor synchronously inside the long-press callback; the host consumes it
 * in the same call stack, so the value can never go stale.
 */
object PosterZoomAnchorHolder {
    private var pending: PosterZoomAnchor? = null

    fun stash(anchor: PosterZoomAnchor) {
        pending = anchor
    }

    fun consume(): PosterZoomAnchor? = pending.also { pending = null }
}

/**
 * Whether the zoom action overlay is on screen, published so surfaces that also react to the
 * pointer can stand down while it is. Today that is the poster hover preview: the overlay is
 * launched from a right-click on the very card the preview is anchored to, and without this the
 * preview card would sit on top of the zoomed poster it was invoked from.
 *
 * Set by the overlay's own composition rather than by whatever opens it, so a path that opens
 * the bottom sheet instead cannot leave this stuck on.
 */
object PosterZoomOverlayCoordinator {
    var isVisible by mutableStateOf(false)
        private set

    internal fun show() {
        isVisible = true
    }

    internal fun hide() {
        isVisible = false
    }

    /**
     * The open sheet's own close (its animation, then its onDismissed). Desktop has no platform back
     * handler (PlatformBackHandler is a no-op there), so the app's Back (Escape, a pad's B, the mouse's
     * back button) asks here first; without it Back went to the page behind the sheet (Nov 20 2026).
     */
    private var closeHandler: (() -> Unit)? = null

    internal fun setCloseHandler(handler: (() -> Unit)?) {
        closeHandler = handler
    }

    /** Closes the open sheet, if there is one. True when Back was used up by it. */
    fun requestClose(): Boolean {
        val close = closeHandler ?: return false
        if (!isVisible) return false
        close()
        return true
    }
}

class PosterZoomOverlayAction(
    val icon: ImageVector,
    val label: String,
    val isDestructive: Boolean = false,
    val onSelected: () -> Unit,
    /** Right-click (desktop) alternative to [onSelected]; the overlay closes the same way. */
    val onSecondarySelected: (() -> Unit)? = null,
    /**
     * [NuvioContextMenu] draws a separator wherever this changes from one row to the next; the other
     * presentations ignore it.
     */
    val group: Int = 0,
    /**
     * [NuvioContextMenu] dims a disabled row and skips it for clicks and focus (the text fields'
     * Cut/Copy with nothing selected); the other presentations ignore it.
     */
    val enabled: Boolean = true,
)
