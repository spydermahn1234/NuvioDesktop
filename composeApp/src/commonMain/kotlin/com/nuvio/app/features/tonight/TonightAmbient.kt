package com.nuvio.app.features.tonight

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlinx.coroutines.delay
import kotlin.math.max

/*
 * fork:tonight - the launcher's colour (user, Nov 12): the screen behind is a wash of the chosen tile's colours, like
 * the Home hero's ambient background but made of colour only, and the chosen tile glows all round in its own
 * backdrop's colour (a green backdrop glows green) instead of a bright border. Written so other screens can use the
 * glow as a highlight too.
 */

/** Each backdrop's main colours, most present first; kept for the session. Empty = looked, nothing usable. */
private val BackdropColours = mutableStateMapOf<String, List<Color>>()
/** The main colours of each of [urls], filled in as they are read (a small copy of each picture is enough). */
@Composable
internal fun rememberBackdropColours(urls: Collection<String>): Map<String, List<Color>> {
    val context = coil3.compose.LocalPlatformContext.current
    for (url in urls) androidx.compose.runtime.key(url) {
        LaunchedEffect(url) {
            if (url in BackdropColours) return@LaunchedEffect
            // Give the visible NuvioAsyncImage a brief head start so it gets full priority on the
            // network/disk cache and can supply its decoded image via [recordBackdropColours]
            // without triggering a duplicate fetch for the same URL.
            delay(150)
            if (url in BackdropColours) return@LaunchedEffect
            val image = runCatching {
                (
                    coil3.SingletonImageLoader.get(context).execute(
                        coil3.request.ImageRequest.Builder(context).data(url).size(320, 180).build(),
                    ) as? coil3.request.SuccessResult
                    )?.image
            }.getOrNull()
            if (url !in BackdropColours) {
                BackdropColours[url] = image?.let {
                    runCatching { com.nuvio.app.features.home.extractHeroPaletteColors(it, count = 3) }.getOrNull()
                }.orEmpty()
            }
        }
    }
    return BackdropColours
}

/** The main colours of one picture, or null until read (or when it has none worth using). */
@Composable
internal fun rememberColoursOf(url: String?): List<Color>? {
    val known = rememberBackdropColours(listOfNotNull(url))
    return url?.let { known[it] }?.takeIf { it.isNotEmpty() }
}

/** The glow for a picture: its main colour, lifted (glowColourOf), or [fallback] until it is read. */
@Composable
internal fun rememberGlowOf(url: String?, fallback: Color): Color =
    rememberColoursOf(url)?.first()?.let(::glowColourOf) ?: fallback

/**
 * A colour bright enough to glow: the backdrop's own hue, lifted so a dark picture still lights the space around it,
 * and a grey one stays a soft white rather than turning muddy.
 */
internal fun glowColourOf(colour: Color): Color {
    val r = colour.red
    val g = colour.green
    val b = colour.blue
    val top = max(r, max(g, b))
    if (top <= 0.01f) return Color(0xFFDDE3F0)
    val lift = (0.92f / top).coerceAtMost(4f)
    val bright = Color((r * lift).coerceIn(0f, 1f), (g * lift).coerceIn(0f, 1f), (b * lift).coerceIn(0f, 1f))
    // Keep a little white in it so the glow reads as light, not paint.
    return lerp(bright, Color.White, 0.12f)
}
