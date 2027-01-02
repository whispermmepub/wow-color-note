package com.whispermmepub.wowcolornote.voice

import org.json.JSONArray
import org.json.JSONObject

/**
 * Turns TinyASR JSON events into editor text.
 *
 * The dictated region is modelled as [committed] text (starting from
 * [initialPrefix], the body text before the cursor when dictation started)
 * plus a live [partialText] tail. Voice commands edit [committed] directly
 * and may delete back into [initialPrefix], matching v1.1.2 behaviour.
 *
 * Event protocol (native -> Kotlin, JSON array string):
 *  - {"type":"partial","open":[words],"tail":[words]}
 *  - {"type":"commit","words":[words]}
 *  - {"type":"replace","words":[words]}
 * where a word is {"text":"…","join":bool}.
 */
class DictationTextBuilder(
    val lang: VoiceLanguage,
    val initialPrefix: String
) {
    val committed = StringBuilder(initialPrefix)
    var partialText: String = ""
    var commandCount: Int = 0
        private set

    /** Raw engine word history, used to reconcile "replace" events. */
    private val committedWords = ArrayList<VoiceWord>()

    /** Snapshots before each committed phrase, for undo (newest last). */
    private val undoStack = ArrayList<String>()

    /** Start index of the live preview inside [displayText], or -1. */
    fun previewStart(): Int {
        if (partialText.isEmpty()) return -1
        return committed.length + if (needsSpace(partialText)) 1 else 0
    }

    /** Undo the last dictated phrase/command. Returns false if nothing to undo. */
    fun undoLastPhrase(): Boolean {
        if (undoStack.isEmpty()) return false
        val snapshot = undoStack.removeAt(undoStack.lastIndex)
        committed.setLength(0)
        committed.append(snapshot)
        partialText = ""
        return true
    }

    val canUndo: Boolean get() = undoStack.isNotEmpty()

    /** Text to show in the editor for the dictated region. */
    fun displayText(): String =
        if (partialText.isEmpty()) committed.toString()
        else committed.toString() + (if (needsSpace(partialText)) " " else "") + partialText

    /** Apply one JSON event array from the engine. Parse failures are ignored. */
    fun applyEvents(json: String?) {
        if (!json.isNullOrBlank()) {
            runCatching { JSONArray(json) }.getOrNull()?.let { events ->
                for (i in 0 until events.length()) {
                    val event = events.optJSONObject(i) ?: continue
                    when (event.optString("type")) {
                        "commit" -> {
                            val words = parseWords(event.optJSONArray("words"))
                            committedWords.addAll(words)
                            appendWords(words)
                            partialText = ""
                        }
                        "partial" -> {
                            val words = parseWords(event.optJSONArray("open")) +
                                parseWords(event.optJSONArray("tail"))
                            partialText = if (words.isEmpty()) {
                                ""
                            } else {
                                val joined = VoiceCommands.joinWords(words)
                                // Command phrases are never shown live.
                                if (VoiceCommands.commandFor(joined) != null) ""
                                else normalizeText(joined)
                            }
                        }
                        "replace" -> applyReplace(parseWords(event.optJSONArray("words")))
                    }
                }
            }
        }
    }

    private fun applyReplace(words: List<VoiceWord>) {
        partialText = ""
        if (commandCount == 0) {
            // Prefix-preserving full rebuild; replace words are not
            // command-checked on this path (v1.1.2 behaviour).
            committed.setLength(0)
            committed.append(initialPrefix)
            val text = normalizeText(VoiceCommands.joinWords(words))
            if (text.isNotEmpty()) {
                if (needsSpace(text)) committed.append(' ')
                committed.append(text)
            }
            committedWords.clear()
            committedWords.addAll(words)
        } else {
            // A command has edited the text, so engine history no longer
            // matches the builder: only accept genuinely new trailing words.
            val newNorm = words.map { VoiceCommands.normalizeForCommand(it.text) }
            val oldNorm = committedWords.map { VoiceCommands.normalizeForCommand(it.text) }
            if (newNorm.size > oldNorm.size &&
                newNorm.subList(0, oldNorm.size) == oldNorm
            ) {
                val extra = words.subList(oldNorm.size, words.size)
                committedWords.addAll(extra)
                appendWords(extra)
            }
        }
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

    /**
     * Commit recognized words in [segmentLang] (mixed mode: each phrase keeps
     * its own language's punctuation/cleanup), executing a voice command when
     * the whole utterance is one. Commands work in both languages either way.
     */
    fun appendWords(words: List<VoiceWord>, segmentLang: VoiceLanguage = lang) {
        if (words.isEmpty()) return
        undoStack += committed.toString()
        if (undoStack.size > 30) undoStack.removeAt(0)
        val joined = VoiceCommands.joinWords(words)
        val command = VoiceCommands.commandFor(joined)
        if (command == null) {
            val text = normalizeText(joined, segmentLang)
            if (text.isEmpty()) return
            if (needsSpace(text)) committed.append(' ')
            committed.append(text)
            return
        }
        commandCount++ // incremented even when the command is a no-op
        when (command) {
            VoiceCommand.COMMA ->
                appendPunctuation(if (segmentLang == VoiceLanguage.MYANMAR) "၊" else ",")
            VoiceCommand.FULL_STOP ->
                appendPunctuation(if (segmentLang == VoiceLanguage.MYANMAR) "။" else ".")
            VoiceCommand.NEW_LINE -> {
                trimTrailingSpaces()
                if (committed.isNotEmpty() && committed.last() != '\n') committed.append('\n')
            }
            VoiceCommand.DELETE_WORD -> {
                trimTrailingSpaces()
                while (committed.isNotEmpty() && committed.last() in "။၊.,!?;:")
                    committed.deleteCharAt(committed.length - 1)
                trimTrailingSpaces()
                var i = committed.length
                while (i > 0 && committed[i - 1] != ' ' && committed[i - 1] != '\n') i--
                committed.delete(i, committed.length)
                trimTrailingSpaces()
            }
            VoiceCommand.DELETE_SENTENCE -> {
                trimTrailingSpaces()
                while (committed.isNotEmpty() && committed.last() in "။.")
                    committed.deleteCharAt(committed.length - 1)
                var i = committed.length
                while (i > 0 && committed[i - 1] !in "။.\n") i--
                committed.delete(i, committed.length)
                trimTrailingSpaces()
            }
            VoiceCommand.SPACE -> {
                if (committed.isNotEmpty() && committed.last() != ' ' && committed.last() != '\n')
                    committed.append(' ')
            }
        }
    }

    /** Live preview from the mixed-mode coordinator. */
    fun setPartial(text: String, segmentLang: VoiceLanguage) {
        partialText = if (text.isEmpty()) "" else normalizeText(text, segmentLang)
    }

    /** Called when dictation finishes: drop the partial tail and trailing spaces. */
    fun finish() {
        trimTrailingSpaces()
        partialText = ""
    }

    fun needsSpace(text: String): Boolean {
        if (committed.isEmpty() || text.isEmpty()) return false
        val last = committed.last()
        if (last == '\n' || last == ' ') return false
        return text.first() !in ".,!?;:%…)]}။၊\n"
    }

    /**
     * Myanmar model-output cleanup: dictated `။` is stripped to a space
     * (only the ပုဒ်မချ command inserts a real full stop), spaces before `၊`
     * are removed, and runs of spaces collapse.
     */
    fun normalizeText(text: String, segmentLang: VoiceLanguage = lang): String {
        if (segmentLang != VoiceLanguage.MYANMAR) {
            return text.replace(Regex(" {2,}"), " ")
                .replace(Regex(" +([,.!?;:%])"), "$1")
                .trim()
        }
        return text
            .replace("။.", " ")
            .replace("။", " ")
            .replace(Regex(" {2,}"), " ")
            .replace(" ၊", "၊")
            .replace(" ။", "။")
            .replace(Regex(" +\n"), "\n")
            .replace(Regex("\n +"), "\n")
            .trim()
    }

    private fun appendPunctuation(p: String) {
        trimTrailingSpaces()
        if (committed.isEmpty() || committed.last() == '\n' ||
            committed.last().toString() == p
        ) return
        committed.append(p)
        committed.append(' ')
    }

    private fun trimTrailingSpaces() {
        while (committed.isNotEmpty() && committed.last() == ' ')
            committed.deleteCharAt(committed.length - 1)
    }
}
