package com.nuvio.app.features.details

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.tmdb.TmdbMetadataService
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.getString

private sealed interface PersonDetailUiState {
    data object Loading : PersonDetailUiState
    data class Success(val personDetail: PersonDetail) : PersonDetailUiState
    data class Error(val message: String) : PersonDetailUiState
}

@Composable
fun PersonDetailScreen(
    personId: Int,
    personName: String,
    preferCrew: Boolean = false,
    onBack: () -> Unit,
    onOpenMeta: (MetaPreview) -> Unit,
    onPosterLongClick: ((MetaPreview) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var uiState by remember(personId) { mutableStateOf<PersonDetailUiState>(PersonDetailUiState.Loading) }
    LaunchedEffect(personId) {
        uiState = PersonDetailUiState.Loading
        val detail = TmdbMetadataService.fetchPersonDetail(
            personId = personId,
            preferCrewCredits = preferCrew,
        )
        uiState = if (detail != null) {
            PersonDetailUiState.Success(detail)
        } else {
            PersonDetailUiState.Error(getString(Res.string.person_load_failed, personName))
        }
    }

    // fork:fanart-look - who they are, then their titles as rows (FanartRowsPage.kt).
    val person = (uiState as? PersonDetailUiState.Success)?.personDetail
    val today = remember { CurrentDateProvider.todayIsoDate() }
    val career = com.nuvio.app.features.home.fanart.rememberCareer(person, today) // fork:whole-career
    com.nuvio.app.features.home.fanart.FanartRowsPage(
        key = "person:$personId",
        title = person?.name ?: personName,
        rows = remember(person) { person?.let { com.nuvio.app.features.home.fanart.FanartPageRules.person(it, today) }.orEmpty() },
        note = (uiState as? PersonDetailUiState.Error)?.message ?: "Loading",
        onBack = onBack,
        onPosterClick = onOpenMeta,
        onPosterLongClick = onPosterLongClick,
        modifier = modifier,
        about = remember(person, career) { person?.let(com.nuvio.app.features.home.fanart.FanartPageRules::about)?.copy(career = career) },
    )
}
