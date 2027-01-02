package com.whispermmepub.wowcolornote.voice

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Mixed Myanmar+English dictation.
 *
 * The native TinyASR library loads one language model per handle and exposes
 * no confidence scores (JSON events carry only type/words/text/join, plus an
 * end-of-utterance marker). So mixed mode runs BOTH models on the same audio
 * (one inference thread each, same total as single-language mode's two) and
 * picks, per committed segment, the transcript that looks like real language:
 * an exact voice command always wins; English is scored by dictionary words
 * and pronounceable tokens, Myanmar by script purity and syllable shape.
 * The wrong engine's output for the other language is transliteration /
 * gibberish and scores low on those signals.
 *
 * Segments are the engine's own commit units (roughly phrases between
 * pauses), so code-switching works at phrase boundaries. A single segment
 * containing both languages is taken from one engine whole — that is the
 * honest limit of this native library.
 */
object LanguageScorer {

    /** Higher is more plausible as real [lang] speech. Command = instant win. */
    fun score(lang: VoiceLanguage, text: String): Double {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return -10.0
        if (VoiceCommands.commandFor(trimmed) != null) return 10.0
        return when (lang) {
            VoiceLanguage.MYANMAR -> myanmarScore(trimmed)
            VoiceLanguage.ENGLISH -> englishScore(trimmed)
        }
    }

    /** Pick the winning candidate; ties go to Myanmar (owner's primary). */
    fun choose(myText: String, enText: String): VoiceLanguage =
        if (score(VoiceLanguage.ENGLISH, enText) >
            score(VoiceLanguage.MYANMAR, myText) + MARGIN
        ) VoiceLanguage.ENGLISH else VoiceLanguage.MYANMAR

    private const val MARGIN = 0.15

    private fun myanmarScore(text: String): Double {
        var myanmar = 0
        var latin = 0
        var consonants = 0
        var badStarts = 0
        var prevVirama = false
        var doubleVirama = 0
        for (ch in text) {
            when {
                ch in 'က'..'အ' -> { myanmar++; consonants++ } // consonants
                ch in 'ခ'..'႟' -> myanmar++ // rest of Myanmar block
                ch.isLetter() -> latin++
            }
            val virama = ch == '္'
            if (virama && prevVirama) doubleVirama++
            prevVirama = virama
        }
        // A vowel sign / medials at the very start is not a real syllable.
        val first = text.firstOrNull { it.isLetter() || it in 'က'..'႟' }
        if (first != null && first in 'ါ'..'ှ') badStarts++
        val letters = myanmar + latin
        if (letters == 0 || consonants == 0) return -5.0
        val purity = myanmar.toDouble() / letters
        var s = purity * 3.0
        s += minOf(text.length, 24) / 24.0 * 0.4 // longer real phrase, slight bonus
        s -= badStarts * 0.8 + doubleVirama * 0.5
        if (latin > 0) s -= 0.3 // stray Latin usually means English was spoken
        return s
    }

    private fun englishScore(text: String): Double {
        var latin = 0
        var myanmar = 0
        for (ch in text) {
            when {
                ch in 'က'..'႟' -> myanmar++
                ch.isLetter() -> latin++
            }
        }
        val letters = latin + myanmar
        if (letters == 0) return -5.0
        val tokens = text.lowercase(Locale.ROOT)
            .split(Regex("[^a-z']+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return -5.0
        val dictHits = tokens.count { it in COMMON_ENGLISH }
        val pronounceable = tokens.count { t ->
            t.any { it in "aeiouy" } && t.length <= 14
        }
        val purity = latin.toDouble() / letters
        var s = purity * 1.2
        s += dictHits.toDouble() / tokens.size * 2.6
        s += pronounceable.toDouble() / tokens.size * 0.5
        s += minOf(tokens.size, 8) / 8.0 * 0.3
        if (dictHits == 0 && tokens.size >= 3) s -= 0.8 // long Latin gibberish
        return s
    }

    // Compact common-word list: enough to tell real English from the Latin
    // gibberish the English model produces for Myanmar speech.
    private val COMMON_ENGLISH: Set<String> = (
        "the of and a an to in is you that it he she we they i me my your his her our their " +
        "was are be been were will would can could should do does did have has had not no yes " +
        "this that these those with for on at by from as but or if then than so very just " +
        "today tomorrow yesterday morning evening night day week month year time now later " +
        "good bad new big small happy sad love like want need go going come came see look " +
        "know think say said tell ask work home school book read write note notes phone " +
        "money buy sell price market food eat drink water tea coffee rice friend family " +
        "mother father brother sister child people man woman name place city country " +
        "please thank thanks sorry hello morning ok okay right left here there where when " +
        "what why how who which all some any more most other first last long great little " +
        "own old only over such also back after use two way even because any give day " +
        "meeting office email message call send open close start stop finish help " +
        "comma period enter delete space line full new backspace " +
        "about above across again against almost alone along already always among " +
        "another around because become before began behind below between both bring " +
        "build busy change children class clear cold company complete course cut dark " +
        "decide door down during each early earth easy enough ever every example face " +
        "fact fall far farm fast feel feet few field figure fill final find fine fire " +
        "fish five follow form found four free front full game garden general get girl " +
        "gone got government green ground group grow half hand happen hard head hear " +
        "heart heavy held high him himself history hold hole hot hour house however " +
        "hundred idea inch include indeed interest island job keep kind king land " +
        "language large laugh learn leave left less let letter life light line list " +
        "listen little live long look love low machine main make many map mark may " +
        "mean measure might mile milk minute miss money morning most mother move much " +
        "music must near never next night note nothing notice number object often oil " +
        "once one only open order other our out over own page paper part pass pattern " +
        "people perhaps picture piece place plain plan plane point pose possible " +
        "pound power practice prepare present problem produce product proper pull put " +
        "question quick quiet quite reach read ready real reason record red region " +
        "remember rest right river road rock room rule run same saw say scale school " +
        "science sea second section segment seem sentence set several shape share sharp " +
        "she sheet shell shine ship shoe shop short should shout show side sight sign " +
        "silent silver similar simple since sing sister sit six size skill skin sleep " +
        "slow small smell smile snow soft soil soldier solution some son song soon sound " +
        "south space speak special speed spell spot spread spring square stand star " +
        "state station stay steam steel step stick still stone stood stop store story " +
        "straight strange stream street string strong student study subject substance " +
        "success such sudden suffer sugar suggest suit summer sun supply surface " +
        "surprise swim symbol system table take talk tall teach team tell temperature " +
        "ten term test than thank that the their them then there these they thick thin " +
        "thing think third this those though thought thousand three through throw thus " +
        "tie time tiny tire to together told tone too top total touch toward town track " +
        "trade train travel tree triangle trip trouble truck true try tube turn two " +
        "type under unit until up us use usual valley value various verb very view " +
        "village visit voice vowel wait walk wall want war wash watch water wave way " +
        "we wear weather week weight well went were west wet wheel when where which " +
        "while white who whole whose why wide wife wild will win wind window wing " +
        "winter wire wish with woman wonder wood word work world would write written " +
        "wrong yard year yellow yes yet you young your zero"
        ).split(' ').toSet()
}

/**
 * Pairs commit segments from the Myanmar and English engines and emits the
 * winning segment for each phrase, plus a live partial from whichever engine
 * currently looks like it is hearing real language.
 *
 * Pure logic (clock injected) so it is unit-testable without the native lib.
 */
class MixedDictationCoordinator(
    private val nowMs: () -> Long = { System.currentTimeMillis() }
) {
    interface Listener {
        /** A finished phrase, in [lang], ready to append to the note. */
        fun onSegment(words: List<VoiceWord>, lang: VoiceLanguage)

        /** Live preview text (already normalized for [lang]); may be empty. */
        fun onPartial(text: String, lang: VoiceLanguage)
    }

    var listener: Listener? = null

    private data class Candidate(
        val lang: VoiceLanguage,
        val words: List<VoiceWord>,
        val joined: String,
        val atMs: Long
    )

    private val queues = HashMap<VoiceLanguage, ArrayDeque<Candidate>>()
    private val partials = HashMap<VoiceLanguage, String>()
    private val committedWordCounts = HashMap<VoiceLanguage, Int>()
    private val pendingReplaceWords = HashMap<VoiceLanguage, List<VoiceWord>>()
    private var partialLeader: VoiceLanguage = VoiceLanguage.MYANMAR

    fun onEvents(lang: VoiceLanguage, json: String?) {
        if (!json.isNullOrBlank()) {
            runCatching { JSONArray(json) }.getOrNull()?.let { events ->
                for (i in 0 until events.length()) {
                    val event = events.optJSONObject(i) ?: continue
                    when (event.optString("type")) {
                        "commit" -> {
                            val words = parseWords(event.optJSONArray("words"))
                            if (words.isNotEmpty()) {
                                committedWordCounts[lang] =
                                    (committedWordCounts[lang] ?: 0) + words.size
                                enqueue(lang, words)
                            }
                            partials[lang] = ""
                        }
                        "partial" -> {
                            val words = parseWords(event.optJSONArray("open")) +
                                parseWords(event.optJSONArray("tail"))
                            val joined = VoiceCommands.joinWords(words)
                            // Command phrases are never shown live.
                            partials[lang] =
                                if (VoiceCommands.commandFor(joined) != null) "" else joined
                            emitPartial()
                        }
                        // Full-history correction: only its not-yet-committed
                        // tail may matter, and only at finish (see finish()).
                        "replace" -> pendingReplaceWords[lang] =
                            parseWords(event.optJSONArray("words"))
                        // "eou" end-of-utterance marker: no text, ignored.
                    }
                }
            }
        }
        tryPair()
        flushExpired()
    }

    /** Session over: rescue replace tails, pair what is left, emit the rest. */
    fun finish() {
        for (lang in VoiceLanguage.entries) {
            val replace = pendingReplaceWords[lang] ?: continue
            val committed = committedWordCounts[lang] ?: 0
            if (replace.size > committed) {
                enqueue(lang, replace.subList(committed, replace.size))
            }
        }
        pendingReplaceWords.clear()
        tryPair()
        // Anything unpaired is emitted in arrival order.
        val rest = queues.values.flatMap { it }.sortedBy { it.atMs }
        queues.clear()
        for (c in rest) emit(c)
        partials.clear()
        listener?.onPartial("", partialLeader)
    }

    private fun enqueue(lang: VoiceLanguage, words: List<VoiceWord>) {
        queues.getOrPut(lang) { ArrayDeque() }.addLast(
            Candidate(lang, words, VoiceCommands.joinWords(words), nowMs())
        )
        tryPair()
    }

    private fun tryPair() {
        val my = queues[VoiceLanguage.MYANMAR]
        val en = queues[VoiceLanguage.ENGLISH]
        while (!my.isNullOrEmpty() && !en.isNullOrEmpty()) {
            val a = my.removeFirst()
            val b = en.removeFirst()
            val winner = if (LanguageScorer.choose(a.joined, b.joined) ==
                VoiceLanguage.MYANMAR
            ) a else b
            emit(winner)
        }
    }

    /** One engine stayed silent for a phrase: emit the other's segment. */
    private fun flushExpired() {
        val now = nowMs()
        for ((_, queue) in queues) {
            while (queue.isNotEmpty() && now - queue.first().atMs >= PAIR_WAIT_MS) {
                // Only flush when the other side has nothing to pair with;
                // tryPair() above already handled the both-present case.
                emit(queue.removeFirst())
            }
        }
    }

    private fun emit(candidate: Candidate) {
        partials[candidate.lang] = ""
        listener?.onSegment(candidate.words, candidate.lang)
        emitPartial()
    }

    private fun emitPartial() {
        val my = partials[VoiceLanguage.MYANMAR].orEmpty()
        val en = partials[VoiceLanguage.ENGLISH].orEmpty()
        if (my.isEmpty() && en.isEmpty()) {
            listener?.onPartial("", partialLeader)
            return
        }
        val myScore = if (my.isEmpty()) -10.0
            else LanguageScorer.score(VoiceLanguage.MYANMAR, my)
        val enScore = if (en.isEmpty()) -10.0
            else LanguageScorer.score(VoiceLanguage.ENGLISH, en)
        // Sticky leader with margin, so the preview does not flicker.
        val leaderScore = if (partialLeader == VoiceLanguage.MYANMAR) myScore else enScore
        val otherScore = if (partialLeader == VoiceLanguage.MYANMAR) enScore else myScore
        if (otherScore > leaderScore + PARTIAL_MARGIN) {
            partialLeader = if (partialLeader == VoiceLanguage.MYANMAR)
                VoiceLanguage.ENGLISH else VoiceLanguage.MYANMAR
        }
        val text = if (partialLeader == VoiceLanguage.MYANMAR) my else en
        listener?.onPartial(text, partialLeader)
    }

    private fun parseWords(array: JSONArray?): List<VoiceWord> {
        if (array == null) return emptyList()
        val words = ArrayList<VoiceWord>(array.length())
        for (i in 0 until array.length()) {
            val obj: JSONObject = array.optJSONObject(i) ?: continue
            val text = obj.optString("text")
            if (text.isEmpty()) continue
            words += VoiceWord(text, obj.optBoolean("join", false))
        }
        return words
    }

    private companion object {
        const val PAIR_WAIT_MS = 1500L
        const val PARTIAL_MARGIN = 0.35
    }
}
