// FORK (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.youtube.fanart

import androidx.compose.runtime.Immutable
import com.nuvio.app.features.youtube.YouTubeChannel
import com.nuvio.app.features.youtube.YouTubeChannelTab
import com.nuvio.app.features.youtube.YouTubePlaylist
import com.nuvio.app.features.youtube.YouTubeVideo

/*
 * fork:fanart-look - YouTube in the fan-art look (Nick, Dec 22 2026; RELEASE.md phase 8): what its pages show and what they
 * can do. FanartTubeWiring.kt makes these from the YouTube repositories; FanartTube.kt draws them and owns the keys, and knows
 * nothing of YouTube, so it can be driven with made-up videos.
 */

/** Where we are. The three walls of videos are places of their own. */
internal sealed interface TubePlace {
    val key: String

    data object Front : TubePlace { override val key get() = "front" }
    /** The newest from the channels you follow. */
    data object New : TubePlace { override val key get() = "new" }
    /** What YouTube recommends. */
    data object ForYou : TubePlace { override val key get() = "foryou" }
    data object Later : TubePlace { override val key get() = "later" }
    data object Channels : TubePlace { override val key get() = "channels" }
    data class Channel(val id: String, val name: String, val avatarUrl: String? = null) : TubePlace { override val key get() = "channel:$id" }
    data object Playlists : TubePlace { override val key get() = "playlists" }
    data class Playlist(val playlist: YouTubePlaylist) : TubePlace { override val key get() = "playlist:${playlist.playlistId}" }
    data object History : TubePlace { override val key get() = "history" }
    /** The videos put in Nuvio's own queue. */
    data object Queue : TubePlace { override val key get() = "queue" }
    data object Find : TubePlace { override val key get() = "find" }
    /** What holding OK on [video] offers, over the page it was held on. */
    data class Menu(val video: YouTubeVideo) : TubePlace { override val key get() = "menu:${video.videoId}" }
}

/** A list of videos as it is now. */
@Immutable
internal data class TubeFeed(
    val videos: List<YouTubeVideo> = emptyList(),
    val loading: Boolean = false,
    val loaded: Boolean = false,
    /** What went wrong, in words for the person. */
    val error: String? = null,
)

/** The open channel's page. */
@Immutable
internal data class TubeChannelInfo(
    val id: String,
    val name: String,
    /** "1.3M subscribers", or null when it is not known. */
    val subscribers: String? = null,
    /** Null until YouTube has said. */
    val subscribed: Boolean? = null,
    val changing: Boolean = false,
    val tab: YouTubeChannelTab = YouTubeChannelTab.Videos,
)

@Immutable
internal data class TubeModel(
    val signedIn: Boolean = true,
    /** The account has several channels and none is picked: Settings is where to. */
    val needsChoice: Boolean = false,
    val new: TubeFeed = TubeFeed(),
    val forYou: TubeFeed = TubeFeed(),
    val later: TubeFeed = TubeFeed(),
    /** The videos of the open playlist, and of the open channel's tab. */
    val playlist: TubeFeed = TubeFeed(),
    val channel: TubeFeed = TubeFeed(),
    /** The open channel's playlists, while its Playlists tab is on; [channel] then only says whether they are loading or failed. */
    val channelPlaylists: List<YouTubePlaylist> = emptyList(),
    val channelInfo: TubeChannelInfo? = null,
    /** History by day ("Today", "Yesterday", "Oct 12"), newest first; [history] is all of it in one. */
    val history: TubeFeed = TubeFeed(),
    val days: List<Pair<String, List<YouTubeVideo>>> = emptyList(),
    val channels: List<YouTubeChannel> = emptyList(),
    val channelsLoading: Boolean = false,
    val channelsError: String? = null,
    val playlists: List<YouTubePlaylist> = emptyList(),
    val playlistsLoading: Boolean = false,
    val playlistsError: String? = null,
    val queue: List<YouTubeVideo> = emptyList(),
    /** The answer to [answered], the words last searched for. */
    val answered: String = "",
    val results: TubeFeed = TubeFeed(),
    /** What was searched for lately, newest first. */
    val searches: List<String> = emptyList(),
    val saved: Set<String> = emptySet(),
    val liked: Map<String, Boolean> = emptyMap(),
    val hideWatched: Boolean = false,
    val hideStreams: Boolean = false,
    val autoplay: Boolean = false,
    /** The id of the video being opened (it takes a moment), and its name. */
    val opening: String? = null,
    val openingTitle: String = "",
    /** Why the last one could not be opened, until something else is done. */
    val problem: String? = null,
    /** That video's page on youtube.com, when it can be watched there (an age limit). */
    val problemUrl: String? = null,
)

/** What the pages can ask for. Everything answers through the [TubeModel]. */
internal interface TubeActions {
    /** [place] is on the screen: load what it shows (again, when it is old). */
    fun shown(place: TubePlace)
    /** The end of [place]'s list is near. */
    fun more(place: TubePlace)
    /** Plays [video], opened from [place]: a playlist and the queue go on with their next one. [fromStart] forgets how far it was watched. */
    fun play(video: YouTubeVideo, place: TubePlace, fromStart: Boolean = false)
    fun search(words: String)
    fun like(video: YouTubeVideo, on: Boolean)
    /** [video]'s menu is open: find out whether it is liked. */
    fun askLiked(video: YouTubeVideo)
    fun saveForLater(video: YouTubeVideo, on: Boolean)
    /** The full list of playlists to put it in (the dialog of before). */
    fun saveToPlaylist(video: YouTubeVideo)
    fun queue(video: YouTubeVideo, on: Boolean)
    fun markWatched(video: YouTubeVideo)
    fun comments(video: YouTubeVideo)
    /** "Don't recommend channel"; only where [YouTubeVideo.dontRecommendToken] is there. */
    fun notThisChannel(video: YouTubeVideo)
    fun subscribe(on: Boolean)
    fun channelTab(tab: YouTubeChannelTab)
    fun hideWatched(on: Boolean)
    fun hideStreams(on: Boolean)
    fun autoplay(on: Boolean)
    fun refresh(place: TubePlace)
    fun openSettings()
    fun openProblemOnline()
    /** [video] has been in focus for a moment: look its streams up now, so that OK starts it at once. */
    fun lookingAt(video: YouTubeVideo) {}
}
