// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.touchlab.kermit.Logger
import coil3.PlatformContext
import coil3.compose.LocalPlatformContext
import com.nuvio.app.features.music.Lyrics
import com.nuvio.app.features.music.LyricsLookup
import com.nuvio.app.features.music.LyricsRepository
import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicPlayback
import com.nuvio.app.features.music.MusicPlayer
import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.music.identity.playingArtist
import com.nuvio.app.features.music.library.MusicLibraryRepository
import com.nuvio.app.features.music.stageSongTitle
import com.nuvio.app.features.music.visualiser.songShape
import kotlinx.coroutines.delay

private const val AFTER_MS = 1_500L
private const val AHEAD = 12
private const val FEW = 4
private const val NEXT_AFTER_MS = 12_000L
private val log = Logger.withTag("StageShow")

/** The songs of [upcoming] by the next artist after [playing]; null when everything is by the same one. */
internal fun nextArtistsSong(playing: MusicTrack, upcoming: List<MusicTrack>): MusicTrack? {
    val name = playing.artists.firstOrNull()?.name
    return upcoming.firstOrNull { t -> t.artists.firstOrNull()?.name?.let { it.isNotBlank() && !it.equals(name, ignoreCase = true) } == true }
}

/**
 * fork:lyric-show, fork:song-rehearsal - while music plays, what the Stage needs is made before it asks: who is in the pictures of the artist who
 * plays, and then the whole next song: its words, what the AI says of them, what is in its pictures, and the first two of them cut out and
 * with their depth. So the next song begins with its plan made, and does not change while it plays. Behind the bar, so it is done when the Stage opens.
 */
@Composable
internal fun StageWarm(player: MusicPlayer) {
    val state by player.state.collectAsStateWithLifecycle()
    val library by MusicLibraryRepository.state.collectAsStateWithLifecycle()
    val open by MusicPlayback.nowPlayingOpen.collectAsStateWithLifecycle()
    val settings = library.settings
    val context = LocalPlatformContext.current
    val track = state.track ?: return
    LaunchedEffect(track.videoId, state.shuffled, settings.lyricShow, settings.lyricsOn, settings.leftOutPictures, open) {
        if (!settings.lyricShow || !settings.lyricsOn) return@LaunchedEffect
        suspend fun pictures(song: MusicTrack): List<String> {
            val artist = song.artists.firstOrNull()?.takeIf { it.name.isNotBlank() } ?: return emptyList()
            val known = playingArtist(song, null, MusicLibraryRepository.state.value)
            val own = known?.art?.backgrounds.orEmpty().ifEmpty { listOfNotNull(known?.art?.wideThumb) }
            return StageArts.load(artist.name, artist.browseId, own).orEmpty() - settings.leftOutPictures
        }
        // Nobody looks at the Stage: a few are enough, the rest when it is open.
        val most = if (open) StagePictures.MOST else FEW
        // The song itself comes first.
        delay(AFTER_MS)
        val arts = pictures(track)
        StageArts.first(arts, track.videoId)?.let { first ->
            StageCutouts.of(context, first)
            StagePictures.study(context, listOf(first) + (arts - first), most)
        }
        // Somebody who goes through the songs does not have each one prepared.
        delay(NEXT_AFTER_MS)
        val coming = player.upNext(AHEAD)
        val next = coming.firstOrNull()
        if (next != null) rehearse(context, next, state.album?.takeIf { a -> a.tracks.any { it.videoId == next.videoId } }, pictures(next), most, ask = open)
        val other = nextArtistsSong(track, coming)?.takeIf { it.videoId != next?.videoId } ?: return@LaunchedEffect
        StageArts.first(pictures(other), other.videoId)?.let { StageCutouts.of(context, it) }
    }
}

/** [ask]: the AI may be asked, once for each song: only while the Stage is open, so that music in the background costs nothing. */
private suspend fun rehearse(context: PlatformContext, song: MusicTrack, album: MusicAlbum?, arts: List<String>, most: Int, ask: Boolean) {
    val lines = ((LyricsRepository.lookup(song, album) as? LyricsLookup.Found)?.lyrics as? Lyrics.Synced)?.lines?.takeIf(FanartShowRules::canShow)
    val title = stageSongTitle(song.title)
    val sung = lines.orEmpty().map { it.text }.filter { it.isNotBlank() }
    val directions = song.artists.firstOrNull()?.name.orEmpty().let { if (ask && lines != null) StageWordActs.load(title, it, sung) else StageWordActs.peek(title, it, sung) }
    val first = StageArts.first(arts, song.videoId) ?: return
    StagePictures.study(context, listOf(first) + (arts - first), most)
    val shots = lines?.let { l ->
        val length = song.durationSeconds * 1_000L
        val scenes = FanartShowRules.scenes(title, l, length)
        val at = scenes.indices.filter { scenes[it].kind == FanartShowRules.Kind.Line }
        ShotRules.plan(scenes, songShape(null, l, length), arts, first, StagePictures.known(arts), directions.acts.mapNotNull { (n, act) -> at.getOrNull(n)?.let { it to act } }.toMap())
    }
    for (url in (shots?.shots?.map { it.url } ?: listOf(first)).distinct().take(2)) {
        StageCutouts.of(context, url)
        StagePlaces.of(context, url)
    }
    log.i { "Rehearsed $title: ${sung.size} lines, ${directions.acts.size} do what they say, ${arts.size} pictures, ${shots?.shots?.size ?: 1} of them planned" }
}
