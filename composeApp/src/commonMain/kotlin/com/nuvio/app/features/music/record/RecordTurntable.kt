// FORK (Spyder): Nick's Side A, side B, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.record

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.NuvioAsyncImage

// Fractions of the box's side; the needle's tip (arm 0.60 from the pivot) lands 0.355 from the spindle at
// ARM_LEAD_IN (the record's edge is 0.37) and 0.17 at ARM_RUN_OUT (the label is 0.135).
private const val CX = 0.42f
private const val CY = 0.53f
private const val RECORD_R = 0.37f
private const val LABEL_R = 0.135f

/**
 * fork:side-a-side-b - a turntable in a fixed [size] square (the Stage's case slot, never resizes): plinth, platter,
 * record with grooves and a label tinted by [coverUrl] (plain red without one) carrying [labelText], sleeve, tonearm
 * and needle. [phase] picks the motion from [RecordTurntableRules]; [reduced] snaps to the end frame. The record turns
 * at 33⅓ while [spinning]; [sideElapsedMs]/[sideLengthMs] place the needle while playing.
 */
@Composable
fun RecordTurntable(
    coverUrl: String?,
    labelText: String,
    phase: RecordTurntablePhase,
    spinning: Boolean,
    reduced: Boolean,
    modifier: Modifier = Modifier,
    sideElapsedMs: Long = 0L,
    sideLengthMs: Long = 0L,
    size: Dp = 280.dp,
) {
    var elapsed by remember(phase, reduced) { mutableLongStateOf(if (reduced) RecordTurntableRules.durationMs(phase) else 0L) }
    LaunchedEffect(phase, reduced) {
        val length = RecordTurntableRules.durationMs(phase)
        val start = withFrameNanos { it }
        while (elapsed < length) elapsed = ((withFrameNanos { it } - start) / 1_000_000L).coerceAtMost(length)
    }
    var angle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(spinning) {
        var last = withFrameNanos { it }
        while (spinning) {
            val now = withFrameNanos { it }
            angle = (angle + 200f * ((now - last) / 1_000_000_000f).coerceIn(0f, 0.1f)) % 360f // 200°/s = 33⅓ rpm
            last = now
        }
    }
    val frame = RecordTurntableRules.frame(phase, elapsed, RecordTurntableRules.armAngle(sideElapsedMs, sideLengthMs))
    val lift = 1f - frame.recordDrop

    Box(modifier.size(size)) {
        Canvas(Modifier.fillMaxSize()) { // plinth, platter, the record's shadow (wider while it is held up)
            val s = this.size.minDimension
            val c = Offset(s * CX, s * CY)
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF2A2522), Color(0xFF151210))), cornerRadius = CornerRadius(s * 0.05f))
            drawCircle(Brush.radialGradient(listOf(Color(0xFF8E9098), Color(0xFF55575E)), c, s * 0.39f), s * 0.39f, c)
            drawCircle(Color.Black.copy(alpha = 0.55f - 0.25f * lift), s * RECORD_R * (1f + 0.05f * lift), c + Offset(s * 0.01f, s * 0.012f) * (1f + 3f * lift))
        }
        Box(Modifier.offset(size * 0.78f, size * 0.79f).size(size * 0.18f).graphicsLayer { rotationZ = -8f }.background(Color(0xFF3B2F2A))) {
            if (coverUrl != null) NuvioAsyncImage(coverUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) // the sleeve
        }
        Box(
            Modifier.offset(size * (CX - RECORD_R), size * (CY - RECORD_R)).size(size * (RECORD_R * 2f)).graphicsLayer {
                translationY = -lift * this.size.height * (0.10f / (RECORD_R * 2f)) // held 0.10 of the box above
                scaleX = 1f + 0.06f * lift; scaleY = scaleX
                // Past half way the other side faces up, so the label is never drawn mirrored.
                rotationY = if (frame.flipTurn < 0.5f) frame.flipTurn * 180f else (frame.flipTurn - 1f) * 180f
                cameraDistance = 12f * density
                rotationZ = angle
            },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) { // vinyl, grooves, light off the grooves
                val r = this.size.minDimension / 2f
                drawCircle(Color(0xFF0E0E10), r)
                for (i in 0 until 20) drawCircle(Color.White.copy(alpha = if (i % 5 == 0) 0.10f else 0.045f), r * (0.97f - i * 0.026f), style = Stroke(1f))
                val glint = Color.White.copy(alpha = 0.14f)
                drawCircle(Brush.sweepGradient(0f to Color.Transparent, 0.1f to glint, 0.2f to Color.Transparent, 0.5f to Color.Transparent,
                    0.6f to glint, 0.7f to Color.Transparent, center = center), r)
            }
            Box(Modifier.size(size * (LABEL_R * 2f)).clip(CircleShape).background(Color(0xFFB0302A)), contentAlignment = Alignment.Center) {
                if (coverUrl != null) {
                    NuvioAsyncImage(coverUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))) // keeps the words readable
                }
                Text(labelText, Modifier.padding(horizontal = size * 0.035f), color = Color(0xFFF4EBDD), fontSize = 7.sp, fontFamily = FontFamily.Serif,
                    lineHeight = 8.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                Box(Modifier.size(size * 0.013f).clip(CircleShape).background(Color(0xFFD9DBE1))) // spindle
            }
        }
        Canvas(Modifier.fillMaxSize()) { // tonearm: pivot, counterweight, arm, headshell, needle
            val s = this.size.minDimension
            val pivot = Offset(s * 0.87f, s * 0.14f)
            drawCircle(Color(0xFF3A3B40), s * 0.065f, pivot)
            drawCircle(Color(0xFFB8BAC2), s * 0.035f, pivot)
            rotate(frame.armAngle, pivot) {
                val tip = pivot + Offset(0f, s * 0.60f)
                drawRoundRect(Color(0xFF26272B), pivot + Offset(-s * 0.03f, -s * 0.11f), Size(s * 0.06f, s * 0.07f), CornerRadius(s * 0.01f))
                drawLine(Color(0xFFC9CBD2), pivot, tip, strokeWidth = s * 0.014f, cap = StrokeCap.Round)
                drawRoundRect(Color(0xFF2E2F34), tip + Offset(-s * 0.025f, -s * 0.01f), Size(s * 0.05f, s * 0.07f), CornerRadius(s * 0.008f))
                drawCircle(Color(0xFFE8C46A), s * 0.008f, tip + Offset(0f, s * 0.05f))
            }
        }
    }
}
