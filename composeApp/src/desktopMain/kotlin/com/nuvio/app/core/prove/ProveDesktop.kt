// FORK (Spyder): Prove It, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.core.prove

import com.nuvio.app.core.build.PackagedBuildInfo
import com.nuvio.app.features.music.MusicPlayback
import com.nuvio.app.features.music.library.MusicLibraryRepository
import com.nuvio.app.features.remote.RemotePad
import java.awt.Window
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** fork:prove-it - follows the app from outside and writes the `(Prove)` lines nobody else can. Started in Main.kt. */
object ProveDesktop {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun start(window: Window) {
        val build = PackagedBuildInfo.current
        Prove.saw("build", "${build?.gitCommit ?: "unknown"} ${build?.buildTime.orEmpty()}")
        followSplash(window)
        followPages()
        followSongs()
        followLibrary()
    }

    /** The size of the window from its first moment to the end of the splash. */
    private fun followSplash(window: Window) {
        fun say(when_: String) {
            val screen = window.graphicsConfiguration?.bounds
            Prove.saw("splash.window", "$when_ ${window.width}x${window.height} of ${screen?.width}x${screen?.height} showing=${window.isShowing}")
        }
        say("start")
        val listener = object : ComponentAdapter() {
            override fun componentResized(event: ComponentEvent) = say("resized")
            override fun componentShown(event: ComponentEvent) = say("shown")
        }
        window.addComponentListener(listener)
        scope.launch {
            delay(SPLASH_MS)
            window.removeComponentListener(listener)
        }
    }

    @OptIn(FlowPreview::class)
    private fun followPages() {
        scope.launch {
            // A title's own name is left out: the log says where Nuvio was, not what was looked at.
            RemotePad.current.filterNotNull().map { if (it.place == "title") "title" else "${it.place} ${it.heading}" }
                .debounce(PAGE_MS).distinctUntilChanged().collect { Prove.saw("page", it) }
        }
    }

    private fun followSongs() {
        val proof = SongProof()
        scope.launch {
            combine(MusicPlayback.player.state, MusicPlayback.clip) { state, clip -> state to clip }.collect { (s, clip) ->
                val now = System.currentTimeMillis()
                // Discover's clips are parts of songs on purpose.
                val song = s.track?.takeIf { clip == null }
                val from = s.source?.videoUrl.orEmpty().let { if (it.isEmpty()) "" else if ("googlevideo.com" in it) "youtube" else "add-on" }
                proof.step(now, song?.videoId, s.loadId, from, s.isLoading, s.positionMs, s.durationMs)?.let { line ->
                    val (what, detail) = line.split(' ', limit = 2)
                    Prove.saw(what, detail)
                }
            }
        }
        scope.launch {
            Prove.held.filterNotNull().collect { held ->
                while (Prove.held.value === held) {
                    val s = MusicPlayback.player.state.value
                    // Paused, or something else was started: that is the user's doing, and says nothing.
                    if (s.isActive && !s.playWhenReady || s.track != null && s.track?.videoId != held.track) break
                    val waited = System.currentTimeMillis() - held.atMs
                    val right = ProveRules.wentOn(held.track, held.positionMs, s.track?.videoId, s.positionMs, s.isPlaying && s.positionMs != s.startPositionMs, waited)
                    if (right != null) {
                        Prove.that(right, "discover.back", "held at ${held.positionMs / 1000}s, now at ${s.positionMs / 1000}s after ${waited / 1000}s")
                        break
                    }
                    delay(LOOK_MS)
                }
            }
        }
    }

    private fun followLibrary() {
        scope.launch {
            var was = MusicLibraryRepository.state.first().artists.associate { it.id to it.name }
            MusicLibraryRepository.state.map { it.artists }.distinctUntilChanged().collect { artists ->
                val now = artists.associate { it.id to it.name }
                ProveRules.added(was, now).forEach { Prove.saw("library.added", it) }
                was = now
            }
        }
    }

    private const val SPLASH_MS = 15_000L
    private const val PAGE_MS = 600L
    private const val LOOK_MS = 500L
}
