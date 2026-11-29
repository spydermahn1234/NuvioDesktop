// FORK (Spyder): Nick's era idents, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll.eraident

/** fork:era-ident - plays an ident's sting ([EraStingSynth]); a new play stops the one already playing. Never throws. */
internal expect object EraSting {
    fun play(ident: EraIdent)
    fun stop()
}
