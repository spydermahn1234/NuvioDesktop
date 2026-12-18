package com.nuvio.app.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.HomeStyle
import com.nuvio.app.features.home.shelves.ShelfClock
import com.nuvio.app.features.tonight.TonightClock
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

// fork:home-style settings - Settings in the home screen's look (mockup "Nuvio home-style screens", board
// "Settings B · Menu screen first", Dec 17 2026). Shown when the Shelf home is on. Settings opens on a menu
// screen with every category under its group heading; a category opens full width with no sidebar, and Back
// returns to the menu screen. The favourites and recent searches panel is not shown in this look.

/** True on the Settings pages drawn in the home look: the shared rows, switches and menus read it. */
internal val LocalSettingsHomeStyle = staticCompositionLocalOf { false }

/** The shape of a settings control (On/Off pair, button, dropdown): square in the home look, glass elsewhere. */
@Composable
internal fun settingsControlShape(): Shape =
    if (LocalSettingsHomeStyle.current) RectangleShape else SettingsSectionGlassShape

/** The page's side margin in the home look, as on the home screen. */
internal val HomeSettingsSideMargin = 96.dp

/** The widest a page's rows run in the home look, so a switch does not end up a whole TV away from its name. */
internal val HomeSettingsPageMaxWidth = 1280.dp

/** The home look's page background: true black at the left, lifting a little to the right. */
// Plain black, as Search, Library and What to watch: a side-to-side shade made the page lopsided (Nick, Dec 17).
internal val HomeSettingsBackground = androidx.compose.ui.graphics.SolidColor(Color.Black)

/** One group on the menu screen: its heading and its categories, in the sidebar's order. */
internal data class HomeSettingsGroup<T>(val group: DesktopSettingsGroup, val items: List<T>)

internal object HomeSettingsRules {
    /**
     * The menu screen's groups: each group once, in the order its first category appears, with its categories in
     * the shown order. The sidebar can be reordered so that a group is split up; the menu screen still shows one
     * column per group rather than repeating a heading.
     */
    fun <T> groups(items: List<T>, groupOf: (T) -> DesktopSettingsGroup): List<HomeSettingsGroup<T>> {
        val byGroup = LinkedHashMap<DesktopSettingsGroup, MutableList<T>>()
        items.forEach { byGroup.getOrPut(groupOf(it)) { mutableListOf() } += it }
        return byGroup.map { (group, list) -> HomeSettingsGroup(group, list) }
    }

    /** The breadcrumb's words: SETTINGS, then the category's name on a page. */
    fun crumbs(pageTitle: String?): List<String> =
        listOfNotNull("SETTINGS", pageTitle?.takeIf { it.isNotBlank() }?.uppercase())

    /** How many columns the menu screen uses for [groupCount] groups: four at most, as in the mockup. */
    fun columns(groupCount: Int): Int = groupCount.coerceIn(1, 4)

    /**
     * The groups stacked into [columns] columns of about equal height, so no corner of the screen is left empty
     * (Nick, Dec 17): each group, in order, goes under the shortest column so far (counting its heading as a row).
     * Returns the group indices per column, each column in reading order.
     */
    fun stack(groupSizes: List<Int>, columns: Int): List<List<Int>> {
        val count = columns.coerceIn(1, maxOf(1, groupSizes.size))
        val heights = IntArray(count)
        val out = List(count) { mutableListOf<Int>() }
        groupSizes.forEachIndexed { index, size ->
            val target = if (index < count) index else heights.indices.minBy { heights[it] }
            out[target] += index
            heights[target] += size + 2
        }
        return out
    }
}

@Composable
private fun HomeCaps(text: String, color: Color, size: TextUnit, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        fontSize = size,
        letterSpacing = HomeStyle.CapsSpacing,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun rememberSettingsNowMinute(): Int {
    var nowMinute by remember { mutableIntStateOf(TonightClock.now().minuteOfDay) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000)
            nowMinute = TonightClock.now().minuteOfDay
        }
    }
    return nowMinute
}

/** The top of every Settings screen in the home look: the breadcrumb, the search box and the clock. */
@Composable
internal fun HomeSettingsHeader(
    pageTitle: String?,
    search: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onMenu: (() -> Unit)? = null,
    pageLine: String? = null,
) {
    // fork:home-style frame - the shared header: crumbs, clock and search on one row, then the title in the same
    // place as on every other home-look screen. On the menu screen the title is the category under the highlight.
    com.nuvio.app.core.ui.HomeFrameHeader(
        crumbs = HomeSettingsRules.crumbs(pageTitle),
        title = pageTitle ?: HomeSettingsMenuLit.label.ifBlank { "Settings" },
        line = if (pageTitle == null) "Choose what to change" else pageLine,
        beside = { Box(modifier = Modifier.width(300.dp)) { search() } },
        modifier = modifier,
        onCrumb = { index -> if (index == 0) onMenu?.invoke() },
    )
}

/** The category the menu screen's highlight is on, for the header's title. */
internal object HomeSettingsMenuLit {
    var label by androidx.compose.runtime.mutableStateOf("")
}

/** The hint line at the foot of the settings screens. */
@Composable
internal fun HomeSettingsHintLine(onMenu: Boolean, modifier: Modifier = Modifier) {
    com.nuvio.app.core.ui.HomeHintLine(
        hints = if (onMenu) {
            listOf("Arrows Choose", "OK Open", "Back Home")
        } else {
            listOf("Arrows Choose", "OK Change", "Back The menu")
        },
        modifier = modifier,
    )
}

/** A page's title in the home look: large and light, as the mockup's page title. */
@Composable
internal fun HomeSettingsPageTitle(title: String) {
    Text(
        text = title,
        fontSize = 64.sp,
        fontWeight = FontWeight.Light,
        letterSpacing = (-0.02).em,
        color = HomeStyle.Ink,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
    )
}

/**
 * The menu screen: a large title naming the category the highlight is on, then one column block per group with
 * its categories as plain words. OK opens a category. [current] gets the keyboard entry point, so the arrows start
 * from the category last opened.
 */
@Composable
internal fun HomeSettingsMenu(
    items: List<DesktopSettingsSidebarItem>,
    current: SettingsPage?,
    onOpen: (SettingsPage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val groups = remember(items) { HomeSettingsRules.groups(items) { it.group } }
    val flat = remember(groups) { groups.flatMap { it.items } }
    val entryPage = current?.takeIf { page -> flat.any { it.page == page } } ?: flat.firstOrNull()?.page
    // One highlight only (Nick, Dec 17: the keys and the mouse each lit a row, and the title named a third): the row
    // the keys or the mouse reached last. The title always names that row.
    var litPage by remember(entryPage) { mutableStateOf(entryPage) }
    Column(modifier = modifier.fillMaxWidth()) {
        // The highlighted category is the header's title (HomeSettingsHeader), not a second title here.
        val litLabel = flat.firstOrNull { it.page == litPage }?.label.orEmpty()
        androidx.compose.runtime.SideEffect { HomeSettingsMenuLit.label = litLabel }
        val columns = HomeSettingsRules.columns(groups.size)
        val stacks = remember(groups, columns) { HomeSettingsRules.stack(groups.map { it.items.size }, columns) }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(56.dp),
        ) {
            stacks.forEach { stack ->
                Column(modifier = Modifier.weight(1f)) {
                    stack.forEach { index ->
                        val group = groups[index]
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 40.dp)
                                .drawBehind {
                                    drawRect(HomeStyle.Rule, size = Size(size.width, 1.dp.toPx()))
                                }
                                .padding(top = 14.dp),
                        ) {
                            HomeCaps(stringResource(group.group.labelRes), HomeStyle.Dim, 12.sp)
                            Spacer(Modifier.height(10.dp))
                            group.items.forEach { item ->
                                HomeSettingsMenuEntry(
                                    label = item.label,
                                    lit = item.page == litPage,
                                    isEntry = item.page == entryPage,
                                    onLit = { litPage = item.page },
                                    onClick = { onOpen(item.page) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeSettingsMenuEntry(
    label: String,
    lit: Boolean,
    isEntry: Boolean,
    onLit: () -> Unit,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    LaunchedEffect(focused) { if (focused) onLit() }
    LaunchedEffect(hovered) { if (hovered) onLit() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .then(if (isEntry) Modifier.focusRequester(SettingsKeyboard.entry) else Modifier)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .background(if (lit) HomeStyle.Focus else Color.Transparent),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(26.dp)
                .background(if (lit) HomeStyle.Ink else Color.Transparent),
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            fontSize = 24.sp,
            fontWeight = if (lit) FontWeight.Normal else FontWeight.Light,
            color = if (lit) HomeStyle.Ink else HomeStyle.Dim,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The keys hint along the bottom of the home look. */
@Composable
internal fun HomeSettingsHints(onMenu: Boolean, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(48.dp)) {
        HomeCaps(if (onMenu) "OK  OPEN" else "OK  CHANGE", HomeStyle.Dim, 13.sp)
        HomeCaps(if (onMenu) "BACK  HOME" else "BACK  SETTINGS", HomeStyle.Dim, 13.sp)
    }
}

/** The keyboard highlight on a row in the home look: a white edge at the left and a faint wash. */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHomeSettingsRowHighlight(
    rect: androidx.compose.ui.geometry.Rect,
) {
    drawRect(HomeStyle.Focus.copy(alpha = 0.06f), topLeft = rect.topLeft, size = rect.size)
    drawRect(HomeStyle.Ink, topLeft = rect.topLeft, size = Size(3.dp.toPx(), rect.height))
}

/** A section heading in the home look: small, spaced capitals, dimmed. */
internal fun homeSettingsHeadingStyle(): androidx.compose.ui.text.TextStyle =
    androidx.compose.ui.text.TextStyle(
        fontSize = 13.sp,
        letterSpacing = 0.32.em,
        fontWeight = FontWeight.Medium,
    )

/** The selected half of an On/Off pair in the home look: a soft white wash with a white line under it. */
internal fun Modifier.homeSegmentSelected(): Modifier = this
    .background(Color.White.copy(alpha = 0.12f))
    .drawBehind {
        val line = 2.dp.toPx()
        drawRect(Color.White, topLeft = Offset(0f, size.height - line), size = Size(size.width, line))
    }
