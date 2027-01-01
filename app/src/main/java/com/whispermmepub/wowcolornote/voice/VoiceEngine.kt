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
 * thread. One engine instance is held by the editor; the native model stays
 * loaded between sessions and is freed on language switch or [shutdown].
 */
class VoiceEngine(context: Context) {

    interface Listener {
        fun onEvents(json: String)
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

    private var handle: Long = 0
    private var loadedLang: VoiceLanguage? = null

    fun start(lang: VoiceLanguage, contextTitle: String) {
        if (running.compareAndSet(false, true)) {
            stopRequested.set(false)
            executor.execute { recordLoop(lang, contextTitle) }
        }
    }

    fun stop() {
        stopRequested.set(true)
    }

    fun shutdown() {
        executor.execute {
            if (handle != 0L) {
                TinyAsrNative.nativeFree(handle)
                handle = 0
                loadedLang = null
            }
        }
        executor.shutdown()
    }

    private fun ensureLoaded(lang: VoiceLanguage): Long {
        if (handle != 0L && loadedLang == lang) return handle
        if (handle != 0L) {
            TinyAsrNative.nativeFree(handle)
            handle = 0
            loadedLang = null
        }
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
        TinyAsrNative.nativeSetThreads(h, 2)
        handle = h
        loadedLang = lang
        return h
    }

    // RECORD_AUDIO is requested by the editor before start(); re-checked
    // here so a revoked permission fails cleanly instead of crashing.
    @SuppressLint("MissingPermission")
    private fun recordLoop(lang: VoiceLanguage, contextTitle: String) {
        var recorder: AudioRecord? = null
        var session: Long = 0
        try {
            if (TinyAsrNative.loadError != null) {
                throw Exception(
                    "Voice engine unavailable on this device (${TinyAsrNative.loadError})"
                )
            }
            val h = ensureLoaded(lang)
            session = TinyAsrNative.nativeSessionNew(h, lang.code)
            if (session == 0L) {
                throw Exception(
                    "Could not start voice recognition: " + TinyAsrNative.nativeLastError()
                )
            }
            TinyAsrNative.nativeSessionSetContext(
                session, contextTitle.trim(), VoiceCommands.HOTWORDS
            )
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
            while (!stopRequested.get()) {
                val n = recorder.read(shorts, 0, CHUNK_SAMPLES)
                if (n < 0) throw Exception("Microphone read failed ($n)")
                if (n == 0) continue
                for (i in 0 until n) floats[i] = shorts[i] / 32768f
                val json = TinyAsrNative.nativeSessionPush(
                    session, if (n == CHUNK_SAMPLES) floats else floats.copyOf(n)
                )
                postEvents(json)
            }
            if (listener != null) {
                postEvents(TinyAsrNative.nativeSessionFinish(session))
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
            if (session != 0L) TinyAsrNative.nativeSessionFree(session)
            running.set(false)
            main.post { listener?.onFinished() }
        }
    }

    private fun postEvents(json: String) {
        main.post { listener?.onEvents(json) }
    }

    private companion object {
        const val SAMPLE_RATE = 16000
        const val CHUNK_SAMPLES = 3200 // 200 ms
    }
}
