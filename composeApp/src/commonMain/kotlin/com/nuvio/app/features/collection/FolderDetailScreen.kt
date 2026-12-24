package com.nuvio.app.features.collection

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.key
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.home.MetaPreview
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.collections_folder_empty_items
import nuvio.composeapp.generated.resources.collections_folder_not_found
import org.jetbrains.compose.resources.stringResource

/** A folder of a collection: its sources as rows (FanartRowsPage.kt draws them). */
@Composable
fun FolderDetailScreen(
    entryKey: String,
    onBack: () -> Unit,
    onPosterClick: (MetaPreview) -> Unit,
    onPosterLongClick: ((MetaPreview) -> Unit)? = null,
) {
    val uiState by FolderDetailRepository.uiState.collectAsState()
    val folder = uiState.folder
    val publishedSections = remember(uiState.tabs, uiState.rowOrderHoldExpired) {
        FolderDetailRepository.getCatalogSectionsForRows()
    }
    // fork:fanart-look - the folder's sources as the rows of the look's own page (FanartRowsPage.kt).
    val busy = uiState.isLoading || uiState.tabs.any { it.isLoading }
    com.nuvio.app.features.home.fanart.FanartRowsPage(
        key = "folder:$entryKey",
        title = folder?.title?.ifBlank { null } ?: uiState.collectionTitle,
        rows = remember(publishedSections) { com.nuvio.app.features.home.fanart.FanartPageRules.folder(publishedSections) },
        note = when {
            busy -> "Loading"
            folder == null -> stringResource(Res.string.collections_folder_not_found)
            else -> stringResource(Res.string.collections_folder_empty_items)
        },
        onBack = onBack,
        onPosterClick = onPosterClick,
        onPosterLongClick = onPosterLongClick,
        onLoadMore = { FolderDetailRepository.loadMoreCatalogRow(it) },
    )
}
