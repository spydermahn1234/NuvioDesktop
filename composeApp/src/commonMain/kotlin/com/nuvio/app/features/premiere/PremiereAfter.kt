package com.nuvio.app.features.premiere
// FORK (Spyder): Nick's premiere, not in UmbraProjects. See CLAUDE.md.

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.auditorium.TicketStub
import com.nuvio.app.features.auditorium.TicketStubArt
import com.nuvio.app.features.auditorium.TicketStubMomentRules
import com.nuvio.app.features.home.fanart.FanartCutRules
import com.nuvio.app.features.home.fanart.FanartInk
import com.nuvio.app.features.home.fanart.FanartText
import com.nuvio.app.features.home.fanart.rememberFanartGlide
import kotlin.math.abs

/** The ticket is printed over the dark hall, the slash tears it, and the seat's part falls away. */
@Composable
internal fun PremiereTicket(stub: TicketStub, clock: State<Long>, modifier: Modifier = Modifier) {
    val r = TicketStubMomentRules
    Box(modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) { drawRect(Color.Black, alpha = 0.74f * clock.value.eased(0L, 600L)) }
        PremiereCanvas {
            val x = (1920f - r.TICKET_WIDTH) / 2f
            val y = 300f
            val line = y + r.TICKET_HEIGHT + 70f
            // Nothing of it is below the line it is printed from; once it is up, the torn part may fall anywhere.
            Box(
                Modifier.fillMaxSize().drawWithContent {
                    if (r.rise(clock.value) >= 1f) drawContent() else clipRect(bottom = line) { this@drawWithContent.drawContent() }
                },
            ) {
                TicketStubArt(
                    stub,
                    Modifier.offset(x.dp, y.dp).width(r.TICKET_WIDTH.dp).graphicsLayer { translationY = (r.TICKET_HEIGHT + 90f) * (1f - r.rise(clock.value)) },
                    fall = { r.fall(clock.value) },
                )
            }
            Canvas(Modifier.fillMaxSize()) {
                val ms = clock.value
                val wide = 1_400f * ms.eased(0L, 500L)
                drawRect(FanartInk.Accent, Offset(960f - wide / 2f, line), Size(wide, 10f), alpha = 1f - ms.eased(1_600L, 1_900L))
                val tear = r.tear(ms)
                if (tear > 0f && tear < 1f) {
                    val cut = x + r.TICKET_WIDTH * r.BODY_SHARE
                    fun at(v: Float) = cut + (y + r.TICKET_HEIGHT / 2f - v) * FanartCutRules.LEAN
                    val foot = -160f + (1080f + 320f) * tear
                    drawPath(
                        Path().apply { moveTo(at(foot - 280f) - 9f, foot - 280f); lineTo(at(foot - 280f) + 9f, foot - 280f); lineTo(at(foot) + 9f, foot); lineTo(at(foot) - 9f, foot); close() },
                        FanartInk.Accent,
                    )
                }
            }
            FanartText(
                "Kept with your tickets", 46, FontWeight.ExtraLight, FanartInk.Light,
                Modifier.offset(y = 860.dp).fillMaxWidth().rises(clock, r.KEPT_FROM, dy = 40f), align = TextAlign.Center,
            )
        }
    }
}

/** A line of a list in the look: its name, and a fact that shows while it is in focus. */
internal class PremiereListLine(val key: String, val title: String, val fact: String?)

/** A list down the left side: the line in focus is large and heavy and stands still in the middle, the rest moves past it. */
@Composable
internal fun PremiereList(lines: List<PremiereListLine>, selected: Int, onLine: (Int) -> Unit, modifier: Modifier = Modifier, width: Int = 1_100, clock: State<Long>? = null) {
    val pos = rememberFanartGlide(selected.toFloat())
    val pick by rememberUpdatedState(onLine)
    Box(modifier.fillMaxSize()) {
        lines.forEachIndexed { i, line ->
            if (abs(i - selected) > 9) return@forEachIndexed
            fun near() = (1f - abs(i - pos.value)).coerceIn(0f, 1f)
            Box(
                Modifier.offset(140.dp, 484.dp).width(width.dp).graphicsLayer {
                    val d = i - pos.value
                    translationY = d * 96f
                    val e = clock?.value?.eased(250L + i.coerceAtMost(8) * 90L, 850L + i.coerceAtMost(8) * 90L) ?: 1f
                    translationX = -120f * (1f - e)
                    // Lines go out toward the top and the foot of the page.
                    alpha = e * (1f - (abs(d) - 3.6f).coerceIn(0f, 1f))
                }.pointerInput(line.key) { detectTapGestures { pick(i) } },
            ) {
                FanartText(line.title, 56, FontWeight.ExtraLight, FanartInk.Light, Modifier.offset(y = 16.dp).graphicsLayer {
                    alpha = 1f - near()
                    scaleX = 1f + 0.5f * near()
                    scaleY = scaleX
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }, shadow = true)
                Row(
                    Modifier.graphicsLayer {
                        alpha = near()
                        scaleX = 0.67f + 0.33f * near()
                        scaleY = scaleX
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    },
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    FanartText(line.title, 84, FontWeight.Black, FanartInk.Light, Modifier.weight(1f, fill = false).alignByBaseline(), shadow = true, lineHeight = 1.1f)
                    if (line.fact != null) {
                        FanartText("/", 34, FontWeight.SemiBold, FanartInk.Accent, Modifier.alignByBaseline(), shadow = true)
                        FanartText(line.fact, 34, FontWeight.SemiBold, FanartInk.Light, Modifier.alignByBaseline(), shadow = true)
                    }
                }
            }
        }
    }
}

/** A title that could be watched after this one. */
internal class PremiereNextLine(val type: String, val id: String, val title: String, val year: String?, val art: String?)

/** After the film: what to watch next, over its art. */
@Composable
internal fun PremiereWhatNext(lines: List<PremiereNextLine>, selected: Int, clock: State<Long>, onLine: (Int) -> Unit, modifier: Modifier = Modifier) {
    val shown = remember(lines) { lines.map { PremiereListLine(it.id, it.title, it.year) } }
    Box(modifier.fillMaxSize()) {
        PremiereArt(lines.getOrNull(selected)?.art, dark = 0.5f)
        PremiereCanvas {
            FanartText("What next", 48, FontWeight.Black, FanartInk.Light, Modifier.offset(60.dp, 56.dp).rises(clock, 0, dy = -40f), shadow = true)
            PremiereList(shown, selected, onLine, clock = clock, width = 1_600)
        }
    }
}

/** The page opens on the slash as it comes up. */
internal fun Modifier.slashedIn(clock: State<Long>, ms: Long = 760L): Modifier = drawWithContent {
    val p = (clock.value / ms.toFloat()).coerceIn(0f, 1f)
    if (p >= 1f) {
        drawContent()
        return@drawWithContent
    }
    if (p <= 0f) return@drawWithContent
    val x = FanartCutRules.slashX(p, 1, size.width, size.height)
    drawContext.canvas.save()
    drawContext.canvas.clipPath(FanartCutRules.half(x, true, size.width, size.height))
    drawContent()
    drawContext.canvas.restore()
    val half = FanartCutRules.slashWidth(p) * size.width / 1920f / 2f
    drawPath(FanartCutRules.band(x - half, x + half, size.height), FanartInk.Accent)
}
