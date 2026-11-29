package com.gij072858.foodbox.core.service.schedule

import com.gij072858.foodbox.core.domain.HangSnapshot
import com.gij072858.foodbox.core.domain.RunSession

object SessionClock {
    fun remainingMs(timer: HangSnapshot, nowMs: Long): Long =
        if (timer.paused) timer.remainingMs.coerceAtLeast(0)
        else ((timer.endAtMs.takeIf { it > 0 } ?: timer.endAt * 1000) - nowMs).coerceAtLeast(0)

    fun toggleRun(session: RunSession, nowMs: Long): RunSession =
        if (session.paused) session.copy(paused = false,
            pausedForMs = session.pausedForMs + (nowMs - session.pauseStartedAtMs).coerceAtLeast(0),
            pauseStartedAtMs = 0, updatedAtMs = nowMs)
        else session.copy(paused = true, pauseStartedAtMs = nowMs, updatedAtMs = nowMs)

    fun toggleRunWithHangs(session: RunSession, nowMs: Long): RunSession =
        toggleRun(session, nowMs).copy(hang = session.hang.map { timer ->
            when {
                session.paused && timer.pausedByRun -> toggleHang(timer, nowMs)
                session.paused || timer.paused -> timer
                else -> toggleHang(timer, nowMs).copy(pausedByRun = true)
            }
        })

    fun toggleHang(timer: HangSnapshot, nowMs: Long): HangSnapshot =
        if (timer.paused) timer.copy(paused = false, endAtMs = nowMs + timer.remainingMs,
            remainingMs = 0, pausedByRun = false)
        else timer.copy(paused = true, remainingMs = remainingMs(timer, nowMs))

    fun clockText(seconds: Int): String = "%02d:%02d".format(seconds.coerceAtLeast(0) / 60, seconds.coerceAtLeast(0) % 60)
}
