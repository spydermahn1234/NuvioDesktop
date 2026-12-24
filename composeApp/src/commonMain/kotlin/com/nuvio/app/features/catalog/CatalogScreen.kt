package com.nuvio.app.features.catalog

import com.nuvio.app.core.ui.nuvio
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.key
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.network.NetworkCondition
import com.nuvio.app.core.network.NetworkStatusRepository
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import kotlinx.coroutines.flow.filter
import nuvio.composeapp.generated.resources.*

@Composable
fun CatalogScreen(
    entryKey: String,
    title: String,
    subtitle: String,
    target: CatalogTarget,
    onBack: () -> Unit,
    onPosterClick: ((MetaPreview) -> Unit)? = null,
    onPosterLongClick: ((MetaPreview) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    // Discover's TMDB browser (row 1) opened out: the page shows the browser itself, live,
    // and pages on through it, rather than the copy of what row 1 had loaded.
    val discoverBrowser = target is CatalogTarget.DiscoverRow &&
        target.rowKey == com.nuvio.app.features.home.DISCOVER_BROWSER_ROW_KEY
    val catalogState by CatalogRepository.uiState.collectAsStateWithLifecycle()
    val discoverState by com.nuvio.app.features.search.SearchRepository.discoverUiState.collectAsStateWithLifecycle()
    val uiState = if (discoverBrowser) {
        CatalogUiState(
            items = discoverState.items,
            isLoading = discoverState.isLoading,
            nextSkip = discoverState.nextSkip,
            errorMessage = discoverState.errorMessage,
        )
    } else {
        catalogState
    }
    fun loadMore() {
        if (discoverBrowser) com.nuvio.app.features.search.SearchRepository.loadMoreDiscover() else CatalogRepository.loadMore()
    }
    val homeCatalogSettingsUiState by HomeCatalogSettingsRepository.uiState.collectAsStateWithLifecycle()
    val networkStatusUiState by NetworkStatusRepository.uiState.collectAsStateWithLifecycle()
    var observedOfflineState by remember { mutableStateOf(false) }

    LaunchedEffect(target, homeCatalogSettingsUiState.hideUnreleasedContent, homeCatalogSettingsUiState.hideWatchedContent) {
        if (discoverBrowser) return@LaunchedEffect
        CatalogRepository.load(
            target = target,
        )
    }

    LaunchedEffect(networkStatusUiState.condition, target) {
        when (networkStatusUiState.condition) {
            NetworkCondition.NoInternet,
            NetworkCondition.ServersUnreachable,
            -> {
                observedOfflineState = true
            }

            NetworkCondition.Online -> {
                if (!observedOfflineState) return@LaunchedEffect
                observedOfflineState = false
                if (!discoverBrowser) CatalogRepository.load(
                    target = target,
                    force = true,
                )
            }

            NetworkCondition.Unknown,
            NetworkCondition.Checking,
            -> Unit
        }
    }

    // fork:fanart-look - one long row of the look's own page (FanartRowsPage.kt).
    com.nuvio.app.features.home.fanart.FanartRowsPage(
        key = "catalog:$entryKey",
        title = title,
        rows = remember(uiState) {
            listOf(com.nuvio.app.features.home.fanart.FanartPageRules.row("all", subtitle.ifBlank { "All" }, uiState.items, uiState.nextSkip, uiState.isLoading))
                .filter { it.items.isNotEmpty() }
        },
        note = when {
            uiState.isLoading -> "Loading"
            uiState.errorMessage != null -> uiState.errorMessage
            else -> "Nothing here"
        }.orEmpty(),
        onBack = onBack,
        onPosterClick = { onPosterClick?.invoke(it) },
        onPosterLongClick = onPosterLongClick,
        modifier = modifier,
        onLoadMore = { loadMore() },
    )
}
