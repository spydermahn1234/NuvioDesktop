package com.nuvio.app.features.settings

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.nuvio.app.core.ui.nuvio
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_settings_page_stream_scoring
import nuvio.composeapp.generated.resources.settings_stream_scoring_enabled_desc
import nuvio.composeapp.generated.resources.settings_stream_scoring_enabled_title
import org.jetbrains.compose.resources.stringResource

internal fun LazyListScope.streamsSettingsContent(
    isTablet: Boolean,
    onOpenStreamScoring: () -> Unit = {},
) {
    item {
        SettingsSection(
            title = stringResource(Res.string.settings_stream_scoring_enabled_title),
            isTablet = isTablet,
        ) {
            SettingsGroup(isTablet = isTablet) {
                SettingsNavigationRow(
                    title = stringResource(Res.string.compose_settings_page_stream_scoring),
                    description = stringResource(Res.string.settings_stream_scoring_enabled_desc),
                    isTablet = isTablet,
                    onClick = onOpenStreamScoring,
                )
            }
        }
    }
}
