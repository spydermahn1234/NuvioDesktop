// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import co.touchlab.kermit.Logger
import coil3.PlatformContext
import com.nuvio.app.features.music.library.CreditsStorage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * fork:shot-list - what is in the artists' pictures ([PictureFacts]), each looked at once and then kept for good. The first look
 * at a picture takes the processor some seconds, so only a few are looked at for one song, with a pause between them.
 */
internal object StagePictures {
    /** Raise the number after a change of what is kept. */
    private const val KEY = "look2|"
    /** So many new pictures are looked at while one song plays. */
    const val MOST = 14
    /** The Stage hears of the first ones early, and then of all: each time it plans anew. */
    private const val FEW = 4
    private const val PAUSE_MS = 1_200L
    private val log = Logger.withTag("StageShow")
    private val lock = Mutex()

    private val _facts = MutableStateFlow<Map<String, PictureFacts>>(emptyMap())
    val facts = _facts.asStateFlow()

    /** What was found out before about [urls]; reads what is kept, so not for every frame. */
    fun known(urls: List<String>): Map<String, PictureFacts> {
        val have = _facts.value
        val more = urls.filter { it !in have }.mapNotNull { u -> CreditsStorage.get(KEY + u)?.let(PictureFacts::decode)?.let { u to it } }.toMap()
        if (more.isNotEmpty()) _facts.update { it + more }
        return (have + more).filterKeys(urls.toSet()::contains)
    }

    /** Looks at those of [urls] nobody has looked at, the first ones first. */
    suspend fun study(context: PlatformContext, urls: List<String>, most: Int = MOST) = lock.withLock {
        val known = known(urls)
        val new = urls.filter { it !in known }.take(most)
        if (new.isEmpty()) return@withLock
        val found = LinkedHashMap<String, PictureFacts>()
        var told = 0
        try {
            for (url in new) {
                val (facts, sure) = StageCutouts.look(context, url) ?: continue
                found[url] = facts
                // Without the model nobody could be cut out: that is not known, and looked at again another day.
                if (sure) CreditsStorage.put(KEY + url, facts.encode())
                if (told == 0 && found.size == FEW) {
                    told = found.size
                    _facts.update { it + found }
                }
                delay(PAUSE_MS)
            }
        } finally {
            // Also when the song is changed half way.
            _facts.update { it + found }
        }
        log.i { "Looked at ${found.size} new pictures: ${found.values.count { it.person }} with somebody to cut out, ${found.values.count { it.close >= 0.4f }} with a large face" }
    }
}
