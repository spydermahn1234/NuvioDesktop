package com.nuvio.app.features.home.fanart

/** A non-navigation key used to wake a hidden gallery must never also activate a title. */
internal class FanartWakePress<K : Any> {
    private var waking: K? = null

    fun begin(key: K) { waking = key }

    /** Consume repeated down events and the original key's release; then the next press is normal. */
    fun consume(key: K, down: Boolean): Boolean {
        if (key != waking) return false
        if (!down) clear()
        return true
    }

    fun clear() { waking = null }
}
