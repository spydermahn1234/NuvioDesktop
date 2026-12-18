package com.nuvio.app.features.catalog

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.HomeCaps
import com.nuvio.app.core.ui.HomeFrame
import com.nuvio.app.core.ui.HomeFrameHeader
import com.nuvio.app.core.ui.HomeStyle
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.homeShadeStops
import com.nuvio.app.features.discover.TmdbBrowseSort
import com.nuvio.app.features.home.MetaPreview

/**
 * fork:home-style catalog - a catalog page ("See all": Trending, an addon's catalog, Discover's browser opened out) in
 * the home look (Dec 18 2026, canvas board "Trending (catalog page)"): the card in focus as a big title, its facts and
 * story over its backdrop at the top, a line of tabs (Trending, Popular, New, Top rated where the catalog is TMDB's
 * browser), the filters as words, and square posters seven to a row with KIND · YEAR · SCORE under each.
 */
object HomeCatalogRules {
    const val COLUMNS = 7

    /** The tabs, in order, for Discover's TMDB browser: each is a sort. */
    val SortTabs: List<Pair<TmdbBrowseSort, String>> = listOf(
        TmdbBrowseSort.Trending to "Trending",
        TmdbBrowseSort.Popular to "Popular",
        TmdbBrowseSort.Newest to "New",
        TmdbBrowseSort.TopRated to "Top rated",
    )

    fun kind(type: String): String = when (type.trim().lowercase()) {
        "movie", "film" -> "Film"
        "series", "show", "tv" -> "Show"
        "" -> ""
        else -> type.trim().replaceFirstChar { it.uppercase() }
    }

    /** The first four-digit year in a release line ("2013", "2002-2008", "2026-03-04"). */
    fun year(releaseInfo: String?): String? =
        releaseInfo?.let { Regex("(19|20)\\d{2}").find(it)?.value }

    /** A score worth showing: a number above zero, at one decimal. */
    fun score(imdbRating: String?): String? {
        val value = imdbRating?.trim()?.replace(',', '.')?.toDoubleOrNull() ?: return null
        if (value <= 0.0) return null
        val tenths = kotlin.math.round(value * 10).toInt()
        return "${tenths / 10}.${tenths % 10}"
    }

    /** The line under a poster: KIND · YEAR · SCORE, leaving out what is not known. */
    fun facts(type: String, releaseInfo: String?, imdbRating: String?): String =
        listOfNotNull(kind(type).takeIf { it.isNotBlank() }, year(releaseInfo), score(imdbRating)).joinToString(" · ")

    /** The line under the big title: two genres, the length, the age rating; else the poster's line. */
    fun heroFacts(type: String, releaseInfo: String?, imdbRating: String?, genres: List<String>, runtime: String?, ageRating: String?): String {
        val parts = genres.filter { it.isNotBlank() }.take(2) + listOfNotNull(
            runtime?.takeIf { it.isNotBlank() },
            ageRating?.takeIf { it.isNotBlank() },
        )
        return if (parts.isEmpty()) facts(type, releaseInfo, imdbRating) else parts.joinToString(" · ")
    }
}

private val TileInk = Color(0xFF141414)

/**
 * The page's fixed top: crumbs and clock, the card in focus (title, facts, two lines of story) over its backdrop, and
 * the tab line with the filters on its right. Its height never changes with the card (symmetry rule).
 */
@Composable
internal fun HomeCatalogHeader(
    title: String,
    focused: MetaPreview?,
    tabs: List<String>,
    selectedTab: Int,
    onTab: (Int) -> Unit,
    onBack: () -> Unit,
    tabsModifier: Modifier,
    tabsFocused: Boolean,
    modifier: Modifier = Modifier,
    filters: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth().background(Color.Black)) {
        val artWidth = maxWidth * 0.58f
        // The backdrop on the right, faded into the black on its left and along its foot with eased steps.
        Box(modifier = Modifier.align(Alignment.TopEnd).width(artWidth).height(HomeCatalogArtHeight)) {
            val art = focused?.banner ?: focused?.landscapePoster
            if (!art.isNullOrBlank()) {
                NuvioAsyncImage(
                    model = art,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(*homeShadeStops(1f).map { (at, c) -> (0.6f * (1f - at)) to c }.reversed().toTypedArray()),
                ),
            )
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(*homeShadeStops(1f, from = 0.45f))))
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = HomeFrame.Side, end = HomeFrame.Side, top = HomeFrame.Top),
        ) {
            HomeFrameHeader(
                crumbs = listOf("Home", title),
                title = focused?.name ?: title,
                line = focused?.let {
                    HomeCatalogRules.heroFacts(it.type, it.releaseInfo, it.imdbRating, it.genres, it.runtime, it.ageRating)
                },
                onCrumb = { onBack() },
            )
            // Two lines of story, always the room of two, so the tabs never move.
            Box(modifier = Modifier.padding(top = 6.dp).height(56.dp).widthIn(max = 700.dp)) {
                Text(
                    text = focused?.description.orEmpty(),
                    fontSize = 18.sp,
                    lineHeight = 27.sp,
                    color = HomeStyle.Soft,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                modifier = Modifier
                    .padding(top = 24.dp)
                    .fillMaxWidth()
                    .drawBehind {
                        drawRect(HomeStyle.Rule, topLeft = Offset(0f, size.height - 1.dp.toPx()), size = Size(size.width, 1.dp.toPx()))
                    },
                verticalAlignment = Alignment.Bottom,
            ) {
                Row(modifier = tabsModifier, horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                    tabs.forEachIndexed { index, label ->
                        val on = index == selectedTab
                        Column(
                            modifier = Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onTab(index) },
                        ) {
                            HomeCaps(label, if (on) HomeStyle.Ink else HomeStyle.Dim, 14.sp)
                            Spacer(Modifier.height(14.dp))
                            Box(
                                Modifier
                                    .height(2.dp)
                                    .fillMaxWidth()
                                    .background(
                                        when {
                                            on -> HomeStyle.Ink
                                            else -> Color.Transparent
                                        },
                                    ),
                            )
                        }
                    }
                    if (tabsFocused) {
                        // The keys are on the tabs: a short note that ◀ ▶ changes them.
                        HomeCaps("◀ ▶", HomeStyle.Dim, 14.sp, Modifier.padding(bottom = 16.dp))
                    }
                }
                Spacer(Modifier.weight(1f))
                Box(modifier = Modifier.padding(bottom = 2.dp)) { filters() }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

/** How tall the backdrop at the top is. */
internal val HomeCatalogArtHeight = 460.dp

/** A square poster with a white line along its foot when it is the one in focus, and its facts under it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeCatalogTile(
    item: MetaPreview,
    lit: Boolean,
    onHover: (() -> Unit)?,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    LaunchedEffect(hovered) { if (hovered) onHover?.invoke() }
    Column(
        modifier = modifier
            .graphicsLayer { alpha = if (lit) 1f else 0.72f }
            .hoverable(interaction)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = { onClick?.invoke() },
                onLongClick = onLongClick,
            ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .background(TileInk)
                .drawWithContent {
                    drawContent()
                    if (lit) {
                        drawRect(
                            HomeStyle.Ink,
                            topLeft = Offset(0f, size.height - 4.dp.toPx()),
                            size = Size(size.width, 4.dp.toPx()),
                        )
                    }
                },
            contentAlignment = Alignment.BottomStart,
        ) {
            val poster = item.poster ?: item.posterFallback
            if (!poster.isNullOrBlank()) {
                NuvioAsyncImage(
                    model = poster,
                    contentDescription = item.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Text(
                    text = item.name,
                    modifier = Modifier.padding(12.dp),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = HomeStyle.Ink,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        HomeCaps(HomeCatalogRules.facts(item.type, item.releaseInfo, item.imdbRating), HomeStyle.Soft, 11.sp)
    }
}

/** The grey square shown while a page loads. */
@Composable
internal fun HomeCatalogSkeletonTile() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).background(TileInk))
        Box(Modifier.width(90.dp).height(11.dp).background(TileInk))
    }
}
