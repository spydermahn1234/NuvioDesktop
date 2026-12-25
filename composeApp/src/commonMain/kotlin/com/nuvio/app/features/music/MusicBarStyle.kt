package com.nuvio.app.features.music

import androidx.compose.runtime.getValue

/**
 * How the player shows itself while music plays: the dock (a small notch that opens on hover, the default), a bar along
 * the bottom, or a bigger card pinned bottom-left.
 */
@kotlinx.serialization.Serializable
enum class MusicBarStyle { Bar, Corner, Dock }

/** The style after [this] in the More panel's cycle. */
internal fun MusicBarStyle.next(): MusicBarStyle = when (this) {
    MusicBarStyle.Dock -> MusicBarStyle.Bar
    MusicBarStyle.Bar -> MusicBarStyle.Corner
    MusicBarStyle.Corner -> MusicBarStyle.Dock
}

internal val MusicBarStyle.label: String
    get() = when (this) {
        MusicBarStyle.Dock -> "Dock"
        MusicBarStyle.Bar -> "Bottom bar"
        MusicBarStyle.Corner -> "Corner card"
    }
