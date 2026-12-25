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

/** Every dialog of the app: no panel, the whole window, its content at the left (FanartDialogs.kt). */
@Composable
fun NuvioDialogSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    FanartDialogSurface(modifier, content)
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
                .widthIn(max = maxOf(maxWidth, 860.dp))
                .keyLayer("Dialog"),
        ) {
          Column {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.nuvio.colors.textPrimary)
                subtitle?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 620.dp)
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = content,
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FanartAnswers(Modifier.weight(1f).padding(horizontal = 6.dp), startAtLast = true) { actions() }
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
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        KeyRouteLayer("alert dialog", menu = false)
        // A screen of its own for the focus router (KeyLayers): focus lost inside it comes back to its last control.
        NuvioDialogSurface(
            modifier = modifier
                .widthIn(max = maxOf(maxWidth, 860.dp))
                .keyLayer("Dialog"),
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
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FanartAnswers(Modifier.weight(1f).padding(horizontal = 6.dp)) { dismissButton?.invoke(); confirmButton() }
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
        androidx.compose.material3.LocalTextStyle provides MaterialTheme.typography.titleLarge,
        content = content,
    )
}
