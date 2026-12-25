package com.nuvio.app.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.HomeStyle
import com.nuvio.app.features.tonight.TonightClock
import kotlinx.coroutines.delay

// fork:home-style settings - Settings in the home screen's look (mockup "Nuvio home-style screens", board
// "Settings B · Menu screen first", Dec 17 2026). Shown when the Shelf home is on. Settings opens on a menu
// screen with every category under its group heading; a category opens full width with no sidebar, and Back
// returns to the menu screen. The favourites and recent searches panel is not shown in this look.

/** The shape of a settings control (On/Off pair, button, dropdown): square. */
internal fun settingsControlShape(): Shape = RectangleShape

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

/** The selected half of an On/Off pair in the home look: a soft white wash with a white line under it. */
internal fun Modifier.homeSegmentSelected(): Modifier = this
    .background(Color.White.copy(alpha = 0.12f))
    .drawBehind {
        val line = 2.dp.toPx()
        drawRect(Color.White, topLeft = Offset(0f, size.height - line), size = Size(size.width, line))
    }
