package com.nuvio.app.features.home.components

import androidx.compose.foundation.background
import com.nuvio.app.features.watchprogress.ContinueWatchingSourceShortcut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioProgressBar
import com.nuvio.app.core.ui.PosterLandscapeAspectRatio
import com.nuvio.app.core.ui.PosterLandscapeWidthScale
import com.nuvio.app.core.ui.landscapePosterHeightForWidth
import com.nuvio.app.core.ui.landscapePosterWidth
import com.nuvio.app.features.cloud.CloudLibraryContentType
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.ContinueWatchingSectionStyle
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import com.nuvio.app.features.watchprogress.WatchProgressClock
import com.nuvio.app.features.watchprogress.releaseCountdown
import com.nuvio.app.features.watchprogress.resolveReleaseInstant
import nuvio.composeapp.generated.resources.*
import com.nuvio.app.core.ui.nuvio

private const val ContinueWatchingLandscapeCardScale = 1.2f

internal fun continueWatchingLandscapeCardWidth(basePosterWidthDp: Int): Dp =
    (landscapePosterWidth(basePosterWidthDp).value * ContinueWatchingLandscapeCardScale).dp

internal fun continueWatchingLandscapeCardHeight(basePosterWidthDp: Int): Dp =
    landscapePosterHeightForWidth(continueWatchingLandscapeCardWidth(basePosterWidthDp))

private fun ContinueWatchingItem.isCloudLibraryItem(): Boolean =
    parentMetaType.equals(CloudLibraryContentType, ignoreCase = true)

/**
 * Every image a card of [style] could show for this item, preferred first: the card shows the head
 * and moves down the list only when an image fails to load. The cards and the artwork prewarm both
 * call this, so what gets warmed is exactly what the card will ask for.
 *
 * [preferBackdropForNextUp] defaults to what the Card style decides on screen — a Next Up episode
 * whose air date is still ahead leads with the backdrop. The card passes the value it derived from
 * its live countdown; the prewarm takes the default, which asks the same question of the clock.
 */
internal fun ContinueWatchingItem.continueWatchingDisplayArtworkChain(
    style: ContinueWatchingSectionStyle,
    useEpisodeThumbnails: Boolean,
    preferBackdropForNextUp: Boolean = isNextUp && !isReleaseAlert && hasUpcomingAirDate(),
): List<String> = when (style) {
    ContinueWatchingSectionStyle.Card -> continueWatchingCardArtworkUrls(
        useEpisodeThumbnails = useEpisodeThumbnails,
        preferBackdropForNextUp = preferBackdropForNextUp,
    ).withCustomArtFirst(this, landscape = true)
    ContinueWatchingSectionStyle.Wide ->
        continueWatchingArtworkUrls(useEpisodeThumbnails).withCustomArtFirst(this, landscape = false)
    ContinueWatchingSectionStyle.Poster ->
        continueWatchingPosterArtworkUrls(useEpisodeThumbnails).withCustomArtFirst(this, landscape = false)
}

/** Whether the Card style would print an air-date countdown for this item: unstarted, and still to air. */
private fun ContinueWatchingItem.hasUpcomingAirDate(): Boolean {
    if (progressFraction > 0f || seasonNumber == null || episodeNumber == null) return false
    val release = resolveReleaseInstant(released) ?: return false
    return releaseCountdown(
        release = release,
        nowMs = WatchProgressClock.nowEpochMs(),
        todayIsoDate = CurrentDateProvider.todayIsoDate(),
    ) != null
}

private fun ContinueWatchingItem.continueWatchingArtworkUrls(
    useEpisodeThumbnails: Boolean,
): List<String> = when {
    isNextUp && useEpisodeThumbnails -> artworkChain(
        episodeThumbnail,
        customPoster,
        poster,
        customLandscape,
        background,
        imageUrl,
    )
    isNextUp -> artworkChain(
        customPoster,
        poster,
        customLandscape,
        background,
        episodeThumbnail,
        imageUrl,
    )
    useEpisodeThumbnails -> artworkChain(
        episodeThumbnail,
        customPoster,
        poster,
        customLandscape,
        background,
        imageUrl,
    )
    else -> artworkChain(
        customPoster,
        poster,
        customLandscape,
        background,
        episodeThumbnail,
        imageUrl,
    )
}

private fun ContinueWatchingItem.continueWatchingPosterArtworkUrls(
    useEpisodeThumbnails: Boolean,
): List<String> {
    if (seasonNumber == null || episodeNumber == null) {
        return continueWatchingArtworkUrls(useEpisodeThumbnails)
    }

    val normalizedEpisodeThumbnail = episodeThumbnail?.trim()?.takeIf { it.isNotBlank() }
    val nonEpisodeImageUrl = imageUrl
        ?.trim()
        ?.takeIf { it.isNotBlank() && it != normalizedEpisodeThumbnail }

    return artworkChain(
        customPoster,
        poster,
        customLandscape,
        background,
        nonEpisodeImageUrl,
        if (useEpisodeThumbnails) episodeThumbnail else null,
        imageUrl,
    )
}

private fun ContinueWatchingItem.continueWatchingCardArtworkUrls(
    useEpisodeThumbnails: Boolean,
    preferBackdropForNextUp: Boolean,
): List<String> = when {
    isNextUp && preferBackdropForNextUp -> artworkChain(
        customLandscape,
        background,
        customPoster,
        poster,
        episodeThumbnail,
        imageUrl,
    )
    isNextUp && useEpisodeThumbnails -> artworkChain(
        episodeThumbnail,
        customLandscape,
        background,
        customPoster,
        poster,
        imageUrl,
    )
    isNextUp -> artworkChain(
        customLandscape,
        background,
        customPoster,
        poster,
        episodeThumbnail,
        imageUrl,
    )
    useEpisodeThumbnails -> artworkChain(
        episodeThumbnail,
        customLandscape,
        background,
        customPoster,
        poster,
        imageUrl,
    )
    else -> artworkChain(
        customLandscape,
        background,
        customPoster,
        poster,
        episodeThumbnail,
        imageUrl,
    )
}

private fun List<String>.withCustomArtFirst(item: ContinueWatchingItem, landscape: Boolean): List<String> {
    if (!item.customArtFirst) return this
    val lead = if (landscape) {
        listOf(item.customLandscape, item.customPoster)
    } else {
        listOf(item.customPoster, item.customLandscape)
    }
    return (lead.mapNotNull { it?.trim()?.takeIf(String::isNotBlank) } + this).distinct()
}

/**
 * The preferred artwork first, then everything else the card could fall back to. Only the head of
 * the chain was ever used before; a URL that 404s or fails to decode left the tile empty even
 * though a perfectly good poster sat in the same item.
 */
private fun artworkChain(vararg values: String?): List<String> = values
    .mapNotNull { value -> value?.trim()?.takeIf(String::isNotBlank) }
    .distinct()

internal enum class ContinueWatchingSourceShortcutKind {
    OpenSourcePicker,
    ReuseLastLink,
}

/**
 * Which source shortcut a card offers, if any: the opposite of what a plain click does with
 * streams. Replaying the last link needs a link, so it is only offered once the item has been
 * played; Up Next rows and cloud-library files (which never go through the picker) get nothing.
 */
internal fun continueWatchingSourceShortcutKind(
    item: ContinueWatchingItem,
    mode: ContinueWatchingSourceShortcut,
    reuseLastLinkEnabled: Boolean,
): ContinueWatchingSourceShortcutKind? = when {
    mode == ContinueWatchingSourceShortcut.OFF -> null
    item.isCloudLibraryItem() -> null
    reuseLastLinkEnabled -> ContinueWatchingSourceShortcutKind.OpenSourcePicker
    item.progressFraction > 0f -> ContinueWatchingSourceShortcutKind.ReuseLastLink
    else -> null
}

/**
 * The poster base width whose Card-style card (as [ContinueWatchingCard] sizes an override —
 * [landscapePosterWidth], without the 1.2x the un-overridden TV card gets) is no taller than
 * [maxHeight]. Null when the natural card already fits, so nothing changes for it.
 */
internal fun continueWatchingCardBaseWidthDpFittingHeight(naturalBaseWidthDp: Int, maxHeight: Dp): Int? {
    if (continueWatchingLandscapeCardHeight(naturalBaseWidthDp) <= maxHeight) return null
    return continueWatchingCardBaseWidthDpFillingHeight(maxHeight)
}

/** The poster base width whose Card-style card is [height] tall, larger or smaller than the natural card. */
internal fun continueWatchingCardBaseWidthDpFillingHeight(height: Dp): Int =
    (height.value * PosterLandscapeAspectRatio / PosterLandscapeWidthScale).toInt()

/** The Poster style shrunk (keeping its aspect) until poster plus title block fit [maxHeight]. */
internal fun ContinueWatchingLayout.fittingPosterCardHeight(maxHeight: Dp): ContinueWatchingLayout {
    val natural = posterCardHeight + posterTitleBlockHeight
    if (natural <= maxHeight) return this
    return fillingPosterCardHeight(maxHeight)
}

/** The Poster style scaled (keeping its aspect, up or down) so poster plus title block is [height]. */
internal fun ContinueWatchingLayout.fillingPosterCardHeight(height: Dp): ContinueWatchingLayout {
    val posterHeight = (height - posterTitleBlockHeight).coerceAtLeast(posterCardHeight / 2)
    val scale = posterHeight / posterCardHeight
    return copy(posterCardWidth = posterCardWidth * scale, posterCardHeight = posterHeight)
}

private val TvModeContinueWatchingStyles = setOf(
    ContinueWatchingSectionStyle.Card,
    ContinueWatchingSectionStyle.Wide,
    ContinueWatchingSectionStyle.Poster,
)

/** TV Mode respects the saved choice unless its shorter landscape shelf requires landscape cards. */
internal fun effectiveContinueWatchingStyle(
    requestedStyle: ContinueWatchingSectionStyle,
    tvModeEnabled: Boolean,
    catalogLandscapeModeEnabled: Boolean,
): ContinueWatchingSectionStyle =
    when {
        tvModeEnabled && catalogLandscapeModeEnabled -> ContinueWatchingSectionStyle.Card
        !tvModeEnabled || requestedStyle in TvModeContinueWatchingStyles -> requestedStyle
        else -> ContinueWatchingSectionStyle.Card
    }

@Composable
fun ContinueWatchingStylePreview(
    style: ContinueWatchingSectionStyle,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
) {
    val backgroundColor = if (isSelected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(backgroundColor)
            .padding(horizontal = 12.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        when (style) {
            ContinueWatchingSectionStyle.Card -> CardStylePreview()
            ContinueWatchingSectionStyle.Wide -> WideCardPreview()
            ContinueWatchingSectionStyle.Poster -> PosterCardPreview()
        }
    }
}

@Composable
private fun CardStylePreview() {
    Box(
        modifier = Modifier
            .width(100.dp)
            .height(56.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.60f to MaterialTheme.colorScheme.background.copy(alpha = 0.45f),
                            1.0f to MaterialTheme.colorScheme.background.copy(alpha = 0.90f),
                        ),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(5.dp)
                .width(26.dp)
                .height(9.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.80f)),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(7.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(28.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.55f)),
            )
            Box(
                modifier = Modifier
                    .width(58.dp)
                    .height(7.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.75f)),
            )
        }
        NuvioProgressBar(
            progress = 0.55f,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 5.dp, vertical = 3.dp)
                .fillMaxWidth(),
            height = 3.dp,
            trackColor = Color.Black.copy(alpha = 0.30f),
        )
    }
}

@Composable
private fun WideCardPreview() {
    Row(
        modifier = Modifier
            .width(100.dp)
            .height(60.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)),
    ) {
        Box(
            modifier = Modifier
                .width(40.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        )
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .weight(1f)
                .padding(4.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.7f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.5f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)),
            )
            NuvioProgressBar(
                progress = 0.6f,
                modifier = Modifier.fillMaxWidth(),
                height = 4.dp,
                trackColor = MaterialTheme.colorScheme.surfaceTint.copy(alpha = 0.16f),
            )
        }
    }
}

@Composable
private fun PosterCardPreview() {
    Column(
        modifier = Modifier
            .width(60.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(90.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            ) {
                NuvioProgressBar(
                    progress = 0.45f,
                    modifier = Modifier.width(40.dp),
                    height = 4.dp,
                    trackColor = MaterialTheme.colorScheme.surfaceTint.copy(alpha = 0.16f),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .height(7.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                )
            }
            Box(
                modifier = Modifier
                    .padding(start = 6.dp, top = 1.dp)
                    .width(16.dp)
                    .height(7.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)),
            )
        }
    }
}

internal data class ContinueWatchingLayout(
    val itemGap: Dp,
    val wideCardWidth: Dp,
    val wideCardHeight: Dp,
    val widePosterStripWidth: Dp,
    val wideContentPadding: Dp,
    val posterCardWidth: Dp,
    val posterCardHeight: Dp,
    val cardRadius: Dp,
    val progressHeight: Dp,
    val wideTitleSize: androidx.compose.ui.unit.TextUnit,
    val wideMetaSize: androidx.compose.ui.unit.TextUnit,
    val posterTitleSize: androidx.compose.ui.unit.TextUnit,
    val posterTitleBlockHeight: Dp,
    val posterMetaSize: androidx.compose.ui.unit.TextUnit,
    val progressLabelSize: androidx.compose.ui.unit.TextUnit,
    val wideBadgeTextSize: androidx.compose.ui.unit.TextUnit,
    val posterBadgeTextSize: androidx.compose.ui.unit.TextUnit,
)
