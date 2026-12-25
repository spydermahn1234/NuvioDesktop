package com.nuvio.app.features.search

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SearchBarPickerTest {
    @Test
    fun channelsThatStartWithTheTextComeFirst() {
        assertEquals(listOf("BBC One", "CBBC"), channelPredictions("bb", sequenceOf("CBBC", "BBC One", "ITV", "bb")))
    }
}
