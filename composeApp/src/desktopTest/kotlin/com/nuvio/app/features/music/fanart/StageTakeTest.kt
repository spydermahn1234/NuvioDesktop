package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.library.MusicLibrarySettings
import kotlinx.serialization.json.Json
import kotlin.test.*

class StageTakeTest {
    private val base = StagePersonality.Production(StagePersonality.Signature.Theatre, 42, 2, 76)
    private val choices = MusicLibrarySettings(stageUnleashed = true, stageEnvironment = "Grid",
        stageTypography = true, stageListening = true, stageCueSheets = true, wordSigns = false)
    private val gallery = listOf("private://one", "private://two")
    private val shots = ShotList(listOf(Shot(0, gallery[0], "opening"), Shot(12000, gallery[1], "chorus")))
    private val take = StageTake.capture(base.copy(code = 78), choices, 30000, shots)

    @Test fun choicesRoundTripWithoutPrivateSourceMaterial() {
        val key = requireNotNull(StageTake.key(StageCoachOwner("a", "one"), "song"))
        val prefs = choices.copy(stagePerformances = mapOf(key to take.encode()))
        val disk = Json.encodeToString(MusicLibrarySettings.serializer(), prefs)
        assertFalse(disk.contains("private://"))
        val loaded = Json.decodeFromString(MusicLibrarySettings.serializer(), disk)
        val restored = assertNotNull(StageTake.decode(loaded.stagePerformances[key]))
        assertEquals(take, restored)
        assertEquals(78, restored.production().code)
        val fresh = MusicLibrarySettings(reducedMotion = true, stageTaste = mapOf("Echo" to -1))
        val applied = restored.settings(fresh)
        assertTrue(applied.stageUnleashed && applied.stageListening && applied.stageCueSheets && applied.stageTypography)
        assertEquals("Grid", applied.stageEnvironment)
        assertTrue(applied.reducedMotion)
        assertFalse(applied.wordSigns)
        assertEquals(fresh.stageTaste, applied.stageTaste)
    }

    @Test fun savedTrackWinsUntilAnExplicitPreview() {
        assertEquals(1, StageTake.select(base, null, null, 1, null).edition)
        assertEquals(99, StageTake.select(base, null, 99, 1, null).code)
        assertEquals(78, StageTake.select(base, take, 99, 1, null).code)
        assertEquals(79, StageTake.select(base, take, 99, 1, 3).code)
        assertEquals(78, take.code)
        assertEquals(base, StageTake.select(base, null, null, null, null))
    }

    @Test fun timelineFollowsPlaybackAndOnlyUsesAvailableArt() {
        val replay = assertNotNull(take.timeline(gallery.reversed(), 30000))
        assertEquals(gallery[1], replay.at(12000)?.url)
        assertEquals(gallery[0], replay.at(11999)?.url)
        assertNull(take.timeline(gallery.take(1), 30000))
        assertNull(take.timeline(gallery, 60000))
        assertNull(take.timeline(gallery, 0))
    }

    @Test fun isolateOwnersAndIgnoreInvalidSnapshots() {
        val a = StageCoachOwner("a", "one")
        assertNotEquals(StageTake.key(a, "song"), StageTake.key(a.copy(profile = "two"), "song"))
        assertNotEquals(StageTake.key(a, "song"), StageTake.key(a.copy(account = "b"), "song"))
        assertNotEquals(StageTake.key(a, "song"), StageTake.key(a, "other"))
        assertNull(StageTake.key(null, "song"))
        assertNull(StageTake.key(a, " "))
        assertNull(StageTake.decode("broken"))
        assertNull(StageTake.decode(take.copy(code = 200).encode()))
        assertNull(StageTake.decode(take.copy(cuts = take.cuts.reversed()).encode()))
        assertNull(StageTake.decode(take.copy(signature = "Unknown").encode()))
    }
}
