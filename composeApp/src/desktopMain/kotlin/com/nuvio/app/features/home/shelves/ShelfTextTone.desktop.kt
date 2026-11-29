// fork:shelf-home text-tone
package com.nuvio.app.features.home.shelves

import coil3.BitmapImage
import coil3.Image

internal actual fun sampleShelfBackdrop(image: Image): ShelfPixelGrid? {
    val bitmap = (image as? BitmapImage)?.bitmap ?: return null
    val (columns, rows) = ShelfToneRules.gridSize(bitmap.width, bitmap.height)
    if (columns == 0 || rows == 0) return null
    val argb = IntArray(columns * rows)
    repeat(rows) { row ->
        val y = ((row + 0.5f) * bitmap.height / rows).toInt().coerceIn(0, bitmap.height - 1)
        repeat(columns) { column ->
            val x = ((column + 0.5f) * bitmap.width / columns).toInt().coerceIn(0, bitmap.width - 1)
            argb[row * columns + column] = bitmap.getColor(x, y)
        }
    }
    return ShelfPixelGrid(columns, rows, argb, bitmap.width, bitmap.height)
}
