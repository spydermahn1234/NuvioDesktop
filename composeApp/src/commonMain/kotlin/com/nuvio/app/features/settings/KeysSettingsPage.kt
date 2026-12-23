package com.nuvio.app.features.settings

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.discover.DiscoverAiSettingsRepository
import com.nuvio.app.features.games.GameLibrarySettingsRepository
import com.nuvio.app.features.lights.LightsSettingsRepository
import com.nuvio.app.features.livescores.LiveScoreSettingsRepository
import com.nuvio.app.features.localaddons.LocalAddonHost
import com.nuvio.app.features.localaddons.LocalAddonKeys
import com.nuvio.app.features.localaddons.LocalAddonSettingsRepository
import com.nuvio.app.features.mdblist.MdbListSettingsRepository
import com.nuvio.app.features.music.library.MusicLibraryRepository
import com.nuvio.app.features.music.library.MusicLibrarySettings
import com.nuvio.app.features.player.PlayerSettingsRepository
import com.nuvio.app.features.player.SeekrPreviews
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import com.nuvio.app.features.tvdb.TvdbSettingsRepository

/*
 * fork:keys-page - every API key on one page. A key that more than one part of Nuvio uses is typed once here and
 * saved to each of them; the pages that need one show a row that opens this page (KeysLinkRow).
 */

/** One key on the page: also what Settings search lists. */
internal enum class SettingsKey(val anchor: String, val title: String, val about: String) {
    Tmdb("key-tmdb", "TMDB", "Pictures, casts and details for films and series. The 32-character API key from TMDB's API settings page."),
    MdbList("key-mdblist", "MDBList", "The scores: IMDb, Rotten Tomatoes, Letterboxd and the others."),
    Tvdb("key-tvdb", "TheTVDB", "Pictures and details for series and anime. Free at thetvdb.com."),
    FanartTv("key-fanart", "Fanart.tv", "Logos and backgrounds for films, series and artists. Free at fanart.tv."),
    Ai("key-ai", "AI", "The rows made for you, The Map, Just ask and the facts in Music. From the AI service you chose on the Discover page."),
    Gemini("key-gemini", "Gemini", "A song's story, and AI search in AIOMetadata. Free at aistudio.google.com."),
    LastFm("key-lastfm", "Last.fm", "Artist tags and similar artists. Free at last.fm/api."),
    AudioDb("key-audiodb", "TheAudioDB", "Artist life stories, logos and backgrounds."),
    Seekr("key-seekr", "Seekr", "Pictures on the timeline for debrid streams. Free at seekr.tv."),
    AnimeSkip("key-animeskip", "AnimeSkip", "The client ID that finds the intros of anime. From anime-skip.com."),
    SkipDb("key-skipdb", "SkipDB", "To send in intro times."),
    IntroDb("key-introdb", "IntroDB", "To send in intro times."),
    SteamGridDb("key-steamgriddb", "SteamGridDB", "Logos for your games."),
    Rpdb("key-rpdb", "RPDB", "Posters with the scores on them, in AIOStreams and AIOMetadata."),
    Govee("key-govee", "Govee", "Your Govee lights. Govee Home app, Settings, Apply for API Key."),
    ApiFootball("key-apifootball", "API-Football", "A second source for live scores, used only when ESPN does not answer."),
}

internal object SettingsKeysRules {
    /** The key to show when several places keep a copy: the first that has one. */
    fun shown(vararg copies: String): String = copies.firstOrNull { it.isNotBlank() }?.trim().orEmpty()

    /** AIOStreams' and AIOMetadata's copies with the gaps filled from Nuvio's own; a copy that is there stays as it is. */
    fun filled(addons: LocalAddonKeys, tmdb: String, tvdb: String, fanart: String, mdblist: String, gemini: String) = addons.copy(
        tmdb = shown(addons.tmdb, tmdb),
        tvdb = shown(addons.tvdb, tvdb),
        fanart = shown(addons.fanart, fanart),
        mdblist = shown(addons.mdblist, mdblist),
        gemini = shown(addons.gemini, gemini),
    )
}

/** Opens the Keys page; Settings gives it to its pages. */
internal val LocalOpenKeysPage = staticCompositionLocalOf<(() -> Unit)?> { null }

/** On a page that needs a key: whether it is there, and the way to it. */
@Composable
internal fun KeysLinkRow(key: SettingsKey, present: Boolean, isTablet: Boolean, modifier: Modifier = Modifier) {
    val open = LocalOpenKeysPage.current
    SettingsNavigationRow(
        title = "${key.title} key",
        description = if (present) "Saved. It is on the Keys page." else "Not set. It goes on the Keys page.",
        isTablet = isTablet,
        modifier = modifier,
        onClick = {
            SettingsScrollAnchor.request(SettingsScrollAnchor.searchKey(key.anchor))
            open?.invoke()
        },
    )
}

internal fun LazyListScope.keysSettingsContent(isTablet: Boolean) {
    item(key = "keys") { KeysSection(isTablet) }
}

@Composable
private fun KeysSection(isTablet: Boolean) {
    remember {
        TmdbSettingsRepository.ensureLoaded()
        TvdbSettingsRepository.ensureLoaded()
        MdbListSettingsRepository.ensureLoaded()
        DiscoverAiSettingsRepository.ensureLoaded()
        GameLibrarySettingsRepository.ensureLoaded()
        LightsSettingsRepository.ensureLoaded()
        LiveScoreSettingsRepository.ensureLoaded()
        LocalAddonSettingsRepository.ensureLoaded()
    }
    val tmdb by TmdbSettingsRepository.uiState.collectAsStateWithLifecycle()
    val tvdb by TvdbSettingsRepository.uiState.collectAsStateWithLifecycle()
    val mdblist by MdbListSettingsRepository.uiState.collectAsStateWithLifecycle()
    val ai by DiscoverAiSettingsRepository.uiState.collectAsStateWithLifecycle()
    val games by GameLibrarySettingsRepository.uiState.collectAsStateWithLifecycle()
    val lights by LightsSettingsRepository.uiState.collectAsStateWithLifecycle()
    val scores by LiveScoreSettingsRepository.state.collectAsStateWithLifecycle()
    val addons by LocalAddonSettingsRepository.state.collectAsStateWithLifecycle()
    val player by PlayerSettingsRepository.uiState.collectAsStateWithLifecycle()
    val library by MusicLibraryRepository.state.collectAsStateWithLifecycle()
    val music = library.settings

    // The servers inside Nuvio kept their own copies: what Nuvio already has goes to them, so nothing is typed twice.
    LaunchedEffect(addons.enabled) {
        if (!addons.enabled) return@LaunchedEffect
        val filled = SettingsKeysRules.filled(addons.keys, tmdb.apiKey, tvdb.apiKey, music.fanartApiKey, mdblist.apiKey, music.geminiApiKey)
        if (filled != addons.keys) saveAddonKeys { filled }
    }

    var asking by remember { mutableStateOf<SettingsKey?>(null) }
    var seekrValid by remember(player.seekrApiKey) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(player.seekrApiKey) {
        if (player.seekrApiKey.isNotBlank()) seekrValid = SeekrPreviews.validateKey(player.seekrApiKey)
    }
    val tmdbStatus = if (tmdb.apiKey.isNotBlank()) rememberTmdbApiKeyStatus(tmdb.apiKey) else null
    val tmdbProblem = tmdbApiKeyProblemText(tmdbStatus)

    SettingsSection(title = "Keys", isTablet = isTablet) {
        SettingsGroup(isTablet = isTablet) {
            SettingsKey.entries.forEachIndexed { index, key ->
                if (index > 0) SettingsGroupDivider(isTablet = isTablet)
                val value = when (key) {
                    SettingsKey.Tmdb -> SettingsKeysRules.shown(tmdb.apiKey, addons.keys.tmdb)
                    SettingsKey.MdbList -> SettingsKeysRules.shown(mdblist.apiKey, addons.keys.mdblist)
                    SettingsKey.Tvdb -> SettingsKeysRules.shown(tvdb.apiKey, addons.keys.tvdb)
                    SettingsKey.FanartTv -> SettingsKeysRules.shown(music.fanartApiKey, addons.keys.fanart)
                    SettingsKey.Ai -> ai.apiKey
                    SettingsKey.Gemini -> SettingsKeysRules.shown(music.geminiApiKey, addons.keys.gemini)
                    SettingsKey.LastFm -> music.lastFmApiKey
                    SettingsKey.AudioDb -> music.audioDbKey
                    SettingsKey.Seekr -> player.seekrApiKey
                    SettingsKey.AnimeSkip -> player.animeSkipClientId
                    SettingsKey.SkipDb -> player.skipDbApiKey
                    SettingsKey.IntroDb -> player.introDbApiKey
                    SettingsKey.SteamGridDb -> games.steamGridDbApiKey
                    SettingsKey.Rpdb -> addons.keys.rpdb
                    SettingsKey.Govee -> lights.goveeApiKey
                    SettingsKey.ApiFootball -> scores.apiFootballKey
                }
                // These three keep their own dialog: it checks the key, and SkipDB can make one without an account.
                if (key == SettingsKey.AnimeSkip || key == SettingsKey.SkipDb || key == SettingsKey.IntroDb) {
                    SettingsNavigationRow(
                        title = key.title,
                        description = if (value.isBlank()) "Not set" else "Saved",
                        isTablet = isTablet,
                        modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey(key.anchor)),
                        onClick = { asking = key },
                    )
                    return@forEachIndexed
                }
                SettingsTextInputRow(
                    title = key.title,
                    description = key.about,
                    value = value,
                    placeholder = "Not set",
                    isTablet = isTablet,
                    modifier = Modifier.settingsScrollAnchor(SettingsScrollAnchor.searchKey(key.anchor)),
                    secret = true,
                    summarizeAsConfigured = true,
                    summaryOverride = when {
                        key == SettingsKey.Tmdb -> tmdbProblem
                        key == SettingsKey.Seekr && seekrValid == false -> "Seekr did not accept this key"
                        else -> null
                    },
                    onSave = { save(key, it.trim()) },
                )
            }
        }
    }
    val done = { value: String -> asking?.let { save(it, value.trim()) }; asking = null }
    when (asking) {
        SettingsKey.AnimeSkip -> AnimeSkipClientIdDialog(player.animeSkipClientId, onSave = done, onDismiss = { asking = null })
        SettingsKey.SkipDb -> SkipDbApiKeyDialog(player.skipDbApiKey, onSave = done, onDismiss = { asking = null })
        SettingsKey.IntroDb -> IntroDbApiKeyDialog(player.introDbApiKey, onSave = done, onDismiss = { asking = null })
        else -> Unit
    }
}

private fun save(key: SettingsKey, value: String) {
    when (key) {
        SettingsKey.Tmdb -> { TmdbSettingsRepository.setApiKey(value); saveAddonKeys { it.copy(tmdb = value) } }
        SettingsKey.MdbList -> { MdbListSettingsRepository.setApiKey(value); saveAddonKeys { it.copy(mdblist = value) } }
        SettingsKey.Tvdb -> { TvdbSettingsRepository.setApiKey(value); saveAddonKeys { it.copy(tvdb = value) } }
        SettingsKey.FanartTv -> { saveMusic { it.copy(fanartApiKey = value) }; saveAddonKeys { it.copy(fanart = value) } }
        SettingsKey.Ai -> DiscoverAiSettingsRepository.setApiKey(value)
        SettingsKey.Gemini -> { saveMusic { it.copy(geminiApiKey = value) }; saveAddonKeys { it.copy(gemini = value) } }
        SettingsKey.LastFm -> saveMusic { it.copy(lastFmApiKey = value) }
        SettingsKey.AudioDb -> saveMusic { it.copy(audioDbKey = value) }
        SettingsKey.Seekr -> PlayerSettingsRepository.setSeekrApiKey(value)
        SettingsKey.AnimeSkip -> PlayerSettingsRepository.setAnimeSkipClientId(value)
        SettingsKey.SkipDb -> PlayerSettingsRepository.setSkipDbApiKey(value)
        SettingsKey.IntroDb -> PlayerSettingsRepository.setIntroDbApiKey(value)
        SettingsKey.SteamGridDb -> GameLibrarySettingsRepository.setSteamGridDbApiKey(value)
        SettingsKey.Rpdb -> saveAddonKeys { it.copy(rpdb = value) }
        SettingsKey.Govee -> LightsSettingsRepository.setGoveeApiKey(value)
        SettingsKey.ApiFootball -> LiveScoreSettingsRepository.setApiFootballKey(value)
    }
}

private fun saveMusic(change: (MusicLibrarySettings) -> MusicLibrarySettings) =
    MusicLibraryRepository.updateSettings(change(MusicLibraryRepository.state.value.settings))

/** The servers read their keys when they start, so a new one restarts them (only while they are switched on). */
private fun saveAddonKeys(change: (LocalAddonKeys) -> LocalAddonKeys) {
    val now = LocalAddonSettingsRepository.state.value
    val keys = change(now.keys)
    if (keys == now.keys) return
    LocalAddonSettingsRepository.setKeys(keys)
    if (now.enabled) LocalAddonHost.apply()
}
