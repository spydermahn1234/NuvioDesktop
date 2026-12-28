// FORK (Spyder): fork:morning-after, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday.morning

import co.touchlab.kermit.Logger
import com.nuvio.app.features.curator.CuratorDisk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

internal expect object MorningStorage : CuratorDisk {
    override fun load(profile: Int, key: String): String?
    override fun save(profile: Int, key: String, value: String?)
    override fun saveNow(profile: Int, key: String, value: String): Boolean
}

internal data class MorningKept(val profile: Int, val issues: List<MorningIssue>, val reader: MorningReader)

/**
 * fork:morning-after - the issues, once for all profiles, and what the open profile did with them, apart. A record that cannot be read, or that a later
 * Nuvio wrote, is left out of the pages, written back as it was, and its number is not given away.
 */
internal class MorningStore(private val disk: CuratorDisk) {
    private val log = Logger.withTag("MorningAfter")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = Any()
    private var foreign: List<JsonElement> = emptyList()
    private var loaded = false
    private val _state = MutableStateFlow(MorningKept(NOBODY, emptyList(), MorningReader()))
    val state: StateFlow<MorningKept> = _state.asStateFlow()

    private fun issues(): List<MorningIssue> {
        if (loaded) return _state.value.issues
        loaded = true
        val set = ArrayList<JsonElement>()
        val listed = runCatching { disk.load(SHARED, ISSUES)?.let { json.parseToJsonElement(it) as JsonArray } }.onFailure {
            log.w { "the issues could not be read and were put aside" }
            runCatching { disk.save(SHARED, "$ISSUES$ASIDE", disk.load(SHARED, ISSUES)) }
        }.getOrNull().orEmpty()
        val read = listed.mapNotNull { e -> runCatching { json.decodeFromJsonElement(MorningIssue.serializer(), e).also { check(it.schema <= MorningIssue.SCHEMA) } }.onFailure { set += e }.getOrNull() }
        foreign = set
        if (set.isNotEmpty()) log.w { "${set.size} issues are not for this version" }
        return read.distinctBy { it.feed to it.id }
    }

    /** The highest number of each season among the records that are only carried along. */
    private fun reserved(): Map<String, Int> = foreign.mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        runCatching { o["season"]!!.jsonPrimitive.contentOrNull!! to o["number"]!!.jsonPrimitive.intOrNull!! }.getOrNull()
    }.groupBy({ it.first }, { it.second }).mapValues { it.value.max() }

    private fun reader(profile: Int): MorningReader = runCatching { disk.load(profile, READER)?.let { json.decodeFromString(MorningReader.serializer(), it) } }.onFailure {
        // Nothing is open then: a result is rather hidden twice than shown once too often.
        log.w { "what was opened could not be read" }
    }.getOrNull() ?: MorningReader()

    fun open(profile: Int) = synchronized(lock) { if (_state.value.profile != profile || !loaded) _state.value = MorningKept(profile, issues(), reader(profile)) }

    /** The profile was left. The issues are everyone's; what was opened goes with the profile. */
    fun close() = synchronized(lock) { _state.value = _state.value.copy(profile = NOBODY, reader = MorningReader()) }

    /** A profile was removed: the next one with its number starts with everything hidden. */
    fun forget(profile: Int) = synchronized(lock) {
        runCatching { disk.save(profile, READER, null) }
        if (_state.value.profile == profile) _state.value = _state.value.copy(reader = MorningReader())
    }

    /** One change of the issues, whole or not at all. True: something new is on the disk; a later time for the same answer is only remembered. */
    fun issues(edit: (List<MorningIssue>, Map<String, Int>) -> List<MorningIssue>): Boolean = synchronized(lock) {
        val now = issues()
        val next = edit(now, reserved())
        if (next == now) { if (_state.value.issues !== now) _state.value = _state.value.copy(issues = now); return false }
        _state.value = _state.value.copy(issues = next)
        val real = next.map { it.copy(revision = 0L) } != now.map { it.copy(revision = 0L) }
        if (real) runCatching { disk.save(SHARED, ISSUES, JsonArray(next.map { json.encodeToJsonElement(MorningIssue.serializer(), it) } + foreign).toString()) }.onFailure { log.w { "the issues could not be kept (${it::class.simpleName})" } }
        real
    }

    /** [profile]: whose it is. One that is not open any more is left alone. */
    fun read(profile: Int = _state.value.profile, edit: (MorningReader) -> MorningReader) = synchronized(lock) {
        val now = _state.value
        if (profile == NOBODY || now.profile != profile) return
        val next = edit(now.reader)
        if (next == now.reader) return
        _state.value = now.copy(reader = next)
        runCatching { disk.save(profile, READER, json.encodeToString(MorningReader.serializer(), next)) }.onFailure { log.w { "what was opened could not be kept (${it::class.simpleName})" } }
        Unit
    }

    fun reveal(key: String, watched: Boolean, now: Long) = read { r -> r.copy(access = r.access + (key to (r.access[key] ?: MorningAccess(true)).copy(open = true, watched = watched, at = now))) }
    fun hide(key: String, now: Long) = read { r -> r.access[key]?.let { r.copy(access = r.access + (key to it.copy(open = false, watched = false, page = null, at = now))) } ?: r }
    fun page(key: String, page: String) = read { r -> r.access[key]?.takeIf { it.open && it.page != page }?.let { r.copy(access = r.access + (key to it.copy(page = page))) } ?: r }
    fun note(profile: Int, print: String, text: String) = read(profile) { r -> r.copy(notes = (r.notes - print).entries.toList().takeLast(NOTES - 1).associate { it.key to it.value } + (print to text)) }

    companion object {
        const val NOBODY = Int.MIN_VALUE
        /** Not a profile: those begin at 0. */
        const val SHARED = -1
        const val ISSUES = "issues"
        const val READER = "reader"
        const val ASIDE = "_unreadable"
        private const val NOTES = 40
    }
}
