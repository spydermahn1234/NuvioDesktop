package com.nuvio.app.features.home.fanart

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.home.shelves.ShelfHomeStorage
import com.nuvio.app.features.tonight.clockLabel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.inter_black
import nuvio.composeapp.generated.resources.inter_bold
import nuvio.composeapp.generated.resources.inter_extrabold
import nuvio.composeapp.generated.resources.inter_extralight
import nuvio.composeapp.generated.resources.inter_light
import nuvio.composeapp.generated.resources.inter_medium
import nuvio.composeapp.generated.resources.inter_regular
import nuvio.composeapp.generated.resources.inter_semibold
import org.jetbrains.compose.resources.Font

/*
 * fork:fanart-look - the new look (Nick, Dec 22 2026; canvas "Nuvio from scratch", page "Copacetic style"), after the
 * Kodi skin Copacetic by realcopacetic (design CC BY-NC-SA 4.0): full-screen fan-art, very thin type with one very
 * heavy word in focus, pink slashes, and flat black or light pages. Nothing of the skin's files is used here except the
 * idea, the colours and the type sizes; the font is Inter (OFL). Rules in DESIGN.md.
 */

/** The look's colours. White-ish and black are the skin's own; there is one accent, the skin's pink until another is chosen. */
internal object FanartInk {
    /** Read while drawing or composing, never kept: it changes at once in Settings, and with the profile. */
    var Accent by mutableStateOf(FanartAccentRules.color(FanartAccentRules.DEFAULT))
        internal set
    val Light = Color(0xFFEBEDEE)
    val Dark = Color(0xFF000000)
    val Star = Color(0xFFFFED78)
}

/** Page and text colours of the flat screens (Strip, Grid, Billboard): OLED black or light. Fan-art screens are always light on dark. */
@Immutable
internal data class FanartPalette(val page: Color, val text: Color, val light: Boolean) {
    companion object {
        val Oled = FanartPalette(FanartInk.Dark, FanartInk.Light, light = false)
        val Day = FanartPalette(FanartInk.Light, FanartInk.Dark, light = true)
    }
}

/** How a row of titles is shown. */
enum class FanartView(val label: String) {
    List("List"),
    /** The list in the foot of the page, a few titles only, so that the art over it is clear (Nick, Dec 25). */
    LowList("Low list"),
    Strip("Strip"), Grid("Grid"), Billboard("Billboard");

    /** Titles as words over the art. */
    val words: Boolean get() = this == List || this == LowList
}

data class FanartSettings(
    val light: Boolean = false,
    val view: FanartView = FanartView.List,
    /** Brightness of the art behind words, in percent. */
    val brightness: Int = DEFAULT_BRIGHTNESS,
    /** The slashes, the frame and the played part of a line, as "#RRGGBB". */
    val accent: String = FanartAccentRules.DEFAULT,
) {
    companion object {
        const val DEFAULT_BRIGHTNESS = 85
        val BRIGHTNESS = listOf(55, 70, 85, 100)
    }
}

/** Kept in the Shelf home's per-profile store under its own keys (`fanart_*`). */
object FanartSettingsRepository {
    private val _state = MutableStateFlow(FanartSettings())
    val state: StateFlow<FanartSettings> = _state.asStateFlow()
    private var loaded = false

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        _state.value = runCatching {
            FanartRules.settings(
                theme = ShelfHomeStorage.getString("fanart_theme"),
                view = ShelfHomeStorage.getString("fanart_view"),
                brightness = ShelfHomeStorage.getString("fanart_brightness"),
                accent = ShelfHomeStorage.getString("fanart_accent"),
            )
        }.getOrDefault(FanartSettings())
        FanartInk.Accent = FanartAccentRules.color(_state.value.accent)
        // fork:prove-it - what was kept from the last time.
        com.nuvio.app.core.prove.Prove.saw("start", "fanart_view ${_state.value.view.name}")
        com.nuvio.app.core.prove.Prove.saw("start", "fanart_accent ${_state.value.accent}")
    }

    /** Re-read after a profile switch (the store is profile-scoped). */
    fun reload() {
        loaded = false
        ensureLoaded()
    }

    fun setLight(on: Boolean) = change("fanart_theme", if (on) "light" else "oled") { it.copy(light = on) }
    fun setView(view: FanartView) = change("fanart_view", view.name) { it.copy(view = view) }
    fun setBrightness(percent: Int) = change("fanart_brightness", percent.toString()) { it.copy(brightness = percent) }

    /** Nothing happens when [typed] is no colour. */
    fun setAccent(typed: String) {
        val code = FanartAccentRules.code(typed) ?: return
        change("fanart_accent", code) { it.copy(accent = code) }
        FanartInk.Accent = FanartAccentRules.color(code)
    }

    private fun change(key: String, value: String, edit: (FanartSettings) -> FanartSettings) {
        ensureLoaded()
        val next = edit(_state.value)
        if (next == _state.value) return
        _state.value = next
        ShelfHomeStorage.putString(key, value)
        com.nuvio.app.core.prove.Prove.saw("set", "$key $value") // fork:prove-it
    }
}

internal val LocalFanartFont = staticCompositionLocalOf<FontFamily> { FontFamily.Default }

/** Inter in the look's four weights: 200 for words at rest, 300 for facts, 600 for small facts, 900 for the one in focus. */
@Composable
internal fun fanartFontFamily(): FontFamily = FontFamily(
    Font(Res.font.inter_extralight, FontWeight.ExtraLight),
    Font(Res.font.inter_light, FontWeight.Light),
    Font(Res.font.inter_semibold, FontWeight.SemiBold),
    Font(Res.font.inter_black, FontWeight.Black),
)

/** fork:the-band - every weight there is, for the one word that is as heavy as the voice is loud. Nothing else uses it. */
@Composable
internal fun fanartVoiceFamily(): FontFamily = FontFamily(
    Font(Res.font.inter_extralight, FontWeight.W200),
    Font(Res.font.inter_light, FontWeight.W300),
    Font(Res.font.inter_regular, FontWeight.W400),
    Font(Res.font.inter_medium, FontWeight.W500),
    Font(Res.font.inter_semibold, FontWeight.W600),
    Font(Res.font.inter_bold, FontWeight.W700),
    Font(Res.font.inter_extrabold, FontWeight.W800),
    Font(Res.font.inter_black, FontWeight.W900),
)

/** Lifts light words off a picture; never used on a flat page. */
internal val FanartShadow = Shadow(Color.Black.copy(alpha = 0.7f), Offset.Zero, blurRadius = 18f)

/** The dark edge of thin type: tight, and laid down more than once so a hairline has enough of it. */
private val FanartEdge = Shadow(Color.Black, Offset.Zero, blurRadius = 7f)
private const val FanartEdgePasses = 3

/** Over a picture the thinnest weight is lost in it (Nick, Dec 25): words are one weight heavier there. A very large one is a picture itself. */
private const val THIN_FROM = 100

@Composable
internal fun FanartText(
    text: String,
    size: Int,
    wanted: FontWeight,
    color: Color,
    modifier: Modifier = Modifier,
    shadow: Boolean = false,
    maxLines: Int = 1,
    lineHeight: Float = 1.15f,
    align: androidx.compose.ui.text.style.TextAlign? = null,
    /** Where the words came to stand. */
    onLaid: ((TextLayoutResult) -> Unit)? = null,
) {
    val weight = if (shadow && size < THIN_FROM && wanted == FontWeight.ExtraLight) FontWeight.Light else wanted
    // Thin type casts next to no shadow of its own, so over a picture it gets a dark edge that hugs the letters as well.
    val edge = shadow && weight <= FontWeight.Normal
    var laid by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = text,
        modifier = if (!edge) modifier else modifier.drawBehind {
            laid?.let { layout -> repeat(FanartEdgePasses) { drawText(layout, shadow = FanartEdge) } }
        },
        onTextLayout = if (edge || onLaid != null) { it -> if (edge) laid = it; onLaid?.invoke(it) } else null,
        color = color,
        maxLines = maxLines,
        softWrap = maxLines > 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        style = TextStyle(
            fontFamily = LocalFanartFont.current,
            fontSize = size.sp,
            lineHeight = (size * lineHeight).sp,
            fontWeight = weight,
            // Heavy type is set tight, as the skin's; thin type is left alone.
            letterSpacing = if (weight == FontWeight.Black) (size * -0.022f).sp else 0.sp,
            shadow = if (shadow) FanartShadow else null,
            textAlign = align ?: androidx.compose.ui.text.style.TextAlign.Unspecified,
        ),
    )
}

/** Facts with the look's pink slashes: "/ 2021 / 2 h 11 mins" ([lead]) or "2021 / 2 h 11 mins". */
@Composable
internal fun FanartFacts(
    facts: List<String>,
    size: Int,
    weight: FontWeight,
    color: Color,
    modifier: Modifier = Modifier,
    lead: Boolean = false,
    shadow: Boolean = false,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy((size * 0.36f).dp)) {
        facts.forEachIndexed { i, fact ->
            if (i > 0 || lead) FanartText("/", size, FontWeight.SemiBold, FanartInk.Accent, shadow = shadow)
            FanartText(fact, size, weight, color, shadow = shadow)
        }
    }
}

/** The clock: a heavy hour, thin minutes and no colon. */
@Composable
internal fun FanartClock(nowMinute: Int, color: Color, modifier: Modifier = Modifier, shadow: Boolean = false) {
    val label = clockLabel(nowMinute)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FanartText(label.substringBefore(':'), 64, FontWeight.Black, color, Modifier.alignByBaseline(), shadow, lineHeight = 1f)
        FanartText(label.substringAfter(':', ""), 50, FontWeight.ExtraLight, color, Modifier.alignByBaseline(), shadow, lineHeight = 1f)
    }
}
