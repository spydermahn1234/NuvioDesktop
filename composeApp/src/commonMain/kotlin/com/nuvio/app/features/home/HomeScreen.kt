package com.nuvio.app.features.home

import com.nuvio.app.core.perf.PerfTelemetry
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.watchprogress.NextUpNoCardCache
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import com.nuvio.app.core.network.NetworkCondition
import com.nuvio.app.core.network.NetworkStatusRepository
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.locallibrary.isLocalLibraryId
import com.nuvio.app.features.search.SearchRepository
import com.nuvio.app.features.discover.DiscoverRecommendationsRepository
import com.nuvio.app.features.cloud.CloudLibraryContentType
import com.nuvio.app.features.playlist.PlaylistContinueWatchingSnapshot
import com.nuvio.app.features.cloud.CloudLibraryRepository
import com.nuvio.app.features.cloud.CloudLibraryUiState
import com.nuvio.app.features.cloud.findPlaybackTargetForProgress
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.details.MetahubService
import com.nuvio.app.features.metadata.isAnimeSeasonArtUrl
import com.nuvio.app.features.details.SeriesPrimaryAction
import com.nuvio.app.features.details.seriesPrimaryAction
import com.nuvio.app.features.streams.CwStreamCache
import com.nuvio.app.features.tmdb.HeroImageSource
import com.nuvio.app.features.tmdb.TmdbSettings
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import com.nuvio.app.features.simkl.SimklAuthRepository
import com.nuvio.app.features.simkl.simklContinueWatchingCutoffMs
import com.nuvio.app.features.simkl.SimklLibraryRepository
import com.nuvio.app.features.simkl.SimklRewatchRepository
import com.nuvio.app.features.simkl.SimklSettingsRepository
import com.nuvio.app.features.trakt.TraktAuthRepository
import com.nuvio.app.features.trakt.TraktCalendarRepository
import com.nuvio.app.features.trakt.TRAKT_CONTINUE_WATCHING_DAYS_CAP_ALL
import com.nuvio.app.features.trakt.TraktSettingsRepository
import com.nuvio.app.features.trakt.normalizeTraktContinueWatchingDaysCap
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watchprogress.CachedInProgressItem
import com.nuvio.app.features.watchprogress.CachedNextUpItem
import com.nuvio.app.features.watchprogress.ContinueWatchingArtworkDiagnostics
import com.nuvio.app.features.watchprogress.ContinueWatchingEnrichmentCache
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import com.nuvio.app.features.watchprogress.ContinueWatchingPreferencesRepository
import com.nuvio.app.features.watchprogress.ContinueWatchingArtworkFailures
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import com.nuvio.app.features.watchprogress.needsEpisodeStillRefresh
import com.nuvio.app.features.watchprogress.ContinueWatchingSortMode
import com.nuvio.app.features.watchprogress.isMalformedNextUpSeedContentId
import com.nuvio.app.features.watchprogress.isWithinContinueWatchingWindow
import com.nuvio.app.features.watchprogress.continueWatchingWindowHorizonMs
import com.nuvio.app.features.watchprogress.isSeriesTypeForContinueWatching
import com.nuvio.app.features.watchprogress.nextUpDismissKey
import com.nuvio.app.features.watchprogress.shouldTreatAsInProgressForContinueWatching
import com.nuvio.app.features.watchprogress.shouldUseAsCompletedSeedForContinueWatching
import com.nuvio.app.features.watchprogress.WatchProgressClock
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import com.nuvio.app.features.watchprogress.WatchProgressSourceTraktPlayback
import com.nuvio.app.features.watchprogress.buildContinueWatchingEpisodeSubtitle
import com.nuvio.app.features.tracking.ContinueWatchingSource
import com.nuvio.app.features.tracking.ContinueWatchingSourceRepository
import com.nuvio.app.features.tracking.TrackingProviderId
import com.nuvio.app.features.tracking.TrackingProviderRegistry
import com.nuvio.app.features.watchprogress.continueWatchingEntries
import com.nuvio.app.features.watchprogress.toContinueWatchingItem
import com.nuvio.app.features.watchprogress.toUpNextContinueWatchingItem
import com.nuvio.app.features.watching.application.WatchingState
import com.nuvio.app.features.watching.domain.WatchingCompletedEpisode
import com.nuvio.app.features.watching.domain.WatchingContentRef
import com.nuvio.app.features.watching.domain.isReleasedBy
import com.nuvio.app.features.collection.CollectionRepository
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.watchprogress.isUpcoming
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import com.nuvio.app.features.trakt.TraktEpisodeMappingService
import kotlinx.coroutines.CancellationException
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Continue Watching / Next Up state that has to outlive one HomeScreen.
 *
 * Opening details disposes HomeScreen (the tabs route leaves the NavHost composition), and this
 * state lived in its `remember`s. Every return therefore started from nothing: no seeds (Next Up was
 * cleared), the disk snapshot shown as a stand-in, then the seed pass and the live resolution
 * replacing it ~100+ ms later in a different order and set. The shelf re-keys on order, so the Continue
 * Watching row visibly jumped every time the user came back (2026-10-19). The artwork-refresh marker
 * also restarted at -1, which forced uncached meta refetches for stale-artwork cards on every return.
 *
 * Held here for the session (per profile), the first frame after a return shows exactly the row the
 * user left, and the seed pass and resolution only change it when something actually changed — the
 * same as if HomeScreen had stayed composed.
 */
private object HomeContinueWatchingMemory {
    private var profileId: Int? = null
    var nextUpSeeds: List<CompletedSeriesCandidate>? = null
        private set
    var nextUpItemsBySeries: Map<String, Pair<Long, ContinueWatchingItem>> = emptyMap()
        private set
    var processedNextUpContentIds: Set<String> = emptySet()
        private set
    var appliedArtworkRefreshVersion: Int = -1
        private set

    /** This profile's memory; a different profile starts clean. */
    fun forProfile(id: Int): HomeContinueWatchingMemory {
        if (profileId != id) {
            profileId = id
            nextUpSeeds = null
            nextUpItemsBySeries = emptyMap()
            processedNextUpContentIds = emptySet()
            appliedArtworkRefreshVersion = -1
        }
        return this
    }

    fun storeSeeds(id: Int, seeds: List<CompletedSeriesCandidate>) {
        forProfile(id).nextUpSeeds = seeds
    }

    fun storeResolution(
        id: Int,
        items: Map<String, Pair<Long, ContinueWatchingItem>>,
        processed: Set<String>,
        appliedArtworkVersion: Int,
    ) {
        forProfile(id)
        nextUpItemsBySeries = items
        processedNextUpContentIds = processed
        appliedArtworkRefreshVersion = appliedArtworkVersion
    }
}

@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    contentMode: HomeContentMode = HomeContentMode.Normal,
    onLoadMoreCatalog: ((HomeCatalogSection) -> Unit)? = null,
    onPosterClick: ((MetaPreview) -> Unit)? = null,
    onPosterLongClick: ((MetaPreview) -> Unit)? = null,
    onContinueWatchingClick: ((ContinueWatchingItem) -> Unit)? = null,
    onContinueWatchingPlay: ((ContinueWatchingItem) -> Unit)? = null,
    onContinueWatchingSourceShortcut: ((ContinueWatchingItem) -> Unit)? = null,
    onContinueWatchingLongPress: ((ContinueWatchingItem) -> Unit)? = null,
    onFolderClick: ((collectionId: String, folderId: String) -> Unit)? = null,
    onCastClick: ((HeroCastMember) -> Unit)? = null,
    onFirstCatalogRendered: (() -> Unit)? = null,
) {
    LaunchedEffect(Unit) {
        withContext(Dispatchers.Default) {
            AddonRepository.initialize()
            CollectionRepository.initialize()
            ContinueWatchingPreferencesRepository.ensureLoaded()
            HomeCatalogSettingsRepository.snapshot()
            TraktSettingsRepository.ensureLoaded()
            TraktAuthRepository.ensureLoaded()
            WatchedRepository.ensureLoaded()
            WatchProgressRepository.ensureLoaded()
        }
    }
    val addonsUiState by AddonRepository.uiState.collectAsStateWithLifecycle()
    val homeUiState by HomeRepository.uiState.collectAsStateWithLifecycle()
    val homeSettingsUiState by HomeCatalogSettingsRepository.uiState.collectAsStateWithLifecycle()
    val watchedUiState by WatchedRepository.uiState.collectAsStateWithLifecycle()
    val discoverUiState by remember {
        SearchRepository.discoverUiState
    }.collectAsStateWithLifecycle()

    // Discover catalogs are derived from the installed addons, so this is lazy — nothing here runs
    // until the user actually opens the tab. The browsing filters are keys too: the repository
    // reuses its feed when they are unchanged, and refetches when a Settings visit flipped one.
    LaunchedEffect(
        contentMode,
        addonsUiState.addons,
        homeSettingsUiState.hideUnreleasedContent,
        homeSettingsUiState.hideWatchedContent,
    ) {
        if (contentMode is HomeContentMode.Discover) {
            SearchRepository.refreshDiscover(addonsUiState.addons)
        }
    }
    val discoverRecommendations by DiscoverRecommendationsRepository.uiState.collectAsStateWithLifecycle()
    // Seeds come from watch history and cost a TMDB request each, so this is lazy too and cached
    // for an hour by the repository. Keyed on the Discover settings as well as the mode: the
    // repository drops its cache when they change, and without the key nothing would ask it to,
    // because HomeScreen stays composed the whole time the user is in Settings.
    val discoverRowSettingsKey = remember(homeSettingsUiState) {
        listOf(
            homeSettingsUiState.discoverBecauseYouWatchedRows,
            homeSettingsUiState.discoverHideWatched,
            homeSettingsUiState.discoverFinishWhatYouStartedEnabled,
            homeSettingsUiState.discoverFinishIdleDays,
            homeSettingsUiState.discoverMoreLikeFavouritesEnabled,
            homeSettingsUiState.discoverHiddenGemsEnabled,
            homeSettingsUiState.discoverTopPicksEnabled,
            homeSettingsUiState.discoverPeopleRowsEnabled,
            homeSettingsUiState.discoverTrendingGenreRows,
            homeSettingsUiState.discoverExcludedGenres.sorted().joinToString(","),
            homeSettingsUiState.hideUnreleasedContent,
            // Both halves of row management: the definitions decide what gets built, the order
            // decides what it looks like. The repository treats them differently — a reorder
            // re-sorts what it already has — but either one has to bring us back here first.
            homeSettingsUiState.discoverCustomRows.joinToString(";"),
            homeSettingsUiState.discoverRowOrder.joinToString(","),
        ).joinToString("|")
    }
    LaunchedEffect(contentMode, discoverRowSettingsKey) {
        if (contentMode is HomeContentMode.Discover) {
            DiscoverRecommendationsRepository.refresh()
        }
    }

    // Library mode state. Load it off the composition path so Home startup doesn't pay
    // for library/provider cache work before the user opens Library.
    LaunchedEffect(contentMode) {
        if (contentMode is HomeContentMode.Library) {
            withContext(Dispatchers.Default) {
                LibraryRepository.ensureLoaded()
            }
        }
    }
    val libraryUiState by LibraryRepository.uiState.collectAsStateWithLifecycle()
    // The debrid cloud listing is fetched when a library view first shows, not at launch: TorBox alone was
    // three list calls, 1.6 s and ~620 KB on every start (2026-11-29) for sections only Library mode draws.
    // Keyed on Debrid cloud settings too, because HomeScreen stays alive in KeptAliveLayer while Settings is open.
    val inLibraryMode = contentMode is HomeContentMode.Library
    val debridCloudSettings by com.nuvio.app.features.debrid.DebridSettingsRepository.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(
        inLibraryMode,
        debridCloudSettings.cloudLibraryEnabled,
        debridCloudSettings.cloudLibraryWindow,
        debridCloudSettings.providerApiKeys,
    ) {
        if (inLibraryMode) CloudLibraryRepository.ensureLoaded()
    }
    // Trigger SIMKL library enrichment once addons AND library items are both ready.
    // Using all three as keys handles the race where either loads after the other.
    val enabledAddonCount = remember(addonsUiState.addons) {
        addonsUiState.addons.enabledAddons().size
    }
    val simklLibraryHasLoaded by SimklLibraryRepository.uiState.collectAsStateWithLifecycle()
    val tmdbSettingsUiState by TmdbSettingsRepository.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(contentMode, enabledAddonCount, simklLibraryHasLoaded.hasLoaded) {
        if (contentMode is HomeContentMode.Library &&
            enabledAddonCount > 0 &&
            simklLibraryHasLoaded.hasLoaded &&
            simklLibraryHasLoaded.allItems.isNotEmpty()
        ) {
            delay(HOME_STARTUP_METADATA_GRACE_MS)
            SimklLibraryRepository.triggerEnrichment()
        }
    }

    // Clear the search repository when leaving the search screen entirely.
    LaunchedEffect(contentMode) {
        if (contentMode !is HomeContentMode.Search) {
            SearchRepository.clear()
        }
    }

    // Computed at composable scope so both the main enrichment and the focused-item
    // enrichment LaunchedEffects can reference it without duplicating the snapshot call.
    val tmdbImageModeOn = remember(tmdbSettingsUiState) { tmdbSettingsUiState.heroTmdbImageModeOn() }
    val discoverAllFiltersLabel = stringResource(Res.string.discover_all_filters)
    // fork:home-live-tv - Live TV favourites as a row on Home.
    LaunchedEffect(Unit) { HomeLiveTvRow.start() }
    // fork:fanart-look menu-art - what stands behind Music, YouTube and Live TV on the Home line.
    val fanartEntries = com.nuvio.app.features.navbar.rememberNavBarEntries()
    LaunchedEffect(fanartEntries) { com.nuvio.app.features.home.fanart.FanartMenuArt.follow(com.nuvio.app.features.home.fanart.FanartRules.words(fanartEntries)) }
    val liveTvCards by HomeLiveTvRow.cards.collectAsStateWithLifecycle()

    // The rows of Home and of Discover. Search and the Library have pages of their own, which read their own stores.
    val effectiveSections: List<HomeCatalogSection> = remember(
        contentMode, discoverUiState, discoverRecommendations, discoverAllFiltersLabel, homeUiState.sections, liveTvCards,
    ) {
        when (contentMode) {
            is HomeContentMode.Normal -> buildList {
                LiveTvHomeRules.section(liveTvCards, title = "Live TV", subtitle = "Your favourite channels, on now")?.let(::add)
                addAll(homeUiState.sections)
            }
            is HomeContentMode.Search, is HomeContentMode.Library -> emptyList()
            // Row 1 is the addon catalog browser lifted out of Search; the generated
            // "Because you watched …" rows follow it.
            is HomeContentMode.Discover -> buildList {
                val catalog = discoverUiState.selectedCatalog
                if (discoverUiState.tmdbSelected) {
                    add(
                        HomeCatalogSection(
                            key = DISCOVER_BROWSER_ROW_KEY,
                            title = "TMDB",
                            subtitle = "TMDB",
                            addonName = "TMDB",
                            // Built in memory like a generated row: "See all" reads what the row
                            // has loaded so far back out of the repository.
                            target = com.nuvio.app.features.catalog.CatalogTarget.DiscoverRow(
                                rowKey = DISCOVER_BROWSER_ROW_KEY,
                                contentType = if (discoverUiState.tmdbQuery.media == com.nuvio.app.features.discover.TmdbBrowseMedia.Tv) "series" else "movie",
                            ),
                            items = discoverUiState.items,
                            paginates = true,
                            hasMore = discoverUiState.canLoadMore,
                            nextSkip = discoverUiState.nextSkip,
                            isLoadingMore = discoverUiState.isLoading && discoverUiState.items.isNotEmpty(),
                        ),
                    )
                } else if (catalog != null) {
                    add(
                        HomeCatalogSection(
                            key = DISCOVER_BROWSER_ROW_KEY,
                            title = "${catalog.catalogName} • ${discoverUiState.selectedGenre ?: discoverAllFiltersLabel}",
                            subtitle = catalog.addonName,
                            addonName = catalog.addonName,
                            target = com.nuvio.app.features.catalog.CatalogTarget.Addon(
                                manifestUrl = catalog.manifestUrl,
                                contentType = catalog.type,
                                catalogId = catalog.catalogId,
                                genre = discoverUiState.selectedGenre,
                                supportsPagination = discoverUiState.paginates,
                            ),
                            items = discoverUiState.items,
                            // Unlike the old Search-hosted row, this one paginates in place: it is
                            // the tab's primary browsing surface, not a preview of one. Not
                            // inlineOnly, though — that flag overrode "See more arrows" outright,
                            // so the toggle changed Home and left this tab untouched. The row is
                            // now decided exactly like a Home catalog: infinite unless the user
                            // asked for capped previews with an arrow into the full catalog.
                            // The feed's verdict, not the manifest's: a catalog that fills a page
                            // pages whether or not it advertised `skip`, and going by the manifest
                            // alone froze such rows at page one with no way to scroll further.
                            paginates = discoverUiState.paginates,
                            hasMore = discoverUiState.canLoadMore,
                            nextSkip = discoverUiState.nextSkip,
                            isLoadingMore = discoverUiState.isLoading && discoverUiState.items.isNotEmpty(),
                        ),
                    )
                }
                discoverRecommendations.rows.forEach { row ->
                    add(
                        HomeCatalogSection(
                            // A placeholder keeps its DISCOVER_PLACEHOLDER_KEY_PREFIX key, which is
                            // how the row renderer knows to draw a skeleton instead of a shelf.
                            key = row.key,
                            title = row.title,
                            subtitle = "",
                            addonName = "",
                            // Generated, not addon-backed: "See all" reads the built row back
                            // out of DiscoverRecommendationsRepository rather than fetching. A
                            // placeholder has no items and never draws an arrow, so its target
                            // is inert.
                            target = com.nuvio.app.features.catalog.CatalogTarget.DiscoverRow(
                                rowKey = row.key,
                                contentType = row.items.firstOrNull()?.type ?: "movie",
                            ),
                            items = row.items,
                        ),
                    )
                }
            }.ensureUniqueKeys()
        }
    }

    var continueWatchingMetadataStartupGraceUsed by remember { mutableStateOf(false) }
    val collections by CollectionRepository.collections.collectAsStateWithLifecycle()
    val continueWatchingPreferences by ContinueWatchingPreferencesRepository.uiState.collectAsStateWithLifecycle()
    val watchProgressUiState by WatchProgressRepository.uiState.collectAsStateWithLifecycle()
    val continueWatchingSource by ContinueWatchingSourceRepository.uiState.collectAsStateWithLifecycle()
    val connectedTrackingProviders by TrackingProviderRegistry.connectedProviderIds.collectAsStateWithLifecycle()
    val continueWatchingRemoteSourceActive = isContinueWatchingRemoteSourceActive(
        source = continueWatchingSource,
        connectedProviderIds = connectedTrackingProviders,
    )
    val cloudLibraryUiState by CloudLibraryRepository.uiState.collectAsStateWithLifecycle()
    val networkStatusUiState by NetworkStatusRepository.uiState.collectAsStateWithLifecycle()
    val traktSettingsUiState by TraktSettingsRepository.uiState.collectAsStateWithLifecycle()
    val isTraktAuthenticated by TraktAuthRepository.isAuthenticated.collectAsStateWithLifecycle()
    var observedOfflineState by remember { mutableStateOf(false) }

    LaunchedEffect(networkStatusUiState.condition) {
        when (networkStatusUiState.condition) {
            NetworkCondition.NoInternet,
            NetworkCondition.ServersUnreachable,
            -> {
                observedOfflineState = true
            }

            NetworkCondition.Online -> {
                if (observedOfflineState) {
                    observedOfflineState = false
                    HomeRepository.refresh(addonsUiState.addons.enabledAddons(), force = true)
                }
            }

            NetworkCondition.Unknown,
            NetworkCondition.Checking,
            -> Unit
        }
    }

    val simklIsAuthenticated by SimklAuthRepository.isAuthenticated.collectAsStateWithLifecycle()
    val simklSettingsUiState by SimklSettingsRepository.uiState.collectAsStateWithLifecycle()

    // Trakt-specific CW behaviours — day-cap window, dropped-show exclusion, entry remapping —
    // apply only when Trakt is the selected source.
    //
    // This used to derive the answer from `traktSettings.watchProgressSource` and SIMKL's
    // `asCwSource`, the per-provider flags that `ContinueWatchingSourceRepository` replaced. Both
    // are now write-free leftovers — nothing has set either since the single-selection migration —
    // so this read was stuck on whatever those values happened to be, and for anyone who chose
    // their source after the migration that means "no source is active" and the day-cap filters
    // below silently did nothing.
    val isTraktProgressActive = remember(isTraktAuthenticated, continueWatchingSource) {
        continueWatchingSource == ContinueWatchingSource.TRAKT && isTraktAuthenticated
    }

    val effectiveWatchProgressEntries = remember(
        watchProgressUiState.entries,
        isTraktProgressActive,
        traktSettingsUiState.continueWatchingDaysCap,
    ) {
        val filtered = if (isTraktProgressActive) {
            watchProgressUiState.entries.filter { !WatchProgressRepository.isDroppedShow(it.parentMetaId) }
        } else {
            watchProgressUiState.entries
        }
        filterEntriesForTraktContinueWatchingWindow(
            entries = filtered,
            isTraktProgressActive = isTraktProgressActive,
            daysCap = traktSettingsUiState.continueWatchingDaysCap,
            nowEpochMs = WatchProgressClock.nowEpochMs(),
        )
    }

    // Off the UI thread: seeding walks the whole watched history (13k+ items is ordinary) and
    // reruns on every progress or history change; at launch it sat in Home's first composition in
    // the stall samples. Null until the first pass lands, so the launch overlay can wait for it
    // (see hasLocalContinueWatchingRow) instead of Next Up popping into a row already on screen;
    // afterwards a rerun keeps showing the previous seeds until the new ones are ready.
    // Read directly: the collected profile state is declared further down. Seeds from this profile's
    // last pass (see HomeContinueWatchingMemory), so a return from details starts where it left off.
    val seedMemoryProfileId = ProfileRepository.state.value.activeProfile?.profileIndex ?: 1
    val simklRewatchUiState by SimklRewatchRepository.uiState.collectAsStateWithLifecycle()
    val nextUpSeedCandidatesOrNull by produceState<List<CompletedSeriesCandidate>?>(
        HomeContinueWatchingMemory.forProfile(seedMemoryProfileId).nextUpSeeds,
        watchProgressUiState.entries,
        watchedUiState.items,
        watchedUiState.sourceHistoryKeys,
        isTraktProgressActive,
        continueWatchingPreferences.upNextFromFurthestEpisode,
        continueWatchingPreferences.seedNextUpFromNuvioSync,
        continueWatchingRemoteSourceActive,
        continueWatchingSource,
        simklRewatchUiState.sessions,
    ) {
        // Read on the UI thread, where the keys were, then handed to the background as plain values.
        val progressEntries = watchProgressUiState.entries
        val watchedState = watchedUiState
        val traktProgressActive = isTraktProgressActive
        val remoteSourceActive = continueWatchingRemoteSourceActive
        val source = continueWatchingSource
        val seedFromNuvioSync = continueWatchingPreferences.seedNextUpFromNuvioSync
        val fromFurthestEpisode = continueWatchingPreferences.upNextFromFurthestEpisode
        value = withContext(Dispatchers.Default) {
            val filteredEntries = if (traktProgressActive) {
                progressEntries.filter { !WatchProgressRepository.isDroppedShow(it.parentMetaId) }
            } else {
                progressEntries
            }
            // The watched store is its own subsystem, not scoped to the Continue Watching source, so
            // seeding Up Next from all of it while a remote source is selected mixes that source's rows
            // with the whole local history — opt-in. The source's own imported history always seeds:
            // discarding it too left MDBList, which supplies only paused sessions, with no next-up rows.
            val watchedSeedItems = when {
                !remoteSourceActive -> watchedState.items
                seedFromNuvioSync -> watchedState.items
                else -> com.nuvio.app.features.watched.sourceProviderWatchedItems(
                    items = watchedState.items,
                    providerStorageId = source.providerId?.storageId,
                    sourceHistoryProvider = watchedState.sourceHistoryProvider,
                    sourceHistoryKeys = watchedState.sourceHistoryKeys,
                )
            }
            val filteredWatchedItems = if (traktProgressActive) {
                watchedSeedItems.filter { !WatchProgressRepository.isDroppedShow(it.id) }
            } else {
                watchedSeedItems
            }
            com.nuvio.app.features.watchprogress.NextUpDiagnostics.logSourceGate(
                continueWatchingSource = source.name,
                remoteSourceActive = remoteSourceActive,
                seedFromNuvioSyncEnabled = seedFromNuvioSync,
                progressEntryCount = filteredEntries.size,
                watchedItemCount = watchedState.items.size,
                watchedSeedCount = filteredWatchedItems.size,
            )
            buildHomeNextUpSeedCandidates(
                progressEntries = filteredEntries,
                watchedItems = filteredWatchedItems,
                isTraktProgressActive = traktProgressActive,
                preferFurthestEpisode = fromFurthestEpisode,
                nowEpochMs = WatchProgressClock.nowEpochMs(),
                rewatchSeedFor = SimklRewatchRepository::rewatchSeedFor,
            )
        }.also { seeds -> HomeContinueWatchingMemory.storeSeeds(seedMemoryProfileId, seeds) }
    }
    val allNextUpSeedCandidates = nextUpSeedCandidatesOrNull.orEmpty()
    val nextUpSeedsReady = nextUpSeedCandidatesOrNull != null

    // Trakt seeds come from /sync/watched/shows, which says nothing about the next episode, so
    // the window reads its air date from the Trakt calendar. Loaded only while the window is on:
    // "All history" never asks the question, and the load is a few month requests once per run.
    val traktCalendarState by TraktCalendarRepository.uiState.collectAsStateWithLifecycle()
    val traktCalendarAiringsByContent = remember(traktCalendarState.entriesByDate) {
        indexCalendarAiringsByContent(traktCalendarState.entriesByDate)
    }
    LaunchedEffect(isTraktProgressActive, traktSettingsUiState.continueWatchingDaysCap) {
        if (!isTraktProgressActive) return@LaunchedEffect
        val daysCap = normalizeTraktContinueWatchingDaysCap(traktSettingsUiState.continueWatchingDaysCap)
        if (daysCap == TRAKT_CONTINUE_WATCHING_DAYS_CAP_ALL) return@LaunchedEffect
        val now = WatchProgressClock.nowEpochMs()
        val cutoffMs = now - (daysCap.toLong() * MILLIS_PER_DAY)
        TraktCalendarRepository.ensureMonthsThrough(continueWatchingWindowHorizonMs(cutoffMs, now))
    }

    val recentNextUpSeedCandidates = remember(
        allNextUpSeedCandidates,
        isTraktProgressActive,
        traktSettingsUiState.continueWatchingDaysCap,
        traktCalendarAiringsByContent,
        simklIsAuthenticated,
        continueWatchingSource,
        simklSettingsUiState.simklContinueWatchingDaysCap,
    ) {
        val simklCwActive = simklIsAuthenticated &&
            continueWatchingSource == ContinueWatchingSource.SIMKL
        val now = WatchProgressClock.nowEpochMs()
        var candidates = filterHomeNextUpCandidatesForTraktContinueWatchingWindow(
            candidates = allNextUpSeedCandidates,
            isTraktProgressActive = isTraktProgressActive,
            daysCap = traktSettingsUiState.continueWatchingDaysCap,
            nowEpochMs = now,
            upcomingAirEpochMs = { candidate ->
                nextAiringAfterSeed(
                    airings = traktCalendarAiringsByContent[candidate.content.id],
                    seedSeasonNumber = candidate.seasonNumber,
                    seedEpisodeNumber = candidate.episodeNumber,
                )
            },
        )
        if (simklCwActive) {
            // The repository already windows SIMKL rows before they get here (its drops are the
            // `DROPPED@source-window` lines); this pass exists so the two can never disagree.
            candidates = filterHomeNextUpCandidatesForContinueWatchingWindow(
                candidates = candidates,
                cutoffMs = simklContinueWatchingCutoffMs(
                    daysCap = simklSettingsUiState.simklContinueWatchingDaysCap,
                    nowEpochMs = now,
                ),
                nowEpochMs = now,
            )
        }
        candidates
    }

    val activeNextUpSeedContentIds = remember(allNextUpSeedCandidates) {
        allNextUpSeedCandidates.mapTo(mutableSetOf()) { candidate -> candidate.content.id }
    }

    val currentNextUpSeedByContentId = remember(allNextUpSeedCandidates) {
        allNextUpSeedCandidates.associate { candidate ->
            candidate.content.id to candidate.seedKey
        }.toMap()
    }

    val visibleContinueWatchingEntries = remember(effectiveWatchProgressEntries) {
        effectiveWatchProgressEntries.continueWatchingEntries(limit = HomeContinueWatchingMaxRecentProgressItems)
    }

    val watchProgressSeedKey = remember(watchProgressUiState.entries) {
        watchProgressUiState.entries.map { entry ->
            Triple(entry.parentMetaId, entry.seasonNumber, entry.episodeNumber)
        }
    }

    LaunchedEffect(visibleContinueWatchingEntries) {
        if (visibleContinueWatchingEntries.any(WatchProgressEntry::isCloudLibraryProgressEntry)) {
            CloudLibraryRepository.ensureLoaded()
        }
    }

    val latestCompletedSeedBySeries = remember(allNextUpSeedCandidates) {
        allNextUpSeedCandidates
            .groupBy { candidate -> candidate.content.id }
            .mapValues { (_, candidates) -> candidates.maxBy { candidate -> candidate.markedAtEpochMs } }
    }

    val nextUpSuppressedSeriesIds = remember(visibleContinueWatchingEntries, latestCompletedSeedBySeries) {
        visibleContinueWatchingEntries
            .asSequence()
            .filter { entry -> entry.parentMetaType.isSeriesTypeForContinueWatching() }
            .filter { entry ->
                shouldTreatAsActiveInProgressForNextUpSuppression(
                    progress = entry,
                    latestCompletedSeed = latestCompletedSeedBySeries[entry.parentMetaId],
                )
            }
            .map { entry -> entry.parentMetaId }
            .filter(String::isNotBlank)
            .toSet()
    }

    val completedSeriesCandidates = remember(recentNextUpSeedCandidates, nextUpSuppressedSeriesIds) {
        recentNextUpSeedCandidates.filter { candidate ->
            candidate.content.id !in nextUpSuppressedSeriesIds
        }.also { survivors ->
            com.nuvio.app.features.watchprogress.NextUpDiagnostics.logSeedFunnel(
                allSeeds = allNextUpSeedCandidates,
                afterDayCap = recentNextUpSeedCandidates,
                afterSuppression = survivors,
                traktActive = isTraktProgressActive,
                traktDaysCap = traktSettingsUiState.continueWatchingDaysCap,
                simklActive = simklIsAuthenticated &&
                    continueWatchingSource == ContinueWatchingSource.SIMKL,
                simklDaysCap = simklSettingsUiState.simklContinueWatchingDaysCap,
                nowEpochMs = WatchProgressClock.nowEpochMs(),
            )
        }
    }
    val profileState by ProfileRepository.state.collectAsStateWithLifecycle()
    val activeProfileId = profileState.activeProfile?.profileIndex ?: 1
    val cwCacheClearVersion by ContinueWatchingEnrichmentCache.cacheCleared.collectAsStateWithLifecycle()
    val cwArtworkRefreshVersion by ContinueWatchingEnrichmentCache.artworkRefreshRequests
        .collectAsStateWithLifecycle()

    var nextUpItemsBySeries by remember(activeProfileId) {
        mutableStateOf(HomeContinueWatchingMemory.forProfile(activeProfileId).nextUpItemsBySeries)
    }
    var processedNextUpContentIds by remember(activeProfileId) {
        mutableStateOf(HomeContinueWatchingMemory.forProfile(activeProfileId).processedNextUpContentIds)
    }
    // Lets the resolution effect tell a manual-resync run apart from the many other reasons it
    // re-runs, so only the resync pays for a meta refetch.
    // -1 makes the first settled Home pass a real artwork refresh. The persisted CW snapshot is
    // specifically what survives an app update/restart, so treating launch as already applied
    // leaves placeholder episode art untouched until the user happens to finish another episode.
    var appliedArtworkRefreshVersion by remember(activeProfileId) {
        mutableStateOf(HomeContinueWatchingMemory.forProfile(activeProfileId).appliedArtworkRefreshVersion)
    }
    // Kept for the next HomeScreen (see HomeContinueWatchingMemory); the effect below and the
    // resolution pass write these from several places, so watch the state rather than each write.
    LaunchedEffect(activeProfileId) {
        snapshotFlow { Triple(nextUpItemsBySeries, processedNextUpContentIds, appliedArtworkRefreshVersion) }
            .collect { (items, processed, applied) ->
                HomeContinueWatchingMemory.storeResolution(activeProfileId, items, processed, applied)
            }
    }

    LaunchedEffect(activeProfileId, cwCacheClearVersion) {
        com.nuvio.app.features.watchprogress.NextUpDiagnostics.reset()
        ContinueWatchingArtworkDiagnostics.reset()
        if (cwCacheClearVersion == 0) return@LaunchedEffect
        nextUpItemsBySeries = emptyMap()
        processedNextUpContentIds = emptySet()
    }

    val cachedSnapshots = remember(activeProfileId, cwCacheClearVersion) {
        ContinueWatchingEnrichmentCache.getSnapshots()
    }
    val shouldValidateMissingNextUpSeeds = remember(
        isTraktProgressActive,
        watchProgressUiState.hasLoadedRemoteProgress,
        watchedUiState.isLoaded,
    ) {
        if (isTraktProgressActive) {
            watchProgressUiState.hasLoadedRemoteProgress
        } else {
            watchedUiState.isLoaded
        }
    }
    val cachedNextUpItems = remember(
        cachedSnapshots.first,
        continueWatchingPreferences.dismissedNextUpKeys,
        activeNextUpSeedContentIds,
        currentNextUpSeedByContentId,
        isTraktProgressActive,
        watchProgressUiState.hasLoadedRemoteProgress,
        shouldValidateMissingNextUpSeeds,
        processedNextUpContentIds,
        nextUpItemsBySeries,
        continueWatchingPreferences.showUnairedNextUp,
        watchedUiState.isLoaded,
    ) {
        cachedSnapshots.first.mapNotNull { cached ->
            if (
                shouldValidateMissingNextUpSeeds &&
                cached.contentId !in activeNextUpSeedContentIds
            ) {
                return@mapNotNull null
            }
            val currentSeed = currentNextUpSeedByContentId[cached.contentId]
            if (currentSeed != null) {
                val (currentSeason, currentEpisode) = currentSeed
                val seedChanged = currentSeason != cached.seedSeason || currentEpisode != cached.seedEpisode
                if (seedChanged) return@mapNotNull null
            }
            // A pass looked at this series and kept no card for it. Since a failed fetch keeps the
            // cached card in the pass's results, absence here means the current metadata has no
            // card (caught up, or an air date that moved back into the future).
            val passHasRun = if (isTraktProgressActive) {
                watchProgressUiState.hasLoadedRemoteProgress
            } else {
                watchedUiState.isLoaded
            }
            if (
                passHasRun &&
                cached.contentId in processedNextUpContentIds &&
                cached.contentId !in nextUpItemsBySeries.keys
            ) {
                return@mapNotNull null
            }
            if (nextUpDismissKey(cached.contentId, cached.seedSeason, cached.seedEpisode) in continueWatchingPreferences.dismissedNextUpKeys) {
                return@mapNotNull null
            }
            if (!cached.hasAired && !continueWatchingPreferences.showUnairedNextUp) {
                return@mapNotNull null
            }
            if (isTraktProgressActive && WatchProgressRepository.isDroppedShow(cached.contentId)) {
                return@mapNotNull null
            }
            val item = cached.toContinueWatchingItem() ?: return@mapNotNull null
            val sortTimestamp = if (item.isReleaseAlert) {
                com.nuvio.app.features.watchprogress.parseReleaseDateToEpochMs(item.released) ?: cached.lastWatched
            } else {
                cached.lastWatched
            }
            cached.contentId to (sortTimestamp to item)
        }.toMap()
    }
    // Deliberately built from the raw snapshot rather than from cachedNextUpItems: that map drops
    // an entry the moment its seed moves on, which is exactly when a re-resolve happens and
    // exactly when the show's poster and backdrop are still needed as a floor.
    val cachedNextUpArtwork = remember(cachedSnapshots.first) {
        cachedSnapshots.first.associate { cached ->
            cached.contentId to CachedNextUpArtwork(
                poster = cached.poster,
                background = cached.backdrop,
                logo = cached.logo,
                seasonNumber = cached.season,
                episodeNumber = cached.episode,
                episodeThumbnail = cached.episodeThumbnail,
            )
        }
    }
    val cachedInProgressItems = remember(cachedSnapshots.second, isTraktProgressActive) {
        cachedSnapshots.second.mapNotNull { cached ->
            if (isTraktProgressActive && WatchProgressRepository.isDroppedShow(cached.contentId)) {
                return@mapNotNull null
            }
            cached.videoId to cached.toContinueWatchingItem()
        }.toMap()
    }

    val effectivNextUpItems = remember(
        nextUpItemsBySeries,
        cachedNextUpItems,
        continueWatchingPreferences.dismissedNextUpKeys,
        activeNextUpSeedContentIds,
        currentNextUpSeedByContentId,
        shouldValidateMissingNextUpSeeds,
    ) {
        val liveNextUpItems = filterNextUpItemsByCurrentSeeds(
            nextUpItemsBySeries = nextUpItemsBySeries,
            activeSeedContentIds = activeNextUpSeedContentIds,
            currentSeedByContentId = currentNextUpSeedByContentId,
            shouldDropItemsWithoutActiveSeed = shouldValidateMissingNextUpSeeds,
        ).filterValues { (_, item) ->
            nextUpDismissKey(
                item.parentMetaId,
                item.nextUpSeedSeasonNumber,
                item.nextUpSeedEpisodeNumber,
            ) !in continueWatchingPreferences.dismissedNextUpKeys
        }
        if (liveNextUpItems.isNotEmpty()) {
            liveNextUpItems.mapValues { (contentId, pair) ->
                val cachedItem = cachedNextUpItems[contentId]?.second
                pair.first to pair.second.withFallbackMetadata(cachedItem)
            }
        } else {
            cachedNextUpItems
        }
    }

    val rawContinueWatchingItems = remember(
        visibleContinueWatchingEntries,
        cachedInProgressItems,
        effectivNextUpItems,
        nextUpSuppressedSeriesIds,
        continueWatchingPreferences.sortMode,
        cloudLibraryUiState,
    ) {
        buildHomeContinueWatchingItems(
            visibleEntries = visibleContinueWatchingEntries,
            cachedInProgressByVideoId = cachedInProgressItems,
            nextUpItemsBySeries = effectivNextUpItems,
            nextUpSuppressedSeriesIds = nextUpSuppressedSeriesIds,
            sortMode = continueWatchingPreferences.sortMode,
            todayIsoDate = CurrentDateProvider.todayIsoDate(),
            cloudLibraryUiState = cloudLibraryUiState,
        )
    }
    val continueWatchingItems = com.nuvio.app.features.posterservice.rememberContinueWatchingCustomPosters(
        rawContinueWatchingItems,
    )
    val (continueWatchingRowItems, nextUpRowItems, upcomingRowItems) = remember(
        continueWatchingItems,
        continueWatchingPreferences.separateNextUpRow,
        continueWatchingPreferences.separateUpcomingRow,
    ) {
        splitContinueWatchingRows(
            items = continueWatchingItems,
            separateNextUpRow = continueWatchingPreferences.separateNextUpRow,
            separateUpcomingRow = continueWatchingPreferences.separateUpcomingRow,
        )
    }

    // "Previously on" cards for the episodes waiting in Continue Watching, so they are ready by the
    // time one is played. Cache-only unless the break rule says the viewer would get one.
    LaunchedEffect(nextUpRowItems, continueWatchingRowItems) {
        com.nuvio.app.features.preroll.PreviouslyOnRepository.prefetchUpNext(
            (nextUpRowItems + continueWatchingRowItems).mapNotNull { item ->
                val season = item.seasonNumber ?: return@mapNotNull null
                val episode = item.episodeNumber ?: return@mapNotNull null
                if (!item.isNextUp || item.parentMetaType != "series" || item.resumePositionMs > 0L) return@mapNotNull null
                com.nuvio.app.features.preroll.PreviouslyOnRequest(item.parentMetaType, item.parentMetaId, season, episode)
            },
        )
    }

    // What "Add all to playlist" on a card's menu queues: the rows as drawn.
    LaunchedEffect(continueWatchingRowItems, nextUpRowItems, contentMode) {
        if (contentMode is HomeContentMode.Normal) {
            PlaylistContinueWatchingSnapshot.publish(continueWatchingRowItems, nextUpRowItems)
            // Which titles the Continue Watching stream cache may keep, and which it can let go.
            CwStreamCache.onContinueWatchingRows(continueWatchingRowItems + nextUpRowItems)
        }
    }

    // Keyed on the raw rows: a poster-service re-derive changes art, not which titles need metadata.
    LaunchedEffect(rawContinueWatchingItems, tmdbImageModeOn) {
        val metadataTargets = rawContinueWatchingItems
            .filter { it.parentMetaType.equals("series", ignoreCase = true) || it.parentMetaType.equals("anime", ignoreCase = true) }
        if (metadataTargets.isEmpty()) return@LaunchedEffect
        if (!continueWatchingMetadataStartupGraceUsed) {
            continueWatchingMetadataStartupGraceUsed = true
            delay(HOME_STARTUP_METADATA_GRACE_MS)
        }
        val sem = kotlinx.coroutines.sync.Semaphore(4)
        metadataTargets
            .forEach { item ->
                launch {
                    sem.withPermit {
                        runCatching {
                            val meta = com.nuvio.app.features.details.MetaDetailsRepository.fetchLightweightMeta(
                                type = item.parentMetaType,
                                id = item.parentMetaId,
                                preferTmdbImages = tmdbImageModeOn
                            )
                            if (meta != null && !meta.genres.isNullOrEmpty()) {
                                com.nuvio.app.features.player.AnimeContentCache.record(
                                    metaId = item.parentMetaId,
                                    genres = meta.genres,
                                    originalLanguage = meta.language,
                                    originCountries = listOfNotNull(meta.country),
                                )
                            }
                        }
                    }
                }
            }
    }

    val enabledAddons = remember(addonsUiState.addons) {
        addonsUiState.addons.enabledAddons()
    }
    val isRefreshingEnabledAddons = remember(enabledAddons) {
        enabledAddons.any { addon -> addon.isRefreshing }
    }
    val availableManifests = remember(enabledAddons) {
        enabledAddons.mapNotNull { addon -> addon.manifest }
    }

    val metaProviderKey = remember(availableManifests) {
        availableManifests
            .filter { manifest -> manifest.resources.any { resource -> resource.name == "meta" } }
            .map { manifest -> manifest.transportUrl }
            .sorted()
    }

    val serversUiState by remember {
        com.nuvio.app.features.servers.ServerRepository.ensureLoaded()
        com.nuvio.app.features.servers.ServerRepository.uiState
    }.collectAsStateWithLifecycle()
    val hasServerLibraries = serversUiState.enabledConnections.any { it.selectedLibraries.isNotEmpty() }
    val catalogRefreshKey = remember(availableManifests, serversUiState.revision) {
        availableManifests
            .map { manifest ->
                buildString {
                    append(manifest.transportUrl)
                    append(':')
                    append(manifest.catalogs.joinToString(separator = ",") { catalog ->
                        val extrasKey = catalog.extra.joinToString(separator = "|") { extra ->
                            "${extra.name}:${extra.isRequired}:${extra.options.firstOrNull().orEmpty()}"
                        }
                        "${catalog.type}:${catalog.id}:$extrasKey"
                    })
                }
            }
            .sorted()
            // A server added, removed or given other libraries changes Home's rows too.
            .let { keys -> if (hasServerLibraries) keys + "servers:${serversUiState.revision}" else keys }
    }

    LaunchedEffect(catalogRefreshKey) {
        if (catalogRefreshKey.isEmpty()) return@LaunchedEffect
        // While enabled addons are still fetching their manifests in parallel at startup,
        // coalesce staggered arrivals over a short window so HomeCatalogSettingsRepository
        // syncs once instead of cancelling and restarting HomeRepository.refresh() per addon.
        if (addonsUiState.addons.any { it.enabled && it.isRefreshing }) {
            delay(150L)
        }
        HomeCatalogSettingsRepository.syncCatalogs(enabledAddons)
    }

    LaunchedEffect(collections) {
        HomeCatalogSettingsRepository.syncCollections(collections)
    }

    LaunchedEffect(
        completedSeriesCandidates,
        metaProviderKey,
        continueWatchingPreferences.showUnairedNextUp,
        continueWatchingPreferences.upNextFromFurthestEpisode,
        isRefreshingEnabledAddons,
        watchProgressSeedKey,
        watchedUiState.items,
        watchedUiState.isLoaded,
        cwArtworkRefreshVersion,
    ) {
        if (completedSeriesCandidates.isEmpty()) {
            nextUpItemsBySeries = emptyMap()
            processedNextUpContentIds = emptySet()
            return@LaunchedEffect
        }

        if (!isTraktProgressActive && !watchedUiState.isLoaded) {
            return@LaunchedEffect
        }

        if (isRefreshingEnabledAddons) {
            return@LaunchedEffect
        }

        withContext(Dispatchers.Default) {
            // Everything besides the seed that decides whether a seed yields a card.
            val noCardSettingsKey = nextUpNoCardSettingsKey(
                showUnairedNextUp = continueWatchingPreferences.showUnairedNextUp,
                preferFurthestEpisode = continueWatchingPreferences.upNextFromFurthestEpisode,
                metaProviderKey = metaProviderKey,
            )
            val plan = planNextUpResolution(
                completedSeriesCandidates = completedSeriesCandidates,
                cachedNextUpItems = cachedNextUpItems,
                isKnownNoCard = { candidate ->
                    NextUpNoCardCache.isKnownNoCard(
                        contentId = candidate.content.id,
                        seedSeason = candidate.seedKey.first,
                        seedEpisode = candidate.seedKey.second,
                        settingsKey = noCardSettingsKey,
                    )
                },
            )
            val cachedMatchingSeed = plan.cachedBySeries
            val cachedStaleArtworkItems = plan.staleArtworkContentIds
            val candidatesToResolve = plan.candidatesToResolve
            val resolutionCandidates = candidatesToResolve.take(HomeNextUpInitialResolutionLimit)
            // Only a resync or a just-completed episode bypasses the meta LRU. Every other
            // re-resolve rides the cache, so the retries cost nothing beyond the first fetch of
            // each app run.
            //
            // The version is consumed at the end of the pass, not here: the events that request a
            // refresh also churn watch progress, so this effect is often cancelled and re-keyed
            // moments later. Marking it applied up front would burn the request on a pass that
            // never got to fetch anything.
            val forceArtworkMetaRefresh = shouldForceNextUpArtworkMetaRefresh(
                requestVersion = cwArtworkRefreshVersion,
                appliedVersion = appliedArtworkRefreshVersion,
            )
            com.nuvio.app.features.watchprogress.NextUpDiagnostics.logReleasePrecisionRetry(
                contentIds = plan.staleReleasePrecisionContentIds,
            )
            com.nuvio.app.features.watchprogress.NextUpDiagnostics.logArtworkRetry(
                contentIds = cachedStaleArtworkItems,
                forcedMetaRefresh = forceArtworkMetaRefresh,
                withinBudget = resolutionCandidates.count { it.content.id in cachedStaleArtworkItems },
            )
            val seedLastWatchedMap = completedSeriesCandidates.associate { it.content.id to it.latestActivityEpochMs }
            if (candidatesToResolve.isEmpty()) {
                appliedArtworkRefreshVersion = cwArtworkRefreshVersion
                withContext(Dispatchers.Main) {
                    nextUpItemsBySeries = cachedMatchingSeed
                    processedNextUpContentIds = completedSeriesCandidates.mapTo(mutableSetOf()) { candidate ->
                        candidate.content.id
                    }
                }
                saveContinueWatchingSnapshots(
                    nextUpItemsBySeries = cachedMatchingSeed,
                    visibleContinueWatchingEntries = visibleContinueWatchingEntries,
                    todayIsoDate = CurrentDateProvider.todayIsoDate(),
                    seedLastWatchedMap = seedLastWatchedMap,
                )
                return@withContext
            }

            if (metaProviderKey.isEmpty()) {
                return@withContext
            }

            val todayIsoDate = CurrentDateProvider.todayIsoDate()
            val semaphore = Semaphore(NEXT_UP_RESOLUTION_CONCURRENCY)
            val freshResults = mutableMapOf<String, Pair<Long, ContinueWatchingItem>>()
            val processedFreshContentIds = mutableSetOf<String>()
            // Cached cards a fresh resolve proved have no card any more; dropped from the merge.
            val definitiveNoCardContentIds = mutableSetOf<String>()
            val candidateBatches = resolutionCandidates.chunked(NEXT_UP_RESOLUTION_BATCH_SIZE)

            for (batch in candidateBatches) {
                val batchResults = batch.map { completedEntry ->
                    async {
                        semaphore.withPermit {
                            resolveHomeNextUpCandidate(
                                completedEntry = completedEntry,
                                watchProgressEntries = watchProgressUiState.entries,
                                watchedItems = watchedUiState.items,
                                todayIsoDate = todayIsoDate,
                                preferFurthestEpisode = continueWatchingPreferences.upNextFromFurthestEpisode,
                                showUnairedNextUp = continueWatchingPreferences.showUnairedNextUp,
                                dismissedNextUpKeys = continueWatchingPreferences.dismissedNextUpKeys,
                                isTraktProgressActive = isTraktProgressActive,
                                forceMetaRefresh = forceArtworkMetaRefresh &&
                                    completedEntry.content.id in cachedStaleArtworkItems,
                                noCardSettingsKey = noCardSettingsKey,
                            )
                        }
                    }
                }.awaitAll()
                batch.forEach { candidate -> processedFreshContentIds += candidate.content.id }
                NextUpAirDateRecheck.markRechecked(
                    batch.map { it.content.id }.filter { it in plan.staleAirDateContentIds },
                )

                val resolvedBeforeBatch = freshResults.size
                val evictedBeforeBatch = definitiveNoCardContentIds.size
                batch.zip(batchResults).forEach { (candidate, outcome) ->
                    val card = outcome.card
                    if (card != null) {
                        freshResults[card.first] = card.second
                    } else if (outcome.definitiveNoCard) {
                        definitiveNoCardContentIds += candidate.content.id
                    }
                }
                val evictedCachedCard = definitiveNoCardContentIds.size > evictedBeforeBatch &&
                    definitiveNoCardContentIds.any { it in cachedMatchingSeed }
                val batchResolvedCount = freshResults.size - resolvedBeforeBatch
                if (batchResolvedCount > 0 || evictedCachedCard) {
                    val progressiveResults = mergeNextUpPassResults(
                        cachedBySeries = cachedMatchingSeed,
                        definitiveNoCardContentIds = definitiveNoCardContentIds,
                        freshResults = mergeNextUpResultsWithCachedArtwork(
                            results = freshResults,
                            cachedArtwork = cachedNextUpArtwork,
                            reason = "progressive-resolve",
                        ),
                    )
                    withContext(Dispatchers.Main) {
                        nextUpItemsBySeries = progressiveResults
                        processedNextUpContentIds = (
                            cachedMatchingSeed.keys +
                                plan.knownNoCardContentIds +
                                processedFreshContentIds
                            ).toSet()
                    }
                }

                if (cachedMatchingSeed.size + freshResults.size >= HomeContinueWatchingMaxRecentProgressItems) {
                    break
                }
            }

            appliedArtworkRefreshVersion = cwArtworkRefreshVersion
            // The merged map is what gets saved below. A fresh result that came back without
            // artwork must not be allowed to overwrite the snapshot that still has it.
            val results = mergeNextUpPassResults(
                cachedBySeries = cachedMatchingSeed,
                definitiveNoCardContentIds = definitiveNoCardContentIds,
                freshResults = mergeNextUpResultsWithCachedArtwork(
                    results = freshResults,
                    cachedArtwork = cachedNextUpArtwork,
                    reason = if (forceArtworkMetaRefresh) "forced-artwork-refresh" else "resolve",
                ),
            )
            withContext(Dispatchers.Main) {
                nextUpItemsBySeries = results
                processedNextUpContentIds = (
                    cachedMatchingSeed.keys +
                        plan.knownNoCardContentIds +
                        processedFreshContentIds
                    ).toSet()
            }

            saveContinueWatchingSnapshots(
                nextUpItemsBySeries = results,
                visibleContinueWatchingEntries = visibleContinueWatchingEntries,
                todayIsoDate = todayIsoDate,
                seedLastWatchedMap = seedLastWatchedMap,
            )
        }
    }

    var firstCatalogReported by remember { mutableStateOf(false) }
    // Home is ready to show once it has any row to show. Continue Watching, Next Up and Upcoming
    // come from the local watch history (and its enrichment cache) well before the first catalog
    // request returns, so a launch with history no longer waits on the network to lift the overlay.
    // Waits for the Next Up seeds too (computed off the UI thread), so the overlay does not lift on
    // in-progress cards alone and have Next Up arrive into the row a moment later.
    val hasLocalContinueWatchingRow =
        continueWatchingPreferences.isVisible && nextUpSeedsReady && continueWatchingItems.isNotEmpty()
    LaunchedEffect(effectiveSections.firstOrNull()?.key, hasLocalContinueWatchingRow, onFirstCatalogRendered) {
        if (firstCatalogReported || (effectiveSections.isEmpty() && !hasLocalContinueWatchingRow)) return@LaunchedEffect
        firstCatalogReported = true
        onFirstCatalogRendered?.invoke()
    }

    val visibleCollections = remember(collections) {
        collections.filter { it.folders.isNotEmpty() }
    }
    val collectionsMap = remember(visibleCollections) {
        visibleCollections.associateBy { "collection_${it.id}" }
    }
    val sectionsMap = remember(effectiveSections) {
        effectiveSections.associateBy(HomeCatalogSection::key)
    }
    val enabledHomeItems = remember(homeSettingsUiState.items, effectiveSections) {
        buildEnabledHomeItems(
            settingsItems = homeSettingsUiState.items,
            effectiveSections = effectiveSections,
        )
    }
    // fork:shelf-home - with the Shelf home switch on, the Kodi-style home replaces the classic one in
    // Normal mode (Search, Library, Discover and catalog pages stay classic). It gets the same rows,
    // order, collections and Continue Watching as the classic home; everything above (loading,
    // settings) runs as before. Off: untouched.
    if (contentMode is HomeContentMode.Normal) {
        val cwVisible = continueWatchingPreferences.isVisible
        remember { com.nuvio.app.features.home.shelves.ShelfMixRepository.ensureLoaded() }
        val shelfMixes by com.nuvio.app.features.home.shelves.ShelfMixRepository.mixes.collectAsStateWithLifecycle()
        val shelfHomeSectionKeys = remember(enabledHomeItems) { enabledHomeItems.filterNot { it.isCollection }.map { it.key } }
        // fork:shelf-home v3 - flips only when the evening starts or ends, so the model rebuilds only then.
        val shelfEveningOn = com.nuvio.app.features.home.shelves.rememberShelfEveningOn(sectionsMap, shelfHomeSectionKeys)
        val shelfModel = remember(enabledHomeItems, sectionsMap, collectionsMap, cwVisible, continueWatchingRowItems.isNotEmpty(), nextUpRowItems.isNotEmpty(), upcomingRowItems.isNotEmpty(), shelfMixes, shelfEveningOn) {
            com.nuvio.app.features.home.shelves.ShelfHomeRules.build(
                enabledItems = enabledHomeItems,
                sections = sectionsMap,
                collections = collectionsMap,
                progress = com.nuvio.app.features.home.shelves.ShelfProgressRows(
                    continueWatching = cwVisible && continueWatchingRowItems.isNotEmpty(),
                    upNext = cwVisible && nextUpRowItems.isNotEmpty(),
                    upcoming = cwVisible && upcomingRowItems.isNotEmpty(),
                ),
                mixes = shelfMixes,
                evening = shelfEveningOn,
            )
        }
        // fork:morning-after - the magazine lies in Home's place while it is open; Home remembers its own word.
        val morningAfter by com.nuvio.app.features.iptv.IptvRepository.settings.collectAsStateWithLifecycle()
        val morningDesk = com.nuvio.app.features.iptv.matchday.morning.Morning.desk
        if (morningAfter.morningAfter && morningDesk.from == com.nuvio.app.features.iptv.matchday.morning.MorningFrom.Home) {
            com.nuvio.app.features.iptv.matchday.morning.MorningHost(com.nuvio.app.features.iptv.matchday.morning.MorningFrom.Home, onLeave = { morningDesk.close() }, modifier = modifier)
            return
        }
        // fork:the-show - the show lies over Home, which stays alive under it: its last doors open into it.
        com.nuvio.app.features.show.ShowOverHome(modifier) {
            // fork:fanart-look - the new look's home in place of the shelf home (Nick, Dec 22): same rows, same actions.
            com.nuvio.app.features.home.fanart.FanartHome(
                model = shelfModel,
                sections = sectionsMap,
                collections = collectionsMap,
                continueWatching = if (cwVisible) continueWatchingRowItems else emptyList(),
                upNext = if (cwVisible) nextUpRowItems else emptyList(),
                upcoming = if (cwVisible) upcomingRowItems else emptyList(),
                modifier = Modifier.fillMaxSize(),
                onPosterClick = onPosterClick,
                onPosterLongClick = onPosterLongClick,
                onContinueWatchingClick = onContinueWatchingClick,
                onContinueWatchingLongPress = onContinueWatchingLongPress,
                onFolderClick = onFolderClick,
                onLoadMoreCatalog = onLoadMoreCatalog,
                actions = com.nuvio.app.features.home.shelves.rememberShelfInfoActions(
                    onPosterClick = onPosterClick,
                    onContinueWatchingClick = onContinueWatchingClick,
                    onContinueWatchingPlay = onContinueWatchingPlay,
                    onFolderClick = onFolderClick,
                    onContinueWatchingSourceShortcut = onContinueWatchingSourceShortcut,
                    onCastClick = onCastClick,
                ),
            )
        }
        return
    }

    // fork:fanart-look - Search and Discover in the new look (Nick, Dec 23): search/fanart.
    if (contentMode is HomeContentMode.Search) {
        com.nuvio.app.features.search.fanart.FanartSearchScreen(
            quiet = homeUiState.sections,
            ready = addonsUiState.addons.count { it.manifest != null },
            search = { SearchRepository.search(it, addonsUiState.addons.enabledAddons()) },
            onPosterClick = onPosterClick,
            onPosterLongClick = onPosterLongClick,
            modifier = modifier,
        )
        return
    }
    if (contentMode is HomeContentMode.Discover) {
        com.nuvio.app.features.search.fanart.FanartDiscover(
            sections = effectiveSections,
            browser = DISCOVER_BROWSER_ROW_KEY,
            onPosterClick = onPosterClick,
            onPosterLongClick = onPosterLongClick,
            onLoadMoreCatalog = onLoadMoreCatalog,
            infoActions = com.nuvio.app.features.home.shelves.rememberShelfInfoActions(
                onPosterClick = onPosterClick,
                onContinueWatchingClick = onContinueWatchingClick,
                onContinueWatchingPlay = onContinueWatchingPlay,
                onFolderClick = onFolderClick,
                onContinueWatchingSourceShortcut = onContinueWatchingSourceShortcut,
                onCastClick = onCastClick,
            ),
            modifier = modifier,
        )
        return
    }

    // fork:fanart-look - the Library: Films / Series, then its rows (FanartRowsPage.kt).
    if (contentMode is HomeContentMode.Library) {
        com.nuvio.app.features.home.fanart.FanartLibrary(
            library = libraryUiState,
            onPosterClick = onPosterClick,
            onPosterLongClick = onPosterLongClick,
            infoActions = com.nuvio.app.features.home.shelves.rememberShelfInfoActions(
                onPosterClick = onPosterClick,
                onContinueWatchingClick = onContinueWatchingClick,
                onContinueWatchingPlay = onContinueWatchingPlay,
                onFolderClick = onFolderClick,
                onContinueWatchingSourceShortcut = onContinueWatchingSourceShortcut,
                onCastClick = onCastClick,
            ),
            modifier = modifier,
        )
        return
    }

}

/**
 * Row 1 of the Discover tab. Stable across catalog/genre changes on purpose: keying it by the
 * selection would tear the LazyRow down on every pick, losing scroll position and re-running the
 * poster fade from scratch.
 */
internal const val DISCOVER_BROWSER_ROW_KEY = "discover:browser"

/** The empty row the Library keeps when its filters match nothing, so the filter bar stays up. */
internal const val LIBRARY_FILTER_EMPTY_ROW_KEY = "library:filters-empty"

private const val HOME_STARTUP_METADATA_GRACE_MS = 900L
internal const val HomeContinueWatchingMaxRecentProgressItems = 300
internal const val HomeNextUpInitialResolutionLimit = 32

private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L
private const val OPTIMISTIC_NEXT_UP_SEED_WINDOW_MS = 3L * 60L * 1000L
private const val NEXT_UP_RESOLUTION_CONCURRENCY = 4
private const val NEXT_UP_RESOLUTION_BATCH_SIZE = NEXT_UP_RESOLUTION_CONCURRENCY

// homeHeroPreview() now lives in HomeRepository.kt, shared with the hero-source pool.

internal fun filterEntriesForTraktContinueWatchingWindow(
    entries: List<WatchProgressEntry>,
    isTraktProgressActive: Boolean,
    daysCap: Int,
    nowEpochMs: Long,
): List<WatchProgressEntry> {
    if (!isTraktProgressActive) return entries
    val normalizedDaysCap = normalizeTraktContinueWatchingDaysCap(daysCap)
    if (normalizedDaysCap == TRAKT_CONTINUE_WATCHING_DAYS_CAP_ALL) return entries

    val cutoffMs = nowEpochMs - (normalizedDaysCap.toLong() * MILLIS_PER_DAY)
    return entries.filter { entry -> entry.lastUpdatedEpochMs >= cutoffMs }
}

/**
 * @param upcomingAirEpochMs where a seed's next episode date comes from when the seed itself does
 *   not carry one — for Trakt, the calendar (see [nextAiringAfterSeed]).
 */
internal fun filterHomeNextUpCandidatesForTraktContinueWatchingWindow(
    candidates: List<CompletedSeriesCandidate>,
    isTraktProgressActive: Boolean,
    daysCap: Int,
    nowEpochMs: Long,
    upcomingAirEpochMs: (CompletedSeriesCandidate) -> Long? = { null },
): List<CompletedSeriesCandidate> {
    if (!isTraktProgressActive) return candidates
    val normalizedDaysCap = normalizeTraktContinueWatchingDaysCap(daysCap)
    if (normalizedDaysCap == TRAKT_CONTINUE_WATCHING_DAYS_CAP_ALL) return candidates

    val cutoffMs = nowEpochMs - (normalizedDaysCap.toLong() * MILLIS_PER_DAY)
    return filterHomeNextUpCandidatesForContinueWatchingWindow(
        candidates = candidates,
        cutoffMs = cutoffMs,
        nowEpochMs = nowEpochMs,
        upcomingAirEpochMs = upcomingAirEpochMs,
    )
}

/**
 * The seed-level Continue Watching window, shared by both providers: a seed stays when it was
 * watched inside the window or when its next episode airs inside it — its own date first, then
 * whatever [upcomingAirEpochMs] can find.
 */
internal fun filterHomeNextUpCandidatesForContinueWatchingWindow(
    candidates: List<CompletedSeriesCandidate>,
    cutoffMs: Long,
    nowEpochMs: Long,
    upcomingAirEpochMs: (CompletedSeriesCandidate) -> Long? = { null },
): List<CompletedSeriesCandidate> {
    if (cutoffMs <= 0L) return candidates
    return candidates.filter { candidate ->
        isWithinContinueWatchingWindow(
            lastUpdatedEpochMs = candidate.latestActivityEpochMs,
            nextEpisodeAirEpochMs = candidate.nextEpisodeAirEpochMs ?: upcomingAirEpochMs(candidate),
            cutoffMs = cutoffMs,
            nowEpochMs = nowEpochMs,
        )
    }
}

/**
 * Whether a tracking service — not Nuvio Sync — is really supplying Continue Watching.
 *
 * A selected provider that is not connected is not the active source: `WatchProgressRepository`
 * resolves it back to Nuvio Sync. Reading the stored selection alone left this screen believing a
 * remote source was active, so the local rows it was actually showing lost their Up Next seeds.
 */
internal fun isContinueWatchingRemoteSourceActive(
    source: ContinueWatchingSource,
    connectedProviderIds: Set<TrackingProviderId>,
): Boolean = source.providerId?.let { providerId -> providerId in connectedProviderIds } == true

internal fun buildHomeNextUpSeedCandidates(
    progressEntries: List<WatchProgressEntry>,
    watchedItems: List<WatchedItem>,
    isTraktProgressActive: Boolean,
    preferFurthestEpisode: Boolean,
    nowEpochMs: Long,
    rewatchSeedFor: (contentId: String) -> WatchingCompletedEpisode? = { null },
): List<CompletedSeriesCandidate> {
    PerfTelemetry.count("HomeScreen.buildHomeNextUpSeedCandidates")
    val progressSeeds = progressEntries
        .asSequence()
        .filter { entry -> entry.parentMetaType.isSeriesTypeForContinueWatching() }
        .filter { entry -> entry.seasonNumber != null && entry.episodeNumber != null && entry.seasonNumber != 0 }
        .filter { entry -> !isMalformedNextUpSeedContentId(entry.parentMetaId) }
        .filter { entry ->
            if (isTraktProgressActive) {
                shouldUseAsTraktNextUpSeed(entry = entry, nowEpochMs = nowEpochMs)
            } else {
                entry.shouldUseAsCompletedSeedForContinueWatching()
            }
        }
        .toList()
    val watchedSeeds = watchedItems.filter { item ->
        item.type.isSeriesTypeForContinueWatching() &&
            item.season != null &&
            item.episode != null &&
            item.season != 0 &&
            !isMalformedNextUpSeedContentId(item.id)
    }

    // A provider reports one next-episode date per show, on the seed row itself; the domain
    // aggregation below does not carry it, so it is re-attached by series here.
    val nextAirBySeries = progressSeeds
        .filter { entry -> entry.nextEpisodeAirEpochMs != null }
        .groupBy { entry -> entry.parentMetaId }
        .mapValues { (_, entries) -> entries.maxOf { entry -> entry.nextEpisodeAirEpochMs ?: 0L } }

    // With the furthest episode preferred, the most recent one is kept beside it for a rewatch of a
    // finished show (see CompletedSeriesCandidate.rewatchFallback).
    val latestByTime = if (preferFurthestEpisode) {
        WatchingState.latestCompletedBySeries(
            progressEntries = progressSeeds,
            watchedItems = watchedSeeds,
            preferFurthestEpisode = false,
        )
    } else {
        emptyMap()
    }
    return WatchingState.latestCompletedBySeries(
        progressEntries = progressSeeds,
        watchedItems = watchedSeeds,
        preferFurthestEpisode = preferFurthestEpisode,
    ).mapNotNull { (content, completed) ->
        if (!content.type.isSeriesTypeForContinueWatching()) return@mapNotNull null
        if (completed.seasonNumber == 0) return@mapNotNull null
        if (isMalformedNextUpSeedContentId(content.id)) return@mapNotNull null
        // An active rewatch continues from its own furthest episode, whatever the history says:
        // the original watch's furthest episode is the finale, which has nothing after it.
        rewatchSeedFor(content.id)?.let { rewatch ->
            return@mapNotNull CompletedSeriesCandidate(
                content = content,
                seasonNumber = rewatch.seasonNumber,
                episodeNumber = rewatch.episodeNumber,
                markedAtEpochMs = rewatch.markedAtEpochMs,
            )
        }
        CompletedSeriesCandidate(
            content = content,
            seasonNumber = completed.seasonNumber,
            episodeNumber = completed.episodeNumber,
            markedAtEpochMs = completed.markedAtEpochMs,
            nextEpisodeAirEpochMs = nextAirBySeries[content.id],
            rewatchFallback = latestByTime[content]?.takeIf { latest ->
                latest.markedAtEpochMs > completed.markedAtEpochMs &&
                    latest.seasonNumber > 0 &&
                    (latest.seasonNumber to latest.episodeNumber) != (completed.seasonNumber to completed.episodeNumber)
            },
        )
    }.sortedWith(
        compareByDescending<CompletedSeriesCandidate> { candidate -> candidate.latestActivityEpochMs }
            .thenByDescending { candidate -> candidate.seasonNumber }
            .thenByDescending { candidate -> candidate.episodeNumber },
    )
}

internal fun filterNextUpItemsByCurrentSeeds(
    nextUpItemsBySeries: Map<String, Pair<Long, ContinueWatchingItem>>,
    activeSeedContentIds: Set<String>,
    currentSeedByContentId: Map<String, Pair<Int, Int>>,
    shouldDropItemsWithoutActiveSeed: Boolean,
): Map<String, Pair<Long, ContinueWatchingItem>> =
    nextUpItemsBySeries.filter { (contentId, pair) ->
        if (shouldDropItemsWithoutActiveSeed && contentId !in activeSeedContentIds) {
            return@filter false
        }
        val item = pair.second
        val currentSeed = currentSeedByContentId[contentId] ?: return@filter true
        item.nextUpSeedSeasonNumber == currentSeed.first &&
            item.nextUpSeedEpisodeNumber == currentSeed.second
    }

internal fun nextUpNoCardSettingsKey(
    showUnairedNextUp: Boolean,
    preferFurthestEpisode: Boolean,
    metaProviderKey: List<String>,
): String =
    // Hashed: the provider key is addon transport URLs, which carry user configs.
    "$showUnairedNextUp|$preferFurthestEpisode|${metaProviderKey.joinToString(",").hashCode().toUInt().toString(16)}"

private suspend fun resolveHomeNextUpCandidate(
    completedEntry: CompletedSeriesCandidate,
    watchProgressEntries: List<WatchProgressEntry>,
    watchedItems: List<WatchedItem>,
    todayIsoDate: String,
    preferFurthestEpisode: Boolean,
    showUnairedNextUp: Boolean,
    dismissedNextUpKeys: Set<String>,
    isTraktProgressActive: Boolean,
    forceMetaRefresh: Boolean = false,
    noCardSettingsKey: String? = null,
): NextUpResolveOutcome {
    // Only outcomes that hold until the seed or settings change are remembered; a failed fetch is
    // retried next launch as before.
    fun rememberNoCard() {
        if (noCardSettingsKey == null) return
        NextUpNoCardCache.record(
            contentId = completedEntry.content.id,
            seedSeason = completedEntry.seedKey.first,
            seedEpisode = completedEntry.seedKey.second,
            settingsKey = noCardSettingsKey,
        )
    }
    val contentId = completedEntry.content.id
    val resolvedProgressEntries = if (isTraktProgressActive) {
        remapTraktProgressEntries(watchProgressEntries, contentId)
    } else {
        watchProgressEntries
    }
    val resolvedWatchedItems = if (isTraktProgressActive) {
        remapTraktWatchedItems(watchedItems, contentId)
    } else {
        watchedItems
    }

    // The card shows one episode: TMDB decorates the seed's season and the one after it, where the next episode
    // almost always is, not every season of the series. A forced refresh (a resync for a missing thumbnail) bypasses
    // the cache but needs no more seasons than that either.
    val seedSeasons = buildSet {
        add(completedEntry.seasonNumber)
        add(completedEntry.seasonNumber + 1)
        completedEntry.rewatchFallback?.let { fallback ->
            add(fallback.seasonNumber)
            add(fallback.seasonNumber + 1)
        }
    }.filterTo(mutableSetOf()) { it > 0 }
        .takeIf { completedEntry.seasonNumber > 0 }
    var meta = try {
        MetaDetailsRepository.fetch(
            type = completedEntry.content.type,
            id = contentId,
            // Set only for a manual resync retrying a card whose episode still had no thumbnail;
            // the LRU would otherwise hand back the same artwork-less video list all session.
            forceRefresh = forceMetaRefresh,
            background = true,
            episodeSeasons = seedSeasons,
        )
    } catch (error: Throwable) {
        if (error is CancellationException) throw error
        null
    }
    if (meta == null) {
        logNextUpResolutionRejected(completedEntry, "meta-fetch-failed")
        return NextUpResolveOutcome(card = null)
    }

    val simklRewatchSeed = SimklRewatchRepository.rewatchSeedFor(contentId)
    val action = meta.seriesPrimaryAction(
        content = completedEntry.content,
        entries = resolvedProgressEntries,
        watchedItems = resolvedWatchedItems,
        todayIsoDate = todayIsoDate,
        preferFurthestEpisode = preferFurthestEpisode,
        showUnairedNextUp = showUnairedNextUp,
        rewatchSeed = simklRewatchSeed,
    ) ?: completedEntry.rewatchFallback?.takeIf { simklRewatchSeed == null }?.let { fallback ->
        // The furthest episode is the last one there is: the show is being watched again, so Up
        // Next follows the episode just finished (Details' seriesRestartAction does the same).
        meta.seriesPrimaryAction(
            content = completedEntry.content,
            entries = resolvedProgressEntries,
            watchedItems = resolvedWatchedItems,
            todayIsoDate = todayIsoDate,
            preferFurthestEpisode = preferFurthestEpisode,
            showUnairedNextUp = showUnairedNextUp,
            rewatchSeed = fallback,
        )
    }
    if (action == null) {
        // Covers the showUnairedNextUp preference: with it off, an unaired next episode yields no
        // action at all, so the whole card disappears rather than losing only its badge.
        logNextUpResolutionRejected(completedEntry, "no-primary-action (series finished, or unaired and showUnairedNextUp=off)")
        rememberNoCard()
        return NextUpResolveOutcome(card = null, definitiveNoCard = true)
    }
    if (action.resumePositionMs != null &&
        resumeActionRendersAsInProgress(
            contentId = contentId,
            actionVideoId = action.videoId,
            actionSeasonNumber = action.seasonNumber,
            actionEpisodeNumber = action.episodeNumber,
            entries = resolvedProgressEntries,
        )
    ) {
        logNextUpResolutionRejected(completedEntry, "resumable-episode (renders as in-progress, not Up Next)")
        return NextUpResolveOutcome(card = null)
    }

    // The next episode sits outside the seasons decorated above (a gap earlier in the show, a rewatch): decorate its
    // season too, so the card still gets TMDB's title and still. One season, and only for these cards.
    val actionSeason = action.seasonNumber
    if (seedSeasons != null && actionSeason != null && actionSeason > 0 && actionSeason !in seedSeasons) {
        val withActionSeason = try {
            MetaDetailsRepository.fetch(
                type = completedEntry.content.type,
                id = contentId,
                background = true,
                episodeSeasons = setOf(actionSeason),
            )
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            null
        }
        if (withActionSeason != null) meta = withActionSeason
    }
    val nextEpisode = meta.videoForSeriesAction(action)
    if (nextEpisode == null) {
        logNextUpResolutionRejected(completedEntry, "next-episode-missing-from-meta")
        rememberNoCard()
        return NextUpResolveOutcome(card = null, definitiveNoCard = true)
    }
    val item = completedEntry.toContinueWatchingSeed(meta)
        .toUpNextContinueWatchingItem(nextEpisode)
        .copy(
            nextUpSeedSeasonNumber = completedEntry.seedKey.first,
            nextUpSeedEpisodeNumber = completedEntry.seedKey.second,
        )
    if (nextUpDismissKey(item.parentMetaId, item.nextUpSeedSeasonNumber, item.nextUpSeedEpisodeNumber) in dismissedNextUpKeys) {
        logNextUpResolutionRejected(completedEntry, "dismissed-by-user")
        return NextUpResolveOutcome(card = null, definitiveNoCard = true)
    }

    com.nuvio.app.features.watchprogress.NextUpDiagnostics.logResolvedCard(
        contentId = contentId,
        title = item.title,
        seedSeasonNumber = completedEntry.seasonNumber,
        seedEpisodeNumber = completedEntry.episodeNumber,
        seedMarkedAtEpochMs = completedEntry.markedAtEpochMs,
        nextSeasonNumber = item.seasonNumber,
        nextEpisodeNumber = item.episodeNumber,
        releasedIso = item.released,
        todayIsoDate = todayIsoDate,
        alertState = com.nuvio.app.features.watchprogress.calculateReleaseAlertState(
            seedLastUpdatedEpochMs = completedEntry.markedAtEpochMs,
            seedSeasonNumber = completedEntry.seasonNumber,
            nextSeasonNumber = item.seasonNumber,
            releasedIso = item.released,
        ),
        origin = "live-resolve",
    )

    val sortTimestamp = if (item.isReleaseAlert) {
        com.nuvio.app.features.watchprogress.parseReleaseDateToEpochMs(item.released) ?: completedEntry.markedAtEpochMs
    } else {
        completedEntry.latestActivityEpochMs
    }
    return NextUpResolveOutcome(card = contentId to (sortTimestamp to item))
}

/**
 * Whether the resumable episode this action points at will really appear as an in-progress card.
 *
 * Standing down for it otherwise drops the series out of Continue Watching altogether, because the
 * two sides apply different rules. `resumeProgressForSeries` accepts any record that is not
 * completed; [shouldTreatAsInProgressForContinueWatching] additionally demands that playback has
 * actually *started* — a position past zero, or a percentage above it.
 *
 * A remote source reports a percentage and never a position, so an episode the user has only just
 * been offered arrives at 0% and position 0. That is resumable to the first rule and not started to
 * the second, so the Up Next card stood down for an in-progress card that was never rendered and
 * the title vanished from Continue Watching entirely — while still being marked watched, and while
 * every seed and history row for it was present and correct. Found on a SIMKL anime whose next
 * episode had been queued on another device.
 *
 * Matching by video id first: [WatchingProgressRecord.toResumeAction] carries the record's own id
 * through unchanged. Season and episode are the fallback for sources that spell the id differently.
 */
internal fun resumeActionRendersAsInProgress(
    contentId: String,
    actionVideoId: String?,
    actionSeasonNumber: Int?,
    actionEpisodeNumber: Int?,
    entries: List<WatchProgressEntry>,
): Boolean = entries.any { entry ->
    if (entry.parentMetaId != contentId) return@any false
    val matchesAction = entry.videoId == actionVideoId ||
        (
            actionSeasonNumber != null && actionEpisodeNumber != null &&
                entry.seasonNumber == actionSeasonNumber && entry.episodeNumber == actionEpisodeNumber
            )
    matchesAction && entry.shouldTreatAsInProgressForContinueWatching()
}

private fun logNextUpResolutionRejected(
    completedEntry: CompletedSeriesCandidate,
    stage: String,
) {
    com.nuvio.app.features.watchprogress.NextUpDiagnostics.logResolutionRejected(
        contentId = completedEntry.content.id,
        seedSeasonNumber = completedEntry.seasonNumber,
        seedEpisodeNumber = completedEntry.episodeNumber,
        stage = stage,
    )
}

private fun MetaDetails.videoForSeriesAction(action: SeriesPrimaryAction): MetaVideo? {
    if (action.seasonNumber != null && action.episodeNumber != null) {
        videos.firstOrNull { video ->
            video.season == action.seasonNumber &&
                video.episode == action.episodeNumber
        }?.let { return it }
    }
    return videos.firstOrNull { video ->
        com.nuvio.app.features.watchprogress.buildPlaybackVideoId(
            parentMetaId = id,
            seasonNumber = video.season,
            episodeNumber = video.episode,
            fallbackVideoId = video.id,
        ) == action.videoId || video.id == action.videoId
    }
}

private fun shouldUseAsTraktNextUpSeed(
    entry: WatchProgressEntry,
    nowEpochMs: Long,
): Boolean {
    if (!entry.shouldUseAsCompletedSeedForContinueWatching()) return false
    if (entry.source != WatchProgressSourceTraktPlayback) return true

    val ageMs = nowEpochMs - entry.lastUpdatedEpochMs
    return ageMs in 0..OPTIMISTIC_NEXT_UP_SEED_WINDOW_MS
}

/**
 * A partly watched episode hides the series' Up Next card only when it was touched after the
 * latest completion **and** sits at or after that seed's season/episode. An older episode left
 * half-watched (S17E3 while the seed is S29E2) keeps its Continue Watching card without blocking
 * the next new episode. Entries with no episode coordinates keep the time-only rule.
 */
internal fun shouldTreatAsActiveInProgressForNextUpSuppression(
    progress: WatchProgressEntry,
    latestCompletedSeed: CompletedSeriesCandidate?,
): Boolean {
    if (!progress.shouldTreatAsInProgressForContinueWatching()) return false
    if (latestCompletedSeed == null) return true
    if (progress.lastUpdatedEpochMs < latestCompletedSeed.markedAtEpochMs) return false
    val season = progress.seasonNumber ?: return true
    val episode = progress.episodeNumber ?: return true
    return compareValuesBy(
        season to episode,
        latestCompletedSeed.seasonNumber to latestCompletedSeed.episodeNumber,
        { it.first },
        { it.second },
    ) >= 0
}

internal data class HomeContinueWatchingRows(
    val continueWatching: List<ContinueWatchingItem>,
    val nextUp: List<ContinueWatchingItem>,
    val upcoming: List<ContinueWatchingItem>,
)

/**
 * Splits the combined Continue Watching list into up to three rows. The two options are
 * independent: [separateUpcomingRow] pulls Next Up episodes that have not aired yet into an
 * Upcoming row (soonest first, as upstream's "Separate Upcoming Row"); [separateNextUpRow] then
 * splits whatever is left, so with both on, Next Up holds only episodes that are watchable now.
 */
internal fun splitContinueWatchingRows(
    items: List<ContinueWatchingItem>,
    separateNextUpRow: Boolean,
    separateUpcomingRow: Boolean = false,
    nowEpochMs: Long = WatchProgressClock.nowEpochMs(),
): HomeContinueWatchingRows {
    val (upcoming, watchable) = if (separateUpcomingRow) {
        items.partition { item -> item.isUpcoming(nowEpochMs) }
    } else {
        emptyList<ContinueWatchingItem>() to items
    }
    val sortedUpcoming = upcoming.sortedBy { item ->
        com.nuvio.app.features.watchprogress.parseReleaseDateToEpochMs(item.released)
    }
    if (!separateNextUpRow) return HomeContinueWatchingRows(watchable, emptyList(), sortedUpcoming)
    return HomeContinueWatchingRows(
        continueWatching = watchable.filterNot(ContinueWatchingItem::isNextUp),
        nextUp = watchable.filter(ContinueWatchingItem::isNextUp),
        upcoming = sortedUpcoming,
    )
}

internal fun buildHomeContinueWatchingItems(
    visibleEntries: List<WatchProgressEntry>,
    cachedInProgressByVideoId: Map<String, ContinueWatchingItem> = emptyMap(),
    nextUpItemsBySeries: Map<String, Pair<Long, ContinueWatchingItem>>,
    nextUpSuppressedSeriesIds: Set<String>? = null,
    sortMode: ContinueWatchingSortMode = ContinueWatchingSortMode.DEFAULT,
    todayIsoDate: String = "",
    cloudLibraryUiState: CloudLibraryUiState? = null,
): List<ContinueWatchingItem> {
    PerfTelemetry.count("HomeScreen.buildHomeContinueWatchingItems")
    val suppressedSeriesIds = nextUpSuppressedSeriesIds
        ?: visibleEntries
            .asSequence()
            .filter { entry -> entry.parentMetaType.isSeriesTypeForContinueWatching() }
            .map { entry -> entry.parentMetaId }
            .filter(String::isNotBlank)
            .toSet()

    val candidates = buildList {
        addAll(
            visibleEntries.map { entry ->
                val liveItem = entry.toContinueWatchingItem()
                HomeContinueWatchingCandidate(
                    lastUpdatedEpochMs = entry.lastUpdatedEpochMs,
                    item = liveItem
                        .withFallbackMetadata(cachedInProgressByVideoId[entry.videoId])
                        .withCloudLibraryMetadata(cloudLibraryUiState),
                    isProgressEntry = true,
                )
            },
        )
        addAll(
            nextUpItemsBySeries.values.mapNotNull { (lastUpdatedEpochMs, item) ->
                if (item.parentMetaId in suppressedSeriesIds) return@mapNotNull null
                HomeContinueWatchingCandidate(
                    lastUpdatedEpochMs = lastUpdatedEpochMs,
                    item = item,
                    isProgressEntry = false,
                )
            },
        )
    }

    // Deduplicate by series/content id first (order-stable)
    val seen = mutableSetOf<String>()
    val deduplicated = candidates
        .sortedWith(
            compareByDescending<HomeContinueWatchingCandidate> { it.lastUpdatedEpochMs }
                .thenByDescending { it.isProgressEntry },
        )
        .filter { candidate -> candidate.item.shouldDisplayInContinueWatching() }
        .filter { candidate ->
            val key = candidate.item.parentMetaId.ifBlank { candidate.item.videoId }
            seen.add(key)
        }

    return when (sortMode) {
        ContinueWatchingSortMode.DEFAULT -> deduplicated.map(HomeContinueWatchingCandidate::item)
        ContinueWatchingSortMode.STREAMING_STYLE -> applyStreamingStyleSort(deduplicated, todayIsoDate)
        ContinueWatchingSortMode.ROTATION -> applyRotationSort(deduplicated, todayIsoDate)
    }
}

private fun applyStreamingStyleSort(
    candidates: List<HomeContinueWatchingCandidate>,
    todayIsoDate: String,
): List<ContinueWatchingItem> {
    val (released, unreleased) = partitionAired(candidates, todayIsoDate)

    // Released: most recently watched first (already sorted by dedup pass)
    return released.map(HomeContinueWatchingCandidate::item) + sortUnaired(unreleased)
}

/**
 * Partly watched cards and New Episode / New Season cards keep the "Last watched" order at the
 * front, newest first. The rest of Up Next follows least recently watched first, so a show finished
 * just now goes to the back and one untouched for weeks comes forward. Unaired episodes go last, as
 * in [applyStreamingStyleSort].
 */
private fun applyRotationSort(
    candidates: List<HomeContinueWatchingCandidate>,
    todayIsoDate: String,
): List<ContinueWatchingItem> {
    val (released, unreleased) = partitionAired(candidates, todayIsoDate)
    val (front, rotating) = released.partition { candidate ->
        !candidate.item.isNextUp || candidate.item.isReleaseAlert
    }
    return front.map(HomeContinueWatchingCandidate::item) +
        rotating.sortedBy(HomeContinueWatchingCandidate::lastUpdatedEpochMs).map(HomeContinueWatchingCandidate::item) +
        sortUnaired(unreleased)
}

private fun partitionAired(
    candidates: List<HomeContinueWatchingCandidate>,
    todayIsoDate: String,
): Pair<List<HomeContinueWatchingCandidate>, List<HomeContinueWatchingCandidate>> =
    candidates.partition { candidate ->
        val item = candidate.item
        if (!item.isNextUp) {
            true // in-progress items are always "released"
        } else {
            val itemReleased = item.released
            if (itemReleased.isNullOrBlank() || todayIsoDate.isBlank()) {
                true // no date info → treat as released
            } else {
                isReleasedBy(todayIsoDate = todayIsoDate, releasedDate = itemReleased)
            }
        }
    }

// Unaired: soonest air date first; unknown dates go to the end
private fun sortUnaired(unreleased: List<HomeContinueWatchingCandidate>): List<ContinueWatchingItem> =
    unreleased
        .sortedWith { a, b ->
            val dateA = a.item.released?.takeIf { it.isNotBlank() }
            val dateB = b.item.released?.takeIf { it.isNotBlank() }
            when {
                dateA == null && dateB == null -> 0
                dateA == null -> 1
                dateB == null -> -1
                else -> dateA.compareTo(dateB)
            }
        }
        .map(HomeContinueWatchingCandidate::item)

internal data class CompletedSeriesCandidate(
    val content: WatchingContentRef,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val markedAtEpochMs: Long,
    /** When the provider says the next unwatched episode airs; only SIMKL seeds carry it today. */
    val nextEpisodeAirEpochMs: Long? = null,
    /**
     * With "Up Next from furthest episode" on: the most recently finished episode, when it is not the
     * furthest one and was finished after it (an earlier episode watched again). Used only when the
     * furthest episode has nothing after it — a fully watched show being rewatched — so the card
     * offers the episode after the one just watched, as Details and the official apps do.
     */
    val rewatchFallback: WatchingCompletedEpisode? = null,
) {
    /**
     * What identifies this seed's card in the caches and the current-seed check: the fallback when
     * there is one, so watching on through a rewatch moves the seed and re-resolves the card.
     */
    val seedKey: Pair<Int, Int>
        get() = rewatchFallback?.let { it.seasonNumber to it.episodeNumber } ?: (seasonNumber to episodeNumber)

    /** Newest activity on this seed, for the Continue Watching window. */
    val latestActivityEpochMs: Long
        get() = maxOf(markedAtEpochMs, rewatchFallback?.markedAtEpochMs ?: 0L)
}

/**
 * What the Up Next pass has to do this run, decided purely from the candidates and the persisted
 * cache.
 *
 * @param cachedBySeries every cached card whose seed still matches, including the stale-artwork
 *   ones. This is the base the results merge onto, so a retry that fails — or that succeeds and
 *   still finds no still — leaves the card on screen rather than deleting it.
 * @param staleArtworkContentIds cached cards that are missing their episode thumbnail. Only these
 *   may bypass the meta LRU, and only on a manual resync.
 */
internal data class NextUpResolutionPlan(
    val cachedBySeries: Map<String, Pair<Long, ContinueWatchingItem>>,
    val staleArtworkContentIds: Set<String>,
    val candidatesToResolve: List<CompletedSeriesCandidate>,
    val staleReleasePrecisionContentIds: Set<String> = emptySet(),
    /** Seeds already known to produce no card (NextUpNoCardCache); processed without a fetch. */
    val knownNoCardContentIds: Set<String> = emptySet(),
    /** Cached cards re-resolved because their air date may have moved; see [needsAirDateRecheck]. */
    val staleAirDateContentIds: Set<String> = emptySet(),
)

/** Launch/profile load starts at -1, so request version 0 still receives one real metadata read. */
internal fun shouldForceNextUpArtworkMetaRefresh(
    requestVersion: Int,
    appliedVersion: Int,
): Boolean = requestVersion > appliedVersion

/**
 * A non-empty thumbnail is not necessarily an episode still. Some metadata providers fill an
 * unavailable episode thumbnail with the show's backdrop (occasionally at a different TMDB image
 * size), and a well-formed URL can simply fail to load. Persisting either made the old planner
 * declare the card complete forever.
 *
 * The rule itself lives in `watchprogress` because the in-progress half of Continue Watching has
 * to apply the same one — see [needsEpisodeStillRefresh].
 */
internal fun ContinueWatchingItem.needsEpisodeThumbnailRefresh(
    hasArtworkLoadFailed: (String) -> Boolean = ContinueWatchingArtworkFailures::hasFailed,
): Boolean = needsEpisodeStillRefresh(
    episodeThumbnail = episodeThumbnail,
    poster = poster,
    background = background,
    contentId = parentMetaId,
    hasArtworkLoadFailed = hasArtworkLoadFailed,
)

/**
 * A seed match alone does not mean a cached card is finished: an episode that had no still when it
 * first resolved can gain one days later, and the card would otherwise stay blank for the whole
 * life of the seed. Cards missing a thumbnail are therefore queued for re-resolution — but behind
 * the never-resolved ones, which have nothing on screen at all and so get first claim on the
 * capped resolution budget.
 */
/**
 * A cached card whose air date is close enough that a day of imprecision would show on screen, and
 * whose stored `released` has no time of day.
 *
 * The date-only form comes from TMDB's `air_date`, which is the network's local date — Ted Lasso
 * S4E5 was stored as `2026-09-01` while the addon knew it as `2026-09-02T04:00:00.000Z`, so the
 * card claimed "New Episode" a full day before the episode existed. The snapshot is only rewritten
 * when a card is re-resolved, and a seed match otherwise means never, so the stale value would
 * outlive the episode. Re-resolving rides the meta LRU, so this costs one fetch per app run.
 */
internal fun ContinueWatchingItem.needsReleasePrecisionRefresh(todayIsoDate: String): Boolean {
    val release = com.nuvio.app.features.watchprogress.resolveReleaseInstant(released) ?: return false
    if (release.hasTimeOfDay) return false
    val daysUntil = com.nuvio.app.features.watchprogress.isoDaysBetween(
        from = todayIsoDate,
        to = release.localIsoDate,
    ) ?: return false
    // From the day after the nominal date (where a premature "New Episode" is showing) out to two
    // days before it. Outside that window nobody can tell the difference.
    return daysUntil in -1..2
}

internal fun planNextUpResolution(
    completedSeriesCandidates: List<CompletedSeriesCandidate>,
    cachedNextUpItems: Map<String, Pair<Long, ContinueWatchingItem>>,
    todayIsoDate: String = CurrentDateProvider.todayIsoDate(),
    hasArtworkLoadFailed: (String) -> Boolean = ContinueWatchingArtworkFailures::hasFailed,
    isKnownNoCard: (CompletedSeriesCandidate) -> Boolean = { false },
    nowMs: Long = com.nuvio.app.features.watchprogress.WatchProgressClock.nowEpochMs(),
    wasAirDateRechecked: (String) -> Boolean = NextUpAirDateRecheck::wasRechecked,
): NextUpResolutionPlan {
    val cachedBySeries = completedSeriesCandidates.mapNotNull { candidate ->
        val cached = cachedNextUpItems[candidate.content.id] ?: return@mapNotNull null
        val item = cached.second
        if (
            item.nextUpSeedSeasonNumber != candidate.seedKey.first ||
            item.nextUpSeedEpisodeNumber != candidate.seedKey.second
        ) {
            return@mapNotNull null
        }
        candidate.content.id to cached
    }.toMap()
    // An episode that has not aired has no still to find yet: retrying it re-fetched the whole series on every launch
    // for nothing (2026-11-13: five unaired Up Next episodes, every season of each). It is retried once it airs.
    val staleArtworkContentIds = cachedBySeries
        .filterValues { (_, item) ->
            val airsAt = com.nuvio.app.features.watchprogress.parseReleaseDateToEpochMs(item.released)
            (airsAt == null || airsAt <= nowMs) && item.needsEpisodeThumbnailRefresh(hasArtworkLoadFailed)
        }
        .keys
    val staleReleasePrecisionContentIds = cachedBySeries
        .filterValues { (_, item) -> item.needsReleasePrecisionRefresh(todayIsoDate) }
        .keys
    val staleAirDateContentIds = cachedBySeries
        .filter { (contentId, cached) ->
            !wasAirDateRechecked(contentId) && cached.second.needsAirDateRecheck(nowMs)
        }
        .keys
    val staleContentIds = staleArtworkContentIds + staleReleasePrecisionContentIds + staleAirDateContentIds
    val (knownNoCard, uncached) = completedSeriesCandidates
        .filter { candidate -> candidate.content.id !in cachedBySeries }
        .partition(isKnownNoCard)
    // A card on screen with a wrong date (an air date that moved, or a date-only value near the
    // day) goes first: it is visibly wrong, and there are only ever a handful of them. Uncached seeds
    // come next. On a long watch history most of those are finished shows working their way into
    // NextUpNoCardCache, 32 a launch, and behind them the date re-check waited five launches
    // (2026-11-08: 158 uncached seeds ahead of Sweetpea).
    val dateStaleIds = staleAirDateContentIds + staleReleasePrecisionContentIds
    val (dateStale, otherStale) = completedSeriesCandidates
        .filter { candidate -> candidate.content.id in staleContentIds }
        .partition { candidate -> candidate.content.id in dateStaleIds }
    val candidatesToResolve = dateStale + uncached + otherStale
    return NextUpResolutionPlan(
        cachedBySeries = cachedBySeries,
        staleArtworkContentIds = staleArtworkContentIds,
        candidatesToResolve = candidatesToResolve,
        staleReleasePrecisionContentIds = staleReleasePrecisionContentIds,
        knownNoCardContentIds = knownNoCard.mapTo(mutableSetOf()) { it.content.id },
        staleAirDateContentIds = staleAirDateContentIds,
    )
}

/**
 * A cached card whose badge depends on its air date: the episode is still to come, or aired recently
 * enough to be showing "New episode"/"New season".
 *
 * The snapshot is only rewritten when a card is re-resolved, and with the seed unchanged that used to
 * mean never — so a date the provider later corrected stayed on the card. Sweetpea S2E1 was cached
 * on 2026-11-04 as `2026-11-05T21:00Z`; the addon moved it to 2026-11-26, and the card went on
 * claiming "New season" for an episode nobody could watch. Re-resolving rides the meta LRU, and
 * [NextUpAirDateRecheck] holds it to once per series per app run.
 */
internal fun ContinueWatchingItem.needsAirDateRecheck(nowMs: Long): Boolean {
    val releaseMs = com.nuvio.app.features.watchprogress.parseReleaseDateToEpochMs(released) ?: return false
    return releaseMs > nowMs ||
        nowMs - releaseMs < com.nuvio.app.features.watchprogress.ReleaseAlertWindowMs
}

/** Series whose cached Up Next card was already re-checked for a moved air date this app run. */
internal object NextUpAirDateRecheck {
    private val lock = Any()
    private val rechecked = mutableSetOf<String>()

    fun wasRechecked(contentId: String): Boolean = synchronized(lock) { contentId in rechecked }

    fun markRechecked(contentIds: Collection<String>) {
        if (contentIds.isEmpty()) return
        synchronized(lock) { rechecked += contentIds }
    }

    fun clear() = synchronized(lock) { rechecked.clear() }
}

/**
 * What one Up Next resolve produced. [definitiveNoCard] separates "this seed has no card" (series
 * caught up, next episode unaired with unaired cards off, episode missing from the meta) from a
 * failed fetch: only the first may remove a cached card, or a network blip would empty the shelf.
 */
private class NextUpResolveOutcome(
    val card: Pair<String, Pair<Long, ContinueWatchingItem>>?,
    val definitiveNoCard: Boolean = false,
)

/**
 * The cards to show and save after a pass: the cached ones that still match their seed, minus those a
 * fresh resolve proved have no card, overlaid with the fresh results.
 *
 * The removal is the point. `cached + fresh` alone let a fresh resolve add or replace a card but
 * never take one away, so a card the current metadata no longer supports was saved straight back.
 */
internal fun mergeNextUpPassResults(
    cachedBySeries: Map<String, Pair<Long, ContinueWatchingItem>>,
    definitiveNoCardContentIds: Set<String>,
    freshResults: Map<String, Pair<Long, ContinueWatchingItem>>,
): Map<String, Pair<Long, ContinueWatchingItem>> =
    (cachedBySeries - definitiveNoCardContentIds) + freshResults

/**
 * Artwork a previous pass already proved good for a series, kept out of the seed-matching cache so
 * it survives the user finishing an episode.
 *
 * Split deliberately by scope. Poster, backdrop and logo belong to the *show* and stay correct no
 * matter which episode is up next. The still belongs to one episode, so it may only be reused when
 * the card resolved to that same episode — carrying it across would put the previous episode's
 * still on the new card, which is worse than a backdrop.
 */
internal data class CachedNextUpArtwork(
    val poster: String?,
    val background: String?,
    val logo: String?,
    val seasonNumber: Int?,
    val episodeNumber: Int?,
    val episodeThumbnail: String?,
)

/**
 * Fills in whatever the fresh metadata read did not return.
 *
 * A metadata fetch is not all-or-nothing: it can succeed and still come back without a poster, a
 * backdrop or an episode still, either because the provider is degraded or because a fallback
 * provider answered. The resulting card has every artwork field null and renders as an empty tile.
 * Merging the previous pass's artwork underneath means a partial read can only ever add artwork,
 * never take it away.
 */
internal fun ContinueWatchingItem.withCachedArtworkFallback(
    cached: CachedNextUpArtwork?,
    reason: String,
): ContinueWatchingItem {
    if (cached == null) return this
    val isSameEpisode = seasonNumber == cached.seasonNumber && episodeNumber == cached.episodeNumber
    val mergedPoster = poster.orIfBlank(cached.poster)
    val mergedBackground = background.orIfBlank(cached.background)
    val mergedLogo = logo.orIfBlank(cached.logo)
    val mergedEpisodeThumbnail = if (isSameEpisode) {
        episodeThumbnail.orIfBlank(cached.episodeThumbnail)
    } else {
        episodeThumbnail
    }

    ContinueWatchingArtworkDiagnostics.logArtworkRefresh(
        contentId = parentMetaId,
        title = title,
        reason = reason,
        cachedEpisodeThumbnail = cached.episodeThumbnail.takeIf { isSameEpisode },
        freshEpisodeThumbnail = episodeThumbnail,
        mergedEpisodeThumbnail = mergedEpisodeThumbnail,
        mergedPoster = mergedPoster,
        mergedBackground = mergedBackground,
    )

    if (
        mergedPoster == poster &&
        mergedBackground == background &&
        mergedLogo == logo &&
        mergedEpisodeThumbnail == episodeThumbnail &&
        !imageUrl.isNullOrBlank()
    ) {
        return this
    }

    return copy(
        poster = mergedPoster,
        background = mergedBackground,
        logo = mergedLogo,
        episodeThumbnail = mergedEpisodeThumbnail,
        // Recomputed rather than merged: imageUrl is a derived "best available" field, and leaving
        // the fresh read's null here would keep the card blank despite the artwork just restored.
        imageUrl = imageUrl.orIfBlank(mergedEpisodeThumbnail)
            .orIfBlank(mergedBackground)
            .orIfBlank(mergedPoster),
    )
}

/**
 * The map that gets both published to the UI and persisted.
 *
 * The persisted snapshot is what paints on the next launch, so it — not just the rendered item —
 * has to be the merged one. Merging only on the way to the screen let a degraded refresh quietly
 * overwrite a good snapshot: the card looked right until Home was recreated, then came back blank
 * with no way to tell what had happened to it.
 */
internal fun mergeNextUpResultsWithCachedArtwork(
    results: Map<String, Pair<Long, ContinueWatchingItem>>,
    cachedArtwork: Map<String, CachedNextUpArtwork>,
    reason: String,
): Map<String, Pair<Long, ContinueWatchingItem>> = results.mapValues { (contentId, pair) ->
    pair.first to pair.second.withCachedArtworkFallback(
        cached = cachedArtwork[contentId],
        reason = reason,
    )
}

private fun String?.orIfBlank(fallback: String?): String? =
    this?.trim()?.takeIf(String::isNotBlank) ?: fallback?.trim()?.takeIf(String::isNotBlank)

private data class HomeContinueWatchingCandidate(
    val lastUpdatedEpochMs: Long,
    val item: ContinueWatchingItem,
    val isProgressEntry: Boolean,
)

private fun saveContinueWatchingSnapshots(
    nextUpItemsBySeries: Map<String, Pair<Long, ContinueWatchingItem>>,
    visibleContinueWatchingEntries: List<WatchProgressEntry>,
    todayIsoDate: String,
    seedLastWatchedMap: Map<String, Long>,
) {
    val nextUpCache = nextUpItemsBySeries.mapNotNull { (contentId, pair) ->
        val item = pair.second
        CachedNextUpItem(
            contentId = contentId,
            contentType = item.parentMetaType,
            name = item.title,
            poster = item.poster,
            backdrop = item.background,
            logo = item.logo,
            videoId = item.videoId,
            season = item.seasonNumber,
            episode = item.episodeNumber,
            episodeTitle = item.episodeTitle,
            episodeThumbnail = item.episodeThumbnail,
            pauseDescription = item.pauseDescription,
            released = item.released,
            hasAired = item.released?.let { released ->
                isReleasedBy(todayIsoDate = todayIsoDate, releasedDate = released)
            } ?: true,
            lastWatched = seedLastWatchedMap[contentId] ?: pair.first,
            sortTimestamp = pair.first,
            seedSeason = item.nextUpSeedSeasonNumber,
            seedEpisode = item.nextUpSeedEpisodeNumber,
            isReleaseAlert = item.isReleaseAlert,
            isNewSeasonRelease = item.isNewSeasonRelease,
        )
    }
    val inProgressCache = visibleContinueWatchingEntries.map { entry ->
        CachedInProgressItem(
            contentId = entry.parentMetaId,
            contentType = entry.contentType,
            name = entry.title,
            poster = entry.poster,
            backdrop = entry.background,
            logo = entry.logo,
            videoId = entry.videoId,
            season = entry.seasonNumber,
            episode = entry.episodeNumber,
            episodeTitle = entry.episodeTitle,
            episodeThumbnail = entry.episodeThumbnail,
            pauseDescription = entry.pauseDescription,
            position = entry.lastPositionMs,
            duration = entry.durationMs,
            lastWatched = entry.lastUpdatedEpochMs,
            progressPercent = entry.progressPercent,
        )
    }
    ContinueWatchingEnrichmentCache.saveSnapshots(
        nextUp = nextUpCache,
        inProgress = inProgressCache,
    )
}

private fun CompletedSeriesCandidate.toContinueWatchingSeed(meta: com.nuvio.app.features.details.MetaDetails) =
    WatchProgressEntry(
        contentType = content.type,
        parentMetaId = content.id,
        parentMetaType = content.type,
        videoId = "${content.id}:${seasonNumber}:${episodeNumber}",
        title = meta.name,
        logo = meta.logo,
        poster = meta.poster,
        background = meta.background,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
        lastPositionMs = 0L,
        durationMs = 0L,
        lastUpdatedEpochMs = markedAtEpochMs,
        isCompleted = true,
    )

private fun ContinueWatchingItem.shouldDisplayInContinueWatching(): Boolean =
    isNextUp || progressFraction < 0.995f

private fun CachedNextUpItem.toContinueWatchingItem(): ContinueWatchingItem? {
    val alertState = com.nuvio.app.features.watchprogress.calculateReleaseAlertState(
        seedLastUpdatedEpochMs = lastWatched,
        seedSeasonNumber = seedSeason,
        nextSeasonNumber = season,
        releasedIso = released,
    )
    // The cached snapshot is what paints on launch, so a badge that never appears usually fails
    // here rather than in the live resolve.
    com.nuvio.app.features.watchprogress.NextUpDiagnostics.logResolvedCard(
        contentId = contentId,
        title = name,
        seedSeasonNumber = seedSeason ?: -1,
        seedEpisodeNumber = seedEpisode ?: -1,
        seedMarkedAtEpochMs = lastWatched,
        nextSeasonNumber = season,
        nextEpisodeNumber = episode,
        releasedIso = released,
        todayIsoDate = CurrentDateProvider.todayIsoDate(),
        alertState = alertState,
        origin = "cache",
    )
    return ContinueWatchingItem(
        parentMetaId = contentId,
        parentMetaType = contentType,
        videoId = videoId,
        title = name,
        subtitle = buildContinueWatchingEpisodeSubtitle(
            seasonNumber = season,
            episodeNumber = episode,
            episodeTitle = episodeTitle,
        ),
        imageUrl = episodeThumbnail ?: backdrop ?: poster,
        logo = logo,
        poster = poster,
        background = backdrop,
        seasonNumber = season,
        episodeNumber = episode,
        episodeTitle = episodeTitle,
        episodeThumbnail = episodeThumbnail,
        pauseDescription = pauseDescription,
        released = released,
        isNextUp = true,
        nextUpSeedSeasonNumber = seedSeason,
        nextUpSeedEpisodeNumber = seedEpisode,
        resumePositionMs = 0L,
        resumeProgressFraction = null,
        durationMs = 0L,
        progressFraction = 0f,
        isReleaseAlert = alertState.isReleaseAlert,
        isNewSeasonRelease = alertState.isNewSeasonRelease,
    )
}

private fun CachedInProgressItem.toContinueWatchingItem(): ContinueWatchingItem {
    val explicitResumeProgressFraction = progressPercent
        ?.takeIf { duration <= 0L && it > 0f }
        ?.let { (it / 100f).coerceIn(0f, 1f) }
    val normalizedProgressFraction = progressPercent
        ?.let { (it / 100f).coerceIn(0f, 1f) }
        ?: if (duration > 0L) {
            (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    return ContinueWatchingItem(
        parentMetaId = contentId,
        parentMetaType = contentType,
        videoId = videoId,
        title = name,
        subtitle = buildContinueWatchingEpisodeSubtitle(
            seasonNumber = season,
            episodeNumber = episode,
            episodeTitle = episodeTitle,
        ),
        imageUrl = episodeThumbnail ?: backdrop ?: poster,
        logo = logo,
        poster = poster,
        background = backdrop,
        seasonNumber = season,
        episodeNumber = episode,
        episodeTitle = episodeTitle,
        episodeThumbnail = episodeThumbnail,
        pauseDescription = pauseDescription,
        isNextUp = false,
        nextUpSeedSeasonNumber = null,
        nextUpSeedEpisodeNumber = null,
        resumePositionMs = if (explicitResumeProgressFraction != null) 0L else position,
        resumeProgressFraction = explicitResumeProgressFraction,
        durationMs = duration,
        progressFraction = normalizedProgressFraction,
    )
}

private fun ContinueWatchingItem.withFallbackMetadata(
    fallback: ContinueWatchingItem?,
): ContinueWatchingItem {
    if (fallback == null) return this
    val fallbackTitle = fallback.title
        .takeIf { it.isNotBlank() }
        ?.takeUnless { fallback.hasPlaceholderCloudTitle() }

    return copy(
        title = when {
            title.isBlank() -> fallback.title
            hasPlaceholderCloudTitle() && fallbackTitle != null -> fallbackTitle
            else -> title
        },
        subtitle = subtitle.ifBlank { fallback.subtitle },
        imageUrl = imageUrl ?: fallback.imageUrl,
        logo = logo ?: fallback.logo,
        poster = poster ?: fallback.poster,
        background = background ?: fallback.background,
        episodeTitle = episodeTitle ?: fallback.episodeTitle,
        episodeThumbnail = episodeThumbnail ?: fallback.episodeThumbnail,
        pauseDescription = pauseDescription ?: fallback.pauseDescription,
        released = released ?: fallback.released,
    )
}

private fun ContinueWatchingItem.withCloudLibraryMetadata(
    cloudLibraryUiState: CloudLibraryUiState?,
): ContinueWatchingItem {
    if (!isCloudLibraryContinueWatchingItem() || cloudLibraryUiState == null) return this
    val target = cloudLibraryUiState.findPlaybackTargetForProgress(
        contentId = parentMetaId,
        videoId = videoId,
    ) ?: return this
    val fileName = target.file.name.trim().takeIf { it.isNotBlank() }
        ?: target.item.name.trim().takeIf { it.isNotBlank() }
        ?: return this
    return copy(
        title = fileName,
        pauseDescription = pauseDescription
            ?: target.item.name.takeIf { itemName -> itemName.isNotBlank() && itemName != fileName },
    )
}

private fun ContinueWatchingItem.hasPlaceholderCloudTitle(): Boolean {
    if (!isCloudLibraryContinueWatchingItem()) return false
    val normalizedTitle = title.trim()
    return normalizedTitle.equals(parentMetaId, ignoreCase = true) ||
        normalizedTitle.equals(videoId, ignoreCase = true)
}

private fun ContinueWatchingItem.isCloudLibraryContinueWatchingItem(): Boolean =
    parentMetaType.equals(CloudLibraryContentType, ignoreCase = true)

private fun WatchProgressEntry.isCloudLibraryProgressEntry(): Boolean =
    contentType.equals(CloudLibraryContentType, ignoreCase = true) ||
        parentMetaType.equals(CloudLibraryContentType, ignoreCase = true)

private suspend fun remapTraktProgressEntries(
    entries: List<WatchProgressEntry>,
    contentId: String,
): List<WatchProgressEntry> {
    return entries.map { entry ->
        if (entry.parentMetaId != contentId) {
            entry
        } else {
            val mapping = TraktEpisodeMappingService.resolveAddonEpisodeMapping(
                contentId = entry.parentMetaId,
                contentType = entry.contentType ?: "series",
                season = entry.seasonNumber,
                episode = entry.episodeNumber,
                episodeTitle = entry.episodeTitle,
            )
            if (mapping != null) {
                entry.copy(
                    seasonNumber = mapping.season,
                    episodeNumber = mapping.episode,
                    videoId = com.nuvio.app.features.watchprogress.buildPlaybackVideoId(
                        parentMetaId = entry.parentMetaId,
                        seasonNumber = mapping.season,
                        episodeNumber = mapping.episode,
                        fallbackVideoId = entry.videoId,
                    ),
                    episodeTitle = mapping.title ?: entry.episodeTitle,
                )
            } else {
                entry
            }
        }
    }
}

private suspend fun remapTraktWatchedItems(
    items: List<WatchedItem>,
    contentId: String,
): List<WatchedItem> {
    return items.map { item ->
        if (item.id != contentId) {
            item
        } else {
            val mapping = TraktEpisodeMappingService.resolveAddonEpisodeMapping(
                contentId = item.id,
                contentType = item.type ?: "series",
                season = item.season,
                episode = item.episode,
            )
            if (mapping != null) {
                item.copy(
                    season = mapping.season,
                    episode = mapping.episode,
                )
            } else {
                item
            }
        }
    }
}

// Cinemeta's meta endpoint returns /background/medium/ (1280px); /background/large/ is full HD.
/**
 * The backdrop URL this item will end up with, applied before it is first drawn.
 *
 * Enrichment normalises the banner on its way through [bestBackdrop]; anything that renders the raw
 * item before enrichment finishes has to agree with it, or the hero loads one URL and then another
 * for the same artwork.
 */
internal fun MetaPreview.withNormalizedHeroBackdrop(): MetaPreview {
    val normalized = upgradeMetahubBackdrop(banner)
    return if (normalized == banner) this else copy(banner = normalized)
}

/** Exposed so the normalisation the hero depends on is pinned by a test. */
internal fun heroBackdropUrlForTest(url: String?): String? = upgradeMetahubBackdrop(url)

private fun upgradeMetahubBackdrop(url: String?): String? =
    url?.replace("/background/medium/", "/background/large/")

// Pick the highest-quality backdrop from any number of candidate URLs.
// Direct TMDB URLs (image.tmdb.org) win, at whatever size they came in: the hero and the details
// page re-point them at `original` when drawing (fullSizeTmdbBackdrop), since addons often send w1280.
// metahub.space CDN mirrors are lower quality regardless of size path.
private fun bestBackdrop(vararg urls: String?): String? {
    for (url in urls) if (url?.contains("image.tmdb.org") == true) return url
    for (url in urls) if (url != null && !url.contains("images.metahub.space")) return url
    return upgradeMetahubBackdrop(urls.firstOrNull { it != null })
}

private fun MetaPreview.needsHomeHeroBackdropFallback(): Boolean =
    type != COLLECTION_HERO_TYPE &&
        banner.isNullOrBlank() &&
        homeHeroFallbackImdbId() != null

private fun MetaPreview.needsHomeHeroMetadataEnrichment(): Boolean =
    type != COLLECTION_HERO_TYPE &&
        (needsHomeHeroBackdropFallback() || ageRating.isNullOrBlank() || needsHeroTextEnrichment())

/**
 * True for a row that arrived carrying no real text metadata — the local library (a folder scan
 * plus a TMDB poster) and the cloud-library catalogs (which list files, so their "description" is a
 * size/quality line and they have no genres at all). Such a hero renders as a bare title over the
 * type name ("Movie", "Library") unless its text is fetched like every other field.
 *
 * An ordinary catalog row from a metadata addon always has genres, so this costs it nothing.
 */
private fun MetaPreview.needsHeroTextEnrichment(): Boolean =
    type != COLLECTION_HERO_TYPE &&
        (genres.isEmpty() || description.isNullOrBlank())

/**
 * Fills the hero's text — genres, synopsis, release info — from a fetched meta, for rows that
 * arrived without any of their own. The local library is a folder scan plus a TMDB poster; the
 * cloud-library catalogs list account contents. Both render as a bare title over the type name
 * ("Movie", "Library") until this runs.
 *
 * Fill-only for an ordinary catalog row: a metadata addon's own text is at least as good, and
 * overwriting it would fight the addon (and reintroduce the flash this pass exists to avoid).
 * A row with a resolved metadata identity is the exception — its "description" and "releaseInfo"
 * describe the *file* the provider listed ("📦 36.3 GB • 🖥️ 1080p", the debrid service's name), so
 * there the identified title's text has to win outright.
 */
private fun MetaPreview.withFetchedHeroText(meta: MetaDetails?): MetaPreview {
    if (meta == null) return this
    val describesAFile = metaLookupId != null
    fun pick(own: String?, fetched: String?): String? = when {
        describesAFile -> fetched?.takeIf { it.isNotBlank() } ?: own
        else -> own?.takeIf { it.isNotBlank() } ?: fetched
    }
    return copy(
        genres = genres.ifEmpty { meta.genres.map(::normalizeSearchGenre) },
        description = pick(description, meta.description),
        releaseInfo = pick(releaseInfo, meta.releaseInfo),
    )
}

private fun MetaPreview.homeHeroFallbackImdbId(): String? =
    metadataId.split("_").firstOrNull { segment -> segment.startsWith("tt", ignoreCase = true) }

private fun normalizeSearchGenre(genre: String): String =
    genre.split("-", " ").joinToString(" ") { word ->
        word.replaceFirstChar { it.uppercaseChar() }
    }

/** Whether the hero's backdrop and logo come from TMDB (or TVDB for shows) rather than the addon. */
internal fun TmdbSettings.heroTmdbImageModeOn(): Boolean =
    hasApiKey && (heroImageSource == HeroImageSource.TmdbOnly ||
        heroImageSource == HeroImageSource.TmdbMoviesTvdbShows)

/** Whether Search/Library look up a backdrop for every focused result rather than only bare ones. */
internal fun searchLibraryHeroBackdropEnrichmentEnabled(
    tmdbSettings: TmdbSettings,
    catalogLandscapeModeEnabled: Boolean,
): Boolean = tmdbSettings.heroTmdbImageModeOn() || catalogLandscapeModeEnabled

/**
 * Whether the hero fetches metadata for this item when it is focused — and so may show a backdrop
 * or logo other than the row's own.
 *
 * Home fills only what the catalog omitted. Search and Library look everything up in backdrop
 * mode; otherwise only poster-only rows (the local library, whose items come from disk with a TMDB
 * poster and nothing else) and rows with no text of their own, which would read as a bare title
 * over "Movie" / "Library". `fetchLightweightMeta` resolves their backdrop and logo through
 * whatever "Hero backdrop & logo" is set to, even with the image source left on Addon.
 *
 * Never for an unmatched local-library item: its id is the synthetic `local:` key (a matched one
 * carries its real id), which no addon knows, so the lookup could only time out.
 */
internal fun MetaPreview.heroNeedsMetadataFetch(
    normalHomeMode: Boolean,
    searchLibraryBackdropEnrichmentEnabled: Boolean,
): Boolean = if (metadataId.isLocalLibraryId()) {
    false
} else if (normalHomeMode) {
    needsHomeHeroMetadataEnrichment()
} else {
    searchLibraryBackdropEnrichmentEnabled || banner.isNullOrBlank() || needsHeroTextEnrichment()
}

/**
 * The copy of [raw] the focused hero settles on once its metadata arrives, with the name of the
 * path that produced it (for the enrichment log). Shared by the focused-hero enrichment and the
 * artwork prewarm, so what gets warmed is the backdrop and logo the hero would actually show.
 * [onMetaMissing] runs when no provider answered, so the prewarm can hold off retrying it.
 */
internal suspend fun resolveFocusedHeroItem(
    raw: MetaPreview,
    normalHomeMode: Boolean,
    tvdbForShows: Boolean,
    onMetaMissing: () -> Unit = {},
): Pair<MetaPreview, String> {
    val meta = try {
        MetaDetailsRepository.fetchLightweightMeta(
            raw.metadataType,
            raw.metadataId,
            preferTmdbImages = true,
        )
    } catch (error: CancellationException) {
        // A cancelled caller stops here rather than carrying on to the Metahub fallback.
        throw error
    } catch (error: Exception) {
        null
    }
    if (meta == null) onMetaMissing()
    if (normalHomeMode) {
        val imdbId = raw.homeHeroFallbackImdbId()
        val metahubBackdrop = if (meta?.background.isNullOrBlank() && imdbId != null) {
            MetahubService.getValidBackgroundUrl(imdbId)
        } else {
            null
        }
        val metahubLogo = if (raw.logo.isNullOrBlank() && meta?.logo.isNullOrBlank() && imdbId != null) {
            MetahubService.getValidLogoUrl(imdbId)
        } else {
            null
        }
        val enriched = raw.copy(
            banner = bestBackdrop(meta?.background, metahubBackdrop, raw.banner),
            logo = raw.logo ?: meta?.logo ?: metahubLogo,
            ageRating = raw.ageRating ?: meta?.ageRating,
            runtime = raw.runtime ?: meta?.runtime,
        ).withFetchedHeroText(meta)
        return enriched to "normalHomeEnrich"
    }
    // Publish the row as-is when no provider could add anything, so whoever is waiting on this key
    // (the hero hold, a suppressed landscape card) stops waiting immediately instead of sitting on
    // the timeout.
    val fetchedMeta = meta ?: return raw to "noProviderData"
    val tvdb = tvdbForShows && (raw.type.equals("series", ignoreCase = true) ||
        raw.type.equals("anime", ignoreCase = true))
    val enriched = raw.copy(
        genres = fetchedMeta.genres.ifEmpty { raw.genres }.map(::normalizeSearchGenre),
        description = fetchedMeta.description ?: raw.description,
        releaseInfo = fetchedMeta.releaseInfo ?: raw.releaseInfo,
        runtime = raw.runtime ?: fetchedMeta.runtime,
        ageRating = raw.ageRating ?: fetchedMeta.ageRating,
        banner = if ((tvdb && fetchedMeta.background?.contains("artworks.thetvdb.com") == true) ||
            fetchedMeta.background.isAnimeSeasonArtUrl()
        )
            fetchedMeta.background else bestBackdrop(fetchedMeta.background, raw.banner),
        logo = when {
            tvdb && fetchedMeta.logo?.contains("artworks.thetvdb.com") == true -> fetchedMeta.logo
            // Prefer TMDB-direct logo over existing (e.g. Trakt sets Fanart.tv logos).
            fetchedMeta.logo?.contains("image.tmdb.org") == true -> fetchedMeta.logo
            else -> raw.logo ?: fetchedMeta.logo
        },
    )
    return enriched to "searchLibraryEnrich"
}
