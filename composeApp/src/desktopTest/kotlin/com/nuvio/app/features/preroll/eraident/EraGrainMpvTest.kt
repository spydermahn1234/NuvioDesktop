// FORK (Spyder): Nick's era idents, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.eraident

import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** fork:era-ident - the whole-pre-show grain's mpv option: nothing while inactive, one exported user shader while active. */
class EraGrainMpvTest {

    @BeforeTest
    fun reset() {
        EraIdentGrain.active.value = false
    }

    @AfterTest
    fun tearDown() {
        EraIdentGrain.active.value = false
    }

    @Test
    fun noOptionWhileInactive() {
        assertEquals(emptyList<String>(), EraGrainMpv.options())
    }

    @Test
    fun oneExportedShaderWhileActive() {
        EraIdentGrain.active.value = true
        val options = EraGrainMpv.options()
        assertEquals(1, options.size, "options: $options")
        val option = options.single()
        assertTrue(option.startsWith("glsl-shaders="), option)
        val file = File(option.removePrefix("glsl-shaders="))
        assertTrue(file.isFile, "not exported: $file")
        val source = file.readText()
        assertTrue("//!HOOK OUTPUT" in source)
        assertTrue("//!BIND HOOKED" in source)
        assertTrue("vec4 hook()" in source)
    }
}
