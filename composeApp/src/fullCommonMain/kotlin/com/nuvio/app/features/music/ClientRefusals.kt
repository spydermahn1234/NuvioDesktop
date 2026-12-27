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

/**
 * fork:client-refusals - who a cookie line belongs to. YouTube renews some of its cookies with every answer; taken for another
 * account each time, that cost every song a page and a new BotGuard run, two seconds in all, and made each song a new visitor.
 */
internal fun youTubeAccountKey(cookie: String): String {
    val pairs = cookie.split(';').map { it.trim() }
    return pairs.filter { it.substringBefore('=') in ACCOUNT_COOKIES }.sorted().joinToString(";").ifEmpty { cookie }
}

private val ACCOUNT_COOKIES = setOf("SID", "HSID", "SSID", "APISID", "SAPISID")
