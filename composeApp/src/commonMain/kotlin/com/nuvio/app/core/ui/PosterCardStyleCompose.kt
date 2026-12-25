package com.nuvio.app.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState

@Composable
internal fun rememberPosterCardStyleUiState(): PosterCardStyleUiState {
    PosterCardStyleRepository.ensureLoaded()
    val uiState by PosterCardStyleRepository.uiState.collectAsState()
    return uiState
}

internal fun effectiveHomePosterCardStyle(
    base: PosterCardStyleUiState,
    tvModeEnabled: Boolean,
    isCollectionsSurface: Boolean = false,
): PosterCardStyleUiState {
    var style = base
    if (tvModeEnabled) style = style.copy(hideLabelsEnabled = true)
    if (isCollectionsSurface && style.catalogLandscapeModeEnabled && style.collectionsPortraitPostersEnabled) {
        style = style.copy(catalogLandscapeModeEnabled = false)
    }
    return style
}
