package com.nuvio.app.features.music.library

import kotlinx.coroutines.*
import kotlin.test.*

class MusicBrainzWebGateTest {
    @Test fun parsesSecondsAndHttpDateAndNeverWrapsHugeHeader() {
        val now=java.time.ZonedDateTime.parse("Sat, 2 Jan 2027 09:50:00 GMT",java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
        assertEquals(120_000L,musicBrainzRetryAfter("120",now))
        assertEquals(60_000L,musicBrainzRetryAfter("Sat, 2 Jan 2027 09:51:00 GMT",now))
        assertEquals(0L,musicBrainzRetryAfter("Sat, 2 Jan 2027 09:49:59 GMT",now))
        assertEquals(Long.MAX_VALUE,musicBrainzRetryAfter("9999999999999999999999999",now))
        assertNull(musicBrainzRetryAfter("garbage",now))
        assertNull(musicBrainzRetryAfter("-1",now))
    }

    @Test fun concurrentRequestsShareOneCooldownAndNoRetryBeforeDeadline()=runBlocking {
        var now=100_000L; var calls=0
        val entered=CompletableDeferred<Unit>();val release=CompletableDeferred<Unit>()
        val gate=MusicBrainzWebGate(BackgroundAwarePacer(1100,{now},{now+=it}),{now},{now+=it})
        val first=async { gate.request(true) { calls++;entered.complete(Unit);release.await();MusicBrainzHttpResult(429,"","120") } }
        entered.await()
        val rest=(1..8).map { async { gate.request(it % 2 == 0) { calls++;MusicBrainzHttpResult(200,"{}" ,null) } } }
        release.complete(Unit)
        assertIs<MusicBrainzWebAnswer.Busy>(first.await())
        assertTrue(rest.awaitAll().all { it is MusicBrainzWebAnswer.Busy })
        assertEquals(1,calls)
        assertEquals(100_000L,now) // already queued requests spend no extra pacing gaps
        assertIs<MusicBrainzWebAnswer.Busy>(gate.request(false){calls++;null})
        now=219_999L
        assertIs<MusicBrainzWebAnswer.Busy>(gate.request(false){calls++;null})
        now=220_000L
        assertIs<MusicBrainzWebAnswer.Ok>(gate.request(false){calls++;MusicBrainzHttpResult(200,"{}",null)})
        assertEquals(2,calls)
    }

    @Test fun foregroundShort503MayRecoverWithoutBreakingDiscoverButBackgroundNeverRetries()=runBlocking {
        var now=100_000L;var calls=0
        val gate=MusicBrainzWebGate(BackgroundAwarePacer(1100,{now},{now+=it}),{now},{now+=it})
        assertIs<MusicBrainzWebAnswer.Ok>(gate.request(false){
            calls++;if(calls==1)MusicBrainzHttpResult(503,"","2") else MusicBrainzHttpResult(200,"ok",null)
        })
        assertEquals(2,calls);assertTrue(now>=102_000L)
        val first=assertIs<MusicBrainzWebAnswer.Busy>(gate.request(true){calls++;MusicBrainzHttpResult(503,"",null)})
        assertEquals(3,calls)
        assertTrue(first.until>now)
        now=first.until
        val second=assertIs<MusicBrainzWebAnswer.Busy>(gate.request(true){calls++;MusicBrainzHttpResult(503,"",null)})
        assertEquals(4,calls);assertTrue(second.until-now>=10_000L)
    }

    @Test fun cancellationDuringShortRetryLeavesCooldownAndDoesNotSendAnotherRequest()=runBlocking {
        var now=100_000L;var calls=0
        val sleeping=CompletableDeferred<Unit>()
        val gate=MusicBrainzWebGate(BackgroundAwarePacer(1100,{now},{now+=it}),{now},{sleeping.complete(Unit);awaitCancellation()})
        val job=launch { gate.request(false){calls++;MusicBrainzHttpResult(503,"","2")} }
        sleeping.await();job.cancelAndJoin()
        assertIs<MusicBrainzWebAnswer.Busy>(gate.request(true){calls++;null})
        assertEquals(1,calls)
    }
}
