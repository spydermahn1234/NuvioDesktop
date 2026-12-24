package com.nuvio.app.features.details.components

import com.nuvio.app.core.ui.collectIsKeyboardFocusedAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.secondaryClick
import nuvio.composeapp.generated.resources.*

data class DetailSecondaryAction(
    val label: String,
    val icon: ImageVector,
    val isActive: Boolean = false,
    val onClick: () -> Unit = {},
    val onLongClick: (() -> Unit)? = null,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DetailIconAction(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp,
    focused: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    val source = remember { MutableInteractionSource() }
    val keyFocused by source.collectIsKeyboardFocusedAsState()
    val pressed by source.collectIsPressedAsState()
    // Matches the Play button's ring so a focus move along the row reads as one continuous control.
    val focusRingAlpha by animateFloatAsState(targetValue = if (focused || keyFocused) 1f else 0f)
    val buttonScale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = if (pressed) Spring.StiffnessHigh else Spring.StiffnessMedium,
        ),
        label = "detail_icon_scale",
    )
    val focusRingColor = MaterialTheme.colorScheme.primary
    val activeTint = MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)
    // Circles, so the secondary actions read as a set of toggles beside the one wide Play button.
    Surface(
        modifier = modifier
            .graphicsLayer {
                scaleX = buttonScale
                scaleY = buttonScale
            }
            .drawWithContent {
            drawContent()
            if (focusRingAlpha <= 0f) return@drawWithContent
            val stroke = 3.dp.toPx()
            drawCircle(
                color = focusRingColor.copy(alpha = focusRingColor.alpha * focusRingAlpha),
                radius = (this.size.minDimension - stroke) / 2f,
                style = Stroke(width = stroke),
            )
        },
        shape = CircleShape,
        // Smoked glass: a dark base under a light sheen, so the circles hold their shape over a
        // bright backdrop as well as a dark one (the old 4.5% white all but vanished on light
        // art). "On" (in the library, watched) takes an accent tint; the outline stays for focus.
        color = Color.Transparent,
        contentColor = if (active) Color.White else Color.White.copy(alpha = 0.9f),
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .background(DetailActionGlassBase, CircleShape)
                .then(if (active) Modifier.background(activeTint, CircleShape) else Modifier)
                .background(DetailActionGlassSheen, CircleShape)
                .border(1.dp, DetailActionGlassEdge, CircleShape)
                .combinedClickable(
                    interactionSource = source,
                    indication = LocalIndication.current,
                    onClick = onClick,
                    onLongClick = onLongClick,
                    role = Role.Button,
                )
                .secondaryClick(onLongClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

/** Dark under-layer of the detail buttons' glass: what keeps them legible over bright artwork. */
private val DetailActionGlassBase = Color.Black.copy(alpha = 0.34f)

/** Light falling on the glass from above. */
private val DetailActionGlassSheen = Brush.verticalGradient(
    0f to Color.White.copy(alpha = 0.16f),
    1f to Color.White.copy(alpha = 0.06f),
)

/** Hairline rim, faint enough not to read as the focus ring. */
private val DetailActionGlassEdge = Color.White.copy(alpha = 0.12f)
