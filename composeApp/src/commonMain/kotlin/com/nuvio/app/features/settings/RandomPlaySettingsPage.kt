package com.nuvio.app.features.settings

import androidx.compose.foundation.lazy.LazyListScope

/** The page kept its name in the code (saved favourites and links go by it); Random Play itself gave way to What to watch. */
internal fun LazyListScope.randomPlaySettingsContent(isTablet: Boolean) {
    tonightSettingsContent(isTablet) // fork:tonight
}
