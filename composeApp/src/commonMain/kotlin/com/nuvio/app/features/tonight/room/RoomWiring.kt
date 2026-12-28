// FORK (Spyder): fork:read-the-room, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.tonight.room

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.discover.DiscoverAiSettingsRepository
import com.nuvio.app.features.music.MusicPlayback
import com.nuvio.app.features.music.rememberMusicReducedMotion
import com.nuvio.app.features.premiere.Premiere
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.tonight.ByteNuvio
import com.nuvio.app.features.tonight.BytePage
import com.nuvio.app.features.tonight.ByteSection
import com.nuvio.app.features.tonight.TonightClock
import com.nuvio.app.features.tonight.TonightController
import com.nuvio.app.features.tonight.TonightPoolState
import com.nuvio.app.features.tonight.TonightSettings
import com.nuvio.app.features.tonight.TonightTaste
import com.nuvio.app.features.tonight.TonightTitle
import java.time.ZoneId

/** Whether What to watch shows Read the Room, and whether its word is there. */
internal class RoomDoor {
    var open by mutableStateOf(false)
        internal set
    var offered by mutableStateOf(false)
        internal set

    fun enter() {
        Room.store.switch { it.copy(last = true) }
        open = true
    }

    /** Back to the picker as it was, which is then what opens the next time too. */
    fun close() {
        if (Room.store.state.value.switch.on) Room.store.switch { it.copy(last = false) }
        open = false
    }
}

@Composable
internal fun rememberRoomDoor(clock: TonightClock): RoomDoor {
    remember { Room.store.load() }
    val kept by Room.store.state.collectAsStateWithLifecycle()
    val door = remember {
        RoomDoor().also { d ->
            val s = Room.store.state.value.switch
            d.offered = s.on && s.quiet != clock.night
            d.open = d.offered && s.last
        }
    }
    val offered = kept.switch.on && kept.switch.quiet != clock.night
    LaunchedEffect(offered) {
        door.offered = offered
        if (!offered) door.open = false
    }
    return door
}

/** [RoomScreen] with what the rest of Nuvio has. */
@Composable
internal fun RoomHost(
    clock: TonightClock, settings: TonightSettings, pool: TonightPoolState, taste: TonightTaste, reshuffleLeft: Boolean, onReshuffled: () -> Unit,
    onPlay: (TonightTitle) -> Unit, onDetails: (TonightTitle) -> Unit, onPicker: () -> Unit,
) {
    remember { DiscoverAiSettingsRepository.ensureLoaded() }
    val profile by ProfileRepository.state.collectAsStateWithLifecycle()
    val kept by Room.store.state.collectAsStateWithLifecycle()
    val byte by ByteNuvio.state.collectAsStateWithLifecycle()
    val music by MusicPlayback.player.state.collectAsStateWithLifecycle()
    val now = remember(clock) { System.currentTimeMillis() }
    val id = ProfileRepository.activeProfileId
    LaunchedEffect(Room.desk.waits) { if (Room.desk.waits) Room.watch() else Room.rest() }
    val seeds = remember(byte, pool.titles, kept.consent.byte, id) { RoomSources.byte(byte, id, pool.titles, kept.consent.byte) }
    RoomScreen(
        Room.desk, Room.store, Room.notes,
        RoomHere(
            clock, now, ZoneId.systemDefault(), settings, pool.titles, pool.loading, taste, reshuffleLeft, id, profile.activeProfile?.name?.trim()?.takeIf { it.isNotEmpty() },
            seeds, music.isActive && music.playWhenReady && !music.isLoading, rememberMusicReducedMotion(),
        ),
        RoomDo(
            play = { t, premiere ->
                // A Premiere that came to nothing never clings to a plain Play.
                Premiere.forget()
                if (premiere) Premiere.ask(t.id, t.name)
                Room.watch()
                onPlay(t)
            },
            launch = { t -> Room.watch(); onPlay(t) },
            details = onDetails, picker = onPicker, reshuffled = onReshuffled,
            premiere = { Premiere.offered(it.type, it.started) },
            premise = { MetaDetailsRepository.peekAny(it.type, it.id)?.description.orEmpty() },
            programmes = RoomSources::programmes,
            // The way Byte's guide tunes in: only a favourite of that name which has the programme on now.
            tune = { s -> ByteNuvio.tune(BytePage(ByteSection.tonight, s.name, "live", "", "", channel = s.channel)).also { if (it) TonightController.close() } },
        ),
    )
}
