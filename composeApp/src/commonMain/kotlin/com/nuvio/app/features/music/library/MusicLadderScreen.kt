package com.nuvio.app.features.music.library

import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.nuvio
import kotlin.math.roundToInt

/** The search card: one pill per offer ("Ladder into Shoegaze", "Climb into / out from X"), above the first result. */
@Composable
internal fun LadderOfferRow(offers: List<LadderOffer>, onPick: (LadderRequest) -> Unit, modifier: Modifier = Modifier) {
    if (offers.isEmpty()) return
    val colors = MaterialTheme.nuvio.colors
    Row(modifier = modifier.padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        offers.forEach { offer ->
            Text(
                text = offer.label,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.accent)
                    .clickable { onPick(offer.request) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}
