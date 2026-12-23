package com.nuvio.app.features.home.fanart
// FORK (Spyder): "Whole career", not in UmbraProjects. See CLAUDE.md.

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.details.PersonDetail
import com.nuvio.app.features.seenpeople.Career
import com.nuvio.app.features.seenpeople.CareerRules
import com.nuvio.app.features.seenpeople.SeenPeople
import com.nuvio.app.features.seenpeople.SeenPeopleSettingsRepository
import com.nuvio.app.features.watched.WatchedRepository
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** fork:whole-career - how tall the count stands at the foot of a person's first page. */
internal const val CAREER_H = 340

/** The person's films and which you finished; null while it is looked up, when it is off, or with nothing to say. */
@Composable
internal fun rememberCareer(person: PersonDetail?, today: String): Career? {
    val settings by SeenPeopleSettingsRepository.state.collectAsStateWithLifecycle()
    val watched by WatchedRepository.uiState.collectAsStateWithLifecycle()
    val on = settings.career
    val career by produceState<Career?>(null, person?.tmdbId, on, watched.items) {
        value = if (person == null || !on) null
        else SeenPeople.career(person.tmdbId, person.knownFor.equals("Directing", ignoreCase = true), today).takeIf(CareerRules::shows)
    }
    return career
}

/** "14 of 52", the number very large, and a leaning line for each film: bright once you saw it. */
@Composable
internal fun FanartCareerCount(career: Career, modifier: Modifier = Modifier) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(300, easing = LinearEasing)) }
    Column(modifier.height(CAREER_H.dp).graphicsLayer { alpha = shown.value }) {
        Row(Modifier.height(268.dp)) {
            FanartText("${career.seen}", 260, FontWeight.ExtraLight, FanartInk.Light, Modifier.alignByBaseline(), lineHeight = 1f)
            FanartText("of ${career.films.size} films", 56, FontWeight.ExtraLight, FanartInk.Light, Modifier.alignByBaseline().padding(start = 26.dp), lineHeight = 1f)
        }
        Canvas(Modifier.padding(top = 16.dp).fillMaxWidth().height(56.dp)) {
            val lean = size.height * 0.105f
            val (step, thick) = CareerRules.lines(career.films.size, (size.width - lean) / density)
            career.films.forEachIndexed { i, film ->
                val x = i * step * density + thick * density / 2
                drawLine(
                    FanartInk.Light.copy(alpha = if (film.tmdbId in career.seenIds) 1f else 0.24f),
                    Offset(x + lean, 0f), Offset(x, size.height), strokeWidth = thick * density,
                )
            }
        }
    }
}
