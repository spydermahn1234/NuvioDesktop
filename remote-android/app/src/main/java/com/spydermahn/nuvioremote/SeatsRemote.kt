package com.spydermahn.nuvioremote
// FORK (Spyder): Nick's Auditorium (pick your seat), not in UmbraProjects. See CLAUDE.md.

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp

/*
 * fork:auditorium seat - the Auditorium's seating plan on the phone, while the hall's doors are open on the TV: the
 * screen at the top, the rows front first, taken seats greyed and yours lit. A tap on a free seat moves you there
 * (`PICK_SEAT`); the TV's view glides to it.
 */

@Composable
fun SeatsBody(seats: SeatsInfo, viewModel: RemoteViewModel) {
    val g = LocalGlass.current
    Column(Modifier.fillMaxSize().padding(top = 8.dp)) {
        GlassLabel("The Auditorium")
        DisplayTitle(seats.title.ifBlank { "Choose your seat" }, Modifier.padding(top = 4.dp), size = 22, maxLines = 1)
        Text(
            "Tap a free seat and the hall turns to your view. The arrows on the TV move you too.",
            color = g.textSecondary,
            fontSize = 13.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.height(16.dp))
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val widest = seats.rows.maxOfOrNull { it.cells.length }?.coerceAtLeast(1) ?: 1
            val cell: Dp = min(maxWidth / widest, 30.dp)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(cell * 0.25f),
            ) {
                // The screen, glowing faintly, across most of the hall's width.
                Box(
                    Modifier
                        .fillMaxWidth(0.78f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Brush.verticalGradient(listOf(g.accent.copy(alpha = 0.85f), g.accent.copy(alpha = 0.25f)))),
                )
                Text("SCREEN", color = g.textMuted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 10.dp))
                seats.rows.forEachIndexed { r, row ->
                    Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        row.cells.forEachIndexed { i, c ->
                            val col = row.colAt(i)
                            val mine = seats.row == r && seats.col == col
                            SeatCell(c, mine, cell) { viewModel.pickSeat(r, col) }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        val behind = seats.row == null
        Box(
            Modifier
                .padding(bottom = 8.dp)
                .height(38.dp)
                .glass(RoundedCornerShape(19.dp), fill = if (behind) g.tint else g.glassFill, edge = if (behind) g.tintEdge else g.glassEdge)
                .pressable { viewModel.seatBehind() }
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Behind the last row", color = if (behind) g.text else g.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

/** One seat: `.` an aisle (empty space), `x` taken (greyed, not tappable), `o` free; [mine] lit in the accent. */
@Composable
private fun SeatCell(kind: Char, mine: Boolean, size: Dp, onTap: () -> Unit) {
    val g = LocalGlass.current
    val inner = size * 0.82f
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        when {
            kind == '.' -> Spacer(Modifier.width(inner))
            mine -> Box(
                Modifier
                    .size(inner)
                    .clip(RoundedCornerShape(topStart = inner * 0.35f, topEnd = inner * 0.35f, bottomStart = inner * 0.15f, bottomEnd = inner * 0.15f))
                    .background(g.accent)
                    .border(1.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(topStart = inner * 0.35f, topEnd = inner * 0.35f, bottomStart = inner * 0.15f, bottomEnd = inner * 0.15f)),
            )
            kind == 'x' -> Box(
                Modifier
                    .size(inner)
                    .clip(RoundedCornerShape(topStart = inner * 0.35f, topEnd = inner * 0.35f, bottomStart = inner * 0.15f, bottomEnd = inner * 0.15f))
                    .background(Color.White.copy(alpha = 0.10f)),
            )
            else -> Box(
                Modifier
                    .size(inner)
                    .glass(RoundedCornerShape(topStart = inner * 0.35f, topEnd = inner * 0.35f, bottomStart = inner * 0.15f, bottomEnd = inner * 0.15f), edge = g.tagEdge)
                    .pressable { onTap() },
            )
        }
    }
}
