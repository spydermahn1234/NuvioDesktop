package com.nuvio.app.features.player.desktop

import java.awt.Rectangle
import java.awt.Window
import java.util.WeakHashMap
import javax.swing.SwingUtilities
import kotlin.math.abs

/**
 * fork:fullscreen-bounds (Nick, Dec 25 2026) - tells AWT how large the window is after a borderless fullscreen change.
 *
 * [applyNativeBorderlessFullscreen] moves the window with a raw `SetWindowPos`, and AWT is meant to learn of it from the
 * messages that follow. On Nick's PC it does not any more: his nuvio.log of Dec 24 has three starts in a row where the window
 * covers the screen while `window.bounds` still says 1280x820@48,48, five corrections long ("would not stick"). Everything in the
 * window is laid out in the old size then: the splash stood in the top left corner on a grey page. Setting the same rectangle through AWT
 * itself moves nothing on the screen when Windows is there already, and brings it there when it is not.
 */
internal object DesktopBorderlessAwtBounds {
    private const val TOLERANCE = 2

    /** Where the window stood before fullscreen, as AWT knew it. */
    private val before = WeakHashMap<Window, Rectangle>()
    /** Only the last change counts: one that is still queued must not undo it. */
    private val turns = WeakHashMap<Window, Int>()

    fun remember(window: Window, place: Rectangle? = null) {
        before[window] = Rectangle(place ?: window.bounds)
    }

    fun fillMonitor(window: Window) = match(window) { window.graphicsConfiguration?.bounds }

    fun restore(window: Window) {
        val rect = before.remove(window) ?: return
        match(window) { rect }
    }

    /** Its own event, never inside a Compose frame: see DesktopBorderlessRootPaneFix.schedulePinRootPane. */
    private fun match(window: Window, wanted: () -> Rectangle?) {
        val turn = (turns[window] ?: 0) + 1
        turns[window] = turn
        SwingUtilities.invokeLater {
            if (turns[window] != turn || !window.isShowing) return@invokeLater
            val rect = wanted() ?: return@invokeLater
            if (same(window.bounds, rect)) return@invokeLater
            println(
                "Info: (WindowGeometry) AWT still has the window at ${text(window.bounds)}; telling it ${text(rect)}",
            )
            window.bounds = rect
        }
    }

    internal fun same(a: Rectangle, b: Rectangle): Boolean =
        abs(a.x - b.x) <= TOLERANCE && abs(a.y - b.y) <= TOLERANCE && abs(a.width - b.width) <= TOLERANCE && abs(a.height - b.height) <= TOLERANCE

    private fun text(r: Rectangle) = "${r.width}x${r.height}@${r.x},${r.y}"
}
