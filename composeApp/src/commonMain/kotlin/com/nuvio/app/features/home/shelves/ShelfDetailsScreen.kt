// fork:shelf-details
package com.nuvio.app.features.home.shelves

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.keyLayer
import com.nuvio.app.core.ui.navigationKey
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.requestFocusLogged
import com.nuvio.app.features.details.MetaPerson
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.mdblist.MdbListMetadataService
import com.nuvio.app.features.player.PlayerLaunch
import com.nuvio.app.features.remote.RemotePlayerHub
import com.nuvio.app.features.remote.RemoteYouTubeOpen
import com.nuvio.app.features.streams.StreamPickerController
import com.nuvio.app.features.tonight.TonightClock
import com.nuvio.app.features.tonight.clockLabel
import kotlinx.coroutines.delay
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlin.time.TimeSource

/*
 * fork:shelf-details - a title's page in the Shelf home's frame (design-notes/shelf-details.md, mockup "A · Stage &
 * Shelf"). The art, scrims, crumb and clock are the home's; the hero lane holds the logo, credit line, story, four
 * score cells and Info's pills; one tabbed band sits where the home's row is (Episodes, Cast & crew, More like this,
 * Same cast, Collection, Trailers, Details). Like the home and Info, nothing inside is a focus target but the root:
 * it takes every key and moves a virtual focus (ShelfDetailsRules.move). The trailer never plays by itself.
 * Shown by MetaDetailsScreen when the Shelf home is on; the classic page is untouched otherwise.
 */

private val DetailsBackKeys = setOf(Key.Back, Key.Escape, Key.Backspace)
private val DetailsEnterKeys = setOf(Key.Enter, Key.NumPadEnter, Key.DirectionCenter)
private const val DETAILS_HOLD_MS = 500L

/** One pill: what it is and its words. */
private data class DetailsPill(val kind: ShelfDetailsPill, val label: String)

private fun Rect.toMotionRect(): ShelfMotionRect = ShelfMotionRect(left, top, width, height)

@Composable
internal fun ShelfDetailsScreen(
    type: String,
    id: String,
    onBack: () -> Unit,
    onPlay: ShelfDetailsPlay?,
    onPlayRandomEpisode: ShelfDetailsPlayRandom?,
    onOpenMeta: ((MetaPreview) -> Unit)?,
    onPlayTrailer: ((PlayerLaunch) -> Unit)?,
    onCastClick: ((MetaPerson, String?) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    remember { ShelfThemeRepository.ensureLoaded() }
    remember { ShelfExtrasRepository.ensureLoaded() }
    val shelfTheme by ShelfThemeRepository.mode.collectAsStateWithLifecycle()
    val extras by ShelfExtrasRepository.state.collectAsStateWithLifecycle()

    val data = rememberShelfDetailsData(type, id)
    val actions = rememberShelfDetailsActions(data, onPlay, onPlayRandomEpisode)
    val meta = data.meta
    val card = data.card

    // The wall clock, re-read every 20 s (as the home), so the clock and every "ends at" stay true.
    var nowMinute by remember { mutableIntStateOf(TonightClock.now().minuteOfDay) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000)
            nowMinute = TonightClock.now().minuteOfDay
        }
    }

    // ---- fork:shelf-details motion: what the home handed over (ShelfHomeMemory, set by its openCard). ----
    val handoff = remember(type, id) { ShelfHomeMemory.takeDetailsHandoff(id) }
    val handoffCard: ShelfCard.Meta? = handoff?.card
    val handoffArt: Pair<String, String?>? = handoff?.art
    // fork:shelf-details motion - lift the home's cover once this page has drawn its first frames.
    LiftShelfTransitionCover()
    // fork:shelf-details motion - the home's art as OK was pressed, under this page's art until that has surely drawn.
    val handoffSnapshot = remember(type, id) { ShelfHomeMemory.takeDetailsSnapshot(id) }
    var showSnapshot by remember(type, id) { mutableStateOf(handoffSnapshot != null) }
    LaunchedEffect(handoffSnapshot) {
        if (handoffSnapshot == null) return@LaunchedEffect
        delay(SNAPSHOT_HOLD_MS)
        showSnapshot = false
    }
    val handoffPainter = remember(type, id) {
        ShelfHomeMemory.shownArtPainter?.takeIf { handoffArt != null && it.first == handoffArt.second }
    }
    val handoffLogo: ShelfMotionRect? = remember(handoff) { handoff?.logo?.toMotionRect() }
    // The home's card until the record arrives, so the art and logo are there from the first frame.
    val artCard: ShelfCard? = card ?: handoffCard
    val logoCard: ShelfCard? = handoffCard ?: card
    val art = rememberShelfArt(artCard, enabled = extras.textlessArt)
    // The page opens on the very picture the home showed; once its own art moves on (the 8 s hold), it takes over.
    var keepHandoffArt by remember(type, id) { mutableStateOf(handoffArt != null) }
    var firstArt by remember(type, id) { mutableStateOf<String?>(null) }
    LaunchedEffect(art.current) {
        val now = art.current ?: return@LaunchedEffect
        if (firstArt == null) firstArt = now else if (now != firstArt) keepHandoffArt = false
    }
    val shownBackdrop = if (keepHandoffArt && handoffArt != null) handoffArt.second else art.backdrop
    val artAccent by rememberShelfAccent(
        imageUrl = shownBackdrop ?: art.current,
        enabled = extras.artAccent && shelfTheme == ShelfThemeMode.Dark,
        fallback = MaterialTheme.nuvio.colors.accent,
    )

    // ---- What the band holds. ----
    var season by remember(type, id) { mutableStateOf<Int?>(null) }
    LaunchedEffect(data.startSeason) { if (season == null) season = data.startSeason }
    val shownSeason = season ?: data.startSeason
    val episodes = shownSeason?.let { data.episodesBySeason[it] }.orEmpty()
    val castPeople = meta?.cast.orEmpty().take(12)
    val crew = remember(meta) {
        if (meta == null) emptyList() else ShelfDetailsRules.crew(meta.director, meta.creator, meta.writer, meta.producer)
    }
    val credits = remember(castPeople, crew) {
        castPeople.map { ShelfCreditTile(it.name, it.role.orEmpty().uppercase(), it.photo, crew = false) } +
            crew.map { ShelfCreditTile(it.name, it.roles, null, crew = true) }
    }
    val moreLikeThis = meta?.moreLikeThis.orEmpty()
    val collection = meta?.collectionItems.orEmpty()
    val trailers = remember(meta) {
        meta?.trailers.orEmpty().mapNotNull { t -> youTubeVideoId(t.key)?.let { t to it } }
    }
    val tabs = remember(data.isSeries, data.episodesBySeason, credits, moreLikeThis, data.sameCast, collection, trailers) {
        ShelfDetailsRules.tabs(
            isSeries = data.isSeries,
            hasEpisodes = data.episodesBySeason.isNotEmpty(),
            castCount = castPeople.size,
            crewCount = crew.size,
            moreLikeThis = moreLikeThis.size,
            sameCast = data.sameCast.size,
            collection = collection.size,
            trailers = trailers.size,
        )
    }
    fun rowSize(tab: ShelfDetailsTab?): Int = when (tab) {
        ShelfDetailsTab.Episodes -> episodes.size
        ShelfDetailsTab.Cast -> credits.size
        ShelfDetailsTab.MoreLikeThis -> moreLikeThis.size
        ShelfDetailsTab.SameCast -> data.sameCast.size
        ShelfDetailsTab.Collection -> collection.size
        ShelfDetailsTab.Trailers -> trailers.size
        ShelfDetailsTab.Details, null -> 0
    }
    fun titlesOf(tab: ShelfDetailsTab?): List<MetaPreview> = when (tab) {
        ShelfDetailsTab.MoreLikeThis -> moreLikeThis
        ShelfDetailsTab.SameCast -> data.sameCast
        ShelfDetailsTab.Collection -> collection
        else -> emptyList()
    }

    // ---- Where the focus is. ----
    var focus by remember(type, id) { mutableStateOf(ShelfDetailsFocus()) }
    // Opens on the next-up episode once the episodes arrive (until a key has moved the row).
    var rowTouched by remember(type, id) { mutableStateOf(false) }
    LaunchedEffect(data.startEpisodeIndex, tabs) {
        if (!rowTouched && tabs.firstOrNull() == ShelfDetailsTab.Episodes) focus = focus.copy(item = data.startEpisodeIndex)
    }
    val tab = tabs.getOrNull(focus.tab)
    val inEpisodes = tab == ShelfDetailsTab.Episodes
    // The episode the hero follows: the one focused in the row, kept after moving up so Play plays it.
    var picked by remember(type, id) { mutableStateOf<ShelfDetailsEpisode?>(null) }
    LaunchedEffect(focus, episodes) {
        if (focus.zone == ShelfDetailsZone.Row && inEpisodes) picked = episodes.getOrNull(focus.item)
    }
    val shownEpisode = picked

    val pills = buildList {
        add(DetailsPill(ShelfDetailsPill.Play, shownEpisode?.playLabel ?: data.primaryLabel))
        if (actions.hasTrailer) add(DetailsPill(ShelfDetailsPill.Trailer, "Trailer"))
        add(DetailsPill(ShelfDetailsPill.List, if (data.inList) "In your list" else "Add to list"))
        add(DetailsPill(ShelfDetailsPill.Watched, if (data.watched) "Watched" else "Mark watched"))
        if (actions.playRandom != null) add(DetailsPill(ShelfDetailsPill.More, "Play random"))
    }
    val sizes = ShelfDetailsSizes(pills.size, tabs.size, rowSize(tab))

    // ---- Info peek (hold OK or I on a title in the band). ----
    var peek by remember { mutableStateOf<MetaPreview?>(null) }
    val peekActions = rememberShelfInfoActions(
        onPosterClick = onOpenMeta,
        onContinueWatchingClick = null,
        onContinueWatchingPlay = null,
        onFolderClick = null,
    )

    fun press(pill: DetailsPill) {
        when (pill.kind) {
            ShelfDetailsPill.Play -> shownEpisode?.let(actions.playEpisode) ?: actions.playPrimary()
            ShelfDetailsPill.Trailer -> actions.playTrailer()
            ShelfDetailsPill.List -> actions.toggleList()
            ShelfDetailsPill.Watched -> actions.toggleWatched()
            ShelfDetailsPill.More -> actions.playRandom?.invoke()
        }
    }
    fun openRowItem(index: Int) {
        when (tab) {
            ShelfDetailsTab.Episodes -> episodes.getOrNull(index)?.let(actions.playEpisode)
            ShelfDetailsTab.Cast -> {
                val tile = credits.getOrNull(index) ?: return
                val person = if (!tile.crew) {
                    castPeople.getOrNull(index)
                } else {
                    val role = tile.role.substringBefore(" · ").lowercase().replaceFirstChar { it.uppercase() }
                    MetaPerson(name = tile.name, role = role)
                }
                person?.let { onCastClick?.invoke(it, null) }
            }
            ShelfDetailsTab.MoreLikeThis, ShelfDetailsTab.SameCast, ShelfDetailsTab.Collection ->
                titlesOf(tab).getOrNull(index)?.let { onOpenMeta?.invoke(it) }
            ShelfDetailsTab.Trailers -> trailers.getOrNull(index)?.let { (_, videoId) ->
                RemotePlayerHub.openYouTube(RemoteYouTubeOpen(videoId, fromPhone = false))
            }
            ShelfDetailsTab.Details, null -> Unit
        }
    }
    fun peekRowItem(): Boolean {
        if (focus.zone != ShelfDetailsZone.Row) return false
        val title = titlesOf(tab).getOrNull(focus.item) ?: return false
        peek = title
        return true
    }
    fun changeSeason(step: Int) {
        val at = data.seasons.indexOf(shownSeason ?: return)
        val next = data.seasons.getOrNull(at + step) ?: return
        season = next
        rowTouched = true
        picked = null
        focus = focus.copy(item = 0)
    }
    fun moveFocus(dir: ShelfDetailsDir) {
        val before = focus
        var next = ShelfDetailsRules.move(before, dir, sizes)
        // Back on Episodes from another tab: the next-up episode, not the first.
        if (next.tab != before.tab && tabs.getOrNull(next.tab) == ShelfDetailsTab.Episodes && shownSeason == data.startSeason) {
            next = next.copy(item = data.startEpisodeIndex)
        }
        if (next.zone == ShelfDetailsZone.Row) rowTouched = true
        focus = next
    }

    // ---- fork:shelf-details motion (ShelfDetailsMotion.kt): the logo glides up, the lines and band rise in. ----
    val scope = rememberCoroutineScope()
    val glide = remember(type, id) { Animatable(0f) }
    var logoTarget by remember(type, id) { mutableStateOf<ShelfMotionRect?>(null) }
    val lineRise = remember(type, id) { List(ShelfDetailsMotion.LINE_DELAYS_MS.size) { Animatable(0f) } }
    val bandRise = remember(type, id) { Animatable(0f) }
    val crumbIn = remember(type, id) { Animatable(0f) }
    val leave = remember(type, id) { Animatable(1f) }
    var exiting by remember(type, id) { mutableStateOf(false) }
    // No hand-off (search, a person, another page): the logo rises with the lines instead of gliding.
    val logoRise = remember(type, id) { Animatable(if (handoffLogo == null) 0f else 1f) }
    LaunchedEffect(logoTarget != null) {
        if (handoffLogo != null && logoTarget != null) {
            glide.animateTo(1f, tween(ShelfDetailsMotion.GLIDE_IN_MS, easing = FastOutSlowInEasing))
        }
    }
    LaunchedEffect(type, id) {
        if (handoffLogo == null) logoRise.animateTo(1f, tween(ShelfDetailsMotion.LINE_MS, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(meta != null) {
        if (meta == null) return@LaunchedEffect
        // The title joins the crumb with the record.
        launch { crumbIn.animateTo(1f, tween(ShelfDetailsMotion.CRUMB_MS)) }
        ShelfDetailsMotion.LINE_DELAYS_MS.forEachIndexed { i, wait ->
            launch {
                delay(wait.toLong())
                lineRise[i].animateTo(1f, tween(ShelfDetailsMotion.LINE_MS, easing = FastOutSlowInEasing))
            }
        }
        launch {
            delay(ShelfDetailsMotion.BAND_DELAY_MS.toLong())
            bandRise.animateTo(1f, tween(ShelfDetailsMotion.BAND_MS, easing = FastOutSlowInEasing))
        }
    }
    /** Back out of the page: everything fades while the logo glides home, then the home's row rises (ShelfHome). */
    fun leavePage() {
        if (exiting) return
        exiting = true
        scope.launch {
            val glidesHome = handoffLogo != null && logoTarget != null
            val jobs = listOf(
                launch {
                    leave.animateTo(
                        0f,
                        tween(if (glidesHome) ShelfDetailsMotion.FADE_OUT_MS else ShelfDetailsMotion.FADE_OUT_PLAIN_MS),
                    )
                },
                launch {
                    if (glidesHome) glide.animateTo(0f, tween(ShelfDetailsMotion.GLIDE_OUT_MS, easing = FastOutSlowInEasing))
                },
            )
            jobs.joinAll()
            if (handoffCard != null) ShelfHomeMemory.returningFromDetails = true
            onBack()
        }
    }
    // Read inside the layer, so the rise redraws without recomposing the page every frame.
    fun riseLayer(anim: Animatable<Float, AnimationVector1D>, riseDp: Float = ShelfDetailsMotion.RISE_DP): Modifier =
        Modifier.graphicsLayer {
            alpha = anim.value * leave.value
            translationY = ShelfDetailsMotion.riseOffset(anim.value, riseDp).dp.toPx()
        }

    // ---- Keys: a key acts only when its press came here (the OK that opened the page must not press Play). ----
    val rootFocus = remember { FocusRequester() }
    val pressed = remember { mutableSetOf<Key>() }
    var okDownAt by remember { mutableStateOf<TimeSource.Monotonic.ValueTimeMark?>(null) }
    var holdFired by remember { mutableStateOf(false) }
    fun onKey(event: KeyEvent): Boolean {
        if (peek != null) return false
        if (exiting) return true
        val k = event.key
        val navKey = event.navigationKey()
        val down = event.type == KeyEventType.KeyDown
        val up = event.type == KeyEventType.KeyUp
        if (k in DetailsBackKeys || navKey == Key.Backspace || navKey == Key.Escape) {
            if (down) pressed += k
            if (up && pressed.remove(k)) {
                val back = ShelfDetailsRules.back(focus)
                if (back == null) leavePage() else focus = back
            }
            return true
        }
        if (k in DetailsEnterKeys || navKey == Key.Enter || navKey == Key.NumPadEnter) {
            if (down) {
                if (k !in pressed) {
                    pressed += k
                    okDownAt = TimeSource.Monotonic.markNow()
                    holdFired = false
                } else if (!holdFired && (okDownAt?.elapsedNow()?.inWholeMilliseconds ?: 0L) >= DETAILS_HOLD_MS) {
                    // Held: an Info peek for a title in the band, while the key repeats.
                    holdFired = peekRowItem()
                }
            }
            if (up && pressed.remove(k)) {
                if (!holdFired) {
                    when (focus.zone) {
                        ShelfDetailsZone.Pills -> pills.getOrNull(focus.pill)?.let(::press)
                        ShelfDetailsZone.Row -> openRowItem(focus.item)
                        ShelfDetailsZone.Tabs -> moveFocus(ShelfDetailsDir.Down)
                        ShelfDetailsZone.Story -> focus = focus.copy(zone = ShelfDetailsZone.Pills)
                    }
                }
                holdFired = false
                okDownAt = null
            }
            return true
        }
        if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return false
        if (!down) {
            return navKey in setOf(Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown) ||
                k == Key.I || k == Key.LeftBracket || k == Key.RightBracket
        }
        when {
            navKey == Key.DirectionLeft -> moveFocus(ShelfDetailsDir.Left)
            navKey == Key.DirectionRight -> moveFocus(ShelfDetailsDir.Right)
            navKey == Key.DirectionUp -> moveFocus(ShelfDetailsDir.Up)
            navKey == Key.DirectionDown -> moveFocus(ShelfDetailsDir.Down)
            k == Key.LeftBracket -> changeSeason(-1)
            k == Key.RightBracket -> changeSeason(1)
            k == Key.I -> peekRowItem()
            else -> return false
        }
        return true
    }

    // A lambda kept current (not ::onKey): the Compose compiler can keep a first-composition reference to a local fun.
    val keyHandler by rememberUpdatedState<(KeyEvent) -> Boolean>({ event -> onKey(event) })

    // The root takes the keyboard on open, after the stream picker closes, and after an Info peek.
    val pickerClosed by StreamPickerController.closedCount.collectAsStateWithLifecycle()
    LaunchedEffect(pickerClosed, peek == null) {
        if (peek != null) return@LaunchedEffect
        delay(32)
        rootFocus.requestFocusLogged()
    }


    ProvideShelfPalette(shelfTheme, artAccent = artAccent.takeIf { extras.artAccent }) {
        val palette = LocalShelfPalette.current
        val ink = palette.ink
        val accent = palette.accentInk
        val onFilled = if (palette.backdropAlpha > 0f) Color(0xFF0D1417) else palette.page
        BoxWithConstraints(
            modifier
                .fillMaxSize()
                .background(palette.page)
                .keyLayer("ShelfDetails", active = peek == null) { rootFocus.requestFocusLogged() }
                .focusGroup()
                .focusRequester(rootFocus)
                .onPreviewKeyEvent { keyHandler(it) }
                // An Enter nothing used would be read by desktop Compose as "focus the first thing inside".
                .onKeyEvent { it.key == Key.Enter || it.key == Key.NumPadEnter }
                .focusable(),
        ) {
            val dy = maxHeight - 1080.dp
            fun y(v: Int): Dp = (v.dp + dy).coerceAtLeast(0.dp)

            if (showSnapshot && handoffSnapshot != null) {
                Image(
                    bitmap = handoffSnapshot,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // fork:shelf-details motion - the home's picture first; later pictures cross-fade as on the home.
            // Keyed by the picture alone: the home's card giving way to the record's must not fade the same picture.
            Crossfade(
                targetState = shownBackdrop,
                animationSpec = tween(900),
                modifier = Modifier.fillMaxSize(),
                label = "shelfDetailsArt",
            ) { backdrop ->
                // The home's decoded picture under this one's load, so the first frames are never empty (the flash).
                val underlay = handoffPainter?.takeIf { it.first == backdrop }?.second
                ShelfArt(artCard, backdrop, nowMinute, underlay = underlay)
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(
                        0f to scrimOf(palette, 0.86f),
                        0.32f to scrimOf(palette, 0.5f),
                        0.58f to scrimOf(palette, 0f),
                    ),
                ),
            )
            // fork:shelf-details legibility - deeper behind the story only when the art there is bright or busy.
            val storyBoost by rememberShelfStoryBoost(
                imageUrl = shownBackdrop ?: artCard?.posterUrl(),
                enabled = palette.backdropAlpha > 0f,
                viewWidth = maxWidth.value,
                viewHeight = maxHeight.value,
            )
            if (storyBoost > 0.01f) {
                Box(
                    Modifier
                        .padding(top = y(250))
                        .width(1240.dp)
                        .height(560.dp)
                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        .drawWithContent {
                            drawContent()
                            // Feathered top and bottom, so the deeper part never shows as a band.
                            drawRect(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.22f to Color.Black,
                                    0.78f to Color.Black,
                                    1f to Color.Transparent,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        }
                        .background(
                            Brush.horizontalGradient(
                                0f to scrimOf(palette, storyBoost),
                                0.62f to scrimOf(palette, storyBoost * 0.75f),
                                1f to scrimOf(palette, 0f),
                            ),
                        ),
                )
            }
            val bandHeader = y(730)
            val bandStart = (bandHeader - ShelfBand.FADE_DP.dp).coerceAtLeast(0.dp)
            val bandHeight = (maxHeight - bandStart).coerceAtLeast(1.dp)
            val bandFull = ((ShelfBand.FADE_DP - ShelfBand.FULL_ABOVE_DP).dp / bandHeight).coerceIn(0.05f, 1f)
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(bandHeight)
                    .background(
                        Brush.verticalGradient(
                            *ShelfBand.stops(bandFull).map { (at, a) -> at to scrimOf(palette, a) }.toTypedArray(),
                        ),
                    ),
            )
            val (crumbInk, clockInk) = rememberShelfTextInks(
                imageUrl = shownBackdrop ?: artCard?.posterUrl(),
                enabled = palette.backdropAlpha > 0f,
                light = ink,
                viewWidth = maxWidth.value,
                viewHeight = maxHeight.value,
                areas = ShelfTextAreas,
            ).map { it.value }

            // ---- Crumb: HOME / ROW / TITLE (/ S1 E3). ----
            val fromRow = ShelfHomeMemory.detailsFrom?.takeIf { it.first == type && it.second == id }?.third
            val crumb = ShelfDetailsRules.breadcrumb(
                rowTitle = fromRow,
                title = meta?.name.orEmpty(),
                focusedEpisode = shownEpisode?.let { ShelfDetailsRules.episodeCode(it.episode.season, it.episode.number) },
            )
            Row(
                modifier = Modifier.padding(start = 96.dp, top = 64.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // fork:shelf-details motion - the parts the home did not show (the title, an episode) fade in and out.
                val firstNew = ShelfDetailsMotion.firstNewCrumb(hasRow = !fromRow.isNullOrBlank())
                crumb.forEachIndexed { i, part ->
                    val fresh = Modifier.graphicsLayer { if (i >= firstNew) alpha = crumbIn.value * leave.value }
                    if (i > 0) Text("/", fontSize = 17.sp, color = accent, maxLines = 1, modifier = fresh)
                    Text(
                        part,
                        fontSize = 17.sp,
                        letterSpacing = 4.76.sp,
                        color = if (i == crumb.lastIndex) crumbInk else crumbInk.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = fresh.widthIn(max = 720.dp),
                    )
                }
            }
            ShelfClock(
                nowMinute = nowMinute,
                hourSize = 44,
                minuteSize = 34,
                color = clockInk,
                modifier = Modifier.align(Alignment.TopEnd).padding(end = 96.dp, top = 52.dp),
            )

            // ---- The hero lane. ----
            Column(
                Modifier
                    .padding(start = 96.dp, top = y(130))
                    .width(1100.dp),
            ) {
                // fork:shelf-details motion - measured where it is laid out (before the layer), drawn where the
                // home had it and glided up; with no hand-off it rises like the lines.
                ShelfTitleLogo(
                    logoCard,
                    modifier = Modifier
                        .onGloballyPositioned { coords -> logoTarget = coords.boundsInWindow().toMotionRect() }
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0f, 0f)
                            if (handoffLogo != null) {
                                val t = ShelfDetailsMotion.logoTransform(handoffLogo, logoTarget, glide.value)
                                if (t == null) {
                                    alpha = 0f
                                } else {
                                    alpha = 1f
                                    translationX = t.translationX
                                    translationY = t.translationY
                                    scaleX = t.scale
                                    scaleY = t.scale
                                }
                            } else {
                                alpha = logoRise.value * leave.value
                                translationY = ShelfDetailsMotion.riseOffset(logoRise.value).dp.toPx()
                            }
                        },
                )
                Spacer(Modifier.height(22.dp))
                if (meta == null) {
                    Text(
                        data.error?.takeIf { !data.loading }?.uppercase() ?: "LOADING",
                        fontSize = 19.sp,
                        letterSpacing = 4.56.sp,
                        color = ink.copy(alpha = 0.55f),
                        maxLines = 2,
                        modifier = Modifier.graphicsLayer { alpha = leave.value },
                    )
                } else {
                    val minutes = if (data.isSeries) null else data.runtimeMinutes
                    val heroShadow = if (palette.backdropAlpha > 0f) {
                        Shadow(color = Color.Black.copy(alpha = 0.6f), offset = Offset(0f, 1f), blurRadius = 14f)
                    } else {
                        null
                    }
                    Text(
                        ShelfInfoRules.credit(
                            people = meta.director.ifEmpty { meta.creator }.take(1),
                            year = ShelfInfoRules.year(meta.releaseInfo),
                            genres = meta.genres,
                            minutes = minutes,
                            age = meta.ageRating,
                        ),
                        fontSize = 19.sp,
                        letterSpacing = 4.56.sp,
                        color = ink.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = LocalTextStyle.current.copy(shadow = heroShadow),
                        modifier = riseLayer(lineRise[0]),
                    )
                    // A show's episode line: the one in focus, else the next-up one. Its place is kept for films.
                    val episodeLine = shownEpisode?.let { detailsEpisodeLine(it) } ?: data.primaryEpisodeLine.orEmpty()
                    Spacer(Modifier.height(12.dp))
                    Text(
                        episodeLine,
                        fontSize = 24.sp,
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = LocalTextStyle.current.copy(shadow = heroShadow),
                        modifier = riseLayer(lineRise[1]).height(30.dp),
                    )
                    Spacer(Modifier.height(14.dp))
                    val story = shownEpisode?.episode?.overview?.takeIf { it.isNotBlank() } ?: meta.description.orEmpty()
                    // fork:shelf-details legibility - a 760 measure inside the scrim, Regular, and a soft shadow on art.
                    Text(
                        story,
                        fontSize = 21.sp,
                        lineHeight = 32.sp,
                        fontWeight = FontWeight.Normal,
                        color = ink.copy(alpha = 0.95f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        style = LocalTextStyle.current.copy(shadow = heroShadow),
                        modifier = riseLayer(lineRise[2]).widthIn(max = ShelfStoryRules.MEASURE_DP.dp).height(96.dp),
                    )
                    Spacer(Modifier.height(24.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(48.dp), modifier = riseLayer(lineRise[3])) {
                        for (score in detailsScores(meta, data, shownEpisode, nowMinute)) {
                            ScoreCell(score, ink, 3.64.sp)
                        }
                    }
                    Spacer(Modifier.height(28.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = riseLayer(lineRise[4]).alpha(if (focus.zone == ShelfDetailsZone.Pills) 1f else 0.6f),
                    ) {
                        pills.forEachIndexed { i, pill ->
                            InfoPill(
                                label = pill.label,
                                play = pill.kind == ShelfDetailsPill.Play,
                                focused = focus.zone == ShelfDetailsZone.Pills && focus.pill == i,
                                ink = ink,
                                onFilled = onFilled,
                                onClick = {
                                    focus = focus.copy(zone = ShelfDetailsZone.Pills, pill = i)
                                    press(pill)
                                },
                            )
                        }
                    }
                }
            }

            // ---- The whole story (Up from the pills). ----
            if (focus.zone == ShelfDetailsZone.Story && meta != null) {
                val story = shownEpisode?.episode?.overview?.takeIf { it.isNotBlank() } ?: meta.description.orEmpty()
                Box(
                    Modifier
                        .padding(start = 72.dp, top = y(140))
                        .width(1140.dp)
                        .background(palette.panel)
                        .padding(horizontal = 24.dp, vertical = 28.dp),
                ) {
                    Text(
                        story,
                        fontSize = 22.sp,
                        lineHeight = 34.sp,
                        fontWeight = FontWeight.Light,
                        color = ink,
                        maxLines = 14,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // ---- The band. ----
            if (tabs.isNotEmpty()) {
                val bandFocused = focus.zone == ShelfDetailsZone.Tabs || focus.zone == ShelfDetailsZone.Row
                Column(
                    Modifier
                        .padding(top = bandHeader)
                        .fillMaxWidth()
                        .then(riseLayer(bandRise, ShelfDetailsMotion.BAND_RISE_DP)),
                ) {
                    ShelfDetailsTabHeader(
                        labels = tabs.map { ShelfDetailsRules.tabLabel(it, if (it == ShelfDetailsTab.Episodes) shownSeason else null) },
                        activeIndex = focus.tab.coerceIn(0, tabs.lastIndex),
                        counter = ShelfDetailsRules.counter(focus.item, rowSize(tab)),
                        focused = bandFocused,
                        ink = ink,
                        modifier = Modifier.padding(horizontal = 96.dp),
                    )
                    Spacer(Modifier.height(20.dp))
                    // Outside the row the band still marks its item (the next-up episode): the tab's underline shows where keys go.
                    val rowFocus = focus.item
                    fun click(i: Int) {
                        if (focus.zone == ShelfDetailsZone.Row && focus.item == i) {
                            openRowItem(i)
                        } else {
                            rowTouched = true
                            focus = focus.copy(zone = ShelfDetailsZone.Row, item = i)
                        }
                    }
                    val rowModifier = Modifier.padding(start = 96.dp, end = 96.dp).fillMaxWidth()
                    when (tab) {
                        ShelfDetailsTab.Episodes -> ShelfStillsRow(
                            tiles = episodes.map { ep ->
                                ShelfStillTile(
                                    imageUrl = ep.episode.thumbnail,
                                    caption = ShelfDetailsRules.tileCaption(ep.episode.number, ep.minutes, ep.watched),
                                    title = ep.episode.title,
                                    progress = ep.progress,
                                    watched = ep.watched,
                                )
                            },
                            focusedIndex = rowFocus,
                            onClick = { i -> click(i) },
                            modifier = rowModifier,
                            tileWidth = 288.dp,
                        )
                        ShelfDetailsTab.Cast -> ShelfCreditsRow(
                            people = credits,
                            focusedIndex = rowFocus,
                            onClick = { i -> click(i) },
                            modifier = rowModifier,
                        )
                        // Posters, not the home's logo row: TMDB's recommendations, same-cast and collection
                        // titles come without logos, and the logo row's name fallback filled the band (Nick, Nov 29).
                        ShelfDetailsTab.MoreLikeThis, ShelfDetailsTab.SameCast, ShelfDetailsTab.Collection -> ShelfPosterRow(
                            cards = titlesOf(tab).map { ShelfCard.Meta(it) },
                            focusedIndex = rowFocus,
                            onClickCard = { i -> click(i) },
                            modifier = Modifier
                                .padding(start = (96 - ShelfPosterRowRules.RING_ROOM).dp)
                                .fillMaxWidth()
                                .alpha(if (focus.zone == ShelfDetailsZone.Row) 1f else 0.7f),
                        )
                        ShelfDetailsTab.Trailers -> ShelfStillsRow(
                            tiles = trailers.map { (t, videoId) ->
                                ShelfStillTile(
                                    imageUrl = "https://img.youtube.com/vi/$videoId/hqdefault.jpg",
                                    caption = t.type.uppercase(),
                                    title = t.displayName ?: t.name,
                                    progress = 0f,
                                    watched = false,
                                )
                            },
                            focusedIndex = rowFocus,
                            onClick = { i -> click(i) },
                            modifier = rowModifier,
                            tileWidth = 288.dp,
                        )
                        ShelfDetailsTab.Details -> meta?.let { m ->
                            ShelfDetailsLedger(ShelfDetailsRules.ledger(m), Modifier.padding(horizontal = 96.dp))
                        }
                        null -> Unit
                    }
                }
            }

            peek?.let { preview ->
                ShelfInfoOverlay(
                    card = ShelfCard.Meta(preview),
                    rowTitle = tab?.let { ShelfDetailsRules.tabLabel(it, null) }.orEmpty(),
                    nowMinute = nowMinute,
                    actions = peekActions,
                    onDismiss = { peek = null },
                )
            }
        }
    }
}

/** "S1 E3 · PAST AND PRESENT · 12M LEFT", or "· 45M" for one not started. */
private fun detailsEpisodeLine(ep: ShelfDetailsEpisode): String {
    val base = ShelfInfoRules.episodeLine(ep.episode.season, ep.episode.number, ep.episode.title)
    val left = if (ep.state.partWatched && ep.state.durationMs > 0L) {
        ShelfTime.minutesLeft(ep.state.durationMs, ep.state.positionMs)
    } else {
        null
    }
    val tail = when {
        left != null -> "${ShelfTime.length(left).uppercase()} LEFT"
        else -> ep.minutes?.let { ShelfTime.length(it).uppercase() }
    }
    return listOfNotNull(base.takeIf { it.isNotEmpty() }, tail).joinToString(" · ")
}

/** IMDB, CRITICS, AUDIENCE, then ENDS or FINISH BY: the parts the record has. */
private fun detailsScores(
    meta: com.nuvio.app.features.details.MetaDetails,
    data: ShelfDetailsData,
    episode: ShelfDetailsEpisode?,
    nowMinute: Int,
): List<ShelfInfoScore> = buildList {
    ShelfInfoRules.imdb(null, meta)?.let { add(ShelfInfoScore("IMDB", it)) }
    fun external(source: String): Double? =
        meta.externalRatings.firstOrNull { it.source == source }?.value?.takeIf { it > 0.0 }
    external(MdbListMetadataService.PROVIDER_TOMATOES)?.let { add(ShelfInfoScore("CRITICS", ShelfInfoRules.percent(it))) }
    external(MdbListMetadataService.PROVIDER_AUDIENCE)?.let { add(ShelfInfoScore("AUDIENCE", ShelfInfoRules.percent(it))) }
    if (data.isSeries) {
        val ep = episode ?: data.startSeason?.let { s -> data.episodesBySeason[s]?.getOrNull(data.startEpisodeIndex) }
        if (ep != null) {
            val left = if (ep.state.partWatched && ep.state.durationMs > 0L) {
                ShelfTime.minutesLeft(ep.state.durationMs, ep.state.positionMs)
            } else {
                null
            }
            when {
                left != null -> add(ShelfInfoScore("FINISH BY", clockLabel(ShelfTime.endsAt(nowMinute, left))))
                else -> ep.minutes?.let { add(ShelfInfoScore("ENDS", clockLabel(ShelfTime.endsAt(nowMinute, it)))) }
            }
        }
    } else {
        val left = data.movieMinutesLeft
        val runtime = data.runtimeMinutes
        when {
            left != null -> add(ShelfInfoScore("FINISH BY", clockLabel(ShelfTime.endsAt(nowMinute, left))))
            runtime != null -> add(ShelfInfoScore("ENDS", clockLabel(ShelfTime.endsAt(nowMinute, runtime))))
            else -> Unit
        }
    }
}

/** How long the home's snapshot stays under the page's art (its own load has drawn well before this). */
private const val SNAPSHOT_HOLD_MS = 1500L
