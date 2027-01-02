package com.whispermmepub.wowcolornote.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

/**
 * Streaming dictation session: microphone -> TinyASR -> JSON events.
 *
 * Audio is recognized fully on device. Callbacks are delivered on the main
 * thread, tagged with the language whose model produced them. Mixed mode
 * loads both models and pushes the same audio to both sessions (one
 * inference thread each — same total as single mode's two, so low-end
 * phones are not asked for more CPU than before). Models stay loaded
 * between sessions and are freed on [shutdown].
 */
class VoiceEngine(context: Context) {

    interface Listener {
        fun onEvents(lang: VoiceLanguage, json: String)
        fun onLevel(level: Float) {}
        fun onError(message: String)
        fun onFinished()
    }

    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val running = AtomicBoolean(false)
    private val stopRequested = AtomicBoolean(false)

    @Volatile
    var listener: Listener? = null

    private val handles = HashMap<VoiceLanguage, Long>()

    fun start(mode: VoiceMode, contextTitle: String) {
        if (running.compareAndSet(false, true)) {
            stopRequested.set(false)
            executor.execute { recordLoop(mode, contextTitle) }
        }
    }

    fun stop() {
        stopRequested.set(true)
    }

    fun shutdown() {
        executor.execute {
            for ((_, h) in handles) if (h != 0L) TinyAsrNative.nativeFree(h)
            handles.clear()
        }
        executor.shutdown()
    }

    private fun ensureLoaded(lang: VoiceLanguage, threads: Int): Long {
        handles[lang]?.let { if (it != 0L) return it }
        if (!ModelManager.isDownloaded(appContext, lang)) {
            throw Exception("Voice model is not downloaded yet")
        }
        val tinypar = ModelManager.tinyparFile(appContext)
        val h = TinyAsrNative.nativeLoad(
            ModelManager.modelFile(appContext, lang).absolutePath,
            ModelManager.vadFile(appContext).absolutePath,
            if (tinypar.length() > 10_000) tinypar.absolutePath else ""
        )
        if (h == 0L) {
            throw Exception("Could not load voice model: " + TinyAsrNative.nativeLastError())
        }
        TinyAsrNative.nativeSetThreads(h, threads)
        handles[lang] = h
        return h
    }

    // RECORD_AUDIO is requested by the editor before start(); re-checked
    // here so a revoked permission fails cleanly instead of crashing.
    @SuppressLint("MissingPermission")
    private fun recordLoop(mode: VoiceMode, contextTitle: String) {
        var recorder: AudioRecord? = null
        val sessions = ArrayList<Pair<VoiceLanguage, Long>>()
        try {
            if (TinyAsrNative.loadError != null) {
                throw Exception(
                    "Voice engine unavailable on this device (${TinyAsrNative.loadError})"
                )
            }
            // Mixed mode: 1 thread per model; single mode: 2 for the one
            // model. Total inference threads stay at 2 either way.
            val threadsEach = if (mode.languages.size > 1) 1 else 2
            for (lang in mode.languages) {
                val h = ensureLoaded(lang, threadsEach)
                val session = TinyAsrNative.nativeSessionNew(h, lang.code)
                if (session == 0L) {
                    throw Exception(
                        "Could not start voice recognition: " +
                            TinyAsrNative.nativeLastError()
                    )
                }
                TinyAsrNative.nativeSessionSetContext(
                    session, contextTitle.trim(), VoiceCommands.HOTWORDS
                )
                sessions += lang to session
            }
            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) throw Exception("Microphone is not available")
            if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED
            ) {
                throw Exception("Microphone permission is not granted")
            }
            recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                max(minBuf, SAMPLE_RATE)
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                throw Exception("Microphone is not available")
            }
            recorder.startRecording()
            if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                throw Exception("Could not start the microphone")
            }
            val shorts = ShortArray(CHUNK_SAMPLES)
            val floats = FloatArray(CHUNK_SAMPLES)
            var lastSpeechMs = System.currentTimeMillis()
            val sessionStartMs = lastSpeechMs
            while (!stopRequested.get()) {
                val n = recorder.read(shorts, 0, CHUNK_SAMPLES)
                if (n < 0) throw Exception("Microphone read failed ($n)")
                if (n == 0) continue
                var sumSq = 0.0
                for (i in 0 until n) {
                    floats[i] = shorts[i] / 32768f
                    sumSq += floats[i] * floats[i]
                }
                val rms = kotlin.math.sqrt(sumSq / n).toFloat()
                if (rms > SPEECH_RMS) lastSpeechMs = System.currentTimeMillis()
                val level = (rms * 6f).coerceIn(0f, 1f)
                main.post { listener?.onLevel(level) }
                // Clean auto-finish after a long silence (20 s) once the
                // owner has had time to think between phrases.
                val nowMs = System.currentTimeMillis()
                if (nowMs - sessionStartMs > SILENCE_STOP_MS &&
                    nowMs - lastSpeechMs > SILENCE_STOP_MS
                ) {
                    break
                }
                val chunk = if (n == CHUNK_SAMPLES) floats else floats.copyOf(n)
                for ((lang, session) in sessions) {
                    postEvents(lang, TinyAsrNative.nativeSessionPush(session, chunk))
                }
            }
            if (listener != null) {
                for ((lang, session) in sessions) {
                    postEvents(lang, TinyAsrNative.nativeSessionFinish(session))
                }
            }
        } catch (e: Exception) {
            if (!stopRequested.get()) {
                val message = e.message ?: "Voice recognition failed"
                main.post { listener?.onError(message) }
            }
        } finally {
            try {
                recorder?.stop()
            } catch (_: Throwable) {
            }
            recorder?.release()
            for ((_, session) in sessions) TinyAsrNative.nativeSessionFree(session)
            running.set(false)
            main.post { listener?.onFinished() }
        }
    }

    private fun postEvents(lang: VoiceLanguage, json: String) {
        main.post { listener?.onEvents(lang, json) }
    }

    private companion object {
        const val SAMPLE_RATE = 16000
        const val CHUNK_SAMPLES = 3200 // 200 ms
        const val SPEECH_RMS = 0.012f
        const val SILENCE_STOP_MS = 20_000L
    }
}
