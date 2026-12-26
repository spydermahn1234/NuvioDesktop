// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.youtube.fanart

import com.nuvio.app.features.home.fanart.FanartPicture
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.music.fanart.FanartMusicRules
import com.nuvio.app.features.youtube.YouTubeChannel
import com.nuvio.app.features.youtube.YouTubePlaylist
import com.nuvio.app.features.youtube.YouTubeVideo
import com.nuvio.app.features.youtube.isYouTubeVideoWatched
import com.nuvio.app.features.youtube.youTubeDisplayTitle
import kotlin.math.roundToInt

/** A word of the first page and the line under it. */
internal enum class TubeWord(val title: String, val line: String, val place: TubePlace) {
    New("New", "The newest from the channels you follow", TubePlace.New),
    ForYou("For you", "What YouTube picks for you", TubePlace.ForYou),
    Later("Later", "The videos you saved", TubePlace.Later),
    Queue("Queue", "What plays next", TubePlace.Queue),
    Channels("Channels", "Everyone you follow", TubePlace.Channels),
    Playlists("Playlists", "Your own lists, and the ones you liked", TubePlace.Playlists),
    History("History", "Go on from where you stopped", TubePlace.History),
    Find("Find", "Or type a letter at any time", TubePlace.Find),
}

/** One thing in a list, on a wall or in a row, and what OK does with it. */
internal data class TubeItem(
    val key: String,
    val title: String,
    val facts: List<String>,
    val url: String?,
    /** The pictures to try behind it, best first. */
    val pictures: List<FanartPicture>,
    val does: Does,
    val percent: Int = 0,
) {
    sealed interface Does {
        data class Play(val video: YouTubeVideo) : Does
        data class Channel(val channel: YouTubeChannel) : Does
        data class Playlist(val playlist: YouTubePlaylist) : Does
        data class Search(val words: String) : Does
    }

    val video: YouTubeVideo? get() = (does as? Does.Play)?.video
}

/** A picture's place on the 1920 page. */
internal data class TubeRect(val x: Float, val y: Float, val w: Float, val h: Float)

/** What a page with nothing on it says, and what OK does about it. */
internal data class TubeNote(val text: String, val act: Act = Act.None) {
    enum class Act { None, Settings, Retry }
}

/** The pure part of YouTube in the fan-art look; tested in FanartTubeRulesTest. */
internal object FanartTubeRules {
    fun words(queued: Int): List<TubeWord> = TubeWord.entries.filter { it != TubeWord.Queue || queued > 0 }

    // ---- Facts. ----

    /** "12:34" or "1:02:03" in seconds; null for "LIVE" and the like. */
    fun seconds(duration: String?): Int? {
        val parts = duration?.trim()?.split(':')?.map { it.toIntOrNull() ?: return null } ?: return null
        return if (parts.size in 2..3) parts.fold(0) { sum, n -> sum * 60 + n } else null
    }

    fun length(seconds: Int): String {
        if (seconds < 60) return "$seconds s"
        val minutes = (seconds / 60f).roundToInt()
        return FanartRules.minutes(minutes)
    }

    fun length(video: YouTubeVideo): String? = seconds(video.duration)?.let(::length) ?: video.duration?.takeIf { it.isNotBlank() }?.lowercase()

    /** "8 hours ago" out of "1.2M views • 8 hours ago". */
    fun age(details: String?): String? = details?.split(" • ")?.map { it.trim() }?.firstOrNull { it.endsWith(" ago") }?.replaceFirstChar { it.lowercase() }

    fun started(video: YouTubeVideo): Boolean = (video.watchedPercent ?: 0) > 0 && !isYouTubeVideoWatched(video)

    /** What is left of it: "5 h 29 mins left", "watched", or its length. */
    fun left(video: YouTubeVideo): String? = when {
        isYouTubeVideoWatched(video) -> "watched"
        started(video) -> seconds(video.duration)?.let { length((it * (100 - (video.watchedPercent ?: 0)) / 100f).roundToInt()) + " left" } ?: length(video)
        else -> length(video)
    }

    /** Channel, length and age; its views when YouTube gives no age. */
    fun facts(video: YouTubeVideo, channel: Boolean = true): List<String> = listOfNotNull(
        video.channel?.takeIf { channel }, length(video),
        age(video.details) ?: video.details?.split(" • ")?.firstOrNull { it.contains("view") },
    ).filter { it.isNotBlank() }

    // ---- Pictures. ----

    /**
     * YouTube's own thumbnail comes in several sizes and only the small ones are always there: the two that fill a
     * screen are tried first, and a small one is only used out of focus.
     */
    fun pictures(video: YouTubeVideo): List<FanartPicture> {
        val given = video.thumbnailUrl
        if (given != null && "ytimg.com" !in given && "ggpht.com" !in given) return listOf(FanartPicture(given))
        val base = "https://i.ytimg.com/vi/${video.videoId}"
        return listOf(FanartPicture("$base/maxresdefault.jpg"), FanartPicture("$base/hq720.jpg"), FanartPicture(given ?: "$base/hqdefault.jpg", blurred = true))
    }

    // ---- Things to show. ----

    fun item(video: YouTubeVideo, facts: List<String> = facts(video), title: String = youTubeDisplayTitle(video)) =
        TubeItem("v:${video.videoId}", title, facts, video.thumbnailUrl, pictures(video), TubeItem.Does.Play(video), (video.watchedPercent ?: 0).coerceIn(0, 100))

    fun videos(list: List<YouTubeVideo>, channel: Boolean = true): List<TubeItem> = list.distinctBy { it.videoId }.map { item(it, facts(it, channel)) }

    /** So many videos of one channel in a row are one thing on the wall: an artist's label can put a whole album up at once. */
    const val MANY_IN_A_ROW = 4

    /** The newest: a long run of one channel's videos is that channel, with how many they are; OK opens its page, where each one is. */
    fun newest(list: List<YouTubeVideo>, channels: List<YouTubeChannel>): List<TubeItem> {
        fun who(v: YouTubeVideo) = v.channelId ?: v.channel
        val runs = ArrayList<MutableList<YouTubeVideo>>()
        for (v in list.distinctBy { it.videoId }) {
            val last = runs.lastOrNull()
            if (last != null && who(v) != null && who(last[0]) == who(v)) last += v else runs += mutableListOf(v)
        }
        return runs.flatMap { run ->
            val first = run[0]
            val known = channels.firstOrNull { by(it, first) }
            val id = first.channelId ?: known?.channelId
            val name = known?.name ?: first.channel
            if (run.size < MANY_IN_A_ROW || id == null || name.isNullOrBlank()) return@flatMap run.map { item(it) }
            val channel = known ?: YouTubeChannel(channelId = id, name = name, avatarUrl = null, details = null)
            listOf(TubeItem("r:$id:${first.videoId}", name, listOfNotNull("${run.size} new videos", age(first.details)), first.thumbnailUrl, pictures(first), TubeItem.Does.Channel(channel)))
        }
    }

    fun historyRows(day: List<YouTubeVideo>): List<TubeItem> = day.distinctBy { it.videoId }.map { item(it, listOfNotNull(left(it))) }

    private fun by(channel: YouTubeChannel, video: YouTubeVideo) = if (video.channelId != null) video.channelId == channel.channelId else video.channel == channel.name

    /** A channel you follow: how many of the newest videos are its own and not started yet, over its newest one. */
    fun channel(channel: YouTubeChannel, new: List<YouTubeVideo>, fact: String? = null): TubeItem {
        val own = new.filter { by(channel, it) }
        val fresh = own.count { (it.watchedPercent ?: 0) == 0 }
        val facts = listOfNotNull(fact ?: if (fresh > 0) "$fresh new" else channel.details?.takeIf { it.isNotBlank() }?.replace(" • ", ", "))
        val first = own.firstOrNull()
        val pictures = first?.let(::pictures).orEmpty() + listOfNotNull(channel.avatarUrl?.let { FanartPicture(it, blurred = true) })
        return TubeItem("c:${channel.channelId}", channel.name, facts, first?.thumbnailUrl ?: channel.avatarUrl, pictures, TubeItem.Does.Channel(channel))
    }

    fun playlist(playlist: YouTubePlaylist): TubeItem {
        val id = playlist.thumbnailUrl?.substringAfter("/vi/", "")?.substringBefore('/')?.takeIf { it.isNotEmpty() && "ytimg.com" in playlist.thumbnailUrl }
        val pictures = when {
            id != null -> pictures(YouTubeVideo(id, "", null, null, null, playlist.thumbnailUrl))
            else -> listOfNotNull(playlist.thumbnailUrl?.let { FanartPicture(it, blurred = it.startsWith("http")) })
        }
        return TubeItem("p:${playlist.playlistId}", playlist.title, listOfNotNull(playlist.details?.takeIf { it.isNotBlank() }?.replace(" • ", ", ")), playlist.thumbnailUrl, pictures, TubeItem.Does.Playlist(playlist))
    }

    /**
     * Find: what is here already comes at once (channels you follow, then videos of the lists), and YouTube's answer
     * only adds rows under it, so nothing moves away from the one in focus.
     */
    fun find(typed: String, model: TubeModel): List<TubeItem> {
        val words = typed.trim()
        if (words.isEmpty()) return model.searches.map { TubeItem("s:$it", it, listOf("search again"), null, emptyList(), TubeItem.Does.Search(it)) }
        val channels = model.channels.filter { FanartMusicRules.starts(it.name, words) }.take(2).map { channel(it, model.new.videos, "channel") }
        val local = (model.history.videos + model.later.videos + model.new.videos + model.forYou.videos).distinctBy { it.videoId }
            .map { item(it, findFacts(it)) }.filter { FanartMusicRules.starts(it.title, words) }.take(3)
        val found = if (model.answered == words) model.results.videos.map { item(it, findFacts(it)) } else emptyList()
        return (channels + local + found).distinctBy { it.key }
    }

    /** The length first: a long channel name is what may be cut. */
    private fun findFacts(video: YouTubeVideo) = listOf(listOfNotNull(length(video), video.channel).filter { it.isNotBlank() }.joinToString(", ")).filter { it.isNotEmpty() }

    // ---- Pages with nothing on them. ----

    /** Null while there is something to see. */
    fun note(place: TubePlace, model: TubeModel, feed: TubeFeed, count: Int): TubeNote? {
        if (count > 0) return null
        val own = when (place) {
            TubePlace.New, TubePlace.ForYou, TubePlace.Later, TubePlace.Channels, TubePlace.Playlists, TubePlace.History,
            is TubePlace.Channel, is TubePlace.Playlist -> true
            else -> false
        }
        return when {
            own && !model.signedIn -> TubeNote("Not signed in to YouTube. Press OK for Settings.", TubeNote.Act.Settings)
            own && model.needsChoice -> TubeNote("This account has more than one channel. Press OK to pick one in Settings.", TubeNote.Act.Settings)
            place == TubePlace.Queue -> TubeNote("The queue is empty")
            feed.loading -> TubeNote("Reading the list")
            feed.error != null -> TubeNote("${feed.error.trimEnd('.')}. Press OK to try again.", TubeNote.Act.Retry)
            !feed.loaded -> TubeNote("Reading the list")
            else -> TubeNote(
                when (place) {
                    TubePlace.New, TubePlace.ForYou -> if (model.hideWatched || model.hideStreams) "Nothing left to show. Hold OK to change what is hidden." else "No videos yet"
                    TubePlace.Later -> "Nothing saved yet. Hold OK on a video to save it."
                    TubePlace.Channels -> "You follow no channels yet"
                    TubePlace.Playlists -> "No playlists yet"
                    TubePlace.History -> "Nothing watched yet"
                    is TubePlace.Channel -> "Nothing here"
                    else -> "No videos in it"
                },
            )
        }
    }

    /** Find's own line under the letters while there is nothing to list. */
    fun findNote(typed: String, model: TubeModel): String {
        val words = typed.trim()
        return when {
            !model.signedIn -> "Not signed in to YouTube."
            words.isEmpty() -> "Type the start of a video or a channel."
            words.length < SEARCH_FROM -> ""
            model.answered == words && model.results.error != null -> "Can’t reach YouTube. Try again soon."
            model.answered == words && !model.results.loading -> "Nothing found. Delete a letter."
            else -> "Looking"
        }
    }

    /** Letters before YouTube is asked. */
    const val SEARCH_FROM = 2

    // ---- Where the pictures are. ----

    const val COLUMNS = 3
    private const val STEP_X = 620f
    private const val STEP_Y = 405f

    /** The first whole row while [index] is in focus: its own, but for the last two. */
    fun wallTop(index: Int, count: Int): Int = (index / COLUMNS).coerceIn(0, ((count + COLUMNS - 1) / COLUMNS - 2).coerceAtLeast(0))

    fun wallRect(i: Int, top: Int) = TubeRect(60f + (i % COLUMNS) * STEP_X, 190f + (i / COLUMNS - top) * STEP_Y, 560f, 315f)

    /** Two whole rows, and the third looks in at the foot of the screen. */
    fun wallShows(i: Int, top: Int): Boolean = i / COLUMNS - top in 0..2

    /** The pictures there are now: the rows on the screen and the ones next to them, on their way in or out. */
    fun wallWindow(top: Int, count: Int): IntRange = ((top - 1) * COLUMNS).coerceAtLeast(0) until ((top + 4) * COLUMNS).coerceAtMost(count)

    /** An arrow on the wall; null where there is nothing to go to. */
    fun wallMove(index: Int, dx: Int, dy: Int, count: Int): Int? {
        if (count <= 0) return null
        if (dx != 0) return (index + dx).takeIf { it in 0 until count }
        val to = index + dy * COLUMNS
        return when {
            to in 0 until count -> to
            // A short last row: its last one.
            dy > 0 && index / COLUMNS < (count - 1) / COLUMNS -> count - 1
            else -> null
        }
    }

    private const val ROW_W = 440f
    private const val ROW_STEP = 480f
    private const val ROW_FITS = 3

    /** A channel's row: in the middle while it fits; a longer one slides, with the one in focus in the middle but for the ends. */
    fun rowRect(i: Int, focus: Int, count: Int): TubeRect {
        val total = count * ROW_STEP - (ROW_STEP - ROW_W)
        val left = if (count <= ROW_FITS) 960f - total / 2f else 60f - (focus * ROW_STEP + ROW_W / 2f - 900f).coerceIn(0f, total - 1800f)
        return TubeRect(left + i * ROW_STEP, 660f, ROW_W, 248f)
    }

    fun rowWindow(focus: Int, count: Int): IntRange = (focus - 5).coerceAtLeast(0) until (focus + 6).coerceAtMost(count)

    val FIND_RECT = TubeRect(1200f, 420f, 660f, 371f)

    /** True when the end of a list is close enough to ask for more. */
    fun nearEnd(index: Int, count: Int): Boolean = count > 0 && index >= count - 3 * COLUMNS

    // ---- Sizes. ----

    /** A channel's name, on one line over the whole width. */
    fun nameSize(name: String): Int = (1760f / (name.length.coerceAtLeast(1) * 0.58f)).toInt().coerceIn(84, 232)

    /** The names over a list (days, a channel's tabs) that are shown around the one that is open. */
    fun tabWindow(active: Int, count: Int): IntRange {
        val from = (active - 1).coerceIn(0, (count - TABS).coerceAtLeast(0))
        return from until minOf(count, from + TABS)
    }

    private const val TABS = 5

    /** A repeated press stops at the ends; a new one goes round. */
    fun step(index: Int, by: Int, count: Int, repeat: Boolean): Int = if (repeat) FanartRules.clamp(index + by, count) else FanartRules.wrap(index + by, count)
}
