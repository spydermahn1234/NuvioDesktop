package com.nuvio.app.features.details.fanart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.tonight.ByteOption
import com.nuvio.app.features.tonight.ByteSection
import com.nuvio.app.features.tonight.ByteView
import com.nuvio.app.features.tonight.ByteWire
import com.nuvio.app.features.tonight.byteSafe

/** Film details use only the already cached, deliberately paired Byte pages. No fetch or sync is triggered here. */
@Immutable
internal data class FilmInsight(
    val section: ByteSection,
    val text: String,
    val tension: List<Int> = emptyList(),
    /** In the local reveal key only; never displayed or mirrored. */
    val pairing: String = "",
) {
    val label: String get() = when (section) {
        ByteSection.discovery -> "Why this pick"
        ByteSection.trivia -> "Production trivia"
        ByteSection.characters -> "Characters"
        else -> section.label
    }
    val requiresReveal: Boolean get() = section == ByteSection.trivia || section == ByteSection.characters
}

internal object FanartByteInsights {
    private val sections = listOf(ByteSection.dna, ByteSection.discovery, ByteSection.trivia, ByteSection.characters)

    fun forMovie(
        view: ByteView, index: Int?, activeIndex: Int, identity: String?, meta: MetaDetails?, isSeries: Boolean,
    ): List<FilmInsight> {
        // A profile index can be reused after deletion. Require the actual paired identity as well.
        if (index == null || index != activeIndex || view.profile != index || identity.isNullOrEmpty() ||
            view.identity != identity || view.target.isBlank() || ByteOption.enabled !in view.options ||
            meta == null || isSeries || meta.type.trim().lowercase() != "movie" || !meta.imdbTmdbIdentityTrusted
        ) return emptyList()

        // Exact trusted IDs only, including known cross-provider aliases; never match a name or an episode.
        val imdb = listOfNotNull(meta.id, meta.imdbId).filter { it.startsWith("tt") && ByteWire.mediaId.matches(it) }.distinct()
        val tmdb = listOfNotNull(meta.id, meta.tmdbId?.takeIf { it > 0 }?.let { "tmdb:$it" })
            .filter { it.startsWith("tmdb:") && ByteWire.mediaId.matches(it) }.distinct()
        if (imdb.size > 1 || tmdb.size > 1) return emptyList()
        val refs = (imdb + tmdb).toSet()
        if (refs.isEmpty()) return emptyList()

        return sections.mapNotNull { section ->
            val p = view.pages.firstOrNull {
                it.section == section && it.type == "movie" && it.ref in refs &&
                    it.episode.isEmpty() && it.date.isEmpty() && it.at.isEmpty() && byteSafe(it.text, 320)
            } ?: return@mapNotNull null
            val curve = p.tension.takeIf { section == ByteSection.dna && it.size in 2..32 && it.all { n -> n in 0..100 } }.orEmpty()
            FilmInsight(section, p.text, curve, view.target)
        }
    }
}

/** In the title's existing Details navigation. Categories mirror the ordinary list's Up/Down and OK keys. */
@Composable
internal fun DetailBytePane(
    items: List<FilmInsight>, index: Int, revealed: Boolean, height: Dp, select: (Int) -> Unit,
) {
    val page = items.getOrNull(index) ?: return
    val hidden = page.requiresReveal && !revealed
    val compact = height < 860.dp
    val pink = FanartInk.Accent
    Column(Modifier.offset(140.dp, 180.dp).width(560.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        FanartText("PREPARED BY BYTE", 28, FontWeight.SemiBold, pink, shadow = true)
        items.forEachIndexed { i, item ->
            FanartText(
                item.label, if (i == index) 54 else 43, if (i == index) FontWeight.Black else FontWeight.Light,
                FanartInk.Light, Modifier.fillMaxWidth().pointerInput(i, items, index, revealed) { detectTapGestures { select(i) } },
                shadow = true, maxLines = 2,
            )
        }
    }
    Column(
        Modifier.offset(750.dp, 180.dp).width(1050.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 16.dp else 28.dp),
    ) {
        FanartText(page.label, if (compact) 60 else 76, FontWeight.Black, FanartInk.Light, maxLines = 2, shadow = true)
        FanartText(
            when {
                hidden -> "May contain spoilers. Press OK to reveal."
                else -> page.text
            }, if (compact) 34 else 42, FontWeight.Light, FanartInk.Light,
            Modifier.pointerInput(page, revealed, index) { detectTapGestures { select(index) } },
            maxLines = if (compact) 6 else 8, lineHeight = 1.25f, shadow = true,
        )
        if (!hidden && page.tension.size > 1) {
            FanartText("Tension / editorial estimate", 30, FontWeight.SemiBold, FanartInk.Light, shadow = true)
            Canvas(Modifier.fillMaxWidth().height(if (compact) 80.dp else 130.dp)) {
                fun point(i: Int) = Offset(size.width * i / page.tension.lastIndex, size.height * (1f - page.tension[i] / 100f))
                for (i in 1..page.tension.lastIndex) drawLine(pink, point(i - 1), point(i), 4.dp.toPx())
            }
        }
    }
    FanartText(
        when {
            hidden -> "OK reveals  /  UP & DOWN choose"
            page.requiresReveal -> "OK or Back hides  /  UP & DOWN choose"
            else -> "Cached guide  /  UP & DOWN choose"
        }, 30, FontWeight.SemiBold, FanartInk.Light, Modifier.offset(140.dp, height - 80.dp), shadow = true,
    )
}
