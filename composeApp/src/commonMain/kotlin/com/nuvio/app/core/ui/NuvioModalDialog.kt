package com.nuvio.app.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties

/**
 * The house dialog panel: rounded, softly lit from above, with a hairline edge and a real shadow.
 *
 * This is the drop-in replacement for the flat `Surface(shape = RoundedCornerShape(20.dp), color =
 * surface)` that every `BasicAlertDialog` in the app used to wrap its content in. It keeps Material
 * `Surface` underneath — rather than a bare `Box` — so `LocalContentColor` still resolves the way
 * callers expect and unstyled `Text` inside a dialog does not silently change colour.
 */
@Composable
fun NuvioDialogSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(DIALOG_CORNER),
    content: @Composable () -> Unit,
) {
    // fork:fanart-look - no panel: the whole window (FanartDialogs.kt).
    if (fanartMenusOn()) {
        FanartDialogSurface(modifier, content)
        return
    }
    val entrance = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        UiMotion.markBusy(150L)
        entrance.animateTo(1f, tween(durationMillis = 150, easing = FastOutSlowInEasing))
    }
    // fork:home-style menus - with Home look everywhere on, every dialog is a square true-black panel with a
    // white line on top, as on the home screen ([shape] is then unused); off, the classic settings glass.
    if (!homeLookOn()) {
        val colors = MaterialTheme.nuvio.colors
        Surface(
            modifier = modifier
                .graphicsLayer {
                    val p = entrance.value
                    alpha = p
                    val s = 0.96f + 0.04f * p
                    scaleX = s
                    scaleY = s
                }
                .shadow(elevation = 32.dp, shape = shape, clip = false)
                .background(nuvioBackdropBrush(NuvioGlass.night(colors.background, colors.accent), NuvioBackdropDirection.Vertical), shape)
                .ditheredBackground(NuvioGlass.Fill, shape)
                .border(width = 1.dp, brush = NuvioGlass.Edge, shape = shape),
            shape = shape,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) { FanartPlainContent(content) }
        return
    }
    val square = androidx.compose.ui.graphics.RectangleShape
    Surface(
        modifier = modifier
            .graphicsLayer {
                val p = entrance.value
                alpha = p
                val s = 0.96f + 0.04f * p
                scaleX = s
                scaleY = s
            }
            .shadow(elevation = 32.dp, shape = square, clip = false)
            .background(HomeStyle.Panel, square)
            .homeTopLine(),
        shape = square,
        color = Color.Transparent,
        contentColor = Color.White,
    ) {
        // fork:fanart-look - a dialog over a Settings page in the look keeps the rows of before (phase 9 does the dialogs).
        FanartPlainContent { HomeDialogTheme(content = content) }
    }
}

/**
 * The house modal shell: [NuvioDialogSurface] plus a titled header, a scroll-safe body and a
 * right-aligned action strip.
 *
 * Replaces bare `AlertDialog` usage, whose flat Material default reads dated against the rest of
 * the app. Intended to be shared by every popup panel of this shape, so keep it presentational —
 * no feature state, no per-screen conditionals.
 */
@Composable
fun NuvioModalDialog(
    onDismissRequest: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    maxWidth: androidx.compose.ui.unit.Dp = 620.dp,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.nuvio.colors
    val fanart = fanartMenusOn()
    val shape = RoundedCornerShape(DIALOG_CORNER)

    Dialog(
        onDismissRequest = onDismissRequest,
        // The Material default clamps modals to a narrow platform width, which squeezes content
        // like the episode grid into an unreadable column.
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        KeyRouteLayer("dialog", menu = false)
        // A screen of its own for the focus router (KeyLayers): focus lost inside it comes back to its last control.
        NuvioDialogSurface(
            modifier = modifier
                .then(if (fanart) Modifier.widthIn(max = maxOf(maxWidth, 860.dp)) else Modifier.padding(horizontal = 24.dp, vertical = 20.dp).widthIn(max = maxWidth))
                .keyLayer("Dialog"),
            shape = shape,
        ) {
          Column {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                // fork:home-style menus - the home's light title (the classic bold one with Home look everywhere off).
                val homeTitle = homeLookOn()
                if (LocalFanartDialog.current) Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.nuvio.colors.textPrimary)
                else
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = if (homeTitle) 28.sp else androidx.compose.ui.unit.TextUnit.Unspecified,
                    lineHeight = if (homeTitle) 34.sp else androidx.compose.ui.unit.TextUnit.Unspecified,
                    fontWeight = if (homeTitle) FontWeight.Light else FontWeight.Bold,
                    color = if (homeTitle) HomeStyle.Ink else MaterialTheme.nuvio.colors.textPrimary,
                )
                subtitle?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted,
                    )
                }
            }

            DialogHairline()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 620.dp)
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = content,
            )

            DialogHairline()

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (LocalFanartDialog.current) FanartAnswers(Modifier.weight(1f).padding(horizontal = 6.dp), startAtLast = true) { actions() }
                else {
                    Spacer(Modifier.weight(1f))
                    actions()
                }
            }
          }
        }
    }
}

/**
 * Signature-compatible stand-in for Material's `AlertDialog`, rendered on [NuvioDialogSurface].
 *
 * Exists so the app's confirm/prompt dialogs can move onto the house panel by swapping the call
 * name — their `title`/`text`/`confirmButton` slots keep working unchanged.
 */
@Composable
fun NuvioAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    maxWidth: androidx.compose.ui.unit.Dp = 560.dp,
) {
    val shape = RoundedCornerShape(DIALOG_CORNER)
    val fanart = fanartMenusOn()
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        KeyRouteLayer("alert dialog", menu = false)
        // A screen of its own for the focus router (KeyLayers): focus lost inside it comes back to its last control.
        NuvioDialogSurface(
            modifier = modifier
                .then(if (fanart) Modifier.widthIn(max = maxOf(maxWidth, 860.dp)) else Modifier.padding(horizontal = 24.dp, vertical = 20.dp).widthIn(max = maxWidth))
                .keyLayer("Dialog"),
            shape = shape,
        ) {
            // A dialog is its own window: the arrows (and a pad's D-pad) move between its controls and buttons, which
            // desktop Compose leaves to Tab otherwise.
            Column(Modifier.arrowKeyFocusNavigation()) {
                title?.let {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 16.dp),
                    ) {
                        ProvideDialogTitleStyle(it)
                    }
                    DialogHairline()
                }
                text?.let {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .heightIn(max = 560.dp)
                            .padding(horizontal = 24.dp, vertical = 18.dp),
                    ) {
                        it()
                    }
                    DialogHairline()
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (LocalFanartDialog.current) FanartAnswers(Modifier.weight(1f).padding(horizontal = 6.dp)) { dismissButton?.invoke(); confirmButton() }
                    else {
                        Spacer(Modifier.weight(1f))
                        dismissButton?.invoke()
                        confirmButton()
                    }
                }
            }
        }
    }
}

/**
 * Material's AlertDialog styles its title slot for the caller. Callers migrating here pass a plain
 * `Text`, so apply the same treatment rather than making every site restate it.
 */
@Composable
private fun ProvideDialogTitleStyle(content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(
        // fork:home-style menus - the home's light title (the classic bold one with Home look everywhere off).
        androidx.compose.material3.LocalTextStyle provides if (LocalFanartDialog.current) {
            MaterialTheme.typography.titleLarge
        } else if (homeLookOn()) {
            MaterialTheme.typography.titleLarge.copy(
                fontSize = 28.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.Light,
                color = HomeStyle.Ink,
            )
        } else {
            MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.nuvio.colors.textPrimary,
            )
        },
        content = content,
    )
}

@Composable
private fun DialogHairline() {
    if (LocalFanartDialog.current) return // fork:fanart-look - no lines
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(if (homeLookOn()) HomeStyle.Rule else NuvioGlass.EdgeColor),
    )
}

// The classic dialog's corner; the home look draws square whatever the shape (fork:home-style menus).
private val DIALOG_CORNER = 20.dp
