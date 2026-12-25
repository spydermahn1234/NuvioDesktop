package com.nuvio.app.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily
import kotlinx.coroutines.delay

/** The key that opens the line types its own letter into it when it comes up this soon after. */
private const val OWN_LETTER_MS = 250L

/**
 * fork:fanart-look - a line to type on in the place of the bar ([FanartTopBar]): what is typed is very heavy with a pink caret, on
 * flat black across the top. The page under it answers at once. Enter or Down goes to what was found, Escape leaves it.
 */
@Composable
internal fun FanartBarSearch(text: String, hint: String, onText: (String) -> Unit, onDone: () -> Unit, onLeave: () -> Unit, modifier: Modifier = Modifier) {
    val focus = LocalFocusManager.current
    val line = remember { FocusRequester() }
    val openedAt = remember { System.currentTimeMillis() }
    var field by remember { mutableStateOf(TextFieldValue(text, TextRange(0, text.length))) }
    LaunchedEffect(text) { if (field.text != text) field = TextFieldValue(text, TextRange(text.length)) }
    LaunchedEffect(Unit) { repeat(10) { if (line.requestFocusLogged()) return@LaunchedEffect; delay(30) } }
    VoiceSearchCommands(owner = "app-search", text = text, onTextChange = onText, onSubmit = { onText(it); onDone() })
    BoxWithConstraints(modifier) {
        CompositionLocalProvider(LocalDensity provides Density(constraints.maxWidth / 1920f, 1f), LocalFanartFont provides fanartFontFamily()) {
            Box(Modifier.width(1920.dp).heightIn(min = 170.dp).background(FanartInk.Dark)) {
                BasicTextField(
                    value = field,
                    onValueChange = { typed ->
                        val own = field.text.isEmpty() && typed.text.length == 1 && System.currentTimeMillis() - openedAt < OWN_LETTER_MS
                        if (!own) {
                            val changed = typed.text != field.text
                            field = typed
                            if (changed) onText(typed.text)
                        }
                    },
                    modifier = Modifier
                        .offset(60.dp, 34.dp)
                        .width(1560.dp)
                        .onPreviewKeyEvent { event ->
                            when (event.key) {
                                Key.Enter, Key.NumPadEnter, Key.DirectionDown -> {
                                    // Down acts as it goes down, Enter as it comes up, so that it does not press what is found.
                                    if (event.type == if (event.key == Key.DirectionDown) KeyEventType.KeyDown else KeyEventType.KeyUp) {
                                        focus.clearFocus()
                                        onDone()
                                    }
                                    true
                                }
                                Key.Escape -> {
                                    if (event.type == KeyEventType.KeyUp) onLeave()
                                    true
                                }
                                else -> false
                            }
                        }
                        .focusRequester(line)
                        // The app's letter keys stay off while this has the keys.
                        .trackTextInputFocus(),
                    singleLine = true,
                    textStyle = TextStyle(color = FanartInk.Light, fontSize = 80.sp, fontFamily = LocalFanartFont.current, fontWeight = FontWeight.Black, letterSpacing = (-0.03).em),
                    cursorBrush = SolidColor(FanartInk.Accent),
                    decorationBox = { inner ->
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                            if (field.text.isEmpty()) FanartText(hint, 80, FontWeight.ExtraLight, FanartInk.Light.copy(alpha = 0.45f))
                            inner()
                        }
                    },
                )
                FanartBarClock(Modifier.align(Alignment.TopEnd))
            }
        }
    }
}
