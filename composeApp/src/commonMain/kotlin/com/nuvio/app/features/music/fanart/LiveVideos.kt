package com.nuvio.app.features.music.fanart

import com.nuvio.app.core.prove.Prove
import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicArtistRef
import com.nuvio.app.features.music.MusicCatalog
import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.music.listQueue
import com.nuvio.app.features.music.splitYouTubeMusicTitle
import com.nuvio.app.features.music.youTubeThumbnail
import com.nuvio.app.features.trailer.TrailerPlaybackResolver
import com.nuvio.app.features.trailer.YouTubeSearchHit
import kotlin.coroutines.cancellation.CancellationException

/*
 * fork:live-videos - "Live videos" on an artist's page (Nick, Dec 28 2026): what an artist played live and only ever put on
 * YouTube as a video. YouTube Music does not have these as songs, so plain YouTube is searched, and what comes back is
 * looked through: it has to be live, and it has to be theirs.
 */

/** The pure part; tested in LiveVideosTest. */
internal object LiveVideoRules {
    private const val SONGS_ASKED = 3
    private const val SHORTEST_SECONDS = 60
    private const val LONGEST_SECONDS = 3 * 60 * 60
    private const val MOST = 50

    /** Lower case, words apart by one space, and a space at both ends, so that whole words can be looked for. */
    private fun folded(text: String): String =
        " " + text.lowercase().replace(APOSTROPHE, "").map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").trim().replace(SPACES, " ") + " "

    /** The searches: the artist alone, then with the best known songs, because a short name ("Ren") finds other people too. */
    fun queries(artist: String, songs: List<String>): List<String> =
        listOf("$artist live") + songs.map(::plain).filter { it.isNotBlank() }.distinctBy(::folded).take(SONGS_ASKED).map { "$artist $it live" }

    /** A song's name without what stands in brackets: "Hi Ren (Live)" is "Hi Ren". */
    private fun plain(song: String): String = song.replace(BRACKETS, " ").trim()

    /** True for the artist's own channel: "Ren", "RenVEVO", "Ren - Topic", "RenMakesMusic"; not "Renault". */
    fun isOwn(channel: String, artist: String): Boolean {
        val name = channel.trim().removeSuffix(" - Topic")
        if (folded(name) == folded(artist)) return true
        val joined = artist.filter { it.isLetterOrDigit() }
        for (start in listOf(artist, joined)) {
            if (start.isEmpty() || !name.startsWith(start, ignoreCase = true)) continue
            val next = name.getOrNull(start.length) ?: return true
            if (OWN_REST.containsMatchIn(name.substring(start.length)) || next.isUpperCase() && start.last().isLowerCase() && name[start.length - 1].isLowerCase()) return true
        }
        return false
    }

    /** The live videos of [artist] among [hits]: their own channel's first, then the most watched. */
    fun pick(hits: List<YouTubeSearchHit>, artist: String, artistId: String?, songs: List<String>): List<MusicTrack> {
        val who = folded(artist)
        // Longest first: "Hi Ren" goes before "Hi" could take half of it away.
        val known = songs.map { folded(plain(it)) }.filter { it.length > 4 }.distinct().sortedByDescending { it.length }
        return hits.distinctBy { it.videoId }
            .filter { it.durationSeconds in SHORTEST_SECONDS..LONGEST_SECONDS }
            .mapNotNull { hit ->
                val own = isOwn(hit.channel, artist)
                val title = folded(hit.title)
                // The names are taken away first: a song that is called "Live Forever" is not live for that.
                val says = (known + who).fold(title) { left, name -> left.replace(name, " ") }
                val theirs = own || who in title && (hit.verified || known.any { it in title })
                if (!theirs || !LIVE.containsMatchIn(says) || NOT_IT.containsMatchIn(says) || !own && COVER.containsMatchIn(says)) null else hit to own
            }
            .sortedWith(compareByDescending<Pair<YouTubeSearchHit, Boolean>> { it.second }.thenByDescending { it.first.views })
            .take(MOST)
            .mapIndexed { i, (hit, _) -> track(hit, artist, artistId, i + 1) }
    }

    private fun track(hit: YouTubeSearchHit, artist: String, artistId: String?, number: Int): MusicTrack {
        var (by, song) = splitYouTubeMusicTitle(hit.title, hit.channel)
        val who = folded(artist)
        // "Song (Live) - Artist": the other way round.
        if (who !in folded(by) && folded(song).startsWith(who)) by = song.also { song = by }
        // The tidying takes "(Official Live Video)" off; here that is the point of it.
        if (!LIVE.containsMatchIn(folded(song))) song += " (Live)"
        val guests = if (who !in folded(by)) emptyList() else by.replace(Regex("(?<![\\p{L}\\d])${Regex.escape(artist)}(?![\\p{L}\\d])", RegexOption.IGNORE_CASE), "|").split(GUESTS).map { it.trim() }.filter { it.isNotEmpty() }
        return MusicTrack(
            videoId = hit.videoId,
            title = song,
            artists = listOf(MusicArtistRef(artist, artistId)) + guests.map { MusicArtistRef(it, null) },
            durationSeconds = hit.durationSeconds,
            trackNumber = number,
            isAvailable = true,
            coverUrl = youTubeThumbnail(hit.videoId),
            isVideo = true,
        )
    }

    private val SPACES = Regex(" +")
    private val APOSTROPHE = Regex("['’]")
    private val BRACKETS = Regex("[(\\[][^)\\]]*[)\\]]")
    private val OWN_REST = Regex("^\\s*(vevo|official|music|tv|band|channel)\\b", RegexOption.IGNORE_CASE)
    private val GUESTS = Regex("\\||,|\\s+(?:x|&|feat\\.?|ft\\.?|with|vs\\.?)\\s+|^(?:x|&|feat\\.?|ft\\.?|with|vs\\.?)\\s+|\\s+(?:x|&|feat\\.?|ft\\.?|with|vs\\.?)$", RegexOption.IGNORE_CASE)

    // These are held against folded text: lower case, no signs.
    private val LIVE = Regex(" (live|unplugged|busking|sessions?|in concert|tiny desk|performs?|performing|performance|acoustic) ")
    private val NOT_IT = Regex(
        " (reacts?|reacting|reactions?|karaoke|tutorial|lesson|how to play|vocal coach|first time|review|explained|analysis|interview|lyrics?|letra|" +
            "tribute|trailer|teaser|shorts|instrumental|mashup|official audio|behind the scenes|making of) ",
    )
    private val COVER = Regex(" (cover|covers|covered) ")
}

/** Looks for them, one search after another. Null when YouTube gave no answer; no tracks when it knows of none. Asked once a session. */
internal object LiveVideos {
    private val found = HashMap<String, MusicAlbum>()

    fun list(artistId: String, name: String) = MusicSourceList(artistId, "$name live", MusicSourceList.Kind.Live, null)

    suspend fun load(catalog: MusicCatalog, source: MusicSourceList): MusicAlbum? {
        found[source.id]?.let { return it }
        val name = source.title.removeSuffix(" live")
        val songs = answer { catalog.artist(source.id) }?.topSongs.orEmpty().map { it.title }
        val hits = LiveVideoRules.queries(name, songs).flatMap { query -> answer { TrailerPlaybackResolver.searchYouTube(query) }.orEmpty() }
        if (hits.isEmpty()) return null
        val tracks = LiveVideoRules.pick(hits, name, source.id, songs)
        Prove.that(tracks.isNotEmpty(), "live_videos", "${tracks.size} of ${hits.distinctBy { it.videoId }.size} for $name")
        return listQueue("live:${source.id}", source.title, "Playlist", null, listOf(MusicArtistRef(name, source.id)), tracks).also { found[source.id] = it }
    }

    private suspend fun <T> answer(ask: suspend () -> T?): T? = try {
        ask()
    } catch (stopped: CancellationException) {
        throw stopped
    } catch (failed: Throwable) {
        null
    }
}
