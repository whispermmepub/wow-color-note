package com.whispermmepub.wowcolornote.voice

/**
 * JNI bridge to the TinyASR engine (Telegram, GPL-3.0-or-later) with Silero VAD.
 *
 * The class name, package and every method signature must stay exactly as they
 * are: the prebuilt `libwowasr.so` exports
 * `Java_com_whispermmepub_wowcolornote_voice_TinyAsrNative_*` symbols and the
 * release build keeps this class unobfuscated (see proguard-rules.pro).
 */
object TinyAsrNative {
    @Volatile
    var loadError: String? = null
        private set

    init {
        try {
            System.loadLibrary("wowasr")
        } catch (t: Throwable) {
            loadError = t.message ?: t.javaClass.simpleName
        }
    }

    external fun nativeVersion(): Int
    external fun nativeLastError(): String
    external fun nativeLoad(modelPath: String, vadPath: String, tinyparPath: String): Long
    external fun nativeSetThreads(handle: Long, threads: Int)
    external fun nativeFree(handle: Long)
    external fun nativeSessionNew(handle: Long, langCode: String): Long
    external fun nativeSessionSetContext(session: Long, prefixText: String, hotwordPhrases: String)
    external fun nativeSessionPush(session: Long, samples: FloatArray): String
    external fun nativeSessionFinish(session: Long): String
    external fun nativeSessionFree(session: Long)
}
