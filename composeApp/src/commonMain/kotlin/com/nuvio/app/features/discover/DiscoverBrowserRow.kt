package com.nuvio.app.features.discover

import com.nuvio.app.core.ui.nuvio
import nuvio.composeapp.generated.resources.*

/*
 * Discover row 1's header: the Nuvio Tracker's filter bar. An addon catalog offers what the addon
 * protocol has — its type, the catalog, and the one "genre" extra (called Filter, because addons
 * routinely put years, decades or providers in it). The built-in TMDB browser, listed first among
 * the catalogs, brings the tracker's whole set: sort, genres, streaming service, network, studio,
 * year, rating, length, language, status and US rating.
 */

const val DiscoverTmdbCatalogLabel = "TMDB"

val BrowseLanguages: List<Pair<String, String>> = listOf(
    "en" to "English", "ja" to "Japanese", "ko" to "Korean", "zh" to "Chinese", "hi" to "Hindi",
    "fr" to "French", "de" to "German", "es" to "Spanish", "it" to "Italian", "pt" to "Portuguese",
    "ru" to "Russian", "sv" to "Swedish", "da" to "Danish", "no" to "Norwegian", "fi" to "Finnish",
    "nl" to "Dutch", "pl" to "Polish", "tr" to "Turkish", "th" to "Thai", "ar" to "Arabic",
)

fun Double.formatRating(): String = if (this % 1.0 == 0.0) toInt().toString() else toString()
