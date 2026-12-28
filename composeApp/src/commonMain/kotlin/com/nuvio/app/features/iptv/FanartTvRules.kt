package com.nuvio.app.features.iptv

import com.nuvio.app.features.home.fanart.FanartRules
import java.text.Normalizer
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/*
 * fork:fanart-look - Live TV in the fan-art look (Nick, Dec 22 2026; canvas "Nuvio from scratch", page "Live TV").
 * Pure rules, tested by FanartTvRulesTest: the groups, clean names, the guide's slots and geometry, typed numbers, and
 * which programmes get a picture from TMDB.
 */

/** Left to right: the groups, the channels of one, and its guide. Up and down always go through a list. */
internal enum class FanartTvPlace { Groups, Channels, Guide, Page, Number }

/** One line of the groups list. [does] is set for the lines at the end that open something else. */
internal data class FanartTvGroup(
    val id: String,
    val name: String,
    val channels: List<IptvMergedChannel>,
    val does: FanartTvDoor? = null,
    val note: String? = null,
)

/** What a line at the end of the groups opens. */
internal sealed interface FanartTvDoor {
    data object PickForMe : FanartTvDoor
    data object Triage : FanartTvDoor
    data class Playlist(val id: String) : FanartTvDoor
    /** The films or series that the playlist itself has ([type] as in [IptvVodRules]). */
    data class Vod(val type: String) : FanartTvDoor
    data object Refresh : FanartTvDoor
}

/** A stretch of a channel's time: a programme, or a gap the guide says nothing about ([entry] null). */
internal data class FanartTvSlot(val startMs: Long, val endMs: Long, val entry: IptvEpgEntry?) {
    fun holds(at: Long): Boolean = startMs <= at && endMs > at
}

internal object FanartTvRules {
    const val FAVOURITES = "favourites"
    const val LINEUP = "lineup"
    const val RECENT = "recent"
    const val ALL = "all"
    const val SEARCH = "search"

    // ---- Names. ----

    private val COUNTRY = Regex("""^\s*(?:\[\s*[A-Za-z]{2,3}\s*]|\(\s*[A-Za-z]{2,3}\s*\)|\|\s*[A-Za-z]{2,3}\s*\||[A-Za-z]{2,3}\s*[:|┃]|[A-Z]{2,3}\s+[-–]\s)\s*""")
    private val BRACKETS = Regex("""[\[(]\s*([^\[\]()]{1,14})\s*[\])]""")
    private val EDGES = Regex("""^[\s|┃:•·*#=~★●►▶◉_\-–]+|[\s|┃:•·*#=~★●►▶◉_\-–]+$""")
    private val SPACES = Regex("""\s+""")
    private val TECH = setOf(
        "fhd", "fullhd", "hd", "sd", "hq", "lq", "1080", "1080p", "1080i", "720", "720p", "576", "576p", "480", "480p", "hevc", "h265", "h264",
        "h.265", "h.264", "x265", "x264", "avc", "aac", "ac3", "raw", "vip", "50fps", "60fps", "backup", "bkup", "multi", "multi-audio",
    )
    private val ULTRA = setOf("uhd", "2160", "2160p")
    private val COPY = Regex("""^(?:opt|option|link|mirror|server|backup|alt|source|feed)?\s*#?\s*\d{1,2}$""", RegexOption.IGNORE_CASE)

    // NFKD also turns the small raised letters providers like ("ᴴᴰ") into ordinary ones.
    private fun plain(word: String): String = Normalizer.normalize(word, Normalizer.Form.NFKD).lowercase()

    /** "UK: Sky Atlantic ᴴᴰ [H265]" is "Sky Atlantic". Never empty: a name that is all tags stays as it is. */
    fun cleanName(raw: String, number: Int = 0): String {
        if (raw.isBlank()) return "Channel $number"
        var text = COUNTRY.replace(raw, "")
        text = BRACKETS.replace(text) { m ->
            val inside = plain(m.groupValues[1])
            // "ESPN (2)" is a channel, "ESPN [2]" and "(Link 2)" are copies.
            val copy = COPY.matches(inside) && (m.value.startsWith("[") || inside.any { it.isLetter() })
            if (copy || inside.split(' ').all { it in TECH || it in ULTRA }) " " else m.value
        }
        val words = text.split(SPACES).filter { it.isNotEmpty() }.mapNotNull { word ->
            val bare = plain(word).trim('|', '/', ',', '-', '•')
            when {
                bare in TECH -> null
                bare in ULTRA -> "4K"
                else -> word
            }
        }
        return EDGES.replace(words.joinToString(" "), "").ifBlank { raw.trim() }
    }

    /** A provider's group name set as words: "UK | SKY SPORTS ᴴᴰ" is "UK SKY Sports" (three letters may be initials: BBC). */
    fun cleanGroup(raw: String): String {
        val flat = raw.replace('|', ' ').replace('┃', ' ')
        val words = EDGES.replace(flat, "").split(SPACES).filter { it.isNotEmpty() && plain(it) !in TECH }
        val shouting = words.isNotEmpty() && words.none { w -> w.any { it.isLowerCase() } }
        return words.joinToString(" ") { w -> if (shouting && w.length > 3 && w.all { it.isLetter() }) w.lowercase().replaceFirstChar { it.uppercase() } else w }
            .ifBlank { raw.trim() }
    }

    // ---- Groups. ----

    private val KINDS = listOf(
        IptvChannelKind.Sport to "Sport", IptvChannelKind.Films to "Films", IptvChannelKind.Entertainment to "Entertainment",
        IptvChannelKind.News to "News", IptvChannelKind.Documentaries to "Documentaries", IptvChannelKind.Kids to "Kids", IptvChannelKind.Music to "Music",
    )

    /**
     * The groups, best first: favourites, Your 40, watched lately, the kinds, everything, then the provider's own groups.
     * Empty ones are left out, so there is always something to go into.
     */
    fun groups(
        merged: List<IptvMergedChannel>,
        lineup: List<IptvMergedChannel>,
        favourites: List<String>,
        recents: List<String>,
        playlistId: String,
        categories: List<IptvCategory>,
        keeps: (IptvMergedChannel) -> Boolean,
    ): List<FanartTvGroup> {
        val byKey = HashMap<String, IptvMergedChannel>(merged.size * 2)
        merged.forEach { ch -> ch.sources.forEach { byKey.putIfAbsent(it.key, ch) } }
        val prefix = "$playlistId:"
        fun named(refs: List<String>) = refs.filter { it.startsWith(prefix) }.mapNotNull { byKey[it.removePrefix(prefix)] }.distinct()
        val shown = merged.filter { keeps(it) && !IptvLineupRules.isSeparatorChannel(it.primary.name) }
        val names = categories.associate { it.id to it.name }
        val kindOf = names.mapValues { IptvTriageRules.kindOf(it.value) }
        val byKind = shown.groupBy { kindOf[it.primary.categoryId] ?: IptvChannelKind.Entertainment }
        val byCategory = shown.groupBy { it.primary.categoryId }
        return buildList {
            add(FanartTvGroup(FAVOURITES, "Favourites", named(favourites)))
            add(FanartTvGroup(LINEUP, "Your 40", lineup))
            add(FanartTvGroup(RECENT, "Watched lately", named(recents)))
            KINDS.forEach { (kind, name) -> add(FanartTvGroup("kind:${kind.name}", name, byKind[kind].orEmpty())) }
            add(FanartTvGroup(ALL, "All channels", shown))
            categories.forEach { c -> add(FanartTvGroup("cat:${c.id}", if (c.id == IptvPlaylistContent.OTHER_CATEGORY) "Other" else cleanGroup(c.name), byCategory[c.id].orEmpty())) }
        }.filter { it.channels.isNotEmpty() }
    }

    /** Channels whose name, or whose programme on now, holds [text]; names that start with it first. */
    fun search(text: String, channels: List<IptvMergedChannel>, nowTitle: (IptvMergedChannel) -> String?): List<IptvMergedChannel> {
        val wanted = text.trim()
        if (wanted.isEmpty()) return emptyList()
        return channels.mapNotNull { ch ->
            val name = cleanName(ch.primary.name, ch.primary.num)
            val rank = when {
                name.startsWith(wanted, ignoreCase = true) -> 0
                name.contains(wanted, ignoreCase = true) -> 1
                nowTitle(ch)?.contains(wanted, ignoreCase = true) == true -> 2
                else -> return@mapNotNull null
            }
            rank to ch
        }.sortedBy { it.first }.take(SEARCH_MAX).map { it.second }
    }

    private const val SEARCH_MAX = 200

    /** "12 channels: Drama, Crime One, Classic". */
    fun groupNote(group: FanartTvGroup): String {
        group.note?.let { return it }
        val n = group.channels.size
        return "$n ${if (n == 1) "channel" else "channels"}: " + group.channels.take(3).joinToString(", ") { cleanName(it.primary.name, it.primary.num) }
    }

    /** The number shown and typed for a channel: its place in Your 40, else the provider's. */
    fun numberOf(groupId: String, index: Int, channel: IptvMergedChannel): Int = if (groupId == LINEUP) index + 1 else channel.primary.num

    /**
     * The channel for the digits [typed]: this number, else the first that begins with it. First in [group], then in
     * [all] (the second of the pair is false then: the list changes to All channels).
     */
    fun typed(typed: String, group: FanartTvGroup, all: List<IptvMergedChannel>): Pair<IptvMergedChannel, Boolean>? {
        if (typed.isEmpty()) return null
        val here = group.channels.mapIndexed { i, ch -> numberOf(group.id, i, ch).toString() to ch }
        here.firstOrNull { it.first == typed }?.let { return it.second to true }
        all.firstOrNull { it.primary.num.toString() == typed }?.let { return it to false }
        here.firstOrNull { it.first.startsWith(typed) }?.let { return it.second to true }
        return all.firstOrNull { it.primary.num.toString().startsWith(typed) }?.let { it to false }
    }

    // ---- The guide's time. ----

    const val MINUTE = 60_000L
    private const val HALF = 30 * MINUTE
    /** How much of the evening is on the screen, and how wide a minute is on the 1920 page. */
    const val WINDOW_MIN = 120
    const val PX = 12
    const val LEFT = 420
    const val WIDTH = WINDOW_MIN * PX
    /** How far ahead the guide goes. */
    private const val AHEAD_MS = 36 * 60 * MINUTE
    /** fork:smart-guide - where the guide has a channel's whole week, it goes on for as long as there are programmes. */
    private const val WEEK_MS = 8 * 24 * 60 * MINUTE

    /** The half hour [now] is in: where the guide opens. */
    fun base(now: Long): Long = now - Math.floorMod(now, HALF)

    /**
     * [entries] from now on as slots with no holes: a programme each, and a slot with no programme wherever the guide says
     * nothing, so left and right always have somewhere to go and every channel can be tuned in to.
     */
    fun slots(entries: List<IptvEpgEntry>, now: Long): List<FanartTvSlot> {
        val from = base(now)
        val out = ArrayList<FanartTvSlot>()
        var at = from
        for (entry in entries) {
            if (entry.endMs <= now || entry.endMs <= entry.startMs) continue
            if (entry.startMs > now + WEEK_MS) break
            if (entry.startMs - at > MINUTE && !(out.isEmpty() && entry.startMs <= now)) out += FanartTvSlot(at, entry.startMs, null)
            out += FanartTvSlot(entry.startMs, entry.endMs, entry)
            at = max(at, entry.endMs)
        }
        // The rest of the time is a slot too, so going down the channels never changes the time that is looked at.
        if (at < from + AHEAD_MS) out += FanartTvSlot(at, from + AHEAD_MS, null)
        return out
    }

    /** The slot at [at]; the first one that ends later when nothing holds it. */
    fun slotAt(slots: List<FanartTvSlot>, at: Long): Int {
        val i = slots.indexOfFirst { it.holds(at) }
        if (i >= 0) return i
        return slots.indexOfFirst { it.endMs > at }.takeIf { it >= 0 } ?: slots.lastIndex.coerceAtLeast(0)
    }

    /**
     * Where the guide's left edge is, so that the slot in focus can be read: now's half hour, or later the slot's own; a slot
     * that began before the time looked at ([at]) stays at that time.
     */
    fun windowStart(slot: FanartTvSlot?, now: Long, at: Long = now): Long {
        val from = base(now)
        if (slot == null || slot.endMs <= from + WINDOW_MIN * MINUTE) return from
        return max(from, base(max(slot.startMs, at)))
    }

    // ---- The guide's rows: 92 high, the one in focus 240, and everything in between while it moves. ----

    const val ROW = 92f
    const val TALL = 240f
    /** The rows' area: under the time line, to the foot of a 1080 page. */
    const val ROWS_TOP = 262f
    /** The tall row and six more: at rest no row is cut in two at the foot. */
    const val ROWS_HIGH = TALL + ROW * 6

    private val EPISODE_HEAD = Regex("""^(S\d+\s?E\d+)[\s.:,-]*(?:Episode\s+\d+(?=[\s.:,-]|$)[\s.:,-]*)?""", RegexOption.IGNORE_CASE)

    /** What a programme is about. Many guides begin with "S13 E255 Episode 255": its number is said once. */
    fun about(desc: String?): String {
        val text = desc.orEmpty().trim()
        val head = EPISODE_HEAD.find(text) ?: return text
        val rest = text.substring(head.range.last + 1).trim()
        return if (rest.isEmpty()) head.groupValues[1] else "${head.groupValues[1]}: $rest"
    }

    fun rowTop(index: Int, position: Float): Float = index * ROW + (TALL - ROW) * (index - position).coerceIn(0f, 1f)
    fun rowHeight(index: Int, position: Float): Float = ROW + (TALL - ROW) * (1f - kotlin.math.abs(index - position)).coerceIn(0f, 1f)

    /** How far the rows have moved up: two stay above the one in focus, and the last row never leaves the foot. */
    fun scroll(position: Float, count: Int, height: Float = 1080f): Float {
        val room = min(height - ROWS_TOP, ROWS_HIGH)
        val most = max(0f, count * ROW + (TALL - ROW) - room)
        return min((position - 2f).coerceAtLeast(0f) * ROW, most)
    }

    /** The rows worth drawing around [position]. */
    fun rowsShown(position: Float, count: Int, height: Float = 1080f): IntRange {
        val first = floor(scroll(position, count, height) / ROW).toInt()
        return (first - 1).coerceAtLeast(0)..(first + (height / ROW).toInt()).coerceAtMost(count - 1)
    }

    /** "in 25 minutes", "in 2 h 10 mins". */
    fun startsIn(startMs: Long, now: Long): String {
        val m = ((startMs - now + MINUTE - 1) / MINUTE).coerceAtLeast(1)
        return if (m < 60) "$m ${if (m == 1L) "minute" else "minutes"}" else FanartRules.minutes(m.toInt())
    }

    fun kindLabel(kind: String?): String? = when (kind) {
        IptvProgrammeKind.FILM -> "Film"
        IptvProgrammeKind.SPORT -> "Sport"
        IptvProgrammeKind.NEWS -> "News"
        IptvProgrammeKind.KIDS -> "Children"
        else -> null
    }

    // ---- The picture. ----

    /** What to ask TMDB for, in this order. Empty: news, sport, shopping, and channels with no guide show their logo. */
    data class Look(
        val title: String, val film: Boolean, val year: Int?,
        /** The guide does not say what it is: no episode, no kind. It may be a film that is asked for as a series ("The Snowman"). */
        val unsure: Boolean = false,
    )

    fun looks(entry: IptvEpgEntry, on: IptvChannelNow): List<Look> {
        if (entry.kind == IptvProgrammeKind.NEWS || entry.kind == IptvProgrammeKind.SPORT) return emptyList()
        if (IptvGuideText.isShopping(entry.title) || IptvProgrammeKind.of(entry.title) == IptvProgrammeKind.NEWS) return emptyList()
        val film = IptvOnNow.isFilm(entry, on)
        return if (!film && IptvOnNow.isSport(entry, on)) emptyList() else looks(entry, film)
    }

    /** The same, where it is known already whether it is a [film]. */
    fun looks(entry: IptvEpgEntry, film: Boolean): List<Look> {
        if (IptvGuideText.isShopping(entry.title) || IptvProgrammeKind.of(entry.title) == IptvProgrammeKind.NEWS) return emptyList()
        val (title, titleYear) = IptvOnNow.filmQuery(entry.title)
        val year = entry.year ?: titleYear
        if (key(title).length < 2) return emptyList()
        val whole = Look(title, film, year)
        if (film) return listOf(whole)
        return buildList {
            add(whole.copy(unsure = entry.episode == null && entry.kind == null))
            // "Slow Trains: Norway" is an episode of Slow Trains.
            val series = title.split(": ", " - ", " – ").first().trim()
            if (series != title && key(series).length >= 4) add(Look(series, film = false, year = null))
            // A guide that does not say what is a film: feature length, and no series by that name.
            if (entry.episode == null && entry.kind == null && (entry.endMs - entry.startMs) >= 70 * MINUTE) add(Look(title, film = true, year))
        }
    }

    private val ACCENTS = Regex("""\p{Mn}+""")
    private val NOT_WORD = Regex("""[^a-z0-9]+""")

    /** A title as compared: "The Good, the Bad & the Ugly" and "Good the Bad and the Ugly" are the same. */
    fun key(title: String): String {
        val folded = ACCENTS.replace(Normalizer.normalize(title, Normalizer.Form.NFKD), "").lowercase().replace("&", " and ")
        val words = folded.replace("'", "").replace("’", "").split(NOT_WORD).filter { it.isNotEmpty() }
        return (if (words.size > 1 && words[0] == "the") words.drop(1) else words).joinToString("")
    }

    data class Found(val names: List<String>, val backdrop: String?, val year: Int?, val popularity: Double)

    /**
     * The result that is the programme: the same title, never a near one (a wrong picture is worse than the logo). Of several, the
     * year the guide gives, then the best known.
     */
    fun match(look: Look, results: List<Found>): Found? =
        results.filter { r -> !r.backdrop.isNullOrBlank() && r.names.any { key(it) == key(look.title) } }
            .filter { r -> !look.film || look.year == null || r.year == null || kotlin.math.abs(r.year - look.year) <= 1 }
            .sortedWith(compareBy<Found> { r -> if (look.year != null && r.year == look.year) 0 else 1 }.thenByDescending { it.popularity })
            .firstOrNull()

    /**
     * Whether [series], found for a programme the guide does not describe, can be trusted beside [film] of the same name. A film
     * that is far better known is the likelier one: then the series' picture is a guess, and a wrong picture is worse than none.
     */
    fun trusted(series: Found, film: Found?): Boolean = film == null || film.popularity < series.popularity * FAR_BETTER_KNOWN

    private const val FAR_BETTER_KNOWN = 4

    // ---- A logo as the picture. ----

    /**
     * How to stage a logo with [visible] opaque-enough pixels of colours [argb]: the page behind it, and whether the logo is
     * drawn in white because it is dark on nothing.
     */
    data class LogoStage(val page: Int, val white: Boolean)

    /** [argb]: the logo's pixels, row by row, [columns] wide. */
    fun logoStage(argb: IntArray, columns: Int): LogoStage {
        val black = 0xFF000000.toInt()
        if (argb.isEmpty() || columns <= 0) return LogoStage(black, false)
        fun a(c: Int) = c ushr 24 and 0xFF
        val corners = listOf(argb[0], argb[columns - 1], argb[argb.size - columns], argb[argb.size - 1])
        // A logo in a box of its own colour: the page takes that colour and the box is not seen.
        if (corners.all { a(it) > 230 }) {
            fun mean(shift: Int) = corners.sumOf { it shr shift and 0xFF } / 4
            return LogoStage(black or (mean(16) shl 16) or (mean(8) shl 8) or mean(0), false)
        }
        var r = 0f; var g = 0f; var b = 0f; var colour = 0f; var light = 0; var seen = 0; var level = 0f
        for (c in argb) {
            if (a(c) < 128) continue
            seen++
            val cr = (c shr 16 and 0xFF) / 255f; val cg = (c shr 8 and 0xFF) / 255f; val cb = (c and 0xFF) / 255f
            val hi = maxOf(cr, cg, cb); val lo = minOf(cr, cg, cb)
            level += 0.2126f * cr + 0.7152f * cg + 0.0722f * cb
            if (hi > 0.7f && hi - lo < 0.15f) light++
            val w = (hi - lo) * hi
            r += cr * w; g += cg * w; b += cb * w; colour += w
        }
        if (seen == 0) return LogoStage(black, false)
        val white = level / seen < 0.22f && light < seen * 0.05f
        if (colour / seen < 0.06f) return LogoStage(black, white)
        // The logo's own colour, deep: enough to say whose channel it is, dark enough for the words.
        val top = maxOf(r, g, b) / colour
        val depth = PAGE_DEPTH / top.coerceAtLeast(0.01f)
        fun deep(v: Float) = (v / colour * depth * 255f).toInt().coerceIn(0, 255)
        return LogoStage(black or (deep(r) shl 16) or (deep(g) shl 8) or deep(b), white)
    }

    private const val PAGE_DEPTH = 0.24f
}
