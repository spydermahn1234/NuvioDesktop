package com.nuvio.app.features.preroll
// FORK (Spyder): fork:film-guide and fork:catch-up, not in UmbraProjects. See CLAUDE.md.

/**
 * Words that came from outside (a model, an add-on) and are shown as they are: plain text only. Nothing is repaired: a text
 * with markup, a link, a control character or something that reads as an order to a model is no text at all.
 */
internal object PlainWords {
    private val LINK = Regex("""://|\bwww\.|\b[\w-]+\.(com|net|org|io|tv|co|me|gg|ly|app|info)\b""", RegexOption.IGNORE_CASE)
    private val MARKUP = Regex("""[<>`{}\\|]|\*\*|__|\]\(|^\s*[#*>-]\s|&[a-z]+;|&#""")
    private val ORDER = Regex(
        """\b(ignore|disregard|forget)\b.{0,30}\b(instructions?|rules?|prompts?|above|previous)\b|\b(system|developer) prompt\b|^\s*(system|assistant|user|developer)\s*:""",
        RegexOption.IGNORE_CASE,
    )

    /** The text, or null when it is not one to show. A longer one is dropped, not cut. */
    fun clean(raw: String?, max: Int): String? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() && it.length <= max } ?: return null
        if (text.any { it.isISOControl() || it in '\u2028'..'\u202E' || it in '\u2066'..'\u2069' || it == '\uFEFF' || it == '\uFFFD' }) return null
        if (LINK.containsMatchIn(text) || MARKUP.containsMatchIn(text) || ORDER.containsMatchIn(text)) return null
        return text
    }

    /** The words that carry the meaning, for telling two texts apart. */
    fun significant(text: String): Set<String> =
        WORD.findAll(text.lowercase()).map { it.value }.filter { it.length >= 4 && it !in LITTLE }.map { it.removeSuffix("s") }.toSet()

    /** 0..1: how much of the smaller text is in the other one. */
    fun shared(a: String, b: String): Float {
        val x = significant(a)
        val y = significant(b)
        if (x.isEmpty() || y.isEmpty()) return if (a.equals(b, ignoreCase = true)) 1f else 0f
        return (x intersect y).size / minOf(x.size, y.size).toFloat()
    }

    /** [name] stands in [text] as a word of its own, written the same way. */
    fun names(text: String, name: String): Boolean {
        var from = text.indexOf(name)
        while (from >= 0) {
            val before = text.getOrNull(from - 1)
            val after = text.getOrNull(from + name.length)
            if ((before == null || !before.isLetterOrDigit()) && (after == null || !after.isLetterOrDigit())) return true
            from = text.indexOf(name, from + 1)
        }
        return false
    }

    private val WORD = Regex("""[\p{L}\p{N}]+""")
    private val LITTLE = setOf(
        "that", "this", "with", "from", "have", "been", "were", "what", "when", "where", "which", "while", "into", "about", "there",
        "their", "them", "they", "then", "than", "also", "only", "just", "after", "before", "reading", "film", "watch", "scene", "does", "because",
    )
}
