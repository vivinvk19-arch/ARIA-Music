package com.devxrohan.smusic.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class SleepTimerPolicyTest {
    @Test fun deadlineNeverReturnsNegative() {
        assertEquals(60_000L, SleepTimerPolicy.remainingMillis(160_000L, 100_000L))
        assertEquals(0L, SleepTimerPolicy.remainingMillis(160_000L, 170_000L))
        assertEquals(0L, SleepTimerPolicy.remainingMillis(-1L, 100_000L))
    }

    @Test fun finalThirtySecondsFadeLinearly() {
        assertEquals(1f, SleepTimerPolicy.fadeMultiplier(60_000L), 0.0001f)
        assertEquals(1f, SleepTimerPolicy.fadeMultiplier(30_000L), 0.0001f)
        assertEquals(0.5f, SleepTimerPolicy.fadeMultiplier(15_000L), 0.0001f)
        assertEquals(0f, SleepTimerPolicy.fadeMultiplier(0L), 0.0001f)
    }

    @Test fun ticksDoNotOvershootFadeBoundaryOrDeadline() {
        assertEquals(5_000L, SleepTimerPolicy.nextDelayMillis(60_000L))
        assertEquals(200L, SleepTimerPolicy.nextDelayMillis(30_200L))
        assertEquals(1_000L, SleepTimerPolicy.nextDelayMillis(15_000L))
        assertEquals(100L, SleepTimerPolicy.nextDelayMillis(100L))
    }
}
