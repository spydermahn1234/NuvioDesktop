// FORK (Spyder): Nick's era idents, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.eraident

import co.touchlab.kermit.Logger
import java.io.File

/**
 * fork:era-ident - the whole-pre-show grain on trailers and clips. Their native mpv surfaces cover any Compose overlay,
 * so the grain rides in mpv as a user shader (resources/era-ident/Nuvio_Era_Grain.glsl), exported once to the same
 * temp folder as DesktopAnimeShaders and rewritten only when it changed. HomeHeroTrailerSurface adds [options] to its
 * init options for pre-show surfaces only; it is empty unless EraIdentGrain is active, so with the switch off nothing
 * is exported and mpv gets no extra option.
 */
internal object EraGrainMpv {
    private const val RESOURCE = "/era-ident/Nuvio_Era_Grain.glsl"
    private val log = Logger.withTag("EraIdent")

    private val exportedPath: String? by lazy {
        runCatching {
            val bytes = EraGrainMpv::class.java.getResourceAsStream(RESOURCE)?.use { it.readBytes() }
                ?: error("missing resource $RESOURCE")
            val dir = File(System.getProperty("java.io.tmpdir"), "nuvio-shaders").apply { mkdirs() }
            val target = File(dir, "Nuvio_Era_Grain.glsl")
            if (!target.exists() || !target.readBytes().contentEquals(bytes)) target.writeBytes(bytes)
            target.absolutePath
        }.onFailure { log.w { "era grain: shader export failed: ${it.message}" } }.getOrNull()
    }

    fun options(): List<String> {
        if (!EraIdentGrain.active.value) return emptyList()
        val path = exportedPath ?: return emptyList()
        return listOf("glsl-shaders=$path")
    }
}
