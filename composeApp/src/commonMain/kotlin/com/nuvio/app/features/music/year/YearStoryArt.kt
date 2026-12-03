// FORK (Spyder): Nick's Your Year in Nuvio, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.music.year

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import com.nuvio.app.core.ui.NuvioAsyncImage

// fork:your-year: how the story draws a picture. Every picture on a slide goes through [LocalYearPicture], so the
// render test can swap in local bitmaps (NuvioAsyncImage only loads URLs asynchronously).

/** Draws the picture at [url]. */
internal fun interface YearPictureDrawer {
    @Composable
    fun Draw(url: String, modifier: Modifier, contentScale: ContentScale)
}

/** The app's drawer: the URL through NuvioAsyncImage. */
private object AsyncYearPicture : YearPictureDrawer {
    @Composable
    override fun Draw(url: String, modifier: Modifier, contentScale: ContentScale) {
        NuvioAsyncImage(model = url, contentDescription = null, modifier = modifier, contentScale = contentScale)
    }
}

internal val LocalYearPicture = staticCompositionLocalOf<YearPictureDrawer> { AsyncYearPicture }
