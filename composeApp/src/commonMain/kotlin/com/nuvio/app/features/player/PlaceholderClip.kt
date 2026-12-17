package com.nuvio.app.features.player
// FORK (Spyder): Nick's player, not in UmbraProjects. See CLAUDE.md.

/**
 * fork:placeholder-clip - some debrid services answer a torrent that is not cached yet with a short clip ("Torrent is
 * being downloaded to debrid...") in place of the film. The known clip links are caught before they play
 * (ProviderDiagnosticVideo); this catches the rest by their length: a clip far shorter than the film or episode it
 * stands in for.
 */
object PlaceholderClipRules {
    /** Never longer than this: the clips seen run about 30 s. */
    const val MAX_CLIP_MS = 120_000L

    /** With no runtime to compare against, only a clip this short counts. */
    const val MAX_CLIP_UNKNOWN_RUNTIME_MS = 45_000L

    /** A real film or episode is at least this long, so a clip a tenth of it or less is not the thing itself. */
    const val MIN_EXPECTED_MINUTES = 10

    fun looksLikePlaceholder(durationMs: Long, expectedMinutes: Int?): Boolean {
        if (durationMs <= 0L || durationMs > MAX_CLIP_MS) return false
        val expected = expectedMinutes?.takeIf { it > 0 }
            ?: return durationMs <= MAX_CLIP_UNKNOWN_RUNTIME_MS
        return expected >= MIN_EXPECTED_MINUTES && durationMs * 10 <= expected * 60_000L
    }

    const val TITLE = "Still downloading"
    const val LINE = "This source is a short placeholder: your debrid service has not finished downloading it yet."
    val CHOICES = listOf("Other sources", "Play it anyway")
}

/** The question card, drawn by the player HUD's choice card; its answer comes back through [answer]. */
object PlaceholderClipCard {
    /** Set by the desktop app (Main.kt): title, line, choices, focused choice. */
    var showChoice: ((String, String, List<String>, Int) -> Unit)? = null

    private var pending: ((Int) -> Unit)? = null

    fun ask(onAnswer: (Int) -> Unit) {
        pending = onAnswer
        showChoice?.invoke(PlaceholderClipRules.TITLE, PlaceholderClipRules.LINE, PlaceholderClipRules.CHOICES, 0)
            ?: run { pending = null; onAnswer(0) }
    }

    /** True when the card was this one's, so no other owner of the choice card takes the answer. */
    fun answer(index: Int): Boolean {
        val take = pending ?: return false
        pending = null
        take(index)
        return true
    }

    fun clear() {
        pending = null
    }
}
