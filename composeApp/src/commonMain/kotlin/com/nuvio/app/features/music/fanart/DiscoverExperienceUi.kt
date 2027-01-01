package com.nuvio.app.features.music.fanart

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.music.MusicAlbumSummary
import com.nuvio.app.features.music.library.DiscoverConnection

internal enum class DiscoverExperienceAction { Previous, Next, Up, Down, Primary, PlayRecord, Save, Modes }

/** All these screens have the same 1920x1080 design coordinates and remote entry point as MusicDiscover. */
@Composable
internal fun DiscoverExperienceScreen(
    experience: DiscoverExperience,
    find: DiscoverFind?,
    card: DiscoverCard?,
    auditions: List<DiscoverAudition>,
    auditionAt: Int,
    connections: List<DiscoverConnection>,
    connectionAt: Int,
    connectionStatus: DiscoverConnectionStatus,
    crate: MusicAlbumSummary?,
    crateAt: Int,
    crateCount: Int,
    crateSaved: Boolean,
    crateSaveFocus: Boolean,
    crateReason: String,
    inLibrary: Boolean,
    onAction: (DiscoverExperienceAction) -> Unit,
    onPick: (Int) -> Unit,
    progress: () -> Float,
    modifier: Modifier = Modifier,
) {
    val action by rememberUpdatedState(onAction)
    val pick by rememberUpdatedState(onPick)
    val ink = FanartInk.Light
    val accent = FanartInk.Accent
    Box(modifier.fillMaxSize()) {
        // Use the existing live artist fanart, not generated likenesses or fabricated album covers.
        when (experience) {
            DiscoverExperience.Crate -> Box(Modifier.fillMaxSize().background(Color.Black))
            DiscoverExperience.Audition -> {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.23f)))
                Box(Modifier.offset(770.dp, 0.dp).size(1150.dp, 1080.dp).background(Color.Black.copy(alpha = 0.88f)))
            }
            else -> Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))
        }
        Row(Modifier.offset(60.dp, 45.dp).pointerInput(Unit) { detectTapGestures { action(DiscoverExperienceAction.Modes) } },
            horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            FanartText("DISCOVER /", 38, FontWeight.Black, ink, shadow = true)
            FanartText(experience.label.uppercase(), 38, FontWeight.Black, accent, shadow = true)
            FanartText("· Hold OK for modes", 28, FontWeight.Light, ink, shadow = true)
        }
        if (find == null) {
            FanartText("Looking for your next discovery", 64, FontWeight.Black, ink, Modifier.offset(80.dp, 400.dp).width(1700.dp), shadow = true)
        } else when (experience) {
            DiscoverExperience.Audition -> {
                FanartText(find.name, (1050f / (find.name.length.coerceAtLeast(1) * 0.59f)).toInt().coerceIn(36, 136), FontWeight.Black, ink,
                    Modifier.offset(810.dp, 145.dp).width(1030.dp), shadow = true, maxLines = 1)
                FanartText("Three sides. One artist.", 42, FontWeight.Light, ink, Modifier.offset(810.dp, 295.dp), shadow = true)
                if (auditions.isEmpty()) FanartText(if (card == null) "Finding playable tracks…" else "No audition tracks listed. Try the next artist.", 42, FontWeight.Light, ink, Modifier.offset(810.dp, 430.dp))
                auditions.forEachIndexed { i, audition ->
                    val selected = i == auditionAt
                    val y = 380 + i * 165
                    Box(Modifier.offset(810.dp, y.dp).size(1030.dp, 145.dp)
                        .background(if (selected) accent else Color.Black.copy(alpha = 0.3f))
                        .pointerInput(i) { detectTapGestures { pick(i) } }) {
                        val text = if (selected) Color.Black else ink
                        FanartText("0${i + 1}", 70, FontWeight.Black, text, Modifier.offset(20.dp, 17.dp))
                        FanartText(audition.title, 43, FontWeight.Black, text, Modifier.offset(135.dp, 15.dp).width(865.dp), maxLines = 1)
                        FanartText(audition.label.uppercase(), 28, FontWeight.SemiBold, text, Modifier.offset(136.dp, 78.dp))
                        if (selected) Box(Modifier.offset(136.dp, 126.dp).size(860.dp, 5.dp).background(Color.Black.copy(alpha = 0.20f))) {
                            Box(Modifier.size((860 * progress().coerceIn(0f, 1f)).dp, 5.dp).background(Color.Black))
                        }
                    }
                }
                FanartText(if (inLibrary) "IN YOUR LIBRARY" else "Hear a short sample of each track", 32, FontWeight.Light, ink, Modifier.offset(810.dp, 890.dp))
            }
            DiscoverExperience.Connection -> {
                FanartText(find.name, FanartDiscoverRules.nameSize(find.name).coerceAtMost(150), FontWeight.Black, ink,
                    Modifier.offset(80.dp, 170.dp).width(1760.dp), shadow = true, maxLines = 1)
                FanartText("Follow the credits.", 58, FontWeight.Light, ink, Modifier.offset(80.dp, 342.dp), shadow = true)
                FanartText(find.why, 30, FontWeight.Light, accent, Modifier.offset(80.dp, 423.dp).width(1760.dp), shadow = true, maxLines = 2)
                if (connections.isEmpty()) {
                    FanartText(when (connectionStatus) {
                        DiscoverConnectionStatus.Loading -> "Checking MusicBrainz relationships and credits…"
                        DiscoverConnectionStatus.Unavailable -> "MusicBrainz could not complete this lookup. Revisit to retry."
                        DiscoverConnectionStatus.IdentityUnverified -> "Artist identity could not be verified. Try the next artist."
                        DiscoverConnectionStatus.Filtered -> "No new connections outside this trail."
                        else -> "MusicBrainz listed no supported relationships or credits."
                    },
                        46, FontWeight.SemiBold, ink, Modifier.offset(80.dp, 622.dp).width(1760.dp), shadow = true, maxLines = 2)
                } else {
                    val chosen = connections[connectionAt.coerceIn(connections.indices)]
                    FanartText("CONNECTION ${connectionAt + 1} / ${connections.size}  ·  ${chosen.source.uppercase()}", 34, FontWeight.SemiBold, accent, Modifier.offset(80.dp, 565.dp).width(1760.dp), shadow = true)
                    Box(Modifier.offset(80.dp, 650.dp).size(1760.dp, 200.dp).background(Color.Black.copy(alpha = 0.84f))
                        .pointerInput(chosen.artist) { detectTapGestures { action(DiscoverExperienceAction.Next) } }) {
                        FanartText("→", 110, FontWeight.Black, accent, Modifier.offset(30.dp, 25.dp))
                        FanartText(chosen.artist, 66, FontWeight.Black, ink, Modifier.offset(175.dp, 24.dp).width(1510.dp), maxLines = 1)
                        FanartText(chosen.evidence, 38, FontWeight.Light, ink, Modifier.offset(178.dp, 110.dp).width(1480.dp), maxLines = 1)
                    }
                    FanartText("↑ ↓  CHOOSE CONNECTION", 30, FontWeight.Light, ink, Modifier.offset(80.dp, 888.dp))
                }
            }
            DiscoverExperience.Crate -> {
                if (crate == null) {
                    FanartText(find.name, 110, FontWeight.Black, ink, Modifier.offset(80.dp, 235.dp).width(1760.dp), maxLines = 2)
                    FanartText(if (card == null) "Finding a record…" else "No album listed for this artist. Try the next.", 48, FontWeight.Light, ink,
                        Modifier.offset(80.dp, 540.dp).width(1760.dp), maxLines = 2)
                } else {
                    Box(Modifier.offset(80.dp, 195.dp).size(690.dp).background(Color(0xFF222225))) {
                        if (crate.thumbnailUrl != null) NuvioAsyncImage(crate.thumbnailUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else FanartText(crate.title, 56, FontWeight.Black, ink, Modifier.offset(30.dp, 36.dp).width(630.dp), maxLines = 4)
                    }
                    FanartText(find.name, 68, FontWeight.Black, ink, Modifier.offset(825.dp, 182.dp).width(1000.dp), maxLines = 1)
                    FanartText(crate.title, (960f / (crate.title.length.coerceAtLeast(1) * .55f)).toInt().coerceIn(38, 100), FontWeight.Black, accent,
                        Modifier.offset(825.dp, 270.dp).width(1000.dp), maxLines = 2, lineHeight = 1.0f)
                    FanartText(listOfNotNull(crate.year, crate.kind ?: "Release", "${crateAt + 1} / $crateCount").joinToString(" / "), 35, FontWeight.SemiBold, ink, Modifier.offset(825.dp, 475.dp), maxLines = 1)
                    listOf("PLAY THE ALBUM", if (crateSaved) "SAVED / REMOVE" else "SAVE FOR LATER").forEachIndexed { i, label ->
                        val focus = (i == 1) == crateSaveFocus
                        Box(Modifier.offset(825.dp, (535 + i * 115).dp).size(1010.dp, 100.dp)
                            .background(if (focus) accent else Color(0xFF161616))
                            .pointerInput(i) { detectTapGestures { action(if (i == 0) DiscoverExperienceAction.PlayRecord else DiscoverExperienceAction.Save) } }) {
                            FanartText(label, 48, FontWeight.Black, if (focus) Color.Black else ink, Modifier.offset(24.dp, 15.dp))
                        }
                    }
                    FanartText("WHY THIS RECORD", 28, FontWeight.SemiBold, accent, Modifier.offset(825.dp, 790.dp))
                    FanartText(crateReason, 36, FontWeight.Light, ink, Modifier.offset(825.dp, 832.dp).width(1000.dp), maxLines = 2)
                }
            }
            DiscoverExperience.Meet -> Unit
        }
        Box(Modifier.offset(60.dp, 958.dp).size(1800.dp, 3.dp).background(accent))
        Row(Modifier.offset(60.dp, 982.dp), horizontalArrangement = Arrangement.spacedBy(38.dp)) {
            val footer = when (experience) {
                DiscoverExperience.Audition -> listOf("← BEFORE", "OK / KEEP ARTIST", "↑ ↓ / AUDITION", "→ NEXT ARTIST")
                DiscoverExperience.Connection -> listOf("← BACK", "OK / OPEN ARTIST", if (connections.isEmpty()) "→ NEXT ARTIST" else "→ / FOLLOW CONNECTION")
                DiscoverExperience.Crate -> listOf("← BEFORE", "OK / SELECT", "↑ ↓ / ACTION", "→ NEXT RECORD")
                else -> emptyList()
            }
            footer.forEachIndexed { i, line ->
                FanartText(line, 30, FontWeight.SemiBold, ink, Modifier.pointerInput(experience, i) {
                    detectTapGestures {
                        action(when {
                            i == 0 -> DiscoverExperienceAction.Previous
                            i == 1 -> DiscoverExperienceAction.Primary
                            i == footer.lastIndex -> DiscoverExperienceAction.Next
                            else -> DiscoverExperienceAction.Down
                        })
                    }
                }, shadow = true)
            }
        }
    }
}
