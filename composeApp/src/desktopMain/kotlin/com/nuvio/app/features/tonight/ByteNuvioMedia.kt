package com.nuvio.app.features.tonight

import com.nuvio.app.features.iptv.*
import com.nuvio.app.features.library.LibraryRepository
import com.nuvio.app.features.remote.RemotePlayerHub
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watchprogress.WatchProgressRepository
import kotlinx.serialization.json.*
import java.time.Instant

// Only explicit scalar fields cross the bridge. Never serialise playlists, stream URLs or app models.
internal object ByteMedia {
    private fun favourites() = IptvRepository.settings.value.playlists.asSequence().flatMap { list ->
        IptvRepository.contentState(list.id).value.content?.channels.orEmpty().asSequence()
            .filter { IptvRepository.isFavourite(list.id, it.key) && byteSafe(it.name) }.map { list to it }
    }

    fun tune(page: BytePage): Boolean {
        val now = System.currentTimeMillis()
        val (list, channel) = favourites().filter { (p,c) ->
            c.name == page.channel && IptvEpgRepository.guideEntries(p,c).any {
                it.title == page.title && now in it.startMs until it.endMs
            }
        }.singleOrNull() ?: return false
        return IptvPlaybackRequests.play(list, channel)
    }

    private fun item(name: String, type: String, id: String, season: Int? = null, episode: Int? = null,
                     runtime: String? = null): JsonObject? {
        if (!byteSafe(name) || type !in listOf("movie","series")) return null
        return buildJsonObject {
            put("title", name)
            put("kind", type)
            if (ByteWire.mediaId.matches(id)) put("ref", id)
            if (season != null && episode != null) put("episode", "S$season E$episode")
            if (runtime != null && runtime.matches(Regex("[0-9hm ins]{1,18}"))) put("runtime", runtime)
        }
    }

    fun snapshot(options: Set<ByteOption>, scope: String): JsonObject = buildJsonObject {
        fun allowed(option: ByteOption) = option in options && (scope == option.name ||
            (scope == "context" && option != ByteOption.nowplaying))
        if (allowed(ByteOption.library)) {
            put("library", JsonArray(LibraryRepository.uiState.value.items.asSequence().mapNotNull {
                item(it.name, it.type, it.id, runtime = it.runtime)
            }.take(24).toList()))
        }
        if (allowed(ByteOption.history)) {
            put("watched", JsonArray(WatchedRepository.uiState.value.items.sortedByDescending { it.markedAtEpochMs }
                .take(12).mapNotNull { item(it.name, it.type, it.id, it.season, it.episode) }))
            put("progress", JsonArray(WatchProgressRepository.continueWatching().take(8).mapNotNull {
                item(it.title, it.parentMetaType, it.parentMetaId, it.seasonNumber, it.episodeNumber)
            }))
        }
        if (allowed(ByteOption.guide)) {
            val now = System.currentTimeMillis()
            put("guide", JsonArray(favourites().take(12).flatMap { (list,c) ->
                IptvEpgRepository.guideEntries(list,c).asSequence().filter {
                    it.endMs > now && it.startMs < now + 18 * 3600000L && byteSafe(it.title)
                }.take(8).map { event -> buildJsonObject {
                    put("channel", c.name)
                    put("title", event.title)
                    put("start", Instant.ofEpochMilli(event.startMs).toString())
                    put("end", Instant.ofEpochMilli(event.endMs).toString())
                } }
            }.take(32).toList()))
        }
        if (allowed(ByteOption.nowplaying)) {
            put("nowplaying", RemotePlayerHub.film.value?.takeIf { byteSafe(it.title) }?.let {
                buildJsonObject {
                    put("title", it.title)
                    put("seconds", it.positionMs / 1000L)
                    put("playing", it.isPlaying)
                }
            } ?: JsonNull)
        }
    }

    fun control(command: JsonObject): String {
        val film = RemotePlayerHub.film.value ?: return "idle"
        if (film.title != command.str("title") || film.title.isBlank()) return "wrong_title"
        val controls = RemotePlayerHub.filmControls ?: return "idle"
        when (command.str("action")) {
            "pause" -> controls.pause()
            "resume" -> controls.play()
            "back10" -> controls.seekBy(-10000L)
            "forward10" -> controls.seekBy(10000L)
            else -> return "invalid"
        }
        return "dispatched"
    }
}
