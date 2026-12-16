package com.nuvio.app.features.streams

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.i18n.localizedByteUnit
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.features.debrid.DebridProviders
import com.nuvio.app.features.debrid.DebridStreamAudioChannel
import com.nuvio.app.features.debrid.DebridStreamAudioTag
import com.nuvio.app.features.debrid.DebridStreamEncode
import com.nuvio.app.features.debrid.DebridStreamQuality
import com.nuvio.app.features.debrid.DebridStreamResolution
import com.nuvio.app.features.debrid.DebridStreamVisualTag
import com.nuvio.app.features.home.shelves.ShelfClock
import com.nuvio.app.features.tonight.TonightClock
import com.nuvio.app.features.tonight.clockLabel
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.math.roundToLong

// fork:picker home-style - the source picker, wherever it opens (Home, a details page, other
// screens), in the home screen's own look: letter-spaced capitals, the title's logo, the
// clock top right, plain text tabs with an underline, and one row per source with a thin size bar
// drawn like the home progress bars. Mockup: Nuvio source picker ideas, layout A (Dec 16 2026).

/** The largest file in the list, so each row's size bar is drawn against it. */
internal val LocalHomePickerMaxSize = staticCompositionLocalOf<Long?> { null }

internal object HomePickerInk {
    val Ink = Color.White
    val Soft = Color.White.copy(alpha = 0.78f)
    val Dim = Color.White.copy(alpha = 0.6f)
    val Rule = Color.White.copy(alpha = 0.14f)
    val Track = Color.White.copy(alpha = 0.2f)
    val Focus = Color.White.copy(alpha = 0.09f)
    val Hover = Color.White.copy(alpha = 0.05f)
}

/** What one source row shows. Built by [HomePickerRules.row] so the wording can be tested. */
internal data class HomePickerRow(
    val headline: String,
    val subline: String,
    val detail: String,
    val from: String,
    val size: String?,
    val bar: Float,
    val state: String,
    val ready: Boolean,
)

internal object HomePickerRules {
    private const val GIB = 1024.0 * 1024.0 * 1024.0
    private const val MIB = 1024.0 * 1024.0

    fun row(
        traits: StreamTraits,
        addonName: String,
        fallbackName: String?,
        cacheState: StreamDebridCacheState?,
        cacheService: String?,
        maxSize: Long?,
        markedLabel: String? = null,
    ): HomePickerRow {
        val headline = listOfNotNull(
            traits.quality.takeIf { it != DebridStreamQuality.UNKNOWN }?.label,
            traits.resolution.takeIf { it != DebridStreamResolution.UNKNOWN }?.label,
        ).joinToString(" · ")
            .ifBlank { fallbackName?.lineSequence()?.firstOrNull { it.isNotBlank() }?.trim().orEmpty() }
            .ifBlank { addonName }
        val group = traits.releaseGroup.trim()
        val subline = listOfNotNull(
            markedLabel?.takeIf { it.isNotBlank() },
            when {
                traits.isLowQualityGroup -> "Low-quality group"
                traits.isTrustedGroup && group.isNotEmpty() -> "Trusted · $group"
                group.isNotEmpty() -> group
                else -> null
            },
            "Season pack".takeIf { traits.isSeasonPack },
        ).joinToString(" · ")
        val audio = listOfNotNull(
            traits.audioTags.firstOrNull { it != DebridStreamAudioTag.UNKNOWN }?.label,
            traits.audioChannels.firstOrNull { it != DebridStreamAudioChannel.UNKNOWN }?.label,
        ).joinToString(" ")
        val detail = listOfNotNull(
            traits.durationSeconds?.takeIf { it > 0 }?.let(::lengthLabel),
            traits.visualTags.filter { it != DebridStreamVisualTag.UNKNOWN }.take(2)
                .joinToString(" ") { it.label }.ifBlank { null },
            traits.encode.takeIf { it != DebridStreamEncode.UNKNOWN }?.label,
            audio.ifBlank { null },
            traits.languages.take(3).joinToString(" / ") { it.label }.ifBlank { null },
        ).joinToString(" · ")
        val size = traits.size?.takeIf { it > 0 }
        val bar = if (size != null && maxSize != null && maxSize > 0) {
            (size.toFloat() / maxSize.toFloat()).coerceIn(0.03f, 1f)
        } else {
            0f
        }
        val ready = cacheState == StreamDebridCacheState.CACHED ||
            (cacheState == null && traits.isDebridCached)
        val state = when {
            ready -> listOfNotNull("Ready", cacheService?.takeIf { it.isNotBlank() }).joinToString(" · ")
            cacheState == StreamDebridCacheState.NOT_CACHED -> "Not cached"
            cacheState == StreamDebridCacheState.CHECKING -> "Checking"
            else -> ""
        }
        return HomePickerRow(
            headline = headline.uppercase(),
            subline = subline.uppercase(),
            detail = detail,
            from = addonName.uppercase(),
            size = size?.let(::sizeLabel),
            bar = bar,
            state = state.uppercase(),
            ready = ready,
        )
    }

    /** "1h 26m" or "48m". */
    fun lengthLabel(seconds: Long): String {
        val minutes = ((seconds + 30) / 60).toInt()
        return if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"
    }

    /** "4.8 GB" (one decimal) or "871 MB". */
    fun sizeLabel(bytes: Long): String {
        val gib = bytes / GIB
        if (gib >= 1.0) {
            val tenths = (gib * 10).roundToLong()
            return "${tenths / 10}.${tenths % 10} ${localizedByteUnit("GB")}"
        }
        return "${(bytes / MIB).roundToInt()} ${localizedByteUnit("MB")}"
    }

    /** "58:33" or "1:02:05". */
    fun playClock(ms: Long): String {
        val total = ms / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        val ss = s.toString().padStart(2, '0')
        return if (h > 0) "$h:${m.toString().padStart(2, '0')}:$ss" else "$m:$ss"
    }

    /** "RESUME FROM 58:33 · 29M LEFT · FINISH BY 20:15"; any part it cannot work out is left off. */
    fun facts(
        resumePositionMs: Long?,
        resumeProgressFraction: Float?,
        nowMinute: Int,
        clock: (Int) -> String,
    ): String {
        val parts = mutableListOf<String>()
        val position = resumePositionMs?.takeIf { it > 0 }
        if (position != null) parts += "Resume from ${playClock(position)}"
        val fraction = resumeProgressFraction?.takeIf { it in 0.01f..0.99f }
        if (position != null && fraction != null) {
            val leftMinutes = ((position / fraction - position) / 60_000f).roundToInt()
            if (leftMinutes > 0) {
                parts += if (leftMinutes >= 60) "${leftMinutes / 60}h ${leftMinutes % 60}m left" else "${leftMinutes}m left"
                parts += "Finish by ${clock(nowMinute + leftMinutes)}"
            }
        }
        return parts.joinToString("  ·  ").uppercase()
    }
}

@Composable
private fun Caps(
    text: String,
    color: Color,
    size: TextUnit = 17.sp,
    modifier: Modifier = Modifier,
    align: TextAlign? = null,
) {
    Text(
        text = text,
        fontSize = size,
        letterSpacing = 0.28.em,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = align,
        modifier = modifier,
    )
}

/** Breadcrumb and clock, then the logo (or title), the episode, and the resume line. */
@Composable
internal fun HomePickerHeader(
    title: String,
    logo: String?,
    crumb: String?,
    episodeLine: String?,
    resumePositionMs: Long?,
    resumeProgressFraction: Float?,
    modifier: Modifier = Modifier,
) {
    // The wall clock, re-read every 20 s like the home screen's.
    var nowMinute by remember { mutableIntStateOf(TonightClock.now().minuteOfDay) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000)
            nowMinute = TonightClock.now().minuteOfDay
        }
    }
    val facts = HomePickerRules.facts(resumePositionMs, resumeProgressFraction, nowMinute) { clockLabel(it) }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                if (!crumb.isNullOrBlank()) {
                    Caps(crumb.uppercase(), HomePickerInk.Soft)
                    Text("/", fontSize = 17.sp, color = HomePickerInk.Dim)
                }
                Caps("SOURCES", HomePickerInk.Ink)
            }
            ShelfClock(nowMinute = nowMinute, hourSize = 44, minuteSize = 34, color = HomePickerInk.Ink)
        }
        Spacer(Modifier.height(24.dp))
        if (!logo.isNullOrBlank()) {
            NuvioAsyncImage(
                model = logo,
                contentDescription = title,
                modifier = Modifier.height(96.dp).widthIn(max = 560.dp).fillMaxWidth(),
                alignment = Alignment.CenterStart,
                contentScale = ContentScale.Fit,
            )
        } else {
            Text(
                text = title,
                fontSize = 56.sp,
                lineHeight = 60.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-1.12).sp,
                color = HomePickerInk.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!episodeLine.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = episodeLine,
                fontSize = 24.sp,
                fontWeight = FontWeight.Light,
                color = HomePickerInk.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (facts.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Caps(facts, HomePickerInk.Soft)
        }
        Spacer(Modifier.height(28.dp))
    }
}

/** An addon tab or the sort control: plain capitals, underlined when selected. */
@Composable
internal fun HomePickerTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    focused: Boolean,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Column(
        modifier = Modifier
            .width(IntrinsicSize.Max)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(top = 10.dp),
    ) {
        Caps(
            text = label.uppercase(),
            color = if (selected || focused || hovered) HomePickerInk.Ink else HomePickerInk.Dim,
            size = 15.sp,
        )
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(
                    when {
                        selected -> HomePickerInk.Ink
                        focused -> HomePickerInk.Soft.copy(alpha = 0.5f)
                        else -> Color.Transparent
                    },
                ),
        )
    }
}

/** The layout, refresh and close buttons: a bare icon, ringed when the keyboard is on it. */
@Composable
internal fun HomePickerIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    focused: Boolean,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .padding(top = 4.dp)
            .clip(CircleShape)
            .then(if (focused) Modifier.border(1.5.dp, HomePickerInk.Ink, CircleShape) else Modifier)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (focused || hovered) HomePickerInk.Ink else HomePickerInk.Dim,
            modifier = Modifier.width(22.dp).height(22.dp),
        )
    }
}

/** One source: what it is, its details, its size against the largest, and whether it is ready. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeStreamRow(
    stream: StreamItem,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    focused: Boolean,
    markedLabel: String?,
    clickFix: Modifier,
    modifier: Modifier = Modifier,
) {
    val maxSize = LocalHomePickerMaxSize.current
    val row = remember(stream, maxSize, markedLabel) {
        val status = stream.debridCacheStatus
        HomePickerRules.row(
            traits = StreamTraitDetector.detect(stream),
            addonName = stream.addonName,
            fallbackName = stream.name,
            cacheState = status?.state,
            cacheService = status?.let { DebridProviders.shortName(it.providerId).ifBlank { it.providerName.trim() } },
            maxSize = maxSize,
            markedLabel = markedLabel,
        )
    }
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    when {
                        focused -> HomePickerInk.Focus
                        enabled && hovered -> HomePickerInk.Hover
                        else -> Color.Transparent
                    },
                )
                .then(clickFix)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            Column(Modifier.width(280.dp)) {
                Caps(row.headline, HomePickerInk.Ink, 20.sp)
                if (row.subline.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Caps(row.subline, HomePickerInk.Dim, 12.sp)
                }
            }
            Column(Modifier.weight(1f)) {
                if (row.detail.isNotEmpty()) {
                    Text(
                        text = row.detail,
                        fontSize = 16.sp,
                        color = HomePickerInk.Soft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                }
                Caps(row.from, HomePickerInk.Dim, 12.sp)
            }
            Column(Modifier.width(150.dp)) {
                Text(
                    text = row.size ?: "—",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Medium,
                    color = HomePickerInk.Ink,
                    maxLines = 1,
                )
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(3.dp).background(HomePickerInk.Track)) {
                    if (row.bar > 0f) {
                        Box(Modifier.fillMaxWidth(row.bar).height(3.dp).background(HomePickerInk.Ink))
                    }
                }
            }
            Caps(
                text = row.state,
                color = if (row.ready) HomePickerInk.Ink else HomePickerInk.Dim,
                size = 13.sp,
                modifier = Modifier.width(160.dp),
                align = TextAlign.End,
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(HomePickerInk.Rule.copy(alpha = 0.08f)))
    }
}

/** The keys, along the bottom like the home screen's hints. */
@Composable
internal fun HomePickerKeyHints(modifier: Modifier = Modifier) {
    Row(modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(48.dp)) {
        Caps("OK  PLAY", HomePickerInk.Dim, 13.sp)
        Caps("BACK  CLOSE", HomePickerInk.Dim, 13.sp)
    }
}
