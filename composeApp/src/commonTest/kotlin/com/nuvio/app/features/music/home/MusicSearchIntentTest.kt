package com.nuvio.app.features.music.home

import kotlin.test.Test
import kotlin.test.assertEquals

class MusicSearchIntentTest {
    private val eminem = listOf("Eminem")
    @Test
    fun readsAnArtistsFansFromADeezerSearch() {
        val body = """{"data":[{"name":"Chvrches Tribute","nb_fan":12},{"name":"CHVRCHES","nb_fan":184600}]}"""
        assertEquals(184600L, parseDeezerArtistFans(body, "Chvrches"))
        assertEquals(null, parseDeezerArtistFans(body, "Muse"))
    }
}
