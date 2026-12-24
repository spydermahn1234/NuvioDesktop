package com.nuvio.app.features.details

import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.posterservice.CustomPosterSettings
import com.nuvio.app.features.posterservice.withCustomPosters
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class TmdbEntityBrowseCatalogTest {
    @Test
    fun `entity poster uses custom library template and keeps TMDB fallback`() {
        val preview = MetaPreview(
            id = "tmdb:1399",
            type = "series",
            name = "Game of Thrones",
            poster = "https://image.tmdb.org/t/p/w500/plain.jpg",
        )

        val styled = preview.withCustomPosters(
            settings = CustomPosterSettings(
                enabled = true,
                posterUrlTemplate = "https://posters.example/{type}/{tmdb_id}",
            ),
            imdbId = null,
            tmdbId = 1399,
        )

        assertEquals("https://posters.example/series/1399", styled.poster)
        assertEquals(preview.poster, styled.posterFallback)
    }

    @Test
    fun `disabled custom library poster setting leaves TMDB poster unchanged`() {
        val preview = MetaPreview(
            id = "tmdb:1399",
            type = "series",
            name = "Game of Thrones",
            poster = "plain-poster",
        )

        val styled = preview.withCustomPosters(
            settings = CustomPosterSettings(
                enabled = false,
                posterUrlTemplate = "https://posters.example/{tmdb_id}",
            ),
            imdbId = null,
            tmdbId = 1399,
        )

        assertEquals(preview, styled)
        assertFalse(styled.posterFallback != null)
    }
}
