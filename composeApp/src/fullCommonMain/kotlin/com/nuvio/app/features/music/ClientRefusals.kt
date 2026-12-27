package com.nuvio.app.features.music

/**
 * fork:client-refusals - which YouTube clients give links that are refused, whatever the song. On Dec 27 2026 the account's own
 * client was refused for every song, and each song paid for finding that out. After [IN_A_ROW] refusals in a row a client is left
 * out for [LEFT_OUT_MS], but only while another one is known to work: with nothing better, all of them are asked.
 */
internal class ClientRefusals {
    private val inARow = HashMap<String, Int>()
    private val until = HashMap<String, Long>()
    private var works: String? = null

    @Synchronized
    fun refused(client: String, nowMs: Long) {
        val times = (inARow[client] ?: 0) + 1
        inARow[client] = times
        if (works == client) works = null
        if (times >= IN_A_ROW) until[client] = nowMs + LEFT_OUT_MS
    }

    @Synchronized
    fun served(client: String) {
        works = client
        inARow -= client
        until -= client
    }

    @Synchronized
    fun leftOut(nowMs: Long): Set<String> = if (works == null) emptySet() else until.filterValues { it > nowMs }.keys.toSet()

    companion object {
        const val IN_A_ROW = 2
        const val LEFT_OUT_MS = 30 * 60_000L
    }
}
