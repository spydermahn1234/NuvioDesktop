package com.nuvio.app.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.em

// fork:home-style menus - menus, dialogs and messages in the home screen's look (mockup "Nuvio
// home-style screens", Menus, dialogs and messages, Dec 17 2026): square black panels with a white
// line on top, light type, white instead of the accent, and no rounded corners or glass.

/** The home style's colours, shared by the dialogs, menus and messages. */
object HomeStyle {
    val Ink = Color.White
    val Soft = Color.White.copy(alpha = 0.78f)
    val Dim = Color.White.copy(alpha = 0.6f)
    val Rule = Color.White.copy(alpha = 0.14f)
    val Focus = Color.White.copy(alpha = 0.10f)

    /**
     * True black, not a near-black grey: on the HTPC's VRR OLED, large near-black greys flicker when
     * hover redraws make the frame rate uneven (see StreamPickerFrame), and a switched-off pixel cannot.
     */
    val Panel = Color.Black

    /** The letter spacing of the home screen's capital labels. */
    val CapsSpacing = 0.28.em
}

/**
 * fork:fanart-look - pixels to one unit of the fan-art look's page (1920 wide) on a Settings page drawn in it, where the
 * shared settings rows draw themselves in the look; 0 everywhere else, dialogs over such a page included.
 */
val LocalFanartUnit = androidx.compose.runtime.staticCompositionLocalOf { 0f }

/** The app's own type and colours, for a dialog over such a page: the page's are larger and lighter. */
internal class FanartPlain(val typography: androidx.compose.material3.Typography, val tokens: NuvioThemeTokens, val scheme: androidx.compose.material3.ColorScheme)

internal val LocalFanartPlain = androidx.compose.runtime.staticCompositionLocalOf<FanartPlain?> { null }

/** [content] as it is anywhere else in the app, also when it is opened from a Settings page in the fan-art look. */
@androidx.compose.runtime.Composable
internal fun FanartPlainContent(content: @androidx.compose.runtime.Composable () -> Unit) {
    val plain = LocalFanartPlain.current
    if (plain == null) {
        content()
        return
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalFanartUnit provides 0f, LocalFanartPlain provides null, LocalNuvioThemeTokens provides plain.tokens) {
        MaterialTheme(colorScheme = plain.scheme, typography = plain.typography, shapes = MaterialTheme.shapes, content = content)
    }
}

/**
 * Inside a home-style dialog: the accent becomes white, so Material buttons, switches and text buttons
 * in the dialog draw white (a filled button white with black text) as the home screen does, and button
 * labels get a little letter spacing. The app's accent tokens are white there too.
 */
@Composable
fun HomeDialogTheme(content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    // The app's own tokens too, so custom controls that paint the accent directly (NuvioPrimaryButton,
    // selected rows, focus rings) are white inside a dialog as well. The danger colour is kept.
    val tokens = MaterialTheme.nuvio
    val homeTokens = tokens.copy(
        colors = tokens.colors.copy(
            accent = Color.White,
            accentStrong = Color.White,
            accentFill = androidx.compose.ui.graphics.SolidColor(Color.White),
            accentGradientEnd = null,
            onAccent = Color.Black,
            selectionTextFallback = Color.Black,
            focusRing = Color.White,
            borderFocus = Color.White,
            borderSelected = Color.White,
            surfaceDialog = HomeStyle.Panel,
            surfacePopover = HomeStyle.Panel,
        ),
    )
    androidx.compose.runtime.CompositionLocalProvider(LocalNuvioThemeTokens provides homeTokens) {
    MaterialTheme(
        colorScheme = scheme.copy(
            primary = Color.White,
            onPrimary = Color.Black,
            primaryContainer = Color.White.copy(alpha = 0.16f),
            onPrimaryContainer = Color.White,
        ),
        typography = type.copy(
            labelLarge = type.labelLarge.copy(letterSpacing = 0.12.em),
        ),
        shapes = MaterialTheme.shapes,
        content = content,
    )
    }
}
