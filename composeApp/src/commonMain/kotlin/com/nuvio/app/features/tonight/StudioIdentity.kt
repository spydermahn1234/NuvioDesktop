package com.nuvio.app.features.tonight

import com.nuvio.app.features.music.MusicAlbum
import com.nuvio.app.features.music.MusicArtistRef
import com.nuvio.app.features.music.MusicTrack
import com.nuvio.app.features.music.library.LibraryArtist

/** Never promote a library name match to a channel without an exact record or video link. */
internal data class StudioIdentity(
    val song: StudioSong? = null, val hint: String = "", val query: String? = null
) {
    companion object {
        private val videoId = Regex("[A-Za-z0-9_-]{11}")
        private val recordId = Regex("MPRE[A-Za-z0-9_-]{4,96}")

        fun resolve(track: MusicTrack, album: MusicAlbum?, library: LibraryArtist?,
                    studio: ByteStudio, hits: List<MusicTrack>? = null): StudioIdentity {
            fun blocked(reason: String) = StudioIdentity(hint = reason)
            if (!videoId.matches(track.videoId)) return blocked("Missing YouTube song ID")
            if (!byteSafe(track.title, 160)) return blocked("Song title cannot be shared")
            val ownRecord = track.albumBrowseId?.takeIf { recordId.matches(it) }
            val parent = album?.takeIf { a ->
                recordId.matches(a.browseId) && (ownRecord == a.browseId ||
                    (ownRecord == null && a.tracks.any { it.videoId == track.videoId }))
            }
            val name = (track.artists.firstOrNull()?.name?.trim()?.takeIf { it.isNotEmpty() }
                ?: parent?.artists?.firstOrNull()?.name?.trim()).orEmpty()
            if (!byteSafe(name)) return blocked("Missing or unsupported artist name")
            fun same(value: String) = name.equals(value.trim(), ignoreCase = true)
            if (library?.channelMismatch == true && same(library.name))
                return blocked("Artist channel mismatch")
            val record = ownRecord ?: parent?.browseId
            val albumName = (track.albumTitle?.takeIf { byteSafe(it, 160) }
                ?: parent?.title?.takeIf { byteSafe(it, 160) }).orEmpty()
            val channels = mutableSetOf<String>()
            fun add(id: String?) {
                if (id != null && ByteArtistIdentity(name, id).valid()) channels.add(id)
            }
            fun credit(ref: MusicArtistRef) { if (same(ref.name)) add(ref.browseId) }
            track.artists.forEach(::credit)
            parent?.artists?.forEach(::credit)
            parent?.tracks?.filter { it.videoId == track.videoId }?.forEach { it.artists.forEach(::credit) }
            if (record != null && library != null && same(library.name) &&
                library.releases.any { it.ytBrowseId == record }) add(library.id)
            if (channels.isEmpty()) {
                studio.entries.filter { it.scope == "track" && it.key == track.videoId && same(it.artistName) }
                    .forEach { add(it.channel) }
                studio.requests.filter { it.song.video == track.videoId && same(it.song.artist.name) }
                    .forEach { add(it.song.artist.channel) }
            }
            if (channels.isEmpty()) {
                hits?.filter { it.videoId == track.videoId }?.forEach { it.artists.forEach(::credit) }
            }
            if (channels.size > 1) return blocked("Conflicting artist channels")
            val channel = channels.singleOrNull() ?: return StudioIdentity(
                hint = if (hits == null) "OK to verify song and request" else "No exact match · OK to retry",
                query = name + " " + track.title)
            if (library?.channelMismatch == true && library.id == channel)
                return blocked("Artist channel mismatch")
            val song = StudioSong(ByteArtistIdentity(name, channel), track.videoId, track.title,
                albumName, if (albumName.isEmpty()) "" else record.orEmpty())
            return if (song.valid()) StudioIdentity(song) else blocked("Check song details")
        }
    }
}
