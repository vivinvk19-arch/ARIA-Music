package com.devxrohan.smusic.playback

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SleepTimer(
    private val scope: CoroutineScope,
    val player: Player,
) : Player.Listener {
    private var sleepTimerJob: Job? = null
    private var originalVolume: Float? = null
    var triggerTime by mutableStateOf(-1L)
        private set
    var pauseWhenSongEnd by mutableStateOf(false)
        private set
    val isActive: Boolean
        get() = triggerTime != -1L || pauseWhenSongEnd

    /** Deadline and countdown are measured using the same monotonic clock. */
    fun remainingMillis(): Long = SleepTimerPolicy.remainingMillis(triggerTime, SystemClock.elapsedRealtime())

    fun start(minute: Int) {
        clear()
        if (minute == -1) {
            pauseWhenSongEnd = true
        } else if (minute > 0) {
            triggerTime = SystemClock.elapsedRealtime() + minute.toLong() * 60_000L
            sleepTimerJob =
                scope.launch {
                    while (true) {
                        val remaining = remainingMillis()
                        if (remaining == 0L) {
                            player.pause()
                            restoreVolume()
                            triggerTime = -1L
                            break
                        }
                        if (remaining <= SleepTimerPolicy.FADE_MS) {
                            if (originalVolume == null) originalVolume = player.volume
                            originalVolume?.let { player.volume = it * SleepTimerPolicy.fadeMultiplier(remaining) }
                        }
                        // Recompute after each suspension instead of accumulating tick drift.
                        delay(SleepTimerPolicy.nextDelayMillis(remaining))
                    }
                }
        }
    }

    private fun restoreVolume() {
        originalVolume?.let { player.volume = it }
        originalVolume = null
    }

    fun clear() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        restoreVolume()
        pauseWhenSongEnd = false
        triggerTime = -1L
    }

    override fun onMediaItemTransition(
        mediaItem: MediaItem?,
        reason: Int,
    ) {
        if (pauseWhenSongEnd) {
            pauseWhenSongEnd = false
            player.pause()
        }
    }

    override fun onPlaybackStateChanged(
        @Player.State playbackState: Int,
    ) {
        if (playbackState == Player.STATE_ENDED && pauseWhenSongEnd) {
            pauseWhenSongEnd = false
            player.pause()
        }
    }
}
