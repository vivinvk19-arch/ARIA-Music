package com.devxrohan.smusic.aria

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.devxrohan.smusic.LocalDatabase
import java.time.LocalDateTime
import java.time.ZoneOffset

@Composable
fun AriaWrappedScreen(nav: NavController) {
    val db = LocalDatabase.current
    val context = LocalContext.current
    var period by remember { mutableStateOf("Year") }
    val since = remember(period) {
        val now = LocalDateTime.now()
        when (period) {
            "Day" -> now.toLocalDate().atStartOfDay()
            "Week" -> now.minusDays(7)
            "Month" -> now.minusMonths(1)
            else -> now.withDayOfYear(1).toLocalDate().atStartOfDay()
        }.toInstant(ZoneOffset.UTC).toEpochMilli()
    }
    val songs by remember(since) { db.mostPlayedSongsStats(since, limit = -1) }.collectAsState(emptyList())
    val artists by remember(since) { db.mostPlayedArtists(since, limit = 5) }.collectAsState(emptyList())
    val minutes = songs.sumOf { it.timeListened ?: 0L } / 60000
    val topSongs = songs.sortedByDescending { it.timeListened ?: 0L }.take(5)
    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = { nav.popBackStack() }) { Text("Back") }
        Text("ARIA Wrapped", style = MaterialTheme.typography.headlineMedium)
        Row { listOf("Day", "Week", "Month", "Year").forEach { item -> TextButton(onClick = { period = item }) { Text(if (period == item) "• $item" else item) } } }
        Text("$minutes minutes listened", style = MaterialTheme.typography.headlineSmall)
        Text("${songs.size} unique songs")
        Text("Top songs", style = MaterialTheme.typography.titleLarge)
        topSongs.forEachIndexed { index, song -> Text("${index + 1}. ${song.title}") }
        Text("Top artists", style = MaterialTheme.typography.titleLarge)
        artists.forEachIndexed { index, artist -> Text("${index + 1}. ${artist.title}") }
        if (songs.isEmpty()) Text("No recorded listening history for this period.")
        Button(onClick = {
            val summary = "My ARIA Wrapped ($period): $minutes minutes listened. Top song: ${topSongs.firstOrNull()?.title ?: "None yet"}"
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, summary), "Share ARIA Wrapped"))
        }) { Text("Share summary") }
        Spacer(Modifier.height(120.dp))
    }
}
