package com.nuvio.app.features.mdblist

import com.nuvio.app.features.mdblist.MdbListMetadataService.PROVIDER_AUDIENCE
import com.nuvio.app.features.mdblist.MdbListMetadataService.PROVIDER_IMDB
import com.nuvio.app.features.mdblist.MdbListMetadataService.PROVIDER_LETTERBOXD
import com.nuvio.app.features.mdblist.MdbListMetadataService.PROVIDER_MAL
import com.nuvio.app.features.mdblist.MdbListMetadataService.PROVIDER_METACRITIC
import com.nuvio.app.features.mdblist.MdbListMetadataService.PROVIDER_TMDB
import com.nuvio.app.features.mdblist.MdbListMetadataService.PROVIDER_TOMATOES
import com.nuvio.app.features.mdblist.MdbListMetadataService.PROVIDER_TRAKT

/**
 * Where a rating badge opens: the title on that site. Ported from the Nuvio Tracker site's
 * `ratings.ts`. MDBList gives a site path for Rotten Tomatoes, Metacritic and Letterboxd and
 * the ids for the rest; [ratingLinkFromMdbList] builds from those at fetch time.
 */
internal fun ratingLinkFromMdbList(
    providerId: String,
    path: String?,
    ids: MdbListIds?,
    isMovie: Boolean,
): String? {
    val sitePath = path?.trim()?.takeIf { it.startsWith("/") }
    val kind = if (isMovie) "movie" else "tv"
    return when (providerId) {
        PROVIDER_IMDB -> ids?.imdb?.let { "https://www.imdb.com/title/$it/" }
        PROVIDER_TOMATOES, PROVIDER_AUDIENCE -> sitePath?.let { "https://www.rottentomatoes.com$it" }
        PROVIDER_METACRITIC -> sitePath?.let { "https://www.metacritic.com/$kind${it.trimEnd('/')}/" }
        PROVIDER_LETTERBOXD -> sitePath?.let { "https://letterboxd.com$it" }
            ?: ids?.imdb?.let { "https://letterboxd.com/imdb/$it/" }
        PROVIDER_TRAKT -> ids?.trakt?.let { "https://trakt.tv/${if (isMovie) "movies" else "shows"}/$it" }
        PROVIDER_TMDB -> ids?.tmdb?.let { "https://www.themoviedb.org/$kind/$it" }
        PROVIDER_MAL -> ids?.mal?.let { "https://myanimelist.net/anime/$it" }
        else -> null
    }
}
