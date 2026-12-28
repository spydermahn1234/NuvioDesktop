// FORK UI (Spyder): The Underground, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.underground

import co.touchlab.kermit.Logger
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Keeps The Underground's records across starts. The profile is named every time, so that a late write never lands in another's. */
internal expect object UndergroundStorage {
    fun getString(key: String, profile: Int): String?
    fun putString(key: String, value: String, profile: Int)
}

/** Something that was opened here. */
@Serializable
internal data class UgSeen(val ref: UgRef, val atMs: Long, val depth: Double? = null, val measuredBy: String? = null)

@Serializable
internal data class UgSaved(val ref: UgRef, val atMs: Long, val reason: String = "")

/** What the user last did here. */
@Serializable
internal data class UgDesk(val settings: UgSettings = UgSettings(), val type: UgType = UgType.Films, val seeds: Map<UgType, UgRef> = emptyMap(), val albums: Boolean = false, val journey: String? = null)

/** An issue for The Curator that was not handed over yet. */
@Serializable
internal data class UgDraft(val id: String, val title: String, val stops: List<UgStop>, val atMs: Long = 0)

@Serializable
internal data class UgStop(val ref: UgRef, val album: UgAlbum? = null)

/** A record on YouTube Music: [id] is its page there. */
@Serializable
internal data class UgAlbum(val id: String, val title: String, val year: String? = null, val kind: String? = null, val cover: String? = null)

/** A note that ChatGPT wrote, by its key; [reason] is null when an answer was asked for and none could be used. */
@Serializable
internal data class UgNote(val key: String, val reason: String? = null, val caveat: String? = null, val atMs: Long = 0)

/**
 * The records of one profile. Each kind is a value of its own in the store, written whole. One record that cannot be read is left
 * out, and the others stay.
 */
internal class UndergroundStore(val profile: Int, private val load: (String) -> String?, private val save: (String, String) -> Unit) {
    private val log = Logger.withTag("Underground")

    var desk: UgDesk = one("desk", UgDesk.serializer(), UgDesk()).let { it.copy(settings = it.settings.sound()) }
        set(value) { if (value != field) { field = value; write("desk", JSON.encodeToJsonElement(UgDesk.serializer(), value)) } }
    var journeys: List<UgJourney> = many("journeys", UgJourney.serializer()).filter(UgJourneys::sound).distinctBy { it.id }
        set(value) { if (value != field) { field = value; put("journeys", UgJourney.serializer(), value) } }
    var picks: List<UgSaved> = many("picks", UgSaved.serializer()).distinctBy { it.ref.key }
        set(value) { if (value != field) { field = value; put("picks", UgSaved.serializer(), value) } }
    var history: List<UgSeen> = many("history", UgSeen.serializer())
        set(value) { val cut = value.take(HISTORY); if (cut != field) { field = cut; put("history", UgSeen.serializer(), cut) } }
    /** Not for me: ref keys. */
    var rejected: List<UgRef> = many("rejected", UgRef.serializer())
        set(value) { if (value != field) { field = value; put("rejected", UgRef.serializer(), value) } }
    var drafts: List<UgDraft> = many("drafts", UgDraft.serializer())
        set(value) { val cut = value.take(DRAFTS); if (cut != field) { field = cut; put("drafts", UgDraft.serializer(), cut) } }
    var notes: List<UgNote> = many("notes", UgNote.serializer())
        set(value) { val cut = value.take(NOTES); if (cut != field) { field = cut; put("notes", UgNote.serializer(), cut) } }

    private fun read(key: String): JsonElement? = runCatching {
        load(key)?.let { JSON.parseToJsonElement(it).jsonObject }?.takeIf { it["version"]?.jsonPrimitive?.int in 1..VERSION }?.get("value")
    }.onFailure { log.w { "$key cannot be read (${it::class.simpleName}); starting empty" } }.getOrNull()

    private fun <T> one(key: String, of: KSerializer<T>, none: T): T = read(key)?.let { runCatching { JSON.decodeFromJsonElement(of, it) }.getOrNull() } ?: none

    private fun <T> many(key: String, of: KSerializer<T>): List<T> {
        val all = runCatching { read(key)?.jsonArray }.getOrNull() ?: return emptyList()
        val good = all.mapNotNull { runCatching { JSON.decodeFromJsonElement(of, it) }.getOrNull() }
        if (good.size < all.size) log.w { "$key: ${all.size - good.size} of ${all.size} cannot be read and are left out" }
        return good
    }

    private fun <T> put(key: String, of: KSerializer<T>, all: List<T>) = write(key, JSON.encodeToJsonElement(ListSerializer(of), all))

    private fun write(key: String, value: JsonElement) {
        val whole: JsonObject = buildJsonObject { put("version", VERSION); put("value", value) }
        runCatching { save(key, whole.toString()) }.onFailure { log.w { "$key could not be kept (${it::class.simpleName})" } }
    }

    companion object {
        const val VERSION = 1
        private const val HISTORY = 400
        private const val DRAFTS = 20
        private const val NOTES = 300
        private val JSON = Json { ignoreUnknownKeys = true; encodeDefaults = false }

        fun of(profile: Int) = UndergroundStore(profile, { UndergroundStorage.getString(it, profile) }, { key, value -> UndergroundStorage.putString(key, value, profile) })
    }
}
