package com.nuvio.app.features.home.components

import com.nuvio.app.core.i18n.localizedString
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.nuvio.app.features.home.HeroDiscoveryFact
import nuvio.composeapp.generated.resources.*

internal fun HeroDiscoveryFact.heroDiscoveryAwardLabel(): String =
    when (category) {
        "award:best_picture" -> localizedString(Res.string.hero_badge_label_award_best_picture)
        "award:best_picture_nom" -> localizedString(Res.string.hero_badge_label_award_best_picture_nom)
        "award:globe_win" -> localizedString(Res.string.hero_badge_label_award_globe_win)
        "award:globe_nom" -> localizedString(Res.string.hero_badge_label_award_globe_nom)
        "award:emmy_win" -> localizedString(Res.string.hero_badge_label_award_emmy_win)
        "award:emmy_nom" -> localizedString(Res.string.hero_badge_label_award_emmy_nom)
        "award:palme" -> localizedString(Res.string.hero_badge_label_award_palme)
        "award:golden_lion" -> localizedString(Res.string.hero_badge_label_award_golden_lion)
        "award:golden_bear" -> localizedString(Res.string.hero_badge_label_award_golden_bear)
        "award:people_choice" -> localizedString(Res.string.hero_badge_label_award_people_choice)
        "metacritic" -> localizedString(Res.string.hero_badge_label_metacritic)
        "cult" -> localizedString(Res.string.hero_badge_label_cult)
        "trending" -> localizedString(Res.string.hero_badge_label_trending)
        "short_film" -> localizedString(Res.string.hero_badge_label_short_film)
        "mini_series" -> localizedString(Res.string.hero_badge_label_mini_series)
        "binge_ready" -> localizedString(Res.string.hero_badge_label_binge_ready)
        "new_release", "digital_release" -> localizedString(Res.string.hero_badge_label_new_release)
        // festival, foreign:<lang>, director, studio, release_status, stinger carry a dynamic label.
        else -> label
    }
