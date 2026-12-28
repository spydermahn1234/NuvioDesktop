// FORK (Spyder): fork:smart-guide, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.iptv.smart

import java.time.Instant
import java.time.ZoneId

/** The invented evening of the brief (evening.json). Only for tests. */
internal object Evening {
    val zone: ZoneId = ZoneId.of("Europe/London")
    fun at(text: String): Long = Instant.parse(text).toEpochMilli()
    private fun day(d: Int, time: String) = at(if (d == 32) "2027-01-01T$time:00Z" else "2026-12-${d}T$time:00Z")
    val now = day(28, "19:15")
    val until = day(28, "23:00")
    val prefs = EpgPrefs(interests = setOf("space", "music", "sport"))
    val list = setOf("film-42")
    private val mine = setOf("Horizon", "Lantern", "Pulse")

    fun airing(title: String, channel: String, from: Long, to: Long, topic: String? = null, id: String? = null, kind: EpgKind? = null, followed: Boolean = false, desc: String? = null) = Airing(
        title, channel.lowercase().replace(" ", ""), channel, from, to, kind, desc, contentId = id, topics = setOfNotNull(topic), favourite = channel in mine, followed = followed, fresh = followed,
    )

    val mix = airing("The Mixing Desk", "Pulse", day(28, "17:15"), day(28, "18:00"), "music", "episode-17", desc = "A studio engineer revisits the sound of Bristol.").copy(replay = true, keptDays = 3)
    val orbit = airing("The Last Orbit", "Horizon", day(28, "19:30"), day(28, "20:20"), "space", kind = EpgKind.Documentary, desc = "A final mission to repair a telescope, told by the crew who flew it.")
    val engine = airing("Inside the Engine", "Forge", day(28, "19:45"), day(28, "20:15"), "engineering")
    val divers = airing("Night Divers", "Wild Coast", day(28, "20:00"), day(28, "20:45"), "sea", kind = EpgKind.Documentary)
    val film = airing("Midnight Signal", "Lantern", day(28, "20:30"), day(28, "22:00"), id = "film-42", kind = EpgKind.Film)
    val bass = airing("Bristol in Bass", "Pulse", day(28, "22:05"), day(28, "22:55"), "music")
    val united = airing("United under lights", "Arena", day(29, "19:45"), day(29, "22:00"), "sport", kind = EpgKind.Sport, followed = true)
    val mix2 = airing("The Mixing Desk", "Pulse", day(30, "19:00"), day(30, "19:45"), "music", "episode-17")
    val film2 = airing("Midnight Signal", "Lantern", day(31, "21:00"), day(31, "22:30"), id = "film-42", kind = EpgKind.Film)
    val winter = airing("The Winter Sky", "Horizon", day(32, "20:00"), day(32, "21:00"), "space")
    val ahead = listOf(orbit, engine, divers, film, bass, united, mix2, film2, winter)

    val changedAt = day(28, "20:10")
    val moved = film.copy(startMs = day(28, "20:45"), endMs = day(28, "22:15"))
    val changed = ahead.map { if (it === film) moved else it }

    fun ask(now: Long = this.now, prefs: EpgPrefs = this.prefs, list: Set<String> = this.list) = EpgAsk(now, until, prefs, list)
    fun form(gap: Int = 10, scope: EpgScope = EpgScope.First, pins: List<Airing> = emptyList()) = EpgForm(null, until, scope, gap, pins)
}
