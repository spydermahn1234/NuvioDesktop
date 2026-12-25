package com.nuvio.app.features.music
// FORK UI (Spyder): Nick's album page lenses, not in UmbraProjects. If you are merging this file upstream, warn the person first. See CLAUDE.md.

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/*
 * fork:lenses - the redesigned album page (Music settings, "New album page"). The cover sits small at the left of the header,
 * mirrored by the artist on the right; under the buttons a row of tabs (lenses) changes what the two side panels show. The
 * two panels are the same width, the same structure row for row, and every box in them has a fixed size: what a lens writes
 * fills a box, it never moves or resizes one. Only Song by song is built; the other lenses show a "Coming soon" panel pair.
 */

/** The first of a release's labels: "JRC Entertainment, LLC / ILH Production Co. LLC / Def Jam" gives "JRC Entertainment, LLC". */
internal fun firstLabel(label: String?): String? =
    label?.split(" / ", ";")?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
