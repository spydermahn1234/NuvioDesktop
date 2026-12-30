// FORK (Spyder): fork:the-show, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.show

import com.nuvio.app.core.prove.Prove
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.auditorium.AuditoriumSettingsRepository
import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.discover.DiscoverAiSettingsRepository
import com.nuvio.app.features.home.fanart.FanartAccent
import com.nuvio.app.features.home.fanart.FanartSettingsRepository
import com.nuvio.app.features.home.fanart.FanartView
import com.nuvio.app.features.home.shelves.ShelfExtrasRepository
import com.nuvio.app.features.iptv.IptvRepository
import com.nuvio.app.features.iptv.matchday.morning.Morning
import com.nuvio.app.features.lights.LightsSettingsRepository
import com.nuvio.app.features.lights.goallights.GoalLightRules
import com.nuvio.app.features.lights.goallights.GoalLightSettingsRepository
import com.nuvio.app.features.livescores.LiveScoreSettingsRepository
import com.nuvio.app.features.mdblist.MdbListSettingsRepository
import com.nuvio.app.features.music.MusicArtistRef
import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicClip
import com.nuvio.app.features.music.MusicPlayMode
import com.nuvio.app.features.music.MusicPlayback
import com.nuvio.app.features.music.MusicPlayer
import com.nuvio.app.features.music.MusicRepeat
import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.music.beatlights.BeatLightsSettingsRepository
import com.nuvio.app.features.music.library.MusicLibraryRepository
import com.nuvio.app.features.music.library.MusicPlayLog
import com.nuvio.app.features.music.record.RecordSettingsRepository
import com.nuvio.app.features.music.visualiser.audioMapKey
import com.nuvio.app.features.music.year.YearSettingsRepository
import com.nuvio.app.features.music.youTubeSingleAlbum
import com.nuvio.app.features.navbar.NavBarEntry
import com.nuvio.app.features.navbar.NavBarLayoutRepository
import com.nuvio.app.features.navbar.NavBarNavigation
import com.nuvio.app.features.preroll.PREROLL_TRAILERS_WHEN_SWITCHED_ON
import com.nuvio.app.features.preroll.PrerollSettings
import com.nuvio.app.features.preroll.eraident.EraIdentSettingsRepository
import com.nuvio.app.features.preroll.intermission.IntermissionSettingsRepository
import com.nuvio.app.features.remote.ensurePhoneRemoteLoaded
import com.nuvio.app.features.remote.phoneRemoteState
import com.nuvio.app.features.remote.setPhoneRemoteEnabled
import com.nuvio.app.features.seenpeople.SeenPeopleSettingsRepository
import com.nuvio.app.features.settings.ThemeSettingsRepository
import com.nuvio.app.features.setup.FIRST_RUN_WIZARD_VERSION
import com.nuvio.app.features.setup.FirstRunWizardStorage
import com.nuvio.app.features.simkl.SimklAuthRepository
import com.nuvio.app.features.sleepcheck.SleepCheckSettingsRepository
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import com.nuvio.app.features.tonight.room.Room
import com.nuvio.app.features.trakt.TraktAuthRepository
import com.nuvio.app.features.watchalong.WatchAlongSettingsRepository
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.features.youtube.YouTubeFeedRepository
import com.nuvio.app.features.youtubemusic.YouTubeMusicAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** fork:the-show - the one of this Nuvio. See CLAUDE.md, "The show". */
internal object Show {
    val clock: () -> Long = { System.nanoTime() / 1_000_000L }
    private val _goes = MutableSharedFlow<String>(extraBufferCapacity = 2)
    /** A page of Settings that a word leads to; App.kt goes there. The show stays open over Home, and goes on from there. */
    val goes: SharedFlow<String> = _goes.asSharedFlow()
    val hands: ShowHands = AppHands { _goes.tryEmit(it) }
    val desk = ShowDesk(hands, AppDisk, clock).apply { say = ShowSound::say; onTrailer = { if (it) ShowTrailerSound.start() else ShowTrailerSound.stop() } }

    private val _news = MutableStateFlow(ShowNews())
    /** What the Home line offers. */
    val news: StateFlow<ShowNews> = _news.asStateFlow()

    fun refresh() { _news.value = runCatching { desk.news() }.getOrDefault(ShowNews()) }
    fun openNews(all: Boolean = false) { if (desk.openNews(all)) Prove.saw("show.news", "opened") }
    fun openSetup(asked: Boolean = false) { if (desk.openSetup(asked)) Prove.saw("show.setup", "opened") }
}

private object AppDisk : ShowDisk {
    override fun get(key: String): String? = FirstRunWizardStorage.text(key)
    override fun put(key: String, value: String) = FirstRunWizardStorage.setText(key, value)
    override fun setUp() = FirstRunWizardStorage.setCompletedVersion(FIRST_RUN_WIZARD_VERSION)
}

/** The app's own switches, each through the repository that Settings uses as well. */
private class AppHands(private val settings: (String) -> Unit) : ShowHands {
    // A page of lines is drawn for every frame; its facts are looked up a few times a second only, and at once after a change.
    private var kept: Triple<ShowStep, Long, List<ShowRow>>? = null
    private var placed: Pair<Long, List<ShowPlace>>? = null
    private fun fresh(at: Long) = Show.clock() - at < 250L
    private fun changed() { kept = null; placed = null }

    private fun load() {
        IptvRepository.ensureLoaded()
        WatchedRepository.ensureLoaded()
        WatchProgressRepository.ensureLoaded()
        TraktAuthRepository.ensureLoaded()
        SimklAuthRepository.ensureLoaded()
        YouTubeMusicAuth.ensureLoaded()
        DiscoverAiSettingsRepository.ensureLoaded()
        DebridSettingsRepository.ensureLoaded()
        LiveScoreSettingsRepository.ensureLoaded()
        FanartSettingsRepository.ensureLoaded()
        ShelfExtrasRepository.ensureLoaded()
        ensurePhoneRemoteLoaded()
        Room.store.load()
    }

    override fun facts(): ShowFacts {
        load()
        val mdb = MdbListSettingsRepository.snapshot()
        return ShowFacts(
            fresh = FirstRunWizardStorage.isEligible() && FirstRunWizardStorage.completedVersion() < FIRST_RUN_WIZARD_VERSION,
            addons = AddonRepository.uiState.value.addons.count { it.isActive },
            watched = maxOf(WatchedRepository.uiState.value.items.size, WatchProgressRepository.uiState.value.entries.size),
            playlists = IptvRepository.settings.value.playlists.size,
            tmdb = TmdbSettingsRepository.snapshot().apiKey.isNotBlank(),
            ratings = mdb.apiKey.isNotBlank(),
            history = TraktAuthRepository.isAuthenticated.value || SimklAuthRepository.isAuthenticated.value,
            youTube = YouTubeMusicAuth.state.value.signedIn,
            ai = DiscoverAiSettingsRepository.uiState.value.hasAccount,
            debrid = DebridSettingsRepository.uiState.value.hasAnyApiKey,
            lights = GoalLightRules.bulbs(BeatLightsSettingsRepository.state.value, LightsSettingsRepository.uiState.value).size,
            phone = phoneRemoteState().value.enabled,
        )
    }

    override fun on(item: ShowItem): Boolean = when (item) {
        ShowItem.Matchday -> IptvRepository.settings.value.matchday
        ShowItem.Room -> Room.store.state.value.switch.on
        ShowItem.Guide -> IptvRepository.settings.value.smartGuide
        ShowItem.Sleep -> SleepCheckSettingsRepository.state.value.episodes > 0
        ShowItem.Goal -> GoalLightSettingsRepository.state.value.enabled
        ShowItem.Morning -> IptvRepository.settings.value.morningAfter
        ShowItem.Stage, ShowItem.Curator, ShowItem.Underground -> true
    }

    override fun set(item: ShowItem, on: Boolean) {
        when (item) {
            ShowItem.Matchday -> IptvRepository.setMatchday(on)
            ShowItem.Room -> { if (!on) Room.off(); Room.store.switch { it.copy(on = on, last = false, quiet = "") } }
            ShowItem.Guide -> IptvRepository.setSmartGuide(on)
            ShowItem.Sleep -> SleepCheckSettingsRepository.setEpisodes(if (on) SLEEP_AFTER else 0)
            // They flash at what Live scores says, so those go on with them. They stay on afterwards: other things use them too.
            ShowItem.Goal -> { if (on) LiveScoreSettingsRepository.setEnabled(true); GoalLightSettingsRepository.setEnabled(on) }
            ShowItem.Morning -> IptvRepository.setMorningAfter(on)
            ShowItem.Stage, ShowItem.Curator, ShowItem.Underground -> Unit
        }
        changed()
        Prove.saw("show.switch", "${item.name} ${if (on) "on" else "off"}")
    }

    override fun tryIt(item: ShowItem): ShowGo? = when (item) {
        ShowItem.Matchday, ShowItem.Guide -> ShowGo.Place(NavBarEntry.LiveTv).takeIf { on(item) }
        ShowItem.Room -> ShowGo.Place(NavBarEntry.Tonight).takeIf { on(item) }
        ShowItem.Sleep -> ShowGo.Settings("Playback").takeIf { on(item) }
        ShowItem.Goal -> ShowGo.Settings("Lights").takeIf { on(item) }
        ShowItem.Morning -> ShowGo.Morning.takeIf { on(item) }
        ShowItem.Stage -> ShowGo.Place(NavBarEntry.Music)
        ShowItem.Curator, ShowItem.Underground -> ShowGo.Place(NavBarEntry.Discover)
    }

    override fun go(to: ShowGo) {
        when (to) {
            is ShowGo.Settings -> settings(to.page)
            is ShowGo.Place -> NavBarNavigation.request(to.entry)
            ShowGo.Morning -> Morning.openFront()
        }
        changed()
    }

    override fun places(): List<ShowPlace> = placed?.takeIf { fresh(it.first) }?.second ?: listOf(
        ShowPlace("Live TV", IptvRepository.settings.value.tabShown) { IptvRepository.setTabEnabled(!IptvRepository.settings.value.tabShown); changed() },
        ShowPlace("What to watch", NavBarLayoutRepository.tonightInNav.value) { NavBarLayoutRepository.setTonightInNav(!NavBarLayoutRepository.tonightInNav.value); changed() },
        ShowPlace("Music", MusicLibraryRepository.state.value.settings.tabEnabled) { MusicLibraryRepository.state.value.settings.let { MusicLibraryRepository.updateSettings(it.copy(tabEnabled = !it.tabEnabled)) }; changed() },
        ShowPlace("YouTube", YouTubeFeedRepository.tabEnabled.value == true) { YouTubeFeedRepository.setTabEnabled(YouTubeFeedRepository.tabEnabled.value != true); changed() },
        ShowPlace("Discover", ThemeSettingsRepository.desktopDiscoverTabVisible.value) { ThemeSettingsRepository.setDesktopDiscoverTabVisible(!ThemeSettingsRepository.desktopDiscoverTabVisible.value); changed() },
    ).also { placed = Show.clock() to it }

    override fun view(): Int = FanartSettingsRepository.state.value.view.ordinal
    override fun setView(index: Int) = FanartSettingsRepository.setView(FanartView.entries[index])
    override fun accent(): Int = FanartAccent.entries.indexOfFirst { it.code.equals(FanartSettingsRepository.state.value.accent, ignoreCase = true) }.coerceAtLeast(0)
    override fun setAccent(index: Int) = FanartSettingsRepository.setAccent(FanartAccent.entries[index].code)

    override fun rows(step: ShowStep): List<ShowRow> = kept?.takeIf { it.first == step && fresh(it.second) }?.third ?: build(step).also { kept = Triple(step, Show.clock(), it) }

    private fun link(label: String, good: Boolean, value: String, help: String, page: String) = ShowRow(label, label, value, help, good, go = ShowGo.Settings(page))
    private fun switch(label: String, on: Boolean, help: String, set: (Boolean) -> Unit) = ShowRow(label, label, if (on) "On" else "Off", help, on, toggle = { set(!on); changed(); Prove.saw("show.switch", "$label ${if (on) "off" else "on"}") })
    private fun many(n: Int, one: String) = if (n == 1) "1 $one" else "$n ${one}s"

    private fun build(step: ShowStep): List<ShowRow> = when (step) {
        ShowStep.Links -> facts().let { f ->
            val trakt = TraktAuthRepository.isAuthenticated.value
            listOf(
                link("Add-ons", f.addons > 0, if (f.addons > 0) many(f.addons, "add-on") else "None yet", "They bring the films and series, and what plays them. Without one, Nuvio has nothing to play. OK opens the page where you add one.", "Addons"),
                link("Live TV", f.playlists > 0, if (f.playlists > 0) many(f.playlists, "playlist") else "No playlist", "Your provider's address, or a playlist file. Matchday and the guide need it too.", "Iptv"),
                link("TMDB key", f.tmdb, if (f.tmdb) "There" else "None", "Free, from themoviedb.org. It brings the pictures, the logos, the cast and much of Discover.", "Keys"),
                link("Ratings key", f.ratings, if (f.ratings) "There" else "None", "Free, from mdblist.com. It brings every score to a title's page.", "Keys"),
                link("Debrid", f.debrid, if (f.debrid) "Connected" else "Not connected", "Only if you have such an account: it plays cached files at full speed.", "Debrid"),
                link("Watch history", f.history, if (trakt) "Trakt" else if (f.history) "Simkl" else "On this PC only", "With Trakt, what you watched is known on every device. Simkl has a page of its own in Settings.", "TraktAuthentication"),
                link("YouTube account", f.youTube, if (f.youTube) "Signed in" else "Signed out", "For your subscriptions, and for your library in Music.", "YouTubeAccount"),
                link("An AI", f.ai, if (f.ai) "Connected" else "None", "The Curator, and the words that act on the Stage, need one. Your ChatGPT plan will do.", "Discover"),
            )
        }
        ShowStep.Film -> listOf(
            switch("Premiere in a cinema", AuditoriumSettingsRepository.state.value.hall, "Premiere on a title's page opens a cinema hall, with trailers, trivia and an audience.", AuditoriumSettingsRepository::setHall),
            switch("Trailers first", PrerollSettings.trailerCount.value > 0, "Trailers run before a Premiere, as in a cinema. Play itself goes straight to the film.") { PrerollSettings.setTrailerCount(if (it) PREROLL_TRAILERS_WHEN_SWITCHED_ON else 0) },
            switch("Era ident", EraIdentSettingsRepository.state.value.enabled, "A short ident in the style of the film's own years, just before it begins.", EraIdentSettingsRepository::setEnabled),
            switch("Intermission", IntermissionSettingsRepository.state.value.enabled, "Long films offer a break where nobody speaks.", IntermissionSettingsRepository::setEnabled),
            switch("Watch-along", WatchAlongSettingsRepository.state.value.enabled, "Small facts come up while the film plays, about what is on the screen just then.", WatchAlongSettingsRepository::setEnabled),
            switch("You know this face", SeenPeopleSettingsRepository.state.value.enabled, "Pause, and Nuvio says where you have seen these actors before.", SeenPeopleSettingsRepository::setEnabled),
            switch("Sleep check", SleepCheckSettingsRepository.state.value.episodes > 0, "After three episodes without a key, the series asks if you are awake. No answer, and it stops and keeps your place.") { SleepCheckSettingsRepository.setEpisodes(if (it) SLEEP_AFTER else 0) },
        )
        ShowStep.Evening -> buildList {
            val extras = ShelfExtrasRepository.state.value
            add(switch("Trailers on Home", extras.trailers, "Stay on a title for a moment, and its trailer plays behind the words. Without sound.") { v -> ShelfExtrasRepository.update { it.copy(trailers = v) } })
            add(switch("Theme tunes", extras.themeTunes, "A title's page plays the music of its series.") { v -> ShelfExtrasRepository.update { it.copy(themeTunes = v) } })
            add(switch("Live scores", LiveScoreSettingsRepository.state.value.enabled, "Goals of the matches you follow come up on the screen. You pick your teams in Settings.", LiveScoreSettingsRepository::setEnabled))
            add(switch("Albums as records", RecordSettingsRepository.state.value.enabled, "An album stops after side A, until you turn it over.", RecordSettingsRepository::setEnabled))
            add(switch("Your year", YearSettingsRepository.state.value.enabled, "In December, Nuvio tells you the story of your year. It counts on this PC only.", YearSettingsRepository::setEnabled))
            add(switch("Phone remote", phoneRemoteState().value.enabled, "Your phone on the same network can steer Nuvio. The code to pair it is in Settings, under Keyboard shortcuts.", ::setPhoneRemoteEnabled))
            add(link("Lights", LightsSettingsRepository.uiState.value.enabled, if (LightsSettingsRepository.uiState.value.enabled) "On" else "Not set up", "The room goes dark when a film starts, and comes back at the end. Govee and WiZ lights.", "Lights"))
        }
        else -> emptyList()
    }

    private companion object { const val SLEEP_AFTER = 3 }
}

/**
 * fork:the-show - what the trailer cuts to: a song the user has played before, whose beats Nuvio already knows, from the place where it gets loud. When
 * there is none, or it does not start in time, the trailer has its own beat. What played before comes back afterwards.
 */
internal object ShowTrailerSound {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val player: MusicPlayer get() = MusicPlayback.player
    private data class Before(val held: MusicPlayer.Held?, val repeat: MusicRepeat)
    private var mine: MusicAlbum? = null
    private var ownedClip: MusicClip? = null
    private val lease = ShowAudioLease(
        scope, revision = { player.requestRevision },
        capture = { Before(player.hold(), player.state.value.repeat) },
        restore = { before ->
            if (before.held != null) player.giveBack(before.held)
            else { player.stop(); player.setRepeat(before.repeat) }
        },
        awaitRestore = { player.awaitRequest(it) },
        clearMix = ::clearMix,
    )
    private var song: ShowSong? = null
    private var sounding: ShowSounding? = null
    private var startedAt = 0L
    private var ownAt = 0L
    private var songClock = ShowClock()
    private var lastBeat = 0f
    private var frozenBeat: Float? = null

    /** The beat the trailer is at. It waits on its first slash until something can be heard. */
    fun beat(): Float {
        frozenBeat?.let { return it }
        val now = Show.clock()
        if (sounding != null && !lease.ownsPlayback()) {
            sounding?.positionMs()?.let { ownAt = now - it.toLong() }
            sounding?.stop()
            sounding = null
        }
        val s = song
        if (s != null) {
            val st = player.state.value
            if (lease.ownsPlayback() && st.album === mine) {
                return maxOf(s.beat(songClock.now(st.positionMs, st.playWhenReady && !st.isLoading, now)), 0f).also { lastBeat = it }
            }
            // A new playback request took the surface. Finish the pictures by the clock.
            song = null
            ownAt = now - (lastBeat * ShowTune.BEAT_MS).toLong()
        }
        if (ownAt > 0L) return ((sounding?.positionMs() ?: (now - ownAt).toDouble()) / ShowTune.BEAT_MS).toFloat()
        return ((now - startedAt) / ShowTune.BEAT_MS.toFloat()).coerceIn(0f, 1.55f)
    }

    fun start() {
        sounding?.stop()
        sounding = null
        song = null
        ownAt = 0L
        lastBeat = 0f
        frozenBeat = null
        songClock = ShowClock()
        startedAt = Show.clock()
        // A reopen during the fade may still own the previous clip.
        if (ownedClip != null && MusicPlayback.clip.value === ownedClip) MusicPlayback.duck.value = 1f
        val cuts = ShowCuts(Show.desk.pages.count { it is ShowPage.Scene }.coerceAtLeast(1))
        lease.start playing@{ turn ->
            val found = withContext(Dispatchers.Default) { runCatching { find(cuts) }.getOrNull() }
            if (found != null && play(found.first, found.second, turn)) return@playing
            // Cancel a still-resolving temporary request before the generated score starts.
            // If another player request won meanwhile, the trailer continues silently.
            if (!turn.change { player.stop(); mine = null }) {
                ownAt = Show.clock()
                return@playing
            }
            clearMix()
            val score = withContext(Dispatchers.Default) { ShowTune.score(cuts) }
            if (turn.owns()) sounding = ShowSound.play?.invoke(score, 0.7f)
            ownAt = Show.clock()
        }
    }

    private fun find(cuts: ShowCuts): Pair<MusicAlbum, ShowSong>? {
        if (!MusicLibraryRepository.state.value.settings.tabEnabled) return null
        val beats = ShowSound.beats ?: return null
        val played = MusicPlayLog.entries.value.groupBy { it.videoId }.values.sortedByDescending { it.size }.take(LOOK_AT)
        for (plays in played) {
            val e = plays.last()
            val b = audioMapKey(e.videoId)?.let(beats) ?: continue
            val s = ShowSong.of(b.beatsMs, b.first, b.level, cuts) ?: continue
            val track = MusicTrack(e.videoId, e.title, listOfNotNull(e.artist?.let { MusicArtistRef(it, e.artistId) }), ((e.durationMs ?: 0L) / 1_000).toInt(), 1, true, coverUrl = e.coverUrl)
            return youTubeSingleAlbum(track) to s
        }
        return null
    }

    private suspend fun play(album: MusicAlbum, s: ShowSong, turn: ShowAudioLease<Before>.Turn): Boolean {
        if (!turn.change {
            mine = album
            val clip = MusicClip(album, album.tracks.first().videoId)
            ownedClip = clip
            MusicPlayback.duck.value = 1f
            MusicPlayback.clip.value = clip
            player.setRepeat(MusicRepeat.Off)
            player.play(album, mode = MusicPlayMode.Audio, startPositionMs = s.startMs)
        }) return false
        val heard = withTimeoutOrNull(OPEN_MS) { player.state.first { it.album === album && !it.isLoading && it.positionMs > s.startMs } } != null
        if (heard && turn.owns()) { song = s; Prove.saw("show.trailer", "own song"); return true }
        return false
    }

    /** Clear only the clip that belongs to Show, never another preview's clip. */
    private fun clearMix() {
        if (ownedClip != null) {
            if (MusicPlayback.clip.value === ownedClip) MusicPlayback.clip.value = null
            if (MusicPlayback.clip.value == null) MusicPlayback.duck.value = 1f
        }
        ownedClip = null
        mine = null
    }

    fun stop() {
        if (frozenBeat == null) frozenBeat = beat()
        sounding?.stop()
        sounding = null
        ownAt = 0L
        song = null
        lease.stop { owns ->
            if (mine != null && player.state.value.album === mine) {
                for (i in 1..FADE) {
                    if (!owns() || ownedClip == null || MusicPlayback.clip.value !== ownedClip) break
                    MusicPlayback.duck.value = 1f - i / FADE.toFloat()
                    delay(25)
                }
            }
        }
    }

    private const val LOOK_AT = 40
    private const val OPEN_MS = 4_500L
    private const val FADE = 28
}
