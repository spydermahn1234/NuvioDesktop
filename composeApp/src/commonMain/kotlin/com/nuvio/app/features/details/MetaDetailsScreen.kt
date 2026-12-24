package com.nuvio.app.features.details

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.type
import com.nuvio.app.features.librarypvr.MonitorTarget
import com.nuvio.app.features.home.HeroDiscoveryFact
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.themesong.DetailsThemeSong // fork:themesong
import nuvio.composeapp.generated.resources.*

/**
 * A title's page (FanartDetails.kt draws it). [autoPlayOnLoad]: it was opened to play, by What to watch or the phone: Play is
 * pressed as soon as the title is known, once, and [onAutoPlayOnLoadConsumed] says so.
 */
@Composable
fun MetaDetailsScreen(
    type: String,
    id: String,
    onBack: () -> Unit,
    onPlay: ((type: String, videoId: String, parentMetaId: String, parentMetaType: String, title: String, logo: String?, poster: String?, background: String?, seasonNumber: Int?, episodeNumber: Int?, episodeTitle: String?, episodeThumbnail: String?, pauseDescription: String?, resumePositionMs: Long?) -> Unit)? = null,
    onPlayRandomEpisode: ((type: String, videoId: String, parentMetaId: String, parentMetaType: String, title: String, logo: String?, poster: String?, background: String?, seasonNumber: Int?, episodeNumber: Int?, episodeTitle: String?, episodeThumbnail: String?, pauseDescription: String?) -> Unit)? = null,
    onOpenMeta: ((MetaPreview) -> Unit)? = null,
    onCompanyClick: ((MetaCompany, String) -> Unit)? = null,
    onBadgeClick: ((HeroDiscoveryFact) -> Unit)? = null,
    autoPlayOnLoad: Boolean = false,
    onAutoPlayOnLoadConsumed: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    com.nuvio.app.features.details.fanart.FanartDetailsScreen(
        type, id, onBack, onPlay, onPlayRandomEpisode, onOpenMeta, modifier, onCompanyClick, onBadgeClick, autoPlayOnLoad, onAutoPlayOnLoadConsumed,
    )
}

internal fun MetaVideo.streamVideoIdForPlayback(parentMetaId: String, playbackVideoId: String): String {
    val rawId = id.trim()
    return if (parentMetaId.isNativeAnimeMetaId() && rawId.isBareNumericId()) {
        playbackVideoId
    } else {
        rawId.takeIf { it.isNotBlank() } ?: playbackVideoId
    }
}

private fun String.isNativeAnimeMetaId(): Boolean =
    startsWith("kitsu:", ignoreCase = true) ||
        startsWith("mal:", ignoreCase = true) ||
        startsWith("myanimelist:", ignoreCase = true) ||
        startsWith("al:", ignoreCase = true) ||
        startsWith("anilist:", ignoreCase = true) ||
        startsWith("anidb:", ignoreCase = true) ||
        startsWith("simkl:", ignoreCase = true)

internal fun String.isBareNumericId(): Boolean =
    isNotBlank() && all(Char::isDigit)

/** Builds a library-monitor target from the meta's stremio id + type (year parsed from releaseInfo). */
internal fun MetaDetails.toMonitorTarget(): MonitorTarget {
    val imdb = id.takeIf { it.startsWith("tt") }
    val tmdb = tmdbId ?: id.removePrefix("tmdb:").toIntOrNull().takeIf { id.startsWith("tmdb:") }
    val kitsu = id.removePrefix("kitsu:").toIntOrNull().takeIf { id.startsWith("kitsu:") }
    val mal = id.removePrefix("mal:").toIntOrNull().takeIf { id.startsWith("mal:") }
    val parsedYear = Regex("(19|20)\\d{2}").find(releaseInfo.orEmpty())?.value?.toIntOrNull()
    return MonitorTarget(
        contentId = id,
        contentType = if (type.equals("movie", ignoreCase = true)) "movie" else "series",
        tmdbId = tmdb,
        imdbId = imdb,
        kitsuId = kitsu,
        malId = mal,
        isAnime = type.equals("anime", ignoreCase = true) || kitsu != null || mal != null,
        title = name,
        year = parsedYear,
        poster = poster,
        background = background,
    )
}
