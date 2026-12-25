package com.nuvio.app.features.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay

/** The [names] (channel names) that hold [text], those that start with it first. */
internal fun channelPredictions(text: String, names: Sequence<String>): List<String> {
    val typed = text.trim()
    if (typed.isEmpty()) return emptyList()
    return names.map { it.trim() }
        .filter { it.contains(typed, ignoreCase = true) && !it.equals(typed, ignoreCase = true) }
        .distinctBy { it.lowercase() }
        .sortedBy { !it.startsWith(typed, ignoreCase = true) }
        .take(MAX_BAR_PREDICTIONS)
        .toList()
}

/** The bar's panel lists at most this many. */
internal const val MAX_BAR_PREDICTIONS = 8
