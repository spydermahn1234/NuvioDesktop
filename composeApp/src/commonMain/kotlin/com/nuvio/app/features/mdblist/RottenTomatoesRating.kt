package com.nuvio.app.features.mdblist

import com.nuvio.app.features.details.MetaExternalRating
import com.nuvio.app.features.mdblist.MdbListMetadataService.PROVIDER_AUDIENCE
import com.nuvio.app.features.mdblist.MdbListMetadataService.PROVIDER_TOMATOES

/**
 * Marks the Tomatometer / Popcornmeter ratings certified from the MDBList keywords the same response
 * already carries (`certified-fresh`, `certified-hot`, sometimes namespaced like `rt.certified-fresh`).
 * Derived rather than stored, so ratings cached before this existed pick it up without a refetch.
 */
internal fun List<MetaExternalRating>.withRottenTomatoesCertification(
    keywords: Collection<String>,
): List<MetaExternalRating> {
    if (none { it.source == PROVIDER_TOMATOES || it.source == PROVIDER_AUDIENCE }) return this
    val names = keywords.mapTo(mutableSetOf()) { it.trim().lowercase().substringAfterLast('.') }
    val criticsCertified = "certified-fresh" in names
    val audienceCertified = "certified-hot" in names || "verified-hot" in names
    return map { rating ->
        when (rating.source) {
            PROVIDER_TOMATOES -> rating.copy(isCertified = criticsCertified)
            PROVIDER_AUDIENCE -> rating.copy(isCertified = audienceCertified)
            else -> rating
        }
    }
}
