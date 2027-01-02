package com.nuvio.app.features.music.fanart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StageTreatmentProfileTest {
    @Test fun scopeAndInheritance() {
        assertNull(StageTreatmentProfile.resolve("Other", "Dummy", "Roads"))
        assertNull(StageTreatmentProfile.resolve(null, null, "Hi Ren"))
        val artist = StageTreatmentProfile.resolve(" Portishead ", null, null)!!
        val album = StageTreatmentProfile.resolve("PORTISHEAD", "Dummy", "Other")!!
        val track = StageTreatmentProfile.resolve("Portishead", "Dummy", "Roads")!!
        assertTrue(artist.light != album.light)
        assertEquals(album.light, track.light)
        assertEquals(artist.atmosphere, track.atmosphere)
        assertTrue(track.camera < album.camera)
        assertEquals("Blue hour", StageTreatmentProfile.resolve("Portishead", null, "Roadside")?.label)
    }

    @Test fun trackWinsAndRunIsUnchanged() {
        val history = StagePersonality.History()
        val run = history.begin(7L, "id") { StagePersonality.Production(StagePersonality.Signature.Theatre, 4, 2, 1) }
        run.observe(500L, 0)
        val profile = StageTreatmentProfile.resolve("Ren", "Sick Boi", "Hi Ren")!!
        val directed = run.production.copy(profile = profile)
        assertEquals(StageTreatmentProfile.Atmosphere.Dust, profile.atmosphere)
        assertEquals(run.production.code, directed.code)
        assertTrue(directed.camera < run.production.camera)
        assertTrue(directed.quietStart)
        assertEquals(profile.light, directed.accent)
        assertNull(run.production.profile)
        assertEquals(500L, history.begin(7L, "id") { error("restarted") }.elapsed)
    }
}
