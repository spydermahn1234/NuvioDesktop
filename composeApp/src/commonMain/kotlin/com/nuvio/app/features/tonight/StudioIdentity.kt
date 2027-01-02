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

        fun catalogId(track: MusicTrack): String? =
            track.videoId.takeIf { videoId.matches(it) } ?: track.catalogVideoId?.takeIf { videoId.matches(it) }

        fun resolve(track: MusicTrack, album: MusicAlbum?, library: LibraryArtist?,
                    studio: ByteStudio, hits: List<MusicTrack>? = null): StudioIdentity {
            val id = catalogId(track)
            if (id != null) return linked(track, album, library, studio, hits, id)
            if (!track.videoId.startsWith("nebula:")) return StudioIdentity(hint = "Missing catalogue song ID")
            // Addon-only releases have no source mapping. Search only after OK and never send the addon ID.
            val artist = track.artists.firstOrNull()
                ?: return StudioIdentity(hint = "Missing artist credit")
            if (!byteSafe(artist.name) || !byteSafe(track.title, 160)) return StudioIdentity(hint = "Unsupported song details")
            if (library?.channelMismatch == true) return StudioIdentity(hint = "Artist channel mismatch")
            val query = artist.name + " " + track.title
            if (hits == null) return StudioIdentity(hint = "OK to match catalogue and request", query = query)
            val record = track.albumTitle?.takeIf { it.isNotBlank() }
                ?: album?.takeIf { a -> a.tracks.any { it.videoId == track.videoId } }?.title
            val matches = hits.filter { hit ->
                val lead = hit.artists.firstOrNull()
                videoId.matches(hit.videoId) && hit.title.trim().equals(track.title.trim(), true) &&
                    lead != null && lead.name.trim().equals(artist.name.trim(), true) &&
                    (artist.browseId == null || lead.browseId == null || artist.browseId == lead.browseId) &&
                    (record.isNullOrBlank() || record.trim().equals(hit.albumTitle?.trim(), true)) &&
                    track.durationSeconds > 0 && hit.durationSeconds > 0 &&
                    kotlin.math.abs(track.durationSeconds - hit.durationSeconds) <= 3
            }
            val unique = matches.map { it.videoId }.distinct().singleOrNull()
                ?: return StudioIdentity(hint = if (matches.isEmpty()) "No matching recording · OK to retry"
                    else "Several recordings match · OK to retry", query = query)
            val candidate = matches.first()
            val source = candidate.copy(artists = track.artists + matches.flatMap { it.artists })
            return linked(source, null, library, studio, matches, unique)
        }

        private fun linked(track: MusicTrack, album: MusicAlbum?, library: LibraryArtist?,
                           studio: ByteStudio, hits: List<MusicTrack>?, id: String): StudioIdentity {
            fun blocked(reason: String) = StudioIdentity(hint = reason)
            if (!byteSafe(track.title, 160)) return blocked("Song title cannot be shared")
            val ownRecord = track.albumBrowseId?.takeIf { recordId.matches(it) }
            val parent = album?.takeIf { a ->
                recordId.matches(a.browseId) && (ownRecord == a.browseId ||
                    (ownRecord == null && a.tracks.any { it.videoId == track.videoId || it.videoId == id }))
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
            parent?.tracks?.filter { it.videoId == track.videoId || it.videoId == id }?.forEach { it.artists.forEach(::credit) }
            if (record != null && library != null && same(library.name) &&
                library.releases.any { it.ytBrowseId == record }) add(library.id)
            if (channels.isEmpty()) {
                studio.entries.filter { it.scope == "track" && it.key == id && same(it.artistName) }
                    .forEach { add(it.channel) }
                studio.requests.filter { it.song.video == id && same(it.song.artist.name) }
                    .forEach { add(it.song.artist.channel) }
            }
            if (channels.isEmpty()) {
                hits?.filter { it.videoId == id }?.forEach { it.artists.forEach(::credit) }
            }
            if (channels.size > 1) return blocked("Conflicting artist channels")
            val channel = channels.singleOrNull() ?: return StudioIdentity(
                hint = if (hits == null) "OK to verify song and request" else "No exact match · OK to retry",
                query = name + " " + track.title)
            if (library?.channelMismatch == true && library.id == channel)
                return blocked("Artist channel mismatch")
            val song = StudioSong(ByteArtistIdentity(name, channel), id, track.title,
                albumName, if (albumName.isEmpty()) "" else record.orEmpty())
            return if (song.valid()) StudioIdentity(song) else blocked("Check song details")
        }
    }
}
