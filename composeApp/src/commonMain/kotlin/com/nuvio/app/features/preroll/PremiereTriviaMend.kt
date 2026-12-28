// FORK (Spyder): Nick's premiere, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.preroll

import kotlinx.serialization.json.JsonObject

/**
 * fork:premiere-trivia - an answer that is not JSON as a whole, read item by item. A model forgets a comma between two items, or
 * puts a film's name in plain quotes inside a sentence. What still cannot be read is null; nothing is guessed.
 */
internal object PremiereTriviaMend {
    /** An item has no other object inside, so each one starts at a brace before one of its own names. */
    private val START = Regex("""\{\s*"(?:kind|type|topic|difficulty|heading|question|body)"\s*:""")

    fun items(raw: String): List<JsonObject?> {
        val starts = START.findAll(raw).map { it.range.first }.toList()
        return starts.mapIndexed { i, start -> item(raw.substring(start, starts.getOrNull(i + 1) ?: raw.length)) }
    }

    private fun item(chunk: String): JsonObject? {
        // After the last item there are the braces of the whole answer too: its own is the first that makes it readable.
        val ends = chunk.indices.filter { chunk[it] == '}' }.take(4)
        for (end in ends) extractJsonObject(chunk.substring(0, end + 1))?.let { return it }
        for (end in ends) extractJsonObject(escaped(chunk.substring(0, end + 1)))?.let { return it }
        return null
    }

    /** Puts a backslash before each quote that stands inside a text: one that neither a name nor a value can end with. */
    fun escaped(item: String): String = buildString {
        var inside = false
        for (i in item.indices) {
            val c = item[i]
            if (c != '"' || (i > 0 && item[i - 1] == '\\')) { append(c); continue }
            if (!inside) { inside = true; append(c); continue }
            if (ends(item, i)) { inside = false; append(c) } else append("\\\"")
        }
    }

    private fun ends(item: String, quote: Int): Boolean {
        val next = (quote + 1 until item.length).firstOrNull { !item[it].isWhitespace() } ?: return true
        return when (item[next]) {
            ':', '}', ']' -> true
            // A comma ends a value only when another name or value begins after it.
            ',' -> (next + 1 until item.length).firstOrNull { !item[it].isWhitespace() }?.let { item[it] == '"' } ?: true
            else -> false
        }
    }
}
