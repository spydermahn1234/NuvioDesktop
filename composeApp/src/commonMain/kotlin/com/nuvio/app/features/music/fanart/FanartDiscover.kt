// FORK UI (Spyder): Nick's fan-art look, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.MusicRateLimit
import com.nuvio.app.features.music.YouTubeAsk
import com.nuvio.app.features.music.library.ArtistIds
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.home.fanart.FanartFacts
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartMotion
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.library.LibraryClock
import com.nuvio.app.features.music.LyricsRepository
import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicAlbumSummary
import com.nuvio.app.features.music.MusicArtist
import com.nuvio.app.features.music.MusicCatalog
import com.nuvio.app.features.music.MusicClip
import com.nuvio.app.features.music.MusicPlayMode
import com.nuvio.app.features.music.MusicPlayback
import com.nuvio.app.features.music.MusicPlayer
import com.nuvio.app.features.music.MusicRepeat
import com.nuvio.app.features.music.booklet.cutAtSentence
import com.nuvio.app.features.music.home.MusicHeroInfo
import com.nuvio.app.features.music.home.searchEssentials
import com.nuvio.app.features.music.library.DiscoverConnection
import com.nuvio.app.features.music.library.DiscoverSavedRecord
import com.nuvio.app.features.music.library.MusicLibraryRepository
import com.nuvio.app.features.music.library.MusicPlayLog
import com.nuvio.app.features.music.library.SimilarTaste
import com.nuvio.app.features.music.library.genreKey
import com.nuvio.app.features.music.library.hookFor
import com.nuvio.app.features.profiles.ProfileRepository
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/*
 * fork:discover (Nick, Dec 26 2026: "easier to add an artist, music discovery needs to be better" - "amaze me") - Discover: one
 * artist who is not in the library at a time, over the whole screen, with the chorus of their best known song playing. OK keeps
 * them, Right is the next one, Down goes on with artists like this one, Up plays another of their songs. Who comes is worked out from
 * what is played and saved (FanartDiscoverRules). What played before goes on where it was when the page is left.
 */

/** What is known of an artist once looked up. */
internal class DiscoverCard(val id: String, val page: MusicArtist, val songs: MusicAlbum?, val order: List<Int>, val facts: List<String>, val story: String?)

/** One row of artists: the day's own, or those like [from]. */
internal class DiscoverLevel(val from: String?, /** Asked for on an artist's own page: Back goes there again. */ val outside: Boolean = false, val linked: Boolean = false) {
    val day: Long = LibraryClock.nowEpochMs() / DAY_MS
    var finds by mutableStateOf<List<DiscoverFind>>(emptyList())
    var at by mutableIntStateOf(0)
    var visitedThrough = 0
    /** False while it is still being filled. */
    var full by mutableStateOf(false)
    // The root is re-evaluated if the already-loaded account likes change.
    var likedArtists: List<String> = emptyList()
    val find: DiscoverFind? get() = finds.getOrNull(at)
}

private const val DAY_MS = 24L * 60 * 60 * 1000

/** Where the user is in Discover; it lives as long as the app, so that coming back is where it was left. */
internal class DiscoverDeck {
    val levels = mutableStateListOf<DiscoverLevel>()
    val level: DiscoverLevel? get() = levels.lastOrNull()
    val cards = mutableStateMapOf<String, DiscoverCard>()
    /** Kept on this page: they stay on it with "In your library", and OK takes them out again. */
    val kept = mutableStateMapOf<String, Boolean>()
    /** Which of the artist's songs plays, by artist. */
    val songs = mutableStateMapOf<String, Int>()
    val auditionAt = mutableStateMapOf<String, Int>()
    val crateAt = mutableStateMapOf<String, Int>()
    val connectionAt = mutableStateMapOf<String, Int>()

    fun selectExperience(mode: DiscoverExperience) {
        val settings = MusicLibraryRepository.state.value.settings
        if (DiscoverExperience.from(settings.discoverExperience) == mode) return
        if (mode != DiscoverExperience.Connection) while (levels.lastOrNull()?.linked == true) shallower()
        MusicLibraryRepository.updateSettings(settings.copy(discoverExperience = mode.name))
    }

    fun savedRecords(): List<DiscoverSavedRecord> =
        MusicLibraryRepository.state.value.settings.discoverSavedRecords[profileKey].orEmpty()

    fun toggleRecord(record: DiscoverSavedRecord) {
        val settings = MusicLibraryRepository.state.value.settings
        val old = settings.discoverSavedRecords[profileKey].orEmpty()
        val next = if (old.any { it.id == record.id }) old.filterNot { it.id == record.id } else (old + record).takeLast(100)
        MusicLibraryRepository.updateSettings(settings.copy(discoverSavedRecords = settings.discoverSavedRecords + (profileKey to next)))
    }

    /** Enter from an already-known artist's page without pretending it is a recommendation. */
    fun startConnection(name: String, mbid: String?) {
        open()
        selectExperience(DiscoverExperience.Connection)
        levels += DiscoverLevel(name, outside = true, linked = true).apply {
            finds = listOf(DiscoverFind(name, "Explore documented credits", mbid, linked = true))
            full = true
        }
    }

    fun follow(link: DiscoverConnection): Boolean {
        if (genreKey(link.artist) in connectionPath() || genreKey(link.artist) in MusicLibraryRepository.state.value.settings.notForMe) return false
        levels += DiscoverLevel(find?.name, linked = true).apply {
            finds = listOf(DiscoverFind(link.artist, link.evidence, link.mbid, linked = true))
            full = true
        }
        return true
    }

    fun connectionPath(): Set<String> = (levels.mapNotNull { it.find?.name } + levels.mapNotNull { it.from }).mapTo(HashSet(), ::genreKey)

    fun auditionSlot(card: DiscoverCard): Int = (auditionAt[card.id] ?: 0).coerceIn(0, DiscoverExperienceRules.auditions(card.songs).lastIndex.coerceAtLeast(0))
    fun moveAudition(card: DiscoverCard, delta: Int) {
        auditionAt[card.id] = DiscoverExperienceRules.step(auditionSlot(card), delta, DiscoverExperienceRules.auditions(card.songs).size)
    }
    fun moveConnection(card: DiscoverCard, delta: Int, size: Int) {
        connectionAt[card.id] = DiscoverExperienceRules.step(connectionAt[card.id] ?: 0, delta, size)
    }
    fun crateSlot(card: DiscoverCard, size: Int): Int = (crateAt[card.id] ?: 0).coerceIn(0, (size - 1).coerceAtLeast(0))
    fun moveCrate(card: DiscoverCard, delta: Int, size: Int): Boolean {
        val next = crateSlot(card, size) + delta
        if (next !in 0 until size) return false
        crateAt[card.id] = next
        return true
    }
    /** Goes up with everyone kept: the slash goes over the page. */
    var sweeps by mutableIntStateOf(0)
    var revision by mutableIntStateOf(0)
        private set
    private val unavailable = mutableStateMapOf<String, Boolean>()
    private var ownerProfile: String? = null

    private fun refreshTail() {
        levels.forEach { it.full = false }
        revision++
    }

    private val profileKey: String get() = ProfileRepository.activeProfileId.toString()
    fun likesSound(name: String): Boolean =
        MusicLibraryRepository.state.value.settings.discoverAffinity[profileKey].orEmpty().any { genreKey(it) == genreKey(name) }

    fun likeSound(name: String, like: Boolean) {
        val settings = MusicLibraryRepository.state.value.settings
        val old = settings.discoverAffinity[profileKey].orEmpty()
        val next = FanartDiscoverRules.affinity(old, name, like)
        if (old == next) return
        MusicLibraryRepository.updateSettings(settings.copy(discoverAffinity = settings.discoverAffinity + (profileKey to next)))
        refreshTail()
    }

    fun selectCurator(mode: DiscoverCurator) {
        val settings = MusicLibraryRepository.state.value.settings
        if (DiscoverCurator.from(settings.discoverCurator) == mode) return
        MusicLibraryRepository.updateSettings(settings.copy(discoverCurator = mode.name))
        refreshTail()
    }

    val find: DiscoverFind? get() = level?.find
    val card: DiscoverCard? get() = find?.let { cards[it.key] }

    /** Who is not to be suggested. */
    private fun left(): Set<String> = MusicLibraryRepository.state.value.let { s -> s.artists.mapTo(HashSet()) { genreKey(it.name) }.also { it += s.settings.notForMe; it += unavailable.keys } }

    private suspend fun near(name: String): List<String> = try {
        SimilarTaste.forArtist(name).orEmpty().map { it.name }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Throwable) {
        emptyList()
    }

    /** Artists YouTube Music did not answer about yet, and those of them OK was pressed for: they are added when it does. */
    val waiting = mutableStateMapOf<String, Boolean>()
    val wished = mutableStateMapOf<String, Boolean>()
    private val later = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Default)

    private var keptAtMs = 0L
    /** Looked up in vain one after another: then it is the line, not the artists, and nobody is taken out. */
    private var misses = 0

    /** The first row, a new one each day. */
    fun open() {
        val changedProfile = ownerProfile != null && ownerProfile != profileKey
        ownerProfile = profileKey
        if (changedProfile) {
            levels.clear()
            cards.clear()
            kept.clear()
            songs.clear()
            auditionAt.clear()
            crateAt.clear()
            connectionAt.clear()
            waiting.clear()
            wished.clear()
        }
        if (levels.isEmpty() || levels.first().day != LibraryClock.nowEpochMs() / DAY_MS) {
            levels.clear()
            unavailable.clear()
            levels += DiscoverLevel(null)
        }
    }

    /** Fill fast, then let better evidence move only the unseen tail. */
    suspend fun fill(into: DiscoverLevel, likedArtists: List<String> = emptyList()) {
        if (into.linked) return
        val from = into.from
        if (into.full && into.finds.isNotEmpty() && (from != null || into.likedArtists == likedArtists)) return
        into.full = false
        into.likedArtists = likedArtists
        val state = MusicLibraryRepository.state.value
        val mode = DiscoverCurator.from(state.settings.discoverCurator)
        val seen = state.settings.discoverSeen.toSet()
        if (from != null) {
            val related = near(from)
            val left = left() + genreKey(from)
            val ranked = FanartDiscoverRules.deck(
                listOf(DiscoverSeed(from, 1.0, 0, liked = true)),
                mapOf(from to related), left, seen, mode,
            ).map { it.copy(why = "Listeners of $from also play them") }
            into.finds = FanartDiscoverRules.rerank(into.finds, into.visitedThrough, ranked)
            into.full = true
            return
        }
        val entries = MusicPlayLog.entries.value
        val affinity = state.settings.discoverAffinity[profileKey].orEmpty()
        val seeds = withContext(Dispatchers.Default) {
            FanartDiscoverRules.seeds(entries, state.artists, LibraryClock.nowEpochMs(), likedArtists,
                affinity, state.settings.notForMe)
        }
        val similar = HashMap<String, List<String>>()
        fun rerank(complete: Boolean = false) {
            val excluded = left()
            val known = if (mode == DiscoverCurator.DeepCuts) emptyList() else FanartDiscoverRules.known(entries, excluded)
            val ranked = known + FanartDiscoverRules.deck(seeds, similar, excluded, seen, mode)
            // During a refresh, keep earlier usable candidates behind the new evidence until all batches finish.
            val oldTail = into.finds.drop(into.visitedThrough + 1).filter { it.key !in excluded }
            val next = if (!complete || ranked.isEmpty()) ranked + oldTail else ranked
            into.finds = FanartDiscoverRules.rerank(into.finds, into.visitedThrough, next)
        }
        rerank()
        // Use the current snapshot of the first visible card after each batch, not a stale position.
        for (some in seeds.chunked(FIRST_SEEDS)) {
            coroutineScope { some.map { seed -> async { seed.name to near(seed.name) } }.awaitAll() }.forEach { (name, names) -> similar[name] = names }
            rerank()
        }
        rerank(complete = true)
        into.full = true
    }

    /** Looks [find] up. Who YouTube Music does not have, or who is saved under another spelling, is taken out of the row. */
    suspend fun load(find: DiscoverFind, catalog: MusicCatalog) {
        if (cards.containsKey(find.key)) return
        val requestedProfile = profileKey
        val who = ArtistIds.find(catalog, find.name)
        val page = (who as? ArtistIds.Answer.Found)?.let { catalog.artist(it.id) }
        if (requestedProfile != profileKey) return
        // No answer says nothing about the artist: they stay, and are asked for again.
        if (who == ArtistIds.Answer.NoAnswer || (page == null && who is ArtistIds.Answer.Found)) {
            waiting[find.key] = true
            return
        }
        waiting.remove(find.key)
        page?.let { withContext(Dispatchers.Default) { ArtistIds.note(it) } }
        if (find.linked && page != null && genreKey(page.name) != find.key) { drop(find); return }
        val songs = page?.let(::searchEssentials)
        if (requestedProfile != profileKey) return
        val mode = DiscoverExperience.from(MusicLibraryRepository.state.value.settings.discoverExperience)
        val pageOnly = find.linked || mode == DiscoverExperience.Connection || (mode == DiscoverExperience.Crate && page?.albums?.isNotEmpty() == true)
        if (page == null || (songs == null && !pageOnly) || (!find.linked && kept[page.browseId] != true && MusicLibraryRepository.state.value.contains(page.browseId))) {
            if (page != null || ++misses <= MISSES_MOST) { unavailable[find.key] = true; drop(find) }
            return
        }
        misses = 0
        val known = withTimeoutOrNull(FACTS_MS) { MusicHeroInfo.artist(find.name) }
        if (requestedProfile != profileKey) return
        val albums = page.albums.count { it.kind == null || it.kind.equals("Album", ignoreCase = true) }
        cards[find.key] = DiscoverCard(
            page.browseId, page, songs, FanartDiscoverRules.songs(songs?.tracks.orEmpty().map { it.title }),
            FanartDiscoverRules.facts(known?.genre ?: known?.style, known?.country, known?.bornYear, known?.formedYear, albums),
            known?.biography?.takeIf { it.isNotBlank() }?.let { cutAtSentence(it.replace('\n', ' '), 200) },
        )
        if (wished.remove(find.key) == true && !isSaved(page.browseId)) keep(cards.getValue(find.key), catalog)
    }

    /** [load] until there is an answer: while YouTube wants a pause, once after each. */
    suspend fun loadUntilAnswered(find: DiscoverFind, catalog: MusicCatalog) {
        val requestedProfile = profileKey
        for (n in 0 until TRIES_MOST) {
            if (requestedProfile != profileKey) return
            load(find, catalog)
            if (waiting[find.key] != true) return
            // A search pause does not stop the look-up by name (MusicSuggested), so it is not waited out whole.
            val pause = maxOf(MusicRateLimit.secondsLeft(YouTubeAsk.Search).coerceAtMost(60), MusicRateLimit.secondsLeft(), 10)
            delay(pause * 1000L + 1000L)
        }
    }

    /** OK for an artist who is not looked up yet: it goes on when the page is left. False when it was already asked for. */
    fun wish(find: DiscoverFind, catalog: MusicCatalog): Boolean {
        if (wished.put(find.key, true) == true) return false
        val requestedProfile = profileKey
        later.launch {
            if (profileKey != requestedProfile) return@launch
            loadUntilAnswered(find, catalog)
            if (requestedProfile == profileKey && wished.remove(find.key) == true) com.nuvio.app.core.ui.NuvioToastController.show("YouTube Music did not answer, so ${find.name} was not added")
        }
        return true
    }

    fun drop(find: DiscoverFind) {
        for (l in levels) {
            val was = l.finds.indexOfFirst { it.key == find.key }
            if (was < 0) continue
            l.finds = l.finds - l.finds[was]
            if (was < l.at) l.at--
            if (was <= l.visitedThrough) l.visitedThrough--
            val last = l.finds.lastIndex.coerceAtLeast(0)
            l.at = l.at.coerceIn(0, last)
            l.visitedThrough = l.visitedThrough.coerceIn(l.at, last)
        }
    }

    /** False where there is nobody that way. */
    fun step(by: Int): Boolean {
        val l = level ?: return false
        val to = l.at + by
        if (to !in l.finds.indices) return false
        l.find?.let(::saw)
        l.at = to
        l.visitedThrough = maxOf(l.visitedThrough, to)
        l.find?.let { com.nuvio.app.core.prove.Prove.that(it.key !in MusicLibraryRepository.state.value.settings.notForMe, "discover.next", it.name) } // fork:prove-it
        return true
    }

    private fun saw(find: DiscoverFind) {
        val s = MusicLibraryRepository.state.value.settings
        if (find.key in s.discoverSeen) return
        MusicLibraryRepository.updateSettings(s.copy(discoverSeen = (s.discoverSeen + find.key).takeLast(SEEN_MOST)))
    }

    fun deeper(name: String, outside: Boolean = false): Boolean {
        if (level?.from == name) return false
        levels += DiscoverLevel(name, outside)
        return true
    }

    /** Back to the row this one came from; false on the first. */
    fun shallower(): Boolean {
        if (levels.size <= 1) return false
        levels.removeAt(levels.lastIndex)
        return true
    }

    fun isSaved(id: String): Boolean = kept[id] ?: MusicLibraryRepository.state.value.contains(id)

    fun keep(card: DiscoverCard, catalog: MusicCatalog) {
        kept[card.id] = true
        sweeps++
        keptAtMs = LibraryClock.nowEpochMs()
        MusicLibraryRepository.add(card.id, catalog)
        likeSound(card.page.name, true)
    }

    fun letGo(card: DiscoverCard) {
        // A second press right after the first is the same wish, not its opposite.
        if (LibraryClock.nowEpochMs() - keptAtMs < SURE_MS) return
        kept[card.id] = false
        MusicLibraryRepository.remove(card.id)
        likeSound(card.page.name, false)
    }

    fun notForMe(find: DiscoverFind) {
        val s = MusicLibraryRepository.state.value.settings
        MusicLibraryRepository.updateSettings(s.copy(
            notForMe = s.notForMe + find.key,
            discoverAffinity = s.discoverAffinity + (profileKey to FanartDiscoverRules.affinity(s.discoverAffinity[profileKey].orEmpty(), find.name, false)),
        ))
        com.nuvio.app.core.prove.Prove.saw("discover.notforme", find.name) // fork:prove-it
        drop(find)
        refreshTail()
    }

    /** The song that plays for [card] now, as a list of that one song. Without its album, or the add-on would be asked for each artist passed. */
    fun song(card: DiscoverCard): MusicAlbum? = song(card, DiscoverExperience.Meet)
    fun song(card: DiscoverCard, experience: DiscoverExperience): MusicAlbum? {
        val list = card.songs ?: return null
        val n = if (experience == DiscoverExperience.Audition)
            DiscoverExperienceRules.auditions(list).getOrNull(auditionSlot(card))?.index ?: return null
        else card.order.getOrNull((songs[card.id] ?: 0) % card.order.size.coerceAtLeast(1)) ?: return null
        val track = list.tracks.getOrNull(n) ?: return null
        return list.copy(browseId = CLIP_ID + card.id, title = card.page.name, tracks = listOf(track.copy(albumBrowseId = null, coverUrl = track.coverUrl ?: card.page.thumbnailUrl)))
    }

    fun another(card: DiscoverCard) {
        if (card.order.size > 1) songs[card.id] = ((songs[card.id] ?: 0) + 1) % card.order.size
    }

    companion object {
        const val CLIP_ID = "discover:"
        private const val FIRST_SEEDS = 4
        private const val FACTS_MS = 4_000L
        private const val SEEN_MOST = 400
        private const val SURE_MS = 2_000L
        private const val MISSES_MOST = 4
        private const val TRIES_MOST = 12
    }
}

internal object DiscoverMemory { val deck = DiscoverDeck() }

/**
 * The songs of Discover, on the app's one player. What played before is held and given back when the page is left ([leave]);
 * something the user starts meanwhile is left alone. None of it counts as a play ([MusicPlayback.clip]).
 */
internal class DiscoverSound(private val player: MusicPlayer) {
    private var held: MusicPlayer.Held? = null
    private var repeat: MusicRepeat? = null
    private var mine: MusicAlbum? = null
    private var pending: MusicAlbum? = null

    private suspend fun fade(to: Float, ms: Long) {
        val from = MusicPlayback.duck.value
        val steps = (ms / STEP_MS).toInt().coerceAtLeast(1)
        for (i in 1..steps) {
            MusicPlayback.duck.value = from + (to - from) * i / steps
            delay(STEP_MS)
        }
    }

    private fun ours(): Boolean = player.state.value.album.let { it != null && (it === mine || it === pending) }

    /** Plays [song] from its chorus until it is over ([onOver]) or the caller is cancelled. */
    suspend fun play(song: MusicAlbum, previewMs: Long? = null, onOver: () -> Unit) {
        val startMs = withTimeoutOrNull(HOOK_MS) { hookFor(LyricsRepository.forTrack(song.tracks.first(), null)).startMs } ?: hookFor(null).startMs
        val before = player.state.value
        if (!ours() && (pending == null || before.album !== held?.state?.album)) {
            held = player.hold()
            repeat = before.repeat
        }
        fade(0f, FADE_OUT_MS)
        pending = song
        MusicPlayback.clip.value = MusicClip(song, song.tracks.first().videoId)
        player.setRepeat(MusicRepeat.Off)
        player.play(song, mode = MusicPlayMode.Audio, startPositionMs = startMs)
        val shown = withTimeoutOrNull(OPEN_MS) { player.state.first { it.album === song && !it.isLoading } }
        if (shown == null) {
            // It would not open: what is there is heard again.
            pending = null
            repeat?.let(player::setRepeat)
            MusicPlayback.clip.value = null
            fade(1f, FADE_IN_MS)
            return
        }
        mine = song
        pending = null
        fade(1f, FADE_IN_MS)
        val after = if (previewMs == null) player.state.first { it.album !== song }
            else withTimeoutOrNull(previewMs) { player.state.first { it.album !== song } }
        if ((after == null && ours()) || after?.isActive == false) onOver()
    }

    fun leave() {
        val s = player.state.value
        val waiting = pending != null && s.album === held?.state?.album
        val back = held
        if (!ours() && !waiting) {
            // An independently started playback owns its repeat mode; do not make a mode switch overwrite it.
        } else if (back != null) {
            player.giveBack(back)
            back.state.let { was -> was.track?.let { com.nuvio.app.core.prove.Prove.goesOn(it.videoId, was.positionMs, was.playWhenReady) } } // fork:prove-it
        }
        else {
            player.stop()
            repeat?.let(player::setRepeat)
        }
        held = null
        repeat = null
        mine = null
        pending = null
        MusicPlayback.clip.value = null
        MusicPlayback.duck.value = 1f
    }

    private companion object {
        const val STEP_MS = 25L
        const val FADE_OUT_MS = 220L
        const val FADE_IN_MS = 700L
        const val HOOK_MS = 2_200L
        const val OPEN_MS = 20_000L
    }
}

/** What the keys do, as the page says it. */
internal enum class DiscoverDo { Keep, Next, Deeper, Another }

@Composable
internal fun MusicDiscover(
    level: DiscoverLevel?,
    find: DiscoverFind?,
    card: DiscoverCard?,
    trail: List<String>,
    song: String?,
    saved: Boolean,
    sweeps: Int,
    progress: () -> Float,
    onDo: (DiscoverDo) -> Unit,
    modifier: Modifier = Modifier,
    /** YouTube Music has not answered about them yet. */
    waiting: Boolean = false,
    /** OK was pressed meanwhile. */
    wished: Boolean = false,
    curator: DiscoverCurator = DiscoverCurator.Adventurous,
    onCurator: () -> Unit = {},
) {
    val act by rememberUpdatedState(onDo)
    val openCurator by rememberUpdatedState(onCurator)
    val ink = FanartInk.Light
    Box(modifier.fillMaxSize()) {
        MusicHead("Discover", trail, ink, shadow = true)
        Row(Modifier.offset(80.dp, 298.dp).pointerInput(curator) { detectTapGestures { openCurator() } },
            horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            FanartText("CURATOR /", 32, FontWeight.Bold, FanartInk.Accent, shadow = true)
            FanartText(curator.label, 34, FontWeight.Black, ink, shadow = true)
            FanartText("· Hold OK for Discover modes", 30, FontWeight.Light, ink, shadow = true)
        }
        if (find == null) {
            MusicNote(
                when {
                    level?.full != true -> "Looking for somebody you will like"
                    level.from != null -> "Nobody new who is like ${level.from}. Press Back."
                    else -> "Nobody new today. Play some music, or add an artist from Find, and look here again."
                },
                ink, shadow = true,
            )
        } else key(find.key) {
            // A new name comes in from the side it was asked from, quickly; the words under it follow.
            val come = remember { Animatable(0f) }
            LaunchedEffect(Unit) { come.animateTo(1f, tween(FanartMotion.FADE_MS + 200, easing = FanartMotion.Ease)) }
            fun Modifier.comes(far: Float) = graphicsLayer { alpha = come.value; translationX = far.dp.toPx() * (1f - come.value) }
            val size = FanartDiscoverRules.nameSize(find.name)
            FanartText(find.why, 40, FontWeight.Light, ink, Modifier.offset(80.dp, 440.dp).width(1700.dp).comes(30f), shadow = true)
            FanartText(find.name, size, FontWeight.Black, ink, Modifier.offset(80.dp, (716 - size * 1.12f).dp).width(1780.dp).comes(90f), shadow = true, lineHeight = 1.12f)
            Box(Modifier.offset(80.dp, 726.dp).comes(50f)) { FanartFacts(card?.facts.orEmpty(), 38, FontWeight.SemiBold, ink, shadow = true) }
            FanartText(card?.story.orEmpty(), 34, FontWeight.Light, ink, Modifier.offset(80.dp, 784.dp).width(1300.dp).comes(50f), shadow = true, maxLines = 2, lineHeight = 1.32f)
            Row(Modifier.offset(80.dp, 892.dp).comes(50f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                FanartText("/", 42, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
                FanartText(song ?: if (waiting) "YouTube Music wants a pause" else if (card != null && card.order.isEmpty()) "No playable preview" else "Finding a song", 42, if (song == null) FontWeight.Light else FontWeight.Black, ink, Modifier.widthIn(max = 1500.dp), shadow = true)
            }
            Row(Modifier.offset(80.dp, 978.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                val words = listOf(
                    DiscoverDo.Keep to if (saved) "OK" to "takes them out again" else if (wished) "OK" to "noted, they are added when it answers" else "OK" to "adds them to your library",
                    DiscoverDo.Next to ("Right" to "next artist"), DiscoverDo.Deeper to ("Down" to "more like them"), DiscoverDo.Another to ("Up" to "another song"),
                )
                words.forEachIndexed { i, (what, text) ->
                    if (i > 0) FanartText("/", 32, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
                    Row(Modifier.pointerInput(what) { detectTapGestures { act(what) } }, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FanartText(text.first, 32, FontWeight.Black, ink, shadow = true)
                        FanartText(text.second, 32, FontWeight.Light, ink, shadow = true)
                    }
                }
            }
            if (saved) Row(Modifier.offset(80.dp, 372.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                FanartText("/", 48, FontWeight.SemiBold, FanartInk.Accent, shadow = true)
                FanartText("In your library", 48, FontWeight.Black, ink, shadow = true)
            }
        }
        // How far the song is: a line on the bottom edge, as the player's outside Music.
        Canvas(Modifier.fillMaxSize()) {
            val high = 8.dp.toPx()
            if (song != null) drawRect(FanartInk.Accent, Offset(0f, size.height - high), Size(size.width * progress(), high))
        }
        DiscoverSweep(sweeps)
    }
}

/** One slash over the whole page, once for everyone kept. */
@Composable
private fun DiscoverSweep(sweeps: Int) {
    val first = remember { sweeps }
    val way = remember { Animatable(1f) }
    LaunchedEffect(sweeps) {
        if (sweeps == first) return@LaunchedEffect
        way.snapTo(0f)
        way.animateTo(1f, tween(760, easing = FanartMotion.Ease))
    }
    Canvas(Modifier.fillMaxSize()) {
        val at = way.value
        if (at <= 0f || at >= 1f) return@Canvas
        val lean = size.height * 113f / 1080f
        // Widest in the middle of its way, so that it comes and goes as a line.
        val wide = size.width * 0.34f * (1f - (2f * at - 1f) * (2f * at - 1f)) + 8.dp.toPx()
        val x = -lean + (size.width + lean * 2) * at
        drawPath(
            Path().apply {
                moveTo(x - wide / 2 + lean, 0f)
                lineTo(x + wide / 2 + lean, 0f)
                lineTo(x + wide / 2, size.height)
                lineTo(x - wide / 2, size.height)
                close()
            },
            FanartInk.Accent,
        )
    }
}
