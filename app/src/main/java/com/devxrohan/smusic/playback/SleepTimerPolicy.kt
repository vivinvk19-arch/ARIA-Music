package com.devxrohan.smusic.playback

/** Pure timing calculations; callers provide elapsed realtime, never wall-clock time. */
object SleepTimerPolicy {
    const val FADE_MS = 30_000L

    fun remainingMillis(deadline: Long, now: Long): Long =
        if (deadline < 0L) 0L else (deadline - now).coerceAtLeast(0L)

    fun fadeMultiplier(remainingMillis: Long): Float =
        remainingMillis.coerceIn(0L, FADE_MS).toFloat() / FADE_MS

    fun nextDelayMillis(remainingMillis: Long): Long =
        if (remainingMillis > FADE_MS) (remainingMillis - FADE_MS).coerceIn(1L, 5_000L)
        else remainingMillis.coerceIn(1L, 1_000L)
}
