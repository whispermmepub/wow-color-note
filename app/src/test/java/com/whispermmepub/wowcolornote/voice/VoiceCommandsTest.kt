package com.whispermmepub.wowcolornote.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceCommandsTest {

    @Test
    fun myanmarCommandsMatchWithPoliteSuffixes() {
        assertEquals(VoiceCommand.FULL_STOP, VoiceCommands.commandFor("ပုဒ်မချ"))
        assertEquals(VoiceCommand.FULL_STOP, VoiceCommands.commandFor("ပုဒ်မချပေးပါ"))
        assertEquals(VoiceCommand.COMMA, VoiceCommands.commandFor("ပုဒ်ကလေးချ"))
        assertEquals(VoiceCommand.COMMA, VoiceCommands.commandFor("ပုဒ်ခလေးချပါ"))
        assertEquals(VoiceCommand.NEW_LINE, VoiceCommands.commandFor("နောက်တစ်ကြောင်း"))
        assertEquals(VoiceCommand.DELETE_WORD, VoiceCommands.commandFor("ဖျက်လိုက်"))
        assertEquals(VoiceCommand.DELETE_WORD, VoiceCommands.commandFor("ဖျက်"))
        assertEquals(
            VoiceCommand.DELETE_SENTENCE,
            VoiceCommands.commandFor("အရှေ့ကစာကိုဖျက်လိုက်")
        )
        assertEquals(VoiceCommand.SPACE, VoiceCommands.commandFor("နေရာလွတ်"))
    }

    @Test
    fun englishCommandsIgnoreCaseSpacesAndPunctuation() {
        assertEquals(VoiceCommand.FULL_STOP, VoiceCommands.commandFor("Full Stop!"))
        assertEquals(VoiceCommand.FULL_STOP, VoiceCommands.commandFor("period"))
        assertEquals(VoiceCommand.NEW_LINE, VoiceCommands.commandFor("new line"))
        assertEquals(VoiceCommand.NEW_LINE, VoiceCommands.commandFor("enter"))
        assertEquals(VoiceCommand.DELETE_WORD, VoiceCommands.commandFor("delete"))
        assertEquals(VoiceCommand.DELETE_SENTENCE, VoiceCommands.commandFor("delete sentence"))
        assertEquals(VoiceCommand.COMMA, VoiceCommands.commandFor("comma"))
        assertEquals(VoiceCommand.SPACE, VoiceCommands.commandFor("space"))
    }

    @Test
    fun commandWordsInsideSentenceStayLiteral() {
        assertNull(VoiceCommands.commandFor("ပုဒ်မချ ဆိုတာ ဘာလဲ"))
        assertNull(VoiceCommands.commandFor("please delete this"))
        assertNull(VoiceCommands.commandFor("မင်္ဂလာပါ"))
        assertNull(VoiceCommands.commandFor(""))
    }

    @Test
    fun joinWordsHonoursJoinFlagAndPunctuation() {
        assertEquals(
            "hello world",
            VoiceCommands.joinWords(listOf(VoiceWord("hello", false), VoiceWord("world", false)))
        )
        assertEquals(
            "helloworld",
            VoiceCommands.joinWords(listOf(VoiceWord("hello", false), VoiceWord("world", true)))
        )
        assertEquals(
            "hello, world",
            VoiceCommands.joinWords(
                listOf(
                    VoiceWord("hello", false),
                    VoiceWord(",", false),
                    VoiceWord("world", false)
                )
            )
        )
        assertEquals(
            "မင်္ဂလာပါ။",
            VoiceCommands.joinWords(listOf(VoiceWord("မင်္ဂလာပါ", false), VoiceWord("။", false)))
        )
        assertEquals("", VoiceCommands.joinWords(emptyList()))
    }
}
