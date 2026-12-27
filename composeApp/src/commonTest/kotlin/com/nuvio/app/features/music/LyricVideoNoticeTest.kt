package com.nuvio.app.features.music

import com.nuvio.app.features.trailer.TrailerPlaybackSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** fork:video-bot-check - a video that YouTube refuses is not a video that does not exist. */
class LyricVideoNoticeTest {
    private fun playable(lyricVideo: Boolean, refused: Boolean = false) = MusicResolution.Playable(
        track = MusicTrack(videoId = "Z74NtsyqFcU", title = "Leave Me Alone", artists = emptyList(), durationSeconds = 280, trackNumber = 11, isAvailable = true),
        mode = MusicPlayMode.Video,
        videoId = "Z74NtsyqFcU",
        source = TrailerPlaybackSource(videoUrl = "https://example.com/a"),
        viaCounterpart = false,
        lyricVideo = lyricVideo,
        videoRefused = refused,
    )

    @Test
    fun theStageSaysWhyThereIsNoPicture() {
        assertNull(playable(lyricVideo = false).lyricVideoNotice)
        assertEquals("No official video, showing lyrics", playable(lyricVideo = true).lyricVideoNotice)
        assertEquals("YouTube refused the video", playable(lyricVideo = true, refused = true).lyricVideoNotice)
    }
}
