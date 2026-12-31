package com.nuvio.app.features.music.library

import kotlinx.serialization.Serializable

/** Only the user's chosen, local Crate bookmarks; not playback history or a streaming entitlement. */
@Serializable
data class DiscoverSavedRecord(val id: String, val title: String, val artist: String, val artistId: String?, val year: String?, val cover: String?)
