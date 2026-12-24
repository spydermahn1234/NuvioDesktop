package com.nuvio.app.features.home.components

internal data class PosterCardArtwork(
    val imageUrl: String?,
    val fallbackImageUrl: String?,
)

/**
 * Landscape cards must not fall back to a custom portrait-poster provider. Library mapping keeps
 * the original poster in [posterFallbackUrl] whenever [posterUrl] was replaced by such a provider,
 * so prefer that original after the real backdrop. Portrait cards retain the configured provider.
 *
 * [landscapePosterUrl] wins over the backdrop when an addon supplied one: it is art cut for this
 * shape rather than a still cropped into it. It stays a preference and not a requirement — a title
 * the addon has no landscape art for degrades to the backdrop instead of leaving a gap.
 */
internal fun posterCardArtwork(
    isLandscapeMode: Boolean,
    posterUrl: String?,
    posterFallbackUrl: String?,
    backdropUrl: String?,
    landscapePosterUrl: String? = null,
): PosterCardArtwork {
    if (!isLandscapeMode) {
        return PosterCardArtwork(
            imageUrl = posterUrl,
            fallbackImageUrl = posterFallbackUrl,
        )
    }

    if (!landscapePosterUrl.isNullOrBlank()) {
        return PosterCardArtwork(
            imageUrl = landscapePosterUrl,
            fallbackImageUrl = backdropUrl?.takeIf { it.isNotBlank() }
                ?: posterFallbackUrl
                ?: posterUrl,
        )
    }

    return if (!backdropUrl.isNullOrBlank()) {
        PosterCardArtwork(
            imageUrl = backdropUrl,
            fallbackImageUrl = posterFallbackUrl ?: posterUrl,
        )
    } else {
        PosterCardArtwork(
            imageUrl = posterFallbackUrl ?: posterUrl,
            fallbackImageUrl = null,
        )
    }
}

internal data class LandscapeCardTitleOverlay(
    val logoUrl: String? = null,
    val text: String? = null,
)

/**
 * [artIncludesTitle] outranks every preference below it: an addon-supplied landscape poster has the
 * title composited into the art, so drawing a logo — or the text title the user asked for — would
 * print the name of the title twice over itself. The label below the card is left alone; it sits
 * outside the art and keeps a landscape row aligned with its portrait neighbours.
 */
internal fun landscapeCardTitleOverlay(
    isLandscapeMode: Boolean,
    useTextTitle: Boolean,
    hideLabels: Boolean,
    title: String,
    logoUrl: String?,
    artIncludesTitle: Boolean = false,
): LandscapeCardTitleOverlay {
    if (!isLandscapeMode) return LandscapeCardTitleOverlay()
    if (artIncludesTitle) return LandscapeCardTitleOverlay()
    if (useTextTitle) return LandscapeCardTitleOverlay(text = title)
    if (!logoUrl.isNullOrBlank()) return LandscapeCardTitleOverlay(logoUrl = logoUrl)
    return LandscapeCardTitleOverlay(text = title.takeUnless { hideLabels })
}
