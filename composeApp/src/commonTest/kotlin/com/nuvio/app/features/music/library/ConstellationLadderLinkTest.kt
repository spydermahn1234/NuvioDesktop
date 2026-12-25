package com.nuvio.app.features.music.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConstellationLadderLinkTest {
    private fun artist(name: String, foundVia: String? = null, id: String = "lib-$name") =
        LibraryArtist(id = id, name = name, genres = listOf("shoegaze"), foundVia = foundVia)

    @Test
    fun aClusterLaddersIntoItsGenreByItsLabel() {
        assertEquals(LadderRequest.Genre("dream pop"), clusterLadderRequest("dream pop"))
        assertTrue(canLadderInto("shoegaze"))
        assertFalse(canLadderInto(null))
        assertFalse(canLadderInto(""))
    }

    // endregion
}
