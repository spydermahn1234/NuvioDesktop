// FORK (Spyder): Nick's Side A, side B, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.record

import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicPlayback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * fork:side-a-side-b - "Play as a record" from the album page, the artist page's release menu and the music home's album
 * menu: the album's sides (its vinyl release, else split in two; at most 4 s) and then [com.nuvio.app.features.music.MusicPlayer.playAsRecord].
 */
internal object RecordPlay {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun start(album: MusicAlbum) {
        if (album.tracks.isEmpty()) return
        NuvioToastController.show("Putting ${album.title} on the turntable…")
        scope.launch {
            val sides = RecordSideBook.sides(album)
            MusicPlayback.player.playAsRecord(album, sides)
        }
    }
}
