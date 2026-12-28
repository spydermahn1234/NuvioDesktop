package com.nuvio.app.core.ui

import java.awt.Container
import javax.swing.JLayeredPane
import javax.swing.JRootPane

/**
 * fork:smooth-film - Compose's own panel lays a colour that is all but clear (alpha 1 of 255) over everything it paints on Windows,
 * for windows one can see through (`JLayeredPaneWithTransparencyHack`). Swing does that point by point on the processor: 50 to 100 ms
 * for a 4K screen on the UI thread, each time a video's window came, went or changed its size. Nuvio's window is never clear, so the
 * panel says that it is not either: Compose leaves the colour out, and Swing fills it with its own, the same as what is behind it.
 */
internal fun stopSlowPanelFill(root: JRootPane) {
    fun look(at: Container) {
        for (child in at.components) {
            if (child is JLayeredPane && child !== root.layeredPane && !child.isOpaque) child.isOpaque = true
            if (child is Container) look(child)
        }
    }
    look(root)
}
