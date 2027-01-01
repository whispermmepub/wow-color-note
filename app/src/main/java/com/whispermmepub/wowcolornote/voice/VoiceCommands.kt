package com.whispermmepub.wowcolornote.voice

import java.util.Locale

enum class VoiceCommand { COMMA, FULL_STOP, NEW_LINE, DELETE_WORD, DELETE_SENTENCE, SPACE }

/** One recognized word; [join] means "attach to the previous word without a space". */
data class VoiceWord(val text: String, val join: Boolean)

/**
 * Spoken-command phrases and dictation text rules.
 *
 * A commit is a command only when the whole utterance (normalized) exactly
 * equals a phrase below, so command words inside a longer sentence stay
 * literal text. Myanmar phrases accept the polite suffixes ပေး / ပေးပါ / ပါ.
 */
object VoiceCommands {

    /** Hotword biasing string handed to the engine at session start. */
    const val HOTWORDS =
        "ပုဒ်ကလေးချ ပုဒ်မချ နောက်တစ်ကြောင်း ဖျက်လိုက် အရှေ့ကစာကို ဖျက်လိုက် " +
            "comma full stop enter new line delete space"

    private val myanmarPhrases: Map<VoiceCommand, List<String>> = mapOf(
        VoiceCommand.COMMA to listOf("ပုဒ်ကလေးချ", "ပုဒ်ခလေးချ", "ပုဒ်ကလေး", "ပုဒ်ခလေး"),
        VoiceCommand.FULL_STOP to listOf("ပုဒ်မချ", "ပုဒ်မ"),
        VoiceCommand.NEW_LINE to listOf("နောက်တစ်ကြောင်း", "နောက်တစ်ကြောင်းကရေး", "နောက်တစ်ကြောင်းရေး"),
        VoiceCommand.DELETE_WORD to listOf("ဖျက်လိုက်", "ဖျက်"),
        VoiceCommand.DELETE_SENTENCE to listOf(
            "အရှေ့ကစာကိုဖျက်လိုက်", "အရှေ့ကစာဖျက်လိုက်", "အရှေ့စာဖျက်လိုက်"
        ),
        VoiceCommand.SPACE to listOf("နေရာလွတ်")
    )

    private val englishPhrases: Map<String, VoiceCommand> = mapOf(
        "comma" to VoiceCommand.COMMA,
        "fullstop" to VoiceCommand.FULL_STOP,
        "period" to VoiceCommand.FULL_STOP,
        "enter" to VoiceCommand.NEW_LINE,
        "newline" to VoiceCommand.NEW_LINE,
        "delete" to VoiceCommand.DELETE_WORD,
        "backspace" to VoiceCommand.DELETE_WORD,
        "deletesentence" to VoiceCommand.DELETE_SENTENCE,
        "space" to VoiceCommand.SPACE
    )

    private val politeSuffixes = listOf("", "ပေး", "ပေးပါ", "ပါ")

    /** Normalized phrase -> command. Keys are already normalized. */
    val commandMap: Map<String, VoiceCommand> = buildMap {
        for ((command, phrases) in myanmarPhrases) {
            for (phrase in phrases) {
                for (suffix in politeSuffixes) {
                    put(normalizeForCommand(phrase + suffix), command)
                }
            }
        }
        putAll(englishPhrases)
    }

    /**
     * Lowercase and keep only letters/digits and combining marks
     * (Unicode types 6/7/8 — Myanmar vowel signs and virama survive),
     * so spaces and punctuation never affect command matching.
     */
    fun normalizeForCommand(s: String): String {
        val lower = s.lowercase(Locale.ROOT)
        val sb = StringBuilder()
        for (ch in lower) {
            val type = Character.getType(ch)
            if (ch.isLetterOrDigit() || type == 6 || type == 8 || type == 7) sb.append(ch)
        }
        return sb.toString()
    }

    fun commandFor(text: String): VoiceCommand? = commandMap[normalizeForCommand(text)]

    /** Join engine words honouring [VoiceWord.join] and punctuation spacing. */
    fun joinWords(words: List<VoiceWord>): String {
        val sb = StringBuilder()
        for (w in words) {
            if (w.text.isEmpty()) continue
            if (sb.isEmpty()) {
                sb.append(w.text)
                continue
            }
            val last = sb.last()
            if (!w.join && last != '\n' && last != ' ' && last != '“' && last != '‘'
                && last != '(' && last != '['
                && w.text.first() !in ".,!?;:%…)]}။၊"
                && w.text != "\n" && w.text != "\n\n"
            ) sb.append(' ')
            sb.append(w.text)
        }
        return sb.toString()
    }
}
