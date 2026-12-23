package com.devxrohan.smusic.aria

import java.util.Locale

sealed interface AriaCommand {
    data object Pause : AriaCommand
    data object Resume : AriaCommand
    data object Next : AriaCommand
    data object Previous : AriaCommand
    data object CancelSleep : AriaCommand
    data class Sleep(val minutes: Int) : AriaCommand
    data class Search(val query: String, val autoplay: Boolean) : AriaCommand
    data class Playlist(val description: String) : AriaCommand
    data class Mood(val description: String) : AriaCommand
    data class Ask(val prompt: String) : AriaCommand
}

object AriaCommandParser {
    private val timer = Regex("""(?:stop(?: music)? after|sleep(?: timer)?(?: for)?|set sleep timer(?: for)?|play(?: music)? for)\s+(\d+)\s*(minutes?|mins?|hours?|hrs?)""")
    fun parse(input: String): AriaCommand {
        val raw = input.trim()
        val text = raw.lowercase(Locale.ROOT).trimEnd('.', '!', '?')
        when (text) {
            "pause", "pause music", "stop music", "நிறுத்து" -> return AriaCommand.Pause
            "resume", "resume music", "continue playing" -> return AriaCommand.Resume
            "next", "next song", "skip", "skip song", "அடுத்த பாடல்" -> return AriaCommand.Next
            "previous", "previous song" -> return AriaCommand.Previous
            "cancel sleep timer" -> return AriaCommand.CancelSleep
        }
        timer.matchEntire(text)?.let {
            val amount = it.groupValues[1].toLongOrNull() ?: return AriaCommand.Ask(raw)
            val hours = it.groupValues[2].startsWith("h")
            if (amount in 1..(if (hours) 24L else 1440L)) {
                return AriaCommand.Sleep((amount * if (hours) 60 else 1).toInt())
            }
            return AriaCommand.Ask(raw)
        }
        if (text.startsWith("create ") && text.contains("playlist")) return AriaCommand.Playlist(raw)
        if (text.startsWith("recommend ") || text.startsWith("suggest ")) return AriaCommand.Mood(raw)
        if (text.startsWith("play ") && raw.length > 5) return AriaCommand.Search(raw.substring(5).trim(), true)
        if (text.startsWith("search for ") && raw.length > 11) return AriaCommand.Search(raw.substring(11).trim(), false)
        return AriaCommand.Ask(raw)
    }
}
