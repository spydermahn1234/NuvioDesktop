// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import java.io.File
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * fork:your-year - story slides at 1920x1080, density 1, eight saved into build/test-screenshots. No network art: every
 * picture goes through [TestPictures], which draws a generated bitmap for a fake "test:..." URL.
 */
@OptIn(ExperimentalComposeUiApi::class)
class YearStoryRenderTest {
    private val songs = listOf("Midnight City" to "M83", "Holocene" to "Bon Iver", "Dreams" to "Fleetwood Mac",
        "Archangel" to "Burial", "Teardrop" to "Massive Attack").map { (t, a) -> YearLine(t, a, "42 PLAYS") }
    private val shows = listOf("Severance", "The Bear", "Slow Horses", "Andor", "Shogun").map { YearLine(it, detail = "24 EPISODES") }
    private val artists = listOf("Bon Iver", "M83", "Burial", "Fleetwood Mac", "Massive Attack").map { YearLine(it, detail = "300 PLAYS") }
    private val genres = listOf("Thriller", "Drama", "Science Fiction", "Crime", "Comedy").map { YearLine(it, detail = "12 FILMS") }
    private val film = YearLine("Heat", "1995", "3 TIMES", tmdbId = 949)

    /** One step of every slide type (Top songs plays all five of its steps), in the story's order. */
    private val steps = buildList {
        val slide = { s: YearSlide, ms: Long -> add(YearStep(s, 0, ms)) }
        slide(YearSlide.MusicMinutes(YearFigure("4,210", "MINUTES", "1,032 PLAYS"), YearTimeline.IMPORTED_SOURCE), YearTimeline.SLIDE_MS)
        slide(YearSlide.TopArtists(artists), YearTimeline.LIST_MS)
        val top = YearSlide.TopSongs(songs)
        songs.indices.forEach { add(YearStep(top, it, YearTimeline.CLIP_MS)) }
        slide(YearSlide.MusicEra("THE 2010S", "62% OF YOUR PLAYS"), YearTimeline.SLIDE_MS)
        slide(YearSlide.MusicTopDay(YearLine("Holocene", "Bon Iver", "MARCH 14 · 212 MINUTES")), YearTimeline.SLIDE_MS)
        slide(YearSlide.FirstAndLast(songs[2], songs[0]), YearTimeline.SLIDE_MS)
        slide(YearSlide.FilmHours(YearFigure("96", "HOURS", "38 FILMS")), YearTimeline.SLIDE_MS)
        slide(YearSlide.FilmGenres(genres), YearTimeline.LIST_MS)
        slide(YearSlide.Rewatched(film), YearTimeline.SLIDE_MS)
        slide(YearSlide.LateNight(YearLine("Collateral", "2004", "STARTED AT 1:40 AM", tmdbId = 1538)), YearTimeline.SLIDE_MS)
        slide(YearSlide.BusiestMonth("OCTOBER"), YearTimeline.SLIDE_MS)
        slide(YearSlide.SeriesEpisodes(YearFigure("212", "EPISODES", "14 SHOWS")), YearTimeline.SLIDE_MS)
        slide(YearSlide.TopShows(shows), YearTimeline.LIST_MS)
        slide(YearSlide.Binge(YearLine("Severance", detail = "9 EPISODES IN ONE DAY", tmdbId = 95396)), YearTimeline.SLIDE_MS)
        slide(YearSlide.Finished(shows.take(3)), YearTimeline.LIST_MS)
        slide(YearSlide.Dropped(YearLine("Andor", detail = "2 OF 12 EPISODES", tmdbId = 83867)), YearTimeline.SLIDE_MS)
        slide(YearSlide.UsualHour("10 PM"), YearTimeline.SLIDE_MS)
        slide(YearSlide.Summary(2026, YearFigure("4,210", "MINUTES"), YearFigure("38", "FILMS"), YearFigure("212", "EPISODES")), 0L)
    }

    /** Each slide type's number; exhaustive, so a new type fails to compile here until it is added to [steps]. */
    private fun kind(slide: YearSlide): Int = when (slide) {
        is YearSlide.MusicMinutes -> 0
        is YearSlide.TopArtists -> 1
        is YearSlide.TopSongs -> 2
        is YearSlide.MusicEra -> 3
        is YearSlide.MusicTopDay -> 4
        is YearSlide.FirstAndLast -> 5
        is YearSlide.FilmHours -> 6
        is YearSlide.FilmGenres -> 7
        is YearSlide.Rewatched -> 8
        is YearSlide.LateNight -> 9
        is YearSlide.BusiestMonth -> 10
        is YearSlide.SeriesEpisodes -> 11
        is YearSlide.TopShows -> 12
        is YearSlide.Binge -> 13
        is YearSlide.Finished -> 14
        is YearSlide.Dropped -> 15
        is YearSlide.UsualHour -> 16
        is YearSlide.Summary -> 17
    }

    private fun first(kind: Int) = steps.indexOfFirst { kind(it.slide) == kind }

    private val noArt: @Composable (YearSlide, YearLine) -> YearPictures = { _, _ -> YearPictures(null, null, false) }

    /** Looked-up pictures for some of the steps' titles, as generated bitmaps; their backdrops are sharp. */
    private val pictures = mapOf(
        "Heat" to YearPictures("test:poster:949", "test:backdrop:949", sharp = true),
        "Collateral" to YearPictures("test:poster:1538", "test:backdrop:1538", sharp = true),
        "Bon Iver" to YearPictures("test:photo:bon-iver", "test:fanart:bon-iver", sharp = true),
    )

    private val withArt: @Composable (YearSlide, YearLine) -> YearPictures = { _, line -> pictures[line.title] ?: YearPictures(null, null, false) }

    /**
     * Frame times (ns) for the settled frame. The entrance and count-up (YearMotionRules: 400 and 900 ms) start on the
     * first frame their effect sees (the 0 frame, or at the latest the 1.5 s one), so by 3 s they have finished; the
     * last render repeats that time to draw the settled values (a single render can draw a layer's value from before
     * that frame's step: see HeroBackdropCrossfadeTest.renderSettled). The story's tick loop only moves
     * YearStory.state, which is null here.
     */
    private val settle = listOf(0L, 1_500_000_000L, 3_000_000_000L, 3_000_000_000L)

    /** Renders the step at [index], settled (see [settle]); saved as [name] when it has one. */
    private fun render(
        index: Int,
        name: String?,
        steps: List<YearStep> = this.steps,
        picturesFor: @Composable (YearSlide, YearLine) -> YearPictures = noArt,
    ): Bitmap {
        val state = YearStoryState(steps, index = index, elapsedMs = 2_000L)
        val scene = ImageComposeScene(width = 1920, height = 1080, density = Density(1f)) {
            CompositionLocalProvider(LocalYearPicture provides TestPictures) {
                YearStoryScreen(state, picturesFor = picturesFor)
            }
        }
        try {
            var image = scene.render(settle.first())
            for (t in settle.drop(1)) { image.close(); image = scene.render(t) }
            if (name != null) {
                runCatching { File(File("build/test-screenshots").apply { mkdirs() }, name).writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
            }
            return Bitmap().apply { allocN32Pixels(image.width, image.height); image.readPixels(this) }
        } finally {
            scene.close()
        }
    }

    private fun luma(argb: Int) = ((argb shr 16 and 0xFF) * 299 + (argb shr 8 and 0xFF) * 587 + (argb and 0xFF) * 114) / 1000

    /** Dark ground, so: some type drawn (bright samples) and more than a flat fill of colours. */
    private fun assertNotBlank(bitmap: Bitmap, what: String) {
        var bright = 0
        val colours = HashSet<Int>()
        for (y in 0 until 1080 step 4) for (x in 0 until 1920 step 4) {
            val argb = bitmap.getColor(x, y)
            if (luma(argb) > 128) bright++
            colours += argb
        }
        assertTrue(bright > 400, "$what: only $bright bright samples, no type drawn")
        assertTrue(colours.size > 8, "$what: only ${colours.size} colours drawn")
    }

    @Test
    fun drawsTheSlides() {
        assertNotBlank(render(first(0), "year_minutes.png"), "minutes")
        assertNotBlank(render(first(2) + 4, null), "top songs")
        assertNotBlank(render(first(12), null), "top shows")
        assertNotBlank(render(first(17), "year_summary.png"), "summary")
    }

    /** Bright samples where a figure's number is drawn (left half, under the breadcrumb). */
    private fun numberInk(bitmap: Bitmap): Int {
        var bright = 0
        for (y in 200 until 900 step 4) for (x in 96 until 1100 step 4) if (luma(bitmap.getColor(x, y)) > 128) bright++
        return bright
    }

    @Test
    fun savesFiguresCountedUpInFull() {
        val zero = listOf(YearStep(YearSlide.MusicMinutes(YearFigure("0", "MINUTES", "1,032 PLAYS"), YearTimeline.IMPORTED_SOURCE), 0, YearTimeline.SLIDE_MS))
        val full = numberInk(render(first(0), null))
        val none = numberInk(render(0, null, steps = zero))
        assertTrue(full > none * 3 / 2, "the minutes slide was saved mid-count: $full bright samples against $none for a plain 0")
    }

    /** The share of the text column (x < 700) that is dark. */
    private fun darkLeft(bitmap: Bitmap): Float {
        var dark = 0
        var all = 0
        for (y in 0 until 1080 step 4) for (x in 0 until 700 step 4) {
            all++
            if (luma(bitmap.getColor(x, y)) < 60) dark++
        }
        return dark.toFloat() / all
    }

    @Test
    fun drawsSharpBackdropsBesideADarkTextColumn() {
        // year_top_artists.png is saved with every row's photo by drawsThumbnailsBesideRankedRows.
        listOf<Pair<Int, String?>>(first(8) to "year_rewatched.png", first(1) to null).forEach { (index, name) ->
            val what = steps[index].slide.kicker
            // The same cards and thumbnails with no backdrop, so the comparison is the backdrop's alone.
            val plain = render(index, null) { s, l -> withArt(s, l).copy(backdrop = null, sharp = false) }
            val pictured = render(index, name, picturesFor = withArt)
            assertNotBlank(pictured, what)
            val dark = darkLeft(pictured)
            assertTrue(dark > 0.7f, "$what: the text column is only ${(dark * 100).toInt()}% dark")
            assertTrue(dark >= darkLeft(plain) - 0.02f, "$what: the backdrop lightens the text column ($dark against ${darkLeft(plain)})")
            var lit = 0
            for (y in 200 until 1000 step 8) for (x in 1300 until 1900 step 8) if (luma(pictured.getColor(x, y)) > 40) lit++
            assertTrue(lit > 200, "$what: the sharp backdrop shows in only $lit samples on the right")
        }
    }

    /** Nick, Dec 26: "The Blues Brothers" stood across the slash. Long names and titles end before it, with their pictures or without. */
    @Test
    fun keepsLongNamesOffTheSlash() {
        val art: @Composable (YearSlide, YearLine) -> YearPictures = { _, _ -> YearPictures("test:photo:long", "test:fanart:long", sharp = true) }
        val names = listOf("Ren", "Jamiroquai", "The Blues Brothers", "Eminem", "King Gizzard & The Lizard Wizard").map { YearLine(it, detail = "16 PLAYS") }
        val short = listOf("Ren", "Ren", "Ren", "Ren", "Ren").map { YearLine(it, detail = "16 PLAYS") }
        fun film(title: String) = YearSlide.Rewatched(YearLine(title, "2003", "3 TIMES", tmdbId = 1))
        listOf(
            Triple(YearSlide.TopArtists(names.take(4) + names[1]), YearSlide.TopArtists(short), "year_long_artists.png"),
            Triple(YearSlide.TopArtists(names), YearSlide.TopArtists(short), "year_longest_artists.png"),
            Triple(film("The Lord of the Rings: The Return of the King"), film("Heat"), "year_long_film.png"),
            Triple(film("Everything Everywhere All at Once"), film("Heat"), "year_long_film_2.png"),
        ).forEach { (long, plain, name) ->
            fun one(slide: YearSlide, file: String?) = render(0, file, listOf(YearStep(slide, 0, YearTimeline.LIST_MS)), art)
            val shown = one(long, name)
            val without = one(plain, null)
            // The slash and all that is right of it are the same whatever the names are.
            var changed = 0
            for (y in 200 until 960 step 2) {
                val slash = (1920 * (1 - YEAR_BACKDROP_WIDTH) + 113 * (1 - y / 1080f)).toInt() - 5
                for (x in slash until 1400 step 2) if (shown.getColor(x, y) != without.getColor(x, y)) changed++
            }
            assertEquals(0, changed, "$name: words on or past the slash")
        }
    }

    @Test
    fun drawsEverySlideTypeWithNoArt() {
        assertEquals((0..17).toSet(), steps.map { kind(it.slide) }.toSet(), "steps lacks a slide type")
        for (kind in 0..17) {
            val index = first(kind)
            val bitmap = render(index, null)
            assertNotBlank(bitmap, steps[index].slide.kicker)
            // A short title with no poster leaves the card's place as dark ground: no space kept, nothing drawn.
            if (kind == 8) {
                val bright = samples(cardRegion(YearCardShape.Poster)).count { (x, y) -> luma(bitmap.getColor(x, y)) > 100 }
                assertTrue(bright == 0, "Rewatched with no art: $bright bright samples where the poster would be")
            }
        }
    }

    /**
     * Where a card is drawn at 1920x1080, density 1, from the screen's layout: right-aligned in the content box (96 dp
     * side margins, 180 dp top, 120 dp bottom, so 1728 x 780 from (96, 180)) and centred in its height; inset 12 px so
     * the edge, the shadow and rounding are left out. A poster is 400 x 600 at x 1424, a cover 560 x 560 at x 1264.
     */
    private fun cardRegion(shape: YearCardShape): IntArray {
        val h = yearCardHeight(shape).value.toInt()
        val w = (h * shape.ratio).roundToInt()
        val right = 1920 - 96
        val top = 180 + (780 - h) / 2
        return intArrayOf(right - w + 12, top + 12, right - 12, top + h - 12)
    }

    /** Every 8th pixel of a [cardRegion]. */
    private fun samples(region: IntArray): List<Pair<Int, Int>> {
        val (left, top, right, bottom) = region.toList()
        return (top until bottom step 8).flatMap { y -> (left until right step 8).map { x -> x to y } }
    }

    /**
     * The card is drawn in [shape]'s region of [pictured]: almost every sample differs from [without] (the same slide
     * and backdrop with no card), and the generated picture shows (its pale stripe gives bright samples, its bands
     * many colours).
     */
    private fun assertCardShows(pictured: Bitmap, without: Bitmap, shape: YearCardShape, what: String) {
        val points = samples(cardRegion(shape))
        val changed = points.count { (x, y) -> pictured.getColor(x, y) != without.getColor(x, y) }
        assertTrue(changed > points.size * 85 / 100, "$what: the card changed only $changed of ${points.size} samples in its place")
        val bright = points.count { (x, y) -> luma(pictured.getColor(x, y)) > 100 }
        assertTrue(bright > points.size * 3 / 100, "$what: only $bright of ${points.size} bright samples in the card")
        val colours = points.map { (x, y) -> pictured.getColor(x, y) }.toSet().size
        assertTrue(colours > 8, "$what: only $colours colours in the card")
    }

    @Test
    fun drawsThePosterBesideASingleTitle() {
        val index = first(9)
        val noCard: @Composable (YearSlide, YearLine) -> YearPictures = { s, l -> withArt(s, l).copy(card = null) }
        val pictured = render(index, "year_late_night.png", picturesFor = withArt)
        assertNotBlank(pictured, "late night")
        assertCardShows(pictured, render(index, null, picturesFor = noCard), YearCardShape.Poster, "late night")
        assertTrue(darkLeft(pictured) > 0.7f, "late night: the text column is not dark beside the poster")
    }

    @Test
    fun drawsEachTopSongsCover() {
        val covers: @Composable (YearSlide, YearLine) -> YearPictures = { s, l ->
            if (s is YearSlide.TopSongs) YearPictures("test:cover:${l.title}", "test:cover:${l.title}", sharp = false) else YearPictures(null, null, false)
        }
        val noCard: @Composable (YearSlide, YearLine) -> YearPictures = { s, l -> covers(s, l).copy(card = null) }
        val last = first(2) + 4
        val pictured = render(last, "year_top_songs.png", picturesFor = covers)
        assertNotBlank(pictured, "top songs")
        assertCardShows(pictured, render(last, null, picturesFor = noCard), YearCardShape.Square, "top songs")
        // Each step shows its own song's cover: #5's differs from #1's.
        val fifth = render(first(2), null, picturesFor = covers)
        val points = samples(cardRegion(YearCardShape.Square))
        val differ = points.count { (x, y) -> fifth.getColor(x, y) != pictured.getColor(x, y) }
        assertTrue(differ > points.size / 2, "top songs: #5 and #1 show the same cover ($differ of ${points.size} samples differ)")
    }

    /**
     * Samples of the thumbnail column of a ranked list, from the layout: each row starts at the content box's left
     * (x 96) with a 120 dp rank, then the thumbnail (72 wide for a poster, 96 for a square); every row lies in the
     * content box's height (y 180 to 960). Inset 8 px from the column's sides.
     */
    private fun thumbColumn(shape: YearCardShape): List<Pair<Int, Int>> {
        val left = 96 + 120
        val w = (yearThumbHeight(shape).value * shape.ratio).roundToInt()
        return (180 until 960 step 4).flatMap { y -> (left + 8 until left + w - 8 step 4).map { x -> x to y } }
    }

    /** How many [thumbColumn] samples differ between [a] and [b]. */
    private fun thumbsDiffer(a: Bitmap, b: Bitmap, shape: YearCardShape) = thumbColumn(shape).count { (x, y) -> a.getColor(x, y) != b.getColor(x, y) }

    @Test
    fun drawsThumbnailsBesideRankedRows() {
        // Top shows: posters for four of the five rows, the fifth a placeholder tile.
        val posters: @Composable (YearSlide, YearLine) -> YearPictures = { s, l ->
            if (s is YearSlide.TopShows && l.title != shows.last().title) YearPictures("test:poster:${l.title}", null, sharp = false) else YearPictures(null, null, false)
        }
        val firstOnly: @Composable (YearSlide, YearLine) -> YearPictures = { s, l ->
            if (l.title == shows.first().title) posters(s, l) else YearPictures(null, null, false)
        }
        val shown = render(first(12), "year_top_shows.png", picturesFor = posters)
        assertNotBlank(shown, "top shows")
        // Rows 2 to 4 show their posters where the other render has placeholder tiles (about 1,100 samples).
        val showsDiffer = thumbsDiffer(shown, render(first(12), null, picturesFor = firstOnly), YearCardShape.Poster)
        assertTrue(showsDiffer > 600, "top shows: the posters changed only $showsDiffer samples of the thumbnail column")

        // Top artists: every artist's photo (cropped square), Bon Iver's (the same as withArt's) and fanart behind.
        val photos: @Composable (YearSlide, YearLine) -> YearPictures = { s, l ->
            if (s is YearSlide.TopArtists) YearPictures(pictures[l.title]?.card ?: "test:photo:${l.title}", pictures[l.title]?.backdrop, sharp = pictures[l.title] != null) else YearPictures(null, null, false)
        }
        val artists = render(first(1), "year_top_artists.png", picturesFor = photos)
        assertNotBlank(artists, "top artists")
        // Rows 2 to 5 show photos where the other render (Bon Iver's photo only) has placeholder tiles (about 1,900).
        val artistsDiffer = thumbsDiffer(artists, render(first(1), null, picturesFor = withArt), YearCardShape.Square)
        assertTrue(artistsDiffer > 1000, "top artists: the photos changed only $artistsDiffer samples of the thumbnail column")
    }

    /** Samples whose luma differs from the sample 8 px to the right or below by more than 8: tile edges, type. */
    private fun edges(bitmap: Bitmap): Int {
        var edges = 0
        for (y in 200 until 1000 step 8) for (x in 1100 until 1880 step 8) {
            val here = luma(bitmap.getColor(x, y))
            if (kotlin.math.abs(here - luma(bitmap.getColor(x + 8, y))) > 8 || kotlin.math.abs(here - luma(bitmap.getColor(x, y + 8))) > 8) edges++
        }
        return edges
    }

    /** White samples (the figures' type) in the content box. */
    private fun whiteInk(bitmap: Bitmap): Int {
        var white = 0
        for (y in 180 until 960 step 4) for (x in 96 until 1824 step 4) if (luma(bitmap.getColor(x, y)) > 200) white++
        return white
    }

    @Test
    fun drawsTheSummaryOnAWallOfTheYearsPictures() {
        val index = first(17)
        // Twelve of the story's titles have a picture: the two films, the five shows, three artists and two songs.
        val walled = setOf("Heat", "Collateral") + shows.map { it.title } + artists.take(3).map { it.title } + songs.take(2).map { it.title }
        val wall: @Composable (YearSlide, YearLine) -> YearPictures = { s, l ->
            if (l.title !in walled) YearPictures(null, null, false)
            else {
                val kind = when {
                    YearArtRules.wallShape(s) == YearCardShape.Poster -> "poster"
                    s is YearSlide.TopArtists -> "photo"
                    else -> "cover"
                }
                YearPictures("test:$kind:${l.title}", null, sharp = false)
            }
        }
        val plain = render(index, null)
        val pictured = render(index, "year_summary_wall.png", picturesFor = wall)
        assertNotBlank(pictured, "summary wall")
        // The wall's tiles show on the right: many more edges than the plain summary's type alone.
        val wallEdges = edges(pictured)
        val plainEdges = edges(plain)
        assertTrue(wallEdges > plainEdges + 150, "summary wall: only $wallEdges edges on the right against $plainEdges plain")
        // The figures are drawn as before, white over the dimmed wall: none of their type is lost, and the wall adds no
        // white of its own (it never gets near white; only the type's soft edges read a little brighter over it).
        val wallWhite = whiteInk(pictured)
        val plainWhite = whiteInk(plain)
        assertTrue(plainWhite > 400, "summary: only $plainWhite white samples in the figures")
        assertTrue(wallWhite >= plainWhite * 95 / 100, "summary wall: the figures lost ink ($wallWhite white samples against $plainWhite plain)")
        assertTrue(wallWhite <= plainWhite * 5 / 4 + 20, "summary wall: the wall reads as white ($wallWhite white samples against $plainWhite plain)")
        // Three pictures are not a wall: the summary stays plain.
        val three = setOf("Heat", "Collateral", "Severance")
        val few: @Composable (YearSlide, YearLine) -> YearPictures = { s, l -> if (l.title in three) wall(s, l) else YearPictures(null, null, false) }
        val sparse = render(index, null, picturesFor = few)
        val differ = (0 until 1080 step 8).sumOf { y -> (0 until 1920 step 8).count { x -> sparse.getColor(x, y) != plain.getColor(x, y) } }
        assertEquals(0, differ, "summary with three pictures: $differ samples differ from the plain summary")
    }

    @Test
    fun drawsPicturesThroughTheTestDrawer() {
        val index = first(8)
        val plain = render(index, null)
        val pictured = render(index, null) { _, _ -> YearPictures("test:poster:1", "test:backdrop:1", sharp = true) }
        var changed = 0
        for (y in 200 until 1000 step 8) for (x in 1300 until 1900 step 8) if (plain.getColor(x, y) != pictured.getColor(x, y)) changed++
        assertTrue(changed > 500, "the test backdrop changed only $changed samples")
    }
}

/** Generated pictures for fake "test:<kind>:<n>" URLs: posters 2:3, covers and photos square, the rest wide. */
private object TestPictures : YearPictureDrawer {
    @Composable
    override fun Draw(url: String, modifier: Modifier, contentScale: ContentScale) {
        val painter = remember(url) { testPicture(url) }
        Image(painter, null, modifier, contentScale = contentScale)
    }

    /** Vertical bands blending two colours taken from [url], with a pale stripe across, so every picture differs. */
    private fun testPicture(url: String): BitmapPainter {
        val (w, h) = when {
            url.startsWith("test:poster:") -> 400 to 600
            url.startsWith("test:cover:") || url.startsWith("test:photo:") -> 600 to 600
            else -> 1280 to 720
        }
        val seed = url.hashCode()
        val from = seed and 0xFFFFFF
        val to = (seed * 31 + 0x5A3C1E).inv() and 0xFFFFFF
        val bitmap = Bitmap().apply { allocN32Pixels(w, h) }
        val canvas = Canvas(bitmap)
        val bands = 32
        for (i in 0 until bands) {
            val colour = mix(from, to, i / (bands - 1f))
            canvas.drawRect(Rect.makeXYWH(w * i / bands.toFloat(), 0f, w / bands.toFloat() + 1f, h.toFloat()), Paint().apply { color = colour })
        }
        canvas.drawRect(Rect.makeXYWH(0f, h * 0.6f, w.toFloat(), h * 0.08f), Paint().apply { color = 0xFFF0E6C8.toInt() })
        bitmap.setImmutable()
        return BitmapPainter(bitmap.asComposeImageBitmap())
    }

    private fun mix(a: Int, b: Int, t: Float): Int {
        fun channel(shift: Int) = (((a shr shift) and 0xFF) * (1 - t) + ((b shr shift) and 0xFF) * t).toInt().coerceIn(0, 255) shl shift
        return (0xFF shl 24) or channel(16) or channel(8) or channel(0)
    }
}
