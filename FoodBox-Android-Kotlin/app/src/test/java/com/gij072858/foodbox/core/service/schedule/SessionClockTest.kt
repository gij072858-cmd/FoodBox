package com.gij072858.foodbox.core.service.schedule

import com.gij072858.foodbox.core.data.ColumnJson
import com.gij072858.foodbox.core.data.FoodBoxJson
import com.gij072858.foodbox.core.domain.HangSnapshot
import com.gij072858.foodbox.core.domain.RunSession
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionClockTest {
    @Test fun pauseAndRestoreUsePersistedMilliseconds() {
        val original = RunSession(recipeIds = listOf(1), startedAtMs = 1_000_000,
            hang = listOf(HangSnapshot(line = 0, title = "汤", endAtMs = 1_120_000, totalMs = 120_000)))
        val paused = SessionClock.toggleRun(original, 1_030_000)
        val frozen = paused.copy(hang = paused.hang.map { SessionClock.toggleHang(it, 1_030_000) })
        val raw = ColumnJson.encodeToString(RunSession.serializer(), frozen)
        val restored = FoodBoxJson.decodeFromString(RunSession.serializer(), raw)
        assertEquals(30, restored.elapsedSeconds(1_070_000))
        assertEquals(90_000, SessionClock.remainingMs(restored.hang.single(), 1_070_000))
        val resumed = SessionClock.toggleRun(restored, 1_070_000)
        assertEquals(40_000, resumed.pausedForMs)
        assertEquals(40, resumed.elapsedSeconds(1_080_000))
    }

    @Test fun runPausePreservesAnIndividuallyPausedTimer() {
        val session = RunSession(recipeIds = listOf(1), startedAtMs = 1_000_000,
            hang = listOf(
                HangSnapshot(line = 0, endAtMs = 1_120_000, totalMs = 120_000),
                HangSnapshot(line = 1, paused = true, remainingMs = 75_000, totalMs = 120_000),
            ))
        val paused = SessionClock.toggleRunWithHangs(session, 1_030_000)
        assertEquals(90_000, SessionClock.remainingMs(paused.hang[0], 1_050_000))
        assertEquals(75_000, SessionClock.remainingMs(paused.hang[1], 1_050_000))
        val restored = FoodBoxJson.decodeFromString(RunSession.serializer(),
            ColumnJson.encodeToString(RunSession.serializer(), paused))
        val resumed = SessionClock.toggleRunWithHangs(restored, 1_070_000)
        assertEquals(90_000, SessionClock.remainingMs(resumed.hang[0], 1_070_000))
        assertEquals(true, resumed.hang[1].paused)
        assertEquals(75_000, SessionClock.remainingMs(resumed.hang[1], 1_070_000))
    }
}
