package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium ticket stubs, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import com.nuvio.app.core.ui.NuvioAsyncImage
import kotlin.math.roundToInt

/*
 * fork:auditorium stubs - the ticket itself, drawn per hall: the Palace's cream card with its deco border, red serif
 * ADMIT ONE and violet ink date stamp; the Modern's glossy thermal print with monospace details and a barcode-like
 * block from the ticket number; the Drive-in's orange and teal with a car. Everything is drawn here (the poster comes
 * through the app's image loader), with a grain, a SOLD OUT stamp and a FINISHED tick that are the stub's own.
 */

private const val SEAM = TicketStubMomentRules.BODY_SHARE

/** Where the poster sits, as shares of the whole ticket (x, y, height); its width is two thirds of its height. */
private fun posterBox(theme: AuditoriumTheme): Triple<Float, Float, Float> = when (theme) {
    AuditoriumTheme.Palace -> Triple(0.05f, 0.17f, 0.66f)
    AuditoriumTheme.Modern -> Triple(0.035f, 0.12f, 0.76f)
    AuditoriumTheme.DriveIn -> Triple(0.045f, 0.2f, 0.62f)
}

/**
 * The ticket for [stub].
 * - [kept] true: the body only, as it is kept in the box (its edge torn along the perforation).
 * - [kept] false: the whole ticket; [tear] 0..1 tears the stub off along the perforation (it swings down and fades).
 */
@Composable
fun TicketStubArt(stub: TicketStub, modifier: Modifier = Modifier, tear: Float = 0f, kept: Boolean = false) {
    val aspect = if (kept) TicketStubMomentRules.TICKET_ASPECT * SEAM else TicketStubMomentRules.TICKET_ASPECT
    val measurer = rememberTextMeasurer()
    val t = AuditoriumRules.clamp01(tear)
    val torn = kept || t > 0f
    BoxWithConstraints(modifier = modifier.aspectRatio(aspect).let { if (kept) it.clipToBounds() else it }) {
        val fullW: Dp = if (kept) maxWidth / SEAM else maxWidth
        val fullH: Dp = fullW / TicketStubMomentRules.TICKET_ASPECT
        val density = LocalDensity.current
        val fullWPx = with(density) { fullW.toPx() }
        val fullHPx = with(density) { fullH.toPx() }
        val (px, py, ph) = posterBox(stub.theme)
        // The body (left of the perforation): face, poster, stamps.
        Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).size(fullW, fullH)) {
            Canvas(Modifier.fillMaxSize()) { drawPiece(stub, measurer, body = true, perforated = !torn) }
            val url = stub.posterUrl ?: stub.backdropUrl
            if (url != null) {
                val palaceTone = remember(stub.theme) {
                    if (stub.theme == AuditoriumTheme.Palace) {
                        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.3f) })
                    } else {
                        null
                    }
                }
                NuvioAsyncImage(
                    model = url,
                    contentDescription = stub.title,
                    modifier = Modifier
                        .offset(x = fullW * px, y = fullH * py)
                        .size(width = fullH * ph * (2f / 3f), height = fullH * ph),
                    contentScale = ContentScale.Crop,
                    colorFilter = palaceTone,
                )
            }
            Canvas(Modifier.fillMaxSize()) { drawStamps(stub, measurer) }
        }
        // The stub (right of the perforation), torn off by [tear].
        if (!kept && t < 1f) {
            Box(
                Modifier
                    .size(fullW, fullH)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(SEAM, 0f)
                        translationX = t * fullWPx * 0.05f
                        translationY = t * t * fullHPx * 0.55f
                        rotationZ = t * 16f
                        alpha = 1f - AuditoriumRules.clamp01((t - 0.55f) / 0.45f)
                    },
            ) {
                Canvas(Modifier.fillMaxSize()) { drawPiece(stub, measurer, body = false, perforated = false) }
            }
        }
    }
}

// ---- shapes ----

/** The tear line, top to bottom: a little ragged, the same for the same ticket every time, never right of the seam. */
private fun seamPoints(number: Int, w: Float, h: Float): List<Offset> {
    val steps = 30
    val amp = h * 0.022f
    val seam = w * SEAM
    return List(steps + 1) { i ->
        val y = h * i / steps
        val jag = TicketStubRules.noise(number, 7000 + i)
        Offset(seam - amp * jag, y)
    }
}

private fun piecePath(number: Int, w: Float, h: Float, body: Boolean): Path {
    val card = Path().apply {
        addRoundRect(RoundRect(Rect(0f, 0f, w, h), CornerRadius(h * 0.045f)))
    }
    val side = Path().apply {
        val pts = seamPoints(number, w, h)
        val outer = if (body) -2f else w + 2f
        moveTo(outer, -2f)
        lineTo(pts.first().x, -2f)
        for (p in pts) lineTo(p.x, p.y)
        lineTo(pts.last().x, h + 2f)
        lineTo(outer, h + 2f)
        close()
    }
    return Path().apply { op(card, side, PathOperation.Intersect) }
}

private fun DrawScope.drawPiece(stub: TicketStub, measurer: TextMeasurer, body: Boolean, perforated: Boolean) {
    val w = size.width
    val h = size.height
    if (w <= 1f || h <= 1f) return
    val path = piecePath(stub.number, w, h, body)
    // A soft shadow under the card.
    translate(left = h * 0.012f, top = h * 0.03f) { drawPath(path, Color.Black.copy(alpha = 0.32f)) }
    clipPath(path) {
        when (stub.theme) {
            AuditoriumTheme.Palace -> palaceFace(stub, measurer, body)
            AuditoriumTheme.Modern -> modernFace(stub, measurer, body)
            AuditoriumTheme.DriveIn -> driveInFace(stub, measurer, body)
        }
        grain(stub)
    }
    if (perforated && body) {
        val holes = 22
        val x = w * SEAM - h * 0.011f
        for (i in 1 until holes) {
            drawCircle(Color.Black.copy(alpha = 0.28f), radius = h * 0.0095f, center = Offset(x, h * i / holes))
        }
    }
}

// ---- text ----

private fun DrawScope.label(
    measurer: TextMeasurer,
    text: String,
    x: Float,
    y: Float,
    sizePx: Float,
    color: Color,
    family: FontFamily,
    weight: FontWeight = FontWeight.Normal,
    italic: Boolean = false,
    spacingPx: Float = 0f,
    maxWidth: Float = size.width,
    centred: Boolean = false,
): Float {
    if (sizePx <= 0.5f || maxWidth <= 1f) return 0f
    val layout = measurer.measure(
        text,
        TextStyle(
            color = color,
            fontSize = sizePx.toSp(),
            letterSpacing = spacingPx.toSp(),
            fontFamily = family,
            fontWeight = weight,
            fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        ),
        overflow = TextOverflow.Ellipsis,
        maxLines = 1,
        constraints = Constraints(maxWidth = maxWidth.roundToInt().coerceAtLeast(1)),
        density = this,
    )
    val left = if (centred) x - layout.size.width / 2f else x
    drawText(layout, topLeft = Offset(left, y))
    return layout.size.height.toFloat()
}

private fun yearSuffix(stub: TicketStub): String = stub.year?.let { " ($it)" } ?: ""

private fun detailsLine(stub: TicketStub): String =
    listOfNotNull(TicketStubRules.screenText(stub.theme), TicketStubRules.seatText(stub)).joinToString(" · ")

// ---- the Palace ----

private val PalaceRed = Color(0xFFA81E1C)
private val PalaceInk = Color(0xFF3A2A1C)

private fun DrawScope.palaceFace(stub: TicketStub, measurer: TextMeasurer, body: Boolean) {
    val w = size.width
    val h = size.height
    val seam = w * SEAM
    drawRect(Brush.verticalGradient(listOf(Color(0xFFF6EBD0), Color(0xFFE9D7AF))))
    // Age: a few foxing spots.
    for (i in 0 until 6) {
        val c = Offset(TicketStubRules.noise(stub.number, 300 + i) * w, TicketStubRules.noise(stub.number, 320 + i) * h)
        drawCircle(
            Brush.radialGradient(listOf(Color(0x229A6A2A), Color.Transparent), center = c, radius = h * 0.25f),
            radius = h * 0.25f,
            center = c,
        )
    }
    val inset = h * 0.06f
    val left = if (body) inset else seam + inset * 0.6f
    val right = if (body) seam - inset * 0.9f else w - inset
    val frame = Rect(left, inset, right, h - inset)
    drawRect(PalaceRed, topLeft = frame.topLeft, size = frame.size, style = Stroke(width = h * 0.012f))
    val inner = Rect(frame.left + h * 0.025f, frame.top + h * 0.025f, frame.right - h * 0.025f, frame.bottom - h * 0.025f)
    drawRect(Color(0xFFB8893A), topLeft = inner.topLeft, size = inner.size, style = Stroke(width = h * 0.004f))
    // Deco fans in the corners of the inner frame.
    val ray = h * 0.085f
    for ((corner, dir) in listOf(
        inner.topLeft to Offset(1f, 1f),
        Offset(inner.right, inner.top) to Offset(-1f, 1f),
        Offset(inner.left, inner.bottom) to Offset(1f, -1f),
        inner.bottomRight to Offset(-1f, -1f),
    )) {
        for (k in 0..4) {
            val a = k / 4f
            val end = Offset(corner.x + dir.x * ray * (1f - a * 0.55f), corner.y + dir.y * ray * (0.45f + a * 0.55f))
            drawLine(Color(0xFFB8893A), corner, end, strokeWidth = h * 0.004f)
        }
        drawCircle(PalaceRed, radius = h * 0.012f, center = Offset(corner.x + dir.x * h * 0.02f, corner.y + dir.y * h * 0.02f))
    }
    if (body) {
        val (px, _, ph) = posterBox(stub.theme)
        val posterRight = w * px + h * ph * (2f / 3f)
        // The poster's frame (and a plain card where there is no poster).
        val pr = Rect(w * px, h * posterBox(stub.theme).second, posterRight, h * posterBox(stub.theme).second + h * ph)
        drawRect(Color(0xFF6E5236), topLeft = pr.topLeft, size = pr.size)
        drawRect(PalaceInk, topLeft = Offset(pr.left - h * 0.008f, pr.top - h * 0.008f), size = Size(pr.width + h * 0.016f, pr.height + h * 0.016f), style = Stroke(h * 0.006f))
        val x = posterRight + w * 0.025f
        val maxW = seam - x - inset * 1.4f
        var y = h * 0.13f
        y += label(measurer, TicketStubRules.venue(stub.theme).uppercase(), x, y, h * 0.05f, PalaceInk, FontFamily.Serif, FontWeight.SemiBold, spacingPx = h * 0.012f, maxWidth = maxW)
        y += h * 0.01f
        y += label(measurer, "ADMIT ONE", x, y, h * 0.16f, PalaceRed, FontFamily.Serif, FontWeight.Bold, spacingPx = h * 0.01f, maxWidth = maxW)
        y += h * 0.005f
        y += label(measurer, stub.title + yearSuffix(stub), x, y, h * 0.075f, PalaceInk, FontFamily.Serif, FontWeight.Medium, italic = true, maxWidth = maxW)
        y += h * 0.02f
        drawLine(PalaceRed.copy(alpha = 0.6f), Offset(x, y), Offset(x + maxW, y), strokeWidth = h * 0.004f)
        y += h * 0.025f
        y += label(measurer, detailsLine(stub).uppercase() + " · STALLS", x, y, h * 0.048f, PalaceInk, FontFamily.Serif, spacingPx = h * 0.004f, maxWidth = maxW)
        y += h * 0.008f
        label(measurer, TicketStubRules.dateText(stub) + " · " + TicketStubRules.timeText(stub), x, y, h * 0.048f, PalaceInk, FontFamily.Serif, spacingPx = h * 0.004f, maxWidth = maxW)
        val bottom = h - inset - h * 0.12f
        label(measurer, "No. " + TicketStubRules.numberText(stub.number), x, bottom, h * 0.055f, PalaceRed, FontFamily.Serif, FontWeight.Bold, spacingPx = h * 0.006f, maxWidth = maxW * 0.6f)
        label(measurer, TicketStubRules.price(stub.theme), x + maxW * 0.62f, bottom - h * 0.03f, h * 0.085f, PalaceInk, FontFamily.Serif, FontWeight.Bold, maxWidth = maxW * 0.38f)
    } else {
        val cx = (seam + w) / 2f
        label(measurer, "No.", cx, h * 0.15f, h * 0.045f, PalaceInk, FontFamily.Serif, centred = true)
        label(measurer, TicketStubRules.numberText(stub.number), cx, h * 0.21f, h * 0.06f, PalaceRed, FontFamily.Serif, FontWeight.Bold, centred = true, maxWidth = w - seam)
        rotate(degrees = -90f, pivot = Offset(cx, h * 0.55f)) {
            label(measurer, "ADMIT ONE", cx, h * 0.55f - h * 0.06f, h * 0.11f, PalaceRed, FontFamily.Serif, FontWeight.Bold, spacingPx = h * 0.008f, centred = true, maxWidth = h * 0.6f)
        }
        label(measurer, TicketStubRules.price(stub.theme), cx, h * 0.8f, h * 0.06f, PalaceInk, FontFamily.Serif, FontWeight.Bold, centred = true, maxWidth = w - seam)
    }
}

// ---- the Modern ----

private val Thermal = Color(0xFFDCE0E7)
private val ModernAccent = Color(0xFF41D1E2)

private fun DrawScope.modernFace(stub: TicketStub, measurer: TextMeasurer, body: Boolean) {
    val w = size.width
    val h = size.height
    val seam = w * SEAM
    drawRect(Brush.linearGradient(listOf(Color(0xFF1D212B), Color(0xFF101217)), start = Offset.Zero, end = Offset(w, h)))
    // The gloss: a soft diagonal sheen.
    drawRect(
        Brush.linearGradient(
            listOf(Color.Transparent, Color.White.copy(alpha = 0.09f), Color.Transparent),
            start = Offset(w * 0.25f, 0f),
            end = Offset(w * 0.55f, h),
        ),
    )
    drawRect(ModernAccent, topLeft = Offset(0f, 0f), size = Size(w, h * 0.018f))
    val mono = FontFamily.Monospace
    if (body) {
        val (px, py, ph) = posterBox(stub.theme)
        val pr = Rect(w * px, h * py, w * px + h * ph * (2f / 3f), h * py + h * ph)
        drawRect(Brush.verticalGradient(listOf(Color(0xFF2A3140), Color(0xFF181C24))), topLeft = pr.topLeft, size = pr.size)
        val x = pr.right + w * 0.03f
        val maxW = seam - x - h * 0.08f
        var y = h * 0.1f
        y += label(measurer, TicketStubRules.venue(stub.theme).uppercase(), x, y, h * 0.05f, ModernAccent, FontFamily.SansSerif, FontWeight.Bold, spacingPx = h * 0.018f, maxWidth = maxW)
        y += h * 0.015f
        y += label(measurer, stub.title, x, y, h * 0.095f, Color.White, FontFamily.SansSerif, FontWeight.SemiBold, maxWidth = maxW)
        y += h * 0.03f
        val screen = TicketStubRules.screenNumber(stub.theme).toString().padStart(2, '0')
        val seat = TicketStubRules.seatText(stub)?.uppercase()?.replace(",", "") ?: "UNRESERVED"
        val rows = listOfNotNull(
            "SCREEN $screen   $seat",
            TicketStubRules.dateText(stub) + "  " + TicketStubRules.timeText(stub),
            "ADULT ${TicketStubRules.price(stub.theme).padStart(14, ' ')}",
            "TKT ${TicketStubRules.numberText(stub.number)}" + (stub.year?.let { "   ($it)" } ?: ""),
        )
        for (row in rows) {
            y += label(measurer, row, x, y, h * 0.052f, Thermal, mono, maxWidth = maxW) + h * 0.006f
        }
        // The barcode-like block, from the ticket number (decorative, not a real code).
        val bars = TicketStubRules.bars(stub.number)
        val units = bars.sum() * 2
        val barArea = Rect(x, h * 0.8f, x + maxW * 0.72f, h * 0.92f)
        val unit = barArea.width / units
        var bx = barArea.left
        for ((i, b) in bars.withIndex()) {
            if (i % 2 == 0) drawRect(Thermal, topLeft = Offset(bx, barArea.top), size = Size(unit * b, barArea.height))
            bx += unit * b * 2f
        }
    } else {
        val cx = (seam + w) / 2f
        label(measurer, "ADMIT 1", cx, h * 0.12f, h * 0.05f, ModernAccent, FontFamily.SansSerif, FontWeight.Bold, spacingPx = h * 0.01f, centred = true, maxWidth = w - seam)
        label(measurer, "SCREEN", cx, h * 0.3f, h * 0.045f, Thermal, mono, centred = true, maxWidth = w - seam)
        label(measurer, TicketStubRules.screenNumber(stub.theme).toString().padStart(2, '0'), cx, h * 0.37f, h * 0.2f, Color.White, FontFamily.SansSerif, FontWeight.Light, centred = true, maxWidth = w - seam)
        label(measurer, TicketStubRules.timeText(stub), cx, h * 0.66f, h * 0.06f, Thermal, mono, centred = true, maxWidth = w - seam)
        label(measurer, TicketStubRules.numberText(stub.number), cx, h * 0.78f, h * 0.045f, Thermal.copy(alpha = 0.7f), mono, centred = true, maxWidth = w - seam)
    }
}

// ---- the Drive-in ----

private val DriveOrange = Color(0xFFE9742B)
private val DriveTeal = Color(0xFF1E8A87)
private val DriveDark = Color(0xFF0D3534)
private val DriveCream = Color(0xFFF7E8C6)

private fun DrawScope.driveInFace(stub: TicketStub, measurer: TextMeasurer, body: Boolean) {
    val w = size.width
    val h = size.height
    val seam = w * SEAM
    drawRect(DriveTeal)
    drawRect(DriveOrange, size = Size(w, h * 0.44f))
    drawRect(DriveCream, topLeft = Offset(0f, h * 0.44f), size = Size(w, h * 0.035f))
    // Stars on the orange.
    for (i in 0 until 9) {
        val c = Offset(TicketStubRules.noise(stub.number, 500 + i) * w, h * (0.06f + 0.3f * TicketStubRules.noise(stub.number, 520 + i)))
        drawCircle(DriveCream.copy(alpha = 0.5f), radius = h * 0.008f, center = c)
    }
    if (body) {
        val (px, py, ph) = posterBox(stub.theme)
        val pr = Rect(w * px, h * py, w * px + h * ph * (2f / 3f), h * py + h * ph)
        drawRect(DriveCream, topLeft = Offset(pr.left - h * 0.02f, pr.top - h * 0.02f), size = Size(pr.width + h * 0.04f, pr.height + h * 0.04f))
        drawRect(DriveDark, topLeft = pr.topLeft, size = pr.size)
        val x = pr.right + w * 0.035f
        val maxW = seam - x - h * 0.06f
        var y = h * 0.07f
        // The sign, with a hard drop shadow.
        val sign = TicketStubRules.venue(stub.theme).uppercase()
        label(measurer, sign, x + h * 0.012f, y + h * 0.012f, h * 0.11f, DriveDark, FontFamily.SansSerif, FontWeight.Black, italic = true, maxWidth = maxW)
        y += label(measurer, sign, x, y, h * 0.11f, DriveCream, FontFamily.SansSerif, FontWeight.Black, italic = true, maxWidth = maxW)
        y += h * 0.005f
        label(measurer, "ADMIT ONE CAR", x, y, h * 0.06f, DriveDark, FontFamily.SansSerif, FontWeight.Bold, spacingPx = h * 0.014f, maxWidth = maxW)
        y = h * 0.52f
        y += label(measurer, stub.title + yearSuffix(stub), x, y, h * 0.08f, DriveCream, FontFamily.SansSerif, FontWeight.Bold, maxWidth = maxW)
        y += h * 0.015f
        y += label(measurer, detailsLine(stub) + " · " + TicketStubRules.price(stub.theme), x, y, h * 0.05f, DriveCream.copy(alpha = 0.9f), FontFamily.SansSerif, FontWeight.Medium, maxWidth = maxW)
        y += h * 0.008f
        label(measurer, TicketStubRules.dateText(stub) + " · GATES " + TicketStubRules.timeText(stub), x, y, h * 0.05f, DriveCream.copy(alpha = 0.9f), FontFamily.SansSerif, FontWeight.Medium, maxWidth = maxW)
        label(measurer, "No " + TicketStubRules.numberText(stub.number), x, h * 0.86f, h * 0.045f, DriveDark, FontFamily.Monospace, FontWeight.Bold, maxWidth = maxW * 0.5f)
        car(Offset(seam - h * 0.06f - h * 0.42f, h * 0.95f), h * 0.42f, DriveDark)
    } else {
        val cx = (seam + w) / 2f
        label(measurer, "ONE", cx, h * 0.1f, h * 0.07f, DriveDark, FontFamily.SansSerif, FontWeight.Black, centred = true, maxWidth = w - seam)
        label(measurer, "CAR", cx, h * 0.19f, h * 0.07f, DriveDark, FontFamily.SansSerif, FontWeight.Black, centred = true, maxWidth = w - seam)
        car(Offset(cx - h * 0.15f, h * 0.68f), h * 0.3f, DriveCream)
        label(measurer, TicketStubRules.price(stub.theme), cx, h * 0.78f, h * 0.05f, DriveCream, FontFamily.SansSerif, FontWeight.Bold, centred = true, maxWidth = w - seam)
    }
}

/** A finned 1950s car in profile, [length] long, its wheels' bottoms on [base]'s y. */
private fun DrawScope.car(base: Offset, length: Float, color: Color) {
    val l = length
    val x = base.x
    val y = base.y
    val body = Path().apply {
        moveTo(x, y - l * 0.08f)
        lineTo(x + l * 0.02f, y - l * 0.2f)
        lineTo(x + l * 0.24f, y - l * 0.23f)
        lineTo(x + l * 0.36f, y - l * 0.36f)
        lineTo(x + l * 0.66f, y - l * 0.36f)
        lineTo(x + l * 0.78f, y - l * 0.24f)
        lineTo(x + l * 0.96f, y - l * 0.3f) // the fin
        lineTo(x + l, y - l * 0.18f)
        lineTo(x + l, y - l * 0.08f)
        close()
    }
    drawPath(body, color)
    // Windows, cut out in the ticket's own teal-ish light.
    val glass = if (color == DriveDark) DriveTeal else DriveOrange
    val window = Path().apply {
        moveTo(x + l * 0.39f, y - l * 0.33f)
        lineTo(x + l * 0.5f, y - l * 0.33f)
        lineTo(x + l * 0.5f, y - l * 0.245f)
        lineTo(x + l * 0.31f, y - l * 0.245f)
        close()
        moveTo(x + l * 0.53f, y - l * 0.33f)
        lineTo(x + l * 0.64f, y - l * 0.33f)
        lineTo(x + l * 0.72f, y - l * 0.245f)
        lineTo(x + l * 0.53f, y - l * 0.245f)
        close()
    }
    drawPath(window, glass)
    for (wx in listOf(0.2f, 0.8f)) {
        drawCircle(color, radius = l * 0.085f, center = Offset(x + l * wx, y - l * 0.085f))
        drawCircle(glass, radius = l * 0.035f, center = Offset(x + l * wx, y - l * 0.085f))
    }
}

// ---- grain and stamps ----

private fun DrawScope.grain(stub: TicketStub) {
    val w = size.width
    val h = size.height
    val count = (w * h / 900f).toInt().coerceIn(150, 1400)
    val dark = stub.theme == AuditoriumTheme.Modern
    val r = (h * 0.004f).coerceAtLeast(0.6f)
    for (i in 0 until count) {
        val c = Offset(TicketStubRules.noise(stub.number, i * 3) * w, TicketStubRules.noise(stub.number, i * 3 + 1) * h)
        val a = TicketStubRules.noise(stub.number, i * 3 + 2)
        val color = if (dark || i % 3 == 0) Color.White else Color(0xFF3A2410)
        drawCircle(color.copy(alpha = (if (dark) 0.015f else 0.03f) + 0.05f * a), radius = r, center = c)
    }
}

private fun DrawScope.drawStamps(stub: TicketStub, measurer: TextMeasurer) {
    val w = size.width
    val h = size.height
    if (w <= 1f || h <= 1f) return
    clipPath(piecePath(stub.number, w, h, body = true)) {
        val seam = w * SEAM
        // The Palace's ink date stamp, slightly askew, the ink a little uneven.
        if (stub.theme == AuditoriumTheme.Palace) {
            val c = Offset(seam - h * 0.42f, h * 0.71f)
            val ink = Color(0xFF3D3A92)
            rotate(degrees = -8f - 6f * TicketStubRules.noise(stub.number, 41), pivot = c) {
                val box = Rect(c.x - h * 0.24f, c.y - h * 0.11f, c.x + h * 0.24f, c.y + h * 0.11f)
                drawRoundRect(ink.copy(alpha = 0.62f), topLeft = box.topLeft, size = box.size, cornerRadius = CornerRadius(h * 0.03f), style = Stroke(h * 0.01f))
                label(measurer, "PALACE", c.x, box.top + h * 0.02f, h * 0.045f, ink.copy(alpha = 0.6f), FontFamily.Serif, FontWeight.Bold, spacingPx = h * 0.01f, centred = true, maxWidth = box.width)
                label(measurer, TicketStubRules.stampText(stub), c.x, box.top + h * 0.085f, h * 0.06f, ink.copy(alpha = 0.7f), FontFamily.Monospace, FontWeight.Bold, centred = true, maxWidth = box.width)
            }
        }
        if (stub.size == CrowdSize.SoldOut) {
            val c = Offset(seam * 0.62f, h * 0.5f)
            val red = Color(0xFFD02A2A)
            rotate(degrees = 11f, pivot = c) {
                val box = Rect(c.x - h * 0.42f, c.y - h * 0.12f, c.x + h * 0.42f, c.y + h * 0.12f)
                drawRect(red.copy(alpha = 0.78f), topLeft = box.topLeft, size = box.size, style = Stroke(h * 0.014f))
                drawRect(
                    red.copy(alpha = 0.6f),
                    topLeft = Offset(box.left + h * 0.022f, box.top + h * 0.022f),
                    size = Size(box.width - h * 0.044f, box.height - h * 0.044f),
                    style = Stroke(h * 0.005f),
                )
                label(measurer, "SOLD OUT", c.x, c.y - h * 0.075f, h * 0.12f, red.copy(alpha = 0.82f), FontFamily.SansSerif, FontWeight.Black, spacingPx = h * 0.012f, centred = true, maxWidth = box.width)
            }
        }
        if (stub.finished) {
            val green = if (stub.theme == AuditoriumTheme.Modern) Color(0xFF5BE38C) else Color(0xFF2E7D32)
            val c = Offset(seam - h * 0.13f, h * 0.15f)
            val r = h * 0.055f
            drawCircle(green.copy(alpha = 0.9f), radius = r, center = c, style = Stroke(h * 0.008f))
            val tick = Path().apply {
                moveTo(c.x - r * 0.45f, c.y + r * 0.02f)
                lineTo(c.x - r * 0.1f, c.y + r * 0.38f)
                lineTo(c.x + r * 0.5f, c.y - r * 0.35f)
            }
            drawPath(tick, green, style = Stroke(width = h * 0.012f, cap = StrokeCap.Round))
            label(measurer, "FINISHED", c.x, c.y + r * 1.25f, h * 0.032f, green, FontFamily.SansSerif, FontWeight.Bold, spacingPx = h * 0.006f, centred = true, maxWidth = h * 0.4f)
        }
    }
}
