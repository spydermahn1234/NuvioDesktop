package com.nuvio.app.features.music.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class DiscoverOfflineIndexTest {
    @Test fun dumpKeepsArtistRelationshipsAlongsideUrlRelations() {
        val clapton = "618b6900-0618-4f1e-b835-bccb17f84294"
        val dominos = "2155a81a-f0c6-417a-9b16-2f86f98bb8bc"
        // Minimal fixture of the public artist data, in the dump's JSON shape.
        val line = """{"id":"$clapton","name":"Eric Clapton","relations":[{"target-type":"artist","type":"member of band","artist":{"id":"$dominos","name":"Derek and the Dominos"}},{"target-type":"url","type":"wikipedia","url":{"resource":"https://en.wikipedia.org/wiki/Eric_Clapton"}}]}""".encodeToByteArray()
        val record = assertNotNull(pruneArtistLine(line, line.size))
        assertEquals(listOf("Derek and the Dominos"), parseOfflineDiscoverConnections(record.json, clapton)?.map { it.artist })
        assertEquals("Eric Clapton", parseMbArtist(record.json)?.wikipediaTitle?.replace('_', ' '))
    }
}
