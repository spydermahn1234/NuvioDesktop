package com.nuvio.app.features.remote

import com.nuvio.app.features.music.year.YearFigure
import com.nuvio.app.features.music.year.YearLine
import com.nuvio.app.features.music.year.YearSlide
import com.nuvio.app.features.music.year.YearStep
import com.nuvio.app.features.music.year.YearStoryState
import com.nuvio.app.features.tonight.minutesTonight

/**
 * fork:phone-remote — the library as the phone sees it, and how it travels.
 *
 * ```
 * phone: LIBRARY video | LIBRARY music
 * pc:    LIBRARY video <ready 0|1> <titles>
 *        LIBRARY music <ready 0|1> <artists> <albums>
 * phone: OPEN_TITLE <type> <id>                 opens the title's details on the PC
 * phone: PLAY_ALBUM <browseId> play|shuffle|queue
 * phone: ARTIST <channelId> mix|radio
 * pc:    OPENING <what> | CANT_OPEN             (for OPEN_TITLE, PLAY_ALBUM, ARTIST and RESUME)
 * phone: CONTINUE
 * pc:    CONTINUE <items>                       Continue Watching, newest first
 * phone: RESUME <parentId> <videoId>            plays it again from the same source, from where it stopped
 * ```
 * Each list is one field: records joined by `;`, a record's fields joined by `,`, every field URL-encoded (which
 * encodes `,` and `;`), so a whole library is a single line and a STATE push can never land in the middle of it.
 * An empty list is `-`, as is an empty field. `ready` is 0 while the PC is still loading the library; the phone asks
 * again shortly. Same version 1: an older PC ignores these lines, an older phone never sends them.
 *
 * The Android side reads these in the remote app's `RemoteClient.kt` (`LibraryLines`); change both together.
 */
/** A YouTube video item from the signed-in account feed or search, as the phone lists it. */
internal data class RemoteYouTubeVideo(
    val videoId: String,
    val title: String,
    val channel: String?,
    val details: String?,
    val duration: String?,
    val thumbnailUrl: String?,
    val watchedPercent: Int? = null,
)

internal data class RemoteTitle(
    /** The library row it sits in ("Movies", "Shows", a Trakt list, a local catalog). */
    val section: String,
    val type: String,
    val id: String,
    val name: String,
    val year: String?,
    val poster: String?,
    /** A second poster to try when [poster] (often a poster service) does not load. */
    val posterFallback: String?,
    val watched: Boolean,
)

/** One Continue Watching title: a film, or the episode of a show it stopped in. */
internal data class RemoteResume(
    val type: String,
    val parentId: String,
    val videoId: String,
    val title: String,
    /** "S2 E5 · The Episode" for a show; null for a film. */
    val episode: String?,
    val poster: String?,
    /** A landscape picture: the episode's still or the backdrop. */
    val still: String?,
    val positionMs: Long,
    val durationMs: Long,
    /** The source it last played from, as the source list names it; null when not kept. */
    val lastSource: String?,
    /** How far through, 0 to 1000 (some progress, from Trakt say, comes as a share without a duration). */
    val progressPermille: Int,
)

/** A lyric line for the phone: [words] (text, start, end in ms) when the source timed each word. */
internal data class RemoteLyricLine(val timeMs: Long?, val text: String, val words: List<Triple<String, Long, Long>> = emptyList())

/** A track in the music player's queue, as the phone lists it. */
internal data class RemoteQueueTrack(
    val videoId: String,
    val title: String,
    val artist: String,
    val seconds: Int,
    val cover: String?,
    /** After the playing one: can be moved next or removed. */
    val upcoming: Boolean,
)

/** fork:phone-remote music search - a song or video YouTube Music found; [video] plays as the video itself. */
internal data class RemoteMusicSong(
    val videoId: String,
    val title: String,
    val artist: String,
    val seconds: Int,
    val cover: String?,
    val video: Boolean,
)

/** fork:phone-remote music search - an album, EP or single YouTube Music found. */
internal data class RemoteMusicAlbum(
    val browseId: String,
    val title: String,
    val artist: String,
    val artistId: String?,
    val year: String?,
    val kind: String?,
    val cover: String?,
)

/** fork:phone-remote music search - an artist YouTube Music found ([id] is the channel id, as the library's). */
internal data class RemoteMusicArtist(val id: String, val name: String, val photo: String?)

/** An episode of a show, for the phone's season list. [videoId] is the id the details page plays it by. */
internal data class RemoteEpisode(
    val season: Int?,
    val episode: Int?,
    val title: String,
    val videoId: String,
    val thumbnail: String?,
    val released: String?,
    /** 0..1000 through it; 1000 when watched. */
    val progressPermille: Int,
)

internal data class RemoteArtist(val id: String, val name: String, val photo: String?, val starred: Boolean)

internal data class RemoteAlbum(
    val artistId: String,
    val browseId: String,
    val title: String,
    /** "Album", "EP", "Single" and the like. */
    val kind: String,
    val year: String?,
    val cover: String?,
    val starred: Boolean,
)

/**
 * fork:phone-remote menus - what a long press on the phone points at: a library poster (`title`), a Continue Watching
 * card (`resume`, [ref] = its video id), an episode row (`episode`, [ref] = the id it plays by) or a season header
 * (`season`, [ref] = the season number). [type] and [id] are the title's (the show's, for the last three).
 */
internal enum class RemoteMenuKind(val wire: String) {
    Title("title"), Resume("resume"), Episode("episode"), Season("season");

    companion object {
        fun fromWire(wire: String): RemoteMenuKind? = entries.firstOrNull { it.wire == wire }
    }
}

internal data class RemoteMenuTarget(val kind: RemoteMenuKind, val type: String, val id: String, val ref: String?)

/** One row of the phone's long-press sheet: [code] is what DO sends back, [label] what the row says. */
internal data class RemoteMenuAction(val code: String, val label: String)

/** A playlist the phone can add to. */
internal data class RemotePlaylistChoice(val id: String, val name: String, val count: Int)

/** The action codes. Stable on the wire; the phone picks an icon by them and shows any it does not know plainly. */
internal object RemoteMenuCode {
    const val WATCHED = "watched"
    const val PREVIOUS_WATCHED = "previous_watched"
    const val SEASON_WATCHED = "season_watched"
    const val EARLIER_SEASONS_WATCHED = "earlier_seasons_watched"
    const val LIBRARY = "library"
    const val ALL_LIBRARIES = "all_libraries"
    const val REWATCH = "rewatch"
    const val RESUME = "resume"
    const val FROM_START = "from_start"
    const val CHOOSE_SOURCE = "choose_source"
    const val RECAP = "recap"
    /** Opens the phone's playlist picker for [PLAYLIST_SCOPE_TITLE], `_EPISODE` or `_SEASON` (the DO's first argument). */
    const val PLAYLIST = "playlist"
    /** The playlist picker for the season an episode row or season header is in. */
    const val PLAYLIST_SEASON = "playlist_season"
    /** Adds to a playlist: arguments are the playlist id (`+` makes a new one), the scope, and a season (0 = every season). */
    const val ADD_TO_PLAYLIST = "add_to_playlist"
    const val NOT_INTERESTED = "not_interested"
    const val REMOVE = "remove"
    const val DETAILS = "details"

    const val PLAYLIST_SCOPE_TITLE = "title"
    const val PLAYLIST_SCOPE_EPISODE = "episode"
    const val PLAYLIST_SCOPE_SEASON = "season"
}

internal object PhoneRemoteLibraryLines {
    const val VIDEO = "video"
    const val MUSIC = "music"
    const val YOUTUBE_HOME = "home"
    const val YOUTUBE_SUBSCRIPTIONS = "subscriptions"
    const val YOUTUBE_HISTORY = "history"

    /** Posters and covers longer than this are dropped rather than sent: a data: URL, say. */
    private const val MAX_URL_CHARS = 1500
    private const val MAX_TEXT_CHARS = 200

    fun videoLine(ready: Boolean, titles: List<RemoteTitle>): String =
        "LIBRARY $VIDEO ${flag(ready)} " + records(titles) { title ->
            listOf(
                text(title.section), text(title.type), text(title.id), text(title.name), text(title.year),
                url(title.poster), url(title.posterFallback), flag(title.watched),
            )
        }

    /**
     * `SEARCH_RESULTS <loading 0|1> <query> <titles>`: what Nuvio's search finds in the addons' catalogs, sent to the
     * phone that asked (`SEARCH <query>`) as results arrive. Titles as in the video library, the section being the
     * catalog they came from; the phone opens one with OPEN_TITLE.
     */
    fun searchLine(query: String, loading: Boolean, titles: List<RemoteTitle>): String =
        "SEARCH_RESULTS ${flag(loading)} ${text(query)} " + records(titles) { title ->
            listOf(
                text(title.section), text(title.type), text(title.id), text(title.name), text(title.year),
                url(title.poster), url(title.posterFallback), flag(title.watched),
            )
        }

    /**
     * `MUSIC_RESULTS <failed 0|1> <query> <songs> <artists> <albums>`: what YouTube Music finds for the phone's music
     * search (`MUSIC_SEARCH <query>`). Songs: videoId, title, artist, seconds, cover, video 0|1 (played with
     * `PLAY_SONG <videoId> now|next|queue|radio`). Artists: channel id, name, photo (`ARTIST <id> radio` works for any).
     * Albums: browseId, title, artist, artist's channel id, year, kind, cover (`PLAY_ALBUM` and `ALBUM_TRACKS` take
     * any). The phone marks what is already in the library by those ids.
     */
    fun musicSearchLine(
        query: String,
        failed: Boolean,
        songs: List<RemoteMusicSong>,
        artists: List<RemoteMusicArtist>,
        albums: List<RemoteMusicAlbum>,
    ): String =
        "MUSIC_RESULTS ${flag(failed)} ${text(query)} " +
            records(songs) { s -> listOf(text(s.videoId), text(s.title), text(s.artist), s.seconds.coerceAtLeast(0).toString(), url(s.cover), flag(s.video)) } + " " +
            records(artists) { a -> listOf(text(a.id), text(a.name), url(a.photo)) } + " " +
            records(albums) { a -> listOf(text(a.browseId), text(a.title), text(a.artist), text(a.artistId), text(a.year), text(a.kind), url(a.cover)) }

    /**
     * `YOUTUBE <feed> <ready 0|1> <error or -> <videos>`: the signed-in YouTube account feed
     * (`home`, `subscriptions`, or `history`) from [YouTubeFeedRepository]. Each video is
     * `videoId,title,channel,details,duration,thumbnailUrl,watchedPercent`.
     */
    fun youtubeFeedLine(
        feed: String,
        ready: Boolean,
        videos: List<RemoteYouTubeVideo>,
        error: String? = null,
    ): String =
        "YOUTUBE $feed ${flag(ready)} ${text(error)} " + youtubeRecords(videos)

    /**
     * `YT_SEARCH_RESULTS <loading 0|1> <query> <error or -> <videos>`: YouTube search results
     * for `YT_SEARCH <query>`, using the same signed-in session and video record layout as `YOUTUBE`.
     */
    fun youtubeSearchLine(
        query: String,
        loading: Boolean,
        videos: List<RemoteYouTubeVideo>,
        error: String? = null,
    ): String =
        "YT_SEARCH_RESULTS ${flag(loading)} ${text(query)} ${text(error)} " + youtubeRecords(videos)

    private fun youtubeRecords(videos: List<RemoteYouTubeVideo>): String =
        records(videos) { video ->
            listOf(
                text(video.videoId),
                text(video.title),
                text(video.channel),
                text(video.details),
                text(video.duration),
                url(video.thumbnailUrl),
                video.watchedPercent?.coerceIn(0, 100)?.toString() ?: "-",
            )
        }

    /** `QUEUE <playing index> <tracks>`; see PhoneRemoteMusic. */
    fun queueLine(playing: Int, tracks: List<RemoteQueueTrack>): String =
        "QUEUE $playing " + records(tracks) { t ->
            listOf(text(t.videoId), text(t.title), text(t.artist), t.seconds.coerceAtLeast(0).toString(), url(t.cover), flag(t.upcoming))
        }

    /**
     * `ALBUM_TRACKS <browseId> <tracks>`: an album's songs for the phone's album sheet, each videoId, title, artist,
     * seconds and playable 0|1. The phone plays one with `PLAY_TRACK <browseId> <index>` (from 0, in this order).
     */
    fun albumTracksLine(browseId: String, tracks: List<RemoteQueueTrack>): String =
        "ALBUM_TRACKS ${text(browseId)} " + records(tracks) { t ->
            listOf(text(t.videoId), text(t.title), text(t.artist), t.seconds.coerceAtLeast(0).toString(), flag(t.upcoming))
        }

    /**
     * `LYRICS synced|plain|none <title> <lines>`, each line its time in ms (`-` for plain), its text and, when the source
     * timed every word, the words as `word:start:end` joined by `|` (else `-`): what the stage's Loud style lands words on.
     */
    fun lyricsLine(kind: String, title: String?, lines: List<RemoteLyricLine>): String =
        "LYRICS $kind ${text(title)} " + records(lines.take(MAX_LYRIC_LINES)) { line ->
            listOf(
                line.timeMs?.coerceAtLeast(0L)?.toString() ?: "-",
                text(line.text),
                line.words.takeIf { it.isNotEmpty() }
                    ?.joinToString("|") { (word, start, end) -> "${word.replace('|', ' ').replace(':', ' ')}:$start:$end" }
                    ?.let(PhoneRemoteProtocol::encode) ?: "-",
            )
        }

    private const val MAX_LYRIC_LINES = 400

    /**
     * `EPISODES <type> <id> <found 0|1> <episodes>`: a show's episodes for the phone's season list, each season,
     * episode, title, videoId, thumbnail, released and progress (0..1000). The phone plays one with
     * `PLAY_EPISODE <type> <id> <videoId>`.
     */
    fun episodesLine(type: String, id: String, found: Boolean, episodes: List<RemoteEpisode>): String =
        "EPISODES ${text(type)} ${text(id)} ${flag(found)} " + records(episodes) { e ->
            listOf(
                e.season?.toString() ?: "-", e.episode?.toString() ?: "-", text(e.title), text(e.videoId), url(e.thumbnail),
                text(e.released?.take(10)), e.progressPermille.coerceIn(0, 1000).toString(),
            )
        }

    fun musicLine(ready: Boolean, artists: List<RemoteArtist>, albums: List<RemoteAlbum>): String =
        "LIBRARY $MUSIC ${flag(ready)} " +
            records(artists) { artist -> listOf(text(artist.id), text(artist.name), url(artist.photo), flag(artist.starred)) } + " " +
            records(albums) { album ->
                listOf(
                    text(album.artistId), text(album.browseId), text(album.title), text(album.kind),
                    text(album.year), url(album.cover), flag(album.starred),
                )
            }

    /**
     * fork:tonight - `PICKS <bedMinuteOfDay> <picks>`: each `type,id,name,year,minutes,why,poster`, `-` for none. The
     * phone plays one with `PLAY_TITLE <type> <id>` and passes one over with `PICKS_SKIP <type> <id>`.
     */
    fun picksLine(bedMinuteOfDay: Int, picks: List<com.nuvio.app.features.tonight.TonightPick>): String =
        "PICKS $bedMinuteOfDay " + records(picks) { pick ->
            val title = pick.title
            listOf(
                text(title.type), text(title.id), text(title.name), title.year?.toString() ?: "-",
                title.minutesTonight()?.toString() ?: "-", text(pick.why), url(title.poster),
            )
        }

    fun continueLine(items: List<RemoteResume>): String =
        "CONTINUE " + records(items) { item ->
            listOf(
                text(item.type), text(item.parentId), text(item.videoId), text(item.title), text(item.episode),
                url(item.poster), url(item.still), item.positionMs.coerceAtLeast(0L).toString(),
                item.durationMs.coerceAtLeast(0L).toString(), text(item.lastSource),
                item.progressPermille.coerceIn(0, 1000).toString(),
            )
        }

    /**
     * `SOURCES <open 0|1> <loading 0|1> <title> <sources>`: the source list on screen, pushed whenever it changes, and
     * `SOURCES 0 0 - -` once it closes. Each source: name, detail, addon, size in bytes, instant, playable. The phone
     * picks one with `PICK_SOURCE <n>` (from 1, in this order).
     */
    fun sourcesLine(list: RemoteSourceList?): String {
        if (list == null) return "SOURCES 0 0 - -"
        return "SOURCES 1 ${flag(list.loading)} ${text(list.title)} " + records(list.sources) { source ->
            listOf(
                text(source.name), detail(source.detail), text(source.addon),
                source.sizeBytes?.takeIf { it > 0L }?.toString() ?: "-", flag(source.instant), flag(source.playable),
            )
        }
    }

    /**
     * `SUBTITLES <loading 0|1> <choices>`: the film player's subtitles for the phone's list (long press on its
     * Subtitles tile). Each choice: label, detail, group ("Off", "Built-in" or an add-on's name), selected. The first is
     * always Off. The phone picks one with `PICK_SUBTITLE <n>` (from 1, in this order).
     */
    fun subtitlesLine(list: com.nuvio.app.features.remote.RemoteSubtitleList?): String {
        if (list == null) return "SUBTITLES 0 -"
        return "SUBTITLES ${flag(list.loading)} " + records(list.choices) { c ->
            listOf(text(c.label), text(c.detail), text(c.group), flag(c.selected))
        }
    }

    /** `AUDIO 0 <choices>`: the film player's audio tracks, the same fields as [subtitlesLine] (group empty, no Off). */
    fun audioLine(list: com.nuvio.app.features.remote.RemoteSubtitleList?): String {
        if (list == null) return "AUDIO 0 -"
        return "AUDIO 0 " + records(list.choices) { c -> listOf(text(c.label), text(c.detail), text(c.group), flag(c.selected)) }
    }

    /** A source's description runs to several lines (file name, size, seeders); kept whole, up to a point. */
    /**
     * fork:phone-remote tonight - `TONIGHT 0` while the Tonight picker is not on screen, else
     * `TONIGHT 1 <view> <mode> <loading> <number> <total> <countFrom> <countLeft> <reshuffleLeft> <prompt> <leftLabel>
     * <leftDetail> <rightLabel> <rightDetail> <answers> <cards> <extra> <seconds> <secondsTotal> <paused> <selected>`:
     * always twenty-one fields, `-` for an empty one (the last five came with every mode on the phone, Nov 11; older
     * apps read the first sixteen and ignore them). Answers are records of one field; each card is slot, name, why,
     * meta, poster, flag (older apps read the first five). The phone answers with
     * `TONIGHT_DO <action> [n]` (see RemoteTonightAction). Mirrored by `parseTonight` in the app's LibraryLines.kt.
     */
    fun tonightLine(screen: com.nuvio.app.features.remote.RemoteTonightScreen?): String {
        if (screen == null) return "TONIGHT 0"
        return listOf(
            "TONIGHT", "1",
            text(screen.view), text(screen.mode), flag(screen.loading),
            screen.number.toString(), screen.total.toString(), screen.countFrom.toString(), screen.countLeft.toString(),
            flag(screen.reshuffleLeft),
            text(screen.prompt), text(screen.leftLabel), text(screen.leftDetail), text(screen.rightLabel), text(screen.rightDetail),
            records(screen.answers) { listOf(text(it)) },
            records(screen.cards) { c -> listOf(text(c.slot), text(c.name), text(c.why), text(c.meta), url(c.poster), flag(c.flag)) },
            text(screen.extra),
            screen.seconds.toString(),
            screen.secondsTotal.toString(),
            flag(screen.paused),
            screen.selected.toString(),
        ).joinToString(" ")
    }

    /**
     * fork:phone-remote live-tv: `LIVETV 0`, or `LIVETV 1 <stage> <heading> <sub> <stages> <items> <buttons> <empty>`.
     * Stages are `name,label`; items `group,index,slot,title,sub,picture,live,progress,action`; buttons
     * `group,index,label,accent`. At most 60 items.
     */
    fun liveTvLine(screen: com.nuvio.app.features.remote.RemoteLiveTvScreen?): String {
        if (screen == null) return "LIVETV 0"
        return listOf(
            "LIVETV", "1",
            text(screen.stage), text(screen.heading), text(screen.sub),
            records(screen.stages) { (name, label) -> listOf(text(name), text(label)) },
            records(screen.items.take(60)) { i ->
                listOf(text(i.group), i.index.toString(), text(i.slot), text(i.title), text(i.sub), url(i.picture), flag(i.live), i.progress.toString(), text(i.action))
            },
            records(screen.buttons) { b -> listOf(text(b.group), b.index.toString(), text(b.label), flag(b.accent)) },
            text(screen.empty),
        ).joinToString(" ")
    }

    /**
     * fork:watch-along: `ALONG 0` while nothing with a companion plays, else
     * `ALONG 1 <status> <title> <total> <fromAi> <moments> <people>`. Status is building, ready or none; moments
     * (at most 40, oldest first, only those the film has reached) are `atMs,kind,title,text`; people (only those the
     * film has reached) are `character,actor,photo,firstMs,note,now`. Mirrored by `parseAlong` in the app's LibraryLines.kt.
     */
    fun alongLine(along: com.nuvio.app.features.watchalong.RemoteWatchAlong?): String {
        if (along == null) return "ALONG 0"
        return listOf(
            "ALONG", "1",
            along.status.wire, text(along.title), along.total.toString(), flag(along.fromAi),
            records(along.moments.takeLast(40)) { m -> listOf(m.atMs.toString(), text(m.kind.label), text(m.title), text(m.text)) },
            records(along.people.take(20)) { p ->
                listOf(text(p.character), text(p.actor), url(p.photo), p.firstMs.toString(), text(p.note), flag(p.character in along.aroundNow))
            },
        ).joinToString(" ")
    }

    /**
     * fork:auditorium seat: `SEATS 0` while no seat can be chosen, else `SEATS 1 <title> <row> <col> <rows>`: your seat
     * (`-` `-` behind the last row) and the rows front first as `first,pattern`, one letter per column from `first`:
     * `.` no seat, `o` free, `x` taken. The phone answers `PICK_SEAT <row> <col>`. Mirrored by `parseSeats` in the
     * app's LibraryLines.kt.
     */
    fun seatsLine(screen: com.nuvio.app.features.remote.RemoteSeatsScreen?): String {
        if (screen == null) return "SEATS 0"
        return listOf(
            "SEATS", "1",
            text(screen.title),
            screen.row?.toString() ?: "-",
            screen.col?.toString() ?: "-",
            records(screen.rows.take(MAX_SEAT_ROWS)) { (first, pattern) ->
                listOf(first.toString(), pattern.filter { it == '.' || it == 'o' || it == 'x' }.take(MAX_SEAT_COLS).ifEmpty { "-" })
            },
        ).joinToString(" ")
    }

    private const val MAX_SEAT_ROWS = 20

    /**
     * fork:intermission: `INTERMISSION 1 <remainingMs> <totalMs> <title>` while a film's interval counts down (the
     * card is up), else `INTERMISSION 0`. Sent on change only; the phone counts down by itself and answers `BACK_NOW`.
     */
    fun intermissionLine(request: com.nuvio.app.features.preroll.intermission.IntermissionRequest?): String {
        if (request == null || request.phase != com.nuvio.app.features.preroll.intermission.IntermissionPhase.Covering) {
            return "INTERMISSION 0"
        }
        val total = request.totalMs.coerceAtLeast(0L)
        return listOf("INTERMISSION", "1", request.remainingMs.coerceIn(0L, total).toString(), total.toString(), text(request.title))
            .joinToString(" ")
    }

    /**
     * fork:side-a-side-b: `RECORD 1 <side> <awaiting> <title>` while an album plays as a record (the side's letter,
     * 1 while it waits to be turned over, the album), else `RECORD 0`. Sent on change; the phone answers `FLIP`.
     */
    fun recordLine(state: com.nuvio.app.features.music.MusicPlayerState): String {
        val record = state.record ?: return "RECORD 0"
        if (state.track == null) return "RECORD 0"
        val letter = record.sides.sides.getOrNull(record.side)?.letter ?: return "RECORD 0"
        return listOf("RECORD", "1", letter.toString(), if (record.awaitingFlip) "1" else "0", text(state.album?.title))
            .joinToString(" ")
    }

    /**
     * fork:your-year: `YEAR 1 <slide> <slides> <paused> <kicker> <big> <small>` while the story is open (the step from
     * 1, of how many, 1 while paused, then [yearFace]'s words), else `YEAR 0`. Sent on change, not on every tick.
     */
    fun yearLine(state: YearStoryState?): String {
        if (state == null || state.steps.isEmpty()) return "YEAR 0"
        val i = state.index.coerceIn(0, state.steps.lastIndex)
        val (kicker, big, small) = yearFace(state.steps[i])
        return listOf("YEAR", "1", (i + 1).toString(), state.steps.size.toString(), flag(state.paused), text(kicker), text(big), text(small))
            .joinToString(" ")
    }

    /** fork:your-year: a step's heading, its big words and the line under them, worded as the TV's slide words them. */
    internal fun yearFace(step: YearStep): Triple<String, String, String?> {
        val slide = step.slide
        fun under(vararg parts: String?) = parts.filterNot { it.isNullOrBlank() }.joinToString(" · ").ifEmpty { null }
        fun figure(f: YearFigure, extra: String? = null) = Triple(slide.kicker, "${f.number} ${f.unit}", under(f.detail, extra))
        fun line(l: YearLine?, rank: Int? = null) = Triple(slide.kicker, l?.title.orEmpty(), l?.let { under(rank?.toString(), it.subtitle, it.detail) })
        return when (slide) {
            is YearSlide.MusicMinutes -> figure(slide.figure, slide.source)
            is YearSlide.FilmHours -> figure(slide.figure)
            is YearSlide.SeriesEpisodes -> figure(slide.figure)
            is YearSlide.TopArtists -> line(slide.artists.firstOrNull(), 1)
            is YearSlide.TopSongs -> line(slide.songAt(step.stepInSlide), slide.rankAt(step.stepInSlide))
            is YearSlide.FilmGenres -> line(slide.genres.firstOrNull(), 1)
            is YearSlide.TopShows -> line(slide.shows.firstOrNull(), 1)
            is YearSlide.Finished -> line(slide.shows.firstOrNull(), 1)
            is YearSlide.MusicEra -> Triple(slide.kicker, slide.era, slide.detail)
            is YearSlide.MusicTopDay -> line(slide.song)
            is YearSlide.FirstAndLast -> Triple(slide.kicker, slide.first.title, under("LAST", slide.last.title))
            is YearSlide.Rewatched -> line(slide.film)
            is YearSlide.LateNight -> line(slide.film)
            is YearSlide.BusiestMonth -> Triple(slide.kicker, slide.month, null)
            is YearSlide.Binge -> line(slide.show)
            is YearSlide.Dropped -> line(slide.show)
            is YearSlide.UsualHour -> Triple(slide.kicker, slide.time, null)
            is YearSlide.Summary -> Triple(slide.kicker, listOfNotNull(slide.music, slide.films, slide.series)
                .joinToString(" · ") { "${it.number} ${it.unit}" }, null)
        }
    }

    private const val MAX_SEAT_COLS = 80

    /**
     * fork:phone-remote shelf-home: `HOME 0` while the shelf home is not on screen, else
     * `HOME 1 <mode> <tabId> <tabTitle> <shelfKey> <rowTitle> <row> <rows> <index> <count> <from> <title> <facts> <art>
     * <view> <cards>`: row and index from 0; cards (at most 20, the first at `from` in the row) are `title,poster`.
     * The phone answers with `HOME_DO ...` (RemoteShelfHomeAction). Mirrored by `parseHome` in the app's LibraryLines.kt.
     */
    fun homeLine(screen: com.nuvio.app.features.remote.RemoteShelfHomeScreen?): String {
        if (screen == null) return "HOME 0"
        return listOf(
            "HOME", "1",
            text(screen.mode), key(screen.tabId), text(screen.tabTitle), key(screen.shelfKey), text(screen.rowTitle),
            screen.row.toString(), screen.rows.toString(), screen.index.toString(), screen.count.toString(), screen.from.toString(),
            text(screen.title), text(screen.facts), url(screen.art), text(screen.view),
            records(screen.cards.take(com.nuvio.app.features.remote.RemoteShelfHomeRules.WINDOW)) { c -> listOf(text(c.title), url(c.poster)) },
        ).joinToString(" ")
    }

    /**
     * fork:phone-remote shelf-home: `SHELVES 0`, or `SHELVES 1 <rows>`: every row of every tab in the Shelves overlay's
     * groups, as `tabId,tabTitle,group,bucket,key,title` (bucket `-` outside a letter range). Sent only when it changes.
     */
    fun shelvesLine(screen: com.nuvio.app.features.remote.RemoteShelfHomeScreen?): String {
        if (screen == null) return "SHELVES 0"
        return "SHELVES 1 " + records(screen.shelves.take(MAX_SHELVES)) { r ->
            listOf(key(r.tabId), text(r.tabTitle), text(r.group), text(r.bucket), key(r.key), text(r.title))
        }
    }

    private const val MAX_SHELVES = 1000

    /** A shelf key goes back to the PC as it was, so it is never shortened like a display text. */
    private fun key(value: String?): String = value?.takeIf { it.isNotEmpty() && it.length <= 400 }?.let(PhoneRemoteProtocol::encode) ?: "-"

    /**
     * fork:phone-remote pad: `PAD <0|1> <places>` and, with 1, `<place> <heading> <row> <title> <facts> <up> <down> <left> <right>
     * <art> <index> <count> <key>`; `-` for a name that is not there. Mirrored by `PadLines` in Brain's remote.
     */
    fun padLine(screen: RemotePadScreen?, places: Collection<RemotePlace>): String {
        val has = places.joinToString(",") { it.wire }.ifEmpty { "-" }
        if (screen == null) return "PAD 0 $has"
        return listOf(
            "PAD", "1", has, text(screen.place), text(screen.heading), text(screen.row), text(screen.title), text(screen.facts),
            text(screen.up), text(screen.down), text(screen.left), text(screen.right), url(screen.art),
            screen.index.toString(), screen.count.toString(), text(screen.key),
        ).joinToString(" ")
    }

    // --- fork:phone-remote menus: the long-press sheet (see PhoneRemoteActions). ---

    /** What the phone should reload after a menu action changed something. */
    const val REFRESH_LIBRARY = "library"
    const val REFRESH_CONTINUE = "continue"
    const val REFRESH_EPISODES = "episodes"

    private fun target(target: RemoteMenuTarget): String =
        "${target.kind.wire} ${text(target.type)} ${text(target.id)} ${text(target.ref)}"

    /** `MENU <kind> <type> <id> <ref> <heading> <detail> <actions>`: the sheet for a long press, actions as `code,label`. */
    fun menuLine(target: RemoteMenuTarget, heading: String, detail: String?, actions: List<RemoteMenuAction>): String =
        "MENU ${target(target)} ${text(heading)} ${text(detail)} " + records(actions) { listOf(text(it.code), text(it.label)) }

    /** `DONE <ok 0|1> <message> <refresh>`: a menu action finished; refresh is a comma list of what to ask for again. */
    fun doneLine(ok: Boolean, message: String, refresh: Collection<String> = emptyList()): String =
        "DONE ${flag(ok)} ${text(message)} ${refresh.joinToString(",").ifEmpty { "-" }}"

    /**
     * `PLAYLISTS <kind> <type> <id> <ref> <scope> <label> <seasons> <playlists>`: the phone's playlist picker. Seasons
     * (a show added from its poster: pick one or all) are numbers; playlists are `id,name,entries`.
     */
    fun playlistsLine(target: RemoteMenuTarget, scope: String, label: String, seasons: List<Int>, playlists: List<RemotePlaylistChoice>): String =
        "PLAYLISTS ${target(target)} ${text(scope)} ${text(label)} " +
            records(seasons) { listOf(it.toString()) } + " " +
            records(playlists) { listOf(text(it.id), text(it.name), it.count.coerceAtLeast(0).toString()) }

    /** `RECAP <state 0 writing|1 ready|2 failed> <heading> <text>`: the AI recap the episode or season menu asked for. */
    fun recapLine(state: Int, heading: String, body: String?): String =
        "RECAP ${state.coerceIn(0, 2)} ${text(heading)} " +
            (body?.trim()?.take(MAX_RECAP_CHARS)?.takeIf { it.isNotEmpty() }?.let(PhoneRemoteProtocol::encode) ?: "-")

    private const val MAX_RECAP_CHARS = 6000

    private fun detail(value: String?): String = value?.trim()?.take(MAX_DETAIL_CHARS)?.takeIf { it.isNotEmpty() }
        ?.let(PhoneRemoteProtocol::encode) ?: "-"

    private const val MAX_DETAIL_CHARS = 400

    private fun flag(value: Boolean) = if (value) "1" else "0"

    private fun text(value: String?): String = value?.trim()?.take(MAX_TEXT_CHARS)?.takeIf { it.isNotEmpty() }
        ?.let(PhoneRemoteProtocol::encode) ?: "-"

    private fun url(value: String?): String = value?.trim()?.takeIf { it.isNotEmpty() && it.length <= MAX_URL_CHARS }
        ?.let(PhoneRemoteProtocol::encode) ?: "-"

    private fun <T> records(items: List<T>, fields: (T) -> List<String>): String =
        if (items.isEmpty()) "-" else items.joinToString(";") { fields(it).joinToString(",") }
}
