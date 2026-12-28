// FORK (Spyder): fork:curator, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.curator

import kotlinx.serialization.Serializable

/*
 * fork:curator (Nick, Dec 28 2026) - The Curator: an editorial magazine inside Discover. An issue is a subject, an argument and
 * a few works with one note each. This file is what is kept; the rules are in CuratorRules, the pages in CuratorScreen.
 */

/** What a work is. A documentary is a film or a series underneath ([CuratorRef.type]). */
@Serializable
enum class CuratorKind { Film, Series, Documentary, Album }

@Serializable
enum class CuratorSource { Bundled, Commissioned, Weekly }

/**
 * One real work. Everything here comes from the app's own catalogues, never from the model. [mediaId] null: it is known by name
 * only and has to be matched before it can be played.
 */
@Serializable
data class CuratorRef(
    val key: String,
    val title: String,
    val year: Int? = null,
    val kind: CuratorKind = CuratorKind.Film,
    val artist: String? = null,
    val minutes: Int? = null,
    /** "meta" for what add-ons and TMDB know, "ytmusic" for an album. */
    val provider: String? = null,
    val mediaId: String? = null,
    /** The add-ons' own type, "movie" or "series". */
    val type: String? = null,
    val art: String? = null,
    val poster: String? = null,
) {
    val matched: Boolean get() = mediaId != null
}

@Serializable
data class CuratorPick(val key: String, val hook: String, val note: String)

@Serializable
data class CuratorLink(val from: String, val to: String, val text: String)

/** What the model writes, after CuratorRules.read has looked at it. */
@Serializable
data class CuratorText(
    val version: Int = 1,
    val title: String,
    val deck: String,
    val heading: String,
    val introduction: String,
    val coverKey: String,
    val picks: List<CuratorPick>,
    val links: List<CuratorLink> = emptyList(),
)

/** An edition. It never changes after it was kept; what the reader does with it is in [CuratorShelf]. */
@Serializable
data class CuratorIssue(
    val id: String,
    val number: Int,
    val createdAtMs: Long,
    val source: CuratorSource,
    val language: String = "en",
    val schema: Int = SCHEMA,
    val prompt: Int = CuratorRules.PROMPT_VERSION,
    /** The works it was written from. */
    val catalogue: List<CuratorRef>,
    val text: CuratorText,
) {
    fun ref(key: String): CuratorRef? = catalogue.firstOrNull { it.key == key }

    companion object { const val SCHEMA = 1 }
}

/** What the form holds; kept, so that leaving the page loses nothing. */
@Serializable
data class CuratorDraft(
    val subject: String = "",
    val kinds: List<CuratorKind> = listOf(CuratorKind.Film),
    val length: Int = 6,
    /** The works themselves, in their order, when the reader chose them before (fork:underground); nothing is searched for then. */
    val chosen: List<CuratorRef> = emptyList(),
)

/** One explicit confirmation, written down before anything is sent. */
@Serializable
enum class CuratorAttemptState { Reserved, Sent, Done, Failed }

@Serializable
data class CuratorAttempt(val id: String, val state: CuratorAttemptState, val atMs: Long, val issue: String? = null)

/** The reader's own side of the archive, one for each profile. */
@Serializable
data class CuratorShelf(
    /** Issue id to when it was saved. */
    val savedIssues: Map<String, Long> = emptyMap(),
    /** "issue|key" to when it was saved. */
    val savedPicks: Map<String, Long> = emptyMap(),
    /** The notes read of each issue. */
    val read: Map<String, Set<String>> = emptyMap(),
    /** The note opened last in each issue. */
    val opened: Map<String, String> = emptyMap(),
    /** "issue|key" of picks put away with "Hide pick". */
    val hidden: Set<String> = emptySet(),
    /** What a pick known by name only turned out to be, by "issue|key". */
    val matches: Map<String, CuratorRef> = emptyMap(),
    val draft: CuratorDraft = CuratorDraft(),
    /** What The Underground handed over; it is on the form in place of [draft], which stays as it was. */
    val handed: CuratorDraft? = null,
    /** The issue that each wish led to, by CuratorRules.signature. */
    val made: Map<String, String> = emptyMap(),
    /** By "manual|<draft id>" and "weekly|<Monday>". */
    val attempts: Map<String, CuratorAttempt> = emptyMap(),
    /** A new issue on the first visit of each week. Off until it is chosen. */
    val weekly: Boolean = false,
    /** The library and Discover's rows may choose which works are offered. */
    val personal: Boolean = true,
) {
    /** What the form is about. */
    val form: CuratorDraft get() = handed ?: draft

    fun withForm(edit: (CuratorDraft) -> CuratorDraft): CuratorShelf = if (handed != null) copy(handed = edit(handed)) else copy(draft = edit(draft))
}
