package com.whispermmepub.wowcolornote.voice

/** One downloadable voice-model file (gzip on the server, decompressed on device). */
data class ModelFile(
    val name: String,
    val gzBytes: Long,
    val sha256: String,
    val optional: Boolean
)

/**
 * Dictation languages. Model files come from
 * https://huggingface.co/TelegramMessenger/TinyASR (GPL-3.0-or-later);
 * [gzBytes]/[sha256] pin the exact `.gz` downloads.
 */
enum class VoiceLanguage(
    val code: String,
    val label: String,
    val modelName: String,
    val gzBytes: Long,
    val sha256: String
) {
    MYANMAR(
        "my", "မြန်မာ (Myanmar)", "my.tzf", 35838550L,
        "d0deec7b8c745e5f66424c3b98e745d300b0c5f881372a040216dfcbdffda7ce"
    ),
    ENGLISH(
        "en", "English", "en-ru-uk.tzf", 33400935L,
        "5215d4e6c90b9c119f1267862d83833ba5b6ea9c28c5df4ebefe4265e26f2f53"
    );

    val modelFile: ModelFile get() = ModelFile(modelName, gzBytes, sha256, optional = false)

    companion object {
        fun fromCode(code: String?): VoiceLanguage =
            entries.firstOrNull { it.code == code } ?: MYANMAR
    }
}

/**
 * Dictation mode chosen by the owner. MIXED (default) runs both models and
 * picks per phrase, so Myanmar and English can be spoken in one session
 * without switching. Single-language modes use one model with two threads.
 */
enum class VoiceMode(
    val code: String,
    val label: String,
    val languages: List<VoiceLanguage>
) {
    MIXED("mixed", "မြန်မာ + English", listOf(VoiceLanguage.MYANMAR, VoiceLanguage.ENGLISH)),
    MYANMAR("my", "မြန်မာ (Myanmar)", listOf(VoiceLanguage.MYANMAR)),
    ENGLISH("en", "English", listOf(VoiceLanguage.ENGLISH));

    companion object {
        fun fromCode(code: String?): VoiceMode =
            entries.firstOrNull { it.code == code } ?: MIXED
    }
}
