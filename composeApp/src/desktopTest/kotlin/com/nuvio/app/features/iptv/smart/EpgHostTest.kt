// FORK (Spyder): fork:smart-guide, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.smart

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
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
import com.nuvio.app.features.iptv.FanartPickMemory
import com.nuvio.app.features.iptv.FanartPickScreen
import com.nuvio.app.features.iptv.FanartTvMemory
import com.nuvio.app.features.iptv.FanartTvScreen
import com.nuvio.app.features.iptv.IptvChannelMerge
import com.nuvio.app.features.iptv.IptvEpgRepository
import com.nuvio.app.features.iptv.IptvPlaybackRequests
import com.nuvio.app.features.iptv.IptvPlaylist
import com.nuvio.app.features.iptv.IptvPlaylistType
import com.nuvio.app.features.iptv.IptvRepository
import com.nuvio.app.features.iptv.IptvRunningOrder
import com.nuvio.app.features.iptv.IptvSettings
import com.nuvio.app.features.iptv.PickWay
import com.nuvio.app.features.iptv.iptvGuideEntries
import com.nuvio.app.features.livescores.LiveFeed
import com.nuvio.app.features.livescores.LiveMatch
import com.nuvio.app.features.livescores.LiveSport
import com.nuvio.app.features.livescores.LiveTeam
import com.nuvio.app.features.livescores.MatchPhase
import com.nuvio.app.features.player.PlayerLaunch
import com.nuvio.app.features.remote.RemoteLiveTv
import com.nuvio.app.features.remote.RemoteLiveTvDo
import com.nuvio.app.features.tonight.TonightSettingsRepository
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** fork:smart-guide - on a real list, guide and settings: the switch, reminders, the way to the guide and back, and that no stream is asked for by looking. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class EpgHostTest {
    // ImageComposeScene's headless default dispatcher can recompose on a worker while
    // the test is rendering or disposing the same layout. Keep all scene work on this
    // test's render thread, just as EpgScreenTest does.
    private class Turns : CoroutineDispatcher() {
        private val waiting = ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { waiting += block }
        fun drain() { while (true) (waiting.poll() ?: return).run() }
    }

    private val minute = 60_000L
    private fun stamp(ms: Long) = DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z").format(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC))

    @Test
    fun `after bedtime there are no evening picks but a later bedtime permits them`() {
        val now = Instant.parse("2026-12-30T23:33:00Z").toEpochMilli()
        val orbit = Airing("The Last Orbit", "one", "Channel one", now + 20 * minute, now + 70 * minute, favourite = true)
        val expired = IptvRunningOrder.bedtimeMs(now, 23 * 60 + 30, ZoneOffset.UTC)
        assertTrue(EpgRules.forYou(listOf(orbit), EpgAsk(now, expired, EpgPrefs())).first.isEmpty())
        val later = IptvRunningOrder.bedtimeMs(now, (23 * 60 + 33 + 180) % (24 * 60), ZoneOffset.UTC)
        assertEquals(now + 180 * minute, later)
        assertEquals(listOf(orbit), EpgRules.forYou(listOf(orbit), EpgAsk(now, later, EpgPrefs())).first)
    }

    @Test
    fun `its switch, its pages, the guide and back again`() {
        val now = System.currentTimeMillis()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val base = "http://127.0.0.1:${server.address.port}"
        val streams = AtomicInteger()
        fun programme(channel: String, title: String, from: Long, to: Long, kind: String = "Series") =
            """<programme start="${stamp(now + from * minute)}" stop="${stamp(now + to * minute)}" channel="$channel"><title>$title</title><category>$kind</category></programme>"""
        val names = listOf("one" to "Entertainment", "two" to "Entertainment", "wild" to "Documentaries", "adult" to "XXX Adult", "arena" to "Sports")
        val list = "#EXTM3U x-tvg-url=\"$base/guide.xml\"\n" + names.joinToString("\n") { (id, group) -> "#EXTINF:-1 tvg-id=\"$id\" group-title=\"UK | $group\",Channel $id\n$base/$id.ts" }
        val day = 24 * 60L
        val guide = "<tv>" + names.joinToString("") { (id, _) -> "<channel id=\"$id\"><display-name>Channel $id</display-name></channel>" } +
            programme("one", "The Last Orbit", 20, 70) + programme("one", "Bristol in Bass", 75, 125) + programme("one", "Winter Sky", 4 * day, 4 * day + 60) +
            programme("two", "Quick Quiz", 25, 55) + programme("two", "Far Away", 4 * day, 4 * day + 60) +
            programme("wild", "Night Divers", 30, 75) + programme("adult", "Late", 20, 80) +
            programme("arena", "Live: Man Utd v Leeds", 60, 180, "Football") + programme("arena", "Man Utd Women v Leeds Women", 200, 300, "Football") + "</tv>"
        server.createContext("/") { call ->
            val body = when (call.requestURI.path) { "/list.m3u" -> list; "/guide.xml" -> guide; else -> { streams.incrementAndGet(); "" } }
            body.toByteArray().let { call.sendResponseHeaders(200, maxOf(it.size.toLong(), 1L)); call.responseBody.use { out -> out.write(if (it.isEmpty()) ByteArray(1) else it) } }
        }
        server.start()
        IptvRepository.onProfileChanged()
        IptvRepository.settings.value.playlists.forEach { IptvRepository.removePlaylist(it.id) }
        SmartGuide.onProfileChanged()
        val playlist = IptvRepository.addPlaylist(IptvPlaylist(id = "", type = IptvPlaylistType.M3u, name = "Test TV", url = "$base/list.m3u"))
        IptvRepository.setOnDemand(false)
        assertFalse(IptvSettings().smartGuide)
        IptvRepository.setSmartGuide(false)
        val scope = CoroutineScope(Dispatchers.Default)
        val owner = object : LifecycleOwner { override val lifecycle = LifecycleRegistry.createUnsafe(this) }
        owner.lifecycle.currentState = Lifecycle.State.RESUMED
        TonightSettingsRepository.ensureLoaded()
        val previousBed = TonightSettingsRepository.state.value.bedMinuteOfDay
        val local = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
        try {
            // The guide correctly has no "For you" picks after bedtime. These fictional programmes
            // begin in 20–75 minutes, so supply a three-hour test window and restore the setting.
            TonightSettingsRepository.setBedtime((local.hour * 60 + local.minute + 180) % (24 * 60))
            var content = runBlocking {
                IptvRepository.refresh(playlist.id, force = true)
                assertNotNull(IptvRepository.contentState(playlist.id).value.content)
            }
            val merged = IptvChannelMerge.merge(content.channels)
            val one = merged.first { it.primary.name == "Channel one" }
            val two = merged.first { it.primary.name == "Channel two" }
            IptvRepository.toggleFavourite(playlist.id, one)
            // Off: the guide is a day and a half, as it always was. On: a week for the favourites and for nobody else.
            runBlocking { IptvEpgRepository.refresh(content, force = true) }
            assertFalse(iptvGuideEntries(playlist, one).any { it.title == "Winter Sky" })
            IptvRepository.setSmartGuide(true)
            runBlocking { IptvEpgRepository.refresh(content, force = true) }
            assertTrue(iptvGuideEntries(playlist, one).any { it.title == "Winter Sky" })
            assertFalse(iptvGuideEntries(playlist, two).any { it.title == "Far Away" })
            IptvRepository.setSmartGuide(false)

            // What the rules are given: no adult channel, the exact team, and not its women's side.
            fun team(id: String, name: String, short: String) = LiveTeam(LiveSport.Football, id, name, short)
            val match = LiveMatch(LiveFeed.Espn, "m", LiveSport.Football, null, null, team("360", "Manchester United", "Man Utd"), team("357", "Leeds United", "Leeds"), null, null, MatchPhase.Before, "", null, now + 60 * minute)
            val index = EpgSources.index(playlist, content.categoryNames, merged, emptyList(), IptvRepository.settings.value, null, listOf(match), setOf("space"), { iptvGuideEntries(playlist, it) }, now)
            assertTrue(index.guided && index.ahead.none { it.title == "Late" })
            assertEquals(listOf("Man Utd v Leeds"), index.ahead.filter { it.followed }.map { it.title })
            assertEquals(EpgKind.Documentary, index.ahead.first { it.title == "Night Divers" }.kind)
            assertEquals(setOf("space"), index.ahead.first { it.title == "The Last Orbit" }.topics)

            var played: PlayerLaunch? = null
            scope.launch { played = IptvPlaybackRequests.requests.first() }
            FanartPickMemory.way = PickWay.One
            FanartPickMemory.inside = false
            var picking by mutableStateOf(true)
            val turns = Turns()
            val scene = ImageComposeScene(1920, 1080, Density(1f), coroutineContext = turns) {
                CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                    val settings = produceState(IptvRepository.settings.value) { IptvRepository.settings.collect { value = it } }.value
                    if (picking) FanartPickScreen(playlist, content, merged, emptyList(), settings, emptyMap(), null, 1, onBackOut = { picking = false })
                    else FanartTvScreen(playlist, content, merged, emptyList(), settings, emptyMap(), null, 1, onPick = { picking = true }, onTriage = {}, onPlaylist = {})
                }
            }
            var clock = 0L
            fun frames(n: Int) = repeat(n) {
                turns.drain()
                clock += 16_000_000L
                scene.render(clock).close()
                Thread.sleep(8)
            }
            fun until(what: String, done: () -> Boolean) {
                repeat(1_500) { if (done()) return; frames(1) }
                error("never: $what; the page says ${RemoteLiveTv.current.value}, ${SmartGuide.desk.stack}")
            }
            fun key(k: Key) {
                scene.sendKeyEvent(KeyEvent(k, KeyEventType.KeyDown)); frames(2)
                scene.sendKeyEvent(KeyEvent(k, KeyEventType.KeyUp)); frames(4)
            }
            try {
                until("the ways") { RemoteLiveTv.current.value != null }
                assertFalse(RemoteLiveTv.current.value!!.stages.any { it.first == "pGuide" })
                IptvRepository.setSmartGuide(true)
                until("its word") { RemoteLiveTv.current.value?.stages?.any { it.first == "pGuide" } == true }
                RemoteLiveTv.act(RemoteLiveTvDo.Stage("pGuide"))
                until("the picks") { RemoteLiveTv.current.value?.let { p -> p.stage == "guide" && p.items.isNotEmpty() } == true }
                assertTrue(RemoteLiveTv.current.value!!.items.any { it.title == "The Last Orbit" })
                // A reminder, once.
                val orbit = RemoteLiveTv.current.value!!.items.indexOfFirst { it.title == "The Last Orbit" }
                RemoteLiveTv.act(RemoteLiveTvDo.Item("guide", orbit))
                until("its page") { SmartGuide.desk.place == EpgPlace.Details }
                frames(30)
                key(Key.Enter)
                until("the reminder") { IptvRepository.settings.value.reminders.size == 1 }
                assertFalse(IptvRepository.settings.value.reminders.single().autoSwitch)
                // To the guide on that programme, and Back to this page.
                repeat(12) { if (SmartGuide.desk.focus[EpgPlace.Details]?.word != "guide") key(Key.DirectionRight) }
                key(Key.Enter)
                until("the guide") { !picking }
                assertEquals(one.primary.key, FanartTvMemory.channelByGroup[FanartTvMemory.group])
                until("the jump is used up") { FanartTvMemory.jump == null }
                frames(60)
                key(Key.Escape)
                until("back on the page") { picking && SmartGuide.desk.place == EpgPlace.Details && RemoteLiveTv.current.value?.stage == "guide" }
                // Switched off: the ways as they were, and the reminder is still there.
                IptvRepository.setSmartGuide(false)
                until("the ways again") { RemoteLiveTv.current.value?.stage == "pOne" }
                assertFalse(RemoteLiveTv.current.value!!.stages.any { it.first == "pGuide" })
                assertEquals(1, IptvRepository.settings.value.reminders.size)
                assertNull(played)
                assertEquals(0, streams.get())
                // Another profile starts with nothing of this one.
                SmartGuide.onProfileChanged()
                assertEquals(listOf(EpgPlace.ForYou) to null, SmartGuide.desk.stack to SmartGuide.desk.about)
            } finally {
                scene.close()
            }
        } finally {
            scope.cancel()
            TonightSettingsRepository.setBedtime(previousBed)
            IptvRepository.removePlaylist(playlist.id)
            server.stop(0)
        }
    }

    @Test
    fun `a line-up is kept with its reminders and goes with its playlist`() {
        IptvRepository.onProfileChanged()
        val playlist = IptvRepository.addPlaylist(IptvPlaylist(id = "", type = IptvPlaylistType.M3u, name = "P", url = "http://127.0.0.1:9/x.m3u"))
        val id = playlist.id
        val s = EpgPlanner.save(listOf(Evening.orbit, Evening.film, Evening.bass), null, Evening.ahead, emptyList(), id, Evening.until, 10, Evening.now)
        repeat(2) { IptvRepository.setGuidePlan(id, s.plan, s.add, s.remove) }
        IptvRepository.setGuidePrefs(id, Evening.prefs)
        // Read again from the disk.
        IptvRepository.onProfileChanged()
        IptvRepository.ensureLoaded()
        val kept = IptvRepository.settings.value
        assertEquals(3, kept.reminders.count { it.playlistId == id })
        assertEquals(s.plan to Evening.prefs, kept.guidePlans[id] to kept.guidePrefs[id])
        IptvRepository.removePlaylist(id)
        assertTrue(IptvRepository.settings.value.let { it.guidePlans.isEmpty() && it.guidePrefs.isEmpty() && it.reminders.isEmpty() })
    }
}
