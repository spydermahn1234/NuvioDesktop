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
    daily("Daily snapshot", "Send the selected library, history and guide sections once a day. GitHub retains comments.")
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

internal data class ByteView(
    val profile: Int = -1, val options: Set<ByteOption> = emptySet(), val pages: List<BytePage> = emptyList(),
    val status: String = "Byte is off", val busy: Boolean = false
)

internal object ByteNuvio {
    val state = MutableStateFlow(ByteView())
    var toggle: (ByteOption) -> Unit = {}
    var sync: (Boolean) -> Unit = {}
    var tune: (BytePage) -> Boolean = { false }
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
        reads.map { "nuvio.$it.read" } + listOf("nuvio.pack.set", "nuvio.playback.control")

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
