package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.FanartShowRules.Box
import kotlin.math.abs
import kotlin.math.roundToInt

/** Source-space measurements. The crop is applied only when framing the actual screen. */
internal object StageVision {
    const val COLS = 16
    const val ROWS = 9
    data class Eyes(val x: Float, val y: Float, val tilt: Float, val turn: Float) {
        fun encode() = listOf(x,y,tilt,turn).joinToString(",") { (it * 10000).roundToInt().toString() }
    }

    fun eyes(face: Box, marks: FloatArray?): Eyes? {
        if (marks == null || marks.size < 6 || marks.any { !it.isFinite() || it !in 0f..1f }) return null
        val w = face.right - face.left
        val h = face.bottom - face.top
        if (w <= 0f || h <= 0f) return null
        val span = abs(marks[2] - marks[0])
        val x = (marks[0] + marks[2]) * .5f
        val y = (marks[1] + marks[3]) * .5f
        if (span / w !in .13f..0.88f || (y-face.top)/h !in .1f..0.69f ||
            x !in face.left..face.right || marks[5] < y || marks[5] > face.bottom) return null
        val tilt = (marks[3] - marks[1]) / h * (if (marks[2] >= marks[0]) 1f else -1f)
        if (abs(tilt) > .35f) return null
        return Eyes(x,y,tilt,((marks[4]-x)/span).coerceIn(-1f,1f))
    }

    fun decodeEyes(s: String?): Eyes? {
        val a = s?.split(',')?.map { (it.toIntOrNull() ?: return null) / 10000f } ?: return null
        if (a.size != 4 || a[0] !in 0f..1f || a[1] !in 0f..1f || abs(a[2]) > .35f || abs(a[3]) > 1f) return null
        return Eyes(a[0],a[1],a[2],a[3])
    }

    // A single background pass reduces the neural saliency map and the measured illumination
    // to 144 cells. No photograph pixels, inference sessions or tensors in the show plan.
    data class Field(val grid: String, val lightSide: Float) {
        fun encode() = grid + "," + (lightSide * 1000).roundToInt()
    }

    fun decodeField(s: String?): Field? {
        if (s == null) return null
        val grid = s.substringBefore(',')
        val side = s.substringAfter(',', "").toIntOrNull() ?: return null
        return if (grid.length == COLS * ROWS && grid.all { it in '0'..'9' } && side in -1000..1000)
            Field(grid, side / 1000f) else null
    }

    fun analyse(map: FloatArray?, light: FloatArray): Field? {
        if (light.size != ROWS * COLS || light.any { !it.isFinite() }) return null
        val salience = FloatArray(light.size)
        val counts = IntArray(light.size)
        if (map != null) {
            val side = kotlin.math.sqrt(map.size.toDouble()).toInt()
            if (side > 0 && side * side == map.size) for (i in map.indices) {
                val cell = (i / side * ROWS / side) * COLS + (i % side * COLS / side)
                if (map[i].isFinite()) {
                    salience[cell] += map[i].coerceIn(0f,1f)
                    counts[cell]++
                }
            }
        }
        var balance = 0f
        val grid = buildString {
            for (i in light.indices) {
                val x = i % COLS
                val value = light[i].coerceIn(0f,1f)
                val edge = if (x == 0) 0f else abs(value - light[i-1])
                val detail = edge + if (i < COLS) 0f else abs(value - light[i-COLS])
                val busy = .68f * salience[i] / counts[i].coerceAtLeast(1) + .22f * detail + .1f * value
                append((busy.coerceIn(0f,1f) * 9).roundToInt())
                balance += if (x < COLS/2) -value else value
            }
        }
        return Field(grid, (balance * 2f / light.size).coerceIn(-1f,1f))
    }

    /** Reuse this projection for all layout candidates on one photograph. */
    class Projection(f: PictureFacts, frame: PictureFrame, tall: Float) {
        private val scale = maxOf(1920f / f.width, tall / f.height) * frame.scale
        private val width = f.width * scale
        private val height = f.height * scale
        private val left = (1920f - width) / 2f + frame.x
        private val top = (tall - height) / 2f + frame.y
        private val grid = f.field?.grid
        val eyes = f.eyes?.let { it.copy(x = left + width * it.x, y = top + height * it.y) }
            ?.takeIf { it.x in 0f..1920f && it.y in 0f..tall }
        fun attention(box: Box): Float {
            val cells = grid ?: return 0f
            if (width <= 0f || height <= 0f) return 0f
            var sum = 0
            for (i in 0..4) {
                val x = box.left + (box.right - box.left) * (.1f + i * .2f)
                val col = ((x - left) * COLS / width).toInt().coerceIn(0, COLS-1)
                for (j in 1..2) {
                    val y = box.top + (box.bottom - box.top) * j / 3f
                    val row = ((y - top) * ROWS / height).toInt().coerceIn(0, ROWS-1)
                    sum += cells[row * COLS + col] - '0'
                }
            }
            return sum / 90f
        }
    }
}
