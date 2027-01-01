package com.nuvio.app.features.music.fanart

/** Session-only cache and budget. No background review, sign-in, provider fallback or retry. */
internal class StageAiReviewCache {
    data class Key(val profile: Int, val accountRevision: Int, val model: String, val shot: StageAiReviewRules.Shot,
                   val owner: StageCoachOwner? = null, val contextRevision: Int = 0)
    private val answers = LinkedHashMap<Key, StageAiReviewRules.Advice>()
    private val attempted = LinkedHashSet<Key>()
    private var previous = Long.MIN_VALUE

    fun cached(key: Key) = synchronized(this) { answers[key] }

    /** One explicit attempt per snapshot, 60 seconds apart across all reviews. */
    fun begin(key: Key, now: Long): Boolean = synchronized(this) {
        if (key in attempted || (previous != Long.MIN_VALUE && now - previous < 60_000L)) return@synchronized false
        previous = now
        attempted += key
        while (attempted.size > 128) attempted.remove(attempted.first())
        true
    }

    fun keep(key: Key, answer: StageAiReviewRules.Advice) = synchronized(this) {
        answers[key] = answer
        while (answers.size > 64) answers.remove(answers.keys.first())
    }
}

internal val stageAiReviewBook = StageAiReviewCache()
