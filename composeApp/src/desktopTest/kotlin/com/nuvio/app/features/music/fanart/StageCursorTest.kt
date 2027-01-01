package com.nuvio.app.features.music.fanart

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Density
import java.awt.Canvas
import java.awt.event.MouseEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class, ExperimentalComposeUiApi::class)
class StageCursorTest {
    @Test fun startsHiddenAndSettlesTwoSecondsAfterTheLastMovement() = runTest {
        val activity = StageCursorActivity()
        backgroundScope.launch { activity.hideWhenIdle() }
        runCurrent()
        assertFalse(activity.revealed)
        activity.pointerAt(Offset(40f, 40f), entering = true)
        assertFalse(activity.revealed)
        activity.pointerAt(Offset(50f, 50f))
        runCurrent()
        assertTrue(activity.revealed)
        advanceTimeBy(1_900)
        activity.pointerAt(Offset(60f, 60f))
        runCurrent()
        advanceTimeBy(1_999)
        assertTrue(activity.revealed)
        advanceTimeBy(1)
        runCurrent()
        assertFalse(activity.revealed)
        activity.pointerAt(Offset(60f, 60f))
        runCurrent()
        assertFalse(activity.revealed, "stationary synthetic hover does not reveal")
        activity.reveal()
        runCurrent()
        assertTrue(activity.revealed)
    }

    @Test fun actualMouseEventsRevealWithoutStealingTheClickAndMenusResetTheSession() {
        val active = mutableStateOf(true)
        lateinit var activity: StageCursorActivity
        var clicked = 0
        val scene = ImageComposeScene(320, 240, Density(1f)) {
            val session = rememberStageCursorActivity(active.value)
            SideEffect { activity = session }
            Box(Modifier.fillMaxSize().then(if (active.value) Modifier.stageMouseActivity(session) else Modifier)) {
                Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { clicked++ } })
            }
        }
        var frame = 0L
        fun draw() { scene.render(frame).close(); frame += 20_000_000L }
        try {
            draw()
            assertFalse(activity.revealed)
            scene.sendPointerEvent(PointerEventType.Move, Offset(40f, 40f)); draw()
            scene.sendPointerEvent(PointerEventType.Move, Offset(70f, 40f)); draw()
            assertTrue(activity.revealed, "real movement must reveal the cursor")
            scene.sendPointerEvent(PointerEventType.Press, Offset(70f, 40f)); draw()
            scene.sendPointerEvent(PointerEventType.Release, Offset(70f, 40f)); draw()
            assertEquals(1, clicked, "the cursor observer must not consume clicks")
            val previous = activity
            active.value = false
            draw()
            assertNotSame(previous, activity)
            scene.sendPointerEvent(PointerEventType.Move, Offset(90f, 50f)); draw()
            assertFalse(activity.revealed, "a menu or unfocused Stage must end the idle session")
            active.value = true
            draw()
            assertFalse(activity.revealed, "a new Stage session defaults to hidden")
            // When the first real native move into a newly revealed Stage is dispatched as Enter,
            // it must still reveal immediately, unlike a synthetic Enter from a layout update.
            val nativeMove = MouseEvent(Canvas(), MouseEvent.MOUSE_MOVED, 0L, 0, 120, 80, 0, false)
            scene.sendPointerEvent(PointerEventType.Move, Offset(120f, 80f), nativeEvent = nativeMove); draw()
            assertTrue(activity.revealed)
        } finally {
            scene.close()
        }
    }
}
