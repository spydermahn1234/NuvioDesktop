// FORK UI (Spyder): Nick's phone remote, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.remote

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.nuvio.app.features.iptv.IptvRepository
import com.nuvio.app.features.music.library.MusicLibraryRepository
import com.nuvio.app.features.youtube.YouTubeFeedRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/*
 * fork:phone-remote pad (Nick, Dec 24 2026; canvas "Spyder's Brain", page "Nuvio remote") - the phone has one page: a pad that
 * shows what the TV has in focus, and what lies in each direction. Every fan-art page publishes itself here and carries out the
 * phone's swipes itself, so a swipe moves at once: it does not first wake the gallery, and it needs no window focus.
 */

/** What the TV has in focus. The four names say what a swipe goes to; null where it goes nowhere that has a name. */
data class RemotePadScreen(
    /** One of [RemotePlace]'s wire names while the TV is on that place, else what the page is ("title", "discover"). */
    val place: String,
    /** Where it is: "Films", "New films". */
    val heading: String,
    val row: String = "",
    val title: String = "",
    /** "2021 / 2 h 11 mins". */
    val facts: String = "",
    val up: String? = null,
    val down: String? = null,
    val left: String? = null,
    val right: String? = null,
    val art: String? = null,
    /** The one in focus, from 0, and how many there are; 0 where counting says nothing. */
    val index: Int = 0,
    val count: Int = 0,
    /** What the red key does: "Play", "Resume", "Watch", "Open". */
    val key: String = "Open",
)

/** A swipe, a tap or the red key. */
enum class RemotePadDo(val wire: String) {
    Up("up"), Down("down"), Left("left"), Right("right"),
    /** A tap on the pad: what OK does. */
    Ok("ok"),
    Hold("hold"),
    /** The red key: straight to the best next step, which on a film's row is playing it. */
    Go("go"),
    /** Only takes the gallery away, so that the Back that follows is a Back. */
    Wake("wake");

    companion object {
        fun fromWire(wire: String): RemotePadDo? = entries.firstOrNull { it.wire == wire.lowercase() }
    }
}

/** The six places the phone has a key for. */
enum class RemotePlace(val wire: String) {
    Continue("continue"), Films("films"), Series("series"), LiveTv("livetv"), Music("music"), YouTube("youtube");

    /** Films, Series and Continue watching are all on Home. */
    val onHome: Boolean get() = this == Continue || this == Films || this == Series

    companion object {
        fun fromWire(wire: String): RemotePlace? = entries.firstOrNull { it.wire == wire.lowercase() }
    }
}

object RemotePad {
    private class Entry(val owner: Any, val screen: RemotePadScreen, val act: (RemotePadDo) -> Unit)

    /** The pages that show themselves, the newest last: a title's page lies over Home's. */
    private var entries: List<Entry> = emptyList()
    private val _current = MutableStateFlow<RemotePadScreen?>(null)

    /** The page on top; null while no page says what it has in focus, and the phone sends plain keys. */
    val current: StateFlow<RemotePadScreen?> = _current.asStateFlow()

    private val _asked = MutableStateFlow<RemotePlace?>(null)

    /** A place on Home the phone asked for; Home takes it with [take] once it is up and has rows. */
    val asked: StateFlow<RemotePlace?> = _asked.asStateFlow()

    fun publish(owner: Any, screen: RemotePadScreen, act: (RemotePadDo) -> Unit) {
        val entry = Entry(owner, screen, act)
        val at = entries.indexOfFirst { it.owner === owner }
        entries = if (at < 0) entries + entry else entries.toMutableList().also { it[at] = entry }
        _current.value = entries.last().screen
    }

    fun clear(owner: Any) {
        entries = entries.filterNot { it.owner === owner }
        _current.value = entries.lastOrNull()?.screen
    }

    /** Carries out the phone's [what]; call on the UI thread. False when no page is up to take it. */
    fun act(what: RemotePadDo): Boolean {
        val top = entries.lastOrNull() ?: return false
        top.act(what)
        return true
    }

    fun ask(place: RemotePlace) {
        _asked.value = place.takeIf { it.onHome }
    }

    fun take() {
        _asked.value = null
    }
}

/** The phone's six places: the app root (App.kt) goes there. */
object RemotePlaces {
    private val _requests = MutableSharedFlow<RemotePlace>(extraBufferCapacity = 4)
    val requests: SharedFlow<RemotePlace> = _requests.asSharedFlow()

    fun go(place: RemotePlace) {
        _requests.tryEmit(place)
    }

    /** The places this Nuvio shows: a tab turned off in Settings has no key on the phone. */
    fun shown(): Set<RemotePlace> = RemotePlace.entries.filterTo(LinkedHashSet()) {
        when (it) {
            RemotePlace.LiveTv -> IptvRepository.settings.value.tabShown
            RemotePlace.Music -> MusicLibraryRepository.state.value.settings.tabEnabled
            RemotePlace.YouTube -> YouTubeFeedRepository.tabEnabled.value == true
            else -> true
        }
    }
}

/** Publishes [screen] while this is on the page; null while something lies over it. */
@Composable
internal fun RemotePadMirror(screen: RemotePadScreen?, act: (RemotePadDo) -> Unit) {
    val owner = remember { Any() }
    // Through rememberUpdatedState, so a swipe is carried out with the page as it is now.
    val now = rememberUpdatedState(act)
    DisposableEffect(owner) { onDispose { RemotePad.clear(owner) } }
    LaunchedEffect(screen) { if (screen == null) RemotePad.clear(owner) else RemotePad.publish(owner, screen) { now.value(it) } }
}

/** The pure part; tested in PhoneRemotePadTest. */
internal object RemotePadRules {
    /** The name [by] further than [index]; null past the end of a list that does not go round, or when there is only one. */
    fun beside(names: List<String>, index: Int, by: Int, wraps: Boolean): String? {
        if (names.size < 2 || index !in names.indices) return null
        val to = index + by
        return if (wraps) names[Math.floorMod(to, names.size)] else names.getOrNull(to)
    }

    fun facts(of: List<String>): String = of.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" / ")

    /**
     * Which list a press of Continue opens: the one of what was watched last, and from there the other one, when both have
     * something to go on with.
     */
    fun continueKind(open: Boolean, showing: Int, newest: Int?, has: List<Boolean>): Int {
        val first = newest?.takeIf { has.getOrElse(it) { false } } ?: has.indexOf(true).coerceAtLeast(0)
        if (!open) return first
        val other = has.indices.firstOrNull { it != showing && has[it] }
        return other ?: showing
    }
}
