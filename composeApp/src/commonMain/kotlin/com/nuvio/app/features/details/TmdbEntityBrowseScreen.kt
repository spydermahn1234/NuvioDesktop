package com.nuvio.app.features.details

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import com.nuvio.app.features.home.HeroDiscoveryBadgeTarget
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.stableKey
import com.nuvio.app.features.tmdb.TmdbEntityKind
import com.nuvio.app.features.tmdb.TmdbEntityRail
import com.nuvio.app.features.tmdb.TmdbEntityRailPageResult
import com.nuvio.app.features.tmdb.TmdbMetadataService
import kotlinx.coroutines.launch

private sealed interface RailBrowseUiState {
    data object Loading : RailBrowseUiState
    data class Error(val message: String) : RailBrowseUiState
    data class Success(val rails: List<TmdbEntityRail>) : RailBrowseUiState
}

/** The production-company / network browse opened from a details-page logo. */
@Composable
fun TmdbEntityBrowseScreen(
    entityKind: TmdbEntityKind,
    entityId: Int,
    entityName: String,
    sourceType: String,
    onBack: () -> Unit,
    onOpenMeta: (MetaPreview) -> Unit,
    onPosterLongClick: ((MetaPreview) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    // The header name TMDB returns can differ from the name the logo carried; keep whichever the
    // fetch settled on so the rail titles and the load-failed message agree.
    var resolvedName by remember(entityKind, entityId) { mutableStateOf(entityName) }
    TmdbRailBrowseScreen(
        key = "${entityKind.routeValue}:$entityId",
        name = resolvedName,
        loadRails = {
            TmdbMetadataService.fetchEntityBrowse(
                entityKind = entityKind,
                entityId = entityId,
                sourceType = sourceType,
                fallbackName = entityName,
            )?.also { resolvedName = it.header.name }?.rails
        },
        loadNextPage = { rail ->
            TmdbMetadataService.fetchNextEntityRailPage(
                entityKind = entityKind,
                entityId = entityId,
                rail = rail,
            )
        },
        onBack = onBack,
        onOpenMeta = onOpenMeta,
        onPosterLongClick = onPosterLongClick,
        modifier = modifier,
    )
}

/** The browse opened by clicking a hero discovery badge — see [HeroDiscoveryBadgeTarget]. */
@Composable
fun HeroBadgeBrowseScreen(
    target: HeroDiscoveryBadgeTarget,
    title: String,
    sourceType: String,
    onBack: () -> Unit,
    onOpenMeta: (MetaPreview) -> Unit,
    onPosterLongClick: ((MetaPreview) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    TmdbRailBrowseScreen(
        key = "badge:$target",
        name = title,
        loadRails = { TmdbMetadataService.fetchBadgeBrowse(target = target, sourceType = sourceType) },
        loadNextPage = { rail -> TmdbMetadataService.fetchNextBadgeRailPage(target = target, rail = rail) },
        onBack = onBack,
        onOpenMeta = onOpenMeta,
        onPosterLongClick = onPosterLongClick,
        modifier = modifier,
    )
}

/**
 * A full-screen set of paginated TMDB rails with a back button: the shell shared by the
 * company/network browse and the hero badge browse. Callers supply the two fetches; everything
 * else — load state, retry, per-rail paging, the Home-style catalog rendering — is the same.
 *
 * [loadRails] returns null when the source is unavailable (no TMDB key) and an empty list when
 * it answered with nothing; both show the error state, since a badge browse with no rails is
 * indistinguishable from a failed one to the viewer.
 */
@Composable
internal fun TmdbRailBrowseScreen(
    key: String,
    name: String,
    loadRails: suspend () -> List<TmdbEntityRail>?,
    loadNextPage: suspend (TmdbEntityRail) -> TmdbEntityRailPageResult,
    onBack: () -> Unit,
    onOpenMeta: (MetaPreview) -> Unit,
    onPosterLongClick: ((MetaPreview) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var uiState by remember(key) { mutableStateOf<RailBrowseUiState>(RailBrowseUiState.Loading) }
    val loadFailedMessage = stringResource(Res.string.details_browse_load_failed, name)
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(key) {
        uiState = RailBrowseUiState.Loading
        val rails = loadRails()
        uiState = if (!rails.isNullOrEmpty()) {
            RailBrowseUiState.Success(rails)
        } else {
            RailBrowseUiState.Error(loadFailedMessage)
        }
    }

    // fork:fanart-look - the rails as rows of the look's own page (FanartRowsPage.kt).
    val keyOf = com.nuvio.app.features.home.fanart.FanartPageRules::railKey
    fun more(section: HomeCatalogSection) {
        val current = (uiState as? RailBrowseUiState.Success)?.rails
            ?: return
        val railIndex = current.indexOfFirst { keyOf(it) == section.key }
        val rail = current.getOrNull(railIndex)
            ?: return
        if (rail.isLoading || !rail.hasMore) return

        uiState = RailBrowseUiState.Success(
            current.toMutableList().also { rails ->
                rails[railIndex] = rail.copy(isLoading = true)
            },
        )
        coroutineScope.launch {
            val page = loadNextPage(rail)
            val latest = (uiState as? RailBrowseUiState.Success)?.rails
                ?: return@launch
            val latestIndex = latest.indexOfFirst { keyOf(it) == section.key }
            val latestRail = latest.getOrNull(latestIndex) ?: return@launch
            val mergedItems = (latestRail.items + page.items)
                .distinctBy(MetaPreview::stableKey)
            uiState = RailBrowseUiState.Success(
                latest.toMutableList().also { rails ->
                    rails[latestIndex] = latestRail.copy(
                        items = mergedItems,
                        currentPage = rail.currentPage + 1,
                        hasMore = page.hasMore,
                        isLoading = false,
                    )
                },
            )
        }
    }

    val rails = (uiState as? RailBrowseUiState.Success)?.rails.orEmpty()
    com.nuvio.app.features.home.fanart.FanartRowsPage(
        key = key,
        title = name,
        rows = remember(rails) { com.nuvio.app.features.home.fanart.FanartPageRules.rails(rails) },
        note = (uiState as? RailBrowseUiState.Error)?.message ?: "Loading",
        onBack = onBack,
        onPosterClick = onOpenMeta,
        onPosterLongClick = onPosterLongClick,
        modifier = modifier,
        onLoadMore = { more(it) },
    )
}
