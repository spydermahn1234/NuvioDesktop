package com.nuvio.app.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties

// Upstream's shared dialog building blocks, ported for the watch party screens. The fork's own
// dialogs use NuvioDialogSurface / NuvioModalDialog; these stay for party code to match upstream.

/** Upstream's Gradients.SurfaceEdge, which this fork does not have (the classic look's edge). */
private val DialogSurfaceEdge = Brush.verticalGradient(
    listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.04f)),
)

enum class DialogButtonStyle {
    Primary,
    Secondary,
    Destructive,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DialogSurface(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    message: String? = null,
    properties: DialogProperties = DialogProperties(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = MaterialTheme.nuvio
    // fork:home-style menus - square true-black panel with a white line on top; with Home look everywhere
    // off, upstream's rounded panel.
    val home = homeLookOn()
    // fork:fanart-look - as every other dialog of the look (FanartDialogs.kt).
    if (fanartMenusOn()) {
        BasicAlertDialog(onDismissRequest = onDismissRequest, properties = properties) {
            NuvioDialogSurface {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(tokens.spacing.listGap)) {
                    if (title != null) Text(title, style = MaterialTheme.typography.titleLarge)
                    if (message != null) Text(message, style = MaterialTheme.typography.bodyMedium)
                    content()
                }
            }
        }
        return
    }
    BasicAlertDialog(onDismissRequest = onDismissRequest, properties = properties) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .widthIn(max = tokens.components.dialogMaxWidth)
                .then(if (home) Modifier.homeTopLine() else Modifier),
            shape = if (home) androidx.compose.ui.graphics.RectangleShape else tokens.shapes.dialog,
            color = if (home) HomeStyle.Panel else tokens.colors.surfaceDialog,
            contentColor = if (home) HomeStyle.Ink else tokens.colors.textPrimary,
            border = if (home) null else BorderStroke(tokens.borders.thin, DialogSurfaceEdge),
        ) {
          HomeDialogTheme(enabled = home) {
            Column(
                modifier = Modifier.padding(tokens.spacing.dialogPadding),
                verticalArrangement = Arrangement.spacedBy(tokens.spacing.listGap),
            ) {
                if (title != null) {
                    Text(
                        text = title,
                        style = if (home) {
                            MaterialTheme.typography.titleLarge.copy(
                                fontSize = 28.sp,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Light,
                            )
                        } else {
                            MaterialTheme.typography.titleLarge
                        },
                        color = if (home) HomeStyle.Ink else tokens.colors.textPrimary,
                    )
                }
                if (message != null) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.colors.textSecondary,
                    )
                }
                content()
            }
          }
        }
    }
}

@Composable
fun DialogButtons(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (LocalFanartDialog.current) {
        FanartAnswers(modifier.padding(top = NuvioTokens.Space.s8), content = content)
        return
    }
    Layout(
        content = content,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = NuvioTokens.Space.s8),
    ) { measurables, constraints ->
        val gap = NuvioTokens.Space.s10.roundToPx()
        val width = constraints.maxWidth
        val totalGap = gap * (measurables.size - 1).coerceAtLeast(0)
        val itemWidth = (width - totalGap) / measurables.size.coerceAtLeast(1)
        if (measurables.all { it.maxIntrinsicWidth(constraints.maxHeight) <= itemWidth }) {
            val placeables = measurables.map { it.measure(Constraints.fixedWidth(itemWidth)) }
            layout(width, placeables.maxOfOrNull { it.height } ?: 0) {
                placeables.forEachIndexed { index, placeable ->
                    placeable.placeRelative(index * (itemWidth + gap), 0)
                }
            }
        } else {
            val placeables = measurables.map { it.measure(Constraints.fixedWidth(width)) }.asReversed()
            layout(width, placeables.sumOf { it.height } + totalGap) {
                var y = 0
                placeables.forEach { placeable ->
                    placeable.placeRelative(0, y)
                    y += placeable.height + gap
                }
            }
        }
    }
}

@Composable
fun DialogButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: DialogButtonStyle = DialogButtonStyle.Secondary,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    if (LocalFanartDialog.current) {
        FanartWordButton(onClick, modifier, enabled && !loading) { Text(if (loading) "One moment" else text, maxLines = 1) }
        return
    }
    val tokens = MaterialTheme.nuvio
    // fork:home-style menus - white, not the accent: a white button with black text, or plain white text.
    val home = homeLookOn()
    val containerColor = when (style) {
        DialogButtonStyle.Primary -> if (home) Color.White else tokens.colors.accent
        DialogButtonStyle.Secondary -> if (home) Color.White.copy(alpha = 0.10f) else tokens.colors.textPrimary.copy(alpha = tokens.opacity.hover)
        DialogButtonStyle.Destructive -> tokens.colors.danger
    }
    val contentColor = when (style) {
        DialogButtonStyle.Primary -> if (home) Color.Black else tokens.colors.onAccent
        DialogButtonStyle.Secondary -> if (home) Color.White else tokens.colors.textPrimary
        DialogButtonStyle.Destructive -> tokens.colors.onAccent
    }
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = NuvioTokens.Space.s48),
        enabled = enabled && !loading,
        elevation = ButtonDefaults.buttonElevation(
            hoveredElevation = 0.dp,
        ),
        shape = if (home) androidx.compose.ui.graphics.RectangleShape else tokens.shapes.button,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = containerColor.copy(alpha = containerColor.alpha * tokens.opacity.disabled),
            disabledContentColor = contentColor.copy(alpha = tokens.opacity.disabled),
        ),
        contentPadding = PaddingValues(horizontal = NuvioTokens.Space.s16),
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(tokens.icons.sm),
                color = contentColor,
                strokeWidth = NuvioTokens.Border.medium,
            )
            Spacer(modifier = Modifier.width(NuvioTokens.Space.s8))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
