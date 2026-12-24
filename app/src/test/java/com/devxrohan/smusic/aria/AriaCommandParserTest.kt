package com.devxrohan.smusic.aria

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AriaCommandParserTest {
    @Test fun playbackCommands() {
        assertEquals(AriaCommand.Pause, AriaCommandParser.parse("  PAUSE music! "))
        assertEquals(AriaCommand.Resume, AriaCommandParser.parse("play music"))
        assertEquals(AriaCommand.Next, AriaCommandParser.parse("அடுத்த பாடல் போடு"))
        assertEquals(AriaCommand.Previous, AriaCommandParser.parse("முந்தைய பாடல்"))
        assertEquals(AriaCommand.Pause, AriaCommandParser.parse("பாடலை நிறுத்து"))
        assertEquals(AriaCommand.Resume, AriaCommandParser.parse("இசையை தொடர்"))
    }

    @Test fun timerBounds() {
        assertEquals(AriaCommand.Sleep(30), AriaCommandParser.parse("sleep timer 30 minutes"))
        assertEquals(AriaCommand.Sleep(120), AriaCommandParser.parse("stop music after 2 hours"))
        assertEquals(AriaCommand.Sleep(30), AriaCommandParser.parse("30 நிமிடங்களில் நிறுத்து"))
        assertEquals(AriaCommand.Sleep(60), AriaCommandParser.parse("1 மணி நேரம் பிறகு நிறுத்து"))
        assertEquals(AriaCommand.CancelSleep, AriaCommandParser.parse("டைமரை ரத்து செய்"))
        assertTrue(AriaCommandParser.parse("sleep timer 25 hours") is AriaCommand.Ask)
        assertTrue(AriaCommandParser.parse("sleep timer 0 minutes") is AriaCommand.Ask)
    }

    @Test fun explicitSearchAndMood() {
        assertEquals(AriaCommand.Search("Example Artist", true), AriaCommandParser.parse("Play Example Artist"))
        assertEquals(AriaCommand.Search("Example Artist", false), AriaCommandParser.parse("search Example Artist"))
        assertEquals(AriaCommand.Search("தமிழ் பாடல்", false), AriaCommandParser.parse("தேடு தமிழ் பாடல்"))
        assertEquals(AriaCommand.Search("எடுத்துக்காட்டு", true), AriaCommandParser.parse("எடுத்துக்காட்டு பாடலை போடு"))
        assertEquals(AriaCommand.Mood("Relaxing music"), AriaCommandParser.parse("recommend Relaxing music"))
        assertTrue(AriaCommandParser.parse("create a focus playlist") is AriaCommand.Playlist)
    }
}
