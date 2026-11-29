@file:OptIn(ExperimentalMaterial3Api::class)

package com.spydermahn.nuvioremote

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * The Remote tab's gear (fork:phone-remote quick settings): a few of the TV's settings, mirrored live from the PC's
 * QUICK line. Each change goes out as QUICK_SET through [onSet]; the PC's answer then replaces what is shown.
 */
@Composable
fun QuickSettingsSheet(quick: QuickState, onSet: (QuickKey, String) -> Unit, onDismiss: () -> Unit) {
    val g = LocalGlass.current
    var picking by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF14151A),
    ) {
        val settings = quick.settings
        if (settings != null && picking) {
            SubtitlePicker(settings, onPick = { code ->
                if (code != settings.subs) onSet(QuickKey.Subs, code)
                picking = false
            }, onBack = { picking = false })
            return@ModalBottomSheet
        }
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when {
                quick.noAnswer -> Text(
                    "This PC's Nuvio doesn't have quick settings yet. Update Nuvio on the PC.",
                    color = g.textSecondary,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
                settings == null -> Text("Asking the TV…", color = g.textSecondary, modifier = Modifier.padding(vertical = 24.dp))
                else -> QuickBody(settings, onSet, onSubtitles = { picking = true })
            }
        }
    }
}

@Composable
private fun QuickBody(settings: QuickSettings, onSet: (QuickKey, String) -> Unit, onSubtitles: () -> Unit) {
    val g = LocalGlass.current
    fun flag(on: Boolean) = if (on) "1" else "0"

    GlassLabel("Playback")
    QuickSwitch("Binge Mode", settings.binge) { onSet(QuickKey.Binge, flag(it)) }
    QuickSwitch("Skip Intro", settings.skipIntro) { onSet(QuickKey.SkipIntro, flag(it)) }
    Row(
        Modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(14.dp))
            .pointerInput(Unit) { detectTapGestures(onTap = { onSubtitles() }) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Subtitle language", color = g.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(QuickLines.subtitleLabel(settings.subs), color = g.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

    GlassLabel("Pre-show")
    QuickSwitch("Trailers", settings.trailers) { onSet(QuickKey.Trailers, flag(it)) }
    QuickSwitch("The Auditorium", settings.auditorium) { onSet(QuickKey.Auditorium, flag(it)) }

    GlassLabel("Lights")
    QuickSwitch("Lights out", settings.lights, enabled = settings.lightsReady) { onSet(QuickKey.Lights, flag(it)) }
    if (!settings.lightsReady) {
        Text("Set up Govee or a webhook in Settings › Lights out on the TV first", color = g.textMuted, fontSize = 12.sp)
    }
    Text("When playback starts", color = g.text, fontSize = 15.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassTag("Turn off", accent = settings.lightsStart == QuickLines.LIGHTS_START_OFF, onClick = {
            onSet(QuickKey.LightsStart, QuickLines.LIGHTS_START_OFF)
        })
        GlassTag("Dim", accent = settings.lightsStart == QuickLines.LIGHTS_START_DIM, onClick = {
            onSet(QuickKey.LightsStart, QuickLines.LIGHTS_START_DIM)
        })
    }
    if (settings.lightsStart == QuickLines.LIGHTS_START_DIM) {
        // Local while dragging; only the finished value goes to the PC, and a fresh value from the PC resets it.
        var dim by remember(settings.dim) { mutableFloatStateOf(settings.dim.toFloat()) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Dim to", color = g.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text("${dim.roundToInt()}%", color = g.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = dim,
            onValueChange = { dim = it },
            valueRange = 1f..100f,
            onValueChangeFinished = { onSet(QuickKey.Dim, dim.roundToInt().coerceIn(1, 100).toString()) },
        )
    }
}

@Composable
private fun QuickSwitch(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val g = LocalGlass.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = if (enabled) g.text else g.textMuted, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

/** The TV's Preferred Language choices, the one in use ticked; a tap sends it and goes back to the settings. */
@Composable
private fun SubtitlePicker(settings: QuickSettings, onPick: (String) -> Unit, onBack: () -> Unit) {
    val g = LocalGlass.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            GlassLabel("Subtitle language", Modifier.weight(1f))
            GlassTag("Back", onClick = onBack)
        }
        LazyColumn(
            Modifier.fillMaxWidth().heightIn(max = 520.dp).padding(top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(settings.subsChoices.distinct(), key = { it }) { code ->
                val current = code == settings.subs
                Row(
                    Modifier
                        .fillMaxWidth()
                        .glass(RoundedCornerShape(14.dp), fill = if (current) g.tint else g.glassFill, edge = if (current) g.tintEdge else g.glassEdge)
                        // A tap on release, not on touch-down: a finger that starts a scroll must not pick one.
                        .pointerInput(code) { detectTapGestures(onTap = { onPick(code) }) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        QuickLines.subtitleLabel(code),
                        color = g.text,
                        fontSize = 15.sp,
                        fontWeight = if (current) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    if (current) Icon(Icons.Rounded.Check, contentDescription = "In use", tint = g.accent, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
