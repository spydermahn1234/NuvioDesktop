package com.nuvio.app.features.music.library

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** A documented credit or artist relationship, never a similarity guess. */
internal data class DiscoverConnection(
    val artist: String,
    val mbid: String?,
    val evidence: String,
    val source: String = "MusicBrainz",
)

private val mbIdPattern = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
internal fun discoverMbId(id: String?): String? = id?.takeIf(mbIdPattern::matches)

private fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf(String::isNotEmpty)

/** Do not assert a match for two artists with the same name. */
internal fun discoverArtistIdentity(name: String, hits: List<MbArtistHit>): String? {
    val key = genreKey(name)
    if (key.isBlank()) return null
    val exact = hits.filter { genreKey(it.name) == key || it.aliases.any { alias -> genreKey(alias) == key } }
        .distinctBy { it.id }
    val hit = exact.singleOrNull()?.takeIf { it.score >= 90 } ?: return null
    return discoverMbId(hit.id)
}

internal fun discoverRelationLabel(type: String): String? = when (type.lowercase()) {
    "member of band" -> "Band membership"
    "collaboration", "collaborated with" -> "Collaboration"
    "influenced by", "influence", "was influenced by" -> "Musical influence"
    "producer", "produced", "producer for" -> "Production connection"
    "composer", "writer", "lyricist" -> "Writing connection"
    "supporting musician", "supporting artist", "instrumental supporting musician", "vocal supporting musician" -> "Performance connection"
    "subgroup" -> "Related group"
    "founder" -> "Band founder"
    "artist rename" -> "Previous or later project"
    "teacher" -> "Music teacher or student"
    "tribute", "tribute to" -> "Tribute"
    else -> null
}

/** Null means bad/mismatched response. Empty means no supported, documented relationships. */
internal fun parseDiscoverConnections(body: String, mbid: String): List<DiscoverConnection>? {
    val root = runCatching { Json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
    if (!mbid.equals(root.string("id"), ignoreCase = true)) return null
    val relations = root["relations"] as? JsonArray ?: return null
    return relations.mapNotNull { raw ->
        val relation = raw as? JsonObject ?: return@mapNotNull null
        val label = relation.string("type")?.let(::discoverRelationLabel) ?: return@mapNotNull null
        val artist = relation["artist"] as? JsonObject ?: return@mapNotNull null
        val id = discoverMbId(artist.string("id")) ?: return@mapNotNull null
        if (id.equals(mbid, ignoreCase = true)) return@mapNotNull null
        val name = artist.string("name") ?: return@mapNotNull null
        DiscoverConnection(name, id, label)
    }.distinctBy { it.mbid }.take(24)
}

/** Actual album personnel: credits are precise; don't label all of them as a collaboration. */
internal fun discoverCreditConnections(album: AlbumCredits?, currentArtist: String): List<DiscoverConnection> {
    if (album == null || !album.found || genreKey(album.artist) != genreKey(currentArtist)) return emptyList()
    val priority = listOf(CreditKind.Producer, CreditKind.Player, CreditKind.Writer)
    return album.credits.filter { it.kind in priority && genreKey(it.person) != genreKey(currentArtist) && discoverMbId(it.mbid) != null }
        .sortedBy { priority.indexOf(it.kind) }
        .distinctBy { it.mbid }
        .map {
            val role = when (it.kind) {
                CreditKind.Producer -> "Producer"
                CreditKind.Player -> "Performer"
                CreditKind.Writer -> "Writer"
                else -> it.kind.label
            }
            DiscoverConnection(it.person, it.mbid, "$role on ${album.album}")
        }.take(24)
}

/** Older installed indexes retained URL relationships only. Never mistake those for a verified empty answer. */
internal fun parseOfflineDiscoverConnections(body: String, mbid: String): List<DiscoverConnection>? {
    val root = runCatching { Json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
    if ((root["discover-relations"] as? JsonPrimitive)?.content != "true") return null
    return parseDiscoverConnections(body, mbid)
}
