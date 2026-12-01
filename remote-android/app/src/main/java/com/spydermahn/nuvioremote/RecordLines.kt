package com.spydermahn.nuvioremote
// FORK (Spyder): Nick's Side A, side B, not in UmbraProjects. See CLAUDE.md.

/**
 * fork:side-a-side-b - an album playing as a record on the TV, from its `RECORD 1` line: the side's letter, whether it
 * waits at the end of the side to be turned over (the phone then shows Turn it over, which sends FLIP), and the album.
 */
data class RecordInfo(val side: Char, val awaitingFlip: Boolean, val title: String) {
    /** The side that plays once it is turned over. */
    val nextSide: Char get() = side + 1
}

object RecordLines {
    /**
     * `RECORD 0`, or `RECORD 1 <side> <awaiting> <title>`; mirrors `recordLine` in the PC's PhoneRemoteLibraryLines.kt
     * (its PhoneRemoteRecordTest): change both together.
     */
    fun parse(line: String): ServerLine? {
        val parts = line.trim().split(' ')
        if (parts.size < 2 || parts[0] != "RECORD") return null
        if (parts[1] != "1") return ServerLine.Record(null)
        if (parts.size < 5) return null
        val side = parts[2].singleOrNull()?.takeIf { it in 'A'..'Z' } ?: return null
        val awaiting = when (parts[3]) { "1" -> true; "0" -> false; else -> return null }
        val title = parts[4].takeUnless { it == "-" || it.isBlank() }?.let(RemoteProtocol::decode).orEmpty()
        return ServerLine.Record(RecordInfo(side, awaiting, title))
    }
}
