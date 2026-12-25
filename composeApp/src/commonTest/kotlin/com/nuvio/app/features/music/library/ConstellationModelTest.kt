package com.nuvio.app.features.music.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConstellationModelTest {
    private fun artist(id: String, vararg genres: String, favourite: Boolean = false) =
        LibraryArtist(id = id, name = id, genres = genres.toList(), favourite = favourite)

    private val library = listOf(
        artist("a1", "shoegaze", "dream pop"),
        artist("a2", "shoegaze", "ambient"),
        artist("a3", "shoegaze", "noise rock"),
        artist("b1", "death metal", "thrash metal"),
        artist("b2", "death metal", "black metal"),
        artist("n1"), // no tags: not placed
    )

    @Test
    fun squareCanvasUsesTheWholeBox() {
        val f = mapFrame(400f, 400f)
        assertEquals(0f, f.left)
        assertEquals(0f, f.top)
        assertEquals(400f, f.x(1.0))
        assertEquals(200f, f.y(0.5))
        assertEquals(40f, f.radius(0.1))
    }

    @Test
    fun wideCanvasIsStretchedOnlyUpToTheCapAndCentred() {
        val f = mapFrame(1600f, 500f)
        assertEquals(800f, f.width, 0.001f) // 500 * 1.6
        assertEquals(500f, f.height)
        assertEquals(400f, f.left, 0.001f)
        assertEquals(400f, f.x(0.0), 0.001f)
        assertEquals(1200f, f.x(1.0), 0.001f)
        assertEquals(500f, f.unit) // radii follow the shorter side
    }

    @Test
    fun tallCanvasIsStretchedOnlyUpToTheCapAndCentred() {
        val f = mapFrame(300f, 900f)
        assertEquals(300f, f.width)
        assertEquals(480f, f.height, 0.001f) // 300 * 1.6
        assertEquals(210f, f.top, 0.001f)
    }

    @Test
    fun degenerateCanvasDoesNotBlowUp() {
        val f = mapFrame(0f, 0f)
        assertEquals(0f, f.x(0.5))
        assertEquals(0f, f.radius(0.5))
    }

}
