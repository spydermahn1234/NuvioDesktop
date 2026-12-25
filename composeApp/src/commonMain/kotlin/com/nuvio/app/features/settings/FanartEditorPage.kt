package com.nuvio.app.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.FanartAnswers
import com.nuvio.app.core.ui.HomeDialogTheme
import com.nuvio.app.core.ui.LocalFanartDialog
import com.nuvio.app.core.ui.arrowFocusDirection
import com.nuvio.app.core.ui.moveFanartFocus
import com.nuvio.app.core.ui.requestFocusLogged
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import kotlinx.coroutines.delay

/** The shared rows bring this at their left; words of a page's own take it too, so that all begin on one line. */
internal val EditorInset = 16.dp

/**
 * fork:fanart-look - a page for changing something you keep (a collection, a playlist): a Settings page of the look, with what
 * can be done as words at its top. [crumbs]: where we are; the ones before the last go back.
 */
@Composable
internal fun FanartEditorPage(
    crumbs: List<String>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    answers: @Composable () -> Unit,
    content: LazyListScope.() -> Unit,
) {
    val focus = LocalFocusManager.current
    val root = remember { FocusRequester() }
    val holds = remember { booleanArrayOf(false) }
    // The rows arrive over a few frames; the keys begin at the top, unless a row took them.
    LaunchedEffect(crumbs.last()) {
        FanartSettingsFocus.take(Unit, null)
        FanartSettingsFocus.leave(Unit)
        repeat(10) {
            delay(60)
            if (holds[0] || root.requestFocusLogged()) return@LaunchedEffect
        }
    }
    HomeDialogTheme {
        BoxWithConstraints(modifier.fillMaxSize().background(FanartInk.Dark)) {
            FanartSettingsPageLook(constraints.maxWidth / 1920f) {
                CompositionLocalProvider(LocalFanartDialog provides true, LocalFanartFont provides fanartFontFamily(), LocalContentColor provides FanartInk.Light) {
                    LazyColumn(
                        state = rememberLazyListState(),
                        modifier = Modifier
                            .onKeyEvent { event ->
                                val way = arrowFocusDirection(event) ?: return@onKeyEvent false
                                focus.moveFanartFocus(way)
                                true
                            }
                            .onFocusChanged { holds[0] = it.hasFocus }
                            .focusRequester(root)
                            .focusGroup()
                            .fanartSettingsWindow()
                            .fillMaxSize()
                            // An open list of choices takes the page's place.
                            .graphicsLayer { alpha = if (FanartSettingsMemory.choosing) 0f else 1f },
                        contentPadding = FanartSettingsPadding,
                        verticalArrangement = Arrangement.spacedBy(SettingsSectionGap),
                    ) {
                        item(key = "answers") { FanartAnswers(Modifier.padding(start = EditorInset, bottom = 12.dp), content = answers) }
                        content()
                    }
                    Box(Modifier.fillMaxSize()) { FanartSettingsFrame(crumbs, onCrumb = { if (it < crumbs.lastIndex) onBack() }) }
                }
            }
        }
    }
}
