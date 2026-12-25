package com.nuvio.app.features.mdblist

import com.nuvio.app.features.details.MetaExternalRating
import com.nuvio.app.features.mdblist.MdbListMetadataService.PROVIDER_AUDIENCE
import com.nuvio.app.features.mdblist.MdbListMetadataService.PROVIDER_IMDB
import com.nuvio.app.features.mdblist.MdbListMetadataService.PROVIDER_TOMATOES
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RottenTomatoesRatingTest {

    @Test
    fun keywordsCertifyTheMatchingSourceOnly() {
        val ratings = listOf(
            rating(PROVIDER_TOMATOES, 94.0),
            rating(PROVIDER_AUDIENCE, 91.0),
            rating(PROVIDER_IMDB, 8.1),
        ).withRottenTomatoesCertification(listOf("certified-fresh", "time-travel"))

        assertTrue(ratings.single { it.source == PROVIDER_TOMATOES }.isCertified)
        assertFalse(ratings.single { it.source == PROVIDER_AUDIENCE }.isCertified)
        assertFalse(ratings.single { it.source == PROVIDER_IMDB }.isCertified)
    }

    @Test
    fun unrelatedKeywordsLeaveRatingsUncertified() {
        val ratings = listOf(rating(PROVIDER_TOMATOES, 90.0))
            .withRottenTomatoesCertification(listOf("fresh"))

        assertFalse(ratings.single().isCertified)
    }

    private fun rating(source: String, value: Double, certified: Boolean = false) =
        MetaExternalRating(source = source, value = value, isCertified = certified)
}
