package com.whispermmepub.wowcolornote.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class DictationTextBuilderTest {

    private fun words(vararg texts: String) = texts.map { VoiceWord(it, false) }

    @Test
    fun commitAppendsWithSpacingAfterPrefix() {
        val b = DictationTextBuilder(VoiceLanguage.ENGLISH, "Dear diary")
        b.appendWords(words("today", "was", "good"))
        assertEquals("Dear diary today was good", b.committed.toString())
    }

    @Test
    fun myanmarFullStopCommandInsertsPunctuationAndSpace() {
        val b = DictationTextBuilder(VoiceLanguage.MYANMAR, "")
        b.appendWords(words("မင်္ဂလာပါ"))
        b.appendWords(words("ပုဒ်မချ"))
        b.appendWords(words("နေကောင်းလား"))
        assertEquals("မင်္ဂလာပါ။ နေကောင်းလား", b.committed.toString())
        assertEquals(1, b.commandCount)
    }

    @Test
    fun myanmarModelFullStopIsStrippedToSpace() {
        val b = DictationTextBuilder(VoiceLanguage.MYANMAR, "")
        // Model-emitted ။ never survives; only the command inserts it.
        assertEquals("မင်္ဂလာပါ နေကောင်းလား", b.normalizeText("မင်္ဂလာပါ။ နေကောင်းလား"))
        assertEquals("စာ၊ ဆက်", b.normalizeText("စာ ၊  ဆက်"))
    }

    @Test
    fun deleteWordAndSentence() {
        val b = DictationTextBuilder(VoiceLanguage.ENGLISH, "one two three")
        b.appendWords(words("delete"))
        assertEquals("one two", b.committed.toString())

        val c = DictationTextBuilder(VoiceLanguage.MYANMAR, "ပထမ။ ဒုတိယ")
        c.appendWords(words("အရှေ့ကစာကိုဖျက်လိုက်"))
        assertEquals("ပထမ။", c.committed.toString())
    }

    @Test
    fun newLineAndSpaceCommands() {
        val b = DictationTextBuilder(VoiceLanguage.ENGLISH, "line one")
        b.appendWords(words("enter"))
        b.appendWords(words("line", "two"))
        assertEquals("line one\nline two", b.committed.toString())
    }

    @Test
    fun jsonPartialCommitReplaceFlow() {
        val b = DictationTextBuilder(VoiceLanguage.ENGLISH, "Note: ")
        b.applyEvents(
            """[{"type":"partial","open":[{"text":"hel","join":false}],"tail":[]}]"""
        )
        assertEquals("Note: hel", b.displayText())
        b.applyEvents(
            """[{"type":"commit","words":[{"text":"hello","join":false}]}]"""
        )
        assertEquals("Note: hello", b.displayText())
        // Replace rebuilds from the prefix while no command has run.
        b.applyEvents(
            """[{"type":"replace","words":[{"text":"hello","join":false},{"text":"world","join":false}]}]"""
        )
        assertEquals("Note: hello world", b.displayText())
    }

    @Test
    fun commandPartialIsNeverShownLive() {
        val b = DictationTextBuilder(VoiceLanguage.MYANMAR, "စာ")
        b.applyEvents(
            """[{"type":"partial","open":[{"text":"ပုဒ်မချ","join":false}],"tail":[]}]"""
        )
        assertEquals("စာ", b.displayText())
    }

    @Test
    fun replaceAfterCommandOnlyAppendsNewWords() {
        val b = DictationTextBuilder(VoiceLanguage.ENGLISH, "")
        b.applyEvents("""[{"type":"commit","words":[{"text":"hello","join":false}]}]""")
        b.applyEvents("""[{"type":"commit","words":[{"text":"period","join":false}]}]""")
        assertEquals("hello. ", b.committed.toString())
        // Engine re-sends full history plus one new word; only the new word lands.
        b.applyEvents(
            """[{"type":"replace","words":[{"text":"hello","join":false},""" +
                """{"text":"period","join":false},{"text":"again","join":false}]}]"""
        )
        assertEquals("hello. again", b.committed.toString())
    }

    @Test
    fun finishTrimsTrailingSpacesAndPartial() {
        val b = DictationTextBuilder(VoiceLanguage.ENGLISH, "hello")
        b.appendWords(words("space"))
        b.partialText = "wor"
        b.finish()
        assertEquals("hello", b.displayText())
    }

    @Test
    fun badJsonIsIgnored() {
        val b = DictationTextBuilder(VoiceLanguage.ENGLISH, "keep")
        b.applyEvents("not json")
        b.applyEvents(null)
        b.applyEvents("")
        assertEquals("keep", b.displayText())
    }
}
