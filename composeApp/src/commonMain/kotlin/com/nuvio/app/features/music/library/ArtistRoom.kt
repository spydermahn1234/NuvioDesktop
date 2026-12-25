package com.nuvio.app.features.music.library

import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer

/** The release grid's sections, in order, and the kinds each holds. */
internal val RELEASE_SECTIONS = listOf(
    "Albums" to setOf(ReleaseKind.Album),
    "Singles & EPs" to setOf(ReleaseKind.Single, ReleaseKind.EP),
    "Live & Compilations" to setOf(ReleaseKind.Live, ReleaseKind.Compilation),
    "Other" to setOf(ReleaseKind.Other),
)

internal fun ReleaseGroup.passes(playableOnly: Boolean, filter: ReleaseFilter, addonKeys: Set<String>): Boolean =
    (!playableOnly || isPlayableWith(addonKeys)) && matches(filter)

// region backdrop and lane

// endregion

// region timeline

// endregion
