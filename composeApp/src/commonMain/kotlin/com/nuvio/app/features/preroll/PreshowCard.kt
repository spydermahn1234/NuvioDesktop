package com.nuvio.app.features.preroll

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.nuvio.app.features.premiere.CardEnds
import com.nuvio.app.features.premiere.FEATURE_HOLD_MS
import com.nuvio.app.features.premiere.FEATURE_OPEN_MS
import com.nuvio.app.features.premiere.PremiereArt
import com.nuvio.app.features.premiere.PremiereCanvas
import com.nuvio.app.features.premiere.PremiereFeature
import com.nuvio.app.features.premiere.PremiereRating
import com.nuvio.app.features.premiere.rememberCardClock

/** What a drawn card says. Used when a rating or feature-presentation slot found no clip to play. */
sealed interface PreshowCardModel {
    data class Rating(
        val certificate: String,
        val region: RatingRegion,
        val title: String,
        /**
         * The content line, when it could be found: the BBFC's advisory ("Contains moderate threat, ...") or the
         * MPA's reasons ("for strong violence and language").
         */
        val advisory: String? = null,
        /** The film's fan-art, behind the card. */
        val art: String? = null,
    ) : PreshowCardModel
    data class FeaturePresentation(val title: String, val art: String? = null) : PreshowCardModel
}

private const val RATING_MS = 5_600L

/** Who may see it, in the board's own words. */
internal fun ratingGuidance(certificate: String): String = when (certificate.uppercase()) {
    "U" -> "Suitable for all"
    "PG" -> "General viewing, but some scenes may be unsuitable for young children"
    "12", "12A" -> "Suitable only for persons of 12 years and over"
    "15" -> "Suitable only for persons of 15 years and over"
    "18" -> "Suitable only for persons of 18 years and over"
    else -> ""
}

/** The same for an American rating. */
internal fun mpaGuidance(certificate: String): String = when (certificate.uppercase()) {
    "G" -> "All ages admitted"
    "PG" -> "Some material may not be suitable for children"
    "PG-13" -> "Some material may be inappropriate for children under 13"
    "R" -> "Under 17 requires accompanying parent or adult guardian"
    "NC-17" -> "No one 17 and under admitted"
    else -> ""
}

/** A drawn card in the fan-art look (fork:premiere): the certificate and its reasons, or the film's name across the page. */
@Composable
fun PreshowCard(model: PreshowCardModel, onFinished: () -> Unit, modifier: Modifier = Modifier) {
    val clock = rememberCardClock(model)
    Box(modifier.fillMaxSize().background(Color.Black)) {
        when (model) {
            is PreshowCardModel.Rating -> {
                val british = model.region == RatingRegion.Bbfc
                PremiereArt(model.art, dark = 0.72f, drift = { (clock.value / RATING_MS.toFloat()).coerceIn(0f, 1f) }, lights = { 1f })
                PremiereCanvas {
                    PremiereRating(model.certificate, british, model.advisory, if (british) ratingGuidance(model.certificate) else mpaGuidance(model.certificate), clock)
                }
                CardEnds(clock, RATING_MS, onFinished)
            }
            is PreshowCardModel.FeaturePresentation -> {
                PremiereFeature(model.title, model.art, clock)
                CardEnds(clock, FEATURE_HOLD_MS + FEATURE_OPEN_MS + 150L, onFinished)
            }
        }
    }
}
