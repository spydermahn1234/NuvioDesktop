package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd (people fill the hall before the film), not in UmbraProjects. See CLAUDE.md.

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter // fork:auditorium screen-light
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * fork:auditorium crowd - the people, drawn.
 *
 * Every silhouette is a few procedural paths built once per shape (in units of one seat width) and drawn per person
 * with a translate, a scale and a rotation, so a full hall is a few hundred path draws a frame and no allocation
 * beyond small objects.
 *
 * The crowd is drawn twice, the way the hall itself is lit:
 *  1. In the albedo pass (before the hall's light map is multiplied over everything), row by row with the seat backs,
 *     so each person is hidden by their own seat back and hides the rows in front of them. Their clothes show a muted
 *     hint of colour while the house lights are up.
 *  2. After the light map, row by row again: the part of each person above their seat back is drawn once more with
 *     light worked out for where they sit (a back lit only by the room, hardly by the screen it faces away from), so a
 *     rim of screen light, a phone's glow or a torch from a row further forward never shines through a head nearer
 *     the camera. On top of that go the rims, phones, torches and the seat tops' own rim (the hall hands those over).
 */

/** One seat row in the hall's pixels: a seat's centre is at `cx + stagger + col * seatW`, the seat backs' top at [top]. */
internal class CrowdRowPx(val top: Float, val seatW: Float, val stagger: Float)

/** Where a (row, col) of the seat grid lands in the hall: [x], [y] on the seat backs' top line, and the [seatW] there. */
internal class CrowdSpot {
    var x = 0f
    var y = 0f
    var seatW = 1f
}

// Figure-local units: one unit is the person's scale (about a seat width), y grows downward, and the origin is the
// middle of their seat on the seat backs' top line.
private const val K_SCALE = 0.95f
private const val SHOULDER_Y = -0.22f
private const val HIP_DROP = 0.78f
private const val HEAD_ABOVE = -0.33f
private const val HEAD_H = 0.42f
private const val STAND_LIFT = 0.68f
private const val FLOOR_Y = 1.2f
private const val LEAN_DEG = 10f
private const val ROW_EPS = 0.02f
private const val RIM_T = 0.034f

/**
 * The hall's seat rows in pixels, the shape cache and the brushes, for one hall size and theme. Built once with the
 * hall's geometry.
 */
internal class CrowdGeometry(
    val rows: List<CrowdRowPx>,
    val w: Float,
    val h: Float,
    val screen: Rect,
    val px: Float,
    val theme: AuditoriumTheme,
) {
    val cx = w / 2f
    val last = rows.size - 1
    val maxSlot = 2 * max(last, 0) + 1
    val shapes = CrowdShapes()
    val layerPaint = Paint()

    val charcoal: Color = if (theme == AuditoriumTheme.Palace) Color(0xFF0D0A09) else Color(0xFF0A0B0D)
    val rimTint: Color = if (theme == AuditoriumTheme.Palace) Color(1f, 0.93f, 0.84f) else Color(0.80f, 0.87f, 1f)

    val headRim: Brush = Brush.verticalGradient(
        0f to rimTint, 0.45f to rimTint.copy(alpha = 0.55f), 1f to rimTint.copy(alpha = 0.12f),
        startY = -0.38f, endY = 0.30f,
    )
    val bodyRim: Brush = Brush.verticalGradient(
        0f to rimTint, 0.25f to rimTint.copy(alpha = 0.45f), 1f to Color.Transparent,
        startY = -0.08f, endY = 0.55f,
    )
    val coldGlow: Brush = unitGlow(Color(0.72f, 0.84f, 1f))
    val warmGlow: Brush = unitGlow(Color(1f, 0.90f, 0.74f))
    val popGlow: Brush = unitGlow(Color(1f, 0.82f, 0.50f))

    private fun unitGlow(c: Color): Brush = Brush.radialGradient(
        0f to c, 0.22f to c.copy(alpha = 0.55f), 0.55f to c.copy(alpha = 0.16f), 1f to Color.Transparent,
        center = Offset.Zero, radius = 1f,
    )

    /** The seats' slight curve (the sides of a row sit a little higher), exactly as the hall builds them. */
    private fun curve(x: Float, row: Float): Float {
        val f = if (last > 0) (row / last).coerceIn(-1f, 1.5f) else 0f
        val dx = (x - cx) / (w / 2f)
        return -h * 0.028f * (1f - f * 0.6f) * dx * dx
    }

    /** The seat backs' top line of row [r] at [x]. */
    fun topLine(r: Int, x: Float): Float {
        val row = rows[r.coerceIn(0, last)]
        return row.top + curve(x, r.toFloat())
    }

    /**
     * Puts (row, col) of the seat grid into [out]. A fractional row blends the two rows' own grids; below row 0 the
     * grid shrinks on toward the stage, past the last row it grows on behind the camera (and drops below the frame).
     */
    fun place(row: Float, col: Float, out: CrowdSpot) {
        if (rows.isEmpty()) {
            out.x = cx; out.y = h; out.seatW = w * 0.05f
            return
        }
        if (rows.size == 1) {
            val a = rows[0]
            out.seatW = a.seatW
            out.x = cx + a.stagger + col * a.seatW
            out.y = a.top + curve(out.x, 0f)
            return
        }
        var x: Float
        var top: Float
        var seatW: Float
        when {
            row <= 0f -> {
                val a = rows[0]
                val b = rows[1]
                val t = max(row, -3f)
                seatW = a.seatW * (b.seatW / a.seatW).pow(t)
                top = a.top + (b.top - a.top) * t * 0.85f
                x = cx + a.stagger * (seatW / a.seatW) + col * seatW
            }
            row >= last.toFloat() -> {
                val a = rows[last]
                val p = rows[last - 1]
                val t = min(row - last, 3f)
                seatW = a.seatW * (a.seatW / p.seatW).pow(t)
                top = a.top + (a.top - p.top) * t
                x = cx + a.stagger * (seatW / a.seatW) + col * seatW
            }
            else -> {
                val i = floor(row).toInt().coerceIn(0, last - 1)
                val t = row - i
                val a = rows[i]
                val b = rows[i + 1]
                val xa = cx + a.stagger + col * a.seatW
                val xb = cx + b.stagger + col * b.seatW
                x = xa + (xb - xa) * t
                top = a.top + (b.top - a.top) * t
                seatW = a.seatW + (b.seatW - a.seatW) * t
            }
        }
        out.x = x
        out.y = top + curve(x, row)
        out.seatW = seatW
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Shapes: unit paths, built once per hall.
// ---------------------------------------------------------------------------------------------------------------

internal enum class HeadInk { Skin, Hair, Cloth, Accent }

internal class HeadPart(val path: Path, val ink: HeadInk)

/** A head and its hair or hat, centred on the skull. [outline] is every part joined (for the rim); [top] its top. */
internal class HeadArt(val parts: List<HeadPart>, val outline: Path, val top: Float)

private fun oval(cx: Float, cy: Float, rx: Float, ry: Float): Path =
    Path().apply { addOval(Rect(cx - rx, cy - ry, cx + rx, cy + ry)) }

private fun joined(paths: List<Path>): Path {
    var acc = Path().apply { addPath(paths[0]) }
    for (i in 1 until paths.size) {
        val next = Path()
        next.op(acc, paths[i], PathOperation.Union)
        acc = next
    }
    return acc
}

/** The shared silhouettes. Heads are cached per [PatronShape]. */
internal class CrowdShapes {
    private val heads = HashMap<PatronShape, HeadArt>()

    fun head(shape: PatronShape): HeadArt = heads.getOrPut(shape) { buildHead(shape) }

    /** Shoulders and torso, origin on the shoulder line, 0.92 wide, down to the hips. */
    val body: Path = Path().apply {
        moveTo(-0.07f, -0.05f)
        cubicTo(-0.14f, -0.045f, -0.28f, -0.035f, -0.36f, 0.015f)
        cubicTo(-0.43f, 0.05f, -0.46f, 0.12f, -0.46f, 0.22f)
        cubicTo(-0.46f, 0.45f, -0.42f, 0.65f, -0.40f, 0.80f)
        lineTo(0.40f, 0.80f)
        cubicTo(0.42f, 0.65f, 0.46f, 0.45f, 0.46f, 0.22f)
        cubicTo(0.46f, 0.12f, 0.43f, 0.05f, 0.36f, 0.015f)
        cubicTo(0.28f, -0.035f, 0.14f, -0.045f, 0.07f, -0.05f)
        close()
    }

    /** The neck, on the shoulder line, up into the head. */
    val neck: Path = Path().apply {
        moveTo(-0.07f, 0.02f)
        lineTo(-0.062f, -0.25f)
        lineTo(0.062f, -0.25f)
        lineTo(0.07f, 0.02f)
        close()
    }

    /** One leg from the hip (0) to the floor (1), tapering, with a foot. */
    val leg: Path = Path().apply {
        moveTo(-0.095f, 0f)
        lineTo(0.095f, 0f)
        cubicTo(0.09f, 0.35f, 0.07f, 0.6f, 0.05f, 0.95f)
        lineTo(-0.05f, 0.95f)
        cubicTo(-0.07f, 0.6f, -0.09f, 0.35f, -0.095f, 0f)
        close()
        addOval(Rect(-0.06f, 0.915f, 0.075f, 1.0f))
    }

    /** A nose in profile at the head's right edge, for a head turned well to the right. */
    val nose: Path = Path().apply {
        moveTo(0.135f, -0.04f)
        cubicTo(0.17f, -0.01f, 0.205f, 0.03f, 0.2f, 0.045f)
        lineTo(0.145f, 0.07f)
        close()
    }

    // Props, held on the right (mirrored for the left), on the shoulder line's coordinates.
    val tub: Path = Path().apply {
        moveTo(0.36f, -0.13f)
        lineTo(0.60f, -0.13f)
        lineTo(0.575f, 0.09f)
        lineTo(0.385f, 0.09f)
        close()
    }
    val corn: Path = joined(
        listOf(
            oval(0.38f, -0.15f, 0.042f, 0.036f), oval(0.43f, -0.175f, 0.044f, 0.04f), oval(0.48f, -0.185f, 0.045f, 0.04f),
            oval(0.53f, -0.17f, 0.044f, 0.038f), oval(0.58f, -0.148f, 0.04f, 0.034f), oval(0.455f, -0.205f, 0.03f, 0.028f),
        ),
    )
    val cup: Path = Path().apply {
        moveTo(0.40f, -0.12f)
        lineTo(0.53f, -0.12f)
        lineTo(0.515f, 0.10f)
        lineTo(0.415f, 0.10f)
        close()
    }
    val lid: Path = joined(
        listOf(
            oval(0.465f, -0.122f, 0.072f, 0.02f),
            Path().apply {
                moveTo(0.462f, -0.125f)
                lineTo(0.492f, -0.285f)
                lineTo(0.51f, -0.282f)
                lineTo(0.48f, -0.122f)
                close()
            },
        ),
    )

    private fun shortHair(): Path = Path().apply {
        moveTo(-0.166f, 0.10f)
        cubicTo(-0.188f, -0.08f, -0.125f, -0.236f, 0f, -0.236f)
        cubicTo(0.125f, -0.236f, 0.188f, -0.08f, 0.166f, 0.10f)
        cubicTo(0.11f, 0.135f, 0.05f, 0.118f, 0f, 0.13f)
        cubicTo(-0.05f, 0.118f, -0.11f, 0.135f, -0.166f, 0.10f)
        close()
    }

    private fun sleekHair(): Path = Path().apply {
        moveTo(-0.163f, 0.06f)
        cubicTo(-0.18f, -0.09f, -0.12f, -0.228f, 0f, -0.228f)
        cubicTo(0.12f, -0.228f, 0.18f, -0.09f, 0.163f, 0.06f)
        cubicTo(0.10f, 0.12f, 0.04f, 0.12f, 0f, 0.12f)
        cubicTo(-0.04f, 0.12f, -0.10f, 0.12f, -0.163f, 0.06f)
        close()
    }

    private fun bumpy(cy: Float, r: Float, bumps: Int, depth: Float, sx: Float): Path = Path().apply {
        val n = 96
        for (j in 0 until n) {
            val t = j / n.toFloat() * 2f * PI.toFloat()
            val rr = r + depth * sin(bumps * t) + depth * 0.45f * sin((bumps * 2 - 1) * t + 1.3f)
            val x = sin(t) * rr * sx
            val y = cy - kotlin.math.cos(t) * rr
            if (j == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    private fun buildHead(shape: PatronShape): HeadArt {
        val skull = oval(0f, 0f, 0.16f, 0.21f)
        val ears = joined(listOf(oval(-0.163f, 0.035f, 0.03f, 0.055f), oval(0.163f, 0.035f, 0.03f, 0.055f)))
        val parts: List<HeadPart> = when (shape) {
            PatronShape.Short -> listOf(
                HeadPart(skull, HeadInk.Skin), HeadPart(ears, HeadInk.Skin), HeadPart(shortHair(), HeadInk.Hair),
            )
            PatronShape.Long -> listOf(
                HeadPart(skull, HeadInk.Skin),
                HeadPart(
                    Path().apply {
                        moveTo(-0.17f, 0.05f)
                        cubicTo(-0.19f, -0.12f, -0.11f, -0.236f, 0f, -0.236f)
                        cubicTo(0.11f, -0.236f, 0.19f, -0.12f, 0.17f, 0.05f)
                        cubicTo(0.18f, 0.20f, 0.225f, 0.32f, 0.205f, 0.45f)
                        cubicTo(0.12f, 0.49f, -0.12f, 0.49f, -0.205f, 0.45f)
                        cubicTo(-0.225f, 0.32f, -0.18f, 0.20f, -0.17f, 0.05f)
                        close()
                    },
                    HeadInk.Hair,
                ),
            )
            PatronShape.Ponytail -> listOf(
                HeadPart(skull, HeadInk.Skin), HeadPart(ears, HeadInk.Skin), HeadPart(sleekHair(), HeadInk.Hair),
                HeadPart(
                    Path().apply {
                        moveTo(-0.032f, 0.02f)
                        cubicTo(-0.075f, 0.12f, -0.065f, 0.28f, -0.012f, 0.41f)
                        cubicTo(0.035f, 0.30f, 0.072f, 0.14f, 0.032f, 0.02f)
                        close()
                    },
                    HeadInk.Hair,
                ),
                HeadPart(oval(0f, 0.035f, 0.034f, 0.019f), HeadInk.Accent),
            )
            PatronShape.Bun -> listOf(
                HeadPart(skull, HeadInk.Skin), HeadPart(ears, HeadInk.Skin), HeadPart(sleekHair(), HeadInk.Hair),
                HeadPart(oval(0f, -0.228f, 0.088f, 0.08f), HeadInk.Hair),
                HeadPart(oval(0f, -0.162f, 0.05f, 0.015f), HeadInk.Accent),
            )
            PatronShape.Curly -> listOf(
                HeadPart(skull, HeadInk.Skin), HeadPart(ears, HeadInk.Skin),
                HeadPart(bumpy(cy = -0.03f, r = 0.21f, bumps = 9, depth = 0.017f, sx = 1.07f), HeadInk.Hair),
            )
            PatronShape.Bald -> listOf(
                HeadPart(skull, HeadInk.Skin), HeadPart(ears, HeadInk.Skin),
                HeadPart(
                    Path().apply {
                        moveTo(-0.162f, 0.0f)
                        cubicTo(-0.10f, 0.05f, 0.10f, 0.05f, 0.162f, 0.0f)
                        lineTo(0.15f, 0.10f)
                        cubicTo(0.08f, 0.15f, -0.08f, 0.15f, -0.15f, 0.10f)
                        close()
                    },
                    HeadInk.Hair,
                ),
            )
            PatronShape.Beanie -> listOf(
                HeadPart(skull, HeadInk.Skin), HeadPart(ears, HeadInk.Skin), HeadPart(shortHair(), HeadInk.Hair),
                HeadPart(
                    Path().apply {
                        moveTo(-0.182f, 0.03f)
                        cubicTo(-0.20f, -0.16f, -0.10f, -0.272f, 0f, -0.272f)
                        cubicTo(0.10f, -0.272f, 0.20f, -0.16f, 0.182f, 0.03f)
                        close()
                    },
                    HeadInk.Cloth,
                ),
                HeadPart(
                    Path().apply { addRoundRect(RoundRect(-0.188f, -0.035f, 0.188f, 0.045f, 0.03f, 0.03f)) },
                    HeadInk.Accent,
                ),
            )
            PatronShape.Cap -> listOf(
                HeadPart(skull, HeadInk.Skin), HeadPart(ears, HeadInk.Skin), HeadPart(shortHair(), HeadInk.Hair),
                HeadPart(oval(0f, -0.012f, 0.205f, 0.026f), HeadInk.Accent),
                HeadPart(
                    Path().apply {
                        moveTo(-0.176f, 0.0f)
                        cubicTo(-0.19f, -0.17f, -0.10f, -0.246f, 0f, -0.246f)
                        cubicTo(0.10f, -0.246f, 0.19f, -0.17f, 0.176f, 0.0f)
                        cubicTo(0.10f, -0.02f, -0.10f, -0.02f, -0.176f, 0.0f)
                        close()
                    },
                    HeadInk.Cloth,
                ),
                HeadPart(oval(0f, -0.244f, 0.022f, 0.014f), HeadInk.Accent),
            )
            PatronShape.Hood -> listOf(
                HeadPart(
                    Path().apply {
                        moveTo(-0.24f, 0.36f)
                        cubicTo(-0.275f, 0.10f, -0.25f, -0.285f, 0f, -0.292f)
                        cubicTo(0.25f, -0.285f, 0.275f, 0.10f, 0.24f, 0.36f)
                        cubicTo(0.12f, 0.40f, -0.12f, 0.40f, -0.24f, 0.36f)
                        close()
                    },
                    HeadInk.Cloth,
                ),
                HeadPart(
                    Path().apply {
                        moveTo(-0.006f, -0.29f)
                        lineTo(0.006f, -0.29f)
                        lineTo(0.007f, 0.37f)
                        lineTo(-0.007f, 0.37f)
                        close()
                    },
                    HeadInk.Accent,
                ),
            )
            PatronShape.Hat -> listOf(
                HeadPart(skull, HeadInk.Skin), HeadPart(ears, HeadInk.Skin), HeadPart(shortHair(), HeadInk.Hair),
                HeadPart(
                    Path().apply {
                        moveTo(-0.315f, -0.105f)
                        cubicTo(-0.25f, -0.055f, 0.25f, -0.055f, 0.315f, -0.105f)
                        cubicTo(0.30f, -0.02f, 0.15f, 0.0f, 0f, 0.0f)
                        cubicTo(-0.15f, 0.0f, -0.30f, -0.02f, -0.315f, -0.105f)
                        close()
                    },
                    HeadInk.Cloth,
                ),
                HeadPart(
                    Path().apply {
                        moveTo(-0.172f, -0.065f)
                        cubicTo(-0.185f, -0.20f, -0.16f, -0.34f, -0.10f, -0.36f)
                        cubicTo(-0.05f, -0.372f, -0.03f, -0.332f, 0f, -0.336f)
                        cubicTo(0.03f, -0.332f, 0.05f, -0.372f, 0.10f, -0.36f)
                        cubicTo(0.16f, -0.34f, 0.185f, -0.20f, 0.172f, -0.065f)
                        cubicTo(0.10f, -0.05f, -0.10f, -0.05f, -0.172f, -0.065f)
                        close()
                    },
                    HeadInk.Cloth,
                ),
                HeadPart(
                    Path().apply {
                        moveTo(-0.176f, -0.125f)
                        cubicTo(-0.10f, -0.11f, 0.10f, -0.11f, 0.176f, -0.125f)
                        lineTo(0.174f, -0.072f)
                        cubicTo(0.10f, -0.058f, -0.10f, -0.058f, -0.174f, -0.072f)
                        close()
                    },
                    HeadInk.Accent,
                ),
            )
            PatronShape.Kid -> listOf(
                HeadPart(oval(0f, 0f, 0.165f, 0.2f), HeadInk.Skin), HeadPart(ears, HeadInk.Skin),
                HeadPart(
                    joined(listOf(shortHair(), oval(-0.04f, -0.232f, 0.04f, 0.028f), oval(0.035f, -0.238f, 0.032f, 0.03f))),
                    HeadInk.Hair,
                ),
            )
        }
        val outline = joined(parts.map { it.path })
        return HeadArt(parts, outline, outline.getBounds().top)
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Colours.
// ---------------------------------------------------------------------------------------------------------------

private val Garments = listOf(
    Color(0xFF3A4150), Color(0xFF4A3B36), Color(0xFF2F3B33), Color(0xFF5A5C60),
    Color(0xFF2B3550), Color(0xFF5B4A3A), Color(0xFF4F2E33), Color(0xFF6B6A66),
)
private val Hairs = listOf(
    Color(0xFF16110E), Color(0xFF2A1C14), Color(0xFF4A3121), Color(0xFF6B3E22), Color(0xFF8C7350), Color(0xFF85807A),
)
private val Skins = listOf(Color(0xFF8D6A55), Color(0xFF5C4033), Color(0xFFB08A70), Color(0xFF3E2A20), Color(0xFFA07C62))
private val Felts = listOf(Color(0xFF2A2522), Color(0xFF3B2C20), Color(0xFF3A3A3C))
private val Trousers = listOf(Color(0xFF1E2430), Color(0xFF151515), Color(0xFF2E2A26), Color(0xFF26303F))
private val PhoneScreen = Color(0.84f, 0.91f, 1f)

private fun pick(id: Int, salt: Int, n: Int): Int {
    var x = id * 0x2C1B3C6D + salt * 0x297A2D39
    x = x xor (x ushr 15)
    x *= 0x5851F42D
    x = x xor (x ushr 13)
    return ((x % n) + n) % n
}

private fun shade(c: Color, f: Float): Color =
    Color((c.red * f).coerceIn(0f, 1f), (c.green * f).coerceIn(0f, 1f), (c.blue * f).coerceIn(0f, 1f), c.alpha)

private fun times(c: Color, l: Color): Color = Color(c.red * l.red, c.green * l.green, c.blue * l.blue, c.alpha)

/** One person's colours for one pass. */
private class CrowdInk(
    val garment: Color,
    val hair: Color,
    val skin: Color,
    val cloth: Color,
    val accent: Color,
    val legs: Color,
    val propA: Color,
    val propB: Color,
    val phone: Color,
) {
    fun of(ink: HeadInk): Color = when (ink) {
        HeadInk.Skin -> skin
        HeadInk.Hair -> hair
        HeadInk.Cloth -> cloth
        HeadInk.Accent -> accent
    }

    fun lit(l: Color, phoneGlow: Float): CrowdInk = CrowdInk(
        garment = times(garment, l), hair = times(hair, l), skin = times(skin, l), cloth = times(cloth, l),
        accent = times(accent, l), legs = times(legs, l), propA = times(propA, l), propB = times(propB, l),
        phone = lerp(times(phone, l), PhoneScreen, phoneGlow.coerceIn(0f, 1f)),
    )
}

/** The albedo colours: a muted hint of each person's clothes with the house lights up, near-black charcoal without. */
private fun albedoInk(p: Patron, house: Float, charcoal: Color): CrowdInk {
    fun up(c: Color) = lerp(charcoal, c, house.coerceIn(0f, 1f))
    val garment = shade(Garments[pick(p.id, 3, Garments.size)], 0.55f + 0.8f * p.tone.coerceIn(0f, 1f))
    val cloth = when (p.shape) {
        PatronShape.Hat -> Felts[pick(p.id, 5, Felts.size)]
        else -> shade(Garments[pick(p.id, 9, Garments.size)], 0.75f + 0.5f * p.tone.coerceIn(0f, 1f))
    }
    val accent = when (p.shape) {
        PatronShape.Hat -> Color(0xFF141110)
        PatronShape.Hood -> shade(garment, 0.7f)
        else -> shade(cloth, 1.25f)
    }
    val popcorn = p.prop == PatronProp.Popcorn
    return CrowdInk(
        garment = up(garment),
        hair = up(Hairs[pick(p.id, 1, Hairs.size)]),
        skin = up(Skins[pick(p.id, 2, Skins.size)]),
        cloth = up(cloth),
        accent = up(accent),
        legs = up(Trousers[pick(p.id, 4, Trousers.size)]),
        propA = up(if (popcorn) Color(0xFF7A2A26) else Color(0xFF6E6A66)),
        propB = up(if (popcorn) Color(0xFFC9B27A) else Color(0xFF4A4A4E)),
        phone = charcoal,
    )
}

/**
 * The light on a person's back at ([x], [y]), from the same terms as the hall's light map (the shader in
 * AuditoriumShaders.desktop.kt): the room's house light in full, but only a share of the screen's spill and the stage
 * wash, which fall on the side of them facing the screen. Never the picture's full light, so a head in front of the
 * screen is a true silhouette.
 */
internal fun crowdLightAt(map: AuditoriumLightMap, w: Float, h: Float, x: Float, y: Float): Color {
    val u = x / max(w, 1f)
    val v = y / max(h, 1f)
    val cvx = (u - 0.5f) * 1.05f
    val cvy = (v - 0.45f) * 1.25f
    val room = (1f - 0.96f * (cvx * cvx + cvy * cvy)).coerceIn(0.2f, 1f)
    val amb = map.ambient * room
    var r = map.ambientTint.red * amb
    var g = map.ambientTint.green * amb
    var b = map.ambientTint.blue * amb
    val s = map.screen
    val qx = max(abs(x - s.center.x) - s.width / 2f, 0f)
    val qy = max(abs(y - s.center.y) - s.height / 2f, 0f)
    val dd = sqrt(qx * qx + qy * qy) / max(s.height, 1f)
    val spill = map.spill * 0.22f / (1f + 7f * dd * dd)
    val spillTint = spillTintAt(map, x) // fork:auditorium screen-light
    r += spillTint.red * spill
    g += spillTint.green * spill
    b += spillTint.blue * spill
    val st = map.stageArea
    val svx = (x - st.center.x) / max(st.width / 2f, 1f)
    val svy = (y - st.center.y) / max(st.height / 2f, 1f)
    val stage = map.stage * 0.35f * exp(-(svx * svx + svy * svy) * 1.3f)
    r += map.stageTint.red * stage
    g += map.stageTint.green * stage
    b += map.stageTint.blue * stage
    val reach = max(map.sconceReach, 1f)
    for (i in 0 until min(4, map.sconces.size)) {
        val c = map.sconces[i]
        val vx = (x - c.x) / (reach * 0.75f)
        val vy = (y - c.y) / (reach * 1.5f)
        val k = map.sconce * 0.6f * exp(-(vx * vx + vy * vy))
        r += map.sconceTint.red * k
        g += map.sconceTint.green * k
        b += map.sconceTint.blue * k
    }
    return Color(r.coerceIn(0f, 1f), g.coerceIn(0f, 1f), b.coerceIn(0f, 1f))
}

// ---------------------------------------------------------------------------------------------------------------
// One frame of the crowd.
// ---------------------------------------------------------------------------------------------------------------

/** One person placed for this frame, in the hall's pixels. */
private class CrowdFig(
    val patron: Patron,
    val pose: PatronPose,
    /** Painter's slot: -1 by the screen, 2r seated in row r (drawn before seat row r), 2r+1 walking behind it. */
    val slot: Int,
    val x: Float,
    val y: Float,
    val k: Float,
    val seatW: Float,
    /** Upper body raised, in figure units (standing, and the tall one sitting up). */
    val lift: Float,
    /** Bob upward, in figure units. */
    val bobUp: Float,
    val legs: Boolean,
    val headScale: Float,
    val alpha: Float,
    /** Below this y the person is hidden by the seat backs in front of them (the after-light pass stops there). */
    val clipY: Float,
    val art: HeadArt,
    /** 1 holds things on the right, -1 on the left. */
    val side: Float,
) {
    val shoulderY: Float get() = SHOULDER_Y - lift - bobUp
    val hipsY: Float get() = shoulderY + HIP_DROP
    /** The head's centre, in world pixels (near enough: leaning ignored). */
    val headX: Float get() = x + k * pose.turn.coerceIn(-1f, 1f) * 0.035f
    val headY: Float get() = y + k * (shoulderY + HEAD_ABOVE)
}

/**
 * The crowd for one frame of the hall: the plan, the poses and where everyone lands. Cheap to build every frame (one
 * small object per person); the hall builds it inside its draw.
 */
internal class CrowdDraw(
    val geometry: CrowdGeometry,
    val plan: CrowdPlan,
    val frame: CrowdFrame,
    val moment: CrowdMoment,
    /** The hall's shaped house light (as the light map uses it) and the picture's level, 0..1. */
    val house: Float,
    val picture: Float,
    /** fork:auditorium screen-light - the screen's light on the rims: their strength and colour (null: as before). */
    val rimGain: Float = 1f,
    val rimFilter: ColorFilter? = null,
    /** fork:auditorium seat - bands from this slot back are behind you, so not drawn (2 x your row). */
    val hideFromSlot: Int = Int.MAX_VALUE,
) {
    private val figs: List<CrowdFig> = buildFigs()

    private fun buildFigs(): List<CrowdFig> {
        val g = geometry
        val out = ArrayList<CrowdFig>(plan.patrons.size)
        if (g.rows.isEmpty()) return out
        val spot = CrowdSpot()
        val n = min(plan.patrons.size, frame.poses.size)
        for (i in 0 until n) {
            val patron = plan.patrons[i]
            val pose = frame.poses[i]
            val alpha = pose.visible.coerceIn(0f, 1f)
            if (alpha <= 0.003f) continue
            g.place(pose.row, pose.col, spot)
            val kid = patron.shape == PatronShape.Kid
            val rise = pose.rise.coerceIn(0f, 1f)
            val k = spot.seatW * patron.size.coerceIn(0.6f, 1.5f) * K_SCALE * (if (kid) 0.74f else 1f)
            var y = spot.y + if (kid) spot.seatW * 0.10f * (1f - rise) else 0f
            val art = g.shapes.head(patron.shape)
            val headScale = if (patron.tall) 1.15f else 1f
            val bobUp = pose.bob * HEAD_H
            var lift = rise * STAND_LIFT
            fun headTop(liftNow: Float): Float = SHOULDER_Y - liftNow - bobUp + HEAD_ABOVE + art.top * headScale
            if (patron.tall) {
                // Sits up so their head covers the bottom of the screen; sinks below its edge as they slouch.
                val s = g.screen
                val want = s.bottom + (-0.075f + 0.11f * pose.slouch.coerceIn(0f, 1f)) * s.height
                val natural = y + k * headTop(lift)
                lift += ((natural - want) / k).coerceIn(-0.35f, 0.75f)
            }
            if (moment.videoOnScreen) {
                // Nothing may be drawn over the video surface: anyone whose head would reach the screen sinks below it.
                val s = g.screen
                val top = y + k * headTop(lift)
                val half = 0.5f * k * max(headScale, 1f)
                val limit = s.bottom + 2f * g.px
                if (spot.x + half > s.left && spot.x - half < s.right && top < limit) y += limit - top
            }
            val row = pose.row
            val r = round(row)
            val slot = when {
                row < -ROW_EPS -> -1
                row > g.last + ROW_EPS -> g.maxSlot
                abs(row - r) <= ROW_EPS -> 2 * r.toInt().coerceIn(0, g.last)
                else -> 2 * floor(row).toInt() + 1
            }
            if (slot >= hideFromSlot) continue // fork:auditorium seat
            val clipY = when {
                slot >= g.maxSlot -> g.h * 3f
                slot % 2 == 0 -> g.topLine(slot / 2, spot.x)
                else -> g.topLine((slot + 1) / 2, spot.x)
            }
            out += CrowdFig(
                patron = patron,
                pose = pose,
                slot = slot,
                x = spot.x,
                y = y,
                k = k,
                seatW = spot.seatW,
                lift = lift,
                bobUp = bobUp,
                legs = rise > 0.3f && slot % 2 != 0,
                headScale = headScale,
                alpha = alpha,
                clipY = clipY,
                art = art,
                side = if (pick(patron.id, 7, 2) == 0) 1f else -1f,
            )
        }
        return out
    }

    /**
     * The albedo pass with the seats: for each band, front to back, the people in it and then (for a seat row) the
     * seat backs of that row on top of them. [drawSeatRow] draws seat row r.
     */
    fun drawWithSeats(scope: DrawScope, drawSeatRow: DrawScope.(Int) -> Unit) = with(scope) {
        val g = geometry
        guarded {
            for (s in -1..g.maxSlot) {
                for (f in figs) {
                    if (f.slot != s) continue
                    faded(f) { drawFigure(f, albedoInk(f.patron, house, g.charcoal), moment.timeSec) }
                }
                if (s >= 0 && s % 2 == 0) drawSeatRow(this, s / 2)
            }
        }
    }

    /**
     * The after-light pass, front to back: each band's people again (above their seat backs) in the light where they
     * sit, then the screen's rim on their heads and shoulders, phones, torches and popcorn, then [drawRowRims] for a
     * seat row (its seat tops catching the light).
     */
    fun drawLight(scope: DrawScope, map: AuditoriumLightMap, drawRowRims: DrawScope.(Int) -> Unit) = with(scope) {
        val g = geometry
        val rimBase = (0.35f * picture + 0.10f * house) * rimGain // fork:auditorium screen-light
        guarded {
            for (s in -1..g.maxSlot) {
                for (f in figs) {
                    if (f.slot != s) continue
                    val light = crowdLightAt(map, g.w, g.h, f.headX, f.y + f.k * f.shoulderY)
                    val ink = albedoInk(f.patron, house, g.charcoal).lit(light, f.pose.phone)
                    clipRect(left = -g.w, top = -g.h, right = 2f * g.w, bottom = f.clipY) {
                        faded(f) { drawFigure(f, ink, moment.timeSec) }
                    }
                }
                if (rimBase > 0.002f) {
                    for (f in figs) if (f.slot == s) drawRim(f, rimBase)
                }
                for (f in figs) if (f.slot == s) drawGlows(f)
                if (s >= 0 && s % 2 == 0) drawRowRims(this, s / 2)
            }
        }
    }

    /** With a video on the screen, nothing of the crowd may land inside the screen's rectangle. */
    private inline fun DrawScope.guarded(block: DrawScope.() -> Unit) {
        if (moment.videoOnScreen) {
            val s = geometry.screen
            clipRect(left = s.left, top = s.top, right = s.right, bottom = s.bottom, clipOp = ClipOp.Difference) { block() }
        } else {
            block()
        }
    }

    /** A person fading in or out is drawn into a layer, so their overlapping parts fade as one. */
    private inline fun DrawScope.faded(f: CrowdFig, block: DrawScope.() -> Unit) {
        if (f.alpha >= 0.995f) {
            block()
            return
        }
        val k = f.k * max(f.headScale, 1f)
        val bounds = Rect(f.x - 1.2f * k, f.y + k * (f.shoulderY - 0.8f), f.x + 1.2f * k, f.y + k * (FLOOR_Y + 0.2f))
        val paint = geometry.layerPaint
        paint.alpha = f.alpha
        drawIntoCanvas { it.saveLayer(bounds, paint) }
        block()
        drawIntoCanvas { it.restore() }
    }

    private fun DrawScope.drawFigure(f: CrowdFig, ink: CrowdInk, timeSec: Float) {
        val sh = geometry.shapes
        val p = f.pose
        val turn = p.turn.coerceIn(-1f, 1f)
        val shoulderY = f.shoulderY
        val hipsY = f.hipsY
        withTransform({
            translate(f.x, f.y)
            scale(f.k, f.k, Offset.Zero)
        }) {
            if (f.legs) drawLegs(f, hipsY, ink.legs, timeSec)
            withTransform({ rotate(p.lean.coerceIn(-1f, 1f) * LEAN_DEG, Offset(0f, hipsY)) }) {
                withTransform({ translate(0f, shoulderY) }) {
                    // Held in front of them: hidden by their body where it overlaps, showing beside their shoulder.
                    when (f.patron.prop) {
                        PatronProp.Popcorn -> withTransform({ scale(f.side, 1f, Offset.Zero) }) {
                            drawPath(sh.tub, ink.propA)
                            drawPath(sh.corn, ink.propB)
                        }
                        PatronProp.Drink -> withTransform({ scale(f.side, 1f, Offset.Zero) }) {
                            drawPath(sh.cup, ink.propA)
                            drawPath(sh.lid, ink.propB)
                        }
                        else -> Unit
                    }
                    withTransform({ translate(turn * 0.02f, 0f) }) { drawPath(sh.neck, ink.skin) }
                    withTransform({ scale(1f - 0.16f * abs(turn), 1f, Offset.Zero) }) { drawPath(sh.body, ink.garment) }
                    if (p.phone > 0.02f) {
                        // Held up by the face: the head hides most of it.
                        drawRoundRect(
                            color = ink.phone,
                            topLeft = Offset(f.side * 0.19f - 0.0425f, -0.375f),
                            size = Size(0.085f, 0.15f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(0.016f, 0.016f),
                        )
                    }
                    withTransform({
                        translate(turn * 0.035f, HEAD_ABOVE)
                        rotate(turn * 7f, Offset(0f, 0.2f))
                        scale(f.headScale, f.headScale, Offset.Zero)
                    }) {
                        for (part in f.art.parts) drawPath(part.path, ink.of(part.ink))
                        val profile = ((abs(turn) - 0.35f) / 0.3f).coerceIn(0f, 1f)
                        if (profile > 0f && f.patron.shape != PatronShape.Hood) {
                            withTransform({ scale(if (turn < 0f) -1f else 1f, 1f, Offset.Zero) }) {
                                drawPath(sh.nose, ink.skin, alpha = profile)
                            }
                        }
                    }
                }
            }
        }
    }

    /** Walking legs (only where no seat back hides them): a gentle stride, one heel lifting as the other plants. */
    private fun DrawScope.drawLegs(f: CrowdFig, hipsY: Float, color: Color, timeSec: Float) {
        val len = FLOOR_Y - hipsY
        if (len <= 0.05f) return
        val stride = f.pose.rise.coerceIn(0f, 1f)
        val phase = sin(timeSec * 2f * PI.toFloat() * 0.9f + f.patron.id * 1.7f) * stride
        for (leg in intArrayOf(-1, 1)) {
            val s = leg.toFloat()
            val heel = max(0f, s * phase) * 0.07f
            withTransform({
                translate(s * 0.13f, hipsY)
                rotate(s * phase * 5f, Offset.Zero)
                scale(1f, len - heel, Offset.Zero)
            }) {
                drawPath(geometry.shapes.leg, color)
            }
        }
    }

    /**
     * The screen's light on the edge of a head and shoulders: the shape minus itself shifted away from the screen,
     * leaving a thin crescent on the side facing the light, filled with a tint that fades downward.
     */
    private fun DrawScope.drawRim(f: CrowdFig, base: Float) {
        val g = geometry
        val rr = if (g.last > 0) (f.pose.row / g.last).coerceIn(0f, 1.4f) else 0f
        val near = 1.15f - 0.45f * rr
        val a = (base * near * f.alpha).coerceIn(0f, 0.75f)
        if (a <= 0.003f) return
        val turn = f.pose.turn.coerceIn(-1f, 1f)
        var ux = g.screen.center.x - f.headX
        var uy = g.screen.center.y - f.headY
        val len = sqrt(ux * ux + uy * uy)
        if (len < 1f) {
            ux = 0f
            uy = -1f
        } else {
            ux /= len
            uy /= len
        }
        val ox = -ux * RIM_T
        val oy = -uy * RIM_T
        clipRect(left = -g.w, top = -g.h, right = 2f * g.w, bottom = f.clipY) {
            withTransform({
                translate(f.x, f.y)
                scale(f.k, f.k, Offset.Zero)
                rotate(f.pose.lean.coerceIn(-1f, 1f) * LEAN_DEG, Offset(0f, f.hipsY))
                translate(0f, f.shoulderY)
            }) {
                withTransform({ scale(1f - 0.16f * abs(turn), 1f, Offset.Zero) }) {
                    crescent(g.shapes.body, ox, oy, g.bodyRim, a * 0.8f, Rect(-0.6f, -0.2f, 0.6f, 0.9f))
                }
                withTransform({
                    translate(turn * 0.035f, HEAD_ABOVE)
                    rotate(turn * 7f, Offset(0f, 0.2f))
                    scale(f.headScale, f.headScale, Offset.Zero)
                }) {
                    crescent(f.art.outline, ox, oy, g.headRim, a, Rect(-0.45f, -0.5f, 0.45f, 0.55f))
                }
            }
        }
    }

    private fun DrawScope.crescent(path: Path, dx: Float, dy: Float, brush: Brush, alpha: Float, area: Rect) {
        withTransform({
            clipPath(path)
            translate(dx, dy)
            clipPath(path, ClipOp.Difference)
            translate(-dx, -dy)
        }) {
            drawRect(brush, topLeft = area.topLeft, size = area.size, alpha = alpha, colorFilter = rimFilter, blendMode = BlendMode.Plus) // fork:auditorium screen-light
        }
    }

    /** A soft glow: the unit radial [brush] stretched to [rx] x [ry] at ([cx], [cy]), added to the light. */
    private fun DrawScope.glow(brush: Brush, cx: Float, cy: Float, rx: Float, ry: Float, alpha: Float) {
        if (alpha <= 0.002f || rx <= 0.1f || ry <= 0.1f) return
        withTransform({
            translate(cx, cy)
            scale(rx, ry, Offset.Zero)
        }) {
            drawCircle(brush, radius = 1f, center = Offset.Zero, alpha = alpha.coerceAtMost(1f), blendMode = BlendMode.Plus)
        }
    }

    private fun DrawScope.drawGlows(f: CrowdFig) {
        val g = geometry
        val p = f.pose
        val k = f.k
        val shoulderWorld = f.y + k * f.shoulderY
        // A phone's cold light round their face (the screen itself is drawn with the person).
        if (p.phone > 0.02f) {
            val px = f.x + k * f.side * 0.19f
            val py = shoulderWorld - k * 0.30f
            glow(g.coldGlow, px, py, k * 0.55f, k * 0.5f, 0.38f * p.phone * f.alpha)
            glow(g.coldGlow, px, py, k * 0.09f, k * 0.12f, 0.55f * p.phone * f.alpha)
        }
        // Popcorn catching the house lights.
        if (f.patron.prop == PatronProp.Popcorn) {
            val a = (0.16f * house + 0.06f * picture) * f.alpha
            glow(g.popGlow, f.x + k * f.side * 0.48f, shoulderWorld - k * 0.17f, k * 0.15f, k * 0.06f, a)
        }
        // A latecomer's torch: the lamp, a faint cone, a pool on the floor ahead and spill on the seats round it.
        if (p.torch > 0.01f) {
            val t = p.torch.coerceIn(0f, 1f) * f.alpha
            val hx = f.x + k * f.side * 0.30f
            val hy = shoulderWorld + k * 0.32f
            val spot = CrowdSpot()
            val inAisle = f.slot % 2 != 0
            if (inAisle) {
                g.place(p.row + (if (f.patron.fromFront) 0.7f else -0.7f), p.col, spot)
            } else {
                val dir = if (p.turn > 0.1f) 1f else if (p.turn < -0.1f) -1f else 0f
                g.place(p.row, p.col + dir * 1.2f, spot)
            }
            val sw = spot.seatW
            val poolX = spot.x
            val poolY = if (inAisle) spot.y + FLOOR_Y * sw * K_SCALE else spot.y + 0.5f * sw
            val rx = sw * (if (inAisle) 0.9f else 1.1f)
            val ry = sw * (if (inAisle) 0.28f else 0.42f)
            val warm = Color(1f, 0.92f, 0.78f)
            val cone = Path().apply {
                moveTo(hx, hy)
                lineTo(poolX - rx * 0.75f, poolY)
                lineTo(poolX + rx * 0.75f, poolY)
                close()
            }
            val top = min(hy, poolY)
            val bottom = max(hy, poolY) + 1f
            drawPath(
                cone,
                Brush.verticalGradient(
                    listOf(warm.copy(alpha = if (hy <= poolY) 0.14f else 0.03f), warm.copy(alpha = if (hy <= poolY) 0.03f else 0.14f)),
                    startY = top, endY = bottom,
                ),
                alpha = t,
                blendMode = BlendMode.Plus,
            )
            glow(g.warmGlow, poolX, poolY, rx, ry, 0.55f * t)
            glow(g.warmGlow, poolX, poolY, rx * 2.6f, ry * 2.8f, 0.14f * t)
            glow(g.warmGlow, hx, hy, k * 0.12f, k * 0.12f, 0.7f * t)
            drawCircle(Color(1f, 0.97f, 0.9f), radius = max(1f, k * 0.018f), center = Offset(hx, hy), alpha = t)
        }
    }
}
