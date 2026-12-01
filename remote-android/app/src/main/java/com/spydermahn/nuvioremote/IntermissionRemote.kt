package com.spydermahn.nuvioremote
// FORK (Spyder): Nick's intermission, not in UmbraProjects. See CLAUDE.md.

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/*
 * fork:intermission - the film's interval on the phone, only while the TV's INTERMISSION card is up: the film's
 * title, the countdown (kept on the phone's clock, as the PC sends the line only when the interval starts) and a big
 * Back now that sends BACK_NOW. The TV's INTERMISSION 0 (or a disconnect) takes it away.
 */

@Composable
fun IntermissionBody(info: IntermissionInfo, viewModel: RemoteViewModel) {
    val g = LocalGlass.current
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(info) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(250L)
        }
    }
    val left = info.remainingAt(now)
    Column(
        Modifier.fillMaxSize().padding(top = 8.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        GlassLabel("Intermission")
        if (info.title.isNotBlank()) {
            DisplayTitle(info.title, Modifier.padding(top = 6.dp), size = 22, maxLines = 2)
        }
        Spacer(Modifier.height(28.dp))
        Text(
            if (left > 0L) "Back in" else "The film is coming back",
            color = g.textSecondary,
            fontSize = 15.sp,
        )
        Text(
            IntermissionLines.countdown(left),
            color = g.text,
            fontSize = 64.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(36.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(72.dp)
                .glass(RoundedCornerShape(36.dp), fill = g.tint, edge = g.tintEdge)
                .pressable { viewModel.backNow() },
            contentAlignment = Alignment.Center,
        ) {
            Text("Back now", color = g.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(
            "Plays the film on from where it stopped.",
            color = g.textMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}
