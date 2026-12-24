// fork:shelf-home
package com.nuvio.app.features.home.shelves

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.rankHeroTrailers
import com.nuvio.app.features.home.HeroCastMember
import com.nuvio.app.features.home.LIVE_TV_HOME_ITEM_TYPE
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.library.toLibraryItem
import com.nuvio.app.features.locallibrary.isLocalLibraryId
import com.nuvio.app.features.mdblist.MdbListMetadataService
import com.nuvio.app.features.playlist.PlaylistContentType
import com.nuvio.app.features.remote.RemoteEpisodePlay
import com.nuvio.app.features.remote.RemotePlayerHub
import com.nuvio.app.features.remote.RemoteYouTubeOpen
import com.nuvio.app.features.tonight.clockLabel
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/*
 * fork:shelf-home - Info (mockup V2Details, keys and motion in V2Flow / V2Prototype): I or hold OK on a
 * title. The row drops away and the full story, scores, cast and four buttons rise in its place. The frame
 * under it draws the art and the clock; this draws the two scrims and everything else. It takes every key
 * and click while it is up and moves its own button selection (Compose Desktop moves focus only on Tab),
 * so nothing here is a focus target but the root. Fixed layout: every line has its place reserved, so
 * nothing moves when the full record (director, cast, scores) arrives after the overlay is shown.
 */

/** What the four buttons do; a null action hides its button. */
internal class ShelfInfoActions(
    val play: ((ShelfCard) -> Unit)? = null,
    val trailer: ((ShelfCard) -> Unit)? = null,
    val moreLikeThis: ((ShelfCard) -> Unit)? = null,
    val addToList: ((ShelfCard) -> Unit)? = null,
    val inList: (ShelfCard) -> Boolean = { false },
    /**
     * Continue watching's source shortcut (Nick, Nov 27: a pill in Info): the opposite of what Play does with streams.
     * [sourceShortcutLabel] is null for a card that offers none (not a Continue watching card, the shortcut set to Off
     * in Settings, a cloud file, or nothing played yet when the shortcut would replay the last link).
     */
    val sourceShortcut: ((ShelfCard) -> Unit)? = null,
    val sourceShortcutLabel: (ShelfCard) -> String? = { null },
    /**
     * v3 phase 3: plays one episode of a show (Info's episode list and its Play). Null: a show's Play falls back
     * to [play] (which opens its page).
     */
    val playEpisode: ((ShelfCard, ShelfEpisode) -> Unit)? = null,
    /**
     * v3 phase 6: OK on a cast member. [openPerson] opens Nuvio's person page (the hero's cast click); when it
     * is null, [openPersonRow] gets the person's name and their other titles to show as a row.
     */
    val openPerson: ((HeroCastMember) -> Unit)? = null,
    val openPersonRow: ((name: String, titles: List<MetaPreview>) -> Unit)? = null,
)

internal enum class ShelfInfoButton { Play, SourceShortcut, Trailer, MoreLikeThis, AddToList }

internal data class ShelfInfoScore(val label: String, val value: String)

/** Every word Info shows for a card. */
internal data class ShelfInfoText(
    val title: String,
    /** "BRAD BIRD · 1999 · ANIMATION / FAMILY · 1H 26M · PG", or "S4 E1 · USS CALLISTER". */
    val credit: String,
    val description: String,
    val scores: List<ShelfInfoScore>,
    /** "Eli Marienthal · Jennifer Aniston · ..." (empty: the WITH lines keep their place, blank). */
    val cast: String,
)

/** The pure part of Info: which lines, in which words. Tested in ShelfInfoRulesTest. */
internal object ShelfInfoRules {
    const val GENRES = 2
    const val CAST_NAMES = 4
    private val seriesTypes = setOf("series", "tv")

    /** The title's type and id for the details record, or null for cards that have none (folders, Live TV, playlists, local files). */
    fun detailsKey(card: ShelfCard): Pair<String, String>? {
        val (type, id) = when (card) {
            is ShelfCard.Meta -> card.item.type to card.item.id
            is ShelfCard.Progress -> card.item.parentMetaType to card.item.parentMetaId
            is ShelfCard.Folder -> return null
        }
        if (type.isBlank() || id.isBlank()) return null
        if (type == LIVE_TV_HOME_ITEM_TYPE || type == PlaylistContentType || id.isLocalLibraryId()) return null
        return type to id
    }

    /** The buttons shown, in order. Trailer, More like this and Add to list need a title with a details record. */
    fun buttons(
        card: ShelfCard,
        play: Boolean,
        trailer: Boolean,
        moreLikeThis: Boolean,
        addToList: Boolean,
        sourceShortcut: Boolean = false,
    ): List<ShelfInfoButton> {
        val titled = detailsKey(card) != null
        return buildList {
            if (play) add(ShelfInfoButton.Play)
            // Beside Play, since it is the other way of playing (only Continue watching cards offer it).
            if (sourceShortcut && card is ShelfCard.Progress) add(ShelfInfoButton.SourceShortcut)
            if (trailer && titled) add(ShelfInfoButton.Trailer)
            if (moreLikeThis && titled) add(ShelfInfoButton.MoreLikeThis)
            if (addToList && titled) add(ShelfInfoButton.AddToList)
        }
    }

    /** The pill's words: what it does instead of Play. */
    fun sourceShortcutLabel(kind: com.nuvio.app.features.home.components.ContinueWatchingSourceShortcutKind?): String? =
        when (kind) {
            com.nuvio.app.features.home.components.ContinueWatchingSourceShortcutKind.OpenSourcePicker -> "Choose a source"
            com.nuvio.app.features.home.components.ContinueWatchingSourceShortcutKind.ReuseLastLink -> "Play last source"
            null -> null
        }

    fun buttonLabel(
        button: ShelfInfoButton,
        inList: Boolean,
        sourceShortcutLabel: String? = null,
        /** A show's Play names its episode ("Resume S4 E2", from ShelfInfoSeasonsRules.playLabel). */
        playLabel: String? = null,
    ): String = when (button) {
        ShelfInfoButton.Play -> playLabel ?: "Play"
        ShelfInfoButton.SourceShortcut -> sourceShortcutLabel ?: "Choose a source"
        ShelfInfoButton.Trailer -> "Trailer"
        ShelfInfoButton.MoreLikeThis -> "More like this"
        ShelfInfoButton.AddToList -> if (inList) "In your list" else "Add to list"
    }

    fun text(card: ShelfCard, details: MetaDetails?, nowMinute: Int, clock: (Int) -> String = { clockLabel(it) }): ShelfInfoText =
        when (card) {
            is ShelfCard.Meta -> metaText(card.item, details, nowMinute, clock)
            is ShelfCard.Progress -> progressText(card.item, details, nowMinute, clock)
            is ShelfCard.Folder -> ShelfInfoText(card.folder.title, "", "", emptyList(), "")
        }

    private fun metaText(item: MetaPreview, details: MetaDetails?, nowMinute: Int, clock: (Int) -> String): ShelfInfoText {
        val series = item.type.lowercase() in seriesTypes
        val minutes = (ShelfTime.runtimeMinutes(item.runtime) ?: ShelfTime.runtimeMinutes(details?.runtime))
            ?.takeIf { !series }
        val credit = credit(
            people = people(details),
            year = year(item.releaseInfo) ?: year(details?.releaseInfo),
            genres = item.genres.ifEmpty { details?.genres.orEmpty() },
            minutes = minutes,
            age = item.ageRating?.takeIf { it.isNotBlank() } ?: details?.ageRating,
        )
        val scores = buildList {
            imdb(item.imdbRating, details)?.let { add(ShelfInfoScore("IMDB", it)) }
            rating(details, MdbListMetadataService.PROVIDER_TOMATOES)?.let { add(ShelfInfoScore("CRITICS", percent(it))) }
            rating(details, MdbListMetadataService.PROVIDER_AUDIENCE)?.let { add(ShelfInfoScore("AUDIENCE", percent(it))) }
            minutes?.let { add(ShelfInfoScore("ENDS", clock(ShelfTime.endsAt(nowMinute, it)))) }
        }
        val names = item.cast.map { it.name }.ifEmpty { details?.cast.orEmpty().map { it.name } }
        return ShelfInfoText(
            title = item.name,
            credit = credit,
            description = item.description?.takeIf { it.isNotBlank() } ?: details?.description.orEmpty(),
            scores = scores,
            cast = castLine(names),
        )
    }

    private fun progressText(item: ContinueWatchingItem, details: MetaDetails?, nowMinute: Int, clock: (Int) -> String): ShelfInfoText {
        val episode = episodeLine(item.seasonNumber, item.episodeNumber, item.episodeTitle)
        val left = ShelfTime.minutesLeft(item.durationMs, item.resumePositionMs)
        val credit = episode.ifEmpty {
            // A film in Continue Watching: the film's own credit line.
            credit(
                people = people(details),
                year = year(details?.releaseInfo),
                genres = details?.genres.orEmpty(),
                minutes = ShelfTime.runtimeMinutes(details?.runtime) ?: ShelfTime.minutesLeft(item.durationMs, 0L),
                age = details?.ageRating,
            )
        }
        val scores = buildList {
            imdb(null, details)?.let { add(ShelfInfoScore("IMDB", it)) }
            if (left != null) {
                if (item.progressFraction > 0f && item.resumePositionMs > 0L) {
                    add(ShelfInfoScore("LEFT", ShelfTime.length(left)))
                    add(ShelfInfoScore("FINISH BY", clock(ShelfTime.endsAt(nowMinute, left))))
                } else {
                    // Not started (Up next): it starts now and ends after its full length.
                    add(ShelfInfoScore("ENDS", clock(ShelfTime.endsAt(nowMinute, left))))
                }
            }
        }
        return ShelfInfoText(
            title = item.title,
            credit = credit,
            description = item.pauseDescription?.takeIf { it.isNotBlank() } ?: details?.description.orEmpty(),
            scores = scores,
            cast = castLine(details?.cast.orEmpty().map { it.name }),
        )
    }

    /** The director, or a series' creator. */
    private fun people(details: MetaDetails?): List<String> =
        details?.director.orEmpty().ifEmpty { details?.creator.orEmpty() }.take(1)

    /** "BRAD BIRD · 1999 · ANIMATION / FAMILY · 1H 26M · PG"; the parts it has, in that order. */
    fun credit(people: List<String>, year: String?, genres: List<String>, minutes: Int?, age: String?): String =
        listOfNotNull(
            people.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ").takeIf { it.isNotEmpty() },
            year?.takeIf { it.isNotBlank() },
            genres.map { it.trim() }.filter { it.isNotEmpty() }.take(GENRES).joinToString(" / ").takeIf { it.isNotEmpty() },
            minutes?.let { ShelfTime.length(it) },
            age?.trim()?.takeIf { it.isNotEmpty() },
        ).joinToString(" · ").uppercase()

    /** "S4 E1 · USS CALLISTER"; "S4 E1" without a title; empty without both numbers. */
    fun episodeLine(season: Int?, episode: Int?, title: String?): String {
        if (season == null || episode == null) return ""
        val name = title?.trim()?.takeIf { it.isNotEmpty() }
        return (if (name != null) "S$season E$episode · $name" else "S$season E$episode").uppercase()
    }

    private val yearPattern = Regex("""\b(\d{4})\b""")

    /** The first four-digit year of a release line ("1999", "2011–2019" gives 2011). */
    fun year(releaseInfo: String?): String? = releaseInfo?.let { yearPattern.find(it)?.groupValues?.get(1) }

    /** The IMDb score: the card's own, else the record's, else MDBList's; "8.1". */
    fun imdb(cardRating: String?, details: MetaDetails?): String? {
        val text = cardRating?.takeIf { it.isNotBlank() } ?: details?.imdbRating?.takeIf { it.isNotBlank() }
        val value = text?.trim()?.toDoubleOrNull() ?: rating(details, MdbListMetadataService.PROVIDER_IMDB)
        return value?.takeIf { it > 0.0 }?.let(::tenths)
    }

    private fun rating(details: MetaDetails?, source: String): Double? =
        details?.externalRatings?.firstOrNull { it.source == source }?.value?.takeIf { it > 0.0 }

    fun tenths(value: Double): String {
        val t = (value * 10).roundToInt()
        return "${t / 10}.${t % 10}"
    }

    fun percent(value: Double): String = "${value.roundToInt()}%"

    fun castLine(names: List<String>): String =
        names.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(CAST_NAMES).joinToString(" · ")
}

/** The mockup's pill: 64 high; the selected one filled with the ink, the others a 2 dp outline at 55%. */
@Composable
internal fun InfoPill(label: String, play: Boolean, focused: Boolean, ink: Color, onFilled: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(32.dp)
    val click by rememberUpdatedState(onClick)
    Row(
        Modifier
            .height(64.dp)
            .clip(shape)
            .background(if (focused) ink else Color.Transparent, shape)
            .border(2.dp, if (focused) ink else ink.copy(alpha = 0.55f), shape)
            .pointerInput(Unit) { detectTapGestures { click() } }
            .padding(horizontal = if (play) 34.dp else 30.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val color = if (focused) onFilled else ink
        if (play) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(
            label,
            fontSize = 21.sp,
            fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Normal,
            color = color,
            maxLines = 1,
        )
    }
}

/**
 * Info's four buttons on Nuvio's own actions, for the shelf home's call in HomeScreen:
 *  - Play: a film starts as the details page's Play does (its sources, then the player, resuming where it
 *    stopped) through [RemotePlayerHub.playEpisode]; Live TV and playlist cards open as OK does; a Continue
 *    Watching card plays as the classic home's Play does; a folder opens. A show plays the episode picked in
 *    Info's list (playEpisode below); only when its episodes cannot be listed does Play open its page.
 *  - Trailer: the title's best trailer (the heroes' choice, first season only) in the player, through the
 *    YouTube path the phone remote's Send to Nuvio uses.
 *  - More like this: the title's details page (its More like this rail).
 *  - Add to list: the poster menu's plain Add (the active library's default list); pressing "In your list" takes it out.
 */
@Composable
internal fun rememberShelfInfoActions(
    onPosterClick: ((MetaPreview) -> Unit)?,
    onContinueWatchingClick: ((ContinueWatchingItem) -> Unit)?,
    onContinueWatchingPlay: ((ContinueWatchingItem) -> Unit)?,
    onFolderClick: ((collectionId: String, folderId: String) -> Unit)?,
    onContinueWatchingSourceShortcut: ((ContinueWatchingItem) -> Unit)? = null,
    /** v3 phase 6: OK on a cast member in Info; HomeScreen's own onCastClick (the person page). */
    onCastClick: ((HeroCastMember) -> Unit)? = null,
): ShelfInfoActions {
    val library by LibraryRepository.uiState.collectAsStateWithLifecycle()
    // The same rule as the classic Continue watching card's hover button (continueWatchingSourceShortcutKind).
    val cwPreferences by com.nuvio.app.features.watchprogress.ContinueWatchingPreferencesRepository.uiState
        .collectAsStateWithLifecycle()
    val playerSettings by com.nuvio.app.features.player.PlayerSettingsRepository.uiState.collectAsStateWithLifecycle()
    val sourceShortcutClick by rememberUpdatedState(onContinueWatchingSourceShortcut)
    val scope = rememberCoroutineScope()
    val posterClick by rememberUpdatedState(onPosterClick)
    val cwClick by rememberUpdatedState(onContinueWatchingPlay ?: onContinueWatchingClick)
    val folderClick by rememberUpdatedState(onFolderClick)
    val castClick by rememberUpdatedState(onCastClick)

    fun previewOf(card: ShelfCard): MetaPreview? = when (card) {
        is ShelfCard.Meta -> card.item
        is ShelfCard.Progress -> card.item.let {
            MetaPreview(
                id = it.parentMetaId,
                type = it.parentMetaType,
                name = it.title,
                poster = it.poster,
                banner = it.background,
                logo = it.logo,
            )
        }
        is ShelfCard.Folder -> null
    }

    return ShelfInfoActions(
        openPerson = onCastClick?.let { { person -> castClick?.invoke(person) } },
        playEpisode = { card, episode -> playShowEpisode(card, episode, previewOf(card), cwClick) },
        sourceShortcut = onContinueWatchingSourceShortcut?.let {
            { card -> (card as? ShelfCard.Progress)?.let { sourceShortcutClick?.invoke(it.item) } }
        },
        sourceShortcutLabel = { card ->
            (card as? ShelfCard.Progress)?.let {
                ShelfInfoRules.sourceShortcutLabel(
                    com.nuvio.app.features.home.components.continueWatchingSourceShortcutKind(
                        item = it.item,
                        mode = cwPreferences.sourceShortcut,
                        reuseLastLinkEnabled = playerSettings.streamReuseLastLinkEnabled,
                    ),
                )
            }
        },
        play = { card ->
            when (card) {
                is ShelfCard.Meta -> {
                    val item = card.item
                    if (item.type == "movie" && ShelfInfoRules.detailsKey(card) != null) {
                        val saved = WatchProgressRepository.uiState.value.entries
                            .firstOrNull { it.videoId == item.id }
                            ?.takeUnless { it.isCompleted }
                        RemotePlayerHub.playEpisode(
                            RemoteEpisodePlay(
                                type = item.type,
                                videoId = item.id,
                                parentMetaId = item.id,
                                parentMetaType = item.type,
                                title = item.name,
                                logo = item.logo,
                                poster = item.poster,
                                background = item.banner,
                                seasonNumber = null,
                                episodeNumber = null,
                                episodeTitle = null,
                                episodeThumbnail = null,
                                pauseDescription = item.description,
                                resumePositionMs = saved?.lastPositionMs,
                            ),
                        )
                    } else {
                        posterClick?.invoke(item)
                    }
                }
                is ShelfCard.Progress -> cwClick?.invoke(card.item)
                is ShelfCard.Folder -> folderClick?.invoke(card.collectionId, card.folder.id)
            }
        },
        trailer = { card ->
            val key = ShelfInfoRules.detailsKey(card)
            if (key != null) {
                scope.launch {
                    val meta = try {
                        MetaDetailsRepository.peek(key.first, key.second)
                            ?: MetaDetailsRepository.fetchHeroSummary(type = key.first, id = key.second)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Throwable) {
                        null
                    }
                    val trailer = meta?.trailers
                        ?.filter { it.seasonNumber == null || it.seasonNumber == 1 }
                        ?.let(::rankHeroTrailers)
                        ?.firstOrNull()
                    val videoId = trailer?.key?.let(::youTubeVideoId)
                    if (videoId == null) {
                        NuvioToastController.show("No trailer for ${card.title()}")
                    } else {
                        RemotePlayerHub.openYouTube(RemoteYouTubeOpen(videoId, fromPhone = false))
                    }
                }
            }
        },
        moreLikeThis = { card -> previewOf(card)?.let { posterClick?.invoke(it) } },
        addToList = { card ->
            previewOf(card)?.let { LibraryRepository.toggleSaved(it.toLibraryItem(savedAtEpochMs = 0L)) }
        },
        inList = { card ->
            val key = ShelfInfoRules.detailsKey(card)
            key != null && library.contains(key.second, key.first)
        },
    )
}

/**
 * One episode of a show from Info. The Continue watching card's own episode plays as the card does (the classic
 * home's Play: its resume and source rules); any other episode starts as the film Play does, through
 * [RemotePlayerHub.playEpisode], resuming where it stopped.
 */
internal fun playShowEpisode(
    card: ShelfCard,
    episode: ShelfEpisode,
    preview: MetaPreview?,
    continueWatchingPlay: ((ContinueWatchingItem) -> Unit)?,
) {
    val own = (card as? ShelfCard.Progress)?.item
    if (own != null && continueWatchingPlay != null &&
        own.seasonNumber == episode.season && own.episodeNumber == episode.number
    ) {
        continueWatchingPlay(own)
        return
    }
    val key = ShelfInfoSeasonsRules.showKey(card) ?: return
    val saved = WatchProgressRepository.uiState.value.entries
        .filter {
            it.videoId == episode.videoId ||
                (it.parentMetaId == key.second && it.seasonNumber == episode.season && it.episodeNumber == episode.number)
        }
        .maxByOrNull { it.lastUpdatedEpochMs }
        ?.takeUnless { it.isEffectivelyCompleted }
    RemotePlayerHub.playEpisode(
        RemoteEpisodePlay(
            type = key.first,
            videoId = episode.videoId,
            parentMetaId = key.second,
            parentMetaType = key.first,
            title = preview?.name ?: card.title(),
            logo = preview?.logo,
            poster = preview?.poster,
            background = preview?.banner,
            seasonNumber = episode.season,
            episodeNumber = episode.number,
            episodeTitle = episode.title.ifEmpty { null },
            episodeThumbnail = episode.thumbnail,
            pauseDescription = episode.overview,
            resumePositionMs = saved?.lastPositionMs?.takeIf { it > 0L },
        ),
    )
}

/** A trailer's YouTube id: the key itself, or the v= of a watch link, or the last part of a youtu.be link. */
internal fun youTubeVideoId(key: String): String? {
    val k = key.trim()
    if (k.isEmpty()) return null
    if (!k.startsWith("http://") && !k.startsWith("https://")) return k
    Regex("""[?&]v=([A-Za-z0-9_-]{6,})""").find(k)?.let { return it.groupValues[1] }
    Regex("""youtu\.be/([A-Za-z0-9_-]{6,})""").find(k)?.let { return it.groupValues[1] }
    Regex("""/(?:embed|shorts)/([A-Za-z0-9_-]{6,})""").find(k)?.let { return it.groupValues[1] }
    return null
}
