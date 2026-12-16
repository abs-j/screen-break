package com.screenbreak

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

private class FakeStats : StatsSink {
    data class Rec(val kind: Kind, val outcome: Outcome, val seconds: Int)
    val records = mutableListOf<Rec>()
    override fun record(kind: Kind, outcome: Outcome, atMs: Long, seconds: Int) {
        records += Rec(kind, outcome, seconds)
    }
    fun count(kind: Kind, outcome: Outcome) = records.count { it.kind == kind && it.outcome == outcome }
}

private class Harness(val config: EngineConfig = EngineConfig()) {
    val stats = FakeStats()
    val due = mutableListOf<Kind>()
    var now = 1_000_000_000L
    val engine = BreakEngine({ config }, stats) { due += it }

    fun on(seconds: Int, media: Boolean = false) { repeat(seconds) { now += 1000; engine.tick(now, 1.0, media) } }
    fun touch() { engine.userActivity(now) }
    fun screenOff(seconds: Int) {
        engine.screenOff(now)
        now += seconds * 1000L
        engine.screenOn(now)
    }
    fun left() = engine.breakRemainingSec(now)
}

private const val GAP = 20 * 60

class BreakEngineTest {
    @Test fun `a session is 30s eyes, 1m mindfulness, then 2m stretch and water`() {
        val h = Harness(); h.on(GAP - 1); assertTrue(h.due.isEmpty())
        h.on(1); assertEquals(30, h.left())
        h.engine.complete(h.now); h.on(GAP); assertEquals(60, h.left())
        h.engine.complete(h.now); h.on(GAP); assertEquals(120, h.left())
        h.engine.complete(h.now); h.on(GAP)
        assertEquals(listOf(Kind.EYE, Kind.MINDFUL, Kind.STRETCH, Kind.EYE), h.due)
    }

    @Test fun `a break stops at zero and waits for a tap`() {
        val h = Harness(); h.on(GAP); h.on(37); assertEquals(0, h.left())
        h.on(3600)
        assertEquals(listOf(Kind.EYE), h.due)
        assertEquals(0.0, h.engine.elapsed, 0.01)
        h.engine.complete(h.now)
        assertEquals(1, h.stats.count(Kind.EYE, Outcome.TAKEN))
        assertEquals(30, h.stats.records.single().seconds)
        h.on(GAP - 1); assertEquals(1, h.due.size)
    }

    @Test fun `skip moves on`() {
        val h = Harness(); h.on(GAP); h.engine.skip(h.now)
        assertEquals(1, h.stats.count(Kind.EYE, Outcome.SKIPPED))
        assertEquals(Kind.MINDFUL, h.engine.nextKind)
    }

    @Test fun `a break can be snoozed only once and returns 50 percent longer`() {
        val h = Harness(EngineConfig(snoozeSec = 300)); h.on(GAP); h.engine.snooze(h.now)
        assertEquals(300.0, h.engine.snoozeRemainingSec!!, 0.01)
        assertFalse(h.engine.canSnooze)
        h.on(300)
        assertEquals(listOf(Kind.EYE, Kind.EYE), h.due)
        assertEquals(45, h.left())
        assertFalse(h.engine.canSnooze)
        h.engine.complete(h.now); h.on(GAP)
        assertTrue(h.engine.canSnooze)
    }

    @Test fun `pre-break countdown activates inside configured window up to 1 minute`() {
        val h = Harness(EngineConfig(preBreakPillSec = 30))
        h.on(GAP - 35)
        assertNull(h.engine.preBreakRemainingSec)
        h.on(10)
        assertEquals(25.0, h.engine.preBreakRemainingSec!!, 0.01)
        assertTrue(h.engine.canSnoozeUpcoming)
        h.engine.snoozeUpcoming(h.now)
        assertTrue(h.engine.snoozed)
        assertFalse(h.engine.canSnoozeUpcoming)

        val h60 = Harness(EngineConfig(preBreakPillSec = 60))
        h60.on(GAP - 50)
        assertEquals(50.0, h60.engine.preBreakRemainingSec!!, 0.01)
    }

    @Test fun `on demand and restart`() {
        val h = Harness(); h.engine.trigger(Kind.STRETCH, h.now)
        h.engine.trigger(Kind.EYE, h.now)
        assertEquals(Kind.STRETCH, h.engine.pending)
        h.engine.complete(h.now); assertEquals(Kind.EYE, h.engine.nextKind)
        h.on(GAP); h.engine.complete(h.now); h.engine.resetSession(h.now)
        assertEquals(Kind.EYE, h.engine.nextKind)
    }

    @Test fun `no time counts while paused or the screen is off`() {
        val h = Harness(); h.on(100); h.engine.screenOff(h.now); h.on(500)
        assertEquals(100.0, h.engine.elapsed, 0.01)
        h.now += 300_000; h.engine.screenOn(h.now); h.engine.paused = true; h.on(50)
        assertEquals(0.0, h.engine.elapsed, 0.01)   // that absence was a rest
    }

    @Test fun `short absence pauses, a longer one restarts the stretch`() {
        val h = Harness(); h.on(100); h.screenOff(10)
        assertEquals(100.0, h.engine.elapsed, 0.01)
        h.screenOff(290)
        assertEquals(100.0, h.engine.elapsed, 0.01)
        h.screenOff(310)
        assertEquals(0.0, h.engine.elapsed, 0.01)
    }

    @Test fun `a long absence starts a fresh session`() {
        val h = Harness(); h.on(GAP); h.engine.complete(h.now); h.screenOff(16 * 60)
        assertEquals(Kind.EYE, h.engine.nextKind)
    }

    @Test fun `an open break survives absence, and a tap afterwards restarts the session`() {
        val h = Harness(); h.on(GAP); h.screenOff(16 * 60)
        assertTrue(h.engine.isOnBreak)
        h.engine.complete(h.now)
        assertEquals(Kind.EYE, h.engine.nextKind)
    }

    @Test fun `resting through a snooze counts as taken`() {
        val h = Harness(); h.on(GAP); h.engine.snooze(h.now); h.screenOff(310)
        assertEquals(1, h.stats.count(Kind.EYE, Outcome.TAKEN))
        assertEquals(Kind.MINDFUL, h.engine.nextKind)
    }
}

class SmartModeTest {
    private fun smart() = Harness(EngineConfig(smart = true, idleSec = 120))

    @Test fun `video keeps counting with no touches`() {
        val h = smart(); h.on(600, media = true)
        assertEquals(600.0, h.engine.elapsed, 0.01)
    }

    @Test fun `no touch and no video pauses, and 5 minutes restarts the stretch`() {
        val h = smart(); h.on(100); h.touch(); h.on(310)
        assertTrue(h.engine.isIdle)
        h.touch(); h.on(1)
        assertEquals(1.0, h.engine.elapsed, 0.01)
    }

    @Test fun `answering a break counts as activity`() {
        val h = smart(); h.on(GAP, media = true); h.on(300)
        h.engine.complete(h.now); h.on(30)
        assertFalse(h.engine.isIdle)
        assertEquals(30.0, h.engine.elapsed, 0.01)
        assertEquals(Kind.MINDFUL, h.engine.nextKind)
    }
}

class CallTest {
    private fun Harness.call(seconds: Int) = repeat(seconds) { now += 1000; engine.tick(now, 1.0, inCall = true) }

    @Test fun `a due break waits for the call to end`() {
        val h = Harness(EngineConfig(smart = true)); h.on(GAP - 10, media = true); h.call(1800)
        assertTrue(h.due.isEmpty()); assertTrue(h.engine.held)
        h.on(1); assertEquals(30, h.left()); assertFalse(h.engine.held)
    }

    @Test fun `a call closes an unfinished break, which starts again afterwards`() {
        val h = Harness(); h.on(GAP + 5); h.call(60)
        assertFalse(h.engine.isOnBreak); assertEquals(Kind.EYE, h.engine.pending)
        h.on(1); assertEquals(30, h.left()); assertTrue(h.engine.canSnooze)
    }

    @Test fun `a call ends a finished break as taken`() {
        val h = Harness(); h.on(GAP + 40); h.call(1)
        assertEquals(1, h.stats.count(Kind.EYE, Outcome.TAKEN))
    }

    @Test fun `a break does not open on the lock screen`() {
        val h = Harness(); h.on(GAP - 1)
        repeat(20) { h.now += 1000; h.engine.tick(h.now, 1.0, locked = true) }
        assertTrue(h.due.isEmpty())
        h.on(1); assertEquals(listOf(Kind.EYE), h.due)
    }

    @Test fun `quiet reading still brings breaks`() {
        val h = Harness(EngineConfig(smart = true, idleSec = 120))
        repeat(55) { h.on(130); h.touch(); h.on(1); if (h.engine.isOnBreak) h.engine.complete(h.now) }
        assertTrue(h.due.size >= 5)
    }
}

class WordsTest {
    @Test fun `countdown clock`() {
        assertEquals("0:20", breakClock(20))
        assertEquals("2:05", breakClock(125))
    }

    @Test fun `no skips gives no summary`() {
        assertEquals(null, skippedSummary(DayStats(eyeTaken = 3)))
    }

    @Test fun `summary lists skips`() {
        assertEquals(
            "Skipped today: 2 eye, 1 stretch. This one is a fresh chance.",
            skippedSummary(DayStats(eyeSkipped = 2, stretchSkipped = 1)),
        )
    }

    @Test fun `snooze label`() {
        assertEquals("Snooze 5 min · comes back as 45 seconds", Snooze.label(5, 45))
    }
}

class TipsAndWindDownTest {
    @Test fun `tips rotate and wrap`() {
        assertEquals(Tips.stretches[0], Tips.pick(Tips.stretches, Tips.stretches.size))
        assertEquals(Tips.stretches.last(), Tips.pick(Tips.stretches, -1))
    }

    @Test fun `wind-down target`() {
        assertEquals(21 * 60 + 30, WindDown.targetMinutes(22 * 60 + 30, 60))
        assertEquals(23 * 60 + 30, WindDown.targetMinutes(30, 60))
    }

    @Test fun `next wind-down trigger is today if still ahead, else tomorrow`() {
        val zone = ZoneId.of("UTC")
        val bed = 22 * 60 + 30
        fun at(h: Int, m: Int) = ZonedDateTime.of(2026, 3, 10, h, m, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(at(21, 30), WindDown.nextTriggerMs(at(9, 0), bed, 60, zone))
        val tomorrow = ZonedDateTime.of(2026, 3, 11, 21, 30, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(tomorrow, WindDown.nextTriggerMs(at(21, 30), bed, 60, zone))
        assertEquals(tomorrow, WindDown.nextTriggerMs(at(23, 0), bed, 60, zone))
    }
}
