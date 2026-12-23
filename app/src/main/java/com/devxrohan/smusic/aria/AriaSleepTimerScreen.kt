package com.devxrohan.smusic.aria

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.devxrohan.smusic.LocalPlayerConnection
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun AriaSleepTimerScreen(nav: NavController) {
    val connection = LocalPlayerConnection.current
    val timer = connection?.service?.sleepTimer
    var minutes by remember { mutableFloatStateOf(30f) }
    var remaining by remember { mutableLongStateOf(0L) }
    LaunchedEffect(timer?.triggerTime, timer?.pauseWhenSongEnd) {
        while (timer?.isActive == true) {
            remaining = if (timer.pauseWhenSongEnd) {
                ((connection?.player?.duration ?: 0L) - (connection?.player?.currentPosition ?: 0L)).coerceAtLeast(0L)
            } else (timer.triggerTime - System.currentTimeMillis()).coerceAtLeast(0L)
            delay(1000L)
        }
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = { nav.popBackStack() }) { Text("Back") }
        Text("Sleep timer", style = MaterialTheme.typography.headlineMedium)
        if (timer == null) {
            Text("Open a song first to connect the music player.")
        } else {
            if (timer.isActive) {
                Text(if (timer.pauseWhenSongEnd) "Stopping at the end of this song" else "${remaining / 60000} min ${(remaining / 1000) % 60} sec remaining")
                OutlinedButton(onClick = { timer.clear() }) { Text("Cancel timer") }
            } else Text("Stop music automatically after your selected time.")
            Text("${minutes.roundToInt()} minutes")
            Slider(value = minutes, onValueChange = { minutes = it }, valueRange = 5f..120f, steps = 22)
            Button(onClick = { timer.start(minutes.roundToInt()) }) { Text("Start timer") }
            OutlinedButton(onClick = { timer.start(-1) }) { Text("End of song") }
            Text("Timed playback fades out over the final 30 seconds.", style = MaterialTheme.typography.bodySmall)
        }
    }
}
