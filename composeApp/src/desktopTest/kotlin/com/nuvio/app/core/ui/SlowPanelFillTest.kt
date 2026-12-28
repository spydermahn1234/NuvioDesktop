package com.nuvio.app.core.ui

import java.awt.Color
import java.awt.image.BufferedImage
import javax.swing.JLayeredPane
import javax.swing.JPanel
import javax.swing.JRootPane
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** fork:smooth-film */
class SlowPanelFillTest {
    @Test
    fun onlyThePanelInsideTheWindowIsMadeOpaqueAndKeepsItsColour() {
        val panel = JLayeredPane().apply { setSize(40, 40) }
        val root = JRootPane().apply { contentPane = JPanel().apply { add(panel) } }
        panel.background = Color(13, 13, 13)
        stopSlowPanelFill(root)
        assertTrue(panel.isOpaque)
        assertFalse(root.layeredPane.isOpaque)
        val drawn = BufferedImage(40, 40, BufferedImage.TYPE_INT_RGB)
        drawn.createGraphics().let { g -> g.setClip(0, 0, 40, 40); panel.paint(g); g.dispose() }
        assertEquals(Color(13, 13, 13).rgb, drawn.getRGB(20, 20))
    }
}
