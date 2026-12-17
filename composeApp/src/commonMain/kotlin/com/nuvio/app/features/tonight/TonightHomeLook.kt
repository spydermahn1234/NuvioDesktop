package com.nuvio.app.features.tonight

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.layout.ContentScale
import com.nuvio.app.core.ui.NuvioAsyncImage
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.HomeStyle
import com.nuvio.app.features.home.shelves.ShelfClock
import kotlinx.coroutines.delay
import com.nuvio.app.core.ui.smoothBorder as coreSmoothBorder
import com.nuvio.app.core.ui.smoothRoundClip as coreSmoothRoundClip

// fork:home-style tonight - the mode screens (Three Questions, Knockout, The Map, Ends By, Channel Flick, Coin Toss,
// The Pile) in the home screen's look (mockup "Nuvio home-style screens", row "What to watch: the other modes",
// Dec 17 2026). Each screen keeps its own logic and layout; with the Shelf home on, TonightHost provides
// [LocalTonightHome] and the shared pieces read it: square corners in place of the rounded glass (the two Modifier
// functions below stand in for the core ones inside this package), no coloured wash or glow, plain capital words in
// place of the glass pills, the key hints as one capital line, and [HomeModeHeader] at the top of each screen.

/** True while Tonight is drawn in the home look (the Shelf home is on). */
internal val LocalTonightHome = staticCompositionLocalOf { false }

/** The core rounded clip, or a plain square one in the home look. */
internal fun Modifier.smoothRoundClip(cornerRadius: Dp): Modifier = composed {
    if (LocalTonightHome.current) clipToBounds() else coreSmoothRoundClip(cornerRadius)
}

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

/** Capital words with the home screen's spacing. */
@Composable
internal fun TonightHomeCaps(text: String, color: Color, size: TextUnit, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        fontSize = size,
        letterSpacing = HomeStyle.CapsSpacing,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** A white line under a lit word. */
internal fun Modifier.homeUnderline(on: Boolean): Modifier = drawBehind {
    if (!on) return@drawBehind
    val line = 2.dp.toPx()
    drawRect(Color.White, topLeft = Offset(0f, size.height - line), size = Size(size.width, line))
}

@Composable
private fun rememberTonightNowMinute(): Int {
    var nowMinute by remember { mutableIntStateOf(TonightClock.now().minuteOfDay) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000)
            nowMinute = TonightClock.now().minuteOfDay
        }
    }
    return nowMinute
}

/** Height of [HomeModeHeader]: the crumb row 52, the title 12 + 64, its line 6 + 24. */
internal val HomeModeHeaderHeight = 158.dp

/**
 * The top of a mode screen in the home look: HOME / WHAT TO WATCH / [mode] and the clock, the screen's [title] in
 * large heavy type, and [line] in spaced capitals. Fixed height whatever it holds.
 */
@Composable
internal fun HomeModeHeader(mode: String, title: String, line: String, modifier: Modifier = Modifier) {
    val nowMinute = rememberTonightNowMinute()
    Column(modifier = modifier.fillMaxWidth().height(HomeModeHeaderHeight)) {
        Row(modifier = Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                TonightHomeCaps("Home", HomeStyle.Soft, 17.sp)
                Text("/", fontSize = 17.sp, color = HomeStyle.Dim)
                TonightHomeCaps("What to watch", HomeStyle.Soft, 17.sp)
                Text("/", fontSize = 17.sp, color = HomeStyle.Dim)
                TonightHomeCaps(mode, HomeStyle.Ink, 17.sp)
            }
            ShelfClock(nowMinute = nowMinute, hourSize = 44, minuteSize = 34, color = HomeStyle.Ink)
        }
        Text(
            text = title,
            fontSize = 52.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.02).em,
            color = HomeStyle.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 12.dp).height(64.dp),
        )
        TonightHomeCaps(line, HomeStyle.Soft, 16.sp, Modifier.padding(top = 6.dp).height(24.dp))
    }
}

/** The background of every Tonight screen in the home look: true black, lifting a little to the right. */
internal val TonightHomeBackground = Brush.horizontalGradient(
    0f to Color.Black,
    1f to Color(0xFF0A0C10),
)

/** A wide picture in the home look, with the white line under it while [lit] (transparent otherwise, so nothing moves). */
@Composable
internal fun HomeWidePicture(
    url: String?,
    height: Dp,
    lit: Boolean,
    modifier: Modifier = Modifier,
    emptyText: String = "",
) {
    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .background(Color.White.copy(alpha = 0.05f)),
        ) {
            if (url != null) {
                NuvioAsyncImage(
                    model = url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (emptyText.isNotEmpty()) {
                Text(
                    emptyText,
                    color = HomeStyle.Soft,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Light,
                    modifier = Modifier.align(Alignment.CenterStart).padding(24.dp),
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(3.dp).background(if (lit) Color.White else Color.Transparent))
    }
}

/** A thin white bar filled to [fraction], on a faint track. */
@Composable
internal fun HomeBar(fraction: Float, modifier: Modifier = Modifier, height: Dp = 3.dp) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .drawBehind {
                drawRect(Color.White.copy(alpha = 0.2f))
                drawRect(Color.White, size = Size(size.width * fraction.coerceIn(0f, 1f), size.height))
            },
    )
}
