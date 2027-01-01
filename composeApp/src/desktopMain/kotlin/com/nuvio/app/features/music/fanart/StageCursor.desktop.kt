// FORK UI (Spyder): hide only the pointer over the Stage; never change the system cursor.
package com.nuvio.app.features.music.fanart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalWindowInfo
import java.awt.Point
import java.awt.Toolkit
import java.awt.image.BufferedImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest

internal class StageCursorActivity(private val idleMillis: Long = 2_000L) {
    private val motion = MutableStateFlow(0L)
    var revealed by mutableStateOf(false)
        private set
    private var lastPosition: Offset? = null

    fun pointerAt(position: Offset, entering: Boolean = false, nativeInput: Boolean = false) {
        val previous = lastPosition
        lastPosition = position
        // An initial synthetic Enter when Stage opens establishes a baseline, not activity.
        if (previous == null && entering && !nativeInput) return
        if (position != previous) reveal()
    }

    fun reveal() {
        revealed = true
        motion.value++
    }

    suspend fun hideWhenIdle() {
        motion.collectLatest { token ->
            if (token == 0L) return@collectLatest
            delay(idleMillis)
            if (motion.value == token) revealed = false
        }
    }
}

/** Observe the mouse on the way to its target, but never consume or intercept the original event. */
@OptIn(ExperimentalComposeUiApi::class)
internal fun Modifier.stageMouseActivity(activity: StageCursorActivity): Modifier =
    onPointerEvent(PointerEventType.Move, PointerEventPass.Initial) { event ->
        // Compose desktop reports the same previousPosition for unpressed hover events,
        // even on real movement, and can replay stationary events when a shot changes.
        event.changes.firstOrNull { it.type == PointerType.Mouse }?.let { activity.pointerAt(it.position) }
    }.onPointerEvent(PointerEventType.Enter, PointerEventPass.Initial) { event ->
        event.changes.firstOrNull { it.type == PointerType.Mouse }?.let { activity.pointerAt(it.position, entering = true, nativeInput = event.nativeEvent != null) }
    }.onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { event ->
        if (event.changes.any { it.type == PointerType.Mouse }) activity.reveal()
    }.onPointerEvent(PointerEventType.Release, PointerEventPass.Initial) { event ->
        if (event.changes.any { it.type == PointerType.Mouse }) activity.reveal()
    }.onPointerEvent(PointerEventType.Scroll, PointerEventPass.Initial) { event ->
        if (event.changes.any { it.type == PointerType.Mouse }) activity.reveal()
    }

private fun transparentPointer(): PointerIcon? = runCatching {
    val toolkit = Toolkit.getDefaultToolkit()
    val size = toolkit.getBestCursorSize(32, 32)
    if (size.width <= 0 || size.height <= 0) return null
    val image = BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_ARGB)
    PointerIcon(toolkit.createCustomCursor(image, Point(0, 0), "Stage idle"))
}.getOrNull()

@Composable
internal fun rememberStageCursorActivity(active: Boolean): StageCursorActivity {
    val activity = remember(active) { StageCursorActivity() }
    LaunchedEffect(activity, active) { if (active) activity.hideWhenIdle() }
    return activity
}

@Composable
internal actual fun rememberStageCursorModifier(enabled: Boolean): Modifier {
    val focused = LocalWindowInfo.current.isWindowFocused
    val hidden = remember { transparentPointer() }
    // Menus, leaving Stage (including the fade-out), and losing window focus all end this idle session.
    val active = enabled && focused && hidden != null
    val activity = rememberStageCursorActivity(active)
    val hide = active && !activity.revealed
    val icon = if (hide) hidden else PointerIcon.Default
    // The ordinary pointer is not forced over descendant controls when the user is active.
    return Modifier.pointerHoverIcon(icon, overrideDescendants = hide)
        .then(if (active) Modifier.stageMouseActivity(activity) else Modifier)
}
