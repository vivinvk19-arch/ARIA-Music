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
    private val tamilTimer = Regex("""(?:இன்னும்\s+)?(\d+)\s*(நிமிடம்|நிமிடங்கள்|நிமிடத்தில்|நிமிடங்களில்|மணி|மணிநேரம்|மணி நேரம்|மணி நேரத்தில்|மணிநேரத்தில்)\s*(?:பிறகு\s+)?(?:இசையை\s+|பாடலை\s+)?நிறுத்து""")
    fun parse(input: String): AriaCommand {
        val raw = input.trim().trimEnd('.', '!', '?').trim().replace(Regex("""\s+"""), " ")
        val text = raw.lowercase(Locale.ROOT)
        when (text) {
            "pause", "pause music", "stop music", "நிறுத்து", "இசையை நிறுத்து", "பாடலை நிறுத்து" -> return AriaCommand.Pause
            "resume", "resume music", "continue playing", "play music", "தொடர்", "இசையை தொடர்", "பாடலை தொடர்" -> return AriaCommand.Resume
            "next", "next song", "skip", "skip song", "அடுத்த பாடல்", "அடுத்த பாடல் போடு" -> return AriaCommand.Next
            "previous", "previous song", "முந்தைய பாடல்", "முந்தைய பாடல் போடு" -> return AriaCommand.Previous
            "cancel sleep timer", "டைமரை ரத்து செய்", "டைமர் ரத்து செய்" -> return AriaCommand.CancelSleep
        }
        timer.matchEntire(text)?.let {
            val amount = it.groupValues[1].toLongOrNull() ?: return AriaCommand.Ask(raw)
            val hours = it.groupValues[2].startsWith("h")
            if (amount in 1..(if (hours) 24L else 1440L)) {
                return AriaCommand.Sleep((amount * if (hours) 60 else 1).toInt())
            }
            return AriaCommand.Ask(raw)
        }
        tamilTimer.matchEntire(text)?.let {
            val amount = it.groupValues[1].toLongOrNull() ?: return AriaCommand.Ask(raw)
            val hours = it.groupValues[2].startsWith("மணி")
            if (amount in 1..(if (hours) 24L else 1440L)) {
                return AriaCommand.Sleep((amount * if (hours) 60 else 1).toInt())
            }
            return AriaCommand.Ask(raw)
        }
        if (text.startsWith("create ") && text.contains("playlist")) return AriaCommand.Playlist(raw)
        for (prefix in listOf("recommend ", "suggest ", "பரிந்துரை ")) {
            if (text.startsWith(prefix)) return AriaCommand.Mood(raw.substring(prefix.length).trim())
        }
        if (text.startsWith("play ") && raw.length > 5) return AriaCommand.Search(raw.substring(5).trim(), true)
        if (text.startsWith("search for ") && raw.length > 11) return AriaCommand.Search(raw.substring(11).trim(), false)
        if (text.startsWith("search ") && raw.length > 7) return AriaCommand.Search(raw.substring(7).trim(), false)
        for (prefix in listOf("போடு ", "பாடு ")) {
            if (text.startsWith(prefix)) return AriaCommand.Search(raw.substring(prefix.length).trim(), true)
        }
        if (text.startsWith("தேடு ")) return AriaCommand.Search(raw.substring("தேடு ".length).trim(), false)
        if (text.endsWith(" பாடலை போடு")) {
            val query = raw.removeSuffix(" பாடலை போடு").trim()
            if (query.isNotBlank()) return AriaCommand.Search(query, true)
        }
        if (text.endsWith(" பாடலை தேடு")) {
            val query = raw.removeSuffix(" பாடலை தேடு").trim()
            if (query.isNotBlank()) return AriaCommand.Search(query, false)
        }
        return AriaCommand.Ask(raw)
    }
}
