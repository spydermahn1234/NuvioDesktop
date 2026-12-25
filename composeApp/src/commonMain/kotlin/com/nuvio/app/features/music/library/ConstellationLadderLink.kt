package com.nuvio.app.features.music.library

/**
 * Library views, phase C5: the Constellation's link to the ladder, as pure data (no Compose, so it is unit-tested).
 *
 *  - The found-via ring and line: an artist saved from a ladder carries how it was found ([LibraryArtist.foundVia]).
 *    Its star gets a dashed ring, and when the label names an artist who is also in the Library ("Out from Sting",
 *    "Where next from Sting") a dashed line runs from it to that artist's star.
 *  - The star menu (right-click, or M or the menu key on the selected star): Play, Play cluster (C6, see
 *    ConstellationPlay.kt), Ladder from here, Climb into, Ladder into the star's genre group, Open artist room. The same
 *    actions are on the side panel.
 *  - The cluster "Ladder into": with a genre chip chosen, a pill leads a ladder into that genre.
 */

/** A line on the map from an artist found through a ladder to the Library artist the ladder led out from (helpers in FoundVia.kt). */
internal data class FoundViaLink(val foundId: String, val sourceId: String)

/** A cluster can lead a ladder when its label is a genre (a group named after a mood cannot). */
internal fun canLadderInto(label: String?): Boolean = label != null && canonicalGenre(label) != null

/** The ladder into a genre group, by the genre as the cluster's label spells it. */
internal fun clusterLadderRequest(label: String): LadderRequest = LadderRequest.Genre(label)

internal enum class StarAction { Play, PlayCluster, LadderFrom, ClimbInto, LadderIntoCluster, OpenRoom }
