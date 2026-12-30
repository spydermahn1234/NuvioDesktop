// FORK (Spyder): fork:the-show, not in UmbraProjects. See CLAUDE.md.
package com.nuvio.app.features.show

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.compose.asPainter
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.nuvio.app.core.prove.Prove
import com.nuvio.app.core.ui.KeptAliveLayer
import com.nuvio.app.core.ui.LocalScreenCovered
import com.nuvio.app.core.ui.StartupOverlayCoordinator
import com.nuvio.app.core.ui.TabBackHandler
import com.nuvio.app.core.ui.UiMotion
import com.nuvio.app.core.ui.keyLayer
import com.nuvio.app.core.ui.rememberChildLifecycleOwner
import com.nuvio.app.core.ui.requestFocusLogged
import com.nuvio.app.features.home.HomeRepository
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.fanart.FanartRules
import com.nuvio.app.features.home.fanart.FanartSettingsRepository
import com.nuvio.app.features.home.fanart.fanartFontFamily
import com.nuvio.app.features.home.shelves.ShelfBackdropGrids
import com.nuvio.app.features.home.shelves.ShelfToneArea
import com.nuvio.app.features.home.shelves.ShelfToneRules
import com.nuvio.app.features.iptv.IptvRepository
import com.nuvio.app.features.livescores.LiveScoreSettingsRepository
import com.nuvio.app.features.music.MusicPlayback
import com.nuvio.app.features.music.rememberMusicReducedMotion
import com.nuvio.app.features.remote.RemotePadDo
import com.nuvio.app.features.remote.RemotePadMirror
import com.nuvio.app.features.remote.RemotePadScreen
import com.nuvio.app.features.settings.ApiKeysOnboardingController
import com.nuvio.app.features.setup.NewInstallDefaults
import com.nuvio.app.features.tonight.TonightClock
import com.nuvio.app.features.tonight.TonightKey
import com.nuvio.app.features.tonight.TonightSettingsRepository
import com.nuvio.app.features.tonight.tonightKeysWithHold
import com.nuvio.app.features.tonight.wheelSteps
import com.nuvio.app.isDesktop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.playfair_extrabold
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.decodeToImageBitmap

/** The show over Home, with the app's own titles, pictures and settings. Nothing at all while it is closed. */
@Composable
internal fun ShowHost(
    modifier: Modifier = Modifier,
    desk: ShowDesk = Show.desk,
    hands: ShowHands = Show.hands,
    beat: () -> Float = ShowTrailerSound::beat,
    clock: () -> Long = Show.clock,
) {
    if (!desk.open) return
    val covered = LocalScreenCovered.current
    val context = LocalPlatformContext.current
    val home by HomeRepository.uiState.collectAsStateWithLifecycle()
    val all = remember(home) { (home.heroItems + home.sections.flatMap { it.items }).distinctBy { it.id } }
    // Once chosen they stay: a row that arrives late must not change the picture of a page.
    val films = remember { titles(all, FILMS, false) }
    val series = remember { titles(all, SERIES, true) }
    val pictures = remember { mutableStateMapOf<String, ShowPicture>() }
    LaunchedEffect(Unit) { for (name in BUNDLED) bundled(name)?.let { pictures[name] = it } }
    LaunchedEffect(Unit) { for (t in films.zip(series).flatMap { listOf(it.first, it.second) } + films.drop(series.size) + series.drop(films.size)) if (t.art !in pictures) web(context, t.art)?.let { pictures[t.art] = it } }
    var minute by remember { mutableLongStateOf(TonightClock.now().minuteOfDay.toLong()) }
    LaunchedEffect(Unit) { while (true) { delay(5_000); minute = TonightClock.now().minuteOfDay.toLong() } }
    val tonight by TonightSettingsRepository.state.collectAsStateWithLifecycle()
    val look by FanartSettingsRepository.state.collectAsStateWithLifecycle()
    val scores by LiveScoreSettingsRepository.state.collectAsStateWithLifecycle()
    val channels = remember { IptvRepository.channelsLoaded }
    // It is not left running behind another page.
    LaunchedEffect(covered) { if (covered) desk.interruptTrailer() }
    DisposableEffect(desk) { onDispose { desk.interruptTrailer() } }
    ShowScreen(
        desk, hands, { ShowSee(pictures, films, series, channels, tonight.bedMinuteOfDay, scores.favourites.isNotEmpty(), minute.toInt(), look.brightness) },
        beat, clock, calm = rememberMusicReducedMotion(), covered = covered, modifier = modifier, colourSelection = look.accent,
    )
}

private val FILMS = setOf("movie", "film")
private val SERIES = setOf("series", "tv", "show")
private fun titles(all: List<MetaPreview>, types: Set<String>, series: Boolean) = all.filter { it.type.lowercase() in types && !it.banner.isNullOrBlank() && it.name.length <= 34 }.take(6).map { ShowTitle(it.name, it.banner!!, series) }

internal val BUNDLED = listOf("ferry", "harbour", "north", "pines", "signal").flatMap { listOf("show/$it-back", "show/$it-front") } + listOf("matchday/stadium", "matchday/duel", "morning/seats")

internal suspend fun bundled(name: String): ShowPicture? = quietly {
    withContext(Dispatchers.Default) { ShowPicture(BitmapPainter(Res.readBytes("files/$name.${if (name.endsWith("-front")) "webp" else "jpg"}").decodeToImageBitmap())) }
}

private val WORDS = ShelfToneArea(0.05f, 0.3f, 0.62f, 0.95f, 0f)

private suspend fun web(context: PlatformContext, url: String): ShowPicture? = quietly {
    val image = withContext(Dispatchers.Default) { (SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(url).size(1920, 1080).build()) as? SuccessResult)?.image } ?: return@quietly null
    val level = ShelfBackdropGrids.load(context, url)?.let { ShelfToneRules.level(it, WORDS, 1920f, 1080f) }
    ShowPicture(image.asPainter(context), 1f - FanartRules.brightness(level, 100))
}

private suspend fun <T> quietly(what: suspend () -> T?): T? = try { what() } catch (cancelled: CancellationException) { throw cancelled } catch (error: Throwable) { null }

/** fork:the-show - one canvas, drawn from the clock, and the one root that owns every key. */
@Composable
internal fun ShowScreen(desk: ShowDesk, hands: ShowHands, see: () -> ShowSee, beat: () -> Float, clock: () -> Long, calm: Boolean, covered: Boolean, modifier: Modifier = Modifier, colourSelection: String? = null) {
    val inter = fanartFontFamily()
    val serif = FontFamily(Font(Res.font.playfair_extrabold, Black))
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val seen by rememberUpdatedState(see)
    val pen = remember(inter, serif) { ShowPen(measurer, inter, serif) }
    pen.calm = calm
    val draw = remember(pen) { ShowDraw(pen, desk, hands, { seen() }, beat) }
    var now by remember { mutableLongStateOf(clock()) }
    val trailerEnd = remember(desk.pages) { ShowCuts(desk.pages.count { it is ShowPage.Scene }).end }
    // Only the static colour picker can sleep. All scenes, sound-synchronised cuts and
    // transitions retain the original display-rate clock. The picker wakes on a new
    // selection, page, transition, open or uncover, without a timer or background poll.
    LaunchedEffect(covered, calm, desk.turn, desk.page, desk.way, desk.colourRevision, colourSelection) {
        if (covered) return@LaunchedEffect
        draw.wakeColour()
        do {
            withFrameNanos { }
            now = clock()
            desk.tick(now)
            UiMotion.markBusy(120)
            if (desk.page == ShowPage.Trailer && desk.way == null && beat() >= trailerEnd) desk.trailerOver()
        } while (desk.open && (!ShowFramePolicy.isColour(desk.page) || !draw.idleColour(desk.page, desk.way != null, hands.accent())))
    }
    // The ways through the letters are looked for before they are needed.
    LaunchedEffect(pen, desk.turn) { withContext(Dispatchers.Default) { runCatching { pen.warm("Nuvio", false); desk.pages.forEach { p -> (p as? ShowPage.Scene)?.let { pen.warm(it.item.label, it.item.serif) } } } } }

    val root = remember { FocusRequester() }
    val live = !desk.leaving
    TabBackHandler(enabled = live && !covered) { desk.key(TonightKey.Back) }
    val page = desk.page
    val words = desk.words(page)
    val rows = desk.rows(page)
    val places = if ((page as? ShowPage.Setup)?.step == ShowStep.Places) hands.places() else emptyList()
    val focus = when {
        rows.isNotEmpty() && desk.word < 0 -> rows.getOrNull(desk.row)?.let { "${it.label}, ${it.value}" }
        desk.row < places.size -> places[desk.row].let { "${it.label}, ${if (it.on) "on" else "off"}" }
        else -> words.getOrNull(desk.word)
    }.orEmpty()
    if (live && !covered && page != null) RemotePadMirror(
        RemotePadScreen(place = "show", heading = if (page is ShowPage.Setup) "First setup" else "New in Nuvio", title = desk.title(), row = focus, left = if (words.size > 1) "before" else null, right = if (words.size > 1) "next" else null, key = focus.substringBefore(',').ifEmpty { "Skip" }),
    ) { act ->
        desk.key(when (act) { RemotePadDo.Up -> TonightKey.Up; RemotePadDo.Down -> TonightKey.Down; RemotePadDo.Left -> TonightKey.Left; RemotePadDo.Right -> TonightKey.Right; RemotePadDo.Ok, RemotePadDo.Hold, RemotePadDo.Go -> TonightKey.Ok; RemotePadDo.Wake -> return@RemotePadMirror })
    }
    fun step(dir: Int) {
        val across = (page as? ShowPage.Setup)?.step.let { it != ShowStep.Links && it != ShowStep.Film && it != ShowStep.Evening }
        desk.key(if (across) { if (dir > 0) TonightKey.Right else TonightKey.Left } else if (dir > 0) TonightKey.Down else TonightKey.Up)
    }
    val spoken = buildString { append(desk.title()); (page as? ShowPage.Scene)?.let { append(". ${it.item.lines.joinToString(" ")}") }; if (focus.isNotEmpty()) append(". $focus") }
    Box(
        modifier.fillMaxSize().semantics { contentDescription = spoken; liveRegion = LiveRegionMode.Polite }
            .keyLayer("Show", active = live) { root.requestFocusLogged() }.focusRequester(root).focusable(enabled = live)
            .then(
                if (!live) Modifier else Modifier.wheelSteps(::step).tonightKeysWithHold(onHoldOk = { desk.key(TonightKey.Ok) }) { desk.key(it); true }
                    .pointerInput(desk) {
                        detectTapGestures { at ->
                            val hit = pen.hits.lastOrNull { it.first.contains(Offset((at.x - pen.left) / pen.unit, at.y / pen.unit)) }
                            when {
                                hit == null -> if (desk.page == ShowPage.Trailer || desk.way != null) desk.key(TonightKey.Ok)
                                hit.second -> desk.tapWord(hit.third)
                                else -> desk.tapRow(hit.third)
                            }
                        }
                    },
            ),
    ) {
        Canvas(Modifier.fillMaxSize()) { draw.frame(this, now) }
    }
    if (live) LaunchedEffect(desk.turn, covered) { if (!covered) { withFrameNanos { }; root.requestFocusLogged() } }
}

/** [home] with the show over it. Home stays alive: it is not drawn while it cannot be seen, and has no keys until the show leaves. */
@Composable
internal fun ShowOverHome(modifier: Modifier = Modifier, home: @Composable () -> Unit) {
    val desk = Show.desk
    val seen = !rememberShowHides()
    Box(modifier) {
        KeptAliveLayer(seen, rememberChildLifecycleOwner(seen)) {
            CompositionLocalProvider(LocalScreenCovered provides (LocalScreenCovered.current || desk.open && !desk.leaving), content = home)
        }
        ShowHost()
    }
}

/** True while Home cannot be seen for the show. */
@Composable
private fun rememberShowHides(): Boolean = remember { derivedStateOf { Show.desk.let { it.open && !it.leaving && it.way?.from.let { f -> f != null || it.way == null } } } }.value

private val startup = ShowStartup()

/**
 * Once after the start: a new installation gets its defaults and, unless its user knows Nuvio already, the first setup. Nothing else starts by itself:
 * new features only have their word on the Home line. [onShowHome] brings Home forward each time the show opens.
 */
@Composable
internal fun ShowStart(onShowHome: () -> Unit) {
    if (!isDesktop) return
    val desk = Show.desk
    val home by rememberUpdatedState(onShowHome)
    LaunchedEffect(Unit) {
        startup.run(
            defaults = NewInstallDefaults::applyIfNeeded,
            fresh = { Show.hands.facts().fresh },
            skipSeasoned = {
                desk.skipSetupOfPro().also { skipped ->
                    if (skipped) { Prove.saw("show.setup", "left out"); Show.refresh() }
                }
            },
            pause = { delay(500) },
            open = { if (!desk.open) Show.openSetup() },
        )
    }
    val open = desk.open
    LaunchedEffect(desk.turn) { if (desk.turn > 0) home() }
    LaunchedEffect(open) {
        StartupOverlayCoordinator.setWantsToShow(StartupOverlayCoordinator.Overlay.SetupWizard, open)
        // The keys have their line in the setup.
        if (open && desk.pages.any { it is ShowPage.Setup }) ApiKeysOnboardingController.dismissUntilRestart()
    }
    DisposableEffect(open) {
        if (open) MusicPlayback.fanartPages.value++
        onDispose { if (open) MusicPlayback.fanartPages.value-- }
    }
}
