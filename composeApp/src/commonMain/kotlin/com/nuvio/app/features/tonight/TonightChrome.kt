package com.nuvio.app.features.tonight

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent

/*
 * fork:tonight - the pieces every Tonight screen shares since the Nov 12 redesign: one controls strip (the key hint
 * between two fading rules, a separator, then the buttons, the launcher's layout), a Back button now that the ✕ is
 * gone, and mouse-wheel stepping for the lists.
 */

/** Steps [onStep] by +1 (wheel down) or -1 (wheel up) for each wheel notch over this element. */
@OptIn(ExperimentalComposeUiApi::class)
internal fun Modifier.wheelSteps(onStep: (Int) -> Unit): Modifier = onPointerEvent(PointerEventType.Scroll) { event ->
    val dy = event.changes.firstOrNull()?.scrollDelta?.y ?: return@onPointerEvent
    if (dy > 0f) onStep(1) else if (dy < 0f) onStep(-1)
}
