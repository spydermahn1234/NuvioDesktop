package com.nuvio.app.features.iptv

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nuvio.app.features.player.PlayerLaunch
import com.nuvio.app.features.remote.RemoteLiveTv
import com.nuvio.app.features.remote.RemoteLiveTvDo
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat

/**
 * fork:fanart-look - Live TV's Pick for me on a real list and guide, driven with keys and read through the phone's mirror
 * (the page draws its words, it has no text nodes to look for). Its pictures: fanart_pick_*.png.
 */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class FanartPickScreenTest {
    private val minute = 60_000L

    private fun at(ms: Long) = DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z").format(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC))

    @Test
    fun `each way says its answer, a film plays and the time to fill can be changed`() {
        val now = System.currentTimeMillis()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val base = "http://127.0.0.1:${server.address.port}"
        fun programme(channel: String, title: String, from: Int, to: Int, kind: String = "Series") =
            """<programme start="${at(now + from * minute)}" stop="${at(now + to * minute)}" channel="$channel"><title>$title</title><category>$kind</category></programme>"""
        val list = "#EXTM3U x-tvg-url=\"$base/guide.xml\"\n" + listOf("one" to "Entertainment", "film4" to "Movies", "greats" to "Movies", "tnt" to "Sports")
            .joinToString("\n") { (id, group) -> "#EXTINF:-1 tvg-id=\"$id\" group-title=\"UK | $group\",Channel $id\nhttp://h/$id.ts" }
        val guide = "<tv>" + programme("one", "EastEnders", -10, 20) + programme("one", "Quick Quiz", 20, 40) + programme("film4", "Heat", -20, 150, "Movie") +
            programme("greats", "Mad Max: Fury Road", 19, 139, "Movie") + programme("tnt", "Live: Man Utd v Real Sociedad", -30, 75, "Football") + "</tv>"
        mapOf("/list.m3u" to list, "/guide.xml" to guide).forEach { (path, body) ->
            server.createContext(path) { call -> body.toByteArray().let { call.sendResponseHeaders(200, it.size.toLong()); call.responseBody.use { out -> out.write(it) } } }
        }
        server.start()
        IptvRepository.onProfileChanged()
        IptvRepository.settings.value.playlists.forEach { IptvRepository.removePlaylist(it.id) }
        val playlist = IptvRepository.addPlaylist(IptvPlaylist(id = "", type = IptvPlaylistType.M3u, name = "Test TV", url = "$base/list.m3u"))
        IptvRepository.setOnDemand(false)
        val scope = CoroutineScope(Dispatchers.Default)
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry.createUnsafe(this)
        }
        owner.lifecycle.currentState = Lifecycle.State.RESUMED
        try {
            val content = runBlocking {
                IptvRepository.refresh(playlist.id, force = true)
                assertNotNull(IptvRepository.contentState(playlist.id).value.content).also { IptvEpgRepository.refresh(it, force = true) }
            }
            val merged = IptvChannelMerge.merge(content.channels)
            var played: PlayerLaunch? = null
            scope.launch { played = IptvPlaybackRequests.requests.first() }
            FanartPickMemory.way = PickWay.One
            FanartPickMemory.inside = false
            val scene = ImageComposeScene(1920, 1080, Density(1f)) {
                androidx.compose.runtime.CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                    val settings = androidx.compose.runtime.produceState(IptvRepository.settings.value) { IptvRepository.settings.collect { value = it } }.value
                    FanartPickScreen(playlist, content, merged, emptyList(), settings, emptyMap(), null, 1, onBackOut = {})
                }
            }
            var clock = 0L
            fun frames(n: Int) = repeat(n) { clock += 16_000_000L; scene.render(clock).close(); Thread.sleep(8) }
            fun until(what: String, done: () -> Boolean) {
                repeat(1_500) { if (done()) return; frames(1) }
                error("never: $what; the page says ${RemoteLiveTv.current.value}")
            }
            fun key(k: Key) {
                scene.sendKeyEvent(KeyEvent(k, KeyEventType.KeyDown))
                frames(2)
                scene.sendKeyEvent(KeyEvent(k, KeyEventType.KeyUp))
                frames(4)
            }
            fun shot(name: String) {
                frames(60)
                File(File("build/test-screenshots").apply { mkdirs() }, "fanart_pick_$name.png").writeBytes(scene.render(clock).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            }
            fun screen() = assertNotNull(RemoteLiveTv.current.value)
            fun open(way: PickWay) {
                RemoteLiveTv.act(RemoteLiveTvDo.Stage("p${way.name}"))
                until("${way.label} on the page") { RemoteLiveTv.current.value?.stage == "p${way.name}" }
            }
            try {
                until("the picks") { RemoteLiveTv.current.value != null }
                shot("ways")
                open(PickWay.Films)
                until("the films") { screen().items.any { it.title == "Heat" } && screen().items.any { it.title.startsWith("Mad Max") } }
                shot("films")
                open(PickWay.Sport)
                until("the match") { screen().items.any { "Man Utd" in it.title } }
                // How long: 45 minutes to 60, by keys. The page opens under its one choice.
                open(PickWay.Minutes)
                IptvRepository.setMinutes(45)
                until("45 minutes") { screen().sub.startsWith("45 minutes") }
                frames(10)
                while (FanartPickMemory.line[PickWay.Minutes]?.first != 0) key(Key.DirectionUp)
                key(Key.Enter)
                shot("options")
                key(Key.DirectionDown)
                key(Key.Enter)
                until("60 minutes") { IptvRepository.settings.value.minutes == 60 && screen().sub.startsWith("60 minutes") }
                open(PickWay.Tonight)
                shot("tonight")
                assertTrue(screen().items.isNotEmpty())
                // The one that is on plays; the one to come becomes a change of channel.
                open(PickWay.Films)
                RemoteLiveTv.act(RemoteLiveTvDo.Item("pick", screen().items.indexOfFirst { it.title.startsWith("Mad Max") }))
                until("the reminder") { IptvRepository.settings.value.reminders.any { it.title.startsWith("Mad Max") && it.autoSwitch } }
                RemoteLiveTv.act(RemoteLiveTvDo.Item("pick", screen().items.indexOfFirst { it.title == "Heat" }))
                until("Heat playing") { played != null }
                assertEquals("Heat", IptvEpgRepository.guideEntries(playlist, content.channels.first { "film4" in it.name }).first().title)
            } finally {
                scene.close()
            }
        } finally {
            scope.cancel()
            server.stop(0)
            IptvRepository.settings.value.reminders.forEach { IptvRepository.removeReminder(it.id) }
            IptvRepository.removePlaylist(playlist.id)
        }
    }
}
