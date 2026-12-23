package com.nuvio.app.features.home.fanart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.shelves.ShelfCard
import com.nuvio.app.features.home.shelves.ShelfHomeMemory
import com.nuvio.app.features.home.shelves.ShelfSnapshotRequest
import com.nuvio.app.features.home.shelves.ShelfSnapshots
import com.nuvio.app.features.home.shelves.ShelfTransitionCover
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * fork:fanart-look - leaving a screen for a title's page with no black frame, as [FanartHome] does it: the page gets the
 * picture that is on the screen, and a picture of the screen covers the change.
 */
internal class FanartLeave(private val art: GraphicsLayer, private val whole: GraphicsLayer, private val scope: CoroutineScope) {
    private val asked = ShelfSnapshotRequest()
    private var leaving by mutableStateOf(false)

    /** On the screen's root. */
    fun screen(): Modifier = Modifier
        .onGloballyPositioned { ShelfHomeMemory.homeBounds = it.boundsInWindow() }
        .drawWithContent {
            val wanted = asked.serial
            whole.record { this@drawWithContent.drawContent() }
            drawLayer(whole)
            val pending = asked.pending
            if (wanted > 0 && pending != null && !pending.isCompleted) pending.complete(ShelfSnapshots(art = pictureOf(art), whole = pictureOf(whole)))
        }

    /** On the art and its dimming. */
    fun picture(): Modifier = Modifier.drawWithContent {
        art.record { this@drawWithContent.drawContent() }
        drawLayer(art)
    }

    /** [from] is what the page calls the place it was opened from, [shown] the picture behind the words when it is this title's. */
    fun open(card: ShelfCard.Meta, from: String, shown: String?, go: (MetaPreview) -> Unit) {
        if (leaving) return
        leaving = true
        val item = card.item
        ShelfHomeMemory.detailsFrom = Triple(item.type, item.id, from)
        ShelfHomeMemory.detailsArt = shown?.let { item.id to it }
        ShelfHomeMemory.detailsLogo = null
        ShelfHomeMemory.detailsCard = card
        ShelfHomeMemory.detailsPageSeen = false
        scope.launch {
            val request = CompletableDeferred<ShelfSnapshots>()
            asked.pending = request
            asked.serial++
            val shots = withTimeoutOrNull(ShelfSnapshotRequest.WAIT_MS) { request.await() }
            asked.pending = null
            ShelfHomeMemory.detailsSnapshot = shots?.art?.let { item.id to it }
            val picture = shots?.whole
            val bounds = ShelfHomeMemory.homeBounds
            if (picture != null && bounds != null) ShelfTransitionCover.show(picture, bounds)
            leaving = false
            go(item)
        }
    }
}

@Composable
internal fun rememberFanartLeave(): FanartLeave {
    val art = rememberGraphicsLayer()
    val whole = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    return remember { FanartLeave(art, whole, scope) }
}
