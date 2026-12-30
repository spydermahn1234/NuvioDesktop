// FORK (Spyder): fork:the-show, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.show

/** One completed startup decision per process; a cancelled wait must not consume it. */
internal class ShowStartup {
    private var running = false
    private var completed = false

    suspend fun run(defaults: () -> Unit, fresh: () -> Boolean, skipSeasoned: () -> Boolean,
                    pause: suspend () -> Unit, open: () -> Unit) {
        if (running || completed) return
        running = true
        try {
            defaults()
            if (fresh()) {
                repeat(WAITS) {
                    if (skipSeasoned()) { completed = true; return }
                    pause()
                }
                // The account may have finished loading during the last half-second.
                if (fresh() && !skipSeasoned()) open()
            }
            completed = true
        } finally {
            running = false
        }
    }

    private companion object { const val WAITS = 14 }
}
