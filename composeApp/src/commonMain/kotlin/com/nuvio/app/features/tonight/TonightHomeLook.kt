package com.nuvio.app.features.tonight

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import com.nuvio.app.features.home.shelves.ShelfClock
import kotlinx.coroutines.delay
import com.nuvio.app.core.ui.smoothBorder as coreSmoothBorder

// fork:home-style tonight - the mode screens (Three Questions, Knockout, The Map, Ends By, Channel Flick, Coin Toss,
// The Pile) in the home screen's look (mockup "Nuvio home-style screens", row "What to watch: the other modes",
// Dec 17 2026). Each screen keeps its own logic and layout; with the Shelf home on, TonightHost provides
// [LocalTonightHome] and the shared pieces read it: square corners in place of the rounded glass (the two Modifier
// functions below stand in for the core ones inside this package), no coloured wash or glow, plain capital words in
// place of the glass pills, the key hints as one capital line, and [HomeModeHeader] at the top of each screen.

/** True while Tonight is drawn in the home look (the Shelf home is on). */
internal val LocalTonightHome = staticCompositionLocalOf { false }

/** The core anti-aliased border; square in the home look. */
internal fun Modifier.smoothBorder(width: Dp, color: Color, shape: Shape): Modifier = composed {
    coreSmoothBorder(width, color, if (LocalTonightHome.current) RectangleShape else shape)
}

internal fun Modifier.smoothBorder(border: BorderStroke, shape: Shape): Modifier = composed {
    coreSmoothBorder(border, if (LocalTonightHome.current) RectangleShape else shape)
}

internal fun Modifier.smoothBorder(width: Dp, brush: Brush, shape: Shape): Modifier = composed {
    coreSmoothBorder(width, brush, if (LocalTonightHome.current) RectangleShape else shape)
}

/** Height of [HomeModeHeader]: the shared home frame's header. */
internal val HomeModeHeaderHeight = com.nuvio.app.core.ui.HomeFrame.HeaderHeight
