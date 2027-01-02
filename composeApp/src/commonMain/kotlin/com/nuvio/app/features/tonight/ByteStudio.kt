package com.nuvio.app.features.tonight

import com.nuvio.app.features.music.fanart.StageTreatmentProfile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import java.time.Instant

@Serializable
internal data class StudioSong(
    val artist: ByteArtistIdentity, val video: String, val title: String,
    val album: String = "", val record: String = ""
) {
    fun valid() = artist.valid() && Regex("[A-Za-z0-9_-]{11}").matches(video) &&
        byteSafe(title, 160) && (album.isEmpty() || byteSafe(album, 160)) &&
        (record.isEmpty() || (album.isNotEmpty() && Regex("MPRE[A-Za-z0-9_-]{4,96}").matches(record)))
}

@Serializable
internal data class StudioRequest(
    val id: String, val song: StudioSong, val expires: String, val posted: Boolean = false
) {
    fun live(now: Instant) = runCatching { Instant.parse(expires) > now }.getOrDefault(false)
    fun wire(target: String, now: Instant) = buildJsonObject {
        put("target", target); put("id", id); put("at", now.toString()); put("expires", expires)
        put("cueFormat", "Optional top-level cues array, up to 24 ordered {atMs,action} objects. Milliseconds from track start. " +
            "Hush or Lift styles one lyric, Rise/Fall/Echo/Freeze requests one effect, Photo changes artwork, Reveal sets the single finale.")
        put("song", Json.encodeToJsonElement(StudioSong.serializer(), song))
    }
}

@Serializable
internal data class StudioLook(
    val label: String, val light: String? = null, val atmosphere: String? = null,
    val camera: Float? = null, val tracking: Float? = null, val pulse: Float? = null,
    val quiet: Boolean? = null
) {
    fun valid() = byteSafe(label, 32) && label.all { it.isLetterOrDigit() || it in " -'" } &&
        (light == null || Regex("[0-9a-fA-F]{6}").matches(light)) &&
        (atmosphere == null || StageTreatmentProfile.Atmosphere.entries.any { it.name == atmosphere }) &&
        (camera == null || camera in .4f..1f) && (tracking == null || tracking in (-0.01f)..0.015f) &&
        (pulse == null || pulse in .35f..1f)

    fun applyTo(base: StageTreatmentProfile?) = StageTreatmentProfile(
        label, light?.let { 0xFF000000L + it.toLong(16) } ?: requireNotNull(base).light,
        atmosphere?.let { StageTreatmentProfile.Atmosphere.valueOf(it) } ?: requireNotNull(base).atmosphere,
        camera ?: base?.camera ?: 1f, tracking ?: base?.tracking ?: 0f,
        pulse ?: base?.pulse ?: 1f, quiet ?: base?.quiet ?: false
    )
}

@Serializable
internal data class StudioCue(val atMs: Long, val action: String) {
    companion object {
        private val actions = setOf("Hush", "Lift", "Rise", "Fall", "Echo", "Freeze", "Photo", "Reveal")

        fun parse(array: JsonArray): List<StudioCue> {
            require(array.size <= 24)
            val cues = array.map { value ->
                val item = value.jsonObject
                require(item.keys == setOf("atMs", "action"))
                val time = item.getValue("atMs").jsonPrimitive
                val action = item.getValue("action").jsonPrimitive
                require(!time.isString && time.long in 0L..86_400_000L && action.isString && action.content in actions)
                StudioCue(time.long, action.content)
            }
            require(cues.zipWithNext().all { (a, b) -> a.atMs <= b.atMs })
            require(cues.count { it.action == "Reveal" } <= 1)
            require(cues.distinct().size == cues.size)
            return cues
        }
    }
}

@Serializable
internal data class StudioEntry(val channel: String, val scope: String, val key: String, val look: StudioLook,
    val artistName: String = "", val cues: List<StudioCue> = emptyList())

@Serializable
internal data class ByteStudio(
    val requests: List<StudioRequest> = emptyList(),
    val entries: List<StudioEntry> = emptyList()
) {
    companion object {
        const val REQUEST = "nuvio-studio-request-v1"
        const val ACTION = "nuvio.studio.set"
        const val LIMIT = 4
    }

    fun enqueue(song: StudioSong, id: String, now: Instant): ByteStudio? {
        val live = requests.filter { it.live(now) }
        if (!song.valid() || live.size >= LIMIT || live.any { it.song.video == song.video || it.id == id }) return null
        return copy(requests = live + StudioRequest(id, song, now.plusSeconds(172800).toString()))
    }

    fun cuesFor(song: StudioSong): List<StudioCue> {
        if (!song.valid()) return emptyList()
        return entries.firstOrNull {
            it.scope == "track" && it.channel == song.artist.channel && it.key == song.video
        }?.cues.orEmpty()
    }

    fun resolve(song: StudioSong): StageTreatmentProfile? {
        if (!song.valid()) return null
        fun find(scope: String, key: String) = entries.firstOrNull {
            it.channel == song.artist.channel && it.scope == scope && it.key == key
        }?.look
        val artist = find("artist", "") ?: return null
        val base = artist.applyTo(null)
        val album = if (song.record.isEmpty()) base else find("album", song.record)?.applyTo(base) ?: base
        return find("track", song.video)?.applyTo(album) ?: album
    }

    fun accept(cmd: JsonObject, now: Instant): ByteStudio? = runCatching {
        require(cmd.keys.all { it in setOf("target","id","type","expires","request","song","artist","album","track","cues") })
        require(cmd.str("type") == ACTION)
        val request = requests.single { it.id == cmd.str("request") && it.posted && it.live(now) }
        val song = request.song
        require(song.valid() && cmd["song"] == Json.encodeToJsonElement(StudioSong.serializer(), song))
        fun look(scope: String): StudioLook {
            val obj = cmd.getValue(scope).jsonObject
            require(obj.all { (key, value) ->
                value is JsonPrimitive && value != JsonNull && when (key) {
                    "label", "light", "atmosphere" -> value.isString
                    "quiet" -> !value.isString && value.booleanOrNull != null
                    "camera", "tracking", "pulse" -> !value.isString && value.floatOrNull?.isFinite() == true
                    else -> false
                }
            })
            return Json.decodeFromJsonElement(StudioLook.serializer(), obj).also { require(it.valid()) }
        }
        val artist = look("artist")
        require(artist.light != null && artist.atmosphere != null)
        val channel = song.artist.channel
        val updates = buildList {
            add(StudioEntry(channel, "artist", "", artist))
            if ("album" in cmd) {
                require(song.record.isNotEmpty())
                add(StudioEntry(channel, "album", song.record, look("album")))
            }
            add(StudioEntry(channel, "track", song.video, look("track"), song.artist.name,
                cmd["cues"]?.let { StudioCue.parse(it.jsonArray) } ?: cuesFor(song)))
        }
        val merged = (updates + entries).distinctBy { Triple(it.channel, it.scope, it.key) }.take(512)
        val retained = merged.filter { it.scope == "artist" }.map { it.channel }.toSet()
        copy(requests = requests - request, entries = merged.filter { it.channel in retained })
    }.getOrNull()
}
