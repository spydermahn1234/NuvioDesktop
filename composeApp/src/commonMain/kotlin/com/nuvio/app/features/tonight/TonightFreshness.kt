package com.nuvio.app.features.tonight

/*
 * fork:tonight - "Tonight, on Brain", phase 1: what the dealing modes have shown or had skipped, so the same
 * titles do not come round night after night. Pure; TonightLedger (TonightSettings.kt) keeps it per profile.
 */

/** A shown title stays dealable this long after it was first shown, so tonight's deal holds still. */
internal const val TONIGHT_STABLE_MS = 12 * 3_600_000L
private const val STARTED_REST_MS = 3 * 86_400_000L
private const val REST_MS = 21 * 86_400_000L
private const val FRESH_MIN = 12

/** One ledger entry. [skipped] titles (the user said no) rest at once, not after tonight. */
data class TonightSeen(val firstShownEpochMs: Long, val skipped: Boolean = false)

/** Both ends of a rest are counted from the first showing; a started title is back after three days. */
private fun TonightSeen.rests(started: Boolean, nowEpochMs: Long): Boolean {
    val age = nowEpochMs - firstShownEpochMs
    return if (skipped) age < REST_MS else age >= TONIGHT_STABLE_MS && age < (if (started) STARTED_REST_MS else REST_MS)
}

private fun Map<String, TonightSeen>.pruned(nowEpochMs: Long) = filterValues { nowEpochMs - it.firstShownEpochMs < REST_MS }

/** The ledger after [keys] were on screen. Within 12 hours the first time is kept; a later showing starts again. */
fun tonightShown(ledger: Map<String, TonightSeen>, keys: List<String>, nowEpochMs: Long): Map<String, TonightSeen> {
    val next = ledger.pruned(nowEpochMs).toMutableMap()
    for (key in keys) {
        val seen = next[key]
        if (seen == null || (!seen.skipped && nowEpochMs - seen.firstShownEpochMs >= TONIGHT_STABLE_MS)) {
            next[key] = TonightSeen(nowEpochMs)
        }
    }
    return next
}

fun tonightSkipped(ledger: Map<String, TonightSeen>, key: String, nowEpochMs: Long): Map<String, TonightSeen> =
    ledger.pruned(nowEpochMs) + (key to TonightSeen(nowEpochMs, skipped = true))

/**
 * [pool] without its resting titles, in the pool's order. When fewer than 12 are left, the longest-rested come
 * back to make up the number.
 */
fun tonightFresh(pool: List<TonightTitle>, ledger: Map<String, TonightSeen>, nowEpochMs: Long): List<TonightTitle> {
    val (resting, fresh) = pool.partition { ledger[it.key]?.rests(it.started, nowEpochMs) == true }
    if (fresh.size >= FRESH_MIN) return fresh
    val back = resting.sortedBy { ledger.getValue(it.key).firstShownEpochMs }.take(FRESH_MIN - fresh.size)
    val keys = (fresh + back).mapTo(HashSet()) { it.key }
    return pool.filter { it.key in keys }
}

/** One line per title: time, skipped flag, key, tab-separated. */
fun encodeTonightLedger(ledger: Map<String, TonightSeen>): String =
    ledger.entries.joinToString("\n") { (key, seen) -> "${seen.firstShownEpochMs}\t${if (seen.skipped) 1 else 0}\t$key" }

/** Lines that do not parse are dropped. */
fun decodeTonightLedger(text: String?): Map<String, TonightSeen> =
    text.orEmpty().lineSequence().mapNotNull { line ->
        val parts = line.split('\t', limit = 3)
        val first = parts[0].toLongOrNull()
        if (parts.size < 3 || first == null) null else parts[2] to TonightSeen(first, skipped = parts[1] == "1")
    }.toMap()
