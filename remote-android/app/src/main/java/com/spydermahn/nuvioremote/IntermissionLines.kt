package com.spydermahn.nuvioremote
// FORK (Spyder): Nick's intermission, not in UmbraProjects. See CLAUDE.md.

/**
 * fork:intermission - a film's interval on the TV, from its `INTERMISSION 1` line. The PC sends it only when the
 * interval starts (and on SUBSCRIBE), so the phone counts down by itself from [receivedAtMs] (its elapsed-time clock).
 */
data class IntermissionInfo(val title: String, val remainingMs: Long, val totalMs: Long, val receivedAtMs: Long) {
    fun remainingAt(nowMs: Long): Long = (remainingMs - (nowMs - receivedAtMs).coerceAtLeast(0L)).coerceAtLeast(0L)
}

object IntermissionLines {
    /**
     * `INTERMISSION 0`, or `INTERMISSION 1 <remainingMs> <totalMs> <title>`; mirrors `intermissionLine` in the PC's
     * PhoneRemoteLibraryLines.kt (its PhoneRemoteIntermissionTest): change both together.
     */
    fun parse(line: String, nowMs: Long): ServerLine? {
        val parts = line.trim().split(' ')
        if (parts.size < 2 || parts[0] != "INTERMISSION") return null
        if (parts[1] != "1") return ServerLine.Intermission(null)
        if (parts.size < 5) return null
        val total = parts[3].toLongOrNull()?.coerceAtLeast(0L) ?: return null
        val remaining = parts[2].toLongOrNull()?.coerceIn(0L, total) ?: return null
        val title = parts[4].takeUnless { it == "-" || it.isBlank() }?.let(RemoteProtocol::decode).orEmpty()
        return ServerLine.Intermission(IntermissionInfo(title, remaining, total, nowMs))
    }

    /** "9:41", rounded up like the TV's own "Back in 9:41" (IntermissionRules.countdownLabel). */
    fun countdown(remainingMs: Long): String {
        val seconds = (remainingMs.coerceAtLeast(0L) + 999L) / 1_000L
        return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
    }
}
