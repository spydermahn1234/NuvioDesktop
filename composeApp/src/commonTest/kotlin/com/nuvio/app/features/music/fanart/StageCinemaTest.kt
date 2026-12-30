package com.nuvio.app.features.music.fanart

import com.nuvio.app.features.music.fanart.StageCinema.Beat
import com.nuvio.app.features.music.fanart.FanartDirector.Act
import com.nuvio.app.features.music.fanart.FanartShowRules.Kind
import com.nuvio.app.features.music.fanart.FanartShowRules.Scene
import com.nuvio.app.features.music.fanart.FanartShowRules.Word
import com.nuvio.app.features.music.visualiser.SectionKind
import com.nuvio.app.features.music.visualiser.SongSection
import com.nuvio.app.features.music.visualiser.SongShape
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StageCinemaTest {
    private val parts = listOf(
        SongSection(0, 8_000, SectionKind.Intro),
        SongSection(8_000, 32_000, SectionKind.Verse),
        SongSection(32_000, 48_000, SectionKind.Chorus),
        SongSection(48_000, 60_000, SectionKind.Instrumental),
        SongSection(60_000, 80_000, SectionKind.Verse),
        SongSection(80_000, 101_000, SectionKind.Chorus),
        SongSection(101_000, 110_000, SectionKind.Outro),
    )
    private val shape = SongShape(parts, drops=listOf(32_000L, 66_000L, 67_000L, 80_000L), builds=listOf(26_000L..32_000L), quiet=listOf(50_000L..55_000L))
    private val plan = StageCinema.plan(shape,110_000)

    @Test fun sectionsCreateAnArcUsingActualMusicalEvidence() {
        assertEquals(listOf(Beat.Intro, Beat.Verse, Beat.Build, Beat.Chorus, Beat.Break, Beat.Verse, Beat.Finale, Beat.Outro),plan.cues.map{it.beat})
        assertEquals(0L,plan.cues.first().startMs)
        assertEquals(110_000L,plan.cues.last().endMs)
        assertTrue(plan.cues.zipWithNext().all{(a,b)->a.endMs==b.startMs})
    }

    @Test fun quietUnknownAndReducedNeverInventAChorusOrDrop() {
        val unknown=StageCinema.plan(SongShape(emptyList(), drops=listOf(1_000L,2_000L)),15_000)
        assertEquals(Beat.Break,unknown.beat(1_000))
        assertTrue(unknown.impacts.isEmpty())
        val zero=StageCinema.plan(shape,0)
        assertTrue(zero.cues.isEmpty())
        assertEquals(StageCinema.Lens.Still,zero.frame(5_000).lens)
        val reduced=plan.frame(31_000,1f,1f,1f,true)
        assertEquals(StageCinema.Lens.Still,reduced.lens)
        assertEquals(0f,reduced.kick)
        assertEquals(1f,reduced.light)
    }

    @Test fun onePunctuationNotADoubleChorusFlash() {
        assertEquals(listOf(66_000L),plan.impacts)
        assertNull(plan.impactAt(32_050,900))
        assertEquals(66_000L,plan.impactAt(66_100,900))
        assertNull(plan.impactAt(66_900,900))
    }

    @Test fun aSingleChorusIsNotAutomaticallyAFinale() {
        val one=StageCinema.plan(SongShape(listOf(SongSection(0,30_000,SectionKind.Chorus))),30_000)
        assertEquals(Beat.Chorus,one.beat(20_000))
    }

    @Test fun everyPoseIsDeterministicAndBoundedAndTheLensIsContinuous() {
        for (at in 0L..110_000L step 16) {
            val a=plan.frame(at); val b=plan.frame(at+16)
            assertTrue(a.lens.push in 0f..0.20f && abs(a.lens.x)<=50f && a.light in 0.68f..1.06f,"$a")
            assertTrue(abs(a.lens.push-b.lens.push)<0.008f && abs(a.lens.x-b.lens.x)<2f,"$at $a $b")
        }
        assertEquals(plan.frame(45_000),StageCinema.plan(shape,110_000).frame(45_000))
        assertEquals(plan.frame(45_000),plan.frame(45_000))
        assertTrue(plan.frame(31_900).lens.push > plan.frame(34_000).lens.push)
    }

    @Test fun audioBreathIsBoundedAndQuietPartActuallyBreathes() {
        assertEquals(0f,plan.frame(52_000,1f,1f,1f).kick)
        assertEquals(plan.frame(52_000).lens,plan.frame(52_000,1f,1f,1f).lens)
        assertTrue(plan.frame(40_000,1f).kick>plan.frame(20_000,1f).kick)
        val bad=plan.frame(40_000,Float.NaN,Float.POSITIVE_INFINITY,-1f)
        assertEquals(0f,bad.kick); assertTrue(bad.lens.push.isFinite())
        assertEquals(StageCinema.Lens.Still,plan.frame(40_000).flat(0f))
    }

    @Test fun lateAnalysisKeepsCurrentAndEarlierPosesStable() {
        val old=StageCinema.plan(SongShape(parts),110_000)
        val revised=StageCinema.revise(old,plan,19_000)
        for(t in 0L..21_000 step 100) assertEquals(old.frame(t),revised.frame(t),"at $t")
        assertEquals(old.frame(25_999).lens,revised.frame(25_999).lens)
        assertTrue(abs(revised.frame(25_999).lens.push-revised.frame(26_000).lens.push)<0.001f)
        assertEquals(Beat.Build,revised.beat(28_000))
    }

    @Test fun lyricPhrasesSettleAndAllowTimeToRead() {
        assertEquals(StageCinema.Lens.Still,StageCinema.phrase(Beat.Verse,1f,0f,false))
        assertEquals(StageCinema.Lens.Still,StageCinema.phrase(Beat.Finale,0f,1f,true))
        assertFalse(plan.allowsAccent(51_000,53_000,null))
        assertFalse(plan.allowsAccent(65_500,66_900,null))
        assertFalse(plan.allowsAccent(21_000,21_500,null))
        assertFalse(plan.allowsAccent(21_000,23_000,19_000))
        assertTrue(plan.allowsAccent(88_000,90_000,84_000))
    }

    @Test fun approvedDirectorKeepsRapAndLovedWordsWhileReducingDecorativeClashes() {
        val scenes=(0..19).map { i ->
            val from = 80_100L + i * 1_000L
            Scene(Kind.Line,from-300,from+1_200,listOf(Word("test",from,from+550),Word("word",from+550,from+1_100)))
        }
        val old=FanartDirector.plan(scenes,shape,extras=StageExtras(person=true,choruses=Growth.of(shape))){_,_->0}
        val fresh=FanartDirector.plan(scenes,shape,loved=setOf(3),extras=StageExtras(person=true,choruses=Growth.of(shape)),cinema=plan){_,_->0}
        assertEquals(Act.Loved,fresh.acts[3])
        val decorative=fresh.acts.indices.filter{fresh.acts[it] in StageExtras.FINALE}
        assertTrue(decorative.zipWithNext().all{(a,b)->scenes[b].words.first().fromMs-scenes[a].words.first().fromMs>=3_200L})
        assertTrue(fresh.acts.count{it==Act.Poster}>=old.acts.count{it==Act.Poster})
    }

    @Test fun exactSectionWipeRetainsDefaultLegacyLead() {
        val legacy=FanartShowRules.choruses(parts,110_000)
        val exact=FanartShowRules.choruses(parts,110_000,leadMs=0L)
        assertEquals(32_000L,exact.first().first)
        assertTrue(legacy.first().first<exact.first().first)
        assertNull(FanartShowRules.pink(exact,31_999))
        assertNotNull(FanartShowRules.pink(exact,32_260))
    }
    @Test fun repeatingChorusReturnsToAMotifWithoutStealingTheFinalCloseUp() {
        val all = listOf("opening", "hook", "close", "room", "dark", "wide")
        fun image(person: Boolean, face: Float, light: Float) = PictureFacts(person,
            if (face > 0f) listOf(FanartShowRules.Box(0.4f,0.2f,0.4f+face*0.4f,0.2f+face)) else emptyList(),light,0.3f,1600,900)
        val facts=mapOf("opening" to image(false,0f,.4f),"hook" to image(true,.20f,.8f),"close" to image(true,.43f,.7f),"room" to image(false,0f,.3f),"dark" to image(true,.1f,.1f),"wide" to image(false,0f,.8f))
        val s = SongShape(listOf(
            SongSection(0,24_000,SectionKind.Verse),SongSection(24_000,44_000,SectionKind.Chorus),
            SongSection(44_000,72_000,SectionKind.Verse),SongSection(72_000,92_000,SectionKind.Chorus),
            SongSection(92_000,116_000,SectionKind.Verse),SongSection(116_000,136_000,SectionKind.Chorus),
            SongSection(136_000,160_000,SectionKind.Outro)))
        val lines=List(40) { i -> val t=i*4_000L+300; Scene(Kind.Line,t-300,t+3_600,listOf(Word("form",t,t+650),Word("light",t+650,t+1_300))) }
        val shots=assertNotNull(ShotRules.plan(lines,s,all,"opening",facts,cinematic=true))
        assertEquals(shots.at(32_000)?.url,shots.at(80_000)?.url)
        assertEquals("close",shots.at(124_000)?.url)
        assertTrue(shots.shots.zipWithNext().all{(a,b)->a.url!=b.url && b.fromMs-a.fromMs>=ShotRules.APART_MS})
    }

    @Test fun existingExplicitLyricDirectionIsNotReplacedByCinematicStyling() {
        val scenes = List(6) { i -> val t=80_300L+i*3_000L; Scene(Kind.Line,t-300,t+1_550,listOf(Word("glow",t,t+600),Word("again",t+600,t+1_100))) }
        val directed=FanartDirector.plan(scenes,shape,wishes=mapOf(2 to Act.Burn),extras=StageExtras(person=true,choruses=Growth.of(shape)),cinema=plan){_,_->0}
        assertEquals(Act.Burn,directed.acts[2])
    }

    @Test fun finaleRevealsPhotoThroughARealHeldWord() {
        val scenes = List(6) { i -> val t=80_300L+i*3_000L; Scene(Kind.Line,t-300,t+2_600,listOf(Word("glow",t,t+600),Word("again",t+600,t+(if(i==5) 2_400 else 1_100),i==5))) }
        val directed=FanartDirector.plan(scenes,shape,extras=StageExtras(person=true,choruses=Growth.of(shape)),cinema=plan){_,_->0}
        assertEquals(Act.Window,directed.acts.last())
        val withoutArt=FanartDirector.plan(scenes,shape,extras=StageExtras(person=false,choruses=Growth.of(shape)),cinema=plan){_,_->0}
        assertFalse(withoutArt.acts.last()==Act.Window)
    }

    @Test fun briefSectionChangesCannotFlashBrightnessOrPercussion() {
        val short=StageCinema.plan(SongShape(listOf(SongSection(0,10_000,SectionKind.Verse),
            SongSection(10_000,10_200,SectionKind.Chorus),SongSection(10_200,10_400,SectionKind.Instrumental),SongSection(10_400,20_000,SectionKind.Verse))),20_000)
        for(at in 9_980L..10_500L step 10) {
            val a=short.frame(at,1f,1f,1f); val b=short.frame(at+10,1f,1f,1f)
            assertTrue(abs(a.light-b.light)<0.015f && abs(a.kick-b.kick)<0.02f, "$at $a $b")
        }
    }

}
