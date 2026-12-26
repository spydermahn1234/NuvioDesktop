// fork:byte - all navigation uses What to watch's existing keys, fan-art stage and remote mirror.
package com.nuvio.app.features.tonight

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.home.fanart.*
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.remote.*

@Composable
internal fun ByteNuvioScreen(
    clock: TonightClock, titles: List<TonightTitle>, play: (TonightTitle) -> Unit,
    details: (TonightTitle) -> Unit, close: () -> Unit, back: () -> Unit
) {
    val raw by ByteNuvio.state.collectAsState()
    val profile by ProfileRepository.state.collectAsState()
    val view = raw.takeIf {
        it.profile == profile.activeProfile?.profileIndex &&
            (it.identity.isEmpty() || it.identity == profile.activeProfile?.id) &&
            ProfileRepository.activeProfileId == it.profile
    } ?: ByteView(status = raw.status)
    val enabled = ByteOption.enabled in view.options
    val sections = ByteSection.entries
    var tab by remember(view.profile, view.identity, view.target) { mutableIntStateOf(if (enabled) 0 else sections.size) }
    val section = sections.getOrNull(tab)
    val settings = section == null
    val pages = view.pages.filter { it.section == section && (it.date.isEmpty() || it.date == clock.isoDate) }
    val options = if (enabled) ByteOption.entries.toList() else listOf(ByteOption.enabled)
    val choices = options.map { it.label } + if (enabled) listOf("Sync now", "Share snapshot") else emptyList()
    val size = if (settings) choices.size else pages.size
    var index by remember(tab, size) { mutableIntStateOf(0) }
    val item = pages.getOrNull(index)
    val title = item?.let { p -> titles.firstOrNull { p.matches(it) } ?: p.fallback() }
    val spoiler = section == ByteSection.credits || section == ByteSection.trivia ||
        section == ByteSection.characters || section == ByteSection.recap
    var shown by remember(tab, item) { mutableStateOf(false) }
    var message by remember(tab, index, item) { mutableStateOf("") }
    var confirm by remember(tab, index, view.options) { mutableStateOf(false) }
    val hidden = spoiler && !shown
    val discovery = section == ByteSection.discovery && item != null
    val currentVote = view.feedback.firstOrNull { rating -> item?.let(rating::matches) == true }?.vote
    var pickMenu by remember(view.target, tab, item) { mutableStateOf(false) }
    var actionIndex by remember(view.target, tab, item) { mutableIntStateOf(0) }
    val pickActions = listOf("Play", "Like", "Not for me", "Clear vote")
    fun openMenu() {
        actionIndex = 0
        message = ""
        pickMenu = true
    }
    fun pickAction(action: Int) {
        val page = item ?: return
        if (action == 0) {
            pickMenu = false
            if (title == null) message = "No matching source in What to watch"
            else if (page.episode.isNotEmpty() && title.nextEpisodeLabel != page.episode) details(title)
            else play(title)
            return
        }
        if (view.busy || !ByteNuvio.rate(view.target, page, when (action) {
                1 -> ByteVote.like
                2 -> ByteVote.not_for_me
                else -> null
            })) {
            message = "Still syncing; try again"
        } else {
            message = ""
            pickMenu = false
        }
    }
    fun move(delta: Int) {
        if (pickMenu) actionIndex = FanartRules.wrap(actionIndex + delta, pickActions.size)
        else if (size > 0) index = FanartRules.wrap(index + delta, size)
        confirm = false
    }
    fun change(delta: Int) {
        if (pickMenu) actionIndex = FanartRules.wrap(actionIndex + delta, pickActions.size)
        else if (enabled) tab = FanartRules.wrap(tab + delta, sections.size + 1)
        confirm = false
    }
    fun ok() {
        when {
            settings -> {
                if (view.busy) return
                if (index == options.size) ByteNuvio.sync(false)
                else if (!confirm) confirm = true
                else {
                    confirm = false
                    if (index < options.size) ByteNuvio.toggle(options[index]) else ByteNuvio.sync(true)
                }
            }
            item == null -> tab = sections.size
            hidden -> shown = true
            discovery -> if (pickMenu) pickAction(actionIndex) else openMenu()
            item.type == "live" -> if (ByteNuvio.tune(item)) close() else message = "Programme unavailable or not on air"
            title == null -> message = "No matching source in What to watch"
            item.episode.isNotEmpty() && title.nextEpisodeLabel != item.episode -> details(title)
            else -> play(title)
        }
    }
    val handle: (TonightKey) -> Boolean = { key ->
        when (key) {
            TonightKey.Left -> change(-1)
            TonightKey.Right -> change(1)
            TonightKey.Up -> move(-1)
            TonightKey.Down -> move(1)
            TonightKey.Ok -> ok()
            TonightKey.Back -> when {
                pickMenu -> { pickMenu = false; message = "" }
                confirm -> confirm = false
                shown -> shown = false
                else -> back()
            }
        }
        true
    }
    val status = if (view.busy) "Syncing…" else view.status
    val name = section?.label ?: "Settings"
    val focus = rememberScreenFocus(Unit)
    MirrorOnPhone(RemoteTonightScreen(
        view = RemoteTonightScreen.OTHER, mode = "Byte · $name",
        prompt = item?.title ?: if (settings) choices[index] else "No guide yet",
        extra = if (settings) status else if (hidden) "Spoilers hidden" else if (pickMenu) pickActions[actionIndex] else item?.text,
    )) { action, _ ->
        // Pairing and sharing changes require confirmation on the TV.
        settings && action in listOf(RemoteTonightAction.Ok, RemoteTonightAction.Play)
    }
    TonightArt(title, emptyList(), bright = if (settings || title == null) 0f else 0.32f)
    TonightPane(focus, Modifier.tonightKeysWithHold(onHoldOk = {
        if (title != null && !pickMenu) details(title)
    }, handle = handle)) {
        val height = LocalTonightStage.current.height
        TonightCrumbs(listOf("Byte", name, status))
        if (settings) {
            Column(Modifier.offset(80.dp, 172.dp).width(850.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                choices.forEachIndexed { i, label ->
                    Row(Modifier.height(65.dp).fillMaxWidth().pointerInput(i, index, confirm, view) {
                        detectTapGestures { if (index == i) ok() else index = i }
                    }, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        FanartText(label, if (i == index) 46 else 38, if (i == index) FontWeight.Black else FontWeight.Light, FanartInk.Light)
                        if (i < options.size) {
                            FanartText("/", 40, FontWeight.Bold, FanartInk.Accent)
                            FanartText(if (options[i] in view.options) "On" else "Off", 40, FontWeight.Light, FanartInk.Light)
                        }
                    }
                }
            }
            Column(Modifier.offset(960.dp, 200.dp).width(830.dp), verticalArrangement = Arrangement.spacedBy(25.dp)) {
                val help = options.getOrNull(index)?.help ?: if (index == options.size)
                    "Check for new guides and requests now." else "Post only the selected sharing categories to the private issue now."
                FanartText(if (confirm) "Press OK again" else choices[index], 63, FontWeight.Black, FanartInk.Light)
                FanartText(help, 40, FontWeight.Light, FanartInk.Light, maxLines = 5)
                FanartText("Only enable sharing on your own profile. Comments remain in GitHub history.", 34, FontWeight.Light, FanartInk.Light, maxLines = 4)
                FanartText(if (confirm) "Back cancels" else "Up and down to choose", 34, FontWeight.SemiBold, FanartInk.Accent)
            }
        } else {
            val caption = listOfNotNull(item?.at?.ifEmpty { null }, item?.episode?.ifEmpty { null },
                item?.channel?.ifEmpty { null }, item?.minutes?.takeIf { it > 0 }?.let { "$it mins" },
                currentVote?.label?.takeIf { discovery }?.let { "Your vote: $it" },
                if (size > 0) "${index + 1} of $size" else null).joinToString("  /  ")
            Column(Modifier.offset(70.dp, 210.dp).width(1620.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                FanartText(caption, 38, FontWeight.SemiBold, FanartInk.Light, shadow = true)
                FanartText(item?.title ?: "Nothing here yet", if ((item?.title?.length ?: 0) > 28) 66 else 94,
                    FontWeight.Black, FanartInk.Light, shadow = true, maxLines = 2)
                FanartText(when {
                    item == null -> "Open Settings to sync or share a snapshot with Byte."
                    hidden -> "May contain spoilers. Press OK to reveal."
                    else -> item.text
                }, if (discovery) 36 else 40, FontWeight.Light, FanartInk.Light, Modifier.width(1480.dp), shadow = true,
                    maxLines = if (discovery) 5 else 6)
                if (discovery) {
                    FanartText(if (ByteOption.feedback in view.options)
                        "Votes are included in your next shared snapshot."
                        else "Votes stay on this PC. Turn on Share feedback to send them.",
                        30, FontWeight.Light, FanartInk.Light, shadow = true, maxLines = 2)
                }
                if (item != null && item.tension.size > 1 && !hidden) {
                    val pink = FanartInk.Accent
                    Canvas(Modifier.size(1420.dp, 82.dp)) {
                        fun point(i: Int) = Offset(this.size.width * i / item.tension.lastIndex, this.size.height * (1f - item.tension[i] / 100f))
                        for (i in 1..item.tension.lastIndex) drawLine(pink, point(i - 1), point(i), 4f)
                    }
                }
            }
            val action = when {
                message.isNotEmpty() -> message
                item == null -> "OK opens settings"
                hidden -> "OK to reveal"
                item.type == "live" -> "OK to tune in"
                discovery -> "OK for actions   /   Hold for details"
                title == null -> "Guide only"
                item.episode.isNotEmpty() && title.nextEpisodeLabel != item.episode -> "OK to choose episode"
                else -> "OK to play   /   Hold for details"
            }
            if (pickMenu && discovery) {
                Column(Modifier.offset(70.dp, height - 275.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FanartText(message.ifEmpty { "Choose an action · OK confirms · Back cancels" },
                        30, FontWeight.SemiBold, FanartInk.Light, shadow = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(34.dp)) {
                        pickActions.forEachIndexed { i, label ->
                            FanartText(label, 36, if (i == actionIndex) FontWeight.Black else FontWeight.Light,
                                if (i == actionIndex) FanartInk.Accent else FanartInk.Light,
                                Modifier.pointerInput(i, item, view, actionIndex) {
                                    detectTapGestures {
                                        if (actionIndex == i) pickAction(i) else actionIndex = i
                                    }
                                }, shadow = true)
                        }
                    }
                }
            } else Row(Modifier.offset(70.dp, height - 240.dp), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                FanartText(action, 36, FontWeight.SemiBold, FanartInk.Light,
                    Modifier.pointerInput(action, item, view) { detectTapGestures { ok() } })
                if (size > 1) for (step in listOf(-1, 1)) {
                    FanartText(if (step < 0) "Previous" else "Next", 36, FontWeight.Light, FanartInk.Light,
                        Modifier.pointerInput(step, item) { detectTapGestures { move(step) } })
                }
            }
        }
        if (enabled) FanartWordLine(
            sections.map { it.label } + "Settings", rememberFanartPosition(tab, Unit),
            onWord = { pickMenu = false; tab = it }, modifier = Modifier.offset(y = height - 145.dp).size(1920.dp, 145.dp),
            thinSize = 29, heavySize = 45
        )
    }
}
