package com.nuvio.app.features.discover

import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.type
import com.nuvio.app.core.ui.requestFocusLogged
import com.nuvio.app.core.ui.collectIsKeyboardFocusedAsState
import com.nuvio.app.core.ui.smoothBorder
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.nuvio
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.positionInWindow
import com.nuvio.app.core.ui.ContextMenuInvocation
import com.nuvio.app.core.ui.NuvioPosterHoverTooltip
import com.nuvio.app.core.ui.secondaryClick
import kotlin.math.roundToInt
import nuvio.composeapp.generated.resources.*

/*
 * The Nuvio Tracker site's filter bar, in Compose: a row of dropdown pills — each names its filter,
 * or what is picked in it, and turns accent-tinted while it narrows the list — opening a menu of
 * radio choices or checkboxes under it. Shared by Discover's row 1 and the Library.
 */

private val IconButtonSize = 34.dp
private val IconSize = 20.dp
/**
 * fork:home-style browse - true where the bar is drawn in the home look (the home-style Library): each filter is its
 * name in spaced capitals, underlined when set or reached by the keys, in place of an icon (Nick, Dec 17).
 */
val LocalBrowseFilterWords = androidx.compose.runtime.staticCompositionLocalOf { false }

/** An icon that acts straight away ("Clear filters"), named by its tooltip; [on] tints it as the current choice (no dot). */
@Composable
fun BrowseFilterIconAction(
    icon: ImageVector,
    label: String,
    on: Boolean = false,
    // For an action that removes itself (Clear filters): pressed from the keyboard, focus first steps to the filter on
    // its left, so it stays where the user was instead of falling back to the posters (2026-11-15).
    removesItself: Boolean = false,
    onClick: () -> Unit,
) {
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    var hasFocus by remember { mutableStateOf(false) }
    NuvioPosterHoverTooltip(title = label) {
        Box(modifier = Modifier.onFocusChanged { hasFocus = it.hasFocus }) {
            BrowseFilterIconButton(icon = icon, label = label, on = on, open = false, dot = false, onPress = { _, _ ->
                if (removesItself && hasFocus) focusManager.moveFocus(FocusDirection.Left)
                onClick()
            })
        }
    }
}

/**
 * The icon button: [onPress] gets the cursor's window position, to open a menu there, and whether the press came from
 * the keyboard (Enter, or a pad's A), in which case the position is under the button. [refocusAfterMenu] takes focus
 * back once a menu opened from the keyboard has closed: a focusable menu leaves nothing focused behind it.
 */
@Composable
private fun BrowseFilterIconButton(
    icon: ImageVector,
    label: String,
    on: Boolean,
    open: Boolean,
    /** The accent dot that marks an [on] filter; a plain choice is shown by the tint alone. */
    dot: Boolean = true,
    onPress: (cursor: IntOffset, byKeyboard: Boolean) -> Unit,
    refocusAfterMenu: Boolean = false,
) {
    val tokens = MaterialTheme.nuvio
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsKeyboardFocusedAsState()
    val focusRequester = remember { FocusRequester() }
    var windowOrigin by remember { mutableStateOf(Offset.Zero) }
    var buttonWidthPx by remember { mutableStateOf(0) }
    var buttonHeightPx by remember { mutableStateOf(0) }
    // Where the pointer pressed, cleared once used: a click without one came from the keyboard.
    var lastPress by remember { mutableStateOf<Offset?>(null) }
    val press = {
        val at = lastPress
        lastPress = null
        val local = at ?: Offset(buttonWidthPx / 2f, buttonHeightPx.toFloat())
        onPress(IntOffset((windowOrigin.x + local.x).roundToInt(), (windowOrigin.y + local.y).roundToInt()), at == null)
    }
    LaunchedEffect(refocusAfterMenu) {
        if (!refocusAfterMenu) return@LaunchedEffect
        delay(16)
        focusRequester.requestFocusLogged()
    }
    val words = LocalBrowseFilterWords.current
    Box(
        modifier = Modifier
            .then(if (words) Modifier.padding(end = 28.dp).height(IconButtonSize) else Modifier.size(IconButtonSize))
            .onGloballyPositioned {
                windowOrigin = it.positionInWindow()
                buttonWidthPx = it.size.width
                buttonHeightPx = it.size.height
            }
            .pointerInput(Unit) {
                // Where the press landed, read before the click fires so the menu opens under it.
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press) {
                            event.changes.firstOrNull()?.let { lastPress = it.position }
                        }
                    }
                }
            }
            .then(
                if (words) {
                    // A white line under the word while it is set, open, or reached by the keys.
                    Modifier.drawBehind {
                        if (on || open || focused) {
                            drawRect(
                                Color.White.copy(alpha = if (open || focused) 1f else 0.6f),
                                topLeft = Offset(0f, size.height - 2.dp.toPx()),
                                size = androidx.compose.ui.geometry.Size(size.width, 2.dp.toPx()),
                            )
                        }
                    }
                } else {
                    Modifier
                        .clip(CircleShape)
                        .background(
                            when {
                                open || focused -> Color.White.copy(alpha = 0.16f)
                                hovered -> Color.White.copy(alpha = 0.10f)
                                else -> Color.Transparent
                            },
                        )
                        .then(if (focused) Modifier.smoothBorder(1.5.dp, tokens.colors.borderFocus, CircleShape) else Modifier)
                },
            )
            .hoverable(interaction)
            .focusRequester(focusRequester)
            .clickable(interactionSource = interaction, indication = null, onClickLabel = label) { press() }
            .secondaryClick {
                val invoked = ContextMenuInvocation.consume()
                if (invoked != null) onPress(invoked, false) else press()
            },
        contentAlignment = Alignment.Center,
    ) {
        if (words) {
            com.nuvio.app.core.ui.HomeCaps(
                label,
                Color.White.copy(alpha = if (on || hovered || open || focused) 1f else 0.7f),
                13.sp,
            )
        } else Icon(
            imageVector = icon,
            contentDescription = label,
            modifier = Modifier.size(IconSize),
            tint = if (on) tokens.colors.accent else Color.White.copy(alpha = if (hovered || open || focused) 1f else 0.82f),
        )
        if (on && dot && !words) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 5.dp, end = 5.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(tokens.colors.accent),
            )
        }
    }
}

// ---- Menu content ----

// ---- Sideways scrolling, as the poster rows do it ----
