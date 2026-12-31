// FORK (Spyder): fork:matchday, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.matchday

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.produceState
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
import com.nuvio.app.features.iptv.IptvChannelMerge
import com.nuvio.app.features.iptv.IptvEpgRepository
import com.nuvio.app.features.iptv.IptvPlaybackRequests
import com.nuvio.app.features.iptv.IptvPlaylist
import com.nuvio.app.features.iptv.IptvPlaylistType
import com.nuvio.app.features.iptv.IptvReminder
import com.nuvio.app.features.iptv.IptvRepository
import com.nuvio.app.features.iptv.IptvSettings
import com.nuvio.app.features.iptv.IptvSportFixtureRules
import com.nuvio.app.features.iptv.IptvSportFixtures
import com.nuvio.app.features.iptv.IptvSportsPage
import com.nuvio.app.features.iptv.PickWay
import com.nuvio.app.features.livescores.LiveFeed
import com.nuvio.app.features.livescores.LiveMatch
import com.nuvio.app.features.livescores.LiveScoreCatalog
import com.nuvio.app.features.livescores.LiveSport
import com.nuvio.app.features.livescores.LiveTeam
import com.nuvio.app.features.livescores.MatchPhase
import com.nuvio.app.features.player.PlayerLaunch
import com.nuvio.app.features.remote.RemoteLiveTv
import com.nuvio.app.features.remote.RemoteLiveTvDo
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** fork:matchday - on a real list, guide and Matches page: the way in, the way back to the same line, reminders, and that no stream is asked for by looking. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class MatchdayHostTest {
    private val minute = 60_000L
    private fun stamp(ms: Long) = DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z").format(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC))

    @Suppress("UNCHECKED_CAST")
    private fun fixtures(matches: List<LiveMatch>) {
        val flow = IptvSportFixtures::class.java.getDeclaredField("_loaded").apply { isAccessible = true }.get(IptvSportFixtures) as MutableStateFlow<Map<String, IptvSportFixtures.Loaded>>
        val eng = LiveScoreCatalog.byKey("eng.1")!!
        val now = System.currentTimeMillis()
        val today = Instant.ofEpochMilli(now).atZone(ZoneOffset.UTC).toLocalDate()
        // Simulate the day-by-day source. A kickoff after midnight belongs to the next date.
        val byDate = matches.groupBy { Instant.ofEpochMilli(requireNotNull(it.startEpochMs)).atZone(ZoneOffset.UTC).toLocalDate() }
        // Every queried day is here and fresh, so the network is not asked.
        flow.value = (-3L..8L).associate { d ->
            val day = today.plusDays(d)
            IptvSportFixtureRules.cacheKey(eng, day) to IptvSportFixtures.Loaded(byDate[day].orEmpty(), now, past = false)
        }
    }

    @Test
    fun `a future match after midnight is on the next day`() {
        val now = Instant.parse("2026-12-30T23:28:00Z").toEpochMilli()
        val home = LiveTeam(LiveSport.Football, "360", "Manchester United", "Man Utd")
        val away = LiveTeam(LiveSport.Football, "357", "Leeds United", "Leeds")
        val future = LiveMatch(LiveFeed.Espn, "clock-fixture", LiveSport.Football, "eng.1", "Premier League",
            home, away, null, null, MatchPhase.Before, "", null, now + 40 * minute)
        val day = Instant.ofEpochMilli(now).atZone(ZoneOffset.UTC).toLocalDate()
        assertTrue(IptvSportFixtureRules.onDay(listOf(future), day, ZoneOffset.UTC).isEmpty())
        assertEquals(listOf(future), IptvSportFixtureRules.onDay(listOf(future), day.plusDays(1), ZoneOffset.UTC))
    }

    @Test
    fun `in, out to the same line, a reminder and the channel`() {
        val now = System.currentTimeMillis()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val base = "http://127.0.0.1:${server.address.port}"
        val streams = AtomicInteger()
        val list = "#EXTM3U x-tvg-url=\"$base/guide.xml\"\n" + listOf("arena", "extra").joinToString("\n") { "#EXTINF:-1 tvg-id=\"$it\" group-title=\"UK | Sports\",Channel $it\n$base/$it.ts" }
        fun programme(channel: String, title: String, from: Long, to: Long) =
            """<programme start="${stamp(now + from * minute)}" stop="${stamp(now + to * minute)}" channel="$channel"><title>$title</title><category>Football</category></programme>"""
        val guide = "<tv>" + listOf("arena", "extra").joinToString("") { "<channel id=\"$it\"><display-name>Channel $it</display-name></channel>" } +
            programme("arena", "Live: Arsenal v Chelsea", -30, 90) + programme("extra", "Live: Man Utd v Leeds", 10, 160) + "</tv>"
        server.createContext("/") { call ->
            val body = when (call.requestURI.path) { "/list.m3u" -> list; "/guide.xml" -> guide; else -> { streams.incrementAndGet(); " " } }
            body.toByteArray().let { call.sendResponseHeaders(200, it.size.toLong()); call.responseBody.use { out -> out.write(it) } }
        }
        server.start()
        IptvRepository.onProfileChanged()
        IptvRepository.settings.value.playlists.forEach { IptvRepository.removePlaylist(it.id) }
        IptvRepository.settings.value.reminders.forEach { IptvRepository.removeReminder(it.id) }
        Matchday.onProfileChanged()
        val playlist = IptvRepository.addPlaylist(IptvPlaylist(id = "", type = IptvPlaylistType.M3u, name = "Test TV", url = "$base/list.m3u"))
        IptvRepository.setOnDemand(false)
        IptvRepository.setSportLeagues(setOf("eng.1"))
        assertFalse(IptvSettings().matchday || IptvSettings().matchdayNotes)
        IptvRepository.setMatchday(false)
        fun team(id: String, name: String, short: String) = LiveTeam(LiveSport.Football, id, name, short)
        // No source knows a match with such an id, so nothing is asked of ESPN.
        fun match(id: String, a: LiveTeam, b: LiveTeam, phase: MatchPhase, start: Long) = LiveMatch(LiveFeed.Espn, id, LiveSport.Football, "eng.1", "Premier League", a, b, if (phase == MatchPhase.Before) null else 0, if (phase == MatchPhase.Before) null else 0, phase, "", if (phase == MatchPhase.Live) "20'" else null, start)
        val other = match("t-1", team("359", "Arsenal", "Arsenal"), team("363", "Chelsea", "Chelsea"), MatchPhase.Live, now - 20 * minute)
        val ours = match("t-2", team("360", "Manchester United", "Man Utd"), team("357", "Leeds United", "Leeds"), MatchPhase.Before, now + 40 * minute)
        fixtures(listOf(other, ours))
        val scope = CoroutineScope(Dispatchers.Default)
        val owner = object : LifecycleOwner { override val lifecycle = LifecycleRegistry.createUnsafe(this) }
        owner.lifecycle.currentState = Lifecycle.State.RESUMED
        var openedScene: ImageComposeScene? = null
        try {
            val content = runBlocking {
                IptvRepository.refresh(playlist.id, force = true)
                assertNotNull(IptvRepository.contentState(playlist.id).value.content).also { IptvEpgRepository.refresh(it, force = true) }
            }
            val merged = IptvChannelMerge.merge(content.channels)
            var played: PlayerLaunch? = null
            scope.launch { played = IptvPlaybackRequests.requests.first() }
            FanartPickMemory.way = PickWay.Fixtures
            FanartPickMemory.inside = true
            FanartPickMemory.line.clear()
            val scene = ImageComposeScene(960, 540, Density(1f)) {
                CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                    val settings = produceState(IptvRepository.settings.value) { IptvRepository.settings.collect { value = it } }.value
                    FanartPickScreen(playlist, content, merged, emptyList(), settings, emptyMap(), null, 1, onBackOut = {})
                }
            }.also { openedScene = it }
            val began = System.nanoTime()
            fun frame() = scene.render(System.nanoTime() - began).close()
            fun until(what: String, ms: Long = 20_000, done: () -> Boolean) { val end = System.currentTimeMillis() + ms; while (!done()) { check(System.currentTimeMillis() < end) { "$what: ${RemoteLiveTv.current.value}" }; frame(); Thread.sleep(5) } }
            fun settle() = repeat(12) { frame(); Thread.sleep(4) }
            fun down(k: Key) = scene.sendKeyEvent(KeyEvent(k, KeyEventType.KeyDown))
            fun up(k: Key) = scene.sendKeyEvent(KeyEvent(k, KeyEventType.KeyUp))
            fun press(k: Key) { down(k); up(k); settle() }
            fun hold(k: Key) { down(k); Thread.sleep(700); down(k); up(k); settle() }
            fun word() = Matchday.desk.focus[Matchday.desk.place]?.word
            fun to(id: String) { repeat(8) { if (word() == id) return; press(Key.DirectionRight) }; error("no $id") }

            fun pickDay(day: LocalDate) {
                until("day chooser") { RemoteLiveTv.current.value?.let { it.stage == "pFixtures" && it.items.any { row -> row.title == "Day" } } == true }
                val row = RemoteLiveTv.current.value!!.items.first { it.title == "Day" }
                val today = Instant.now().atZone(ZoneId.systemDefault()).toLocalDate()
                val days = IptvSportFixtureRules.days(today)
                val selected = days.indexOfFirst { IptvSportsPage.dayLabel(it, today).equals(row.sub, ignoreCase = true) }
                val target = days.indexOf(day)
                check(selected >= 0 && target >= 0) { "day chooser: ${row.sub}, target $day" }
                if (selected == target) return
                check(RemoteLiveTv.act(RemoteLiveTvDo.Item("pick", row.index))) { "day chooser is not available" }
                settle()
                repeat(kotlin.math.abs(target - selected)) {
                    press(if (target > selected) Key.DirectionDown else Key.DirectionUp)
                }
                press(Key.Enter)
                until("selected fixture date") {
                    RemoteLiveTv.current.value?.items.orEmpty().any {
                        it.title == "Day" && IptvSportsPage.dayLabel(day, today).equals(it.sub, ignoreCase = true)
                    }
                }
            }

            // The test can start at 23:28. Tomorrow's fixture must be selected through the real day chooser,
            // not expected on today's page, and the same match-specific actions below must still work.
            pickDay(Instant.ofEpochMilli(requireNotNull(ours.startEpochMs)).atZone(ZoneId.systemDefault()).toLocalDate())
            until("matches") { RemoteLiveTv.current.value?.items.orEmpty().any { it.title == "Man Utd v Leeds" && "extra" in it.sub } }
            val at = RemoteLiveTv.current.value!!.items.indexOfFirst { it.title == "Man Utd v Leeds" }
            FanartPickMemory.line[PickWay.Fixtures] = at to "match:t-2"; settle()

            // Off: the choices are what they were.
            hold(Key.Enter); press(Key.Enter)
            assertFalse(Matchday.desk.open)
            IptvRepository.settings.value.reminders.forEach { IptvRepository.removeReminder(it.id) }
            IptvRepository.setMatchday(true); settle()

            // On: held OK, its first line. Back is the same line.
            hold(Key.Enter); press(Key.Enter)
            until("open") { RemoteLiveTv.current.value?.stage == "matchday" }
            assertEquals("t-2", Matchday.desk.item?.match?.id)
            assertEquals("where", word())
            press(Key.Escape)
            assertFalse(Matchday.desk.open)
            until("back") { RemoteLiveTv.current.value?.stage == "pFixtures" }
            assertEquals("match:t-2", FanartPickMemory.line[PickWay.Fixtures]?.second)

            // From the programme's page: Back is that page, on the same word.
            press(Key.DirectionRight); press(Key.DirectionRight); press(Key.Enter)
            until("open again") { Matchday.desk.open }
            press(Key.Escape)
            assertFalse(Matchday.desk.open)
            press(Key.Enter)
            assertTrue(Matchday.desk.open, "the page and its word were kept")

            // Remind me twice is one reminder that only tells.
            press(Key.Enter)
            assertEquals(MatchdayPlace.Watch, Matchday.desk.place)
            assertEquals("remind", word())
            press(Key.Enter); press(Key.Enter)
            assertEquals(listOf(false), IptvRepository.settings.value.reminders.map { it.autoSwitch })
            // One that changes the channel was the viewer's own choice, and it stays.
            val mine = IptvRepository.settings.value.reminders.single()
            IptvRepository.addReminder(mine.copy(autoSwitch = true)); settle()
            press(Key.Enter)
            assertEquals(listOf(true), IptvRepository.settings.value.reminders.map { it.autoSwitch })

            // It begins, a goal, half-time: the page stays, the score comes in, nothing plays.
            fixtures(listOf(other, ours.copy(phase = MatchPhase.Live, clock = "3'", homeScore = 1, awayScore = 0))); settle()
            until("the score") { "Man Utd 1–0 Leeds, 3'" in RemoteLiveTv.current.value?.sub.orEmpty() }
            assertEquals(MatchdayPlace.Watch, Matchday.desk.place)
            assertNull(played)
            assertEquals(0, streams.get())

            // Switched off while it is open: Sport is there, untouched.
            IptvRepository.setMatchday(false)
            until("off") { RemoteLiveTv.current.value?.stage == "pFixtures" }
            pickDay(Instant.now().atZone(ZoneId.systemDefault()).toLocalDate())
        } finally {
            try {
                openedScene?.close()
            } finally {
                scope.cancel()
                server.stop(0)
                Matchday.onProfileChanged()
                IptvRepository.setMatchday(false)
                IptvRepository.settings.value.reminders.forEach { IptvRepository.removeReminder(it.id) }
                IptvRepository.setSportLeagues(null)
                IptvRepository.removePlaylist(playlist.id)
            }
        }
    }
}
