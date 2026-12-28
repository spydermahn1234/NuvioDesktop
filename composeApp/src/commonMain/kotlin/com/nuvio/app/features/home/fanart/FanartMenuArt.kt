package com.nuvio.app.features.home.fanart

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nuvio.app.features.home.HomeLiveTvRow
import com.nuvio.app.features.home.LiveTvHomeCard
import com.nuvio.app.features.home.shelves.ShelfCard
import com.nuvio.app.features.home.shelves.ShelfLiveRules
import com.nuvio.app.features.iptv.FanartTvPictures
import com.nuvio.app.features.iptv.FanartTvRules
import com.nuvio.app.features.iptv.IptvProgrammeKind
import com.nuvio.app.features.music.fanart.musicArtOf
import com.nuvio.app.features.music.library.LibraryArtist
import com.nuvio.app.features.music.library.MusicLibraryRepository
import com.nuvio.app.features.music.library.MusicPlayLog
import com.nuvio.app.features.settings.SettingsPage
import com.nuvio.app.features.youtube.YouTubeFeedKind
import com.nuvio.app.features.youtube.YouTubeFeedRepository
import com.nuvio.app.features.youtube.YouTubeHistoryEntry
import com.nuvio.app.features.youtube.YouTubeVideo
import com.nuvio.app.features.youtube.YouTubeWatchHistory
import com.nuvio.app.features.youtube.fanart.FanartTubeRules
import com.nuvio.app.features.youtubemusic.YouTubeMusicAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One turn of a word's art: the same picture in its sizes, best first; the next is taken when one is missing. */
internal typealias FanartChoice = List<FanartPicture>

/** What stands behind a word that opens another part of the app; the pure part of it, tested in FanartMenuArtTest. */
internal object FanartMenuRules {
    const val MOST = 8

    /** The words whose part of the app has pictures of its own. No film or series ever stands in for them. */
    val OWN = setOf(FanartWord.Music, FanartWord.YouTube, FanartWord.LiveTv, FanartWord.Morning)

    /** The films and series behind [word], of [pool]. What to watch and Discover are for what was not started yet. */
    fun cards(word: FanartWord, pool: Map<FanartKind, List<ShelfCard>>): List<ShelfCard> {
        if (word in OWN) return emptyList()
        word.kind?.let { return pool[it].orEmpty() }
        val all = pool.values.flatten()
        return when (word) {
            FanartWord.Tonight, FanartWord.Discover, FanartWord.MakeYourOwn, FanartWord.Underground, FanartWord.Curator -> all.filter { it !is ShelfCard.Progress }.ifEmpty { all }
            else -> all
        }
    }

    /** The part of the app a page of Settings is about, where that has pictures of its own. */
    fun wordOf(page: SettingsPage): FanartWord? = when (page) {
        SettingsPage.Music -> FanartWord.Music
        SettingsPage.YouTubeAccount -> FanartWord.YouTube
        SettingsPage.Iptv -> FanartWord.LiveTv
        else -> null
    }

    /** The artists to show, those played last first, then the library's own. */
    fun artists(played: List<String?>, library: List<String>): List<String> =
        (played.asSequence().filterNotNull() + library.asSequence()).map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.take(MOST * 2).toList()

    /** What the library already has of [artist], without the pictures left out on the Stage. */
    fun wide(artist: LibraryArtist?, leftOut: Set<String>): String? =
        artist?.art?.let { it.backgrounds + listOfNotNull(it.wideThumb) }?.firstOrNull { it !in leftOut }

    /** The newest videos of the channels you follow, else what YouTube picks, else what was watched here last. */
    fun videos(new: List<YouTubeVideo>, forYou: List<YouTubeVideo>, watched: Collection<YouTubeHistoryEntry>): List<FanartChoice> =
        new.ifEmpty { forYou }.ifEmpty { watched.sortedByDescending { it.watchedOn }.take(MOST).map { YouTubeVideo(it.videoId, it.title, it.channel, null, it.duration, null) } }
            .distinctBy { it.videoId }.take(MOST).map(FanartTubeRules::pictures)

    /** What to look up for a favourite channel; nothing for news and sport, which have no picture of their own. */
    fun looks(card: LiveTvHomeCard): List<FanartTvRules.Look> {
        val now = card.now ?: return emptyList()
        if (now.kind == IptvProgrammeKind.NEWS || now.kind == IptvProgrammeKind.SPORT) return emptyList()
        return FanartTvRules.looks(now, film = ShelfLiveRules.isFilm(now, card.name))
    }
}

/**
 * fork:fanart-look menu-art - the art behind the words of a menu is of what the word opens (Nick, Dec 25: "music doesn't
 * show TV shows"): artists behind Music, videos behind YouTube, what is on now behind Live TV. Kept for the session.
 */
internal object FanartMenuArt {
    internal var music by mutableStateOf<List<FanartChoice>>(emptyList())
    private var youTube by mutableStateOf<List<FanartChoice>>(emptyList())
    private var liveTv by mutableStateOf<List<FanartChoice>>(emptyList())

    /** The pictures of [word], empty while there are none; null: it shows films and series. */
    fun of(word: FanartWord?): List<FanartChoice>? = when (word) {
        FanartWord.Music -> music
        FanartWord.YouTube -> youTube
        FanartWord.LiveTv -> liveTv
        // No picture at all: one would have to be of a match.
        FanartWord.Morning -> emptyList()
        else -> null
    }

    /** Keeps the pictures current while Home is there; what is on the disk comes first. */
    suspend fun follow(words: Collection<FanartWord>) = withContext(Dispatchers.Default) {
        coroutineScope {
            if (FanartWord.Music in words) launch { followMusic() }
            if (FanartWord.YouTube in words) launch { followYouTube() }
            if (FanartWord.LiveTv in words) launch { followLiveTv() }
        }
    }

    private suspend fun followMusic() {
        MusicLibraryRepository.ensureLoaded()
        combine(
            MusicLibraryRepository.state.map { it.artists to it.settings.leftOutPictures }.distinctUntilChanged(),
            MusicPlayLog.entries.map { list -> list.asSequence().mapNotNull { it.artist }.distinct().take(FanartMenuRules.MOST * 2).toList() }.distinctUntilChanged(),
            ::Pair,
        ).collectLatest { (library, played) ->
            val (artists, leftOut) = library
            val byName = artists.associateBy { it.name.lowercase() }
            val names = FanartMenuRules.artists(played, artists.map { it.name })
            val known = names.mapNotNull { FanartMenuRules.wide(byName[it.lowercase()], leftOut) }.take(FanartMenuRules.MOST)
            if (known.isNotEmpty() || names.isEmpty()) music = known.map { listOf(FanartPicture(it)) }
            if (known.size >= ENOUGH) return@collectLatest
            // Artists that are played but not in the library: looked up, a few only.
            val found = known.toMutableList()
            for (name in names.filter { FanartMenuRules.wide(byName[it.lowercase()], leftOut) == null }.take(LOOK_UPS)) {
                val url = quietly { musicArtOf(name, byName[name.lowercase()], leftOut)?.wide?.firstOrNull { it !in leftOut } } ?: continue
                found += url
                music = found.distinct().map { listOf(FanartPicture(it)) }
            }
        }
    }

    private suspend fun followYouTube() = coroutineScope {
        launch {
            // The channel to watch as comes first, as on the YouTube page: feeds loaded before it would be another channel's.
            YouTubeMusicAuth.ensureLoaded()
            combine(YouTubeMusicAuth.state, YouTubeFeedRepository.channel, ::Pair).collect { (auth, account) ->
                if (!auth.signedIn) return@collect
                if (!account.resolved) YouTubeFeedRepository.loadChannels()
                else if (!account.needsChoice) YouTubeFeedRepository.feeds.value.getValue(YouTubeFeedKind.Subscriptions).let {
                    if (!it.loaded && !it.loading && it.error == null) YouTubeFeedRepository.load(YouTubeFeedKind.Subscriptions)
                }
            }
        }
        combine(YouTubeFeedRepository.feeds, YouTubeWatchHistory.entries) { feeds, watched ->
            FanartMenuRules.videos(feeds.getValue(YouTubeFeedKind.Subscriptions).videos, feeds.getValue(YouTubeFeedKind.Home).videos, watched.values)
        }.distinctUntilChanged().collect { youTube = it }
    }

    private suspend fun followLiveTv() {
        HomeLiveTvRow.cards.map { cards -> cards.filter { it.now != null } }.distinctUntilChanged().collectLatest { cards ->
            val found = ArrayList<FanartChoice>()
            for (card in cards) {
                if (found.size >= FanartMenuRules.MOST) break
                val url = quietly { FanartTvPictures.find(FanartMenuRules.looks(card)) } ?: card.nowImage ?: continue
                val choice = listOf(FanartPicture(ShelfLiveRules.sharper(url) ?: url))
                if (choice in found) continue
                found += choice
                // The first one at once; after that the old ones stay until all are known.
                if (liveTv.isEmpty()) liveTv = found.toList()
            }
            if (found.isNotEmpty() || cards.isEmpty()) liveTv = found
        }
    }

    private suspend fun <T> quietly(ask: suspend () -> T?): T? = try {
        ask()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        null
    }

    private const val ENOUGH = 3
    private const val LOOK_UPS = 4
}
