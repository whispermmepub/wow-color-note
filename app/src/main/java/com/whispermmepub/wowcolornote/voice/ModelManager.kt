package com.whispermmepub.wowcolornote.voice

import android.content.Context
import android.os.StatFs
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

class DownloadCancelled : Exception("cancelled")

/**
 * Voice model storage and one-time download.
 *
 * Models are downloaded once from HuggingFace (TelegramMessenger/TinyASR),
 * SHA-256 verified against pinned hashes, decompressed into
 * `files/voice-models/`, and then used fully offline. Audio is never uploaded.
 * Partial downloads resume via HTTP Range.
 */
object ModelManager {
    private const val PREFS = "wow_note_voice"
    private const val KEY_LANGUAGE = "language"
    private const val BASE_URL =
        "https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/models/"

    val vadFileSpec = ModelFile(
        "silero_vad.onnx", 1936861L,
        "4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13",
        optional = false
    )
    val tinyparFileSpec = ModelFile(
        "tinypar.tpar", 714826L,
        "cc84c450dd4e4fd84932e09f1e4154cced22ce2026a2e949d26ceeca072a4d50",
        optional = true
    )

    fun modelDir(context: Context): File =
        File(context.filesDir, "voice-models").apply { mkdirs() }

    fun modelFile(context: Context, lang: VoiceLanguage): File =
        File(modelDir(context), lang.modelName)

    fun vadFile(context: Context): File = File(modelDir(context), vadFileSpec.name)

    fun tinyparFile(context: Context): File = File(modelDir(context), tinyparFileSpec.name)

    /**
     * Chosen dictation mode. Default is MIXED (Myanmar+English); an explicit
     * older single-language choice ("my"/"en") is still honoured.
     */
    fun mode(context: Context): VoiceMode =
        VoiceMode.fromCode(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_LANGUAGE, null)
        )

    fun setMode(context: Context, mode: VoiceMode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_LANGUAGE, mode.code).apply()
    }

    /** Languages in [mode] whose model is not on the device yet. */
    fun missingLanguages(context: Context, mode: VoiceMode): List<VoiceLanguage> =
        mode.languages.filter { !isDownloaded(context, it) }

    fun isDownloaded(context: Context, mode: VoiceMode): Boolean =
        missingLanguages(context, mode).isEmpty()

    /** One-time download size in MB for whatever [mode] still needs. */
    fun downloadMb(context: Context, mode: VoiceMode): Int {
        val missing = missingLanguages(context, mode)
        if (missing.isEmpty()) return 0
        var gz = missing.sumOf { it.gzBytes }
        if (vadFile(context).length() <= 100_000) gz += vadFileSpec.gzBytes
        if (tinyparFile(context).length() <= 10_000) gz += tinyparFileSpec.gzBytes
        return (gz / 1_048_576).toInt() + 1
    }

    /** Length-threshold check only (tinypar punctuation model is optional). */
    fun isDownloaded(context: Context, lang: VoiceLanguage): Boolean =
        modelFile(context, lang).length() > 1_000_000 &&
            vadFile(context).length() > 100_000

    /** Displayed one-time download size in MB (language model + VAD + tinypar). */
    fun downloadMb(lang: VoiceLanguage): Int =
        ((lang.gzBytes + vadFileSpec.gzBytes + tinyparFileSpec.gzBytes) / 1_048_576).toInt() + 1

    /**
     * Download every missing file for [lang]. Blocking — call off the main
     * thread. [onProgress] receives overall fraction 0f..1f.
     */
    fun downloadAll(
        context: Context,
        lang: VoiceLanguage,
        isCancelled: () -> Boolean,
        onProgress: (Float) -> Unit
    ) = downloadAll(context, listOf(lang), isCancelled, onProgress)

    /** Download every missing file for all [languages] (mixed mode: both). */
    fun downloadAll(
        context: Context,
        languages: List<VoiceLanguage>,
        isCancelled: () -> Boolean,
        onProgress: (Float) -> Unit
    ) {
        val missing = ArrayList<ModelFile>()
        for (lang in languages) {
            if (modelFile(context, lang).length() <= 1_000_000) missing += lang.modelFile
        }
        if (vadFile(context).length() <= 100_000) missing += vadFileSpec
        if (tinyparFile(context).length() <= 10_000) missing += tinyparFileSpec
        if (missing.isEmpty()) {
            onProgress(1f)
            return
        }
        val totalGz = missing.sumOf { it.gzBytes }
        val available = StatFs(modelDir(context).absolutePath).availableBytes
        if (available < 2 * totalGz + 20_971_520) {
            throw Exception("Not enough storage space for the voice model")
        }
        var doneBefore = 0L
        for (file in missing) {
            try {
                downloadOne(context, file, isCancelled) { fileBytes ->
                    onProgress(((doneBefore + fileBytes).toFloat() / totalGz).coerceIn(0f, 1f))
                }
            } catch (e: DownloadCancelled) {
                throw e
            } catch (e: Exception) {
                if (!file.optional) throw e
                // Optional punctuation model: failure is silently tolerated.
            }
            doneBefore += file.gzBytes
            onProgress((doneBefore.toFloat() / totalGz).coerceIn(0f, 1f))
        }
    }

    private fun downloadOne(
        context: Context,
        file: ModelFile,
        isCancelled: () -> Boolean,
        onBytes: (Long) -> Unit
    ) {
        val dir = modelDir(context)
        val part = File(dir, file.name + ".gz.part")
        var existing = if (part.exists()) part.length() else 0L
        if (existing >= file.gzBytes) {
            part.delete()
            existing = 0L
        }
        val conn = URL(BASE_URL + file.name + ".gz").openConnection() as HttpURLConnection
        conn.connectTimeout = 20_000
        conn.readTimeout = 30_000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "WoWNote-Android")
        if (existing > 0) conn.setRequestProperty("Range", "bytes=$existing-")
        try {
            val code = conn.responseCode
            val append = existing > 0 && code == 206
            if (code != 200 && !append) throw Exception("Download failed (HTTP $code)")
            var downloaded = if (append) existing else 0L
            conn.inputStream.use { input ->
                FileOutputStream(part, append).use { out ->
                    val buf = ByteArray(65_536)
                    while (true) {
                        if (isCancelled()) throw DownloadCancelled()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        downloaded += n
                        onBytes(downloaded)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }

        if (part.length() != file.gzBytes) {
            throw Exception("Download incomplete — tap download to resume")
        }
        if (sha256Hex(part) != file.sha256) {
            part.delete()
            throw Exception("Downloaded file was corrupted — please try again")
        }
        val tmp = File(dir, file.name + ".tmp")
        GZIPInputStream(FileInputStream(part)).use { gz ->
            FileOutputStream(tmp).use { gz.copyTo(it, 65_536) }
        }
        val dest = File(dir, file.name)
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
        part.delete()
    }

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(65_536)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
