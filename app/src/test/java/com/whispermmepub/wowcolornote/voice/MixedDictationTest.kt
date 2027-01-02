package com.whispermmepub.wowcolornote.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MixedDictationTest {

    private fun commit(vararg texts: String): String =
        texts.joinToString(",", "[{\"type\":\"commit\",\"words\":[", "]}]") {
            """{"text":"$it","join":false}"""
        }

    private class Harness {
        var now = 0L
        val segments = ArrayList<Pair<String, VoiceLanguage>>()
        val partials = ArrayList<Pair<String, VoiceLanguage>>()
        val coordinator = MixedDictationCoordinator { now }.apply {
            listener = object : MixedDictationCoordinator.Listener {
                override fun onSegment(words: List<VoiceWord>, lang: VoiceLanguage) {
                    segments += VoiceCommands.joinWords(words) to lang
                }

                override fun onPartial(text: String, lang: VoiceLanguage) {
                    partials += text to lang
                }
            }
        }
    }

    @Test
    fun scorerPicksRealEnglishOverMyanmarTransliteration() {
        assertEquals(
            VoiceLanguage.ENGLISH,
            LanguageScorer.choose("ဟယ်လို ဟောင်း အာ ယူ", "hello how are you today")
        )
        assertEquals(
            VoiceLanguage.ENGLISH,
            LanguageScorer.choose("မီတင် အက်တ် ဖိုက်", "meeting at five")
        )
    }

    @Test
    fun scorerPicksRealMyanmarOverLatinGibberish() {
        assertEquals(
            VoiceLanguage.MYANMAR,
            LanguageScorer.choose("ဒီနေ့ နေကောင်းပါတယ်", "dini nay kaung bar tal")
        )
        assertEquals(
            VoiceLanguage.MYANMAR,
            LanguageScorer.choose("စာအုပ် ဖတ်နေတယ်", "sar oak phat nay tal")
        )
    }

    @Test
    fun commandsWinInBothLanguages() {
        assertEquals(VoiceLanguage.MYANMAR, LanguageScorer.choose("ပုဒ်မချ", "poat ma cha"))
        assertEquals(VoiceLanguage.ENGLISH, LanguageScorer.choose("ဖူလ် စတော့", "full stop"))
        assertTrue(
            LanguageScorer.score(VoiceLanguage.MYANMAR, "ဖျက်လိုက်") >
                LanguageScorer.score(VoiceLanguage.ENGLISH, "delete this please now")
        )
    }

    @Test
    fun mixedSessionPairsPhrasesAndSwitchesLanguage() {
        val h = Harness()
        // Phrase 1 spoken in Myanmar; English engine commits gibberish.
        h.coordinator.onEvents(VoiceLanguage.MYANMAR, commit("ဒီနေ့", "အစည်းအဝေး", "ရှိတယ်"))
        assertTrue(h.segments.isEmpty()) // waits for the other engine
        h.coordinator.onEvents(VoiceLanguage.ENGLISH, commit("dini", "asiway", "shi", "tal"))
        assertEquals(listOf("ဒီနေ့ အစည်းအဝေး ရှိတယ်" to VoiceLanguage.MYANMAR), h.segments)
        // Phrase 2 spoken in English; Myanmar engine transliterates.
        h.coordinator.onEvents(VoiceLanguage.ENGLISH, commit("at", "five", "in", "the", "evening"))
        h.coordinator.onEvents(VoiceLanguage.MYANMAR, commit("အက်", "ဖိုက်", "အင်", "ဒီ"))
        assertEquals(
            "at five in the evening" to VoiceLanguage.ENGLISH, h.segments[1]
        )
        // Myanmar command, then English command, both in mixed mode.
        h.coordinator.onEvents(VoiceLanguage.MYANMAR, commit("ပုဒ်မချ"))
        h.coordinator.onEvents(VoiceLanguage.ENGLISH, commit("poat", "ma", "cha"))
        assertEquals("ပုဒ်မချ" to VoiceLanguage.MYANMAR, h.segments[2])
        h.coordinator.onEvents(VoiceLanguage.ENGLISH, commit("new", "line"))
        h.coordinator.onEvents(VoiceLanguage.MYANMAR, commit("နယူး", "လိုင်း"))
        assertEquals("new line" to VoiceLanguage.ENGLISH, h.segments[3])
    }

    @Test
    fun unpairedSegmentFlushesAfterWaitAndAtFinish() {
        val h = Harness()
        h.coordinator.onEvents(VoiceLanguage.MYANMAR, commit("မင်္ဂလာပါ"))
        h.now = 1000
        h.coordinator.onEvents(VoiceLanguage.ENGLISH, "[]")
        assertTrue(h.segments.isEmpty())
        h.now = 1600
        h.coordinator.onEvents(VoiceLanguage.ENGLISH, "[]")
        assertEquals(listOf("မင်္ဂလာပါ" to VoiceLanguage.MYANMAR), h.segments)

        h.coordinator.onEvents(VoiceLanguage.ENGLISH, commit("good", "morning"))
        h.coordinator.finish()
        assertEquals("good morning" to VoiceLanguage.ENGLISH, h.segments[1])
    }

    @Test
    fun replaceTailIsRescuedAtFinishWithoutDuplicatingCommits() {
        val h = Harness()
        h.coordinator.onEvents(VoiceLanguage.ENGLISH, commit("hello"))
        h.coordinator.onEvents(VoiceLanguage.MYANMAR, commit("ဟယ်လို"))
        assertEquals(1, h.segments.size)
        // Final correction carries one word never committed.
        h.coordinator.onEvents(
            VoiceLanguage.ENGLISH,
            """[{"type":"replace","words":[{"text":"hello","join":false},{"text":"world","join":false}]}]"""
        )
        h.coordinator.finish()
        assertEquals("world" to VoiceLanguage.ENGLISH, h.segments[1])
        assertEquals(2, h.segments.size)
    }

    @Test
    fun partialLeaderFollowsSpokenLanguage() {
        val h = Harness()
        h.coordinator.onEvents(
            VoiceLanguage.ENGLISH,
            """[{"type":"partial","open":[{"text":"good","join":false},{"text":"morning","join":false}],"tail":[]}]"""
        )
        h.coordinator.onEvents(
            VoiceLanguage.MYANMAR,
            """[{"type":"partial","open":[{"text":"ဂွတ်","join":false}],"tail":[]}]"""
        )
        assertEquals("good morning" to VoiceLanguage.ENGLISH, h.partials.last())
    }

    @Test
    fun builderKeepsPerSegmentPunctuationAndSpacing() {
        val b = DictationTextBuilder(VoiceLanguage.MYANMAR, "")
        b.appendWords(listOf(VoiceWord("ဒီနေ့", false)), VoiceLanguage.MYANMAR)
        b.appendWords(
            listOf(VoiceWord("meeting", false), VoiceWord("at", false), VoiceWord("five", false)),
            VoiceLanguage.ENGLISH
        )
        b.appendWords(listOf(VoiceWord("full", false), VoiceWord("stop", false)), VoiceLanguage.ENGLISH)
        b.appendWords(listOf(VoiceWord("ပြီးရင်", false), VoiceWord("ပြန်မယ်", false)), VoiceLanguage.MYANMAR)
        b.appendWords(listOf(VoiceWord("ပုဒ်မချ", false)), VoiceLanguage.MYANMAR)
        b.finish()
        assertEquals("ဒီနေ့ meeting at five. ပြီးရင် ပြန်မယ်။", b.committed.toString())
    }

    @Test
    fun commandWordsInsideLongerSentenceStayLiteral() {
        val b = DictationTextBuilder(VoiceLanguage.MYANMAR, "")
        b.appendWords(
            listOf(VoiceWord("please", false), VoiceWord("delete", false), VoiceWord("this", false)),
            VoiceLanguage.ENGLISH
        )
        assertEquals("please delete this", b.committed.toString())
        assertEquals(0, b.commandCount)
    }

    @Test
    fun modeDefaultsToMixedAndKeepsSingleChoices() {
        assertEquals(VoiceMode.MIXED, VoiceMode.fromCode(null))
        assertEquals(VoiceMode.MIXED, VoiceMode.fromCode("mixed"))
        assertEquals(VoiceMode.MYANMAR, VoiceMode.fromCode("my"))
        assertEquals(VoiceMode.ENGLISH, VoiceMode.fromCode("en"))
        assertEquals(2, VoiceMode.MIXED.languages.size)
    }
}

class PreviewUndoPauseTest {
    private fun words(vararg t: String) = t.map { VoiceWord(it, false) }

    @Test
    fun previewRangeTracksPartialAndClearsOnCommit() {
        val b = DictationTextBuilder(VoiceLanguage.MYANMAR, "စာ")
        assertEquals(-1, b.previewStart())
        b.setPartial("ဖတ်နေ", VoiceLanguage.MYANMAR)
        assertEquals("စာ ဖတ်နေ", b.displayText())
        assertEquals(3, b.previewStart())
        b.appendWords(words("ဖတ်နေတယ်"), VoiceLanguage.MYANMAR)
        b.setPartial("", VoiceLanguage.MYANMAR)
        assertEquals(-1, b.previewStart())
        assertEquals("စာ ဖတ်နေတယ်", b.displayText())
    }

    @Test
    fun pauseSpacingSingleSpaceNoSpaceBeforePunctuation() {
        val b = DictationTextBuilder(VoiceLanguage.MYANMAR, "")
        b.appendWords(words("ဒီနေ့"), VoiceLanguage.MYANMAR)
        b.appendWords(words("meeting"), VoiceLanguage.ENGLISH)
        b.appendWords(words("ရှိတယ်"), VoiceLanguage.MYANMAR)
        // No double spaces at language boundaries.
        assertEquals("ဒီနေ့ meeting ရှိတယ်", b.committed.toString())
        // Model-emitted ။ is stripped by design; only ပုဒ်မချ inserts it.
        assertEquals("စာ၊ ဆက်", b.normalizeText("စာ ၊  ဆက် ။", VoiceLanguage.MYANMAR))
        assertEquals("hello, world.", b.normalizeText("hello ,  world .", VoiceLanguage.ENGLISH))
        // Segment starting with punctuation attaches without a space.
        val c = DictationTextBuilder(VoiceLanguage.ENGLISH, "hello")
        c.appendWords(words(","), VoiceLanguage.ENGLISH)
        assertEquals("hello,", c.committed.toString())
    }

    @Test
    fun undoRestoresPreviousPhraseAndCommand() {
        val b = DictationTextBuilder(VoiceLanguage.MYANMAR, "အစ")
        assertEquals(false, b.undoLastPhrase())
        b.appendWords(words("ပထမ"), VoiceLanguage.MYANMAR)
        b.appendWords(words("ပုဒ်မချ"), VoiceLanguage.MYANMAR)
        assertEquals("အစ ပထမ။ ", b.committed.toString())
        assertEquals(true, b.undoLastPhrase())
        assertEquals("အစ ပထမ", b.committed.toString())
        assertEquals(true, b.undoLastPhrase())
        assertEquals("အစ", b.committed.toString())
        assertEquals(false, b.undoLastPhrase())
    }
}
