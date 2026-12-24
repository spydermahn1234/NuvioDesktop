// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.LocalPlatformContext
import com.nuvio.app.features.home.fanart.isFanartLookOn
import com.nuvio.app.features.music.MusicPlayer
import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.music.identity.playingArtist
import com.nuvio.app.features.music.library.MusicLibraryRepository
import kotlinx.coroutines.delay

private const val AFTER_MS = 1_500L
private const val AHEAD = 12

/** The songs of [upcoming] by the next artist after [playing]; null when everything is by the same one. */
internal fun nextArtistsSong(playing: MusicTrack, upcoming: List<MusicTrack>): MusicTrack? {
    val name = playing.artists.firstOrNull()?.name
    return upcoming.firstOrNull { t -> t.artists.firstOrNull()?.name?.let { it.isNotBlank() && !it.equals(name, ignoreCase = true) } == true }
}

/**
 * fork:lyric-show - while music plays, whoever is in the first picture of the artist who plays, and then of the next one in
 * the queue, is cut out before the Stage asks for them. Behind the bar, so it is done when the Stage opens.
 */
@Composable
internal fun StageWarm(player: MusicPlayer) {
    val state by player.state.collectAsStateWithLifecycle()
    val library by MusicLibraryRepository.state.collectAsStateWithLifecycle()
    val settings = library.settings
    val context = LocalPlatformContext.current
    val track = state.track ?: return
    LaunchedEffect(track.videoId, state.shuffled, settings.lyricShow, settings.lyricsOn, settings.leftOutPictures) {
        if (!settings.lyricShow || !settings.lyricsOn || !isFanartLookOn()) return@LaunchedEffect
        // The song itself comes first.
        delay(AFTER_MS)
        for (song in listOfNotNull(track, nextArtistsSong(track, player.upNext(AHEAD)))) {
            val name = song.artists.firstOrNull()?.name?.takeIf { it.isNotBlank() } ?: continue
            val known = playingArtist(song, null, MusicLibraryRepository.state.value)
            val own = known?.art?.backgrounds.orEmpty().ifEmpty { listOfNotNull(known?.art?.wideThumb) }
            val arts = StageArts.load(name, song.artists.first().browseId, own) ?: continue
            val url = StageArts.first(arts - settings.leftOutPictures, song.videoId) ?: continue
            StageCutouts.of(context, url)
        }
    }
}
