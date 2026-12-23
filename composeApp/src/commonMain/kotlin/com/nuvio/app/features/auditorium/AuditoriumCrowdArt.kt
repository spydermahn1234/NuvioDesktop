package com.nuvio.app.features.auditorium
// FORK (Spyder): Nick's Auditorium crowd (people fill the hall before the film), not in UmbraProjects. See CLAUDE.md.

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin

/*
 * fork:auditorium crowd - the people, drawn flat (fork:premiere, the fan-art look).
 *
 * Every silhouette is a few procedural paths built once per shape (in units of one seat width) and drawn per person
 * with a translate, a scale and a rotation, so a full hall is a few hundred path draws a frame and no allocation
 * beyond small objects. A person is drawn twice: in the light of the screen, and once more in black a hair lower, which
 * leaves a thin lit edge along the top of their head and shoulders. No gradients and no glows.
 *
 * Row by row from the screen to the camera with the seat backs, so each person is hidden by their own seat back and hides
 * the rows in front of them.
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
    /** Where the camera goes in to: the middle of the screen. */
    val eye: Offset,
) {
    val cx = w / 2f
    val last = rows.size - 1
    val maxSlot = 2 * max(last, 0) + 1
    val shapes = CrowdShapes()
    val layerPaint = Paint()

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

private val PhoneScreen = Color(0.84f, 0.91f, 1f)

private fun pick(id: Int, salt: Int, n: Int): Int {
    var x = id * 0x2C1B3C6D + salt * 0x297A2D39
    x = x xor (x ushr 15)
    x *= 0x5851F42D
    x = x xor (x ushr 13)
    return ((x % n) + n) % n
}

/**
 * The hall's light for one frame, flat: what falls on people and seats, row by row darker toward you, in the colour of
 * the side of the picture that they sit at. `side` is -1 at the left wall, 0 in the middle, 1 at the right wall.
 */
internal class CrowdLight(private val left: Color, private val all: Color, private val right: Color, val torch: Color) {
    /** The thin lit top edge. */
    fun edge(row: Float, side: Float): Color = tone(0.62f, row, side)
    /** The seat backs. */
    fun back(row: Float, side: Float): Color = tone(BACK, row, side)
    /** A person's shoulders: a step over the seats, so that they stand off them. */
    fun shoulders(row: Float, side: Float): Color = tone(SHOULDERS, row, side)

    private fun tone(k: Float, row: Float, side: Float): Color {
        val s = side.coerceIn(-1f, 1f)
        val to = if (s < 0f) left else right
        val t = abs(s)
        val b = k * (1f - 0.13f * row.coerceIn(-1f, 5f))
        fun mix(a: Float, c: Float) = ((a + (c - a) * t) * b).coerceIn(0f, 1f)
        return Color(mix(all.red, to.red), mix(all.green, to.green), mix(all.blue, to.blue))
    }

    private companion object {
        const val BACK = 0.19f
        const val SHOULDERS = 0.31f
    }
}

/** Rows nearer to you leave the picture faster than the screen grows, as they do when one walks toward it. */
internal fun rowDepth(row: Float, camera: Float): Float = camera.pow(0.55f * row.coerceIn(0f, 5f))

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
    /** How far the camera has gone in: 1 at the seat. */
    val camera: Float = 1f,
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

    /** Everyone and the seat backs, from the screen to the camera. [drawSeatRow] draws seat row r on top of its people. */
    fun draw(scope: DrawScope, light: CrowdLight, drawSeatRow: DrawScope.(Int) -> Unit) = with(scope) {
        val g = geometry
        guarded {
            for (s in -1..g.maxSlot) {
                for (f in figs) {
                    if (f.slot != s) continue
                    val depth = rowDepth(f.pose.row, camera)
                    scale(depth, depth, g.eye) {
                        clipRect(left = -g.w, top = -g.h, right = 2f * g.w, bottom = f.clipY) {
                            faded(f) {
                                val side = (f.x - g.cx) / (g.w / 2f)
                                val edge = light.edge(f.pose.row, side)
                                val shoulders = light.shoulders(f.pose.row, side)
                                val rim = max(1.2f, RIM_T * f.k)
                                drawFigure(f, edge, edge, edge, lit = true)
                                // The dark goes away from the screen as well as down: they are lit on the side it is at.
                                translate(left = rim * 0.8f * (side * 3f).coerceIn(-1f, 1f), top = rim) { drawFigure(f, Color.Black, shoulders, edge, lit = false) }
                            }
                            drawPhone(f)
                        }
                        drawTorch(f, light.torch)
                    }
                }
                if (s >= 0 && s % 2 == 0) drawSeatRow(this, s / 2)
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

    /** The whole person, head and legs in [ink] and the shoulders in [body]; the popcorn and the cup keep a little of the [edge]'s light when not [lit]. */
    private fun DrawScope.drawFigure(f: CrowdFig, ink: Color, body: Color, edge: Color, lit: Boolean) {
        val sh = geometry.shapes
        val p = f.pose
        val turn = p.turn.coerceIn(-1f, 1f)
        val shoulderY = f.shoulderY
        val hipsY = f.hipsY
        val held = if (lit) ink else Color(edge.red * 0.35f, edge.green * 0.35f, edge.blue * 0.35f, 1f)
        withTransform({
            translate(f.x, f.y)
            scale(f.k, f.k, Offset.Zero)
        }) {
            if (f.legs) drawLegs(f, hipsY, ink)
            withTransform({ rotate(p.lean.coerceIn(-1f, 1f) * LEAN_DEG, Offset(0f, hipsY)) }) {
                withTransform({ translate(0f, shoulderY) }) {
                    // Held in front of them: hidden by their body where it overlaps, showing beside their shoulder.
                    when (f.patron.prop) {
                        PatronProp.Popcorn -> withTransform({ scale(f.side, 1f, Offset.Zero) }) {
                            drawPath(sh.tub, ink)
                            drawPath(sh.corn, held)
                        }
                        PatronProp.Drink -> withTransform({ scale(f.side, 1f, Offset.Zero) }) {
                            drawPath(sh.cup, held)
                            drawPath(sh.lid, ink)
                        }
                        else -> Unit
                    }
                    withTransform({ translate(turn * 0.02f, 0f) }) { drawPath(sh.neck, ink) }
                    withTransform({ scale(1f - 0.16f * abs(turn), 1f, Offset.Zero) }) { drawPath(sh.body, body) }
                    withTransform({
                        translate(turn * 0.035f, HEAD_ABOVE)
                        rotate(turn * 7f, Offset(0f, 0.2f))
                        scale(f.headScale, f.headScale, Offset.Zero)
                    }) {
                        drawPath(f.art.outline, ink)
                        val profile = ((abs(turn) - 0.35f) / 0.3f).coerceIn(0f, 1f)
                        if (profile > 0f && f.patron.shape != PatronShape.Hood) {
                            withTransform({ scale(if (turn < 0f) -1f else 1f, 1f, Offset.Zero) }) { drawPath(sh.nose, ink, alpha = profile) }
                        }
                    }
                }
            }
        }
    }

    /** Walking legs (only where no seat back hides them): a gentle stride, one heel lifting as the other plants. */
    private fun DrawScope.drawLegs(f: CrowdFig, hipsY: Float, color: Color) {
        val len = FLOOR_Y - hipsY
        if (len <= 0.05f) return
        val stride = f.pose.rise.coerceIn(0f, 1f)
        val phase = sin(moment.timeSec * 2f * PI.toFloat() * 0.9f + f.patron.id * 1.7f) * stride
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

    /** A phone held up beside the face: a small flat lit rectangle, all the light it gives. */
    private fun DrawScope.drawPhone(f: CrowdFig) {
        val a = f.pose.phone.coerceIn(0f, 1f) * f.alpha
        if (a <= 0.02f) return
        val k = f.k
        drawRect(
            PhoneScreen,
            topLeft = Offset(f.x + k * (f.side * 0.24f - 0.045f), f.y + k * (f.shoulderY - 0.40f)),
            size = Size(k * 0.09f, k * 0.15f), alpha = 0.85f * a,
        )
    }

    /** A latecomer's torch: a flat cone and the flat pool it makes on the floor ahead. */
    private fun DrawScope.drawTorch(f: CrowdFig, color: Color) {
        val p = f.pose
        if (p.torch <= 0.01f) return
        val g = geometry
        val t = p.torch.coerceIn(0f, 1f) * f.alpha
        val hx = f.x + f.k * f.side * 0.30f
        val hy = f.y + f.k * f.shoulderY + f.k * 0.32f
        val spot = CrowdSpot()
        val inAisle = f.slot % 2 != 0
        if (inAisle) {
            g.place(p.row + (if (f.patron.fromFront) 0.7f else -0.7f), p.col, spot)
        } else {
            val dir = if (p.turn > 0.1f) 1f else if (p.turn < -0.1f) -1f else 0f
            g.place(p.row, p.col + dir * 1.2f, spot)
        }
        val sw = spot.seatW
        val poolY = if (inAisle) spot.y + FLOOR_Y * sw * K_SCALE else spot.y + 0.5f * sw
        val rx = sw * (if (inAisle) 0.8f else 0.9f)
        val ry = sw * (if (inAisle) 0.24f else 0.34f)
        val cone = Path().apply {
            moveTo(hx, hy)
            lineTo(spot.x - rx * 0.8f, poolY)
            lineTo(spot.x + rx * 0.8f, poolY)
            close()
        }
        drawPath(cone, color, alpha = 0.10f * t)
        drawOval(color, topLeft = Offset(spot.x - rx, poolY - ry), size = Size(rx * 2f, ry * 2f), alpha = 0.22f * t)
        drawCircle(color, radius = max(1.5f, f.k * 0.022f), center = Offset(hx, hy), alpha = t)
    }
}
