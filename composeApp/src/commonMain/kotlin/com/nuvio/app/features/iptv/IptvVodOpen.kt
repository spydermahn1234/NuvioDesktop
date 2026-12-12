package com.nuvio.app.features.iptv

import com.nuvio.app.features.catalog.CatalogTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** fork:iptv-vod - Live TV's Movies and TV shows buttons: the app opens the playlist's list as a catalog page. */
object IptvVodOpen {
    data class Request(val title: String, val subtitle: String, val target: CatalogTarget.Addon)

    private val _requested = MutableStateFlow<Request?>(null)
    val requested: StateFlow<Request?> = _requested.asStateFlow()

    internal fun offered(playlist: IptvPlaylist, settings: IptvSettings): Boolean =
        settings.vod && playlist.type == IptvPlaylistType.Xtream

    internal fun open(playlist: IptvPlaylist, type: String, title: String) {
        _requested.value = Request(
            title = title,
            subtitle = playlist.name,
            target = CatalogTarget.Addon(
                manifestUrl = IptvVodRules.manifestUrl(playlist.id),
                contentType = type,
                catalogId = IptvVodRules.catalogId(type),
                supportsPagination = true,
            ),
        )
    }

    fun consume() {
        _requested.value = null
    }
}
