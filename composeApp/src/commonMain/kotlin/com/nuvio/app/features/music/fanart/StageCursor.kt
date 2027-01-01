// FORK UI (Spyder): the fullscreen Stage's pointer, independent of the playback controls.
package com.nuvio.app.features.music.fanart

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Desktop implementations can hide the pointer locally; touch platforms need no cursor treatment. */
@Composable
internal expect fun rememberStageCursorModifier(enabled: Boolean): Modifier
