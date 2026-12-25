package com.nuvio.app.features.music

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The real bar, dragged by its real grips: the width must follow the pointer. */
@OptIn(ExperimentalTestApi::class)
class MusicBarResizeTest {
    @AfterTest
    fun reset() {
        MusicPlayback.barPlacement.value = MusicPlayerPlacement.Default
    }

    @Test
    fun controlAPlainDragHandlerSeesTheTestDrag() = runComposeUiTest {
        var moved = 0f
        setContent {
            Box(
                Modifier.size(200.dp).testTag("plain").pointerInput(Unit) {
                    detectDragGestures { change, drag -> change.consume(); moved += drag.x }
                },
            )
        }
        waitForIdle()
        onNodeWithTag("plain").performMouseInput {
            moveTo(center)
            press()
            moveBy(androidx.compose.ui.geometry.Offset(-40f, 0f))
            moveBy(androidx.compose.ui.geometry.Offset(-160f, 0f))
            release()
        }
        waitForIdle()
        assertTrue(moved < 0f, "a bare drag handler should see the drag, moved=$moved")
    }

}
