// FORK (Spyder): fork:curator, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.curator

import co.touchlab.kermit.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement

/** Where the archive is kept, each profile for itself. */
internal interface CuratorDisk {
    fun load(profile: Int, key: String): String?
    fun save(profile: Int, key: String, value: String?)

    /** Writes at once and looks whether it is there; false: it is not. */
    fun saveNow(profile: Int, key: String, value: String): Boolean
}

internal expect object CuratorStorage : CuratorDisk {
    override fun load(profile: Int, key: String): String?
    override fun save(profile: Int, key: String, value: String?)
    override fun saveNow(profile: Int, key: String, value: String): Boolean
}

internal data class CuratorArchiveState(val profile: Int, val issues: List<CuratorIssue>, val shelf: CuratorShelf) {
    fun issue(id: String): CuratorIssue? = issues.firstOrNull { it.id == id }
}

/**
 * The issues and what each reader did with them. [state] is the profile that is open; a change can also be made for another one,
 * which is how an issue that was still being written when the profile changed gets to the one who asked for it.
 */
internal class CuratorArchive(private val disk: CuratorDisk) {
    private val log = Logger.withTag("Curator")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = Any()
    private val _state = MutableStateFlow(CuratorArchiveState(NOBODY, CuratorRules.ordered(CuratorBundled.ALL), CuratorShelf()))
    val state: StateFlow<CuratorArchiveState> = _state.asStateFlow()

    /** Issues on the screen now: never thrown away. */
    @kotlin.concurrent.Volatile
    var reading: Set<String> = emptySet()

    fun open(profile: Int) = synchronized(lock) { if (_state.value.profile != profile) _state.value = load(profile) }

    /** The profile was left: nothing of it stays in memory. */
    fun close() = synchronized(lock) {
        reading = emptySet()
        _state.value = CuratorArchiveState(NOBODY, CuratorRules.ordered(CuratorBundled.ALL), CuratorShelf())
    }

    private fun load(profile: Int): CuratorArchiveState {
        var broken = 0
        val set = ArrayList<JsonElement>()
        val listed = runCatching { disk.load(profile, ISSUES)?.let { json.parseToJsonElement(it) as JsonArray } }
            .onFailure { broken++; runCatching { disk.save(profile, "$ISSUES$ASIDE", disk.load(profile, ISSUES)) } }.getOrNull().orEmpty()
        val issues = listed.mapNotNull { element ->
            runCatching { json.decodeFromJsonElement(CuratorIssue.serializer(), element).also { check(it.schema <= CuratorIssue.SCHEMA && it.text.picks.isNotEmpty()) } }
                .onFailure { broken++; set += element }.getOrNull()
        }
        // One that cannot be read is put aside by itself: the others stay.
        if (set.isNotEmpty()) runCatching { disk.save(profile, "$ISSUES$ASIDE", JsonArray(set).toString()) }
        val shelf = runCatching { disk.load(profile, SHELF)?.let { json.decodeFromString(CuratorShelf.serializer(), it) } }
            .onFailure { broken++; runCatching { disk.save(profile, "$SHELF$ASIDE", disk.load(profile, SHELF)) } }.getOrNull() ?: CuratorShelf()
        if (broken > 0) log.w { "$broken entries could not be read and were put aside" }
        return CuratorArchiveState(profile, CuratorRules.ordered(CuratorBundled.ALL + issues.filter { it.source != CuratorSource.Bundled }), shelf)
    }

    private fun of(profile: Int): CuratorArchiveState = _state.value.takeIf { it.profile == profile } ?: load(profile)

    fun peek(profile: Int): CuratorArchiveState = synchronized(lock) { of(profile) }

    private fun show(next: CuratorArchiveState) {
        if (_state.value.profile == next.profile) _state.value = next
    }

    private fun shelfText(shelf: CuratorShelf) = json.encodeToString(CuratorShelf.serializer(), shelf)
    private fun issuesText(issues: List<CuratorIssue>) = JsonArray(issues.filter { it.source != CuratorSource.Bundled }.map { json.encodeToJsonElement(CuratorIssue.serializer(), it) }).toString()

    /** Changes what the reader did. What cannot be written stays for this session. */
    fun change(profile: Int = _state.value.profile, edit: (CuratorShelf) -> CuratorShelf) = synchronized(lock) {
        val now = of(profile)
        val next = now.copy(shelf = edit(now.shelf))
        if (next.shelf == now.shelf) return@synchronized
        show(next)
        if (profile != NOBODY) runCatching { disk.save(profile, SHELF, shelfText(next.shelf)) }.onFailure { log.w { "the shelf could not be kept (${it::class.simpleName})" } }
    }

    /** Writes an attempt down before anything is sent; false when it is not on the disk, and then nothing may be sent. */
    fun reserve(profile: Int, key: String, attempt: CuratorAttempt): Boolean = synchronized(lock) {
        val now = of(profile)
        if (key in now.shelf.attempts) return@synchronized false
        val manual = now.shelf.attempts.filterKeys { !it.startsWith("weekly|") }.entries.sortedByDescending { it.value.atMs }.take(ATTEMPTS)
        val weekly = now.shelf.attempts.filterKeys { it.startsWith("weekly|") }.entries.sortedByDescending { it.key }.take(ATTEMPTS)
        val next = now.copy(shelf = now.shelf.copy(attempts = (manual + weekly).associate { it.key to it.value } + (key to attempt)))
        val kept = runCatching { disk.saveNow(profile, SHELF, shelfText(next.shelf)) }.getOrDefault(false)
        if (kept) show(next) else runCatching { disk.save(profile, SHELF, shelfText(now.shelf)) }
        kept
    }

    /** Adds an issue: its id and number are given here, once it is on the disk. Null when it could not be written; all is then as before. */
    fun commit(profile: Int, atMs: Long, make: (id: String, number: Int) -> CuratorIssue, then: (CuratorShelf, CuratorIssue) -> CuratorShelf): CuratorIssue? = synchronized(lock) {
        val now = of(profile)
        val number = CuratorRules.nextNumber(now.issues)
        val issue = make("i$number-${atMs.toString(36)}", number)
        val shelf = then(now.shelf, issue)
        val issues = CuratorRules.kept(now.issues + issue, shelf, reading + issue.id)
        if (!runCatching { disk.saveNow(profile, ISSUES, issuesText(issues)) }.getOrDefault(false)) {
            runCatching { disk.save(profile, ISSUES, issuesText(now.issues)) }
            return@synchronized null
        }
        val alive = issues.mapTo(HashSet()) { it.id }
        val tidy = shelf.copy(
            read = shelf.read.filterKeys { it in alive }, opened = shelf.opened.filterKeys { it in alive },
            matches = shelf.matches.filterKeys { it.substringBeforeLast('|') in alive }, hidden = shelf.hidden.filterTo(HashSet()) { it.substringBeforeLast('|') in alive },
            made = shelf.made.filterValues { it in alive },
        )
        show(CuratorArchiveState(profile, issues, tidy))
        runCatching { disk.save(profile, SHELF, shelfText(tidy)) }
        issue
    }

    companion object {
        const val NOBODY = Int.MIN_VALUE
        const val ISSUES = "issues"
        const val SHELF = "shelf"
        const val ASIDE = "_unreadable"
        private const val ATTEMPTS = 20
    }
}
