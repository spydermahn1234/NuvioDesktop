// FORK (Spyder): fork:read-the-room, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.tonight.room

import com.nuvio.app.features.iptv.IptvEpgRepository
import com.nuvio.app.features.iptv.IptvRepository
import com.nuvio.app.features.tonight.ByteOption
import com.nuvio.app.features.tonight.ByteSection
import com.nuvio.app.features.tonight.ByteView
import com.nuvio.app.features.tonight.TonightTitle
import java.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/** When somebody is free, and until when that may be believed. */
internal data class RoomContext(val fromMs: Long, val finishMs: Long, val workTomorrow: Boolean?, val blocked: List<LongRange>, val expiresMs: Long)

/**
 * fork:read-the-room - the shape a free/busy source would have to have. **No such source exists yet**: Spyder's Brain sends none, so nothing in
 * Nuvio calls [read] but its test, and the Privacy page says "Not available". It is here so that one can be added without a new door.
 */
internal object RoomContextRules {
    private const val AHEAD = 2 * MINUTE
    private const val LONGEST = 24 * 60 * MINUTE

    fun read(text: String, profile: String, zone: String, nowMs: Long, allowed: Boolean): RoomContext? = runCatching {
        require(allowed)
        val o = Json.parseToJsonElement(text).jsonObject
        fun say(key: String) = (o[key] as? JsonPrimitive)?.contentOrNull ?: error(key)
        fun at(key: String) = Instant.parse(say(key)).toEpochMilli()
        require((o["schemaVersion"] as? JsonPrimitive)?.intOrNull == 1 && say("profileKey") == profile && say("zone") == zone)
        val issued = at("issuedAt")
        val expires = at("expiresAt")
        val from = at("availableFrom")
        val finish = at("finishBy")
        require(issued <= nowMs + AHEAD && expires > nowMs && expires > issued && expires - issued <= LONGEST)
        require(finish > from && finish - from <= LONGEST && finish > nowMs)
        val blocked = (o["blocked"] as? JsonArray).orEmpty().map { b ->
            val slot = b.jsonObject
            val start = Instant.parse((slot.getValue("start") as JsonPrimitive).content).toEpochMilli()
            val end = Instant.parse((slot.getValue("end") as JsonPrimitive).content).toEpochMilli()
            require(end > start && end - start <= LONGEST)
            start until end
        }
        require(blocked.zipWithNext().all { (a, b) -> b.first > a.last })
        RoomContext(from, finish, (o["workTomorrow"] as? JsonPrimitive)?.booleanOrNull, blocked, expires)
    }.getOrNull()
}

/** What the page may choose from besides the titles. Read only; nothing is asked for or refreshed. */
internal object RoomSources {
    /** Programmes on favourite channels that begin and end within the evening, from the guide that is loaded. A channel's name must be the only one of its kind. */
    fun programmes(nowMs: Long, untilMs: Long): List<PlanSlot> = runCatching {
        val favourites = IptvRepository.settings.value.playlists.flatMap { list ->
            IptvRepository.contentState(list.id).value.content?.channels.orEmpty().filter { IptvRepository.isFavourite(list.id, it.key) }.map { list to it }
        }
        favourites.groupBy { it.second.name.trim().lowercase() }.values.mapNotNull { it.singleOrNull() }.take(CHANNELS).flatMap { (list, channel) ->
            IptvEpgRepository.guideEntries(list, channel).asSequence()
                .filter { it.startMs >= nowMs && it.endMs <= untilMs && it.endMs - it.startMs >= 5 * MINUTE && it.title.isNotBlank() }
                .map { PlanSlot("live", PlanKind.Live, it.title, it.startMs, it.endMs, channel = channel.name) }.toList()
        }.sortedWith(compareBy({ it.startMs }, { it.channel })).take(PROGRAMMES)
    }.getOrDefault(emptyList())

    private const val CHANNELS = 24
    private const val PROGRAMMES = 40

    /** Titles of the pool that Byte's picks name exactly. Its words are never read as a time or an order. */
    fun byte(view: ByteView, profile: Int, pool: List<TonightTitle>, allowed: Boolean): Set<String> {
        if (!allowed || view.profile != profile || ByteOption.enabled !in view.options) return emptySet()
        val picks = view.pages.filter { it.section == ByteSection.discovery || it.section == ByteSection.watchlist }
        return picks.mapNotNullTo(HashSet()) { p -> pool.filter(p::matches).singleOrNull()?.key }
    }
}
