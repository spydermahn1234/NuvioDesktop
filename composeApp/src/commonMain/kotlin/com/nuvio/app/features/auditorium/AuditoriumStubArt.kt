package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium ticket stubs, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.LocalFanartFont
import com.nuvio.app.features.home.fanart.fanartFontFamily

/*
 * fork:auditorium stubs - the ticket, flat and in the look (fork:premiere): white, black type, and a pink part cut on the
 * slash that holds your seat's number and is torn off. Tickets of the old halls are drawn the same way.
 */

private const val W = TicketStubMomentRules.TICKET_WIDTH
private const val H = TicketStubMomentRules.TICKET_HEIGHT
private const val CUT = W * TicketStubMomentRules.BODY_SHARE
/** The slash leans as it does everywhere: 300 in 1080. */
private const val LEAN = H * 300f / 1080f / 2f
private val INK = Color(0xFF000000)

/**
 * The ticket for [stub]; read [fall] while drawing: how far the pink part has fallen away, 0..1.
 * [kept]: without it, as it lies with your tickets.
 */
@Composable
fun TicketStubArt(stub: TicketStub, modifier: Modifier = Modifier, fall: () -> Float = { 0f }, kept: Boolean = false) {
    CompositionLocalProvider(LocalFanartFont provides fanartFontFamily()) {
        val measurer = rememberTextMeasurer()
        val font = LocalFanartFont.current
        val face = remember(stub, font) { TicketFace(stub, measurer, font) }
        Box(modifier.aspectRatio(W / H)) {
            Canvas(Modifier.fillMaxSize()) {
                val s = size.width / W
                scale(s, s, Offset.Zero) {
                    clipPath(side(right = false)) { drawTicket(face) }
                    val q = fall()
                    if (!kept && q < 1f) withTransform({
                        translate(q * 170f, q * q * 820f)
                        rotate(q * 28f, Offset(W, 0f))
                    }) { clipPath(side(right = true)) { drawTicket(face) } }
                }
            }
        }
    }
}

private fun side(right: Boolean): Path = Path().apply {
    val far = if (right) W else 0f
    moveTo(CUT + LEAN, 0f)
    lineTo(far, 0f)
    lineTo(far, H)
    lineTo(CUT - LEAN, H)
    close()
}

private class TicketFace(stub: TicketStub, measurer: TextMeasurer, font: FontFamily) {
    private val density = Density(1f, 1f)
    private fun set(m: TextMeasurer, f: FontFamily, text: String, size: Float, weight: FontWeight, color: Color = INK, wide: Float? = null, lines: Int = 1): TextLayoutResult = m.measure(
        text,
        TextStyle(fontFamily = f, fontWeight = weight, fontSize = size.sp, lineHeight = size.sp, color = color, letterSpacing = if (weight == FontWeight.Black) (size * -0.025f).sp else 0.sp),
        overflow = TextOverflow.Ellipsis, maxLines = lines, softWrap = lines > 1,
        constraints = if (wide == null) Constraints() else Constraints(maxWidth = wide.toInt()), density = density,
    )

    /** As large as it can be on one line; long ones take two. */
    val title: TextLayoutResult = run {
        val room = CUT - LEAN - 110f
        val one = set(measurer, font, stub.title, 100f, FontWeight.Black)
        val size = 100f * room / one.size.width.coerceAtLeast(1)
        if (size >= 62f) set(measurer, font, stub.title, size.coerceAtMost(116f), FontWeight.Black, wide = room + 40f)
        else set(measurer, font, stub.title, 66f, FontWeight.Black, wide = room, lines = 2)
    }
    val facts: List<TextLayoutResult> = TicketStubRules.facts(stub).map { set(measurer, font, it, 34f, FontWeight.SemiBold) }
    val slash: TextLayoutResult = set(measurer, font, "/", 34f, FontWeight.SemiBold, FanartInk.Accent)
    val foot: TextLayoutResult = set(measurer, font, "Nuvio premiere", 36f, FontWeight.Light)
    val number: TextLayoutResult = set(measurer, font, "No. " + stub.number, 36f, FontWeight.Light)
    val seat: TextLayoutResult = set(measurer, font, TicketStubRules.bigNumber(stub), 190f, FontWeight.Black)
}

private fun DrawScope.drawTicket(face: TicketFace) {
    drawRect(FanartInk.Light, size = Size(W, H))
    drawText(face.title, topLeft = Offset(54f, 52f))
    var x = 56f
    val y = 52f + face.title.size.height + 26f
    face.facts.forEachIndexed { i, fact ->
        if (i > 0) {
            drawText(face.slash, topLeft = Offset(x, y))
            x += face.slash.size.width + 13f
        }
        drawText(fact, topLeft = Offset(x, y))
        x += fact.size.width + 13f
    }
    drawText(face.foot, topLeft = Offset(56f, H - 50f - face.foot.size.height))
    drawText(face.number, topLeft = Offset(CUT - LEAN - 40f - face.number.size.width, H - 50f - face.number.size.height))
    drawPath(side(right = true), FanartInk.Accent)
    val middle = (CUT + W) / 2f + 8f
    drawText(face.seat, topLeft = Offset(middle - face.seat.size.width / 2f, (H - face.seat.size.height) / 2f))
}
