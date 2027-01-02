// fork:byte - the small, closed vocabulary shared by the fan-art page and the desktop inbox.
package com.nuvio.app.features.tonight

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.*
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

internal enum class ByteSection(val label: String) {
    tonight("Tonight"), discovery("Picks"), watchlist("Watchlist"), recap("Previously on"),
    dna("Movie DNA"), trivia("Trivia"), characters("Characters"), credits("After credits")
}

internal enum class ByteOption(val label: String, val help: String) {
    enabled("Connect Byte", "Check the private Brain issue for prepared guides. Turning this off clears local guides and permissions."),
    library("Library", "Share up to 24 saved titles and runtimes with Byte."),
    history("History", "Share up to 12 watched and 8 in-progress titles with episode numbers."),
    guide("Live TV", "Share upcoming programmes from cached favourite channels."),
    nowplaying("Now playing", "Allow explicit requests for the current film title and position."),
    playback("Playback", "Allow short-lived pause, resume and ten-second skips for a matching title."),
    daily("Daily snapshot", "Send selected context once a day. GitHub retains comments."),
    feedback("Share feedback", "Include your explicit Like and Not for me votes in daily and manual snapshots. Off by default."),
    studio("Creative Studio", "Stage sends only requested songs, artist, album and IDs to the private GitHub issue. Turning off clears local requests and profiles."),
    artistArtwork("Artist artwork requests", "Allow a manual Stage request for the exact artist name and channel, no history or track data. GitHub retains requests. Off by default.")
}

@kotlinx.serialization.Serializable
internal data class BytePage(
    val section: ByteSection, val title: String, val type: String, val ref: String, val text: String,
    val date: String = "", val at: String = "", val minutes: Int = 0, val episode: String = "",
    val channel: String = "", val tension: List<Int> = emptyList()
) {
    fun matches(t: TonightTitle) = type == t.type && if (ref.isNotEmpty()) t.id == ref else t.name.equals(title, true)
    fun fallback(): TonightTitle? = if (ref.isEmpty() || type == "live") null else TonightTitle(
        type, ref, title, if (type == "series") TonightKind.Show else TonightKind.Film,
        runtimeMinutes = minutes.takeIf { it > 0 }, nextEpisodeLabel = episode.ifBlank { null }
    )
}

@kotlinx.serialization.Serializable
internal enum class ByteVote(val label: String) { like("Like"), not_for_me("Not for me") }

@kotlinx.serialization.Serializable
internal data class ByteFeedback(val kind: String, val title: String, val ref: String, val vote: ByteVote) {
    fun matches(p: BytePage) = kind == p.type &&
        if (ref.isNotEmpty() || p.ref.isNotEmpty()) ref.isNotEmpty() && ref == p.ref else title.equals(p.title, ignoreCase = true)

    fun valid() = kind in listOf("movie", "series") && byteSafe(title) &&
        (ref.isEmpty() || ByteWire.mediaId.matches(ref))
}

internal object BytePreferences {
    const val LIMIT = 24

    fun rate(old: List<ByteFeedback>, page: BytePage, vote: ByteVote?): List<ByteFeedback> {
        require(page.section == ByteSection.discovery)
        val key = ByteFeedback(page.type, page.title, page.ref, vote ?: ByteVote.like)
        require(key.valid())
        val rest = old.filterNot { it.matches(page) }
        return ((if (vote == null) emptyList() else listOf(key)) + rest).take(LIMIT)
    }

    fun snapshot(options: Set<ByteOption>, feedback: List<ByteFeedback>, context: JsonObject): JsonObject {
        if (ByteOption.feedback !in options || ByteOption.enabled !in options) return JsonObject(context - "feedback")
        return JsonObject(context + ("feedback" to JsonArray(feedback.filter { it.valid() }.take(LIMIT).map {
            buildJsonObject {
                put("kind", it.kind)
                put("title", it.title)
                if (it.ref.isNotEmpty()) put("ref", it.ref)
                put("vote", it.vote.name)
            }
        })))
    }
}

internal data class ByteView(
    val profile: Int = -1, val options: Set<ByteOption> = emptySet(), val pages: List<BytePage> = emptyList(),
    val status: String = "Byte is off", val busy: Boolean = false,
    val identity: String = "", val target: String = "", val feedback: List<ByteFeedback> = emptyList(),
    val artistRequests: List<ByteArtistRequest> = emptyList(), val artistPhotos: List<ByteLocalPhoto> = emptyList(),
    val studio: ByteStudio = ByteStudio()
)

internal object ByteNuvio {
    val state = MutableStateFlow(ByteView())
    var toggle: (ByteOption) -> Unit = {}
    var sync: (Boolean) -> Unit = {}
    var tune: (BytePage) -> Boolean = { false }
    var rate: (String, BytePage, ByteVote?) -> Boolean = { _, _, _ -> false }
    var requestStudio: (String, StudioSong) -> Boolean = { _, _ -> false }
    var requestArtist: (String, ByteArtistIdentity) -> Boolean = { _, _ -> false }
    var importPersonalArtwork: (String, ByteArtistIdentity) -> Unit = { _, _ -> }
}

internal fun JsonObject.str(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()
internal fun byteSafe(value: String, max: Int = 100): Boolean =
    value.length in 1..max && value.isNotBlank() && value.none { it.isISOControl() } &&
        !Regex("""(?i)://|www\.|github_pat_|gh[pousr]_|bearer |@|[\\/][\\/]|[?&](token|pass|key)=""").containsMatchIn(value)

internal object ByteWire {
    const val COMMAND = "nuvio-action-v1"
    const val RECEIPT = "nuvio-receipt-v1"
    const val SNAPSHOT = "nuvio-context-v1"
    val reads = setOf("context", "library", "history", "guide", "nowplaying")
    private val safeId = Regex("[a-zA-Z0-9_-]{1,64}")
    val mediaId = Regex("tt[0-9]{5,12}|tmdb:[0-9]{1,12}")
    private val actions = ByteSection.entries.map { "nuvio.${it.name}.set" } +
        reads.map { "nuvio.$it.read" } + listOf("nuvio.pack.set", "nuvio.playback.control", ByteArtistGallery.ACTION, ByteStudio.ACTION)

    fun parse(comment: JsonObject, owner: Long, target: String, now: Instant, since: Instant): JsonObject? = runCatching {
        require((comment["user"] as? JsonObject)?.str("id") == owner.toString())
        val created = Instant.parse(comment.str("created_at"))
        require(created >= since && created <= now.plusSeconds(60) && comment.str("updated_at") == comment.str("created_at"))
        val body = comment.str("body").replace("\r\n", "\n")
        require(body.length <= 32000 && body.startsWith("$COMMAND\n"))
        val obj = Json.parseToJsonElement(body.substringAfter('\n')).jsonObject
        require(obj.str("target") == target && safeId.matches(obj.str("id")) && obj.str("type") in actions)
        val expiry = Instant.parse(obj.str("expires"))
        val ttl = if (obj.str("type") == "nuvio.playback.control") 120L else 172800L
        require(expiry > now && expiry <= created.plusSeconds(ttl))
        obj
    }.getOrNull()

    fun pages(command: JsonObject, today: LocalDate): List<BytePage> {
        val fixed = command.str("type").removePrefix("nuvio.").removeSuffix(".set")
        val items = command.getValue("items").jsonArray
        require(items.size in 1..36)
        val result = items.map {
            val obj = it.jsonObject
            val section = ByteSection.valueOf(if (fixed == "pack") obj.str("section") else fixed)
            val type = obj.str("kind")
            val ref = obj.str("ref")
            val minutes = obj.str("minutes").toIntOrNull() ?: 0
            val title = obj.str("title")
            val text = obj.str("text")
            val episode = obj.str("episode")
            val channel = obj.str("channel")
            require(type in listOf("movie", "series", "live") && (ref.isEmpty() || mediaId.matches(ref)))
            require(byteSafe(title) && byteSafe(text, 320) && minutes in 0..600)
            require(episode.isEmpty() || (type == "series" && episode.matches(Regex("S[0-9]{1,3} E[0-9]{1,4}"))))
            require(type != "live" || (section == ByteSection.tonight && byteSafe(channel) && ref.isEmpty()))
            val date = obj.str("date")
            val at = obj.str("at")
            if (section == ByteSection.tonight) {
                require(LocalDate.parse(date) in today..today.plusDays(1) && minutes > 0)
                require(at.length == 5 && LocalTime.parse(at).second == 0)
            } else require(date.isEmpty() && at.isEmpty())
            val curve = obj["tension"]?.jsonArray?.map { n -> n.jsonPrimitive.int } ?: emptyList()
            require(curve.isEmpty() || (section == ByteSection.dna && curve.size in 2..32 && curve.all { n -> n in 0..100 }))
            BytePage(section, title, type, ref, text, date, at, minutes, episode, channel, curve)
        }
        val slots = result.filter { it.section == ByteSection.tonight }
        require(slots.size <= 8)
        slots.zipWithNext().forEach { (a,b) ->
            require(a.date == b.date && LocalTime.parse(a.at).toSecondOfDay() + a.minutes * 60 <= LocalTime.parse(b.at).toSecondOfDay())
        }
        return result
    }

    fun merge(old: List<BytePage>, fresh: List<BytePage>, today: LocalDate): List<BytePage> =
        (fresh + old.filter { p ->
            (p.date.isEmpty() || p.date >= today.toString()) && fresh.none {
                it.section == p.section && (when (p.section) {
                    ByteSection.tonight -> p.date == it.date
                    ByteSection.discovery, ByteSection.watchlist -> true
                    else -> p.type == it.type && p.title == it.title && p.episode == it.episode
                })
            }
        }).take(200)
}
