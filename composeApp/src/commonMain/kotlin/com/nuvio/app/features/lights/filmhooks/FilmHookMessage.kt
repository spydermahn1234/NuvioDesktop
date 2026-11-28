package com.nuvio.app.features.lights.filmhooks
// FORK (Spyder): Nick's film hooks, not in UmbraProjects. See CLAUDE.md.

import io.ktor.http.decodeURLQueryComponent
import io.ktor.http.encodeURLParameter

/** What a film did, announced to Switchboard on the LAN. */
enum class FilmHookEvent { START, PAUSE, RESUME, CREDITS, END, HALL_DIM, HALL_UP }

enum class FilmHookKind(val wire: String) {
    Film("film"),
    Episode("episode"),
    Live("live"),
}

/**
 * One film hook line:
 * `NUVIO1 <EVENT> seq=<n> kind=<film|episode|live> id=<urlenc> t=<s> title=<urlenc>`.
 * Switchboard's parser reads the same format; keys may come in any order and unknown keys are ignored.
 */
data class FilmHookMessage(
    val event: FilmHookEvent,
    val seq: Long,
    val kind: FilmHookKind,
    val id: String,
    val positionS: Long,
    val title: String,
) {
    fun encode(): String =
        "$PREFIX ${event.name} seq=$seq kind=${kind.wire} id=${id.encodeURLParameter()} " +
            "t=$positionS title=${title.encodeURLParameter()}"

    companion object {
        const val PREFIX = "NUVIO1"
        const val MAX_LENGTH = 512

        fun decode(line: String): FilmHookMessage? {
            val text = line.trim()
            if (text.length > MAX_LENGTH) return null
            val tokens = text.split(' ').filter { it.isNotEmpty() }
            if (tokens.size < 2 || tokens[0] != PREFIX) return null
            val event = FilmHookEvent.entries.firstOrNull { it.name == tokens[1] } ?: return null
            val values = HashMap<String, String>()
            for (token in tokens.drop(2)) {
                val eq = token.indexOf('=')
                if (eq <= 0) return null
                values[token.substring(0, eq)] = token.substring(eq + 1)
            }
            val seq = values["seq"]?.toLongOrNull()?.takeIf { it >= 0 } ?: return null
            val positionS = values["t"]?.toLongOrNull()?.takeIf { it >= 0 } ?: return null
            val kind = FilmHookKind.entries.firstOrNull { it.wire == values["kind"] } ?: return null
            val id = decodeOrNull(values["id"].orEmpty()) ?: return null
            val title = decodeOrNull(values["title"].orEmpty()) ?: return null
            return FilmHookMessage(event, seq, kind, id, positionS, title)
        }

        private fun decodeOrNull(value: String): String? =
            runCatching { value.decodeURLQueryComponent() }.getOrNull()
    }
}
